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
package io.github.mlekodev.sentinel.common.limbo.check;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChunkBatchAck;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkBatchBegin;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkBatchEnd;
import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.check.CheckContext;
import io.github.mlekodev.sentinel.api.check.CheckResult;
import io.github.mlekodev.sentinel.api.check.CheckSession;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.limbo.CheckRunner;
import io.github.mlekodev.sentinel.common.limbo.ChunkRateModel;
import io.github.mlekodev.sentinel.common.limbo.ChunkRateModel.Kind;
import io.github.mlekodev.sentinel.common.limbo.ConfigurationFingerprint;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Sends a random sequence of empty chunk batches shaped to force known outcomes of the vanilla
 * client's chunk-rate calculator, and verifies every {@code ChunkBatchReceived} reply against
 * {@link ChunkRateModel}. A reply no vanilla client can produce fails the check; replies that are
 * possible but off the forced outcome add soft risk, since packet loss can blur one pause.
 */
public final class ChunkBatchCheck implements Check {

    static final double DEVIATION_RISK = 0.45;

    @Override
    public String id() {
        return "chunk-batch";
    }

    @Override
    public Duration timeout() {
        return Duration.ofSeconds(8);
    }

    @Override
    public CheckSession start(final CheckContext context) {
        if (context.protocolVersion() < ConfigurationFingerprint.PROTOCOL_1_20_2) {
            // Chunk batches did not exist before 1.20.2; whatever a translator answers proves nothing.
            return new Done();
        }
        final RandomGenerator random = context.random();
        final List<Kind> plan = new ArrayList<>(List.of(Kind.EMPTY, Kind.LOW, Kind.HIGH));
        final int extra = 1 + random.nextInt(3);
        for (int i = 0; i < extra; i++) {
            plan.add(Kind.values()[random.nextInt(Kind.values().length)]);
        }
        for (int i = plan.size() - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1);
            final Kind swap = plan.get(i);
            plan.set(i, plan.get(j));
            plan.set(j, swap);
        }
        final Session session = new Session(context, plan);
        session.sendNext();
        return session;
    }

    private static final class Done implements CheckSession {
        @Override
        public boolean handle(final Object packet) {
            return false;
        }

        @Override
        public CheckResult result() {
            return CheckResult.PASSED;
        }
    }

    private static final class Session implements CheckSession {

        private final CheckContext context;
        private final List<Kind> plan;
        private final ChunkRateModel model = new ChunkRateModel();
        private int index;
        private int waitTicks;
        private boolean awaitingReply;
        private RiskScore risk = RiskScore.NONE;
        private int deviations;
        private CheckResult result = CheckResult.PENDING;

        Session(final CheckContext context, final List<Kind> plan) {
            this.context = context;
            this.plan = plan;
        }

        void sendNext() {
            final Kind kind = this.plan.get(this.index);
            this.context.send(new WrapperPlayServerChunkBatchBegin());
            switch (kind) {
                case EMPTY -> finish(0);
                case LOW -> finish(512 + this.context.random().nextInt(3585));
                case HIGH -> {
                    final long millis =
                            Duration.ofNanos(this.model.highGapNanos()).toMillis();
                    // Never zero: the pause must span at least one full tick after the start packet.
                    this.waitTicks =
                            (int) Math.max(1, (millis + CheckRunner.TICK_MILLIS - 1) / CheckRunner.TICK_MILLIS) + 1;
                }
            }
        }

        private void finish(final int size) {
            this.context.send(new WrapperPlayServerChunkBatchEnd(size));
            this.awaitingReply = true;
        }

        @Override
        public void tick() {
            if (this.waitTicks > 0 && --this.waitTicks == 0) {
                finish(1);
            }
        }

        @Override
        public boolean handle(final Object packet) {
            if (!(packet instanceof final PacketReceiveEvent event)
                    || event.getPacketType() != PacketType.Play.Client.CHUNK_BATCH_ACK
                    || this.result.finished()) {
                return false;
            }
            if (!this.awaitingReply) {
                this.result = CheckResult.fail("unsolicited-chunk-ack");
                return true;
            }
            this.awaitingReply = false;
            final float reply = new WrapperPlayClientChunkBatchAck(event).getDesiredChunksPerTick();
            switch (this.model.accept(this.plan.get(this.index), reply)) {
                case IMPOSSIBLE -> {
                    this.result = CheckResult.fail("impossible-chunk-rate");
                    return true;
                }
                case DEVIATION -> {
                    this.deviations++;
                    this.risk = this.risk.combine(RiskScore.of(DEVIATION_RISK));
                }
                case MATCH -> {}
            }
            if (++this.index < this.plan.size()) {
                sendNext();
            } else {
                this.result = this.deviations == 0
                        ? CheckResult.PASSED
                        : CheckResult.flag(this.risk.value(), "chunk-rate-deviation-x" + this.deviations);
            }
            return true;
        }

        @Override
        public CheckResult result() {
            return this.result;
        }
    }
}
