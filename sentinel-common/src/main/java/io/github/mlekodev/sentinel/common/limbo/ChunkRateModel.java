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

/**
 * Model of the vanilla client's {@code ChunkBatchSizeCalculator}, used to verify its replies.
 *
 * <p>The vanilla client keeps a weighted average of nanoseconds per chunk, starting at 2,000,000
 * with weight 1. On every finished batch of size {@code k > 0} it takes {@code elapsed / k},
 * clamps it to {@code [avg / 3, avg * 3]}, folds it into the average and raises the weight up to
 * 49; a batch of size {@code k <= 0} changes nothing. It replies with {@code (float) (7e6 / avg)}.
 * Verified against the bytecode of the 1.20.6 and 1.21.11 clients.
 *
 * <p>Because of the clamp, Sentinel can force the outcome without trusting any clock: a batch
 * finished immediately with a huge size always hits the lower bound ({@link Kind#LOW}), and a
 * single-chunk batch finished after a long pause always hits the upper bound ({@link Kind#HIGH}).
 * Empty batches ({@link Kind#EMPTY}) must leave the reply bit-for-bit unchanged.
 */
public final class ChunkRateModel {

    /** How a batch was shaped by Sentinel. */
    public enum Kind {
        EMPTY,
        LOW,
        HIGH
    }

    /** How a reply compares to the model. */
    public enum Verdict {
        /** Exactly what a vanilla client computes. */
        MATCH,
        /** Possible for vanilla, but not the forced outcome; network timing can cause this. */
        DEVIATION,
        /** No vanilla client can produce this reply. */
        IMPOSSIBLE
    }

    static final double INITIAL_NANOS = 2_000_000.0;
    static final double SCALE = 7_000_000.0;
    static final int MAX_WEIGHT = 49;
    /** Relative slack for float rounding of the replies. */
    static final double EPSILON = 1e-5;

    private double average = INITIAL_NANOS;
    private int weight = 1;
    private float lastReply = (float) (SCALE / INITIAL_NANOS);

    /** Current average in nanoseconds per chunk, as the model believes the client has it. */
    public double averageNanos() {
        return this.average;
    }

    /** Pause between batch start and finish that forces a {@link Kind#HIGH} sample, with margin. */
    public long highGapNanos() {
        return (long) (this.average * 3.0 * 2.0) + 20_000_000L;
    }

    public Verdict accept(final Kind kind, final float reply) {
        if (!Float.isFinite(reply) || reply <= 0f) {
            return Verdict.IMPOSSIBLE;
        }
        if (kind == Kind.EMPTY) {
            return Float.floatToRawIntBits(reply) == Float.floatToRawIntBits(this.lastReply)
                    ? Verdict.MATCH
                    : Verdict.IMPOSSIBLE;
        }

        final double low = this.average * (this.weight + 1.0 / 3.0) / (this.weight + 1);
        final double high = this.average * (this.weight + 3.0) / (this.weight + 1);
        final double implied = SCALE / reply;
        if (implied < low * (1 - EPSILON) || implied > high * (1 + EPSILON)) {
            return Verdict.IMPOSSIBLE;
        }

        final double predicted = kind == Kind.LOW ? low : high;
        final boolean match = Math.abs(implied - predicted) <= predicted * EPSILON;
        this.average = match ? predicted : implied;
        this.weight = Math.min(MAX_WEIGHT, this.weight + 1);
        this.lastReply = reply;
        return match ? Verdict.MATCH : Verdict.DEVIATION;
    }
}
