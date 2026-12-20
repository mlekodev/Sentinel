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

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Objects;

/**
 * The secret server seed behind every {@link StyleProfile}.
 *
 * <p>The seed is drawn from {@link SecureRandom}, lives only in memory and is replaced after a fixed interval, so
 * a set of captchas collected and labelled from this server stops matching the live style once the seed rotates.
 * A restart always starts with a fresh seed. Challenges already sent keep their rendered image and answer, so a
 * rotation never invalidates a captcha a player is solving.
 */
public final class CaptchaSeed {

    private final SecureRandom random = new SecureRandom();
    private final InstantSource clock;
    private final Duration interval;
    private long seed;
    private Instant rotatedAt;

    /**
     * @param interval time between rotations; must be positive
     * @param clock time source, replaceable in tests
     */
    public CaptchaSeed(final Duration interval, final InstantSource clock) {
        if (interval.isNegative() || interval.isZero()) {
            throw new IllegalArgumentException("rotation interval must be positive");
        }
        this.interval = interval;
        this.clock = Objects.requireNonNull(clock, "clock");
        rotateNow();
    }

    /** Creates a seed rotating every {@code minutes} minutes on the system clock. */
    public static CaptchaSeed everyMinutes(final int minutes) {
        return new CaptchaSeed(Duration.ofMinutes(minutes), InstantSource.system());
    }

    /** Returns the current seed, rotating first when the interval has passed. */
    public synchronized long current() {
        if (!this.clock.instant().isBefore(this.rotatedAt.plus(this.interval))) {
            rotateNow();
        }
        return this.seed;
    }

    /** Replaces the seed immediately, for example when attack mode starts. */
    public synchronized void rotateNow() {
        long next;
        do {
            next = this.random.nextLong();
        } while (next == this.seed);
        this.seed = next;
        this.rotatedAt = this.clock.instant();
    }

    /** When the current seed was drawn. */
    public synchronized Instant rotatedAt() {
        return this.rotatedAt;
    }
}
