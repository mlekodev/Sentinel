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
package io.github.mlekodev.sentinel.paper.netty;

import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.limiter.Throttle;
import io.github.mlekodev.sentinel.common.netty.ConnectionLimiter;
import io.github.mlekodev.sentinel.common.stats.Statistics;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import org.slf4j.Logger;

/**
 * Installs the shared {@link ConnectionLimiter} on every new connection through Paper's channel
 * initialization hook, which exists on every supported Paper version and needs no NMS.
 */
public final class PacketLimiterInjector {

    private static final Key KEY = Key.key("sentinel", "packet-limiter");
    /** Paper's frame splitter. */
    private static final String SPLITTER = "splitter";

    private final ConnectionLimiter limiter;

    public PacketLimiterInjector(
            final Supplier<SentinelConfig.PacketLimiter> config,
            final Throttle throttle,
            final Statistics statistics,
            final Logger logger) {
        this.limiter = new ConnectionLimiter(config, throttle, statistics, logger, SPLITTER);
    }

    public void register() {
        ChannelInitializeListenerHolder.addListener(KEY, this.limiter::install);
    }

    public void unregister() {
        ChannelInitializeListenerHolder.removeListener(KEY);
    }
}
