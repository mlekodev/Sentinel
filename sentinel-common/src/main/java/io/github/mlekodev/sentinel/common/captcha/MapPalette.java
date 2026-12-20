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

/**
 * The vanilla map colour palette.
 *
 * <p>A map pixel is one byte: {@code colourIndex * 4 + shade}. The 62 base colours and the four
 * shade multipliers below were extracted from the 1.20.6 client's {@code MapColor} bytecode and
 * are identical in 1.21.11. Colour index 0 is transparent and never used for drawing.
 */
public final class MapPalette {

    /** Base colours by index, as RGB. */
    private static final int[] BASE = {
        0x000000, 0x7FB238, 0xF7E9A3, 0xC7C7C7, 0xFF0000, 0xA0A0FF, 0xA7A7A7, 0x007C00, 0xFFFFFF, 0xA4A8B8, 0x976D4D,
        0x707070, 0x4040FF, 0x8F7748, 0xFFFCF5, 0xD87F33, 0xB24CD8, 0x6699D8, 0xE5E533, 0x7FCC19, 0xF27FA5, 0x4C4C4C,
        0x999999, 0x4C7F99, 0x7F3FB2, 0x334CB2, 0x664C33, 0x667F33, 0x993333, 0x191919, 0xFAEE4D, 0x5CDBD5, 0x4A80FF,
        0x00D93A, 0x815631, 0x700200, 0xD1B1A1, 0x9F5224, 0x95576C, 0x706C8A, 0xBA8524, 0x677535, 0xA04D4E, 0x392923,
        0x876B62, 0x575C5C, 0x7A4958, 0x4C3E5C, 0x4C3223, 0x4C522A, 0x8E3C2E, 0x251610, 0xBD3031, 0x943F61, 0x5C191D,
        0x167E86, 0x3A8E8C, 0x562C3E, 0x14B485, 0x646464, 0xD8AF93, 0x7FA796
    };

    /** Shade multipliers out of 255: LOW, NORMAL, HIGH, LOWEST. */
    private static final int[] SHADES = {180, 220, 255, 135};

    /** Number of drawable map bytes, transparent ones included. */
    public static final int SIZE = BASE.length * SHADES.length;

    private static final int[] RGB = new int[SIZE];

    static {
        for (int index = 0; index < BASE.length; index++) {
            for (int shade = 0; shade < SHADES.length; shade++) {
                final int base = BASE[index];
                final int multiplier = SHADES[shade];
                final int r = (base >> 16 & 0xFF) * multiplier / 255;
                final int g = (base >> 8 & 0xFF) * multiplier / 255;
                final int b = (base & 0xFF) * multiplier / 255;
                RGB[index * 4 + shade] = r << 16 | g << 8 | b;
            }
        }
    }

    private MapPalette() {}

    /** RGB shown by the client for a map byte. */
    public static int rgb(final byte mapByte) {
        return RGB[mapByte & 0xFF];
    }

    public static boolean isTransparent(final byte mapByte) {
        return (mapByte & 0xFF) < 4;
    }

    /** The opaque map byte whose displayed colour is closest to {@code rgb}. */
    public static byte nearest(final int rgb) {
        final int r = rgb >> 16 & 0xFF;
        final int g = rgb >> 8 & 0xFF;
        final int b = rgb & 0xFF;
        int best = 4;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 4; i < SIZE; i++) {
            final int dr = (RGB[i] >> 16 & 0xFF) - r;
            final int dg = (RGB[i] >> 8 & 0xFF) - g;
            final int db = (RGB[i] & 0xFF) - b;
            // Weighted towards green, where the eye is most sensitive.
            final long distance = 2L * dr * dr + 4L * dg * dg + 3L * db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return (byte) best;
    }
}
