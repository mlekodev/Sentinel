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
package io.github.mlekodev.sentinel.spigot;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.retrooper.packetevents.PacketEvents;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.Test;

class PackedMappingsTest {

    private final PackedMappings mappings = new PackedMappings(() -> {
        try {
            return Files.newInputStream(Path.of(System.getProperty("sentinel.packed")));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    });

    @Test
    void everyMappingFileMatchesTheOriginal() throws Exception {
        final Path source = Path.of(PacketEvents.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        try (JarFile jar = new JarFile(source.toFile())) {
            final List<ZipEntry> files = jar.stream()
                    .filter(entry -> entry.getName().endsWith(".nbt"))
                    .map(ZipEntry.class::cast)
                    .toList();
            assertThat(files).hasSizeGreaterThan(100);
            for (final ZipEntry file : files) {
                try (InputStream expected = new GZIPInputStream(jar.getInputStream(file));
                        InputStream actual = new GZIPInputStream(this.mappings.apply(file.getName()))) {
                    assertThat(actual.readAllBytes()).as(file.getName()).isEqualTo(expected.readAllBytes());
                }
            }
        }
    }

    @Test
    void unknownFileIsNull() {
        assertThat(this.mappings.apply("assets/mappings/nope.nbt")).isNull();
        assertThat(this.mappings.apply("assets/mappings/data/block_state/nope.nbt"))
                .isNull();
    }
}
