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
package io.github.mlekodev.sentinel.common.network;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AddressesTest {

    @Test
    void parsesIpv4AndIpv6Literals() {
        assertThat(Addresses.parseLiteral(" 203.0.113.7 "))
                .get()
                .extracting(a -> a.getHostAddress())
                .isEqualTo("203.0.113.7");
        assertThat(Addresses.parseLiteral("2001:db8::1")).isPresent();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"", "example.com", "abc.def", "256.1.1.1", "1.2.3", "1.2.3.4.5", "1..2.3", "g::1", "localhost"})
    void rejectsHostNamesAndMalformedInputWithoutResolving(final String input) {
        assertThat(Addresses.parseLiteral(input)).isEmpty();
    }
}
