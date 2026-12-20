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

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mlekodev.sentinel.common.limbo.ChunkRateModel.Kind;
import io.github.mlekodev.sentinel.common.limbo.ChunkRateModel.Verdict;
import java.util.SplittableRandom;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class ChunkRateModelTest {

    /** Straight port of the vanilla client's ChunkBatchSizeCalculator (1.20.6 / 1.21.11 bytecode). */
    private static final class Vanilla {
        double average = 2_000_000.0;
        int weight = 1;

        void finished(final int size, final long elapsedNanos) {
            if (size <= 0) {
                return;
            }
            final double sample = elapsedNanos / (double) size;
            final double clamped =
                    sample < this.average / 3.0 ? this.average / 3.0 : Math.min(sample, this.average * 3.0);
            this.average = (this.average * this.weight + clamped) / (this.weight + 1);
            this.weight = Math.min(49, this.weight + 1);
        }

        float reply() {
            return (float) (7_000_000.0 / this.average);
        }
    }

    /** Mineflayer 4.39.1: same formula in milliseconds, but no guard for empty batches. */
    private static final class Mineflayer {
        double average = 2.0;
        int weight = 1;

        float finished(final int size, final long elapsedMillis) {
            final double perChunk = elapsedMillis / (double) size;
            final double clamped = Math.min(Math.max(perChunk, this.average / 3.0), this.average * 3.0);
            this.average = (this.average * this.weight + clamped) / (this.weight + 1);
            this.weight = Math.min(49, this.weight + 1);
            return (float) (7 / this.average);
        }
    }

    @RepeatedTest(200)
    void vanillaAlwaysMatchesWhenTheSentinelGapsHold() {
        final SplittableRandom random = new SplittableRandom();
        final ChunkRateModel model = new ChunkRateModel();
        final Vanilla client = new Vanilla();
        for (int i = 0; i < 12; i++) {
            final Kind kind = Kind.values()[random.nextInt(3)];
            switch (kind) {
                case EMPTY -> client.finished(0, random.nextLong(0, 50_000_000L));
                // Start and finish arrive together; at most a few hundred microseconds apart.
                case LOW -> client.finished(random.nextInt(512, 4097), random.nextLong(0, 500_000L));
                // Sentinel waits highGapNanos(); network jitter may only stretch the gap.
                case HIGH -> client.finished(1, model.highGapNanos() + random.nextLong(0, 30_000_000L));
            }
            assertThat(model.accept(kind, client.reply()))
                    .as("step %d, %s", i, kind)
                    .isEqualTo(Verdict.MATCH);
        }
    }

    @RepeatedTest(200)
    void vanillaIsNeverImpossibleEvenWithArbitraryTiming() {
        final SplittableRandom random = new SplittableRandom();
        final ChunkRateModel model = new ChunkRateModel();
        final Vanilla client = new Vanilla();
        for (int i = 0; i < 12; i++) {
            final Kind kind = Kind.values()[random.nextInt(3)];
            final int size = kind == Kind.EMPTY ? 0 : kind == Kind.LOW ? random.nextInt(512, 4097) : 1;
            client.finished(size, random.nextLong(0, 2_000_000_000L));
            assertThat(model.accept(kind, client.reply())).isNotEqualTo(Verdict.IMPOSSIBLE);
        }
    }

    @Test
    void firstEmptyBatchMustReplyExactly3point5() {
        assertThat(new ChunkRateModel().accept(Kind.EMPTY, 3.5f)).isEqualTo(Verdict.MATCH);
        assertThat(new ChunkRateModel().accept(Kind.EMPTY, Math.nextUp(3.5f))).isEqualTo(Verdict.IMPOSSIBLE);
    }

    @Test
    void mineflayerFailsOnTheFirstEmptyBatch() {
        assertThat(new ChunkRateModel().accept(Kind.EMPTY, new Mineflayer().finished(0, 0)))
                .isEqualTo(Verdict.IMPOSSIBLE);
        assertThat(new ChunkRateModel().accept(Kind.EMPTY, new Mineflayer().finished(0, 3)))
                .isEqualTo(Verdict.IMPOSSIBLE);
    }

    @Test
    void constantReplyBotOnlyDeviates() {
        final ChunkRateModel model = new ChunkRateModel();
        assertThat(model.accept(Kind.LOW, 3.5f)).isEqualTo(Verdict.DEVIATION);
        assertThat(model.accept(Kind.HIGH, 3.5f)).isEqualTo(Verdict.DEVIATION);
        assertThat(model.accept(Kind.EMPTY, 3.5f)).isEqualTo(Verdict.MATCH);
    }

    @Test
    void repliesOutsideTheClampAreImpossible() {
        assertThat(new ChunkRateModel().accept(Kind.LOW, 100f)).isEqualTo(Verdict.IMPOSSIBLE);
        assertThat(new ChunkRateModel().accept(Kind.HIGH, 0.01f)).isEqualTo(Verdict.IMPOSSIBLE);
        assertThat(new ChunkRateModel().accept(Kind.LOW, Float.NaN)).isEqualTo(Verdict.IMPOSSIBLE);
        assertThat(new ChunkRateModel().accept(Kind.LOW, -1f)).isEqualTo(Verdict.IMPOSSIBLE);
    }
}
