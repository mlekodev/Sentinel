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

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class CaptchaTaskTest {

    private static final int RUNS = 3_000;

    private static CaptchaTask plan(final long seed, final boolean allowPlain, final boolean allowMarks) {
        final SplittableRandom random = new SplittableRandom(seed);
        final StyleProfile profile = StyleProfile.of(seed % 50);
        final byte background =
                profile.backgrounds().get(random.nextInt(profile.backgrounds().size()));
        return CaptchaTask.plan(
                4 + random.nextInt(3), background, profile, allowPlain, allowMarks, CaptchaTask.HINT_STATIC, random);
    }

    @Test
    void answerFollowsTheInstruction() {
        for (long seed = 0; seed < RUNS; seed++) {
            final CaptchaTask task = plan(seed, true, true);
            final boolean[] expected = expectedTargets(task);
            final StringBuilder answer = new StringBuilder();
            for (int i = 0; i < expected.length; i++) {
                if (expected[i]) {
                    answer.append(task.text()[i]);
                }
            }
            if (task.reverse()) {
                answer.reverse();
            }
            assertThat(task.answer()).as("task %s", task.selection()).isEqualTo(answer.toString());
            if (task.selection() != CaptchaTask.Selection.ALL) {
                assertThat(task.answer().length()).isBetween(2, task.text().length - 1);
            }
        }
    }

    @Test
    void neverAsksForPlainLeftToRightWhenForbidden() {
        for (long seed = 0; seed < RUNS; seed++) {
            final CaptchaTask task = plan(seed, false, true);
            assertThat(task.selection() == CaptchaTask.Selection.ALL && !task.reverse())
                    .isFalse();
        }
    }

    @Test
    void drawsEveryInstructionInBothOrders() {
        final Set<String> seen = new HashSet<>();
        for (long seed = 0; seed < RUNS; seed++) {
            final CaptchaTask task = plan(seed, true, true);
            seen.add(task.selection() + "/" + task.reverse());
        }
        assertThat(seen).hasSize(CaptchaTask.Selection.values().length * 2);
    }

    @Test
    void omitsMarksWhenNotAllowed() {
        for (long seed = 0; seed < RUNS; seed++) {
            final CaptchaTask task = plan(seed, true, false);
            assertThat(task.selection()).isNotEqualTo(CaptchaTask.Selection.MARKED);
            for (final boolean mark : task.marked()) {
                assertThat(mark).isFalse();
            }
        }
    }

    @Test
    void promptCarriesOrderHintAndColour() {
        for (long seed = 0; seed < RUNS; seed++) {
            final CaptchaTask task = plan(seed, true, true);
            assertThat(task.promptKey()).isEqualTo(task.selection().promptKey());
            assertThat(task.args()).containsKeys("order", "hint");
            final boolean colour = task.selection() == CaptchaTask.Selection.ONLY_COLOR
                    || task.selection() == CaptchaTask.Selection.EXCEPT_COLOR;
            assertThat(task.args().containsKey("ink")).isEqualTo(colour);
        }
    }

    @Test
    void digitsAndLettersCoverTheAlphabet() {
        final char[] split = (CaptchaTask.DIGIT_CHARS + CaptchaTask.LETTER_CHARS).toCharArray();
        final char[] alphabet = StrokeFont.ALPHABET.toCharArray();
        Arrays.sort(split);
        Arrays.sort(alphabet);
        assertThat(split).isEqualTo(alphabet);
    }

    private static boolean[] expectedTargets(final CaptchaTask task) {
        final int length = task.text().length;
        final boolean[] target = new boolean[length];
        for (int i = 0; i < length; i++) {
            final char c = task.text()[i];
            target[i] = switch (task.selection()) {
                case ALL -> true;
                case ODD -> i % 2 == 0;
                case EVEN -> i % 2 == 1;
                case DIGITS -> CaptchaTask.DIGIT_CHARS.indexOf(c) >= 0;
                case LETTERS -> CaptchaTask.LETTER_CHARS.indexOf(c) >= 0;
                case MARKED -> task.marked()[i];
                case ONLY_COLOR, EXCEPT_COLOR -> {
                    final NamedColor named = Arrays.stream(NamedColor.values())
                            .filter(color ->
                                    color.translationKey().equals(task.args().get("ink")))
                            .findFirst()
                            .orElseThrow();
                    yield named.matches(task.inks()[i]) == (task.selection() == CaptchaTask.Selection.ONLY_COLOR);
                }
            };
        }
        return target;
    }
}
