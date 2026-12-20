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

/**
 * A token bucket: refills at a fixed rate up to a capacity, and each event spends tokens.
 *
 * <p>Not thread-safe. Each Netty channel owns its buckets and only touches them from its event
 * loop, so no synchronization is needed.
 */
public final class TokenBucket {

    private final double capacity;
    private final double refillPerNano;
    private double tokens;
    private long lastRefill;

    /**
     * @param ratePerSecond sustained tokens per second
     * @param capacity maximum tokens held; the bucket starts full
     * @param nowNanos current time from {@link System#nanoTime()}
     */
    public TokenBucket(final double ratePerSecond, final double capacity, final long nowNanos) {
        if (ratePerSecond <= 0 || capacity <= 0) {
            throw new IllegalArgumentException("rate and capacity must be positive");
        }
        this.capacity = capacity;
        this.refillPerNano = ratePerSecond / 1_000_000_000.0;
        this.tokens = capacity;
        this.lastRefill = nowNanos;
    }

    /** Spends {@code amount} tokens if available. */
    public boolean tryConsume(final double amount, final long nowNanos) {
        final long elapsed = nowNanos - this.lastRefill;
        if (elapsed > 0) {
            this.tokens = Math.min(this.capacity, this.tokens + elapsed * this.refillPerNano);
            this.lastRefill = nowNanos;
        }
        if (this.tokens < amount) {
            return false;
        }
        this.tokens -= amount;
        return true;
    }
}
