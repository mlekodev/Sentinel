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

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the websites, invites and server addresses a chat message points to, including the usual tricks spam bots
 * use to hide them from filters.
 *
 * <p>Handled tricks: full-width and other compatibility characters, invisible characters, Cyrillic and Greek
 * look-alike letters, look-alike dots, spaces around the dot ({@code discord . gg}), written-out dots
 * ({@code (dot)}, {@code [.]}, {@code kropka}) and letters spaced apart ({@code d i s c o r d}).
 *
 * <p>Each link becomes a target: its domain without subdomains ({@code purpleproxy.net}), an IPv4 address, or
 * {@code discord} for any Discord invite, so bots posting different invite codes still share one target. A dot
 * that was hidden or surrounded by spaces only counts before an ending that is rarely a normal word, so a sentence
 * like {@code fajnie. co tam} is not read as a link.
 */
public final class LinkExtractor {

    /** Targets found in a message and the message with those links removed. */
    public record Result(Set<String> targets, String withoutLinks) {}

    /** Stands in for a dot that was written out or hidden. */
    private static final char HIDDEN_DOT = '\u0001';

    /** Longest message part that is examined; chat messages are at most 256 characters. */
    private static final int MAX_LENGTH = 512;

    private static final Pattern WRITTEN_DOT =
            Pattern.compile("\\s*[(\\[{<]\\s*(?:dot|kropka|\\.)\\s*[)\\]}>]\\s*|\\s+(?:dot|kropka)\\s+");

    /** Single letters separated by single spaces: {@code d i s c o r d}. */
    private static final Pattern SPACED_LETTERS = Pattern.compile("(?<![a-z0-9])[a-z0-9](?: [a-z0-9])+(?![a-z0-9])");

    private static final Pattern CANDIDATE =
            Pattern.compile("(?<![a-z0-9-])([a-z0-9-]+(?:\\s*[." + HIDDEN_DOT + "]\\s*[a-z0-9-]+)+)(?:\\s*/\\S*)?");

    private static final Pattern DOT = Pattern.compile("\\s*[." + HIDDEN_DOT + "]\\s*");

    private static final Set<String> ENDINGS = Set.of(
            "gg", "com", "net", "org", "pl", "xyz", "io", "me", "eu", "de", "ru", "uk", "us", "co", "to", "tk", "ml",
            "ga", "cf", "gq", "top", "shop", "store", "site", "online", "club", "fun", "pro", "cc", "dev", "app",
            "link", "info", "biz", "tv", "gl", "ly", "sh", "live", "space", "tech", "website", "one", "icu", "cn", "fr",
            "nl", "it", "es", "cz", "sk", "ua", "by", "kz", "lt", "lv", "ee", "hu", "ro", "at", "ch", "be", "se", "no",
            "fi", "dk", "br", "ar", "mx", "ca", "au", "jp", "kr", "in", "ws", "su", "nu", "gs", "ai", "so", "lol",
            "host", "pw", "cloud", "email", "page", "gift", "win", "bet", "vip", "lat", "xxx");

    /** Endings trusted even when the dot was hidden or spaced out, because they are rarely Polish or English words. */
    private static final Set<String> UNAMBIGUOUS_ENDINGS = Set.of(
            "gg", "com", "net", "org", "pl", "xyz", "io", "ru", "eu", "tk", "ml", "ga", "cf", "gq", "top", "shop",
            "store", "site", "online", "club", "dev", "app", "link", "info", "biz", "tv", "gl", "ly", "sh", "live",
            "space", "tech", "website", "icu", "cc", "host", "pw", "cloud", "lol", "su", "ws", "gift", "vip");

    private static final Set<String> DISCORD = Set.of(
            "discord.gg",
            "discord.com",
            "discordapp.com",
            "discord.me",
            "discord.io",
            "dc.gg",
            "dsc.gg",
            "discord.link",
            "discord.new",
            "discord.gift");

    private static final Map<Integer, Character> LOOK_ALIKES = Map.ofEntries(
            Map.entry(0x0430, 'a'),
            Map.entry(0x0435, 'e'),
            Map.entry(0x043E, 'o'),
            Map.entry(0x0440, 'p'),
            Map.entry(0x0441, 'c'),
            Map.entry(0x0443, 'y'),
            Map.entry(0x0445, 'x'),
            Map.entry(0x0456, 'i'),
            Map.entry(0x0458, 'j'),
            Map.entry(0x0455, 's'),
            Map.entry(0x0501, 'd'),
            Map.entry(0x0261, 'g'),
            Map.entry(0x043A, 'k'),
            Map.entry(0x043C, 'm'),
            Map.entry(0x0442, 't'),
            Map.entry(0x0432, 'b'),
            Map.entry(0x03BF, 'o'),
            Map.entry(0x03B1, 'a'),
            Map.entry(0x03BD, 'v'),
            Map.entry(0x03B9, 'i'),
            Map.entry(0x03C1, 'p'),
            Map.entry(0x03C4, 't'),
            Map.entry(0x03BA, 'k'),
            Map.entry(0x0131, 'i'),
            Map.entry(0x3002, '.'),
            Map.entry(0x00B7, '.'),
            Map.entry(0x2022, '.'),
            Map.entry(0x2027, '.'),
            Map.entry(0x2219, '.'),
            Map.entry(0xFF61, '.'));

