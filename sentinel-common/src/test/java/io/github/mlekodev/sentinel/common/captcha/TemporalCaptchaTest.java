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
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class TemporalCaptchaTest {

    private static final int RUNS = 200;

    private final TemporalCaptcha generator = new TemporalCaptcha();

    private CaptchaChallenge generate(final long serverSeed, final long challengeSeed, final double difficulty) {
        return this.generator.generate(new CaptchaStyle(serverSeed, difficulty), new SplittableRandom(challengeSeed));
    }

    @Test
    void scheduleShowsEveryCharacterButNeverAllAtOnce() {
        final SplittableRandom random = new SplittableRandom(1);
        for (int run = 0; run < 2_000; run++) {
            final int length = 4 + random.nextInt(3);
            final int frames = 6 + random.nextInt(5);
            final boolean[][] visible = TemporalCaptcha.schedule(length, frames, random);
            final int[] shown = new int[length];
            for (final boolean[] frame : visible) {
                int inFrame = 0;
                for (int i = 0; i < length; i++) {
                    if (frame[i]) {
                        inFrame++;
                        shown[i]++;
                    }
                }
                assertThat(inFrame).isLessThanOrEqualTo(length / 2);
            }
            for (final int count : shown) {
                assertThat(count).isEqualTo(TemporalCaptcha.RUN);
            }
        }
    }

    @Test
    void sameSeedsGiveTheSameAnimation() {
        final CaptchaChallenge a = generate(3, 9, 0.5);
        final CaptchaChallenge b = generate(3, 9, 0.5);
        assertThat(a.answer()).isEqualTo(b.answer());
        assertThat(a.frames()).hasSameSizeAs(b.frames());
        for (int f = 0; f < a.frames().size(); f++) {
            assertThat(a.frames().get(f).getFirst()).isEqualTo(b.frames().get(f).getFirst());
        }
    }

    @Test
    void producesAnAnimationWithValidAnswers() {
        for (int i = 0; i < RUNS; i++) {
            final CaptchaChallenge challenge = generate(i, i * 17L, i % 11 / 10.0);
            assertThat(challenge.frames()).hasSizeGreaterThanOrEqualTo(6);
            assertThat(challenge.frameDelayTicks()).isEqualTo(TemporalCaptcha.FRAME_DELAY_TICKS);
            assertThat(challenge.promptKey()).startsWith("captcha.prompt.task.");
            assertThat(challenge.answer()).hasSizeBetween(2, 6);
            for (final char c : challenge.answer().toCharArray()) {
                assertThat(StrokeFont.ALPHABET).contains(String.valueOf(c));
            }
            final List<List<byte[]>> frames = challenge.frames();
            for (final List<byte[]> frame : frames) {
                for (final byte pixel : frame.getFirst()) {
                    assertThat(MapPalette.isTransparent(pixel)).isFalse();
                }
            }
            assertThat(frames.get(0).getFirst()).isNotEqualTo(frames.get(1).getFirst());
        }
    }
}
