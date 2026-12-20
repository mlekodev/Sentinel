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

/** Classification of the network an IP address belongs to. */
public enum NetworkCategory {
    /** Home broadband: fibre, cable, DSL. */
    RESIDENTIAL(true),
    /** Mobile carrier (LTE/5G), usually behind CGNAT. */
    MOBILE(true),
    /** Datacenter, cloud or hosting provider. */
    HOSTING(false),
    /** Commercial VPN or proxy service. */
    VPN(false),
    /** Tor exit node. */
    TOR(false),
    /** No data available for this address. */
    UNKNOWN(true);

    private final boolean consumer;

    NetworkCategory(final boolean consumer) {
        this.consumer = consumer;
    }

    /** Returns {@code true} for networks real players normally connect from. */
    public boolean isConsumer() {
        return this.consumer;
    }
}
