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

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

class LanguageFilesTest {

    @Test
    void seedsBundledFilesOnFirstStart(@TempDir final Path directory) throws Exception {
        final Translator translator = LanguageFiles.load(directory, NOPLogger.NOP_LOGGER);

        assertThat(directory.resolve("en_US.yml")).exists();
        assertThat(directory.resolve("pl_PL.yml")).exists();
        assertThat(translator.languages()).containsKeys("en_US", "pl_PL");
    }

    @Test
    void fillsKeysMissingFromAnOlderFile(@TempDir final Path directory) throws Exception {
        Files.writeString(directory.resolve("en_US.yml"), "prefix: 'custom '\n");

        final Translator translator = LanguageFiles.load(directory, NOPLogger.NOP_LOGGER);

        assertThat(translator.template("en_US", "prefix")).isEqualTo("custom ");
        assertThat(translator.template("en_US", "disconnect.failed")).isNotBlank();
        assertThat(Files.readString(directory.resolve("en_US.yml"))).isEqualTo("prefix: 'custom '\n");
    }
}
