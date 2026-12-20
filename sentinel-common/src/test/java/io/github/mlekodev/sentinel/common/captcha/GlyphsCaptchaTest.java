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
    void usesEveryInstructionAndValidAnswers() {
        final Set<String> prompts = new HashSet<>();
        for (int i = 0; i < RUNS; i++) {
            final CaptchaChallenge challenge = generate(99, i, i % 11 / 10.0);
            prompts.add(challenge.promptKey());
            assertThat(challenge.answer()).isNotEmpty();
            for (final char c : challenge.answer().toCharArray()) {
                assertThat(StrokeFont.ALPHABET).contains(String.valueOf(c));
            }
            if (challenge.promptKey().equals(GlyphsCaptcha.PROMPT_COLOR)) {
                assertThat(challenge.answer()).hasSizeGreaterThanOrEqualTo(2);
                assertThat(challenge.promptArgs()).containsKey("ink");
                assertThat(challenge.promptArgs().get("ink")).startsWith("captcha.color.");
            } else {
                assertThat(challenge.promptArgs()).isEmpty();
            }
        }
        assertThat(prompts)
                .containsExactlyInAnyOrder(
                        GlyphsCaptcha.PROMPT_PLAIN, GlyphsCaptcha.PROMPT_REVERSE, GlyphsCaptcha.PROMPT_COLOR);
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
            java.util.Arrays.fill(inks, (byte) 34);
            final GlyphsCaptcha.Warp warp = GlyphsCaptcha.Warp.random(profile, 1.0, random);
            for (final GlyphsCaptcha.Stroke stroke : GlyphsCaptcha.layoutText(profile, text, inks, 1.0, warp, random)) {
                final float r = Math.max(0.5f, stroke.width() / 2f);
                final float[] p = stroke.points();
                for (int i = 0; i < p.length; i++) {
                    assertThat(p[i] - r).isGreaterThanOrEqualTo(GlyphsCaptcha.MARGIN - tolerance);
                    assertThat(p[i] + r).isLessThanOrEqualTo(MapCanvas.SIZE - GlyphsCaptcha.MARGIN + tolerance);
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
    void answersAreRarelyRepeated() {
        final Set<String> answers = new HashSet<>();
        for (int i = 0; i < RUNS; i++) {
            answers.add(generate(5, i, 0.5).answer());
        }
        assertThat(answers).hasSizeGreaterThan(RUNS * 95 / 100);
    }

    @Test
    void everyNamedColourIsReadableOnSomeProfileBackground() {
        for (long seed = 0; seed < 50; seed++) {
            for (final byte background : StyleProfile.of(seed).backgrounds()) {
                int readable = 0;
                for (final NamedColor color : NamedColor.values()) {
                    readable += color.readableOn(background) ? 1 : 0;
                }
                assertThat(readable)
                        .as("named colours on %d", background & 0xFF)
                        .isGreaterThanOrEqualTo(2);
            }
        }
    }
}
