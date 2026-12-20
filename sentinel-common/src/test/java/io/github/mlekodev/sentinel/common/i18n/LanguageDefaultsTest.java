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

class LanguageDefaultsTest {

    @Test
    void fillsMissingKeysAndKeepsEditedOnes() {
        final Language onDisk = new Language("pl_PL", Map.of("a", "edited"));
        final Language bundled = new Language("pl_PL", Map.of("a", "original", "b", "new key"));
        final Language merged = onDisk.withDefaults(bundled);
        assertThat(merged.get("a")).contains("edited");
        assertThat(merged.get("b")).contains("new key");
        assertThat(merged.tag()).isEqualTo("pl_PL");
    }
}
