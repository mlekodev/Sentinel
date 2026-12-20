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

import java.util.Map;
import org.junit.jupiter.api.Test;

class LanguageOutdatedTest {

    @Test
    void replacesTemplatesWhosePlaceholdersChanged() {
        final Language onDisk = new Language(
                "en_US",
                Map.of(
                        "counting", "<text>How many <primary><shape></primary>?</text>",
                        "kept", "<muted>My own words, <primary><attempts></primary> left</muted>"));
        final Language bundled = new Language(
                "en_US",
                Map.of(
                        "counting", "<text><hint>How many <primary><ink-a> <shape-a></primary>?</text>",
                        "kept", "<muted>Tries left: <primary><attempts></primary></muted>"));
        final Language merged = onDisk.withDefaults(bundled);
        assertThat(merged.get("counting")).contains(bundled.get("counting").orElseThrow());
        assertThat(merged.get("kept")).contains(onDisk.get("kept").orElseThrow());
        assertThat(onDisk.outdatedKeys(bundled)).isEqualTo(1);
    }

    @Test
    void ignoresThemeTags() {
        assertThat(Language.placeholders("<prefix><primary><player></primary> <text>hi</text>"))
                .containsExactly("player");
    }
}
