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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RangeIndexTest {

    private final RangeIndex index = RangeIndex.builder()
            .addCidr("10.0.0.0/8", 1)
            .addCidr("200.1.2.0/24", 2)
            .addCidr("2001:db8::/32", 3)
            .build(false);

    @Test
    void findsTheContainingRange() {
        assertThat(this.index.find(ip("10.0.0.0"))).isEqualTo(1);
        assertThat(this.index.find(ip("10.255.255.255"))).isEqualTo(1);
        assertThat(this.index.find(ip("200.1.2.255"))).as("unsigned comparison").isEqualTo(2);
        assertThat(this.index.find(ip("2001:db8:ffff::1"))).isEqualTo(3);
    }

    @Test
    void reportsGapsAsNotFound() {
        assertThat(this.index.find(ip("9.255.255.255"))).isEqualTo(RangeIndex.NOT_FOUND);
        assertThat(this.index.find(ip("11.0.0.0"))).isEqualTo(RangeIndex.NOT_FOUND);
        assertThat(this.index.find(ip("200.1.3.0"))).isEqualTo(RangeIndex.NOT_FOUND);
        assertThat(this.index.find(ip("2001:db9::"))).isEqualTo(RangeIndex.NOT_FOUND);
    }

    @Test
    void handlesIpv6PrefixesLongerThan64Bits() {
        final RangeIndex single =
                RangeIndex.builder().addCidr("2001:db8::8000:0:0:0/65", 7).build(false);
        assertThat(single.find(ip("2001:db8::ffff:0:0:1"))).isEqualTo(7);
        assertThat(single.find(ip("2001:db8::7fff:0:0:1"))).isEqualTo(RangeIndex.NOT_FOUND);
    }

    @Test
    void unmergedBuildDropsRangesOverlappingAnEarlierOne() {
        final RangeIndex disjoint = RangeIndex.builder()
                .addCidr("10.0.0.0/8", 1)
                .addCidr("10.1.0.0/16", 2)
                .addCidr("11.0.0.0/8", 3)
                .addCidr("2001:db8::/32", 4)
                .addCidr("2001:db8:0:0:8000::/65", 5)
                .build(false);
        assertThat(disjoint.size()).isEqualTo(3);
        assertThat(disjoint.find(ip("10.200.0.1"))).isEqualTo(1);
        assertThat(disjoint.find(ip("11.0.0.1"))).isEqualTo(3);
        assertThat(disjoint.find(ip("2001:db8:ffff::1"))).isEqualTo(4);
    }

    @Test
    void mergesOverlappingAndAdjacentRanges() {
        final RangeIndex merged = RangeIndex.builder()
                .addCidr("1.0.0.0/24", 0)
                .addCidr("1.0.1.0/24", 0)
                .addCidr("1.0.0.128/25", 0)
                .addCidr("2001:db8::/33", 0)
                .addCidr("2001:db8:8000::/33", 0)
                .build(true);
        assertThat(merged.size()).isEqualTo(2);
        assertThat(merged.contains(ip("1.0.1.255"))).isTrue();
        assertThat(merged.contains(ip("2001:db8:ffff::"))).isTrue();
    }

    @Test
    void bareAddressIsASingleAddressRange() {
        final RangeIndex single = RangeIndex.builder().addCidr("203.0.113.7", 0).build(true);
        assertThat(single.contains(ip("203.0.113.7"))).isTrue();
        assertThat(single.contains(ip("203.0.113.8"))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.2.3.4/33", "nonsense", "1.2.3.4/x", "2001:db8::/129", "example.com/24"})
    void rejectsInvalidRanges(final String cidr) {
        assertThatThrownBy(() -> RangeIndex.builder().addCidr(cidr, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    private static InetAddress ip(final String literal) {
        return Addresses.parseLiteral(literal).orElseThrow();
    }
}
