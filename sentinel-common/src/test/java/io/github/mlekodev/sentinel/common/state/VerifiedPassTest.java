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
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerifiedPassTest {

    private final InMemoryVerifiedStore store = new InMemoryVerifiedStore(Clock.systemUTC());

    @Test
    void aPassCoversExactlyOneJoin() {
        final UUID player = UUID.randomUUID();
        store.grantPass(player);
        assertThat(store.consumePass(player)).isTrue();
        assertThat(store.consumePass(player)).isFalse();
        assertThat(store.isVerified(player)).isFalse();
    }

    @Test
    void noPassWithoutAGrant() {
        assertThat(store.consumePass(UUID.randomUUID())).isFalse();
    }

    @Test
    void revokeRemovesAPass() {
        final UUID player = UUID.randomUUID();
        store.grantPass(player);
        store.revoke(player);
        assertThat(store.consumePass(player)).isFalse();
    }
}
