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
package io.github.mlekodev.sentinel.spigot.limbo;

import io.netty.channel.Channel;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;

/**
 * Keeps the server from timing out a connection that sits in the limbo.
 *
 * <p>When the server sends its terminal {@code FinishConfiguration} packet it marks the configuration listener as
 * closed ({@code ServerCommonPacketListenerImpl#close}), stops sending keep-alives and disconnects the player 15
 * seconds later unless the acknowledgement arrives. The limbo holds that acknowledgement back for as long as the
 * checks and the captcha take, so this guard periodically moves {@code closedListenerTime} to "now".
 *
 * <p>Paper 1.20.5+ runs with Mojang mappings, so the field and method are found by name. Spigot shortens those names,
 * so there they are found by their type and position. If neither works the guard logs one warning and does nothing;
 * the limbo then works only within the server's 15 second window.
 */
final class ServerTimeoutGuard {

    /** How often the deadline is pushed back; well below the server's 15 second limit. */
    static final long REFRESH_MILLIS = 5_000;

    private static final String CONNECTION_HANDLER = "packet_handler";
    private static final String CLOSED_TIME_FIELD = "closedListenerTime";
    private static final String LISTENER_TYPE = "net.minecraft.network.PacketListener";
    private static final String COMMON_LISTENER = "net.minecraft.server.network.ServerCommonPacketListenerImpl";
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    private ServerTimeoutGuard() {}

    /** Pushes the server's closed-listener deadline back; returns whether it worked. */
    static boolean refresh(final Channel channel, final Logger logger) {
        try {
            final Object connection = channel.pipeline().get(CONNECTION_HANDLER);
            if (connection == null) {
                return false;
            }
            final Object listener = listenerGetter(connection.getClass()).invoke(connection);
            if (listener == null) {
                return false;
            }
            final Field field = findField(listener.getClass());
            field.setLong(listener, now());
            return true;
        } catch (final ReflectiveOperationException | RuntimeException error) {
            if (WARNED.compareAndSet(false, true)) {
                logger.warn(
                        "Limbo: could not extend the server's configuration timeout; players have only 15 seconds"
                                + " in the limbo on this server version",
                        error);
            }
            return false;
        }
    }

    /** The only public method without parameters that returns the connection's {@code PacketListener}. */
    private static Method listenerGetter(final Class<?> connection) throws NoSuchMethodException {
        for (final Method method : connection.getMethods()) {
            if (method.getParameterCount() == 0
                    && !Modifier.isStatic(method.getModifiers())
                    && method.getReturnType().getName().equals(LISTENER_TYPE)) {
                return method;
            }
        }
        throw new NoSuchMethodException(LISTENER_TYPE + " getter on " + connection.getName());
    }

    private static Field findField(final Class<?> start) throws NoSuchFieldException {
        for (Class<?> type = start; type != null; type = type.getSuperclass()) {
            try {
                final Field field = type.getDeclaredField(CLOSED_TIME_FIELD);
                if (field.getType() == long.class) {
                    field.setAccessible(true);
                    return field;
                }
            } catch (final NoSuchFieldException ignored) {
                // keep walking up
            }
        }
        for (Class<?> type = start; type != null; type = type.getSuperclass()) {
            if (type.getName().equals(COMMON_LISTENER)) {
                // Declared in this order: keepAliveTime, keepAliveChallenge, closedListenerTime.
                final List<Field> longs = Arrays.stream(type.getDeclaredFields())
                        .filter(field -> field.getType() == long.class && !Modifier.isStatic(field.getModifiers()))
                        .toList();
                if (longs.size() == 3) {
                    final Field field = longs.get(2);
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        throw new NoSuchFieldException(CLOSED_TIME_FIELD + " on " + start.getName());
    }

    /**
     * The server's own clock. {@code Util.getMillis()} is {@code System.nanoTime() / 1_000_000}; reading it directly
     * avoids naming the class, which moved between Minecraft versions ({@code net.minecraft.Util} became
     * {@code net.minecraft.util.Util} in 1.21.11).
     */
    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
