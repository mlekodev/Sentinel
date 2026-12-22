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
package io.github.mlekodev.sentinel.spigot.limbo;

import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.netty.buffer.ByteBuf;

/** Packets as seen by the reconfiguration bubble on Paper. */
sealed interface LimboPacket {

    /** A copy of an encoded server packet (id and payload), owned by the bubble until sent or released. */
    record Raw(ByteBuf buffer) implements LimboPacket {}

    /** A packet built by Sentinel. */
    record Wrapped(PacketWrapper<?> wrapper) implements LimboPacket {}

    /** A configuration keep-alive from the server. */
    record KeepAlive(long id) implements LimboPacket {}

    /** A configuration ping from the server. */
    record Ping(int id) implements LimboPacket {}

    /** Placeholder for packets the bubble only classifies and never keeps. */
    enum Marker implements LimboPacket {
        NONE
    }
}
