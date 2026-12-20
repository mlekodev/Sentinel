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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * The instruction behind one challenge: which characters to type and in which order, plus the text, colours and
 * marks that make the instruction answerable.
 *
 * <p>Every challenge combines a random {@link Selection} with a random reading order, so a solver has to understand
 * the prompt instead of transcribing the image. Colours are randomised even when the task ignores them, so colour
 * never leaks the answer on its own.
 */
public record CaptchaTask(
        Selection selection,
        boolean reverse,
        char[] text,
        byte[] inks,
        boolean[] marked,
        String answer,
        String promptKey,
        Map<String, String> args) {

    /** Which characters the player must type. */
    public enum Selection {
        ALL("all"),
        ONLY_COLOR("color"),
        EXCEPT_COLOR("not-color"),
        DIGITS("digits"),
        LETTERS("letters"),
        ODD("odd"),
        EVEN("even"),
        MARKED("marked");

        private final String id;

        Selection(final String id) {
            this.id = id;
        }

        /** Translation key of the prompt for this selection. */
        public String promptKey() {
            return "captcha.prompt.task." + this.id;
        }
    }

    public static final String ORDER_FORWARD = "captcha.order.forward";
    public static final String ORDER_REVERSE = "captcha.order.reverse";
    public static final String HINT_STATIC = "captcha.hint.static";
    public static final String HINT_TEMPORAL = "captcha.hint.temporal";

    static final String DIGIT_CHARS = "34679";
    static final String LETTER_CHARS = "ACDEFHJKMNPRTUVWXY";

    /** Every translation key a task prompt can reference. */
    public static List<String> translationKeys() {
        final List<String> keys = new ArrayList<>();
        for (final Selection selection : Selection.values()) {
            keys.add(selection.promptKey());
        }
        keys.addAll(List.of(ORDER_FORWARD, ORDER_REVERSE, HINT_STATIC, HINT_TEMPORAL));
        for (final NamedColor color : NamedColor.values()) {
            keys.add(color.translationKey());
        }
        return keys;
    }

    /**
     * Draws a random task.
     *
     * @param length number of characters shown, at least 4
     * @param background canvas background, used to pick readable colours
     * @param allowPlain whether "all characters, left to right" may be drawn
     * @param allowMarks whether the underlined-characters task may be drawn
     * @param hint translation key put in front of the prompt
     */
    static CaptchaTask plan(
            final int length,
            final byte background,
            final StyleProfile profile,
            final boolean allowPlain,
            final boolean allowMarks,
            final String hint,
            final RandomGenerator random) {
        if (length < 4) {
            throw new IllegalArgumentException("a task needs at least 4 characters");
        }
        final List<Selection> options = new ArrayList<>(Arrays.asList(Selection.values()));
        if (!allowMarks) {
            options.remove(Selection.MARKED);
        }
        final Selection selection = options.get(random.nextInt(options.size()));
        final boolean reverse = (selection == Selection.ALL && !allowPlain) || random.nextBoolean();

        final boolean[] target = new boolean[length];
        switch (selection) {
            case ALL -> Arrays.fill(target, true);
            case ODD, EVEN -> {
                for (int i = 0; i < length; i++) {
                    target[i] = (i % 2 == 0) == (selection == Selection.ODD);
                }
            }
            default -> pickSome(target, random);
        }

        final char[] text = new char[length];
        for (int i = 0; i < length; i++) {
            final String pool = switch (selection) {
                case DIGITS -> target[i] ? DIGIT_CHARS : LETTER_CHARS;
                case LETTERS -> target[i] ? LETTER_CHARS : DIGIT_CHARS;
                default -> StrokeFont.ALPHABET;
            };
            text[i] = pool.charAt(random.nextInt(pool.length()));
        }

        final List<NamedColor> readable = NamedColor.readableColors(background);
        final byte[] inks = new byte[length];
        final Map<String, String> args = new HashMap<>();
        args.put("order", reverse ? ORDER_REVERSE : ORDER_FORWARD);
        args.put("hint", hint);
        if (selection == Selection.ONLY_COLOR || selection == Selection.EXCEPT_COLOR) {
            if (readable.size() < 2) {
                throw new IllegalStateException("fewer than two named colours are readable on " + (background & 0xFF));
            }
            final NamedColor named = readable.get(random.nextInt(readable.size()));
            final List<NamedColor> others = new ArrayList<>(readable);
            others.remove(named);
            final boolean namedIsTarget = selection == Selection.ONLY_COLOR;
            for (int i = 0; i < length; i++) {
                inks[i] = target[i] == namedIsTarget
                        ? named.shade(random)
                        : others.get(random.nextInt(others.size())).shade(random);
            }
            args.put("ink", named.translationKey());
        } else if (!readable.isEmpty() && random.nextBoolean()) {
            // Colours mean nothing for this task; mixing them keeps colour from hinting at the answer.
            for (int i = 0; i < length; i++) {
                inks[i] = readable.get(random.nextInt(readable.size())).shade(random);
            }
        } else {
            Arrays.fill(inks, GlyphsCaptcha.readableInk(profile, background, random));
        }

        final boolean[] marked = selection == Selection.MARKED ? target.clone() : new boolean[length];
        final StringBuilder answer = new StringBuilder();
        for (int i = 0; i < length; i++) {
            if (target[i]) {
                answer.append(text[i]);
            }
        }
        if (reverse) {
            answer.reverse();
        }
        return new CaptchaTask(
                selection, reverse, text, inks, marked, answer.toString(), selection.promptKey(), Map.copyOf(args));
    }

    /** Marks between 2 and length - 2 random positions, so both targets and decoys always exist. */
    private static void pickSome(final boolean[] target, final RandomGenerator random) {
        final int count = 2 + random.nextInt(target.length - 3);
        final List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < target.length; i++) {
            positions.add(i);
        }
        for (int i = 0; i < count; i++) {
            target[positions.remove(random.nextInt(positions.size()))] = true;
        }
    }
}
