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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Every style tag opened in a bundled message is closed exactly once, so no raw tag ever shows in chat. */
class BundledTagBalanceTest {

    private static final List<String> STYLE_TAGS =
            List.of("primary", "accent", "deep", "text", "muted", "success", "bold");

    @ParameterizedTest
    @ValueSource(strings = {"en_US", "pl_PL"})
    void styleTagsAreBalanced(final String locale) throws IOException {
        final List<String> problems = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/lang/" + locale + ".yml")),
                StandardCharsets.UTF_8))) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                if (line.strip().startsWith("#")) {
                    continue;
                }
                for (final String tag : STYLE_TAGS) {
                    final long open = Pattern.compile("<" + tag + ">")
                            .matcher(line)
                            .results()
                            .count();
                    final long close = Pattern.compile("</" + tag + ">")
                            .matcher(line)
                            .results()
                            .count();
                    if (open != close) {
                        problems.add(locale + ":" + number + " <" + tag + "> " + open + " open, " + close + " closed");
                    }
                }
            }
        }
        assertThat(problems).isEmpty();
    }
}
