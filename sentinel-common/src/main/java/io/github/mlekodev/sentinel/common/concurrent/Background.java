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
package io.github.mlekodev.sentinel.common.concurrent;

import java.lang.reflect.Method;
import java.net.http.HttpClient;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Background-thread helpers that work on every supported Java version (17+). */
public final class Background {

    private Background() {}

    /** A factory for daemon threads named {@code name}, followed by a counter after the first one. */
    public static ThreadFactory daemonThreads(final String name) {
        final AtomicInteger counter = new AtomicInteger();
        return task -> {
            final int index = counter.getAndIncrement();
            final Thread thread = new Thread(task, index == 0 ? name : name + " #" + index);
            thread.setDaemon(true);
            return thread;
        };
    }

    /**
     * Stops {@code client} at once on Java 21+, where {@code HttpClient#shutdownNow()} exists. Older runtimes have no
     * way to close it; its threads are daemons and end with the client once it is no longer referenced.
     */
    public static void shutdownNow(final HttpClient client) {
        try {
            final Method method = HttpClient.class.getMethod("shutdownNow");
            method.invoke(client);
        } catch (final NoSuchMethodException ignored) {
            // Java 17-20: nothing to close.
        } catch (final ReflectiveOperationException | RuntimeException ignored) {
            // Shutting down anyway; a client that fails to stop is left to the garbage collector.
        }
    }
}