    /**
     * Popular sites real players share with each other. Several new players posting a link to one of these is not a
     * bot wave by itself; their messages still count as one wave when the rest of the text matches.
     */
    private static final Set<String> COMMON = Set.of(
            "youtube.com",
            "youtu.be",
            "google.com",
            "minecraft.net",
            "minecraft.wiki",
            "fandom.com",
            "wikipedia.org",
            "twitch.tv",
            "twitter.com",
            "x.com",
            "reddit.com",
            "imgur.com",
            "github.com",
            "tiktok.com",
            "instagram.com",
            "spotify.com",
            "namemc.com",
            "papermc.io",
            "modrinth.com",
            "curseforge.com",
            "planetminecraft.com",
            "gyazo.com",
            "prnt.sc");

    private static final Set<String> COMMON_FOLDED =
            COMMON.stream().map(LinkExtractor::foldDomain).collect(java.util.stream.Collectors.toUnmodifiableSet());

    private LinkExtractor() {}

    /** Undoes digit-for-letter swaps in a domain name, so {@code examp1e.com} and {@code example.com} match. */
    static String foldDomain(final String domain) {
        final int dot = domain.lastIndexOf('.');
        final String name = dot < 0 ? domain : domain.substring(0, dot);
        final StringBuilder out = new StringBuilder(domain.length());
        for (int i = 0; i < name.length(); i++) {
            out.append(
                    switch (name.charAt(i)) {
                        case '0' -> 'o';
                        case '1' -> 'l';
                        case '3' -> 'e';
                        case '4' -> 'a';
                        case '5' -> 's';
                        case '7' -> 't';
                        default -> name.charAt(i);
                    });
        }
        return dot < 0 ? out.toString() : out.append(domain.substring(dot)).toString();
    }

    /** Whether {@code target} is a popular site that alone does not tie players to one bot wave. */
    public static boolean isCommon(final String target) {
        return COMMON_FOLDED.contains(target);
    }

    /** Finds every link target in {@code message}. */
    public static Result extract(final String message) {
        final String clean = clean(message.length() > MAX_LENGTH ? message.substring(0, MAX_LENGTH) : message);
        final Set<String> targets = new LinkedHashSet<>();
        final StringBuilder remaining = new StringBuilder();

        String text = WRITTEN_DOT.matcher(clean).replaceAll(String.valueOf(HIDDEN_DOT));
        text = collapseSpacedLetters(text);

        final Matcher matcher = CANDIDATE.matcher(text);
        int last = 0;
        while (matcher.find()) {
            final String target = target(matcher.group(1));
            if (target != null) {
                targets.add(target);
                remaining.append(text, last, matcher.start()).append(' ');
                last = matcher.end();
            }
        }
        remaining.append(text, last, text.length());

        // Invites with every separator removed: "discord gg", "discord/gg", "d-i-s-c-o-r-d.g.g".
        final String compact = clean.replaceAll("[^a-z0-9]", "");
        if (compact.contains("discordgg")
                || compact.contains("discordcominvite")
                || compact.contains("discordappcom")) {
            targets.add("discord");
        }
        return new Result(Set.copyOf(targets), remaining.toString().replace(HIDDEN_DOT, ' '));
    }

    /** Folds compatibility characters, drops invisible ones and replaces look-alike letters and dots. */
    static String clean(final String message) {
        final String folded =
                Normalizer.normalize(message, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        final StringBuilder out = new StringBuilder(folded.length());
        for (int i = 0; i < folded.length(); ) {
            final int cp = folded.codePointAt(i);
            i += Character.charCount(cp);
            final int type = Character.getType(cp);
            if (type == Character.FORMAT || type == Character.NON_SPACING_MARK) {
                continue;
            }
            final Character replacement = LOOK_ALIKES.get(cp);
            if (replacement != null) {
                out.append(replacement.charValue());
            } else {
                out.appendCodePoint(cp);
            }
        }
        return out.toString();
    }

    private static String collapseSpacedLetters(final String text) {
        final Matcher matcher = SPACED_LETTERS.matcher(text);
        final StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(
                    out, Matcher.quoteReplacement(matcher.group().replace(" ", "")));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Returns the target a candidate like {@code www.purpleproxy . net} points to, or {@code null}. */
    private static String target(final String candidate) {
        final boolean hidden =
                candidate.indexOf(HIDDEN_DOT) >= 0 || candidate.chars().anyMatch(Character::isWhitespace);
        final String[] labels = DOT.split(candidate);
        if (labels.length < 2) {
            return null;
        }
        if (labels.length == 4 && isIpv4(labels)) {
            return String.join(".", labels);
        }
        final String ending = labels[labels.length - 1];
        final String name = labels[labels.length - 2];
        if (!(hidden ? UNAMBIGUOUS_ENDINGS : ENDINGS).contains(ending) || name.isEmpty() || !hasLetter(name)) {
            return null;
        }
        final String domain = name + "." + ending;
        return DISCORD.contains(domain) ? "discord" : foldDomain(domain);
    }

    private static boolean isIpv4(final String[] labels) {
        for (final String label : labels) {
            if (label.isEmpty()
                    || label.length() > 3
                    || !label.chars().allMatch(Character::isDigit)
                    || Integer.parseInt(label) > 255) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasLetter(final String label) {
        return label.chars().anyMatch(c -> c >= 'a' && c <= 'z');
    }
}
