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

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryVerifiedStoreZeroTest {

    @Test
    void zeroDurationNeverRemembersAPlayer() {
        final InMemoryVerifiedStore store =
                new InMemoryVerifiedStore(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        final UUID player = UUID.randomUUID();
        store.markVerified(player, Duration.ofDays(0));
        assertThat(store.isVerified(player)).isFalse();
    }

    @Test
    void zeroDurationForgetsAnEarlierVerification() {
        final InMemoryVerifiedStore store =
                new InMemoryVerifiedStore(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        final UUID player = UUID.randomUUID();
        store.markVerified(player, Duration.ofDays(1));
        store.markVerified(player, Duration.ZERO);
        assertThat(store.isVerified(player)).isFalse();
    }

    @Test
    void passExpiresWhenUnused() {
        final java.util.concurrent.atomic.AtomicReference<Instant> now =
                new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
        final Clock clock = new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(final java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        final InMemoryVerifiedStore store = new InMemoryVerifiedStore(clock);
        final UUID fresh = UUID.randomUUID();
        final UUID stale = UUID.randomUUID();
        store.grantPass(fresh);
        store.grantPass(stale);
        assertThat(store.consumePass(fresh)).isTrue();
        assertThat(store.consumePass(fresh)).isFalse();
        now.set(now.get().plus(InMemoryVerifiedStore.PASS_VALIDITY).plusSeconds(1));
        assertThat(store.consumePass(stale)).isFalse();
    }

    @Test
    void defaultConfigVerifiesEveryJoin() {
        assertThat(new io.github.mlekodev.sentinel.common.config.SentinelConfig().limbo.rememberDays)
                .isZero();
    }
}
