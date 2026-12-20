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
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * A rendered captcha: one or more animation frames, each made of map canvases, plus the prompt shown in chat
 * and the expected answer.
 *
 * <p>The prompt is a translation key with arguments. Arguments are inserted into the translated template as
 * MiniMessage tags, so a key like {@code captcha.prompt.glyphs.color} with {@code color -> "red"} renders as
 * "type only the red characters" in the player's language. Argument values that are themselves translation
 * keys (for example a colour name) are resolved by the platform before insertion.
 *
 * @param frames animation frames; each frame holds one or more 128x128 map canvases (map palette bytes)
 * @param frameDelayTicks ticks between frames, ignored for single-frame challenges
 * @param promptKey translation key of the instruction
 * @param promptArgs tag name to value, inserted into the translated instruction
 * @param answer the expected answer, compared ignoring case and whitespace
 */
public record CaptchaChallenge(
        List<List<byte[]>> frames,
        int frameDelayTicks,
        String promptKey,
        Map<String, String> promptArgs,
        String answer) {

    /** Width and height of a map canvas in pixels. */
    public static final int MAP_SIZE = 128;

    public CaptchaChallenge {
        frames = List.copyOf(frames);
        if (frames.isEmpty()) {
            throw new IllegalArgumentException("a challenge needs at least one frame");
        }
        final int canvases = frames.getFirst().size();
        for (final List<byte[]> frame : frames) {
            if (frame.isEmpty() || frame.size() != canvases) {
                throw new IllegalArgumentException("every frame needs the same, non-zero number of canvases");
            }
            for (final byte[] canvas : frame) {
                if (canvas.length != MAP_SIZE * MAP_SIZE) {
                    throw new IllegalArgumentException("map canvas must be 128x128");
                }
            }
        }
        if (frameDelayTicks < 1) {
            throw new IllegalArgumentException("frameDelayTicks must be positive");
        }
        Objects.requireNonNull(promptKey, "promptKey");
        promptArgs = Map.copyOf(promptArgs);
        Objects.requireNonNull(answer, "answer");
    }

    /** Creates a challenge whose prompt has no arguments. */
    public CaptchaChallenge(
            final List<List<byte[]>> frames, final int frameDelayTicks, final String promptKey, final String answer) {
        this(frames, frameDelayTicks, promptKey, Map.of(), answer);
    }

    /** Returns whether {@code input} is the expected answer, ignoring case and whitespace. */
    public boolean matches(final String input) {
        return normalize(input).equals(normalize(this.answer));
    }

    private static String normalize(final String value) {
        return value.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
