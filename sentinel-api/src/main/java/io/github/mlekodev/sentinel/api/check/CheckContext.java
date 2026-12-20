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

import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Read-only facts about the connection being verified. */
public interface CheckContext {

    UUID uniqueId();

    String username();

    InetSocketAddress address();

    /** Network protocol version reported in the handshake. */
    int protocolVersion();

    /** Per-connection random source; checks must use it so runs are reproducible in tests. */
    RandomGenerator random();

    /**
     * Sends a packet to the client, bypassing the server.
     *
     * @param packet a platform packet; on Paper, a PacketEvents {@code PacketWrapper}
     * @throws IllegalArgumentException if the platform cannot send this kind of object
     */
    void send(Object packet);
}
