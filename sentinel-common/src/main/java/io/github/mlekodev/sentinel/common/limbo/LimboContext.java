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
package io.github.mlekodev.sentinel.common.limbo;

import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.github.mlekodev.sentinel.api.check.CheckContext;
import io.netty.channel.Channel;
import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** {@link CheckContext} for one limbo connection; packets are sent silently through PacketEvents. */
public final class LimboContext implements CheckContext {

    private final User user;
    private final Channel channel;
    private final RandomGenerator random;

    public LimboContext(final User user, final Channel channel, final RandomGenerator random) {
        this.user = user;
        this.channel = channel;
        this.random = random;
    }

    @Override
    public UUID uniqueId() {
        return Objects.requireNonNullElse(this.user.getUUID(), new UUID(0L, 0L));
    }

    @Override
    public String username() {
        return Objects.requireNonNullElse(this.user.getProfile().getName(), "");
    }

    @Override
    public InetSocketAddress address() {
        return (InetSocketAddress) this.channel.remoteAddress();
    }

    @Override
    public int protocolVersion() {
        return this.user.getClientVersion().getProtocolVersion();
    }

    @Override
    public RandomGenerator random() {
        return this.random;
    }

    @Override
    public void send(final Object packet) {
        if (!(packet instanceof final PacketWrapper<?> wrapper)) {
            throw new IllegalArgumentException("expected a PacketEvents PacketWrapper, got " + packet);
        }
        // Silent: Sentinel's own packets must not trigger PacketEvents' state tracking.
        this.user.sendPacketSilently(wrapper);
    }
}
