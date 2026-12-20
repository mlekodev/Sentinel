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
import io.github.mlekodev.sentinel.common.limiter.FrameLimiter;
import io.github.mlekodev.sentinel.common.limiter.LimiterSettings;
import io.github.mlekodev.sentinel.common.limiter.Throttle;
import io.github.mlekodev.sentinel.common.stats.Statistics;
import io.netty.channel.Channel;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import org.slf4j.Logger;

/**
 * Installs {@link FrameLimitHandler} on every new connection through Paper's channel
 * initialization hook, which exists on every supported Paper version and needs no NMS.
 */
public final class PacketLimiterInjector {

    private static final Key KEY = Key.key("sentinel", "packet-limiter");
    /** At most one log line per address in this window, so a flood cannot flood the console. */
    private static final long LOG_INTERVAL_NANOS = Duration.ofSeconds(5).toNanos();

    private static final int LOG_PURGE_THRESHOLD = 4096;

    private final Supplier<SentinelConfig.PacketLimiter> config;
    private final Throttle throttle;
    private final Statistics statistics;
    private final Logger logger;
    private final Map<InetAddress, Long> lastLogged = new ConcurrentHashMap<>();

    public PacketLimiterInjector(
            final Supplier<SentinelConfig.PacketLimiter> config,
            final Throttle throttle,
            final Statistics statistics,
            final Logger logger) {
        this.config = config;
        this.throttle = throttle;
        this.statistics = statistics;
        this.logger = logger;
    }

    public void register() {
        ChannelInitializeListenerHolder.addListener(KEY, this::inject);
    }

    public void unregister() {
        ChannelInitializeListenerHolder.removeListener(KEY);
    }

    private void logViolation(
            final InetAddress address, final FrameLimiter.Verdict verdict, final Duration refusedFor) {
        final long now = System.nanoTime();
        if (this.lastLogged.size() > LOG_PURGE_THRESHOLD) {
            this.lastLogged.values().removeIf(last -> now - last > LOG_INTERVAL_NANOS);
        }
        final Long previous = this.lastLogged.get(address);
        if (previous != null && now - previous < LOG_INTERVAL_NANOS) {
            return;
        }
        this.lastLogged.put(address, now);
        if (refusedFor.isZero()) {
            this.logger.info("Closed {} ({})", address.getHostAddress(), verdict);
        } else {
            this.logger.info(
                    "Closed {} ({}); refusing it for {}s", address.getHostAddress(), verdict, refusedFor.toSeconds());
        }
    }

    private void inject(final Channel channel) {
        final SentinelConfig.PacketLimiter settings = this.config.get();
        if (!settings.enabled || !(channel.remoteAddress() instanceof final InetSocketAddress remote)) {
            return;
        }
        final InetAddress address = remote.getAddress();
        if (this.throttle.isThrottled(address)) {
            this.statistics.recordBlocked();
            channel.close();
            return;
        }
        if (channel.pipeline().get(FrameLimitHandler.SPLITTER) == null) {
            this.logger.warn(
                    "No '{}' handler in the pipeline; packet limiter not installed", FrameLimitHandler.SPLITTER);
            return;
        }

        final FrameLimiter limiter = new FrameLimiter(
                new LimiterSettings(
                        settings.maxFrameBytes,
                        settings.packetsPerSecond,
                        settings.bytesPerSecond,
                        settings.burstSeconds),
                System.nanoTime());
        final Duration throttleFor = Duration.ofSeconds(Math.max(0, settings.throttleSeconds));

        channel.pipeline()
                .addAfter(
                        FrameLimitHandler.SPLITTER, FrameLimitHandler.NAME, new FrameLimitHandler(limiter, verdict -> {
                            this.statistics.recordBlocked();
                            final boolean throttled = this.throttle.throttle(address, throttleFor);
                            logViolation(address, verdict, throttled ? throttleFor : Duration.ZERO);
                        }));
    }
}
