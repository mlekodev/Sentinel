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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Holds a connection in a virtual world between the end of configuration and the real join.
 *
 * <p>The server configures the client normally. When the client acknowledges the end of
 * configuration, the acknowledgement is held back: the server keeps waiting in its configuration
 * phase (its keep-alives are answered here) while the client is in Sentinel's limbo. Once checks
 * pass, the client is sent back into configuration, receives the recorded registries again, and
 * its second acknowledgement is released to the server, which then performs the real join.
 *
 * <p>Not thread-safe: one instance per connection, driven from its event loop.
 *
 * <p>Ownership: every server packet offered to the bubble is eventually either sent to the client
 * or passed to {@link BubblePort#discard}, also when the connection is rejected.
 *
 * @param <P> the platform's packet type
 */
public final class ReconfigurationBubble<P> {

    /** Where the connection is in the bubble. */
    public enum Phase {
        /** Server is configuring the client; traffic passes through and replayable packets are recorded. */
        CONFIGURING,
        /** Client is in the limbo world; the server is waiting for an acknowledgement. */
        IN_LIMBO,
        /** {@code StartConfiguration} sent; waiting for the client to acknowledge it. */
        RETURNING,
        /** Client is back in configuration and receiving the recorded packets. */
        REPLAYING,
        /** Final acknowledgement released to the server; Sentinel is out of the way. */
        RELEASED,
        /** Connection rejected. */
        REJECTED
    }

    /** Server-bound traffic Sentinel distinguishes while the server is in configuration. */
    public enum ServerPacket {
        /** Registries, tags, feature flags or the known-packs request: needed again on return. */
        REPLAYABLE,
        KEEP_ALIVE,
        PING,
        FINISH_CONFIGURATION,
        OTHER
    }

    /** Client traffic Sentinel distinguishes. */
    public enum ClientPacket {
        /** Acknowledgement of {@code FinishConfiguration}. */
        FINISH_ACK,
        /** Play-state acknowledgement of {@code StartConfiguration}. */
        CONFIGURATION_ACK,
        /** The client's answer to a known-packs request. */
        KNOWN_PACKS,
        /** Replies to server keep-alives or pings (configuration state). */
        KEEP_ALIVE_OR_PONG,
        /** Any packet sent while the client is in the play state of the limbo. */
        PLAY,
        OTHER
    }

    /** What the platform should do with the packet it offered. */
    public enum Decision {
        /** Let it continue to its destination. */
        FORWARD,
        /** Swallow it; the bubble has handled it. */
        DROP,
        /** It belongs to the limbo: hand it to the running checks. */
        LIMBO
    }

    /** Server packets arriving while the client is away are queued; beyond this the connection is dropped. */
    static final int MAX_QUEUED = 256;

    private final BubblePort<P> port;
    private final List<P> recorded = new ArrayList<>();
    private final List<P> queued = new ArrayList<>();
    private @Nullable P finish;
    private Phase phase = Phase.CONFIGURING;

    public ReconfigurationBubble(final BubblePort<P> port) {
        this.port = Objects.requireNonNull(port, "port");
    }

    public Phase phase() {
        return this.phase;
    }

    /** Offers a packet travelling from the server to the client. */
    public Decision onServerPacket(final ServerPacket kind, final P packet) {
        return switch (this.phase) {
            case CONFIGURING -> {
                if (kind == ServerPacket.REPLAYABLE) {
                    this.recorded.add(packet);
                } else if (kind == ServerPacket.FINISH_CONFIGURATION) {
                    if (this.finish != null) {
                        this.port.discard(this.finish);
                    }
                    this.finish = packet;
                } else {
                    this.port.discard(packet);
                }
                yield Decision.FORWARD;
            }
            case IN_LIMBO, RETURNING, REPLAYING -> {
                if (kind == ServerPacket.KEEP_ALIVE || kind == ServerPacket.PING) {
                    // The client cannot answer configuration packets while it is in play state.
                    this.port.toServer(this.port.replyTo(packet));
                    this.port.discard(packet);
                } else if (this.phase == Phase.REPLAYING) {
                    this.port.discard(packet);
                    yield Decision.FORWARD;
                } else if (this.queued.size() < MAX_QUEUED) {
                    this.queued.add(packet);
                } else {
                    this.port.discard(packet);
                    reject("server-queue-overflow");
                }
                yield Decision.DROP;
            }
            case RELEASED -> {
                this.port.discard(packet);
                yield Decision.FORWARD;
            }
            case REJECTED -> {
                this.port.discard(packet);
                yield Decision.DROP;
            }
        };
    }

    /** Offers a packet travelling from the client to the server. */
    public Decision onClientPacket(final ClientPacket kind, final P packet) {
        return switch (this.phase) {
            case CONFIGURING -> {
                if (kind == ClientPacket.FINISH_ACK) {
                    if (this.finish == null) {
                        reject("unsolicited-finish-ack");
                        yield Decision.DROP;
                    }
                    this.phase = Phase.IN_LIMBO;
                    this.port.enterLimbo();
                    yield Decision.DROP;
                }
                yield Decision.FORWARD;
            }
            case IN_LIMBO -> Decision.LIMBO;
            case RETURNING -> {
                if (kind == ClientPacket.CONFIGURATION_ACK) {
                    this.phase = Phase.REPLAYING;
                    this.port.leaveLimbo();
                    replay();
                }
                // Play packets still in flight before the acknowledgement are meaningless now.
                yield Decision.DROP;
            }
            case REPLAYING ->
                switch (kind) {
                    case FINISH_ACK -> {
                        this.phase = Phase.RELEASED;
                        this.recorded.clear();
                        yield Decision.FORWARD;
                    }
                    // The server never asked for these; they answer Sentinel's replay and keep-alives.
                    case KNOWN_PACKS, KEEP_ALIVE_OR_PONG -> Decision.DROP;
                    default -> Decision.FORWARD;
                };
            case RELEASED -> Decision.FORWARD;
            case REJECTED -> Decision.DROP;
        };
    }

    /**
     * Ends the limbo once checks are done.
     *
     * @param passed whether the connection may join
     * @param reason logged reason when rejecting
     */
    public void complete(final boolean passed, final String reason) {
        if (this.phase != Phase.IN_LIMBO) {
            throw new IllegalStateException("complete() called in phase " + this.phase);
        }
        if (!passed) {
            reject(reason);
            return;
        }
        this.phase = Phase.RETURNING;
        this.port.toClient(this.port.startConfiguration());
    }

    /** Rejects the connection from any phase before release, e.g. on timeout. */
    public void reject(final String reason) {
        if (this.phase == Phase.RELEASED || this.phase == Phase.REJECTED) {
            return;
        }
        this.phase = Phase.REJECTED;
        this.recorded.forEach(this.port::discard);
        this.queued.forEach(this.port::discard);
        if (this.finish != null) {
            this.port.discard(this.finish);
        }
        this.recorded.clear();
        this.queued.clear();
        this.finish = null;
        this.port.reject(reason);
    }

    private void replay() {
        this.recorded.forEach(this.port::toClient);
        this.queued.forEach(this.port::toClient);
        this.port.toClient(Objects.requireNonNull(this.finish, "finish"));
        // Sent packets belong to the transport now; never discard them again.
        this.recorded.clear();
        this.queued.clear();
        this.finish = null;
    }
}
