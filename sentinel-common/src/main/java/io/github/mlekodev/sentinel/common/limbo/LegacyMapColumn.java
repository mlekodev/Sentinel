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
package io.github.mlekodev.sentinel.common.limbo;

import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;

/**
 * One column of a map for 1.7 clients, whose map packet differs from every later version: a map id and a byte
 * array holding a type (0 for pixels), the column, the first row and the pixels from top to bottom.
 */
final class LegacyMapColumn extends PacketWrapper<LegacyMapColumn> {

    private final int mapId;
    private final byte[] data;

    LegacyMapColumn(final int mapId, final byte[] canvas, final int size, final int column) {
        super(PacketType.Play.Server.MAP_DATA);
        this.mapId = mapId;
        this.data = MapColumns.encode(canvas, size, column);
    }

    @Override
    public void write() {
        writeVarInt(this.mapId);
        writeShort(this.data.length);
        writeBytes(this.data);
    }
}
