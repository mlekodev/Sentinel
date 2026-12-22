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
package io.github.mlekodev.sentinel.common.limiter;

import java.net.InetAddress;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * Temporarily refuses addresses that tripped the limiter.
 *
 * <p>Loopback, private (including IPv6 unique-local fc00::/7) and link-local addresses are never throttled: behind BungeeCord or
 * Velocity, or in a container network, they are shared by every player.
 */
public final class Throttle {

    private static final int PURGE_THRESHOLD = 4096;
    /** A full purge scans every entry; during a flood it runs at most this often. */
    private static final long PURGE_INTERVAL_NANOS = Duration.ofSeconds(1).toNanos();

    private final Map<InetAddress, Long> until = new ConcurrentHashMap<>();
    private final LongSupplier nanoClock;
    private final AtomicLong lastPurge;

    public Throttle(final LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
        this.lastPurge = new AtomicLong(nanoClock.getAsLong() - PURGE_INTERVAL_NANOS);
    }

    public static Throttle system() {
        return new Throttle(System::nanoTime);
    }

    public boolean isThrottled(final InetAddress address) {
        final Long expiry = this.until.get(address);
        if (expiry == null) {
            return false;
        }
        if (this.nanoClock.getAsLong() - expiry >= 0) {
            this.until.remove(address, expiry);
            return false;
        }
        return true;
    }

    /**
     * Refuses {@code address} for {@code duration}.
     *
     * @return {@code true} if the address was not already throttled and is not exempt
     */
    public boolean throttle(final InetAddress address, final Duration duration) {
        if (isExempt(address) || duration.isZero() || duration.isNegative()) {
            return false;
        }
        if (this.until.size() > PURGE_THRESHOLD) {
            final long now = this.nanoClock.getAsLong();
            final long last = this.lastPurge.get();
            if (now - last >= PURGE_INTERVAL_NANOS && this.lastPurge.compareAndSet(last, now)) {
                purgeExpired();
            }
        }
        final boolean fresh = !isThrottled(address);
        this.until.put(address, this.nanoClock.getAsLong() + duration.toNanos());
        return fresh;
    }

    public void purgeExpired() {
        final long now = this.nanoClock.getAsLong();
        this.until.values().removeIf(expiry -> now - expiry >= 0);
    }

    public static boolean isExempt(final InetAddress address) {
        return address.isLoopbackAddress()
                || address.isSiteLocalAddress()
                || address.isLinkLocalAddress()
                || address.isAnyLocalAddress()
                || isUniqueLocal(address);
    }

    /** IPv6 unique-local addresses (fc00::/7), which {@link InetAddress#isSiteLocalAddress()} does not cover. */
    private static boolean isUniqueLocal(final InetAddress address) {
        final byte[] bytes = address.getAddress();
        return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC;
    }
}
