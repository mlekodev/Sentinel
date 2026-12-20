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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.ClientPacket;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.Decision;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.Phase;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.ServerPacket;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconfigurationBubbleTest {

    /** Records every side effect as a readable string. */
    private static final class FakePort implements BubblePort<String> {
        final List<String> toClient = new ArrayList<>();
        final List<String> toServer = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        final List<String> discarded = new ArrayList<>();

        @Override
        public void discard(final String packet) {
            this.discarded.add(packet);
        }

        @Override
        public void toClient(final String packet) {
            this.toClient.add(packet);
        }

        @Override
        public void toServer(final String packet) {
            this.toServer.add(packet);
        }

        @Override
        public String replyTo(final String serverPacket) {
            return "reply:" + serverPacket;
        }

        @Override
        public String startConfiguration() {
            return "start-configuration";
        }

        @Override
        public void enterLimbo() {
            this.events.add("enter");
        }

        @Override
        public void leaveLimbo() {
            this.events.add("leave");
        }

        @Override
        public void reject(final String reason) {
            this.events.add("reject:" + reason);
        }
    }

    private FakePort port;
    private ReconfigurationBubble<String> bubble;

    @BeforeEach
    void configure() {
        this.port = new FakePort();
        this.bubble = new ReconfigurationBubble<>(this.port);
        assertThat(this.bubble.onServerPacket(ServerPacket.REPLAYABLE, "known-packs"))
                .isEqualTo(Decision.FORWARD);
        assertThat(this.bubble.onClientPacket(ClientPacket.KNOWN_PACKS, "client-packs"))
                .isEqualTo(Decision.FORWARD);
        assertThat(this.bubble.onServerPacket(ServerPacket.REPLAYABLE, "registries"))
                .isEqualTo(Decision.FORWARD);
        assertThat(this.bubble.onServerPacket(ServerPacket.OTHER, "brand")).isEqualTo(Decision.FORWARD);
        assertThat(this.bubble.onServerPacket(ServerPacket.FINISH_CONFIGURATION, "finish"))
                .isEqualTo(Decision.FORWARD);
    }

    @Test
    void holdsTheFirstAcknowledgementAndEntersLimbo() {
        assertThat(this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1")).isEqualTo(Decision.DROP);
        assertThat(this.bubble.phase()).isEqualTo(Phase.IN_LIMBO);
        assertThat(this.port.events).containsExactly("enter");
        assertThat(this.port.toServer).isEmpty();
    }

    @Test
    void answersServerKeepAlivesWhileTheClientIsAway() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        assertThat(this.bubble.onServerPacket(ServerPacket.KEEP_ALIVE, "ka-7")).isEqualTo(Decision.DROP);
        assertThat(this.bubble.onServerPacket(ServerPacket.PING, "ping-3")).isEqualTo(Decision.DROP);
        assertThat(this.port.toServer).containsExactly("reply:ka-7", "reply:ping-3");
    }

    @Test
    void routesLimboTrafficToTheChecks() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        assertThat(this.bubble.onClientPacket(ClientPacket.PLAY, "teleport-confirm"))
                .isEqualTo(Decision.LIMBO);
    }

    @Test
    void passingReplaysRegistriesAndReleasesTheSecondAcknowledgement() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        this.bubble.onServerPacket(ServerPacket.OTHER, "late-plugin-message");

        this.bubble.complete(true, "passed");
        assertThat(this.port.toClient).containsExactly("start-configuration");
        assertThat(this.bubble.onClientPacket(ClientPacket.PLAY, "in-flight-move"))
                .isEqualTo(Decision.DROP);

        assertThat(this.bubble.onClientPacket(ClientPacket.CONFIGURATION_ACK, "config-ack"))
                .isEqualTo(Decision.DROP);
        assertThat(this.port.events).containsExactly("enter", "leave");
        assertThat(this.port.toClient)
                .containsExactly("start-configuration", "known-packs", "registries", "late-plugin-message", "finish");

        assertThat(this.bubble.onClientPacket(ClientPacket.KNOWN_PACKS, "client-packs-again"))
                .isEqualTo(Decision.DROP);
        assertThat(this.bubble.onClientPacket(ClientPacket.OTHER, "client-information"))
                .isEqualTo(Decision.FORWARD);
        assertThat(this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-2")).isEqualTo(Decision.FORWARD);
        assertThat(this.bubble.phase()).isEqualTo(Phase.RELEASED);
        assertThat(this.bubble.onClientPacket(ClientPacket.OTHER, "anything")).isEqualTo(Decision.FORWARD);
    }

    @Test
    void failingRejectsWithoutReachingTheServer() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        this.bubble.complete(false, "wrong-teleport-id");
        assertThat(this.bubble.phase()).isEqualTo(Phase.REJECTED);
        assertThat(this.port.events).containsExactly("enter", "reject:wrong-teleport-id");
        assertThat(this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-2")).isEqualTo(Decision.DROP);
        assertThat(this.port.toServer).isEmpty();
    }

    @Test
    void acknowledgementBeforeTheServerFinishedIsRejected() {
        final FakePort fresh = new FakePort();
        final ReconfigurationBubble<String> early = new ReconfigurationBubble<>(fresh);
        assertThat(early.onClientPacket(ClientPacket.FINISH_ACK, "ack")).isEqualTo(Decision.DROP);
        assertThat(fresh.events).containsExactly("reject:unsolicited-finish-ack");
    }

    @Test
    void floodOfServerPacketsWhileAwayIsBounded() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        for (int i = 0; i <= ReconfigurationBubble.MAX_QUEUED; i++) {
            this.bubble.onServerPacket(ServerPacket.OTHER, "msg-" + i);
        }
        assertThat(this.bubble.phase()).isEqualTo(Phase.REJECTED);
        assertThat(this.port.events).contains("reject:server-queue-overflow");
    }

    @Test
    void packetsTheBubbleDoesNotKeepAreDiscarded() {
        assertThat(this.port.discarded).containsExactly("brand");
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        this.bubble.onServerPacket(ServerPacket.KEEP_ALIVE, "ka-1");
        assertThat(this.port.discarded).containsExactly("brand", "ka-1");
    }

    @Test
    void rejectingDiscardsEveryHeldPacket() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        this.bubble.onServerPacket(ServerPacket.OTHER, "queued");
        this.bubble.complete(false, "timeout");
        assertThat(this.port.discarded)
                .containsExactlyInAnyOrder("brand", "known-packs", "registries", "queued", "finish");
    }

    @Test
    void replayedPacketsAreNeverDiscarded() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        this.bubble.complete(true, "passed");
        this.bubble.onClientPacket(ClientPacket.CONFIGURATION_ACK, "config-ack");
        this.bubble.reject("disconnected");
        assertThat(this.port.discarded).containsExactly("brand");
    }

    @Test
    void completeIsOnlyValidInLimbo() {
        assertThatThrownBy(() -> this.bubble.complete(true, "passed")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectIsIdempotentAndIgnoredAfterRelease() {
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-1");
        this.bubble.complete(true, "passed");
        this.bubble.onClientPacket(ClientPacket.CONFIGURATION_ACK, "config-ack");
        this.bubble.onClientPacket(ClientPacket.FINISH_ACK, "ack-2");
        this.bubble.reject("timeout");
        assertThat(this.bubble.phase()).isEqualTo(Phase.RELEASED);
        assertThat(this.port.events).doesNotContain("reject:timeout");
    }
}
