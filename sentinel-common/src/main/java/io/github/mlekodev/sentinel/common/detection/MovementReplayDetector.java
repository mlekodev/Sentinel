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
package io.github.mlekodev.sentinel.common.detection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Finds players whose movement is a delayed copy of another player's movement, the signature of replay bots that
 * record one real player's packets and play them back on many accounts.
 *
 * <p>Every player has a ring buffer of per-tick deltas (x, y, z, yaw, pitch). To check a suspect, its most recent
 * window is compared with every other player's history shifted by 0 to {@code maxLagTicks} ticks, using the mean
 * Pearson correlation over the channels that actually change. Players standing still are never compared, because
 * two idle players would trivially look alike, and the rotation must change too, so players pushed by the same water
 * stream or piston never match.
 *
 * <p>One comparison costs about {@code (maxLag + 1) * window * 5} operations, so callers should scan fresh or
 * suspicious players every few seconds off the main thread rather than every pair on every tick.
 *
 * <p>Not thread-safe: record and compare from one thread.
 */
public final class MovementReplayDetector {

    /** Number of channels per sample: dx, dy, dz, dyaw, dpitch. */
    static final int CHANNELS = 5;

    /** Channels whose variance is below this are treated as constant and skipped. */
    static final double MIN_VARIANCE = 1e-6;

    /** Channels that must vary for a comparison to count. */
    static final int MIN_ACTIVE_CHANNELS = 2;

    /** A detected copy: {@code follower} repeats {@code leader} {@code lagTicks} ticks later. */
    public record Match(UUID leader, UUID follower, int lagTicks, double correlation) {}

    private final Map<UUID, History> histories = new HashMap<>();
    private final int window;
    private final int maxLag;
    private final double threshold;

    /**
     * @param windowTicks ticks of the suspect's movement compared, at least 20
     * @param maxLagTicks largest replay delay searched for, at least 0
     * @param threshold correlation in (0, 1] treated as a copy
     */
    public MovementReplayDetector(final int windowTicks, final int maxLagTicks, final double threshold) {
        if (windowTicks < 20 || maxLagTicks < 0 || threshold <= 0 || threshold > 1) {
            throw new IllegalArgumentException("invalid movement detector settings");
        }
        this.window = windowTicks;
        this.maxLag = maxLagTicks;
        this.threshold = threshold;
    }

    /**
     * Records one tick of movement. Call it every tick for every tracked player, with zeros when the player did
     * not move, so histories stay aligned in time. Rotation deltas must already be wrapped to [-180, 180].
     */
    public void record(
            final UUID player,
            final double dx,
            final double dy,
            final double dz,
            final double dyaw,
            final double dpitch) {
        this.histories
                .computeIfAbsent(player, ignored -> new History(this.window + this.maxLag))
                .add(dx, dy, dz, dyaw, dpitch);
    }

    /** Forgets a player, for example when they leave. */
    public void remove(final UUID player) {
        this.histories.remove(player);
    }

    /** Returns every player whose movement {@code suspect} copies. */
    public List<Match> findLeaders(final UUID suspect) {
        final List<Match> matches = new ArrayList<>();
        for (final UUID other : this.histories.keySet()) {
            if (!other.equals(suspect)) {
                compare(other, suspect).ifPresent(matches::add);
            }
        }
        return matches;
    }

    /** Returns a match when {@code follower} repeats {@code leader}'s movement with some delay. */
    public Optional<Match> compare(final UUID leader, final UUID follower) {
        final History a = this.histories.get(leader);
        final History b = this.histories.get(follower);
        if (a == null || b == null || b.size < this.window) {
            return Optional.empty();
        }
        double best = -1;
        int bestLag = -1;
        for (int lag = 0; lag <= this.maxLag && a.size >= this.window + lag; lag++) {
            final double score = similarity(a, b, lag);
            if (score > best) {
                best = score;
                bestLag = lag;
            }
        }
        return best >= this.threshold ? Optional.of(new Match(leader, follower, bestLag, best)) : Optional.empty();
    }

    /** Mean Pearson correlation over channels that vary in both series, or -1 when too few vary. */
    private double similarity(final History a, final History b, final int lag) {
        double total = 0;
        int active = 0;
        boolean rotation = false;
        for (int c = 0; c < CHANNELS; c++) {
            double sumX = 0;
            double sumY = 0;
            for (int i = 0; i < this.window; i++) {
                sumX += a.get(i + lag, c);
                sumY += b.get(i, c);
            }
            final double meanX = sumX / this.window;
            final double meanY = sumY / this.window;
            double cov = 0;
            double varX = 0;
            double varY = 0;
            for (int i = 0; i < this.window; i++) {
                final double x = a.get(i + lag, c) - meanX;
                final double y = b.get(i, c) - meanY;
                cov += x * y;
                varX += x * x;
                varY += y * y;
            }
            if (varX / this.window < MIN_VARIANCE || varY / this.window < MIN_VARIANCE) {
                continue;
            }
            total += cov / Math.sqrt(varX * varY);
            active++;
            rotation |= c >= 3;
        }
        // Water streams, pistons and vehicles move players identically without turning them; a replay bot
        // repeats the recorded rotation too, so at least one rotation channel must vary.
        return active >= MIN_ACTIVE_CHANNELS && rotation ? total / active : -1;
    }

    /** Fixed-size ring buffer of samples; index 0 is the most recent tick. */
    private static final class History {
        private final float[] samples;
        private final int capacity;
        private int next;
        private int size;

        History(final int capacity) {
            this.capacity = capacity;
            this.samples = new float[capacity * CHANNELS];
        }

        void add(final double dx, final double dy, final double dz, final double dyaw, final double dpitch) {
            final int base = this.next * CHANNELS;
            this.samples[base] = (float) dx;
            this.samples[base + 1] = (float) dy;
            this.samples[base + 2] = (float) dz;
            this.samples[base + 3] = (float) dyaw;
            this.samples[base + 4] = (float) dpitch;
            this.next = (this.next + 1) % this.capacity;
            this.size = Math.min(this.size + 1, this.capacity);
        }

        float get(final int ticksAgo, final int channel) {
            final int index = Math.floorMod(this.next - 1 - ticksAgo, this.capacity);
            return this.samples[index * CHANNELS + channel];
        }
    }
}
