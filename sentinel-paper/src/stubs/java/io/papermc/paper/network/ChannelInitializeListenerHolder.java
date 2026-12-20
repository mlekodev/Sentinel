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
package io.papermc.paper.network;

import net.kyori.adventure.key.Key;

/**
 * Compile-only stub of Paper's server class. Never packaged; the server's own class is used at
 * runtime.
 */
public final class ChannelInitializeListenerHolder {

    private ChannelInitializeListenerHolder() {}

    public static boolean hasListener(final Key key) {
        throw new UnsupportedOperationException("stub");
    }

    public static void addListener(final Key key, final ChannelInitializeListener listener) {
        throw new UnsupportedOperationException("stub");
    }

    public static ChannelInitializeListener removeListener(final Key key) {
        throw new UnsupportedOperationException("stub");
    }
}
