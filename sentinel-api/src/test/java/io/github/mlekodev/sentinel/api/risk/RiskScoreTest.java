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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class RiskScoreTest {

    @Test
    void combinesAsIndependentProbabilities() {
        assertThat(RiskScore.of(0.5).combine(RiskScore.of(0.5)).value()).isCloseTo(0.75, within(1e-9));
    }

    @Test
    void combiningWithNoneIsIdentity() {
        assertThat(RiskScore.of(0.3).combine(RiskScore.NONE).value()).isCloseTo(0.3, within(1e-9));
    }

    @Test
    void neverExceedsCertain() {
        assertThat(RiskScore.CERTAIN.combine(RiskScore.CERTAIN)).isEqualTo(RiskScore.CERTAIN);
    }

    @Test
    void factoryClampsButConstructorRejects() {
        assertThat(RiskScore.of(4.2)).isEqualTo(RiskScore.CERTAIN);
        assertThatThrownBy(() -> new RiskScore(-0.1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RiskScore(Double.NaN)).isInstanceOf(IllegalArgumentException.class);
    }
}
