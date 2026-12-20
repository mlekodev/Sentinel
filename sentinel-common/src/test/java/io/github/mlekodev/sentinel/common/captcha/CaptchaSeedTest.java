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
package io.github.mlekodev.sentinel.common.captcha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CaptchaSeedTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
    private final InstantSource clock = this.now::get;

    @Test
    void keepsTheSeedWithinTheInterval() {
        final CaptchaSeed seed = new CaptchaSeed(Duration.ofMinutes(60), this.clock);
        final long first = seed.current();
        this.now.set(this.now.get().plus(Duration.ofMinutes(59)));
        assertThat(seed.current()).isEqualTo(first);
    }

    @Test
    void rotatesOnceTheIntervalPasses() {
        final CaptchaSeed seed = new CaptchaSeed(Duration.ofMinutes(60), this.clock);
        final long first = seed.current();
        this.now.set(this.now.get().plus(Duration.ofMinutes(60)));
        final long second = seed.current();
        assertThat(second).isNotEqualTo(first);
        assertThat(seed.rotatedAt()).isEqualTo(this.now.get());
        this.now.set(this.now.get().plus(Duration.ofMinutes(30)));
        assertThat(seed.current()).isEqualTo(second);
    }

    @Test
    void rotatesOnDemand() {
        final CaptchaSeed seed = new CaptchaSeed(Duration.ofMinutes(60), this.clock);
        final long first = seed.current();
        seed.rotateNow();
        assertThat(seed.current()).isNotEqualTo(first);
    }

    @Test
    void differentInstancesStartWithDifferentSeeds() {
        assertThat(new CaptchaSeed(Duration.ofMinutes(1), this.clock).current())
                .isNotEqualTo(new CaptchaSeed(Duration.ofMinutes(1), this.clock).current());
    }

    @Test
    void rejectsNonPositiveIntervals() {
        assertThatThrownBy(() -> new CaptchaSeed(Duration.ZERO, this.clock))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
