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
package io.github.mlekodev.sentinel.spigot.netty;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.UserConnectEvent;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.limiter.Throttle;
import io.github.mlekodev.sentinel.common.netty.ConnectionLimiter;
import io.github.mlekodev.sentinel.common.stats.Statistics;
import io.netty.channel.Channel;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Installs the shared {@link ConnectionLimiter} on every new connection. PacketEvents reports each channel once the
 * server built its pipeline, on every server version from 1.8 up, so no Paper-only hook or NMS is needed.
 */
public final class PacketLimiterInjector implements PacketListener {

    /** The vanilla frame splitter, named the same on every Minecraft version. */
    private static final String SPLITTER = "splitter";

    private final ConnectionLimiter limiter;

    public PacketLimiterInjector(
            final Supplier<SentinelConfig.PacketLimiter> config,
            final Throttle throttle,
            final Statistics statistics,
            final Logger logger) {
        this.limiter = new ConnectionLimiter(config, throttle, statistics, logger, SPLITTER);
    }

    @Override
    public void onUserConnect(final UserConnectEvent event) {
        final Object channel = event.getUser().getChannel();
        if (channel instanceof final Channel netty) {
            if (netty.eventLoop().inEventLoop()) {
                this.limiter.install(netty);
            } else {
                netty.eventLoop().execute(() -> this.limiter.install(netty));
            }
        }
    }
}
