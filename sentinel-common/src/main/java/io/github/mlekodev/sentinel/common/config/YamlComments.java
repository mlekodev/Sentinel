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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Inserts node comments into block-style YAML.
 *
 * <p>Configurate's YAML loader keeps {@code @Comment} values on the node tree but does not emit
 * them. This walks the serialized text, rebuilds each key's path from its indentation and writes
 * the comment above the key, at the same indentation.
 */
final class YamlComments {

    private YamlComments() {}

    /**
     * @param yaml block-style YAML using {@code indent} spaces per level
     * @param indent spaces per nesting level
     * @param commentFor returns the comment for a key path, or {@code null} for none
     */
    static String inject(
            final String yaml, final int indent, final Function<List<String>, @Nullable String> commentFor) {
        final List<String> path = new ArrayList<>();
        final StringBuilder out = new StringBuilder(yaml.length() + 1024);

        for (final String line : yaml.split("\n", -1)) {
            final String trimmed = line.stripLeading();
            final int depth = (line.length() - trimmed.length()) / indent;
            final int colon = trimmed.indexOf(':');
            final boolean isKey = !trimmed.isEmpty()
                    && !trimmed.startsWith("#")
                    && !trimmed.startsWith("- ")
                    && colon > 0
                    && (colon == trimmed.length() - 1 || trimmed.charAt(colon + 1) == ' ');

            if (isKey && depth <= path.size()) {
                path.subList(depth, path.size()).clear();
                path.add(trimmed.substring(0, colon));
                final String comment = commentFor.apply(List.copyOf(path));
                if (comment != null && !comment.isBlank()) {
                    final String pad = " ".repeat(depth * indent);
                    for (final String commentLine : comment.split("\n")) {
                        out.append(pad).append("# ").append(commentLine).append('\n');
                    }
                }
            }
            out.append(line).append('\n');
        }
        // split(-1) yields a trailing empty element for text ending in '\n'; drop the extra newline.
        out.setLength(out.length() - 1);
        return out.toString();
    }
}
