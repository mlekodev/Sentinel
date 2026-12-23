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
package io.github.mlekodev.sentinel.common.detection;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Scores nicknames of joining players and finds waves of names made by the same generator.
 *
 * <p>A single odd-looking name only adds a small risk, below the default alert threshold, because plenty of real
 * players have strange names. High risk needs a pattern across recent joins: several names with the same shape
 * (letters, digits and underscores in the same places) that also share a prefix or suffix, such as
 * {@code Bot_1234, Bot_5521, Bot_9013}, or several random-looking names with the same shape ignoring case.
 *
 * <p>Not thread-safe: call it from one thread.
 */
public final class NicknameDetector {

    /** Risk of one random-looking name on its own. */
    static final double RANDOM_RISK = 0.3;

    /** Risk of every name in a generated series. */
    static final double SERIES_RISK = 0.75;

    /** Shortest shared part in front of the digits that ties a series together. */
    static final int STEM = 3;

    /** Fewest digits a generated name ends with; real players often add one or two, such as a birth year. */
    static final int DIGITS = 3;

    /** Joins further apart than this are unrelated. */
    static final Duration MAX_AGE = Duration.ofSeconds(60);

    /** Random-looking names with one shape needed for a random-burst series. */
    static final int RANDOM_BURST = 4;

    /** Outcome for one joining player. */
    public record Result(double risk, List<String> reasons, Set<UUID> series) {
        static final Result CLEAN = new Result(0.0, List.of(), Set.of());
    }

    private record Join(UUID player, String name, String shape, String coarse, boolean random, Instant time) {}

    private final Deque<Join> recent = new ArrayDeque<>();
    private final int window;
    private final int seriesSize;

    /**
     * @param window recent joins kept for comparison, at least 2
     * @param seriesSize names sharing shape and affix that form a series, at least 2
     */
    public NicknameDetector(final int window, final int seriesSize) {
        if (window < 2 || seriesSize < 2) {
            throw new IllegalArgumentException("window and seriesSize must be at least 2");
        }
        this.window = window;
        this.seriesSize = seriesSize;
    }

    /** Records a join and scores it. {@code series} lists every player in the series the name belongs to. */
    public Result observe(final UUID player, final String name) {
        return observe(player, name, Instant.now());
    }

    /** As {@link #observe(UUID, String)}, at a given time. */
    Result observe(final UUID player, final String name, final Instant now) {
        final Instant oldest = now.minus(MAX_AGE);
        this.recent.removeIf(join -> join.time().isBefore(oldest));
        final String shape = shape(name);
        final Join join = new Join(player, name, shape, coarse(shape), looksRandom(name), now);
        final Set<UUID> affixSeries = new LinkedHashSet<>();
        final Set<UUID> randomSeries = new LinkedHashSet<>();
        affixSeries.add(player);
        randomSeries.add(player);
        for (final Join other : this.recent) {
            if (other.player().equals(player)) {
                continue;
            }
            if ((other.shape().equals(join.shape()) && sharesStem(other.name(), name))
                    || sharesRandomTail(other.name(), name)) {
                affixSeries.add(other.player());
            }
            // Generators often randomise letter case too, so random names compare by case-free shape.
            if (join.random() && other.random() && other.name().length() == name.length()) {
                randomSeries.add(other.player());
            }
        }
        affixSeries.addAll(numberedSeries(join));
        this.recent.addLast(join);
        while (this.recent.size() > this.window) {
            this.recent.removeFirst();
        }

        final List<String> reasons = new ArrayList<>();
        Set<UUID> series = Set.of();
        double risk = 0.0;
        if (affixSeries.size() >= this.seriesSize) {
            risk = SERIES_RISK;
            series = affixSeries;
            reasons.add("name-series");
        } else if (randomSeries.size() >= RANDOM_BURST) {
            risk = SERIES_RISK;
            series = randomSeries;
            reasons.add("random-name-burst");
        } else if (join.random()) {
            risk = RANDOM_RISK;
        }
        if (join.random()) {
            reasons.add("random-name");
        }
        return risk == 0.0 ? Result.CLEAN : new Result(risk, List.copyOf(reasons), Set.copyOf(series));
    }

