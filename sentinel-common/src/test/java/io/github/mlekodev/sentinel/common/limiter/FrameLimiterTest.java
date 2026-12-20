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

import io.github.mlekodev.sentinel.common.limiter.FrameLimiter.Verdict;
import org.junit.jupiter.api.Test;

class FrameLimiterTest {

    private static final long TICK = 50_000_000L;

    @Test
    void rejectsOversizedFramesImmediately() {
        final FrameLimiter limiter = new FrameLimiter(new LimiterSettings(1024, 500, 1_000_000, 2), 0);
        assertThat(limiter.check(1025, 0)).isEqualTo(Verdict.FRAME_TOO_LARGE);
        assertThat(limiter.check(1024, 0)).isEqualTo(Verdict.ALLOWED);
    }

    @Test
    void toleratesNormalGameplayForAMinute() {
        // A busy client: ~60 small packets per tick-second, far below the default 500/s.
        final FrameLimiter limiter = new FrameLimiter(new LimiterSettings(131_072, 500, 1_048_576, 2), 0);
        long now = 0;
        for (int tick = 0; tick < 20 * 60; tick++, now += TICK) {
            for (int i = 0; i < 3; i++) {
                assertThat(limiter.check(64, now)).isEqualTo(Verdict.ALLOWED);
            }
        }
    }

    @Test
    void stopsAPacketFlood() {
        final FrameLimiter limiter = new FrameLimiter(new LimiterSettings(131_072, 500, 1_048_576, 2), 0);
        Verdict verdict = Verdict.ALLOWED;
        for (int i = 0; i < 2_000 && verdict == Verdict.ALLOWED; i++) {
            verdict = limiter.check(8, 0);
        }
        assertThat(verdict).isEqualTo(Verdict.PACKET_RATE);
    }

    @Test
    void stopsAByteFlood() {
        final FrameLimiter limiter = new FrameLimiter(new LimiterSettings(131_072, 500, 262_144, 1), 0);
        assertThat(limiter.check(131_072, 0)).isEqualTo(Verdict.ALLOWED);
        assertThat(limiter.check(131_072, 0)).isEqualTo(Verdict.ALLOWED);
        assertThat(limiter.check(131_072, 0)).isEqualTo(Verdict.BYTE_RATE);
    }

    @Test
    void maximumFrameAlwaysFitsTheByteBucket() {
        final FrameLimiter limiter = new FrameLimiter(new LimiterSettings(131_072, 500, 1_000, 1), 0);
        assertThat(limiter.check(131_072, 0)).isEqualTo(Verdict.ALLOWED);
    }
}
