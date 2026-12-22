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

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class FailurePenaltyTest {

    private static final Duration BASE = Duration.ofSeconds(10);
    private static final Duration MAX = Duration.ofMinutes(1);

    @Test
    void doublesEachFailureUpToTheMaximum() throws Exception {
        final AtomicLong clock = new AtomicLong();
        final Throttle throttle = new Throttle(clock::get);
        final FailurePenalty penalty = new FailurePenalty(throttle, clock::get);
        final InetAddress bot = InetAddress.getByName("203.0.113.7");

        assertThat(penalty.fail(bot, BASE, MAX)).isEqualTo(Duration.ofSeconds(10));
        assertThat(throttle.isThrottled(bot)).isTrue();
        assertThat(penalty.fail(bot, BASE, MAX)).isEqualTo(Duration.ofSeconds(20));
        assertThat(penalty.fail(bot, BASE, MAX)).isEqualTo(Duration.ofSeconds(40));
        assertThat(penalty.fail(bot, BASE, MAX)).isEqualTo(MAX);
        assertThat(penalty.fail(bot, BASE, MAX)).isEqualTo(MAX);
    }

    @Test
    void forgetsAddressesThatStoppedFailing() throws Exception {
        final AtomicLong clock = new AtomicLong();
        final FailurePenalty penalty = new FailurePenalty(new Throttle(clock::get), clock::get);
        final InetAddress bot = InetAddress.getByName("203.0.113.8");
        penalty.fail(bot, BASE, MAX);
        penalty.fail(bot, BASE, MAX);
        clock.addAndGet(FailurePenalty.FORGET_AFTER.plusSeconds(1).toNanos());
        assertThat(penalty.fail(bot, BASE, MAX)).isEqualTo(BASE);
    }

    @Test
    void neverPunishesPrivateAddressesOrWhenDisabled() throws Exception {
        final AtomicLong clock = new AtomicLong();
        final FailurePenalty penalty = new FailurePenalty(new Throttle(clock::get), clock::get);
        assertThat(penalty.fail(InetAddress.getByName("10.0.0.5"), BASE, MAX)).isZero();
        assertThat(penalty.fail(InetAddress.getByName("203.0.113.9"), Duration.ZERO, MAX))
                .isZero();
    }
}
