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
package io.github.mlekodev.sentinel.common.limbo;

import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.check.CheckContext;
import io.github.mlekodev.sentinel.api.check.CheckResult;
import io.github.mlekodev.sentinel.api.check.CheckSession;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

/**
 * Runs a random subset of checks, one after another in random order, for one connection.
 *
 * <p>Each check gets its own timeout, jittered by ±20 % so a bot cannot learn a fixed schedule.
 * Risks are combined with {@link RiskScore#combine}. Not thread-safe; driven from the
 * connection's event loop.
 */
public final class CheckRunner {

    /** Milliseconds per client tick. */
    public static final long TICK_MILLIS = 50;

    /**
     * Combined result once every selected check has finished.
     *
     * @param risk combined risk of all checks
     * @param reason {@code passed}, or the flagged checks as {@code id:reason} joined by commas
     */
    public record Outcome(RiskScore risk, String reason) {}

    private final Deque<Check> queue;
    private final CheckContext context;
    private final List<String> flags = new ArrayList<>();
    private RiskScore risk = RiskScore.NONE;
    private @Nullable Check check;
    private @Nullable CheckSession session;
    private long ticksLeft;
    private boolean finished;

    /**
     * @param available enabled checks to choose from
     * @param count how many to run; fewer if fewer are available
     */
    public CheckRunner(final Collection<Check> available, final int count, final CheckContext context) {
        final List<Check> pool = new ArrayList<>(available);
        final RandomGenerator random = context.random();
        for (int i = pool.size() - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1);
            final Check swap = pool.get(i);
            pool.set(i, pool.get(j));
            pool.set(j, swap);
        }
        this.queue = new ArrayDeque<>(pool.subList(0, Math.max(0, Math.min(count, pool.size()))));
        this.context = context;
    }

    public void start() {
        next();
    }

    /** Offers a client packet to the running check. Returns {@code true} if it was consumed. */
    public boolean handle(final Object packet) {
        final CheckSession current = this.session;
        if (current == null) {
            return false;
        }
        final boolean consumed = current.handle(packet);
        poll();
        return consumed;
    }

    /** Advances one client tick; times out the running check when its budget is spent. */
    public void tick() {
        final CheckSession current = this.session;
        if (current == null) {
            return;
        }
        current.tick();
        poll();
        if (this.session == current && --this.ticksLeft <= 0) {
            record(CheckResult.fail("timeout"));
            next();
        }
    }

    public boolean finished() {
        return this.finished;
    }

    public Outcome outcome() {
        if (!this.finished) {
            throw new IllegalStateException("checks still running");
        }
        return new Outcome(this.risk, this.flags.isEmpty() ? "passed" : String.join(",", this.flags));
    }

    private void poll() {
        final CheckSession current = this.session;
        if (current == null) {
            return;
        }
        final CheckResult result = current.result();
        if (result.finished()) {
            record(result);
            next();
        }
    }

    private void record(final CheckResult result) {
        this.risk = this.risk.combine(result.risk());
        if (result.risk().value() > 0 && this.check != null) {
            this.flags.add(this.check.id() + ':' + result.reason());
        }
    }

    private void next() {
        this.check = this.queue.poll();
        this.session = null;
        if (this.check == null) {
            this.finished = true;
            return;
        }
        final double jitter = 0.8 + 0.4 * this.context.random().nextDouble();
        this.ticksLeft = Math.max(1, Math.round(this.check.timeout().toMillis() / (double) TICK_MILLIS * jitter));
        this.session = this.check.start(this.context);
        poll();
    }
}
