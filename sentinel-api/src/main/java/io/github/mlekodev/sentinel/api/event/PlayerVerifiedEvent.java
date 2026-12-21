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
package io.github.mlekodev.sentinel.api.event;

import io.github.mlekodev.sentinel.api.risk.RiskScore;
import java.net.InetAddress;
import java.util.UUID;

/** Fired, off the main thread, when a connection passes the limbo and, if required, the captcha. */
public final class PlayerVerifiedEvent {

    private final UUID uniqueId;
    private final String username;
    private final InetAddress address;
    private final RiskScore risk;

    public PlayerVerifiedEvent(
            final UUID uniqueId, final String username, final InetAddress address, final RiskScore risk) {
        this.uniqueId = uniqueId;
        this.username = username;
        this.address = address;
        this.risk = risk;
    }

    public UUID uniqueId() {
        return this.uniqueId;
    }

    public String username() {
        return this.username;
    }

    public InetAddress address() {
        return this.address;
    }

    /** Residual risk accumulated during verification. */
    public RiskScore risk() {
        return this.risk;
    }
}
