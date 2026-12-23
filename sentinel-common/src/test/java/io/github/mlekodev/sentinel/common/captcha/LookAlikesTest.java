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

import io.github.mlekodev.sentinel.api.captcha.CaptchaChallenge;
import java.util.List;
import org.junit.jupiter.api.Test;

class LookAlikesTest {

    private static CaptchaChallenge challenge(final String answer) {
        return new CaptchaChallenge(List.of(List.of(new byte[128 * 128])), 1, "key", answer);
    }

    @Test
    void readsCharactersTheCaptchaNeverDraws() {
        assertThat(LookAlikes.matches(challenge("9P9"), "SPS")).isTrue();
        assertThat(LookAlikes.matches(challenge("9P9"), "5p9")).isTrue();
        assertThat(LookAlikes.matches(challenge("63D"), "GBO")).isTrue();
        assertThat(LookAlikes.matches(challenge("7KURTD"), "7kurtd")).isTrue();
    }

    @Test
    void keepsDifferentDrawnCharactersApart() {
        assertThat(LookAlikes.matches(challenge("9P9"), "6P6")).isFalse();
        assertThat(LookAlikes.matches(challenge("63D"), "93D")).isFalse();
        assertThat(LookAlikes.matches(challenge("RK"), "RX")).isFalse();
    }

    @Test
    void leavesCountingAnswersAlone() {
        final CaptchaChallenge counting =
                new CaptchaChallenge(List.of(List.of(new byte[128 * 128])), 1, CountingCaptcha.PROMPT, "36");
        assertThat(LookAlikes.matches(counting, "8 6")).isFalse();
        assertThat(LookAlikes.matches(counting, "3 G")).isFalse();
        assertThat(LookAlikes.matches(counting, "3 6")).isTrue();
    }

    @Test
    void neverReplacesACharacterTheFontDraws() {
        for (final char typed : "S5GB8OQ0Z2".toCharArray()) {
            assertThat(StrokeFont.contains(typed)).isFalse();
        }
    }
}
