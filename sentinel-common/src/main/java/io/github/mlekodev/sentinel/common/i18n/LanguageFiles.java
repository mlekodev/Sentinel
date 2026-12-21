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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.slf4j.Logger;

/** Loads the operator's language files, seeding them from the copies bundled in the jar. */
public final class LanguageFiles {

    /** Languages shipped inside the jar and copied to {@code lang/} on first start. */
    public static final List<String> BUNDLED = List.of("en_US", "pl_PL");

    private LanguageFiles() {}

    /**
     * Copies missing bundled files into {@code directory}, loads every {@code *.yml} there and fills keys an
     * older file lacks from the bundled text. Keys the operator edited keep their wording.
     */
    public static Translator load(final Path directory, final Logger logger) throws IOException {
        Files.createDirectories(directory);
        for (final String tag : BUNDLED) {
            final Path target = directory.resolve(tag + ".yml");
            if (Files.notExists(target)) {
                try (InputStream in = bundled(tag)) {
                    if (in != null) {
                        Files.copy(in, target);
                    }
                }
            }
        }

        final Map<String, Language> languages = new HashMap<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (final Path file :
                    files.filter(path -> path.toString().endsWith(".yml")).toList()) {
                final String tag = file.getFileName().toString().replace(".yml", "");
                try (InputStream in = Files.newInputStream(file)) {
                    languages.put(tag, LanguageLoader.load(tag, in));
                }
            }
        }
        // Files on disk are written once and never overwritten, so keys added by a plugin update would be
        // missing there. Fill every gap from the bundled copy.
        for (final String tag : BUNDLED) {
            try (InputStream in = bundled(tag)) {
                if (in == null) {
                    continue;
                }
                final Language bundled = LanguageLoader.load(tag, in);
                final Language onDisk = languages.get(tag);
                if (onDisk == null) {
                    languages.put(tag, bundled);
                    continue;
                }
                final long missing = bundled.messages().keySet().stream()
                        .filter(key -> !onDisk.messages().containsKey(key))
                        .count();
                final long outdated = onDisk.outdatedKeys(bundled);
                if (missing > 0 || outdated > 0) {
                    logger.info(
                            "lang/{}.yml: {} message(s) missing and {} outdated; using the bundled text for them",
                            tag,
                            missing,
                            outdated);
                }
                languages.put(tag, onDisk.withDefaults(bundled));
            }
        }
        return new Translator(languages);
    }

    private static InputStream bundled(final String tag) {
        return LanguageFiles.class.getResourceAsStream("/lang/" + tag + ".yml");
    }
}
