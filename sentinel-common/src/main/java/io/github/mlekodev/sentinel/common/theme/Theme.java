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
package io.github.mlekodev.sentinel.common.theme;

/**
 * Sentinel's visual identity: a red, high-contrast palette exposed as MiniMessage tags.
 *
 * <p>Translation files reference these through the {@code <primary>}, {@code <accent>}, ...
 * placeholders rather than hard-coded hex values, so the whole look can change in one place.
 */
public enum Theme {
    /** Main brand red. */
    PRIMARY("primary", "#E5383B"),
    /** Darker red for emphasis and borders. */
    ACCENT("accent", "#BA181B"),
    /** Deep red for backgrounds and gradients. */
    DEEP("deep", "#660708"),
    /** Readable body text. */
    TEXT("text", "#F5F3F4"),
    /** Secondary, de-emphasised text. */
    MUTED("muted", "#B1A7A6"),
    /** Positive outcomes (verification passed). */
    SUCCESS("success", "#52B788");

    private final String tag;
    private final String hex;

    Theme(final String tag, final String hex) {
        this.tag = tag;
        this.hex = hex;
    }

    /** Name of the MiniMessage tag that resolves to this colour, e.g. {@code primary}. */
    public String tag() {
        return this.tag;
    }

    /** Colour as {@code #RRGGBB}. */
    public String hex() {
        return this.hex;
    }

    /** The wordmark, white fading into brand red like the banner. */
    public static String wordmark() {
        return "<gradient:#FFFFFF:" + PRIMARY.hex + "><bold>SENTINEL</bold></gradient>";
    }
}
