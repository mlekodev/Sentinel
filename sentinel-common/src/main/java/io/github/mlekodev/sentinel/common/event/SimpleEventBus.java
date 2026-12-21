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
package io.github.mlekodev.sentinel.common.event;

import io.github.mlekodev.sentinel.api.event.EventBus;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Thread-safe {@link EventBus}: listeners run in registration order on the posting thread. */
public final class SimpleEventBus implements EventBus {

    private final CopyOnWriteArrayList<Registration<?>> registrations = new CopyOnWriteArrayList<>();
    private final BiConsumer<Object, RuntimeException> errors;

    /** @param errors told about every listener that throws, with the event it was handling */
    public SimpleEventBus(final BiConsumer<Object, RuntimeException> errors) {
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    @Override
    public <E> Subscription subscribe(final Class<E> type, final Consumer<? super E> listener) {
        final Registration<E> registration =
                new Registration<>(Objects.requireNonNull(type, "type"), Objects.requireNonNull(listener, "listener"));
        this.registrations.add(registration);
        return () -> this.registrations.remove(registration);
    }

    /** Delivers {@code event} to every matching listener and returns it, so callers can read its state. */
    public <E> E post(final E event) {
        Objects.requireNonNull(event, "event");
        for (final Registration<?> registration : this.registrations) {
            try {
                registration.deliver(event);
            } catch (final RuntimeException error) {
                this.errors.accept(event, error);
            }
        }
        return event;
    }

    private record Registration<E>(Class<E> type, Consumer<? super E> listener) {

        void deliver(final Object event) {
            if (this.type.isInstance(event)) {
                this.listener.accept(this.type.cast(event));
            }
        }
    }
}
