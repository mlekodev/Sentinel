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
package io.github.mlekodev.sentinel.api.risk;

/**
 * An immutable bot-likelihood score in the range {@code [0, 1]}.
 *
 * <p>Scores are combined with {@link #combine(RiskScore)} as independent probabilities: two
 * signals of 0.5 yield 0.75, never more than 1. This keeps many weak signals meaningful without
 * letting any single one overflow the scale.
 *
 * @param value the probability that the subject is automated
 */
public record RiskScore(double value) implements Comparable<RiskScore> {

    public static final RiskScore NONE = new RiskScore(0.0);
    public static final RiskScore CERTAIN = new RiskScore(1.0);

    public RiskScore {
        if (Double.isNaN(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException("risk must be within [0, 1], got " + value);
        }
    }

    public static RiskScore of(final double value) {
        return new RiskScore(Math.max(0.0, Math.min(value, 1.0)));
    }

    /** Combines two independent signals: {@code 1 - (1 - a)(1 - b)}. */
    public RiskScore combine(final RiskScore other) {
        return of(1.0 - (1.0 - this.value) * (1.0 - other.value));
    }

    public boolean atLeast(final double threshold) {
        return this.value >= threshold;
    }

    @Override
    public int compareTo(final RiskScore other) {
        return Double.compare(this.value, other.value);
    }
}
