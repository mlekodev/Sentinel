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
package io.github.mlekodev.sentinel.api.network;

import org.jspecify.annotations.Nullable;

/**
 * What Sentinel knows about an IP address.
 *
 * @param category the network classification
 * @param asn the autonomous system number, or {@code 0} when unknown
 * @param organization the AS owner name, if known
 * @param countryCode ISO 3166-1 alpha-2 country code, if known
 */
public record NetworkInfo(
        NetworkCategory category,
        int asn,
        @Nullable String organization,
        @Nullable String countryCode) {

    public static final NetworkInfo UNKNOWN = new NetworkInfo(NetworkCategory.UNKNOWN, 0, null, null);
}
