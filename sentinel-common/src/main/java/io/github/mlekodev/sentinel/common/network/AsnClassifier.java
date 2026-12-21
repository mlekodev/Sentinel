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
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Classifies an autonomous system as hosting, VPN, mobile or residential.
 *
 * <p>A curated list of well-known ASNs wins; everything else is classified from keywords in the
 * AS name. Any network that matches nothing is treated as a residential ISP, because the filter's
 * goal is to reject what is clearly not a home or mobile connection.
 */
public final class AsnClassifier {

    private static final Pattern VPN =
            Pattern.compile("vpn|\\bprox(y|ies)\\b|\\banonymi[sz]er", Pattern.CASE_INSENSITIVE);
    private static final Pattern HOSTING = Pattern.compile(
            "\\b(hosting|hoster|host|cloud|servers?|data ?cent(er|re)s?|vps|vds|colo|colocation|dedicated|cdn)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MOBILE =
            Pattern.compile("\\b(mobile|mobil|movil|wireless|cellular|lte|5g|gsm)\\b", Pattern.CASE_INSENSITIVE);

    private final Map<Integer, NetworkCategory> curated;

    public AsnClassifier(final Map<Integer, NetworkCategory> curated) {
        this.curated = Map.copyOf(curated);
    }

    /**
     * Reads a curated list with lines such as {@code AS16509 hosting  # Amazon}. Categories are
     * {@code hosting}, {@code vpn} and {@code mobile}; {@code #} starts a comment.
     */
    /** Loads the ASN list bundled with Sentinel ({@code network/asns.txt}). */
    public static AsnClassifier bundled() throws IOException {
        try (InputStream in = AsnClassifier.class.getResourceAsStream("/network/asns.txt")) {
            if (in == null) {
                throw new IOException("network/asns.txt is missing from the plugin jar");
            }
            return load(in);
        }
    }

    public static AsnClassifier load(final InputStream input) throws IOException {
        final Map<Integer, NetworkCategory> entries = new HashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                final int hash = line.indexOf('#');
                final String content = (hash >= 0 ? line.substring(0, hash) : line).strip();
                if (content.isEmpty()) {
                    continue;
                }
                final String[] parts = content.split("\\s+");
                if (parts.length != 2 || !parts[0].toUpperCase(Locale.ROOT).startsWith("AS")) {
                    throw new IOException("line " + number + ": expected 'AS<number> <category>'");
                }
                try {
                    entries.put(
                            Integer.parseInt(parts[0].substring(2)),
                            NetworkCategory.valueOf(parts[1].toUpperCase(Locale.ROOT)));
                } catch (final IllegalArgumentException exception) {
                    throw new IOException("line " + number + ": " + exception.getMessage(), exception);
                }
            }
        }
        return new AsnClassifier(entries);
    }

    public NetworkCategory classify(final int asn, final @Nullable String name) {
        final NetworkCategory listed = this.curated.get(asn);
        if (listed != null) {
            return listed;
        }
        if (name == null || name.isBlank()) {
            return NetworkCategory.RESIDENTIAL;
        }
        if (VPN.matcher(name).find()) {
            return NetworkCategory.VPN;
        }
        if (HOSTING.matcher(name).find()) {
            return NetworkCategory.HOSTING;
        }
        if (MOBILE.matcher(name).find()) {
            return NetworkCategory.MOBILE;
        }
        return NetworkCategory.RESIDENTIAL;
    }

    public int curatedCount() {
        return this.curated.size();
    }
}
