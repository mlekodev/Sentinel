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
package io.github.mlekodev.sentinel.spigot.limbo;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import io.netty.channel.Channel;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * The limbo on servers without a configuration phase (before 1.20.2), see {@link LegacyLimboSession}. Decides at
 * pre-login who must be checked, keeps those players invisible on the Bukkit side while they are, and routes their
 * packets to their session.
 */
public final class LegacyLimbo implements Listener {

    private final SentinelPlugin plugin;
    /** Players accepted at pre-login who must pass the limbo once they join. */
    private final Set<UUID> pending = ConcurrentHashMap.newKeySet();
    /** Players currently in the limbo. */
    private final Set<UUID> active = ConcurrentHashMap.newKeySet();

    private final Map<Object, LegacyLimboSession> sessions = new ConcurrentHashMap<>();

    public LegacyLimbo(final SentinelPlugin plugin) {
        this.plugin = plugin;
    }

    /** Whether this server needs the legacy limbo: it has no configuration phase to hold players in. */
    public static boolean applies() {
        return PacketEvents.getAPI().getServerManager().getVersion().isOlderThan(ServerVersion.V_1_20_2);
    }

    // ---- Bukkit -------------------------------------------------------------------------------

    /** Registered after the proxy-trust listener at the same priority, so its pass is already granted. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(final AsyncPlayerPreLoginEvent event) {
        final UUID id = event.getUniqueId();
        this.pending.remove(id);
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED
                || !this.plugin.sentinelConfig().limbo.enabled
                || this.plugin.verified().isVerified(id)
                || this.plugin.verified().consumePass(id)) {
            return;
        }
        this.pending.add(id);
    }

    @SuppressWarnings("deprecation") // hidePlayer(Player) is the only form that exists on 1.8.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(final PlayerJoinEvent event) {
        final Player player = event.getPlayer();
        if (!inLimbo(player.getUniqueId())) {
            return;
        }
        event.setJoinMessage(null);
        for (final Player other : Bukkit.getOnlinePlayers()) {
            if (other != player) {
                other.hidePlayer(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(final PlayerQuitEvent event) {
        final UUID id = event.getPlayer().getUniqueId();
        final boolean wasInLimbo = this.active.remove(id) | this.pending.remove(id);
        if (wasInLimbo) {
            event.setQuitMessage(null);
        }
    }

    private boolean inLimbo(final UUID id) {
        return this.pending.contains(id) || this.active.contains(id);
    }

    // ---- packets ------------------------------------------------------------------------------

    /** Routes a server play packet; returns whether it belonged to a legacy limbo session. */
    boolean onServerPacket(final PacketSendEvent event) {
        if (!(event.getPacketType() instanceof PacketType.Play.Server)) {
            return false;
        }
        LegacyLimboSession session = this.sessions.get(event.getChannel());
        if (session == null) {
            session = open(event.getUser());
            if (session == null) {
                return false;
            }
        }
        if (session.done()) {
            return true;
        }
        try {
            session.onServerPacket(event);
        } catch (final RuntimeException error) {
            event.setCancelled(true);
            session.fail(error);
        }
        return true;
    }

    /** Routes a client packet; returns whether it belonged to a legacy limbo session. */
    boolean onClientPacket(final PacketReceiveEvent event) {
        final LegacyLimboSession session = this.sessions.get(event.getChannel());
        if (session == null) {
            return false;
        }
        if (!session.done()) {
            try {
                session.onClientPacket(event);
            } catch (final RuntimeException error) {
                event.setCancelled(true);
                session.fail(error);
            }
        }
        return true;
    }

    private LegacyLimboSession open(final User user) {
        final UUID id = user.getUUID();
        if (id == null || !this.pending.remove(id)) {
            return null;
        }
        this.active.add(id);
        final SentinelConfig.Limbo config = this.plugin.sentinelConfig().limbo;
        final LegacyLimboSession created =
                new LegacyLimboSession(this.plugin, user, Duration.ofSeconds(Math.max(1, config.timeoutSeconds)));
        final Object channel = user.getChannel();
        this.sessions.put(channel, created);
        ((Channel) channel).closeFuture().addListener(future -> {
            this.sessions.remove(channel);
            created.onClose();
        });
        return created;
    }
}
