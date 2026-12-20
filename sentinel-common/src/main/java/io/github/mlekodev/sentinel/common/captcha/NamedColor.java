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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

/**
 * Colours a player can name in chat. Each maps to a map palette base colour with clearly distinct hue, so "type
 * only the red characters" is unambiguous for a human while the exact shade still varies per challenge.
 */
public enum NamedColor {
    RED(4),
    BLUE(12),
    GREEN(7),
    YELLOW(18),
    PURPLE(16),
    CYAN(31),
    WHITE(8),
    BLACK(29);

    /** Brightness rows used for named colours: only the two brightest (220, 255) keep hues distinct. */
    private static final int[] SHADE_ROWS = {1, 2};

    private final int base;

    NamedColor(final int base) {
        this.base = base;
    }

    /** Translation key of the colour name, for example {@code captcha.color.red}. */
    public String translationKey() {
        return "captcha.color." + name().toLowerCase(Locale.ROOT);
    }

    /** Translation key of the colour as used in counting questions (inflected in some languages). */
    public String countKey() {
        return "captcha.count-color." + name().toLowerCase(Locale.ROOT);
    }

    /** Returns one palette byte of this colour, picking a random brightness row. */
    public byte shade(final RandomGenerator random) {
        return (byte) (this.base * 4 + SHADE_ROWS[random.nextInt(SHADE_ROWS.length)]);
    }

    /** Returns whether every shade this colour can produce is readable on {@code background}. */
    public boolean readableOn(final byte background) {
        for (final int row : SHADE_ROWS) {
            if (!StyleProfile.readable((byte) (this.base * 4 + row), background)) {
                return false;
            }
        }
        return true;
    }

    /** Returns whether {@code color} is one of this colour's palette shades. */
    public boolean matches(final byte color) {
        return (color & 0xFF) / 4 == this.base;
    }

    /** Returns every named colour whose shades are all readable on {@code background}. */
    public static List<NamedColor> readableColors(final byte background) {
        final List<NamedColor> readable = new ArrayList<>();
        for (final NamedColor color : values()) {
            if (color.readableOn(background)) {
                readable.add(color);
            }
        }
        return readable;
    }

    /**
     * Picks two different colours that are both readable on {@code background}. The first is the target colour.
     *
     * @throws IllegalStateException if fewer than two colours are readable on the background
     */
    public static NamedColor[] distinctPair(final byte background, final RandomGenerator random) {
        final List<NamedColor> readable = new ArrayList<>();
        for (final NamedColor color : values()) {
            if (color.readableOn(background)) {
                readable.add(color);
            }
        }
        if (readable.size() < 2) {
            throw new IllegalStateException("fewer than two named colours are readable on " + (background & 0xFF));
        }
        final NamedColor first = readable.remove(random.nextInt(readable.size()));
        final NamedColor second = readable.get(random.nextInt(readable.size()));
        return new NamedColor[] {first, second};
    }
}
