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
package io.github.mlekodev.sentinel.common.update;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A release version such as {@code 1.2.0}, {@code v1.2.0} (a Git tag) or {@code 1.3.0-SNAPSHOT}.
 *
 * <p>Numeric parts compare as numbers, missing parts count as zero ({@code 1.0 == 1.0.0}), and a version with a
 * suffix after {@code -} is a pre-release that sorts before the same version without one.
 */
public record Version(List<Integer> parts, boolean preRelease) implements Comparable<Version> {

    public Version {
        parts = List.copyOf(parts);
    }

    /** Parses {@code raw}, or returns empty when it is not a dotted version. Build metadata after {@code +} is ignored. */
    public static Optional<Version> parse(final String raw) {
        String text = raw.strip();
        if (text.startsWith("v") || text.startsWith("V")) {
            text = text.substring(1);
        }
        final int plus = text.indexOf('+');
        if (plus >= 0) {
            text = text.substring(0, plus);
        }
        final int dash = text.indexOf('-');
        final boolean preRelease = dash >= 0;
        final String core = preRelease ? text.substring(0, dash) : text;
        if (core.isEmpty()) {
            return Optional.empty();
        }

        final List<Integer> parts = new ArrayList<>();
        for (final String part : core.split("\\.", -1)) {
            if (part.isEmpty() || !part.chars().allMatch(Character::isDigit) || part.length() > 9) {
                return Optional.empty();
            }
            parts.add(Integer.parseInt(part));
        }
        return Optional.of(new Version(parts, preRelease));
    }

    public boolean isNewerThan(final Version other) {
        return compareTo(other) > 0;
    }

    @Override
    public int compareTo(final Version other) {
        final int length = Math.max(this.parts.size(), other.parts.size());
        for (int i = 0; i < length; i++) {
            final int compared = Integer.compare(part(i), other.part(i));
            if (compared != 0) {
                return compared;
            }
        }
        return Boolean.compare(other.preRelease, this.preRelease);
    }

    private int part(final int index) {
        return index < this.parts.size() ? this.parts.get(index) : 0;
    }
}
