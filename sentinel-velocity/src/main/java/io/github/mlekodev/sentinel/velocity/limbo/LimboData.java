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

import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.util.mappings.SynchronizedRegistriesHandler;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerRegistryData;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerRegistryData.RegistryElement;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Registries and tags of one protocol version, generated from Mojang's server jars by {@code tools/limbo-data}.
 *
 * <p>Registries go out as names only (the client takes the data from its vanilla pack), but tags must always come
 * from the server: since 1.21 enchantments and wolf variants refer to them, and a client without them cannot load
 * its own registry data.
 */
final class LimboData {

    private static final Map<Integer, Optional<LimboData>> CACHE = new ConcurrentHashMap<>();

    /** Registry name to entry names, in network order. */
    private final Map<String, List<String>> registries;
    /** Registry name to tag names. */
    private final Map<String, List<String>> tags;

    LimboData(final Map<String, List<String>> registries, final Map<String, List<String>> tags) {
        this.registries = registries;
        this.tags = tags;
    }

    /** The data for {@code protocol}, or {@code null} when this Sentinel build has none. */
    static @Nullable LimboData forProtocol(final int protocol) {
        return CACHE.computeIfAbsent(protocol, LimboData::load).orElse(null);
    }

    private static Optional<LimboData> load(final int protocol) {
        try (InputStream in = LimboData.class.getResourceAsStream("/limbo/" + protocol + ".txt")) {
            if (in == null) {
                return Optional.empty();
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                return Optional.of(parse(reader.lines().toList()));
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    static LimboData parse(final List<String> lines) {
        final Map<String, List<String>> registries = new LinkedHashMap<>();
        final Map<String, List<String>> tags = new LinkedHashMap<>();
        List<String> current = null;
        for (final String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            final String[] parts = line.split(" ");
            switch (parts[0]) {
                case "registry" -> current = registries.computeIfAbsent(parts[1], key -> new ArrayList<>());
                case "entry" -> {
                    if (current == null) {
                        throw new IllegalArgumentException("entry before any registry: " + line);
                    }
                    current.add(parts[1]);
                }
                case "tag" ->
                    tags.computeIfAbsent(parts[1], key -> new ArrayList<>()).add(parts[2]);
                default -> throw new IllegalArgumentException("unknown line: " + line);
            }
        }
        return new LimboData(registries, tags);
    }

    /** Position of {@code entry} in {@code registry} as sent to the client, or -1. */
    int indexOf(final String registry, final String entry) {
        return this.registries.getOrDefault(registry, List.of()).indexOf(entry);
    }

    /**
     * The registries a client of this version synchronizes, as names only.
     *
     * @throws IllegalStateException if PacketEvents changed its internals; callers skip the limbo then
     */
    List<WrapperConfigServerRegistryData> registryPackets() {
        final Set<String> synced = synchronizedRegistries();
        final List<WrapperConfigServerRegistryData> packets = new ArrayList<>();
        this.registries.forEach((registry, entries) -> {
            if (synced.contains(registry) && !entries.isEmpty()) {
                packets.add(new WrapperConfigServerRegistryData(
                        new ResourceLocation(registry),
                        entries.stream()
                                .map(entry -> new RegistryElement(new ResourceLocation(entry), null))
                                .toList()));
            }
        });
        return packets;
    }

    /** Every tag the client can bind: tags of synchronized and built-in registries, all empty. */
    ConfigurationTags tagsPacket() {
        return new ConfigurationTags(tagsFor(synchronizedRegistries()));
    }

    /**
     * A tag belongs to a registry the client has when that registry is synchronized, or when it is not data driven
     * at all (blocks, items, fluids, ...). Tags of server-only registries such as structures are left out.
     */
    Map<String, List<String>> tagsFor(final Set<String> synced) {
        final Map<String, List<String>> result = new LinkedHashMap<>();
        this.tags.forEach((registry, names) -> {
            if (synced.contains(registry) || !this.registries.containsKey(registry)) {
                result.put(registry, names);
            }
        });
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> synchronizedRegistries() {
        try {
            final Field keys = SynchronizedRegistriesHandler.class.getDeclaredField("REGISTRY_KEYS");
            keys.setAccessible(true);
            return ((Map<ResourceLocation, ?>) keys.get(null))
                    .keySet().stream().map(ResourceLocation::toString).collect(Collectors.toUnmodifiableSet());
        } catch (final ReflectiveOperationException | RuntimeException exception) {
            throw new IllegalStateException("PacketEvents changed its registry internals", exception);
        }
    }
}
