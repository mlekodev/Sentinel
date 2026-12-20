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
package io.github.mlekodev.sentinel.common.limiter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenBucketTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void startsFullAndEmptiesAtCapacity() {
        final TokenBucket bucket = new TokenBucket(10, 20, 0);
        for (int i = 0; i < 20; i++) {
            assertThat(bucket.tryConsume(1, 0)).isTrue();
        }
        assertThat(bucket.tryConsume(1, 0)).isFalse();
    }

    @Test
    void refillsAtTheConfiguredRate() {
        final TokenBucket bucket = new TokenBucket(10, 10, 0);
        assertThat(bucket.tryConsume(10, 0)).isTrue();
        assertThat(bucket.tryConsume(5, SECOND / 2)).isTrue();
        assertThat(bucket.tryConsume(1, SECOND / 2)).isFalse();
    }

    @Test
    void neverRefillsAboveCapacity() {
        final TokenBucket bucket = new TokenBucket(10, 10, 0);
        assertThat(bucket.tryConsume(11, 100 * SECOND)).isFalse();
    }
}
