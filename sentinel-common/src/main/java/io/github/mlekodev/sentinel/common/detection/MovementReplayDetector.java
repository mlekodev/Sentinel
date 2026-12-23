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
 * <p>A real replay bot does not reproduce the stream tick for tick: network jitter moves some packets into the next
 * tick, and the server pulls the bot back when a replayed step does not fit its own position. So deltas are summed
 * into buckets of {@link #BUCKET_TICKS} ticks before correlating, which absorbs one-tick shifts, and ticks with an
 * impossible step (a rubber band or teleport) are recorded as no movement.
 *
 * <p>One comparison costs about {@code (maxLag + 1) * window * 5} operations, so callers should scan fresh or
 * suspicious players every few seconds off the main thread rather than every pair on every tick.
 *
 * <p>Not thread-safe: record and compare from one thread.
 */
public final class MovementReplayDetector {

    /** Number of channels per sample: dx, dy, dz, dyaw, dpitch. */
    static final int CHANNELS = 5;

    /** Ticks summed into one bucket before correlating. */
    static final int BUCKET_TICKS = 4;

    /** Largest horizontal or vertical step per tick kept; larger ones are rubber bands or teleports. */
    static final double MAX_STEP = 1.0;

    /** Rotation change per tick is clamped to this many degrees. */
    static final double MAX_TURN = 45.0;

    /** Channels whose variance is below this are treated as constant and skipped. */
    static final double MIN_VARIANCE = 1e-6;

    /** Channels that must vary for a comparison to count. */
    static final int MIN_ACTIVE_CHANNELS = 2;

    /** Share of the window in which both players must walk, and in which both must turn, to be compared at all. */
    static final double MIN_ACTIVITY = 0.4;

    /** Horizontal distance per bucket that counts as walking, in blocks. */
    static final double WALKING = 0.1;

    /** Rotation per bucket that counts as turning, in degrees. */
    static final double TURNING = 1.0;

    /** A detected copy: {@code follower} repeats {@code leader} {@code lagTicks} ticks later. */
    public record Match(UUID leader, UUID follower, int lagTicks, double correlation) {}

    private final Map<UUID, History> histories = new HashMap<>();
    private final int window;
    private final int buckets;
    private final int maxLag;
    private final double threshold;
    private final double[] bucketX;
    private final double[] bucketY;

    /**
     * @param windowTicks ticks of the suspect's movement compared, at least 20
     * @param maxLagTicks largest replay delay searched for, at least 0
     * @param threshold correlation in (0, 1] treated as a copy
     */
    public MovementReplayDetector(final int windowTicks, final int maxLagTicks, final double threshold) {
        if (windowTicks < 20 || maxLagTicks < 0 || threshold <= 0 || threshold > 1) {
            throw new IllegalArgumentException("invalid movement detector settings");
        }
        this.buckets = windowTicks / BUCKET_TICKS;
        this.window = this.buckets * BUCKET_TICKS;
        this.maxLag = maxLagTicks;
        this.threshold = threshold;
        this.bucketX = new double[this.buckets];
        this.bucketY = new double[this.buckets];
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
        final History history =
                this.histories.computeIfAbsent(player, ignored -> new History(this.window + this.maxLag));
        if (Math.hypot(dx, dz) > MAX_STEP || Math.abs(dy) > MAX_STEP) {
            history.add(0, 0, 0, 0, 0);
            return;
        }
        history.add(dx, dy, dz, clamp(dyaw, MAX_TURN), clamp(dpitch, MAX_TURN));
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

    /** Mean Pearson correlation of bucketed deltas over channels that vary in both series, or -1 when too few vary. */
    private double similarity(final History a, final History b, final int lag) {
        // One short burst looks like any other once the best of many lags is picked, so both must keep moving.
        if (!busy(a, lag) || !busy(b, 0)) {
            return -1;
        }
        // One shared turn on a common route can dominate the whole window; a real copy matches in both halves.
        final int half = this.buckets / 2;
        return Math.min(correlation(a, b, lag, 0, half), correlation(a, b, lag, half, this.buckets));
    }

    private double correlation(final History a, final History b, final int lag, final int from, final int to) {
        final int count = to - from;
        double total = 0;
        int active = 0;
        boolean rotation = false;
        for (int c = 0; c < CHANNELS; c++) {
            double sumX = 0;
            double sumY = 0;
            for (int k = from; k < to; k++) {
                double x = 0;
                double y = 0;
                for (int j = 0; j < BUCKET_TICKS; j++) {
                    final int tick = k * BUCKET_TICKS + j;
                    x += a.get(tick + lag, c);
                    y += b.get(tick, c);
                }
                this.bucketX[k] = x;
                this.bucketY[k] = y;
                sumX += x;
                sumY += y;
            }
            final double meanX = sumX / count;
            final double meanY = sumY / count;
            double cov = 0;
            double varX = 0;
            double varY = 0;
            for (int k = from; k < to; k++) {
                final double x = this.bucketX[k] - meanX;
                final double y = this.bucketY[k] - meanY;
                cov += x * y;
                varX += x * x;
                varY += y * y;
            }
            if (varX / count < MIN_VARIANCE || varY / count < MIN_VARIANCE) {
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

    private boolean busy(final History history, final int lag) {
        int walking = 0;
        int turning = 0;
        for (int k = 0; k < this.buckets; k++) {
            double distance = 0;
            double turn = 0;
            for (int j = 0; j < BUCKET_TICKS; j++) {
                final int tick = k * BUCKET_TICKS + j + lag;
                distance += Math.hypot(history.get(tick, 0), history.get(tick, 2));
                turn += Math.abs(history.get(tick, 3)) + Math.abs(history.get(tick, 4));
            }
            walking += distance >= WALKING ? 1 : 0;
            turning += turn >= TURNING ? 1 : 0;
        }
        final double needed = this.buckets * MIN_ACTIVITY;
        return walking >= needed && turning >= needed;
    }

    private static double clamp(final double value, final double limit) {
        return Math.max(-limit, Math.min(limit, value));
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
