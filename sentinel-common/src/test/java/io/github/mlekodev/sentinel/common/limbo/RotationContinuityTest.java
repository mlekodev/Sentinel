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
package io.github.mlekodev.sentinel.common.limbo;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mlekodev.sentinel.common.limbo.RotationContinuity.Verdict;
import java.util.SplittableRandom;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class RotationContinuityTest {

    /** Mineflayer 4.39.1: yaw kept in radians modulo 2π, sent back as (-180°, 180°] + delta. */
    private static float mineflayer(final float base, final float delta) {
        final double wrapped = ((base % 360.0) + 540.0) % 360.0 - 180.0;
        return (float) (wrapped + delta);
    }

    @RepeatedTest(500)
    void vanillaWithMouseMovementAlwaysMatches() {
        final SplittableRandom random = new SplittableRandom();
        final float base = RotationContinuity.baseYaw(random);
        final float delta = RotationContinuity.delta(random);
        // Vanilla: raw float addition, then up to one fast mouse flick before the packet leaves.
        final float reported = base + delta + (float) random.nextDouble(-90.0, 90.0);
        assertThat(RotationContinuity.judge(RotationContinuity.expected(base, delta), reported))
                .isEqualTo(Verdict.MATCH);
    }

    @RepeatedTest(500)
    void wrappingClientIsAlwaysImpossible() {
        final SplittableRandom random = new SplittableRandom();
        final float base = RotationContinuity.baseYaw(random);
        final float delta = RotationContinuity.delta(random);
        assertThat(RotationContinuity.judge(RotationContinuity.expected(base, delta), mineflayer(base, delta)))
                .isEqualTo(Verdict.IMPOSSIBLE);
    }

    @Test
    void wildButHumanFlickOnlyDeviates() {
        assertThat(RotationContinuity.judge(7200f, 7200f + 400f)).isEqualTo(Verdict.DEVIATION);
    }

    @Test
    void nonFiniteYawIsImpossible() {
        assertThat(RotationContinuity.judge(7200f, Float.NaN)).isEqualTo(Verdict.IMPOSSIBLE);
        assertThat(RotationContinuity.judge(7200f, Float.POSITIVE_INFINITY)).isEqualTo(Verdict.IMPOSSIBLE);
    }

    @Test
    void baseYawIsAlwaysFarOutsideOneTurn() {
        final SplittableRandom random = new SplittableRandom(7);
        for (int i = 0; i < 1000; i++) {
            assertThat(Math.abs(RotationContinuity.baseYaw(random))).isGreaterThanOrEqualTo(3600f);
        }
    }
}
