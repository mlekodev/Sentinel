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

import java.util.random.RandomGenerator;

/**
 * Judges whether a client keeps its yaw continuous across a relative teleport.
 *
 * <p>The vanilla client stores yaw as an unbounded {@code float}: {@code Entity#setYRot} only
 * rejects non-finite values (verified in the 1.20.6 and 1.21.11 bytecode, with no override up
 * the {@code LocalPlayer} hierarchy). A relative yaw teleport adds to that raw value. Many bot
 * frameworks normalise yaw to one turn, so after an absolute teleport to e.g. 7200.5° followed
 * by a relative one, they report a value off by a whole multiple of 360°. Mouse movement between
 * packets is tolerated generously; a gap of 1000° or more within a tick is not human.
 */
public final class RotationContinuity {

    /** Stable id, usable in {@code limbo.disabled-checks}. */
    public static final String ID = "rotation-continuity";

    /** How a reported yaw compares to the expected one. */
    public enum Verdict {
        MATCH,
        DEVIATION,
        IMPOSSIBLE
    }

    static final double TOLERANCE_DEGREES = 170.0;
    static final double IMPOSSIBLE_DEGREES = 1000.0;

    private RotationContinuity() {}

    /** A base yaw far outside one turn: ±3600° to ±36000°. */
    public static float baseYaw(final RandomGenerator random) {
        final double magnitude = 3600.0 + random.nextDouble() * 32_400.0;
        return (float) (random.nextBoolean() ? magnitude : -magnitude);
    }

    /** A relative yaw change: ±10° to ±170°. */
    public static float delta(final RandomGenerator random) {
        final double magnitude = 10.0 + random.nextDouble() * 160.0;
        return (float) (random.nextBoolean() ? magnitude : -magnitude);
    }

    /** The yaw a vanilla client holds after the absolute and the relative teleport. */
    public static float expected(final float base, final float delta) {
        return base + delta;
    }

    public static Verdict judge(final float expected, final float reported) {
        if (!Float.isFinite(reported)) {
            return Verdict.IMPOSSIBLE;
        }
        final double gap = Math.abs((double) reported - expected);
        if (gap <= TOLERANCE_DEGREES) {
            return Verdict.MATCH;
        }
        return gap < IMPOSSIBLE_DEGREES ? Verdict.DEVIATION : Verdict.IMPOSSIBLE;
    }
}
