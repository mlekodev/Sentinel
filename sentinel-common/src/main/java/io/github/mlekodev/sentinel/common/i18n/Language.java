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

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One loaded translation file: a flat map of dotted keys to MiniMessage templates.
 *
 * @param tag the locale tag, e.g. {@code pl_PL}
 * @param messages flattened entries, e.g. {@code limbo.verifying -> "<muted>Verifying..."}
 */
public record Language(String tag, Map<String, String> messages) {

    public Language {
        Objects.requireNonNull(tag, "tag");
        messages = Map.copyOf(messages);
    }

    public Optional<String> get(final String key) {
        return Optional.ofNullable(this.messages.get(key));
    }

    /**
     * Returns this language with every key it lacks taken from {@code defaults}. Keys present here always win,
     * so an operator's edited file keeps its wording while keys added by a plugin update still resolve.
     */
    public Language withDefaults(final Language defaults) {
        final java.util.Map<String, String> merged = new java.util.HashMap<>(defaults.messages());
        merged.putAll(this.messages);
        return new Language(this.tag, merged);
    }
}
