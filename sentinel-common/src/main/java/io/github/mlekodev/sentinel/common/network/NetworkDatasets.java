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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/** Reads the public datasets that back {@link NetworkDatabase}. Missing files are skipped. */
public final class NetworkDatasets {

    /** iptoasn.com combined IPv4/IPv6 table: {@code start end asn country name}, tab-separated. */
    public static final String IP2ASN = "ip2asn-combined.tsv.gz";
    /** One CIDR per line. */
    public static final String DATACENTER = "datacenter-ipv4.txt";
    /** One CIDR per line. */
    public static final String VPN = "vpn-ipv4.txt";
    /** One address per line. */
    public static final String TOR = "tor-exits.txt";

    private NetworkDatasets() {}

    public static NetworkDatabase load(final Path directory, final AsnClassifier classifier) throws IOException {
        final RangeIndex.Builder asnRanges = RangeIndex.builder();
        final Map<Integer, NetworkDatabase.AsnRecord> asns = new HashMap<>();
        final Path ip2asn = directory.resolve(IP2ASN);
        if (Files.isRegularFile(ip2asn)) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new GZIPInputStream(Files.newInputStream(ip2asn)), StandardCharsets.UTF_8))) {
                readIp2Asn(reader, asnRanges, asns);
            }
        }
        return new NetworkDatabase(
                asnRanges.build(false),
                asns,
                readCidrFile(directory.resolve(DATACENTER)),
                readCidrFile(directory.resolve(VPN)),
                readAddressFile(directory.resolve(TOR)),
                classifier);
    }

    static void readIp2Asn(
            final BufferedReader reader,
            final RangeIndex.Builder ranges,
            final Map<Integer, NetworkDatabase.AsnRecord> asns)
            throws IOException {
        String line;
        while ((line = reader.readLine()) != null) {
            final String[] fields = line.split("\t", 5);
            if (fields.length < 3) {
                continue;
            }
            final long asn;
            try {
                asn = Long.parseLong(fields[2].strip());
            } catch (final NumberFormatException exception) {
                continue;
            }
            // 0 marks unrouted space; 32-bit private ASNs do not fit an int and are never public.
            if (asn <= 0 || asn > Integer.MAX_VALUE) {
                continue;
            }
            final Optional<InetAddress> start = Addresses.parseLiteral(fields[0]);
            final Optional<InetAddress> end = Addresses.parseLiteral(fields[1]);
            if (start.isEmpty() || end.isEmpty()) {
                continue;
            }
            try {
                ranges.addRange(start.get(), end.get(), (int) asn);
            } catch (final IllegalArgumentException exception) {
                continue;
            }
            final String country = fields.length > 3 && !fields[3].equals("None") ? fields[3].strip() : null;
            final String name = fields.length > 4 ? fields[4].strip() : null;
            asns.putIfAbsent((int) asn, new NetworkDatabase.AsnRecord(country, name));
        }
    }

    static RangeIndex readCidrs(final BufferedReader reader) throws IOException {
        final RangeIndex.Builder builder = RangeIndex.builder();
        String line;
        while ((line = reader.readLine()) != null) {
            final String entry = line.strip();
            if (entry.isEmpty() || entry.startsWith("#")) {
                continue;
            }
            try {
                builder.addCidr(entry, 0);
            } catch (final IllegalArgumentException ignored) {
                // Skip malformed lines rather than discard the whole list.
            }
        }
        return builder.build(true);
    }

    static Set<InetAddress> readAddresses(final BufferedReader reader) throws IOException {
        final Set<InetAddress> addresses = new HashSet<>();
        String line;
        while ((line = reader.readLine()) != null) {
            Addresses.parseLiteral(line).ifPresent(addresses::add);
        }
        return addresses;
    }

    private static RangeIndex readCidrFile(final Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return RangeIndex.empty();
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return readCidrs(reader);
        }
    }

    private static Set<InetAddress> readAddressFile(final Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return Set.of();
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return readAddresses(reader);
        }
    }
}
