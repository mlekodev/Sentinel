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

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mlekodev.sentinel.common.state.AttackDetector.Transition;
import org.junit.jupiter.api.Test;

class AttackDetectorTest {

    @Test
    void startsAtTheThresholdAndEndsAfterTheCooldown() {
        final AttackDetector detector = new AttackDetector(15, 3);
        assertThat(detector.second(14)).isEqualTo(Transition.NONE);
        assertThat(detector.second(15)).isEqualTo(Transition.STARTED);
        assertThat(detector.second(40)).isEqualTo(Transition.NONE);
        assertThat(detector.second(0)).isEqualTo(Transition.NONE);
        assertThat(detector.second(0)).isEqualTo(Transition.NONE);
        assertThat(detector.second(0)).isEqualTo(Transition.ENDED);
        assertThat(detector.active()).isFalse();
    }

    @Test
    void aNewSpikeResetsTheCooldown() {
        final AttackDetector detector = new AttackDetector(10, 2);
        detector.second(10);
        detector.second(0);
        assertThat(detector.second(12)).isEqualTo(Transition.NONE);
        assertThat(detector.second(0)).isEqualTo(Transition.NONE);
        assertThat(detector.second(0)).isEqualTo(Transition.ENDED);
    }

    @Test
    void normalTrafficNeverStartsAnAttack() {
        final AttackDetector detector = new AttackDetector(15, 60);
        for (int i = 0; i < 1000; i++) {
            assertThat(detector.second(i % 5)).isEqualTo(Transition.NONE);
        }
    }
}
