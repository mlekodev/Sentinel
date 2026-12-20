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
package io.github.mlekodev.sentinel.api;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Static access to the running {@link Sentinel} instance. */
public final class SentinelProvider {

    private static volatile @Nullable Sentinel instance;

    private SentinelProvider() {}

    /**
     * Returns the running Sentinel instance.
     *
     * @throws IllegalStateException if Sentinel is not enabled
     */
    public static Sentinel get() {
        final Sentinel current = instance;
        if (current == null) {
            throw new IllegalStateException("Sentinel is not enabled");
        }
        return current;
    }

    /** Internal: called by the plugin on enable and disable. */
    public static void register(final @Nullable Sentinel sentinel) {
        instance = sentinel;
    }

    /** Internal: clears the instance only if it is still the given one. */
    public static void unregister(final Sentinel sentinel) {
        Objects.requireNonNull(sentinel, "sentinel");
        if (instance == sentinel) {
            instance = null;
        }
    }
}
