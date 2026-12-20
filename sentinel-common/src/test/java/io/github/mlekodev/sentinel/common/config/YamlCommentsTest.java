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
package io.github.mlekodev.sentinel.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class YamlCommentsTest {

    @Test
    void placesCommentsAboveNestedKeysAtTheirIndentation() {
        final String yaml = "a:\n  b: 1\n  c:\n  - x\n  - y\nd: 2\n";
        final Map<List<String>, String> comments = Map.of(
                List.of("a", "b"), "about b",
                List.of("a", "c"), "line one\nline two",
                List.of("d"), "about d");

        final String result = YamlComments.inject(yaml, 2, comments::get);

        assertThat(result)
                .isEqualTo(
                        "a:\n  # about b\n  b: 1\n  # line one\n  # line two\n  c:\n  - x\n  - y\n# about d\nd: 2\n");
    }

    @Test
    void ignoresColonsInsideValuesAndListItems() {
        final String yaml = "url: https://example.com\nlist:\n- 'a: b'\n";

        final String result = YamlComments.inject(yaml, 2, path -> String.join(".", path));

        assertThat(result).isEqualTo("# url\nurl: https://example.com\n# list\nlist:\n- 'a: b'\n");
    }

    @Test
    void isIdempotentWhenNothingIsCommented() {
        final String yaml = "a:\n  b: 1\n";
        assertThat(YamlComments.inject(yaml, 2, path -> null)).isEqualTo(yaml);
    }
}
