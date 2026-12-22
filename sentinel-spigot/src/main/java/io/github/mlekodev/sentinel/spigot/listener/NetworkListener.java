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

import io.github.mlekodev.sentinel.api.event.BotDetectedEvent;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.network.NetworkFilter;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import io.github.mlekodev.sentinel.spigot.message.Messages;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

/** Rejects logins from datacenter, VPN, proxy and Tor addresses before the player is created. */
public final class NetworkListener implements Listener {

    private final SentinelPlugin plugin;

    public NetworkListener(final SentinelPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(final AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        if (event.getAddress() instanceof java.net.Inet6Address
                && this.plugin.prefixBans().isBanned(event.getAddress())) {
            final Messages messages = this.plugin.messages();
            event.disallow(
                    AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                    messages.legacy(messages.defaultLocale(), "disconnect.bot"));
            return;
        }
        if (!this.plugin.sentinelConfig().network.enabled) {
            return;
        }
        final NetworkFilter.Verdict verdict = this.plugin.network().check(event.getAddress());
        if (verdict.allowed()) {
            return;
        }

        final BotDetectedEvent detected = new BotDetectedEvent(
                event.getUniqueId(),
                event.getName(),
                event.getAddress(),
                BotDetectedEvent.Stage.NETWORK_FILTER,
                verdict.reason(),
                RiskScore.CERTAIN);
        this.plugin.events().post(detected);
        if (detected.isCancelled()) {
            return;
        }

        this.plugin.statistics().recordBlocked();
        // The client's locale is unknown before login; use the server's default language.
        final Messages messages = this.plugin.messages();
        final String locale = messages.defaultLocale();
        event.disallow(
                AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                messages.legacy(
                        locale,
                        "disconnect.network",
                        Placeholder.component(
                                "category",
                                messages.render(
                                        locale,
                                        Messages.categoryKey(verdict.info().category())))));
    }
}
