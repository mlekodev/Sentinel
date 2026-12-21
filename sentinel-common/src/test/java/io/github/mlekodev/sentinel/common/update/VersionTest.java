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
package io.github.mlekodev.sentinel.common.update;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class VersionTest {

    private static Version v(final String raw) {
        return Version.parse(raw).orElseThrow();
    }

    @Test
    void stripsTheGitTagPrefix() {
        assertThat(v("v1.2.3")).isEqualTo(v("1.2.3"));
        assertThat(v("V1.2.3")).isEqualTo(v("1.2.3"));
    }

    @ParameterizedTest
    @CsvSource({
        "1.0.0, 0.1.0-SNAPSHOT",
        "1.0.0, 1.0.0-SNAPSHOT",
        "1.0.0, 1.0.0-rc.1",
        "1.0.1, 1.0.0",
        "1.10.0, 1.9.0",
        "2.0, 1.99.99",
        "v1.1.0, 1.0.0",
    })
    void comparesNewerVersions(final String newer, final String older) {
        assertThat(v(newer).isNewerThan(v(older))).isTrue();
        assertThat(v(older).isNewerThan(v(newer))).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"1.0, 1.0.0", "v1.0.0, 1.0.0", "1.0.0+build.5, 1.0.0"})
    void treatsEquivalentVersionsAsEqual(final String a, final String b) {
        assertThat(v(a).compareTo(v(b))).isZero();
        assertThat(v(a).isNewerThan(v(b))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "v", "latest", "1..0", "1.0.x", "-SNAPSHOT", "1.0.", "99999999999.0"})
    void rejectsAnythingThatIsNotAVersion(final String raw) {
        assertThat(Version.parse(raw)).isEmpty();
    }

    @Test
    void marksPreReleases() {
        assertThat(v("1.0.0-SNAPSHOT").preRelease()).isTrue();
        assertThat(v("1.0.0").preRelease()).isFalse();
    }
}
