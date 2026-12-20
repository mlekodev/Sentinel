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
package io.github.mlekodev.sentinel.api.captcha;

import java.util.List;
import java.util.Objects;

/**
 * A rendered captcha ready to be shown on one or more maps.
 *
 * @param frames animation frames; each frame holds one or more 128×128 map canvases
 * @param frameDelayTicks ticks between frames; ignored for single-frame challenges
 * @param promptKey translation key describing the task to the player
 * @param answer the expected answer, compared by {@link #matches(String)}
 */
public record CaptchaChallenge(List<List<byte[]>> frames, int frameDelayTicks, String promptKey, String answer) {

    public static final int MAP_SIZE = 128;

    public CaptchaChallenge {
        frames = List.copyOf(frames);
        if (frames.isEmpty()) {
            throw new IllegalArgumentException("a challenge needs at least one frame");
        }
        for (final List<byte[]> frame : frames) {
            for (final byte[] canvas : frame) {
                if (canvas.length != MAP_SIZE * MAP_SIZE) {
                    throw new IllegalArgumentException("map canvas must be 128x128");
                }
            }
        }
        Objects.requireNonNull(promptKey, "promptKey");
        Objects.requireNonNull(answer, "answer");
    }

    /** Case- and whitespace-insensitive comparison of a player's answer. */
    public boolean matches(final String input) {
        return normalize(input).equals(normalize(this.answer));
    }

    private static String normalize(final String value) {
        return value.strip().replace(" ", "").toLowerCase(java.util.Locale.ROOT);
    }
}
