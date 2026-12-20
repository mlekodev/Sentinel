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

import io.github.mlekodev.sentinel.api.network.NetworkCategory;
import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import io.github.mlekodev.sentinel.api.network.NetworkIntelligence;
import java.net.InetAddress;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Immutable snapshot of all network datasets. Lookups are lock-free and never do I/O. */
public final class NetworkDatabase implements NetworkIntelligence {

    /** Owner details of an autonomous system. */
    public record AsnRecord(
            @Nullable String country, @Nullable String name) {}

    /** A database with no data; every address is {@link NetworkCategory#UNKNOWN}. */
    public static final NetworkDatabase EMPTY = new NetworkDatabase(
            RangeIndex.empty(),
            Map.of(),
            RangeIndex.empty(),
            RangeIndex.empty(),
            Set.of(),
            new AsnClassifier(Map.of()));

    private final RangeIndex asnRanges;
    private final Map<Integer, AsnRecord> asns;
    private final RangeIndex datacenters;
    private final RangeIndex vpns;
    private final Set<InetAddress> torExits;
    private final AsnClassifier classifier;

    public NetworkDatabase(
            final RangeIndex asnRanges,
            final Map<Integer, AsnRecord> asns,
            final RangeIndex datacenters,
            final RangeIndex vpns,
            final Set<InetAddress> torExits,
            final AsnClassifier classifier) {
        this.asnRanges = asnRanges;
        this.asns = Map.copyOf(asns);
        this.datacenters = datacenters;
        this.vpns = vpns;
        this.torExits = Set.copyOf(torExits);
        this.classifier = classifier;
    }

    @Override
    public NetworkInfo lookup(final InetAddress address) {
        final int asn = this.asnRanges.find(address);
        final AsnRecord record = asn > 0 ? this.asns.get(asn) : null;
        final String organization = record == null ? null : record.name();
        final String country = record == null ? null : record.country();

        final NetworkCategory category;
        if (this.torExits.contains(address)) {
            category = NetworkCategory.TOR;
        } else if (this.vpns.contains(address)) {
            category = NetworkCategory.VPN;
        } else if (this.datacenters.contains(address)) {
            category = NetworkCategory.HOSTING;
        } else if (asn <= 0) {
            category = NetworkCategory.UNKNOWN;
        } else {
            category = this.classifier.classify(asn, organization);
        }
        return new NetworkInfo(category, Math.max(asn, 0), organization, country);
    }

    /** One-line summary for the console. */
    public String describe() {
        return "%,d ASN ranges, %,d datacenter ranges, %,d VPN ranges, %,d Tor exits, %,d curated ASNs"
                .formatted(
                        this.asnRanges.size(),
                        this.datacenters.size(),
                        this.vpns.size(),
                        this.torExits.size(),
                        this.classifier.curatedCount());
    }
}
