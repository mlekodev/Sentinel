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
package io.github.mlekodev.sentinel.api.check;

import java.time.Duration;

/**
 * A verification step that runs while a connection is held in the limbo.
 *
 * <p>Implementations must be stateless; per-connection state belongs in the {@link CheckSession}
 * returned by {@link #start(CheckContext)}. Sentinel picks a random subset of enabled checks for
 * each connection and runs them in random order, so a check must not rely on running before or
 * after another one.
 */
public interface Check {

    /** Stable, lowercase identifier used in configuration and logs, e.g. {@code "teleport-echo"}. */
    String id();

    /** Upper bound for how long this check may take before it counts as failed. */
    Duration timeout();

    /** Starts the check for one connection. */
    CheckSession start(CheckContext context);
}
