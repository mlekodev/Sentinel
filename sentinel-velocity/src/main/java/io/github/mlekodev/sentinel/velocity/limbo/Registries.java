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

import com.github.retrooper.packetevents.protocol.mapper.MappedEntity;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.util.mappings.IRegistry;
import com.github.retrooper.packetevents.util.mappings.SynchronizedRegistriesHandler;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerRegistryData;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerRegistryData.RegistryElement;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds the registries a client needs before it may enter the play state, as names only.
 *
 * <p>Sentinel and the client agree on the vanilla {@code minecraft:core} pack first, so every entry can be sent
 * without data and the client fills it in from its own copy of the game. The list of registries and their entries
 * per version comes from PacketEvents, so a new Minecraft version only needs a newer PacketEvents.
 */
final class Registries {

    private Registries() {}

    /** Every synchronized registry PacketEvents knows, with the entries that exist in {@code version}. */
    static List<WrapperConfigServerRegistryData> forVersion(final ClientVersion version) {
        final List<WrapperConfigServerRegistryData> packets = new ArrayList<>();
        for (final IRegistry<?> registry : synchronizedRegistries()) {
            final List<RegistryElement> elements = registry.getEntries().stream()
                    .filter(entry -> entry.getId(version) >= 0)
                    .sorted(Comparator.comparingInt(entry -> entry.getId(version)))
                    .map(entry -> new RegistryElement(entry.getName(), null))
                    .toList();
            if (!elements.isEmpty()) {
                packets.add(new WrapperConfigServerRegistryData(registry.getRegistryKey(), elements));
            }
        }
        return packets;
    }

    /** Index of {@code name} in {@code registry} for {@code version}, or -1. */
    static int idOf(final IRegistry<? extends MappedEntity> registry, final String name, final ClientVersion version) {
        final MappedEntity entry = registry.getByName(version, name);
        return entry == null ? -1 : entry.getId(version);
    }

    @SuppressWarnings("unchecked")
    private static List<IRegistry<?>> synchronizedRegistries() {
        try {
            final Field keys = SynchronizedRegistriesHandler.class.getDeclaredField("REGISTRY_KEYS");
            keys.setAccessible(true);
            final Set<ResourceLocation> names = ((Map<ResourceLocation, ?>) keys.get(null)).keySet();
            final List<IRegistry<?>> registries = new ArrayList<>();
            for (final ResourceLocation name : names) {
                final Object entry = SynchronizedRegistriesHandler.getRegistryEntry(name);
                final Field base = entry.getClass().getDeclaredField("baseRegistry");
                base.setAccessible(true);
                registries.add((IRegistry<?>) base.get(entry));
            }
            return registries;
        } catch (final ReflectiveOperationException | RuntimeException exception) {
            throw new IllegalStateException("PacketEvents changed its registry internals", exception);
        }
    }
}
