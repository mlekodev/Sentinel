/*
 * Sentinel — modern antibot for Paper.
 * Copyright (C) 2026 mlekodev
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.mlekodev.sentinel.velocity.limbo;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.player.User;
import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.proxy.Player;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.limbo.ConfigurationFingerprint;
import io.github.mlekodev.sentinel.velocity.SentinelVelocity;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;

/**
 * Holds every new player in the limbo before Velocity connects them to a backend, and routes their packets.
 *
 * <p>Velocity waits for {@link PostLoginEvent} before choosing the initial server, so pausing it keeps a bot away
 * from every backend. Every client version Velocity accepts goes through the limbo.
 */
public final class LimboListener extends PacketListenerAbstract {

    /** Protocol of 1.20.5, the first with known packs; older clients need {@link LegacyRegistries}. */
    private static final int KNOWN_PACKS_PROTOCOL = 766;

    private final SentinelVelocity plugin;
    private final Map<Object, LimboSession> sessions = new ConcurrentHashMap<>();
    private final AtomicBoolean warnedNewProtocol = new AtomicBoolean();
    private final AtomicBoolean warnedBroken = new AtomicBoolean();
    /**
     * Players the limbo rejected or who left it. Velocity carries on with the login once the paused event resumes,
     * even for a closed connection, so these must be kept away from every backend explicitly.
     */
    private final Set<Player> blocked = ConcurrentHashMap.newKeySet();

    public LimboListener(final SentinelVelocity plugin) {
        // After PacketEvents' own state tracking (LOWEST).
        super(PacketListenerPriority.LOW);
        this.plugin = plugin;
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public @Nullable EventTask onPostLogin(final PostLoginEvent event) {
        final Player player = event.getPlayer();
        final SentinelConfig.Limbo config = this.plugin.sentinelConfig().limbo;
        final UUID id = player.getUniqueId();
        if (!config.enabled
                || !player.isActive()
                || this.plugin.verified().isVerified(id)
                || this.plugin.verified().consumePass(id)
                || this.plugin.consumePass(player.getUsername())) {
            if (config.enabled) {
                // Verified earlier or vouched for by staff: the backend may trust that.
                this.plugin.stampVerified(player);
            }
            return null;
        }
        final int protocol = player.getProtocolVersion().getProtocol();
        final boolean modern = protocol >= KNOWN_PACKS_PROTOCOL;
        final @Nullable LimboData data = modern ? LimboData.forProtocol(protocol) : null;
        final @Nullable LegacyRegistries legacy = modern ? null : LegacyRegistries.forProtocol(protocol);
        if (data == null && legacy == null) {
            // Velocity accepts a Minecraft version newer than this Sentinel build. Without that version's
            // registries the client would crash in the limbo, so such players skip it until Sentinel is updated.
            if (this.warnedNewProtocol.compareAndSet(false, true)) {
                this.plugin
                        .logger()
                        .warn(
                                "Limbo: no data for protocol {} ({}); update Sentinel. Players on it skip the limbo.",
                                protocol,
                                player.getProtocolVersion().getMostRecentSupportedVersion());
            }
            return null;
        }
        final @Nullable User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        if (user == null) {
            this.plugin
                    .logger()
                    .warn("Limbo: PacketEvents does not know {}; closing the connection", player.getUsername());
            player.disconnect(
                    this.plugin.messages().render(this.plugin.messages().defaultLocale(), "disconnect.failed"));
            return null;
        }
        final LimboSession prepared;
        try {
            prepared = data != null
                    ? new LimboSession(this.plugin, player, user, data, this.blocked::add)
                    : new LimboSession(
                            this.plugin,
                            player,
                            user,
                            legacy,
                            protocol >= ConfigurationFingerprint.PROTOCOL_1_20_2,
                            this.blocked::add);
        } catch (final RuntimeException error) {
            // Never hold a player in a limbo that cannot work; warn once and let the rest of Sentinel protect them.
            if (this.warnedBroken.compareAndSet(false, true)) {
                this.plugin
                        .logger()
                        .warn("Limbo: cannot build the limbo for this PacketEvents version; skipping it", error);
            }
            return null;
        }
        return EventTask.withContinuation(continuation -> {
            final LimboSession session = prepared.begin(continuation);
            this.sessions.put(session.channel(), session);
            session.channel()
                    .closeFuture()
                    .addListener(future -> session.channel().eventLoop().execute(() -> {
                        this.sessions.remove(session.channel());
                        session.onClose();
                    }));
            session.channel().eventLoop().execute(session::start);
        });
    }

    /** Never lets a rejected or disconnected limbo player reach a backend. */
    @Subscribe(priority = Short.MAX_VALUE)
    public void onServerPreConnect(final ServerPreConnectEvent event) {
        final Player player = event.getPlayer();
        if (this.blocked.remove(player) || !player.isActive()) {
            event.setResult(ServerPreConnectEvent.ServerResult.denied());
        }
    }

    /** A blocked player who never reached the server-connect step must not stay referenced forever. */
    @Subscribe(priority = Short.MIN_VALUE)
    public void onDisconnect(final DisconnectEvent event) {
        this.blocked.remove(event.getPlayer());
    }

    @Override
    public void onPacketReceive(final PacketReceiveEvent event) {
        final LimboSession session = this.sessions.get(event.getChannel());
        if (session == null) {
            return;
        }
        if (session.done()) {
            this.sessions.remove(event.getChannel());
            return;
        }
        try {
            session.onClientPacket(event);
        } catch (final RuntimeException error) {
            event.setCancelled(true);
            session.error(error);
        }
    }
}
