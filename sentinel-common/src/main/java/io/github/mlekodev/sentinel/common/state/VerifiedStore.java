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
package io.github.mlekodev.sentinel.common.state;

import java.time.Duration;
import java.util.UUID;

/** Remembers players who passed verification so they can rejoin without repeating it. */
public interface VerifiedStore {

    boolean isVerified(UUID uniqueId);

    void markVerified(UUID uniqueId, Duration validFor);

    void revoke(UUID uniqueId);

    /**
     * Lets a player skip verification on their next join only, for example after staff checked them. An unused pass
     * expires after a few minutes, so a stale one cannot be used much later.
     */
    void grantPass(UUID uniqueId);

    /** Uses up a pass granted with {@link #grantPass}; returns whether there was one. */
    boolean consumePass(UUID uniqueId);
}
