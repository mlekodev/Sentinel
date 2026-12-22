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

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;

/**
 * Puts a filled map into a hotbar slot for clients before 1.12, which PacketEvents has no item mappings for (it
 * would send an empty slot). Those clients all use item id 358 for {@code filled_map} and read the map id from the
 * item's damage value, so the slot is written by hand in their format.
 */
final class LegacyMapSlot extends WrapperPlayServerSetSlot {

    /** {@code minecraft:filled_map} on every protocol from 1.7 to 1.12. */
    static final int FILLED_MAP_ID = 358;

    private final int mapId;
    /** The player's version; the wrapper's own version is not the client's when built by hand. */
    private final ClientVersion version;

    LegacyMapSlot(final ClientVersion version, final int slot, final int mapId) {
        super(0, 0, slot, ItemStack.EMPTY);
        this.version = version;
        this.mapId = mapId;
    }

    /** Whether {@code version} needs this hand-written slot instead of PacketEvents' item mapping. */
    static boolean needed(final ClientVersion version) {
        return version.isOlderThan(ClientVersion.V_1_12);
    }

    @Override
    public void write() {
        writeByte(getWindowId());
        writeShort(getSlot());
        writeShort(FILLED_MAP_ID);
        writeByte(1);
        writeShort(this.mapId);
        if (this.version.isOlderThan(ClientVersion.V_1_8)) {
            writeShort(-1); // 1.7: no NBT, as a length prefix
        } else {
            writeByte(0); // 1.8+: no NBT, as TAG_End
        }
    }
}
