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
package io.github.mlekodev.sentinel.common.i18n;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One loaded translation file: a flat map of dotted keys to MiniMessage templates.
 *
 * @param tag the locale tag, e.g. {@code pl_PL}
 * @param messages flattened entries, e.g. {@code limbo.verifying -> "<muted>Verifying..."}
 */
public record Language(String tag, Map<String, String> messages) {

    public Language {
        Objects.requireNonNull(tag, "tag");
        messages = Map.copyOf(messages);
    }

    public Optional<String> get(final String key) {
        return Optional.ofNullable(this.messages.get(key));
    }

    /** Theme and formatting tags; every other {@code <tag>} in a template is a placeholder. */
    private static final java.util.Set<String> STYLE_TAGS =
            java.util.Set.of("primary", "accent", "deep", "text", "muted", "success", "wordmark", "prefix", "bold");

    private static final java.util.regex.Pattern TAG = java.util.regex.Pattern.compile("<([a-z][a-z-]*)>");

    /** Returns the placeholder tags a template uses, ignoring theme and formatting tags. */
    public static java.util.Set<String> placeholders(final String template) {
        final java.util.Set<String> found = new java.util.TreeSet<>();
        final java.util.regex.Matcher matcher = TAG.matcher(template);
        while (matcher.find()) {
            if (!STYLE_TAGS.contains(matcher.group(1))) {
                found.add(matcher.group(1));
            }
        }
        return found;
    }

    /**
     * Returns this language completed from {@code defaults}: keys it lacks are added, and keys whose placeholders
     * no longer match the bundled text are replaced, because an old template would show raw tags such as
     * {@code <shape>} in chat. Every other key keeps the operator's wording.
     */
    public Language withDefaults(final Language defaults) {
        final java.util.Map<String, String> merged = new java.util.HashMap<>(defaults.messages());
        this.messages.forEach((key, value) -> {
            final String reference = defaults.messages().get(key);
            if (reference == null || placeholders(reference).equals(placeholders(value))) {
                merged.put(key, value);
            }
        });
        return new Language(this.tag, merged);
    }

    /** Counts keys present here and in {@code defaults} whose placeholders differ. */
    public long outdatedKeys(final Language defaults) {
        return this.messages.entrySet().stream()
                .filter(entry -> {
                    final String reference = defaults.messages().get(entry.getKey());
                    return reference != null && !placeholders(reference).equals(placeholders(entry.getValue()));
                })
                .count();
    }
}
