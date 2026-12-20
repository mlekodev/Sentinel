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

import java.net.InetAddress;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Operator overrides from {@code network.allow} and {@code network.deny}. Allow wins. */
public final class AddressRules {

    public enum Decision {
        ALLOW,
        DENY,
        NONE
    }

    private final RangeIndex allowRanges;
    private final Set<Integer> allowAsns;
    private final RangeIndex denyRanges;
    private final Set<Integer> denyAsns;

    private AddressRules(
            final RangeIndex allowRanges,
            final Set<Integer> allowAsns,
            final RangeIndex denyRanges,
            final Set<Integer> denyAsns) {
        this.allowRanges = allowRanges;
        this.allowAsns = Set.copyOf(allowAsns);
        this.denyRanges = denyRanges;
        this.denyAsns = Set.copyOf(denyAsns);
    }

    /**
     * Parses entries such as {@code 203.0.113.7}, {@code 203.0.113.0/24} or {@code AS64500}.
     *
     * @param onInvalid receives every entry that could not be parsed
     */
    public static AddressRules parse(
            final List<String> allow, final List<String> deny, final Consumer<String> onInvalid) {
        final RangeIndex.Builder allowRanges = RangeIndex.builder();
        final Set<Integer> allowAsns = new HashSet<>();
        final RangeIndex.Builder denyRanges = RangeIndex.builder();
        final Set<Integer> denyAsns = new HashSet<>();
        parseInto(allow, allowRanges, allowAsns, onInvalid);
        parseInto(deny, denyRanges, denyAsns, onInvalid);
        return new AddressRules(allowRanges.build(true), allowAsns, denyRanges.build(true), denyAsns);
    }

    public static AddressRules none() {
        return parse(List.of(), List.of(), entry -> {});
    }

    public Decision decide(final InetAddress address, final int asn) {
        if (this.allowRanges.contains(address) || (asn > 0 && this.allowAsns.contains(asn))) {
            return Decision.ALLOW;
        }
        if (this.denyRanges.contains(address) || (asn > 0 && this.denyAsns.contains(asn))) {
            return Decision.DENY;
        }
        return Decision.NONE;
    }

    private static void parseInto(
            final List<String> entries,
            final RangeIndex.Builder ranges,
            final Set<Integer> asns,
            final Consumer<String> onInvalid) {
        for (final String raw : entries) {
            final String entry = raw.strip();
            try {
                if (entry.toUpperCase(Locale.ROOT).startsWith("AS")) {
                    final int asn = Integer.parseInt(entry.substring(2));
                    if (asn <= 0) {
                        throw new IllegalArgumentException("ASN must be positive");
                    }
                    asns.add(asn);
                } else {
                    ranges.addCidr(entry, 0);
                }
            } catch (final IllegalArgumentException exception) {
                onInvalid.accept(raw);
            }
        }
    }
}
