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
package io.github.mlekodev.sentinel.velocity.limbo;

import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import java.util.List;
import java.util.Map;

/** Configuration-phase {@code UpdateTags} with empty tags; PacketEvents only ships the play-state wrapper. */
final class ConfigurationTags extends PacketWrapper<ConfigurationTags> {

    private final Map<String, List<String>> tags;

    ConfigurationTags(final Map<String, List<String>> tags) {
        super(PacketType.Configuration.Server.UPDATE_TAGS);
        this.tags = tags;
    }

    @Override
    public void write() {
        writeVarInt(this.tags.size());
        this.tags.forEach((registry, names) -> {
            writeIdentifier(new ResourceLocation(registry));
            writeVarInt(names.size());
            for (final String name : names) {
                writeIdentifier(new ResourceLocation(name));
                writeVarInt(0);
            }
        });
    }
}
