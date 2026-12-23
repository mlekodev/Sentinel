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

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import io.netty.channel.Channel;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/** Routes configuration-phase traffic of new connections through their {@link LimboSession}. */
public final class LimboListener extends PacketListenerAbstract {

    private final SentinelPlugin plugin;
    private final Map<Object, LimboSession> sessions = new ConcurrentHashMap<>();

    /** The limbo for servers before 1.20.2; {@code null} on servers with a configuration phase. */
    private final @Nullable LegacyLimbo legacy;

    public LimboListener(final SentinelPlugin plugin, final @Nullable LegacyLimbo legacy) {
        // After PacketEvents' internal listener (LOWEST), so its state switches are already applied.
        super(PacketListenerPriority.LOW);
        this.legacy = legacy;
        this.plugin = plugin;
    }

    @Override
    public void onPacketSend(final PacketSendEvent event) {
        if (this.legacy != null && this.legacy.onServerPacket(event)) {
            return;
        }
        if (!(event.getPacketType() instanceof final PacketType.Configuration.Server type)) {
            return;
        }
        final LimboSession session = sessionFor(event.getUser());
        if (!session.done()) {
            try {
                session.onServerPacket(type, event);
            } catch (final RuntimeException error) {
                event.setCancelled(true);
                session.fail(error);
            }
        }
    }

    @Override
    public void onPacketReceive(final PacketReceiveEvent event) {
        if (this.legacy != null && this.legacy.onClientPacket(event)) {
            return;
        }
        // The client may send its brand before the server's first configuration packet; it must not be missed.
        final LimboSession session = event.getPacketType() instanceof PacketType.Configuration.Client
                ? sessionFor(event.getUser())
                : this.sessions.get(event.getChannel());
        if (session != null && !session.done()) {
            try {
                session.onClientPacket(event);
            } catch (final RuntimeException error) {
                event.setCancelled(true);
                session.fail(error);
            }
        }
    }

    private LimboSession sessionFor(final User user) {
        final Object channel = user.getChannel();
        final LimboSession existing = this.sessions.get(channel);
        if (existing != null) {
            return existing;
        }
        final SentinelConfig.Limbo config = this.plugin.sentinelConfig().limbo;
        final UUID uniqueId = user.getUUID();
        // A staff pass is used up here, once per connection, so it covers exactly one join.
        // An unknown UUID never skips the limbo: without it there is nothing to look a pass up by, so check the
        // connection like any other (fail closed).
        final boolean bypass = !config.enabled
                || (uniqueId != null
                        && (this.plugin.verified().isVerified(uniqueId)
                                || this.plugin.verified().consumePass(uniqueId)));
        final LimboSession created =
                new LimboSession(this.plugin, user, Duration.ofSeconds(Math.max(1, config.timeoutSeconds)), bypass);
        this.sessions.put(channel, created);
        ((Channel) channel).closeFuture().addListener(future -> {
            this.sessions.remove(channel);
            created.onClose();
        });
        return created;
    }
}
