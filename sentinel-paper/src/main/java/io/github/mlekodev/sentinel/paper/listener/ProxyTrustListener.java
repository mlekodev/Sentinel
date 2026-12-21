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
package io.github.mlekodev.sentinel.paper.listener;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.github.mlekodev.sentinel.common.proxy.ProxyVerification;
import io.github.mlekodev.sentinel.paper.SentinelPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

/**
 * Lets a player whom Sentinel on the proxy already verified skip the limbo here, once, when the proxy's signed
 * proof is valid. Without {@code proxy.shared-secret} nothing is trusted.
 */
public final class ProxyTrustListener implements Listener {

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
        for (final ProfileProperty property : event.getPlayerProfile().getProperties()) {
            if (ProxyVerification.PROPERTY.equals(property.getName())
                    && ProxyVerification.valid(
                            secret, event.getUniqueId(), property.getValue(), System.currentTimeMillis())) {
                this.plugin.verified().grantPass(event.getUniqueId());
                return;
            }
        }
    }
}
