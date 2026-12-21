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
package io.github.mlekodev.sentinel.api.event;

import java.util.function.Consumer;

/**
 * Platform-independent event bus, the same on Paper and Velocity.
 *
 * <p>Listeners run on the thread that fires the event, usually a network or async thread, never the
 * server's main thread. A listener that throws is logged and does not stop the others.
 */
public interface EventBus {

    /**
     * Calls {@code listener} for every event of {@code type} (or a subtype) until the returned
     * subscription is closed.
     */
    <E> Subscription subscribe(Class<E> type, Consumer<? super E> listener);

    /** A registered listener. */
    interface Subscription extends AutoCloseable {

        /** Stops delivering events to the listener. Closing twice does nothing. */
        @Override
        void close();
    }
}
