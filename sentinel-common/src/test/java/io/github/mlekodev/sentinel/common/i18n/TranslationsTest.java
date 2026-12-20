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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

class TranslationsTest {

    /** Every bundled language. Adding a file without listing it here fails the build. */
    static final List<String> BUNDLED = List.of("en_US", "pl_PL");

    private static Map<String, Language> languages;

    @BeforeAll
    static void loadAll() throws IOException {
        languages = new HashMap<>();
        for (final String tag : BUNDLED) {
            try (InputStream in =
                    Objects.requireNonNull(TranslationsTest.class.getResourceAsStream("/lang/" + tag + ".yml"), tag)) {
                languages.put(tag, LanguageLoader.load(tag, in));
            }
        }
    }

    @ParameterizedTest
    @FieldSource("BUNDLED")
    void hasExactlyTheReferenceKeys(final String tag) {
        assertThat(languages.get(tag).messages().keySet())
                .as("keys of %s", tag)
                .containsExactlyInAnyOrderElementsOf(
                        languages.get(Translator.FALLBACK).messages().keySet());
    }

    @ParameterizedTest
    @FieldSource("BUNDLED")
    void keepsTheSamePlaceholders(final String tag) {
        final Language reference = languages.get(Translator.FALLBACK);
        languages
                .get(tag)
                .messages()
                .forEach((key, value) -> assertThat(placeholders(value))
                        .as("placeholders of %s in %s", key, tag)
                        .isEqualTo(placeholders(reference.get(key).orElseThrow())));
    }

    @ParameterizedTest
    @FieldSource("BUNDLED")
    void hasEveryCaptchaTaskKey(final String tag) {
        for (final String key : io.github.mlekodev.sentinel.common.captcha.CaptchaTask.translationKeys()) {
            assertThat(languages.get(tag).get(key)).as("%s in %s", key, tag).isPresent();
        }
    }

    @ParameterizedTest
    @FieldSource("BUNDLED")
    void hasEveryCaptchaFamilyKey(final String tag) {
        final List<String> keys = new java.util.ArrayList<>();
        keys.addAll(io.github.mlekodev.sentinel.common.captcha.CountingCaptcha.translationKeys());
        keys.addAll(io.github.mlekodev.sentinel.common.captcha.RotationCaptcha.translationKeys());
        for (final String key : keys) {
            assertThat(languages.get(tag).get(key)).as("%s in %s", key, tag).isPresent();
        }
    }

    @Test
    void resolvesMinecraftLocales() {
        final Translator translator = new Translator(languages);
        assertThat(translator.resolve("pl_pl").tag()).isEqualTo("pl_PL");
        assertThat(translator.resolve("en_gb").tag()).isEqualTo("en_US");
        assertThat(translator.resolve("de_de").tag()).isEqualTo("en_US");
        assertThat(translator.resolve(null).tag()).isEqualTo("en_US");
    }

    @Test
    void missingKeyFallsBackToTheKeyItself() {
        assertThat(new Translator(languages).template("pl_pl", "does.not.exist"))
                .isEqualTo("does.not.exist");
    }

    @Test
    void flattensListsIntoMultilineMessages() {
        assertThat(languages.get("en_US").get("disconnect.bot").orElseThrow()).contains("\n");
    }

    /** Collects runtime placeholders such as {@code <player>}, ignoring theme and style tags. */
    private static java.util.Set<String> placeholders(final String template) {
        final var styleTags =
                java.util.Set.of("primary", "accent", "deep", "text", "muted", "success", "wordmark", "prefix", "bold");
        final var matcher = java.util.regex.Pattern.compile("<([a-z-]+)>").matcher(template);
        final var found = new java.util.TreeSet<String>();
        while (matcher.find()) {
            if (!styleTags.contains(matcher.group(1))) {
                found.add(matcher.group(1));
            }
        }
        return found;
    }
}
