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
 * Platform side of a {@link ReconfigurationBubble}: sends packets and switches codec states.
 *
 * <p>All methods are called from the connection's event loop.
 *
 * @param <P> the platform's packet type
 */
public interface BubblePort<P> {

    /** Writes {@code packet} to the client without involving the server. */
    void toClient(P packet);

    /** Delivers {@code packet} to the server as if the client had sent it. */
    void toServer(P packet);

    /** Builds the server-bound reply to a configuration keep-alive or ping from the server. */
    P replyTo(P serverPacket);

    /** Builds the play-state packet that sends the client back into configuration. */
    P startConfiguration();

    /** The client is now in the play state: switch codecs and start the virtual world. */
    void enterLimbo();

    /** The client is back in configuration: switch codecs back. */
    void leaveLimbo();

    /** Closes the connection; the server never creates a player. */
    void reject(String reason);

    /**
     * Releases a packet the bubble will neither keep nor send, e.g. a reference-counted buffer.
     * Every packet offered to the bubble ends up either sent with {@link #toClient} or discarded.
     */
    default void discard(final P packet) {}
}
