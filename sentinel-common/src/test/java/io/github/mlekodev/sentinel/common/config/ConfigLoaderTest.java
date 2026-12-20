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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigLoaderTest {

    @TempDir
    Path dir;

    @Test
    void writesDefaultsWithCommentsOnFirstLoad() throws Exception {
        final Path file = this.dir.resolve("config.yml");
        final SentinelConfig config = ConfigLoader.load(file);

        assertThat(config.packetLimiter.packetsPerSecond).isEqualTo(500);
        final String written = Files.readString(file);
        assertThat(written)
                .contains(
                        "packet-limiter:",
                        "packets-per-second: 500",
                        "# Reject datacenter",
                        "  # Close connections that send oversized frames");
    }

    @Test
    void keepsUserValuesAndAddsMissingKeys() throws Exception {
        final Path file = this.dir.resolve("config.yml");
        Files.writeString(file, "version: 1\nlimbo:\n  checks-per-connection: 7\n");

        final SentinelConfig config = ConfigLoader.load(file);

        assertThat(config.limbo.checksPerConnection).isEqualTo(7);
        assertThat(config.limbo.rejectThreshold).isEqualTo(0.8);
        assertThat(Files.readString(file)).contains("checks-per-connection: 7", "reject-threshold: 0.8");
    }

    @Test
    void refusesConfigFromNewerVersion() throws Exception {
        final Path file = this.dir.resolve("config.yml");
        Files.writeString(file, "version: 999\n");

        assertThatThrownBy(() -> ConfigLoader.load(file)).hasMessageContaining("newer Sentinel");
    }
}
