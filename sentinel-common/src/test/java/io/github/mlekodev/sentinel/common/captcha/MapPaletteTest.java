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
package io.github.mlekodev.sentinel.common.captcha;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MapPaletteTest {

    @Test
    void hasAllVanillaColoursAndShades() {
        assertThat(MapPalette.SIZE).isEqualTo(62 * 4);
    }

    @Test
    void highShadeIsTheBaseColour() {
        // Grass (index 1) at HIGH (shade 2, multiplier 255).
        assertThat(MapPalette.rgb((byte) (1 * 4 + 2))).isEqualTo(0x7FB238);
    }

    @Test
    void otherShadesAreScaledWithIntegerDivision() {
        // Grass at LOWEST (shade 3, multiplier 135): 0x7F*135/255 = 67, 0xB2*135/255 = 94, 0x38*135/255 = 29.
        assertThat(MapPalette.rgb((byte) (1 * 4 + 3))).isEqualTo(67 << 16 | 94 << 8 | 29);
    }

    @Test
    void nearestReturnsExactMatchesAndNeverTransparent() {
        for (int i = 4; i < MapPalette.SIZE; i++) {
            final byte b = (byte) i;
            assertThat(MapPalette.rgb(MapPalette.nearest(MapPalette.rgb(b)))).isEqualTo(MapPalette.rgb(b));
        }
        assertThat(MapPalette.isTransparent(MapPalette.nearest(0x000000))).isFalse();
    }

    @Test
    void bytesAboveIndex31AreNegativeButStillValid() {
        final byte last = (byte) (MapPalette.SIZE - 1);
        assertThat(last).isNegative();
        assertThat(MapPalette.rgb(last)).isEqualTo(MapPalette.rgb((byte) (61 * 4 + 3)));
    }
}
