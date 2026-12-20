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
package io.github.mlekodev.sentinel.common.registry;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Thread-safe registry of entries keyed by a stable lowercase id. */
public class SimpleRegistry<T> {

    private final Map<String, T> entries = new ConcurrentHashMap<>();
    private final Function<T, String> idOf;

    protected SimpleRegistry(final Function<T, String> idOf) {
        this.idOf = idOf;
    }

    public void register(final T entry) {
        Objects.requireNonNull(entry, "entry");
        final String id = this.idOf.apply(entry);
        if (!id.matches("[a-z0-9][a-z0-9-]*")) {
            throw new IllegalArgumentException("id must be lowercase kebab-case: " + id);
        }
        if (this.entries.putIfAbsent(id, entry) != null) {
            throw new IllegalStateException("duplicate id: " + id);
        }
    }

    public void unregister(final String id) {
        this.entries.remove(id);
    }

    public Optional<T> get(final String id) {
        return Optional.ofNullable(this.entries.get(id));
    }

    public Collection<T> all() {
        return List.copyOf(this.entries.values());
    }
}
