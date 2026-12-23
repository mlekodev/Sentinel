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
package io.github.mlekodev.sentinel.spigot;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.ref.SoftReference;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.GZIPOutputStream;
import org.tukaani.xz.XZInputStream;

/**
 * Serves PacketEvents its mapping files out of {@code mappings.xz}, where the build packs them together to keep the
 * jar under SpigotMC's 4 MB limit. Any other resource comes from the jar as usual.
 */
final class PackedMappings implements Function<String, InputStream> {

    private static final String BLOCKS = "/block_state/";

    private final Supplier<InputStream> archive;
    /** The small files, dropped when memory runs low. Block files are over 1 MB each, so they are read on demand. */
    private SoftReference<Map<String, byte[]>> small = new SoftReference<>(null);

    PackedMappings(final Supplier<InputStream> archive) {
        this.archive = archive;
    }

    @Override
    public synchronized InputStream apply(final String path) {
        if (!path.endsWith(".nbt")) {
            return PackedMappings.class.getClassLoader().getResourceAsStream(path);
        }
        try {
            final byte[] data =
                    path.contains(BLOCKS) ? readBlocks(path) : smallFiles().get(path);
            return data == null ? null : gzip(data);
        } catch (final IOException exception) {
            throw new UncheckedIOException("Could not read " + path, exception);
        }
    }

    private Map<String, byte[]> smallFiles() throws IOException {
        Map<String, byte[]> files = this.small.get();
        if (files != null) {
            return files;
        }
        files = new HashMap<>();
        try (DataInputStream in = open()) {
            for (int left = in.readInt(); left > 0; left--) {
                final String name = in.readUTF();
                if (name.contains(BLOCKS)) {
                    break; // The build puts these last.
                }
                files.put(name, readData(in));
            }
        }
        this.small = new SoftReference<>(files);
        return files;
    }

    private byte[] readBlocks(final String path) throws IOException {
        try (DataInputStream in = open()) {
            for (int left = in.readInt(); left > 0; left--) {
                if (in.readUTF().equals(path)) {
                    return readData(in);
                }
                in.skipNBytes(in.readInt());
            }
        }
        return null;
    }

    private DataInputStream open() throws IOException {
        final InputStream raw = this.archive.get();
        if (raw == null) {
            throw new IOException("mappings.xz is missing from the jar");
        }
        return new DataInputStream(new XZInputStream(raw));
    }

    private static byte[] readData(final DataInputStream in) throws IOException {
        final byte[] data = new byte[in.readInt()];
        in.readFully(data);
        return data;
    }

    /** PacketEvents expects gzip data. */
    private static InputStream gzip(final byte[] data) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream(data.length / 4 + 64);
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(data);
        }
        return new ByteArrayInputStream(out.toByteArray());
    }
}
