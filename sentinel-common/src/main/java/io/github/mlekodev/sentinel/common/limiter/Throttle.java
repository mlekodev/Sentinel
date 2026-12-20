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
import java.util.function.LongSupplier;

/**
 * Temporarily refuses addresses that tripped the limiter.
 *
 * <p>Loopback, private and link-local addresses are never throttled: behind BungeeCord or
 * Velocity, or in a container network, they are shared by every player.
 */
public final class Throttle {

    private static final int PURGE_THRESHOLD = 4096;

    private final Map<InetAddress, Long> until = new ConcurrentHashMap<>();
    private final LongSupplier nanoClock;

    public Throttle(final LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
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
            purgeExpired();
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
                || address.isAnyLocalAddress();
    }
}
