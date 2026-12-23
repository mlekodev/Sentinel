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

/** Turns a map canvas into the columns 1.7 clients expect, see {@link LegacyMapColumn}. */
final class MapColumns {

    private static final int HEADER = 3;

    private MapColumns() {}

    /** {@code canvas} is stored row by row; the client wants one column, top to bottom, after a 3-byte header. */
    static byte[] encode(final byte[] canvas, final int size, final int column) {
        final byte[] data = new byte[HEADER + size];
        data[1] = (byte) column;
        for (int row = 0; row < size; row++) {
            data[HEADER + row] = canvas[row * size + column];
        }
        return data;
    }
}
