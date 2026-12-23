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

import io.github.mlekodev.sentinel.api.captcha.CaptchaChallenge;
import java.util.Locale;

/**
 * Accepts characters a player can honestly mistake for one the captcha drew.
 *
 * <p>{@link StrokeFont#ALPHABET} never draws S, 5, G, B, 8, O and the like, so a player who types one has seen the
 * character it resembles. Reading it that way gives a bot nothing: every answer still has exactly one meaning.
 */
public final class LookAlikes {

    private static final String TYPED = "S5GB8OQ0Z2";
    private static final String DRAWN = "99633DDD77";

    private LookAlikes() {}

    /** Whether {@code input} answers {@code challenge}, exactly or with look-alike characters. */
    public static boolean matches(final CaptchaChallenge challenge, final String input) {
        if (challenge.matches(input)) {
            return true;
        }
        // Counting answers are plain numbers, where a 5 really is a 5.
        if (challenge.promptKey().equals(CountingCaptcha.PROMPT) || !drawable(challenge.answer())) {
            return false;
        }
        return challenge.matches(replace(input));
    }

    private static boolean drawable(final String answer) {
        return !answer.isEmpty() && answer.chars().allMatch(c -> StrokeFont.contains((char) c));
    }

    private static String replace(final String input) {
        final StringBuilder result = new StringBuilder(input.toUpperCase(Locale.ROOT));
        for (int i = 0; i < result.length(); i++) {
            final int index = TYPED.indexOf(result.charAt(i));
            if (index >= 0) {
                result.setCharAt(i, DRAWN.charAt(index));
            }
        }
        return result.toString();
    }
}
