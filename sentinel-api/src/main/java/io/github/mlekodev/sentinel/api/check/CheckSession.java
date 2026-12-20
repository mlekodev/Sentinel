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
package io.github.mlekodev.sentinel.api.check;

/**
 * Per-connection state of a running {@link Check}.
 *
 * <p>Sessions are driven from the connection's event loop, so they are never called concurrently.
 */
public interface CheckSession {

    /** Called on every client tick of the limbo (50 ms). */
    default void tick() {}

    /**
     * Offers an inbound packet to this session.
     *
     * @param packet the decoded packet, as provided by the platform layer
     * @return {@code true} if the session consumed the packet
     */
    boolean handle(Object packet);

    /** Returns the outcome, or {@link CheckResult#PENDING} while the check is still running. */
    CheckResult result();
}
