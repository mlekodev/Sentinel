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
package io.github.mlekodev.sentinel.common.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.objectmapping.ObjectMapper;
import org.spongepowered.configurate.util.NamingSchemes;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/** Loads {@code config.yml}, fills in defaults and writes the result back. */
public final class ConfigLoader {

    private static final String HEADER = """
            Sentinel configuration.
            Documentation: https://github.com/mlekodev/Sentinel/tree/main/docs
            """;

    private static final int INDENT = 2;

    private ConfigLoader() {}

    public static SentinelConfig load(final Path file) throws IOException {
        final YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                .path(file)
                .nodeStyle(NodeStyle.BLOCK)
                .indent(INDENT)
                .defaultOptions(options -> options.header(HEADER)
                        .serializers(builder -> builder.registerAnnotatedObjects(ObjectMapper.factoryBuilder()
                                .defaultNamingScheme(NamingSchemes.LOWER_CASE_DASHED)
                                .build())))
                .build();

        final CommentedConfigurationNode root = loader.load();
        final int version = root.node("version").getInt(SentinelConfig.CURRENT_VERSION);
        if (version > SentinelConfig.CURRENT_VERSION) {
            throw new ConfigurateException(
                    root, "config.yml is from a newer Sentinel (version " + version + "); refusing to downgrade it");
        }

        final SentinelConfig config = root.get(SentinelConfig.class, new SentinelConfig());
        config.version = SentinelConfig.CURRENT_VERSION;
        root.set(SentinelConfig.class, config);
        loader.save(root);

        // The YAML emitter drops @Comment values; add them back from the node tree.
        final String written = Files.readString(file, StandardCharsets.UTF_8);
        final String commented = YamlComments.inject(
                written, INDENT, path -> root.node(path.toArray()).comment());
        Files.writeString(file, commented, StandardCharsets.UTF_8);
        return config;
    }
}
