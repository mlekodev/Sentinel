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
package io.github.mlekodev.sentinel.velocity.netty;

import com.velocitypowered.api.proxy.ProxyServer;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Runs a callback on every new player connection, after Velocity built its pipeline.
 *
 * <p>Velocity has no public API for this. Its {@code ServerChannelInitializerHolder} is the documented
 * extension point other proxy plugins use: Sentinel swaps in an initializer that first lets the current one
 * build the pipeline, then calls the callback. Every step is reflective, so a proxy that changed its
 * internals only loses this hook, with a warning, and never fails to start.
 */
public final class ChannelHook {

    private final ProxyServer proxy;
    private final Logger logger;
    private @Nullable Object holder;
    private @Nullable Method setter;
    private @Nullable ChannelInitializer<Channel> original;
    private @Nullable ChannelInitializer<Channel> installed;

    public ChannelHook(final ProxyServer proxy, final Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    /** Installs the hook; returns whether it worked. */
    @SuppressWarnings("unchecked")
    public synchronized boolean install(final Consumer<Channel> callback) {
        try {
            final Field field = findField(this.proxy.getClass(), "cm");
            field.setAccessible(true);
            final Object connections = field.get(this.proxy);
            final Object found = connections
                    .getClass()
                    .getMethod("getServerChannelInitializer")
                    .invoke(connections);
            final Method getter = found.getClass().getMethod("get");
            final Method set = found.getClass().getMethod("set", ChannelInitializer.class);
            final ChannelInitializer<Channel> current = (ChannelInitializer<Channel>) getter.invoke(found);
            final ChannelInitializer<Channel> wrapper = new Wrapper(current, callback);
            set.invoke(found, wrapper);
            this.holder = found;
            this.setter = set;
            this.original = current;
            this.installed = wrapper;
            return true;
        } catch (final ReflectiveOperationException | RuntimeException exception) {
            this.logger.warn(
                    "Could not hook into Velocity's connection setup ({}); the packet limiter is off",
                    exception.toString());
            return false;
        }
    }

    /** Puts the previous initializer back, unless another plugin replaced ours in the meantime. */
    public synchronized void uninstall() {
        if (this.holder == null || this.setter == null || this.original == null) {
            return;
        }
        try {
            final Object current = this.holder.getClass().getMethod("get").invoke(this.holder);
            if (current == this.installed) {
                this.setter.invoke(this.holder, this.original);
            }
        } catch (final ReflectiveOperationException | RuntimeException exception) {
            this.logger.debug("Could not restore Velocity's channel initializer", exception);
        } finally {
            this.holder = null;
            this.setter = null;
            this.original = null;
            this.installed = null;
        }
    }

    private static Field findField(final Class<?> start, final String name) throws NoSuchFieldException {
        for (Class<?> type = start; type != null; type = type.getSuperclass()) {
            try {
                return type.getDeclaredField(name);
            } catch (final NoSuchFieldException ignored) {
                // Keep looking in the superclass.
            }
        }
        throw new NoSuchFieldException(name);
    }

    /**
     * Adding the previous initializer to the pipeline runs it at once (the channel is already registered) and
     * removes it again, which avoids calling its protected {@code initChannel} reflectively.
     */
    private static final class Wrapper extends ChannelInitializer<Channel> {

        private final ChannelInitializer<Channel> delegate;
        private final Consumer<Channel> callback;

        Wrapper(final ChannelInitializer<Channel> delegate, final Consumer<Channel> callback) {
            this.delegate = delegate;
            this.callback = callback;
        }

        @Override
        protected void initChannel(final Channel channel) {
            channel.pipeline().addLast(this.delegate);
            this.callback.accept(channel);
        }
    }
}
