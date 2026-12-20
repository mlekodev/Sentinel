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

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Resolves message templates for a client locale.
 *
 * <p>Resolution order for a client reporting {@code pt_BR}: {@code pt_BR}, then any loaded
 * language whose code starts with {@code pt}, then the fallback language. A key missing from
 * every language resolves to the key itself, which makes gaps visible instead of silent.
 */
public final class Translator {

    public static final String FALLBACK = "en_US";

    private final Map<String, Language> languages;
    private final Language fallback;

    public Translator(final Map<String, Language> languages) {
        this.languages = Map.copyOf(languages);
        this.fallback = Objects.requireNonNull(
                this.languages.get(FALLBACK), "fallback language " + FALLBACK + " must be loaded");
    }

    /** Returns the template for {@code key} in the best language for {@code locale}. */
    public String template(final @Nullable String locale, final String key) {
        final Language language = resolve(locale);
        return language.get(key).or(() -> this.fallback.get(key)).orElse(key);
    }

    /** Picks the best loaded language for a Minecraft locale string such as {@code pl_pl}. */
    public Language resolve(final @Nullable String locale) {
        if (locale == null || locale.isBlank()) {
            return this.fallback;
        }
        final String normalized = normalize(locale);
        final Language exact = this.languages.get(normalized);
        if (exact != null) {
            return exact;
        }
        final String code = normalized.split("_", 2)[0];
        return this.languages.values().stream()
                .filter(language -> language.tag().startsWith(code + "_"))
                .findFirst()
                .orElse(this.fallback);
    }

    /** Minecraft sends {@code pl_pl}; files are named {@code pl_PL}. */
    static String normalize(final String locale) {
        final String[] parts = locale.replace('-', '_').split("_", 2);
        final String language = parts[0].toLowerCase(Locale.ROOT);
        return parts.length == 2 ? language + '_' + parts[1].toUpperCase(Locale.ROOT) : language;
    }

    public Map<String, Language> languages() {
        return this.languages;
    }
}
