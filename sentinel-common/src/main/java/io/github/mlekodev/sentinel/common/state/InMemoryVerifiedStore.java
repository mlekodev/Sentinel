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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Volatile {@link VerifiedStore}; entries expire lazily on lookup. */
public final class InMemoryVerifiedStore implements VerifiedStore {

    private final Map<UUID, Instant> expiries = new ConcurrentHashMap<>();
    private final Set<UUID> passes = ConcurrentHashMap.newKeySet();
    private final Clock clock;

    public InMemoryVerifiedStore(final Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isVerified(final UUID uniqueId) {
        final Instant expiry = this.expiries.get(uniqueId);
        if (expiry == null) {
            return false;
        }
        if (!expiry.isAfter(this.clock.instant())) {
            this.expiries.remove(uniqueId, expiry);
            return false;
        }
        return true;
    }

    @Override
    public void markVerified(final UUID uniqueId, final Duration validFor) {
        if (validFor.isZero() || validFor.isNegative()) {
            // Nothing to remember (remember-days: 0); storing an already-expired entry would only leak memory.
            this.expiries.remove(uniqueId);
            return;
        }
        this.expiries.put(uniqueId, this.clock.instant().plus(validFor));
    }

    @Override
    public void revoke(final UUID uniqueId) {
        this.expiries.remove(uniqueId);
        this.passes.remove(uniqueId);
    }

    @Override
    public void grantPass(final UUID uniqueId) {
        this.passes.add(uniqueId);
    }

    @Override
    public boolean consumePass(final UUID uniqueId) {
        return this.passes.remove(uniqueId);
    }
}
