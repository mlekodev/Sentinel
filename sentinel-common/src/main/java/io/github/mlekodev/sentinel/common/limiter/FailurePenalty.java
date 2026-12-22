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
 * Refuses an address for a growing time after each failed limbo or captcha, so a bot cannot keep reconnecting to
 * guess its way through. The first failure costs {@code base}; every further one doubles it, up to {@code max}.
 * An address that has not failed for {@link #FORGET_AFTER} starts again from {@code base}.
 */
public final class FailurePenalty {

    static final Duration FORGET_AFTER = Duration.ofHours(1);
    private static final int PURGE_THRESHOLD = 4096;

    private record Strikes(int count, long lastNanos) {}

    private final Throttle throttle;
    private final LongSupplier nanoClock;
    private final Map<InetAddress, Strikes> strikes = new ConcurrentHashMap<>();

    public FailurePenalty(final Throttle throttle, final LongSupplier nanoClock) {
        this.throttle = throttle;
        this.nanoClock = nanoClock;
    }

    public static FailurePenalty system(final Throttle throttle) {
        return new FailurePenalty(throttle, System::nanoTime);
    }

    /**
     * Records a failure of {@code address} and refuses it for the resulting time.
     *
     * @return how long the address is refused; zero when penalties are off or the address is exempt
     */
    public Duration fail(final InetAddress address, final Duration base, final Duration max) {
        if (base.isZero() || base.isNegative() || Throttle.isExempt(address)) {
            return Duration.ZERO;
        }
        final long now = this.nanoClock.getAsLong();
        if (this.strikes.size() > PURGE_THRESHOLD) {
            this.strikes.values().removeIf(s -> now - s.lastNanos() > FORGET_AFTER.toNanos());
        }
        final Strikes updated = this.strikes.compute(address, (key, old) -> {
            final boolean fresh = old == null || now - old.lastNanos() > FORGET_AFTER.toNanos();
            return new Strikes(fresh ? 1 : Math.min(old.count() + 1, 30), now);
        });
        Duration penalty = base;
        for (int i = 1; i < updated.count() && penalty.compareTo(max) < 0; i++) {
            penalty = penalty.multipliedBy(2);
        }
        if (penalty.compareTo(max) > 0) {
            penalty = max;
        }
        this.throttle.throttle(address, penalty);
        return penalty;
    }
}
