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
import io.github.mlekodev.sentinel.common.limiter.Throttle;
import java.net.InetAddress;
import java.util.Locale;

/** Decides whether a connection may join based on the network it comes from. */
public final class NetworkFilter {

    /**
     * @param allowed whether the connection may continue
     * @param info what is known about the address
     * @param reason {@code local}, {@code allowlist}, {@code denylist} or the lowercase category
     */
    public record Verdict(boolean allowed, NetworkInfo info, String reason) {}

    private final NetworkIntelligence intelligence;
    private final AddressRules rules;
    private final boolean allowUnknown;

    public NetworkFilter(final NetworkIntelligence intelligence, final AddressRules rules, final boolean allowUnknown) {
        this.intelligence = intelligence;
        this.rules = rules;
        this.allowUnknown = allowUnknown;
    }

    public Verdict check(final InetAddress address) {
        // Proxies, containers and LAN players connect from private space; there is nothing to look up.
        if (Throttle.isExempt(address)) {
            return new Verdict(true, NetworkInfo.UNKNOWN, "local");
        }
        final NetworkInfo info = this.intelligence.lookup(address);
        switch (this.rules.decide(address, info.asn())) {
            case ALLOW -> {
                return new Verdict(true, info, "allowlist");
            }
            case DENY -> {
                return new Verdict(false, info, "denylist");
            }
            case NONE -> {}
        }
        final NetworkCategory category = info.category();
        final boolean allowed = category == NetworkCategory.UNKNOWN ? this.allowUnknown : category.isConsumer();
        return new Verdict(allowed, info, category.name().toLowerCase(Locale.ROOT));
    }
}
