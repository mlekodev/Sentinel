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
package io.github.mlekodev.sentinel.spigot.listener;

import io.github.mlekodev.sentinel.common.proxy.ProxyVerification;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

/**
 * Lets a player whom Sentinel on the proxy already verified skip the limbo here, once, when the proxy's signed
 * proof is valid. Without {@code proxy.shared-secret} nothing is trusted.
 *
 * <p>The proof travels as a game-profile property, which only Paper exposes before login
 * ({@code AsyncPlayerPreLoginEvent#getPlayerProfile}). It is read reflectively so the same jar loads on Spigot,
 * where nothing is trusted and players pass the limbo here as well.
 */
public final class ProxyTrustListener implements Listener {

    private static final AtomicBoolean WARNED = new AtomicBoolean();

    private final SentinelPlugin plugin;

    public ProxyTrustListener(final SentinelPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(final AsyncPlayerPreLoginEvent event) {
        final String secret = this.plugin.sentinelConfig().proxy.sharedSecret;
        if (secret.isBlank() || event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        final Collection<?> properties = properties(event);
        if (properties == null) {
            return;
        }
        for (final Object property : properties) {
            final String name = string(property, "getName");
            final String value = string(property, "getValue");
            if (ProxyVerification.PROPERTY.equals(name)
                    && value != null
                    && ProxyVerification.valid(secret, event.getUniqueId(), value, System.currentTimeMillis())) {
                this.plugin.verified().grantPass(event.getUniqueId());
                return;
            }
        }
    }

    private Collection<?> properties(final AsyncPlayerPreLoginEvent event) {
        try {
            final Object profile =
                    event.getClass().getMethod("getPlayerProfile").invoke(event);
            final Object properties =
                    profile.getClass().getMethod("getProperties").invoke(profile);
            return properties instanceof final Collection<?> collection ? collection : null;
        } catch (final ReflectiveOperationException | RuntimeException error) {
            if (WARNED.compareAndSet(false, true)) {
                this.plugin
                        .slf4j()
                        .warn("proxy.shared-secret is set, but this server cannot read profile properties before"
                                + " login (Paper only); players verified on the proxy are checked here again");
            }
            return null;
        }
    }

    private static String string(final Object target, final String getter) {
        try {
            final Method method = target.getClass().getMethod(getter);
            final Object value = method.invoke(target);
            return value instanceof final String text ? text : null;
        } catch (final ReflectiveOperationException | RuntimeException error) {
            return null;
        }
    }
}
