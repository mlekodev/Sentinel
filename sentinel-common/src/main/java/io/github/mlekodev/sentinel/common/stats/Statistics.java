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

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/** Live counters shown by {@code /sentinel status} and used for attack detection. */
public final class Statistics {

    private final RollingCounter verified;
    private final RollingCounter blocked;
    private final RollingCounter joins;
    private final AtomicInteger inLimbo = new AtomicInteger();

    public Statistics(final LongSupplier clockSeconds) {
        this.verified = new RollingCounter(60, clockSeconds);
        this.blocked = new RollingCounter(60, clockSeconds);
        this.joins = new RollingCounter(1, clockSeconds);
    }

    public static Statistics system() {
        return new Statistics(() -> System.currentTimeMillis() / 1000L);
    }

    public void recordVerified() {
        this.verified.increment();
    }

    public void recordBlocked() {
        this.blocked.increment();
    }

    public void recordJoinAttempt() {
        this.joins.increment();
    }

    public long verifiedLastMinute() {
        return this.verified.sum();
    }

    public long blockedLastMinute() {
        return this.blocked.sum();
    }

    public long joinsThisSecond() {
        return this.joins.sum();
    }

    public AtomicInteger inLimbo() {
        return this.inLimbo;
    }
}
