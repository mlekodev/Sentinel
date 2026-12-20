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

import io.github.mlekodev.sentinel.api.network.NetworkCategory;
import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class NetworkFilterTest {

    private static final InetAddress PUBLIC =
            Addresses.parseLiteral("203.0.113.5").orElseThrow();

    @Test
    void allowsConsumerNetworksAndRejectsTheRest() {
        assertThat(filter(NetworkCategory.RESIDENTIAL, AddressRules.none(), true)
                        .check(PUBLIC)
                        .allowed())
                .isTrue();
        assertThat(filter(NetworkCategory.MOBILE, AddressRules.none(), true)
                        .check(PUBLIC)
                        .allowed())
                .isTrue();
        for (final NetworkCategory blocked :
                List.of(NetworkCategory.HOSTING, NetworkCategory.VPN, NetworkCategory.TOR)) {
            final var verdict = filter(blocked, AddressRules.none(), true).check(PUBLIC);
            assertThat(verdict.allowed()).as(blocked.name()).isFalse();
            assertThat(verdict.reason()).isEqualTo(blocked.name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    @Test
    void unknownFollowsTheSetting() {
        assertThat(filter(NetworkCategory.UNKNOWN, AddressRules.none(), true)
                        .check(PUBLIC)
                        .allowed())
                .isTrue();
        assertThat(filter(NetworkCategory.UNKNOWN, AddressRules.none(), false)
                        .check(PUBLIC)
                        .allowed())
                .isFalse();
    }

    @Test
    void allowlistBeatsCategoryAndDenylist() {
        final AddressRules rules = AddressRules.parse(List.of("203.0.113.0/24"), List.of("AS64500"), entry -> {});
        final var verdict = filter(NetworkCategory.HOSTING, rules, true).check(PUBLIC);
        assertThat(verdict.allowed()).isTrue();
        assertThat(verdict.reason()).isEqualTo("allowlist");
    }

    @Test
    void denylistBlocksConsumerNetworks() {
        final AddressRules rules = AddressRules.parse(List.of(), List.of("AS64500"), entry -> {});
        final var verdict = filter(NetworkCategory.RESIDENTIAL, rules, true).check(PUBLIC);
        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.reason()).isEqualTo("denylist");
    }

    @Test
    void privateAddressesAreNeverLookedUp() {
        final NetworkFilter filter = new NetworkFilter(
                address -> {
                    throw new AssertionError("looked up " + address);
                },
                AddressRules.none(),
                false);
        assertThat(filter.check(Addresses.parseLiteral("10.1.2.3").orElseThrow())
                        .reason())
                .isEqualTo("local");
    }

    @Test
    void reportsInvalidRules() {
        final List<String> invalid = new ArrayList<>();
        AddressRules.parse(List.of("1.2.3.4/40", "AS-1", "ASx"), List.of("example.com"), invalid::add);
        assertThat(invalid).containsExactly("1.2.3.4/40", "AS-1", "ASx", "example.com");
    }

    private static NetworkFilter filter(
            final NetworkCategory category, final AddressRules rules, final boolean allowUnknown) {
        final NetworkInfo info = new NetworkInfo(category, 64500, "Example", "PL");
        return new NetworkFilter(address -> info, rules, allowUnknown);
    }
}
