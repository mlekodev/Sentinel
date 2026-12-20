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
package io.github.mlekodev.sentinel.common.stats;

import java.util.function.LongSupplier;

/** Counts events over the last {@code n} seconds using one bucket per second. */
public final class RollingCounter {

    private final long[] counts;
    private final long[] seconds;
    private final LongSupplier clockSeconds;

    public RollingCounter(final int windowSeconds, final LongSupplier clockSeconds) {
        if (windowSeconds <= 0) {
            throw new IllegalArgumentException("window must be positive");
        }
        this.counts = new long[windowSeconds];
        this.seconds = new long[windowSeconds];
        java.util.Arrays.fill(this.seconds, Long.MIN_VALUE);
        this.clockSeconds = clockSeconds;
    }

    public synchronized void increment() {
        final long now = this.clockSeconds.getAsLong();
        final int slot = (int) Math.floorMod(now, (long) this.counts.length);
        if (this.seconds[slot] != now) {
            this.seconds[slot] = now;
            this.counts[slot] = 0;
        }
        this.counts[slot]++;
    }

    /** Sum over the window ending at the current second, inclusive. */
    public synchronized long sum() {
        final long oldest = this.clockSeconds.getAsLong() - this.counts.length + 1;
        long total = 0;
        for (int i = 0; i < this.counts.length; i++) {
            if (this.seconds[i] >= oldest) {
                total += this.counts[i];
            }
        }
        return total;
    }
}
