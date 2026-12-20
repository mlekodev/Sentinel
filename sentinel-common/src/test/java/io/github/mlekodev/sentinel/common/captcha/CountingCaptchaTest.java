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
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class CountingCaptchaTest {

    private static final int RUNS = 300;

    @Test
    void answerMatchesTheShapesOnTheMap() {
        for (long seed = 0; seed < RUNS; seed++) {
            final StyleProfile profile = StyleProfile.of(seed % 50);
            final SplittableRandom random = new SplittableRandom(seed);
            final byte background = profile.backgrounds()
                    .get(random.nextInt(profile.backgrounds().size()));
            final CountingCaptcha.Scene scene = CountingCaptcha.plan(background, seed % 11 / 10.0, random);
            int a = 0;
            int b = 0;
            for (final CountingCaptcha.Item item : scene.items()) {
                a += item.color() == scene.colorA() && item.shape() == scene.shapeA() ? 1 : 0;
                b += item.color() == scene.colorB() && item.shape() == scene.shapeB() ? 1 : 0;
            }
            assertThat(a).isEqualTo(scene.countA()).isBetween(1, CountingCaptcha.MAX_COUNT);
            assertThat(b).isEqualTo(scene.countB()).isBetween(1, CountingCaptcha.MAX_COUNT);
            assertThat(scene.items().size()).isGreaterThan(a + b);
            assertThat(scene.answer()).isEqualTo("" + a + b);
        }
    }

    @Test
    void shapesNeverOverlap() {
        for (long seed = 0; seed < RUNS; seed++) {
            final SplittableRandom random = new SplittableRandom(seed);
            final byte background = StyleProfile.of(seed % 50).backgrounds().getFirst();
            final List<CountingCaptcha.Item> items =
                    CountingCaptcha.plan(background, 1.0, random).items();
            for (int i = 0; i < items.size(); i++) {
                for (int j = i + 1; j < items.size(); j++) {
                    final double distance = Math.hypot(
                            items.get(i).x() - items.get(j).x(),
                            items.get(i).y() - items.get(j).y());
                    assertThat(distance).isGreaterThanOrEqualTo(2 * CountingCaptcha.MAX_EXTENT - 0.01);
                }
            }
        }
    }

    @Test
    void rendersDeterministicOpaqueMaps() {
        final CountingCaptcha generator = new CountingCaptcha();
        final Set<String> answers = new HashSet<>();
        for (int i = 0; i < RUNS; i++) {
            final CaptchaChallenge challenge =
                    generator.generate(new CaptchaStyle(i, 1.0), new SplittableRandom(i * 13L));
            final CaptchaChallenge again = generator.generate(new CaptchaStyle(i, 1.0), new SplittableRandom(i * 13L));
            assertThat(challenge.frames().getFirst().getFirst())
                    .isEqualTo(again.frames().getFirst().getFirst());
            assertThat(challenge.promptKey()).isEqualTo(CountingCaptcha.PROMPT);
            assertThat(challenge.promptArgs()).containsKeys("hint", "ink-a", "shape-a", "ink-b", "shape-b");
            assertThat(challenge.answer()).matches("[1-6][1-6]");
            for (final byte pixel : challenge.frames().getFirst().getFirst()) {
                assertThat(MapPalette.isTransparent(pixel)).isFalse();
            }
            answers.add(challenge.answer());
        }
        assertThat(answers).hasSizeGreaterThan(25);
    }

    @Test
    void fillsPolygons() {
        final MapCanvas canvas = new MapCanvas((byte) 119);
        canvas.polygon(new float[] {10, 10, 30, 10, 20, 30}, (byte) 34);
        assertThat(canvas.get(20, 15)).isEqualTo((byte) 34);
        assertThat(canvas.get(5, 5)).isEqualTo((byte) 119);
    }
}
