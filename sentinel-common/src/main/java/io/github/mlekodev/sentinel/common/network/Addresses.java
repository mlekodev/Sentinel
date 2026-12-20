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
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.regex.Pattern;

/** Parses IP literals without ever falling back to a DNS lookup. */
public final class Addresses {

    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]+");

    private Addresses() {}

    /**
     * Parses {@code text} as an IPv4 or IPv6 literal.
     *
     * <p>Unlike {@link InetAddress#getByName(String)}, a host name is rejected rather than resolved,
     * so configuration entries and command arguments can never trigger network I/O.
     */
    public static Optional<InetAddress> parseLiteral(final String text) {
        final String value = text.strip();
        if (value.isEmpty()) {
            return Optional.empty();
        }
        if (value.indexOf(':') >= 0) {
            // The JDK parses anything containing ':' as an IPv6 literal and never resolves it.
            if (!IPV6.matcher(value).matches()) {
                return Optional.empty();
            }
            try {
                return Optional.of(InetAddress.getByName(value));
            } catch (final UnknownHostException exception) {
                return Optional.empty();
            }
        }
        return parseIpv4(value);
    }

    private static Optional<InetAddress> parseIpv4(final String value) {
        final String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return Optional.empty();
        }
        final byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) {
            final String part = parts[i];
            if (part.isEmpty() || part.length() > 3) {
                return Optional.empty();
            }
            int octet = 0;
            for (int j = 0; j < part.length(); j++) {
                final char c = part.charAt(j);
                if (c < '0' || c > '9') {
                    return Optional.empty();
                }
                octet = octet * 10 + (c - '0');
            }
            if (octet > 255) {
                return Optional.empty();
            }
            bytes[i] = (byte) octet;
        }
        try {
            return Optional.of(InetAddress.getByAddress(bytes));
        } catch (final UnknownHostException exception) {
            return Optional.empty();
        }
    }
}
