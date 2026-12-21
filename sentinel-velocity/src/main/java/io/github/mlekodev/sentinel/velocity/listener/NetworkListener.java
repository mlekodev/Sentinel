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
package io.github.mlekodev.sentinel.velocity.listener;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import io.github.mlekodev.sentinel.api.event.BotDetectedEvent;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.message.MessageRenderer;
import io.github.mlekodev.sentinel.common.network.NetworkFilter;
import io.github.mlekodev.sentinel.velocity.SentinelVelocity;
import io.github.mlekodev.sentinel.velocity.message.Messages;
import java.net.InetAddress;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

/** Rejects logins from datacenter, VPN, proxy and Tor addresses before the proxy authenticates them. */
public final class NetworkListener {

    private final SentinelVelocity plugin;

    public NetworkListener(final SentinelVelocity plugin) {
        this.plugin = plugin;
    }

    @Subscribe(priority = Short.MAX_VALUE)
    public void onPreLogin(final PreLoginEvent event) {
        if (!event.getResult().isAllowed() || !this.plugin.sentinelConfig().network.enabled) {
            return;
        }
        final InetAddress address = event.getConnection().getRemoteAddress().getAddress();
        final NetworkFilter.Verdict verdict = this.plugin.network().check(address);
        if (verdict.allowed()) {
            return;
        }

        final BotDetectedEvent detected = this.plugin
                .events()
                .post(new BotDetectedEvent(
                        event.getUniqueId(),
                        event.getUsername(),
                        address,
                        BotDetectedEvent.Stage.NETWORK_FILTER,
                        verdict.reason(),
                        RiskScore.CERTAIN));
        if (detected.isCancelled()) {
            return;
        }

        this.plugin.statistics().recordBlocked();
        // The client's locale is unknown before login; use the server's default language.
        final Messages messages = this.plugin.messages();
        final String locale = messages.defaultLocale();
        event.setResult(PreLoginEvent.PreLoginComponentResult.denied(messages.render(
                locale,
                "disconnect.network",
                Placeholder.component(
                        "category",
                        messages.render(
                                locale,
                                MessageRenderer.categoryKey(verdict.info().category()))))));
    }
}
