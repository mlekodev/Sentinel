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
package io.github.mlekodev.sentinel.common.i18n;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/** Reads nested YAML translation files into flat {@link Language} maps. */
public final class LanguageLoader {

    private LanguageLoader() {}

    public static Language load(final String tag, final InputStream input) throws IOException {
        final var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        final ConfigurationNode root =
                YamlConfigurationLoader.builder().source(() -> reader).build().load();
        final Map<String, String> flat = new LinkedHashMap<>();
        flatten(root, "", flat);
        return new Language(tag, flat);
    }

    private static void flatten(final ConfigurationNode node, final String prefix, final Map<String, String> out) {
        if (node.isMap()) {
            for (final var entry : node.childrenMap().entrySet()) {
                final String key = prefix.isEmpty() ? String.valueOf(entry.getKey()) : prefix + '.' + entry.getKey();
                flatten(entry.getValue(), key, out);
            }
        } else if (node.isList()) {
            // Multi-line messages (disconnect screens) are written as YAML lists.
            out.put(
                    prefix,
                    String.join(
                            "\n",
                            node.childrenList().stream()
                                    .map(child -> child.getString(""))
                                    .toList()));
        } else if (!node.virtual()) {
            out.put(prefix, node.getString(""));
        }
    }
}
