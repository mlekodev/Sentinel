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
 * Sentinel's visual identity in chat, taken from the website's design tokens (website/DESIGN.md):
 * a neutral grey ramp with off-white emphasis and one red accent, the checkpoint block from the logo.
 *
 * <p>Translation files reference these through the {@code <primary>}, {@code <accent>}, ...
 * placeholders rather than hard-coded hex values, so the whole look can change in one place.
 * Tag names stay stable so server owners' own translations keep working.
 */
public enum Theme {
    /** Emphasis: values, names and the words a player has to act on. DESIGN.md on-surface. */
    PRIMARY("primary", "#F5F5F5"),
    /** The only colour: bans, attack mode and the logo block. DESIGN.md tertiary. */
    ACCENT("accent", "#DC181B"),
    /** Separators and punctuation that should recede. DESIGN.md outline. */
    DEEP("deep", "#525252"),
    /** Body text, one step below emphasis so {@code <primary>} still stands out. */
    TEXT("text", "#D4D4D4"),
    /** Secondary text. DESIGN.md on-surface-variant. */
    MUTED("muted", "#A3A3A3"),
    /** Positive outcomes. Kept as a tag for existing translations; renders as emphasis, not green. */
    SUCCESS("success", "#F5F5F5");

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

    /**
     * The wordmark: the name in Unicode small capitals (renders in the default font, no resource pack needed),
     * off-white and followed by the red block, as in the logo.
     */
    public static String wordmark() {
        return "<" + PRIMARY.hex + ">ꜱᴇɴᴛɪɴᴇʟ</" + PRIMARY.hex + "><" + ACCENT.hex + ">■</" + ACCENT.hex + ">";
    }
}
