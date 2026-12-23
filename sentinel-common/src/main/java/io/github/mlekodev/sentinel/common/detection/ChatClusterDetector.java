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
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Finds groups of players that post the same or nearly the same message within a short window, the signature of a
 * bot wave advertising or spamming.
 *
 * <p>Messages are normalised before comparison (case, common character swaps such as {@code 0 -> o} or {@code 1/l -> i}, punctuation,
 * repeated letters), so small per-bot variations do not hide the cluster. Longer messages are compared with
 * character-trigram Jaccard similarity; short ones with normalised Levenshtein distance.
 *
 * <p>Links are compared separately: messages from different players that point to the same website, server address
 * or any Discord invite belong together even when the rest differs (see {@link LinkExtractor}). The text itself is
 * compared without links and without random-looking tokens ({@code aK3fQz9P}), which bots append to dodge
 * duplicate filters.
 *
 * <p>Not thread-safe: call it from one thread (for example the chat event handler under a lock).
 */
public final class ChatClusterDetector {

    /** Messages at least this similar count as the same message. */
    static final double SIMILARITY = 0.8;

    /** Normalised messages shorter than this use edit distance instead of trigrams. */
    static final int SHORT_MESSAGE = 12;

    /**
     * Messages shorter than this after normalisation are never clustered by their text. Real players greet, thank and
     * congratulate each other with the same short phrases; a shared link still counts at any length.
     */
    static final int MIN_LENGTH = 20;

    private record Entry(UUID player, String text, Set<String> trigrams, Set<String> links, Instant time) {}

    private final Deque<Entry> recent = new ArrayDeque<>();
    private final int clusterSize;
    private final Duration window;

    /**
     * @param clusterSize distinct players needed for a cluster, at least 2
     * @param window how long a message stays comparable
     */
    public ChatClusterDetector(final int clusterSize, final Duration window) {
        if (clusterSize < 2) {
            throw new IllegalArgumentException("clusterSize must be at least 2");
        }
        this.clusterSize = clusterSize;
        this.window = window;
    }

    /**
     * Records a message and returns every player in the cluster it belongs to, or an empty set when the message
     * is not (yet) part of a cluster.
     */
    public Set<UUID> observe(final UUID player, final String message, final Instant now) {
        expire(now);
        final LinkExtractor.Result links = LinkExtractor.extract(message);
        final String text = normalize(stripRandomTokens(links.withoutLinks()));
        if (text.length() < MIN_LENGTH && links.targets().isEmpty()) {
            return Set.of();
        }
        final Entry entry = new Entry(player, text, trigrams(text), links.targets(), now);
        final Set<UUID> cluster = new LinkedHashSet<>();
        cluster.add(player);
        for (final Entry other : this.recent) {
            if (!other.player().equals(player) && similar(entry, other)) {
                cluster.add(other.player());
            }
        }
        this.recent.addLast(entry);
        return cluster.size() >= this.clusterSize ? cluster : Set.of();
    }

    /** Lowercases, undoes common character swaps, drops everything but letters and digits, collapses runs. */
    static String normalize(final String message) {
        final String lower = message.toLowerCase(Locale.ROOT);
        final StringBuilder out = new StringBuilder(lower.length());
        char last = 0;
        for (int i = 0; i < lower.length(); i++) {
            char c = switch (lower.charAt(i)) {
                case '0' -> 'o';
                // l, 1, i and | stand in for each other in spam, so they fold together.
                case 'l', '1', '|' -> 'i';
                case '3' -> 'e';
                case '4', '@' -> 'a';
                case '5', '$' -> 's';
                case '7' -> 't';
                default -> lower.charAt(i);
            };
            if (!Character.isLetterOrDigit(c) || c == last) {
                continue;
            }
            out.append(c);
            last = c;
        }
        return out.toString();
    }

    /** Removes tokens that look generated rather than typed: letters mixed with digits or with random case. */
    static String stripRandomTokens(final String message) {
        final StringBuilder out = new StringBuilder(message.length());
        for (final String token : message.split("\\s+")) {
            if (!looksRandom(token)) {
                out.append(token).append(' ');
            }
        }
        return out.toString();
    }

    private static boolean looksRandom(final String token) {
        // Leetspeak (j0in, s3rver) is a disguised word, not random noise, so common swaps are undone first.
        final String word = token.replaceAll("[^\\p{L}\\p{N}]", "")
                .replace('0', 'o')
                .replace('1', 'i')
                .replace('3', 'e')
                .replace('4', 'a')
                .replace('5', 's')
                .replace('7', 't');
        if (word.length() < 3) {
            return false;
        }
        boolean letter = false;
        boolean digit = false;
        int caseChanges = 0;
        int vowels = 0;
        for (int i = 0; i < word.length(); i++) {
            final char c = word.charAt(i);
            letter |= Character.isLetter(c);
            digit |= Character.isDigit(c);
            if (i > 1
                    && Character.isLetter(c)
                    && Character.isLetter(word.charAt(i - 1))
                    && Character.isUpperCase(c) != Character.isUpperCase(word.charAt(i - 1))) {
                caseChanges++;
            }
            if ("aeiouyąęó".indexOf(Character.toLowerCase(c)) >= 0) {
                vowels++;
            }
        }
        return (letter && digit) || caseChanges >= 2 || (word.length() >= 5 && vowels == 0);
    }

    private static boolean similar(final Entry a, final Entry b) {
        for (final String link : a.links()) {
            if (b.links().contains(link) && !LinkExtractor.isCommon(link)) {
                return true;
            }
        }
        if (a.text().length() < MIN_LENGTH || b.text().length() < MIN_LENGTH) {
            return false;
        }
        if (a.text().length() < SHORT_MESSAGE || b.text().length() < SHORT_MESSAGE) {
            final int longest = Math.max(a.text().length(), b.text().length());
            return 1.0 - (double) levenshtein(a.text(), b.text()) / longest >= SIMILARITY;
        }
        return jaccard(a.trigrams(), b.trigrams()) >= SIMILARITY;
    }

    static Set<String> trigrams(final String text) {
        final Set<String> grams = new HashSet<>();
        for (int i = 0; i + 3 <= text.length(); i++) {
            grams.add(text.substring(i, i + 3));
        }
        return grams;
    }

    static double jaccard(final Set<String> a, final Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 1.0;
        }
        int shared = 0;
        for (final String gram : a) {
            if (b.contains(gram)) {
                shared++;
            }
        }
        return (double) shared / (a.size() + b.size() - shared);
    }

    static int levenshtein(final String a, final String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                final int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            final int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    private void expire(final Instant now) {
        final Instant cutoff = now.minus(this.window);
        while (!this.recent.isEmpty() && this.recent.peekFirst().time().isBefore(cutoff)) {
            this.recent.removeFirst();
        }
    }
}