    /** Maps letters to {@code a}/{@code A}, digits to {@code 9} and keeps everything else. */
    static String shape(final String name) {
        final StringBuilder out = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            final char c = name.charAt(i);
            out.append(Character.isDigit(c) ? '9' : Character.isUpperCase(c) ? 'A' : Character.isLetter(c) ? 'a' : c);
        }
        return out.toString();
    }

    /** The shape with upper- and lower-case letters merged. */
    static String coarse(final String shape) {
        return shape.replace('A', 'a');
    }

    /** Long consonant runs or almost no vowels among enough letters. */
    static boolean looksRandom(final String name) {
        if (looksNumeric(name)) {
            return true;
        }
        final String lower = name.toLowerCase(Locale.ROOT);
        int letters = 0;
        int vowels = 0;
        int run = 0;
        int longestRun = 0;
        for (int i = 0; i < lower.length(); i++) {
            final char c = lower.charAt(i);
            if (c < 'a' || c > 'z') {
                run = 0;
                continue;
            }
            letters++;
            if ("aeiouy".indexOf(c) >= 0) {
                vowels++;
                run = 0;
            } else {
                longestRun = Math.max(longestRun, ++run);
            }
        }
        // Five consonants in a row: Polish "strz" (4) stays fine, "xqzkp" does not.
        return letters >= 6 && (longestRun >= 5 || (double) vowels / letters < 0.15);
    }

    /**
     * Players whose names count up together with {@code join}, such as {@code liproxy1, liproxy2, liproxy3}, in any
     * order. Friends called Kacper07 and Kacper12 leave gaps, so they do not form a run.
     */
    private Set<UUID> numberedSeries(final Join join) {
        final int cut = stemLength(join.name());
        final int own = number(join.name(), cut);
        if (cut < STEM || own < 0) {
            return Set.of();
        }
        final Map<Integer, UUID> numbers = new HashMap<>();
        for (final Join other : this.recent) {
            if (stemLength(other.name()) == cut && other.name().regionMatches(true, 0, join.name(), 0, cut)) {
                numbers.put(number(other.name(), cut), other.player());
            }
        }
        final Set<UUID> run = new LinkedHashSet<>();
        for (int n = own - 1; numbers.containsKey(n) && n >= 0; n--) {
            run.add(numbers.get(n));
        }
        for (int n = own + 1; numbers.containsKey(n); n++) {
            run.add(numbers.get(n));
        }
        return run;
    }

    /** The number after the stem, or -1 when there is none or it is too long to count up. */
    private static int number(final String name, final int cut) {
        final int digits = name.length() - cut;
        return digits < 1 || digits > 6 ? -1 : Integer.parseInt(name.substring(cut));
    }

    /** Same text followed by equally long random characters, such as {@code liproxy_rUT} and {@code liproxy_ogO}. */
    private static boolean sharesRandomTail(final String a, final String b) {
        if (a.length() != b.length()) {
            return false;
        }
        int cut = a.lastIndexOf('_') + 1;
        if (cut <= STEM || cut != b.lastIndexOf('_') + 1 || !a.regionMatches(true, 0, b, 0, cut)) {
            cut = 0;
            while (cut < a.length() && a.charAt(cut) == b.charAt(cut)) {
                cut++;
            }
            if (cut <= STEM) {
                return false;
            }
        }
        return randomTail(a.substring(cut)) && randomTail(b.substring(cut));
    }

    /** Letters mixed with digits, upper case after lower case, or no vowel at all. */
    private static boolean randomTail(final String tail) {
        if (tail.length() < 2) {
            return false;
        }
        boolean letter = false;
        boolean digit = false;
        boolean vowel = false;
        boolean jump = false;
        for (int i = 0; i < tail.length(); i++) {
            final char c = tail.charAt(i);
            letter |= Character.isLetter(c);
            digit |= Character.isDigit(c);
            vowel |= "aeiouy".indexOf(Character.toLowerCase(c)) >= 0;
            jump |= i > 0 && Character.isUpperCase(c) && Character.isLowerCase(tail.charAt(i - 1));
        }
        return letter && (digit || jump || (!vowel && tail.length() >= 3));
    }

    /** Only digits, or letters and digits that keep alternating, such as {@code a8f3k2q9}. */
    private static boolean looksNumeric(final String name) {
        int digits = 0;
        int switches = 0;
        for (int i = 0; i < name.length(); i++) {
            final boolean digit = Character.isDigit(name.charAt(i));
            digits += digit ? 1 : 0;
            switches += i > 0 && digit != Character.isDigit(name.charAt(i - 1)) ? 1 : 0;
        }
        return name.length() >= 5 && (digits == name.length() || switches >= 4);
    }

    /** Same text followed by at least {@link #DIGITS} digits, such as {@code Bot_1234} and {@code Bot_5521}. */
    private static boolean sharesStem(final String a, final String b) {
        final int cut = stemLength(a);
        return cut >= STEM && cut == stemLength(b) && a.length() - cut >= DIGITS && a.regionMatches(true, 0, b, 0, cut);
    }

    private static int stemLength(final String name) {
        int end = name.length();
        while (end > 0 && Character.isDigit(name.charAt(end - 1))) {
            end--;
        }
        return end;
    }
}
