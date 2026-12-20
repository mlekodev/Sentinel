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

class StateTest {

    @Test
    void automaticSwitchNeverOverridesStaff() {
        final AttackState state = new AttackState();
        state.setManual(true);
        assertThat(state.setAutomatic(false)).isFalse();
        assertThat(state.source()).isEqualTo(AttackState.Source.MANUAL);
    }

    @Test
    void automaticSwitchTurnsOnAndOff() {
        final AttackState state = new AttackState();
        assertThat(state.setAutomatic(true)).isTrue();
        assertThat(state.active()).isTrue();
        assertThat(state.setAutomatic(false)).isTrue();
        assertThat(state.active()).isFalse();
    }

    @Test
    void verifiedEntriesExpire() {
        final Instant start = Instant.parse("2026-12-20T12:00:00Z");
        final var clock = new MutableClock(start);
        final var store = new InMemoryVerifiedStore(clock);
        final UUID id = UUID.randomUUID();

        store.markVerified(id, Duration.ofDays(1));
        assertThat(store.isVerified(id)).isTrue();
        clock.now = start.plus(Duration.ofDays(1));
        assertThat(store.isVerified(id)).isFalse();
    }

    private static final class MutableClock extends Clock {
        Instant now;

        MutableClock(final Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return this.now;
        }
    }
}
