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
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class GlyphsCaptchaTest {

    private static final int RUNS = 300;

    private final GlyphsCaptcha generator = new GlyphsCaptcha();

    private CaptchaChallenge generate(final long serverSeed, final long challengeSeed, final double difficulty) {
        return this.generator.generate(new CaptchaStyle(serverSeed, difficulty), new SplittableRandom(challengeSeed));
    }

    @Test
    void sameSeedsGiveTheSameChallenge() {
        final CaptchaChallenge a = generate(42, 7, 0.5);
        final CaptchaChallenge b = generate(42, 7, 0.5);
        assertThat(a.answer()).isEqualTo(b.answer());
        assertThat(a.promptKey()).isEqualTo(b.promptKey());
        assertThat(a.promptArgs()).isEqualTo(b.promptArgs());
        assertThat(a.frames().getFirst().getFirst())
                .isEqualTo(b.frames().getFirst().getFirst());
    }

    @Test
    void differentServersRenderTheSameChallengeDifferently() {
        final byte[] a = generate(1, 7, 0.5).frames().getFirst().getFirst();
        final byte[] b = generate(2, 7, 0.5).frames().getFirst().getFirst();
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void neverWritesTransparentPixels() {
        for (int i = 0; i < RUNS; i++) {
            for (final byte pixel :
                    generate(i, i * 31L, i % 11 / 10.0).frames().getFirst().getFirst()) {
                assertThat(MapPalette.isTransparent(pixel)).isFalse();
            }
        }
    }

    @Test
    void alwaysGivesATaskAndNeverPlainLeftToRight() {
        final Set<String> seen = new HashSet<>();
        for (int i = 0; i < RUNS; i++) {
            final CaptchaChallenge challenge = generate(99, i, i % 11 / 10.0);
            final String order = challenge.promptArgs().get("order");
            assertThat(challenge.promptKey()).startsWith("captcha.prompt.task.");
            assertThat(challenge.promptKey().equals(CaptchaTask.Selection.ALL.promptKey())
                            && CaptchaTask.ORDER_FORWARD.equals(order))
                    .as("plain left-to-right task")
                    .isFalse();
            assertThat(challenge.answer()).hasSizeGreaterThanOrEqualTo(2);
            for (final char c : challenge.answer().toCharArray()) {
                assertThat(StrokeFont.ALPHABET).contains(String.valueOf(c));
            }
            seen.add(challenge.promptKey() + "/" + order);
        }
        // Eight selections in two orders, minus the forbidden plain one.
        assertThat(seen).hasSize(CaptchaTask.Selection.values().length * 2 - 1);
    }

    @Test
    void textStaysInsideTheMarginAtMaximumDifficulty() {
        final float tolerance = 0.01f;
        for (int run = 0; run < RUNS; run++) {
            final SplittableRandom random = new SplittableRandom(run);
            final StyleProfile profile = StyleProfile.of(run);
            final char[] text = new char[4 + random.nextInt(3)];
            for (int i = 0; i < text.length; i++) {
                text[i] = StrokeFont.ALPHABET.charAt(random.nextInt(StrokeFont.ALPHABET.length()));
            }
            final byte[] inks = new byte[text.length];
            Arrays.fill(inks, (byte) 34);
            final GlyphsCaptcha.Warp warp = GlyphsCaptcha.Warp.random(profile, 1.0, random);
            for (final GlyphsCaptcha.Stroke stroke : GlyphsCaptcha.layoutText(profile, text, inks, 1.0, warp, random)) {
                final float r = Math.max(0.5f, stroke.width() / 2f);
                for (final float value : stroke.points()) {
                    assertThat(value - r).isGreaterThanOrEqualTo(GlyphsCaptcha.MARGIN - tolerance);
                    assertThat(value + r).isLessThanOrEqualTo(MapCanvas.SIZE - GlyphsCaptcha.MARGIN + tolerance);
                }
            }
        }
    }

    @Test
    void answerLengthStaysReadableAtMaximumDifficulty() {
        for (int i = 0; i < RUNS; i++) {
            assertThat(generate(7, i, 1.0).answer().length()).isLessThanOrEqualTo(6);
        }
    }

    @Test
    void answersRarelyRepeat() {
        final Set<String> answers = new HashSet<>();
        for (int i = 0; i < RUNS; i++) {
            answers.add(generate(5, i, 0.5).answer());
        }
        assertThat(answers).hasSizeGreaterThan(RUNS * 85 / 100);
    }

    @Test
    void everyProfileBackgroundHasTwoReadableNamedColours() {
        for (long seed = 0; seed < 50; seed++) {
            for (final byte background : StyleProfile.of(seed).backgrounds()) {
                assertThat(NamedColor.readableColors(background))
                        .as("named colours on %d", background & 0xFF)
                        .hasSizeGreaterThanOrEqualTo(2);
            }
        }
    }
}
