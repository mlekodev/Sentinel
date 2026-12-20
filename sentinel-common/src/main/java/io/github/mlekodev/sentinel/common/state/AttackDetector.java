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
package io.github.mlekodev.sentinel.common.state;

/**
 * Turns per-second join counts into attack-mode transitions.
 *
 * <p>Attack mode starts as soon as one second reaches {@code joinsPerSecond} and ends after {@code cooldownSeconds}
 * consecutive calm seconds. Not thread-safe: feed it from one scheduler task.
 */
public final class AttackDetector {

    /** What changed after a second was recorded. */
    public enum Transition {
        NONE,
        STARTED,
        ENDED
    }

    private final int joinsPerSecond;
    private final int cooldownSeconds;
    private boolean active;
    private int calm;

    public AttackDetector(final int joinsPerSecond, final int cooldownSeconds) {
        if (joinsPerSecond < 1 || cooldownSeconds < 1) {
            throw new IllegalArgumentException("thresholds must be positive");
        }
        this.joinsPerSecond = joinsPerSecond;
        this.cooldownSeconds = cooldownSeconds;
    }

    /** Records the joins of one second and returns the resulting transition. */
    public Transition second(final long joins) {
        if (joins >= this.joinsPerSecond) {
            this.calm = 0;
            if (!this.active) {
                this.active = true;
                return Transition.STARTED;
            }
            return Transition.NONE;
        }
        if (this.active && ++this.calm >= this.cooldownSeconds) {
            this.active = false;
            this.calm = 0;
            return Transition.ENDED;
        }
        return Transition.NONE;
    }

    public boolean active() {
        return this.active;
    }
}
