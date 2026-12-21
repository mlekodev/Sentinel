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
package io.github.mlekodev.sentinel.common.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProxyVerificationTest {

    private static final UUID PLAYER = UUID.randomUUID();
    private static final long NOW = 1_800_000_000_000L;

    @Test
    void acceptsAFreshProofForTheSamePlayer() {
        final String proof = ProxyVerification.issue("secret", PLAYER, NOW);
        assertThat(ProxyVerification.valid("secret", PLAYER, proof, NOW + 1_000))
                .isTrue();
    }

    @Test
    void rejectsWrongSecretPlayerOrTamperedValue() {
        final String proof = ProxyVerification.issue("secret", PLAYER, NOW);
        assertThat(ProxyVerification.valid("other", PLAYER, proof, NOW)).isFalse();
        assertThat(ProxyVerification.valid("secret", UUID.randomUUID(), proof, NOW))
                .isFalse();
        assertThat(ProxyVerification.valid("secret", PLAYER, proof + "x", NOW)).isFalse();
        assertThat(ProxyVerification.valid("secret", PLAYER, "garbage", NOW)).isFalse();
    }

    @Test
    void rejectsOldProofsAndAnEmptySecret() {
        final String proof = ProxyVerification.issue("secret", PLAYER, NOW);
        assertThat(ProxyVerification.valid("secret", PLAYER, proof, NOW + 3 * 60_000))
                .isFalse();
        assertThat(ProxyVerification.valid("", PLAYER, proof, NOW)).isFalse();
    }
}
