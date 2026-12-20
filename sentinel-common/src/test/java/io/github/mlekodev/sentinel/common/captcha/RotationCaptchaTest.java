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
import io.github.mlekodev.sentinel.api.captcha.CaptchaStyle;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class RotationCaptchaTest {

    private static final int RUNS = 1_000;

    @Test
    void uprightAndTiltedPicturesAreClearlyApart() {
        final Set<String> answers = new HashSet<>();
        for (long seed = 0; seed < RUNS; seed++) {
            final RotationCaptcha.Scene scene = RotationCaptcha.plan(new SplittableRandom(seed));
            assertThat(scene.slots()).hasSize(RotationCaptcha.SLOTS);
            final Set<Character> labels = new HashSet<>();
            int upright = 0;
            for (final RotationCaptcha.Slot slot : scene.slots()) {
                labels.add(slot.label());
                assertThat(CaptchaTask.LETTER_CHARS).contains(String.valueOf(slot.label()));
                if (slot.upright()) {
                    upright++;
                    assertThat(Math.abs(slot.angle())).isLessThanOrEqualTo(RotationCaptcha.UPRIGHT_JITTER);
                } else {
                    final float a = slot.angle();
                    assertThat(a >= RotationCaptcha.MIN_TILT && a <= 180 - RotationCaptcha.MIN_TILT
                                    || a >= 180 + RotationCaptcha.MIN_TILT && a <= 360 - RotationCaptcha.MIN_TILT)
                            .as("sideways tilt %s", a)
                            .isTrue();
                }
            }
            assertThat(labels).hasSize(RotationCaptcha.SLOTS);
            assertThat(upright).isBetween(1, 3).isEqualTo(scene.answer().length());
            answers.add(scene.answer().length() + ":" + uprightMask(scene));
        }
        // Every way to pick one to three of six pictures shows up: 6 + 15 + 20.
        assertThat(answers).hasSize(41);
    }

    @Test
    void rendersDeterministicOpaqueMaps() {
        final RotationCaptcha generator = new RotationCaptcha();
        for (int i = 0; i < 200; i++) {
            final CaptchaChallenge a = generator.generate(new CaptchaStyle(i, 1.0), new SplittableRandom(i));
            final CaptchaChallenge b = generator.generate(new CaptchaStyle(i, 1.0), new SplittableRandom(i));
            assertThat(a.frames().getFirst().getFirst())
                    .isEqualTo(b.frames().getFirst().getFirst());
            assertThat(a.promptKey()).isEqualTo(RotationCaptcha.PROMPT);
            assertThat(a.promptArgs().get("object")).startsWith("captcha.object.");
            for (final byte pixel : a.frames().getFirst().getFirst()) {
                assertThat(MapPalette.isTransparent(pixel)).isFalse();
            }
        }
    }

    private static String uprightMask(final RotationCaptcha.Scene scene) {
        final StringBuilder mask = new StringBuilder();
        for (final RotationCaptcha.Slot slot : scene.slots()) {
            mask.append(slot.upright() ? '1' : '0');
        }
        return mask.toString();
    }
}
