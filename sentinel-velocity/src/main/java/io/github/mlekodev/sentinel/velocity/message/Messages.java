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
package io.github.mlekodev.sentinel.velocity.message;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import io.github.mlekodev.sentinel.common.i18n.Translator;
import io.github.mlekodev.sentinel.common.message.MessageRenderer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/** Velocity senders on top of the shared {@link MessageRenderer}. */
public final class Messages {

    private final ProxyServer proxy;
    private final MessageRenderer renderer;

    public Messages(
            final ProxyServer proxy,
            final Translator translator,
            final String defaultLocale,
            final boolean playerLanguage) {
        this.proxy = proxy;
        this.renderer = new MessageRenderer(translator, defaultLocale, playerLanguage);
    }

    /** Swaps languages after {@code /sentinel reload}. */
    public void update(final Translator translator, final String defaultLocale, final boolean playerLanguage) {
        this.renderer.update(translator, defaultLocale, playerLanguage);
    }

    public Component render(final String locale, final String key, final TagResolver... placeholders) {
        return this.renderer.render(locale, key, placeholders);
    }

    public void send(final CommandSource recipient, final String key, final TagResolver... placeholders) {
        recipient.sendMessage(render(localeOf(recipient), key, placeholders));
    }

    /** Sends to every player on the proxy with {@code permission}, and to the console. */
    public void broadcast(final String permission, final String key, final TagResolver... placeholders) {
        for (final Player player : this.proxy.getAllPlayers()) {
            if (player.hasPermission(permission)) {
                send(player, key, placeholders);
            }
        }
        send(this.proxy.getConsoleCommandSource(), key, placeholders);
    }

    public String defaultLocale() {
        return this.renderer.defaultLocale();
    }

    public boolean playerLanguage() {
        return this.renderer.playerLanguage();
    }

    public String localeOf(final CommandSource source) {
        return this.renderer.localeFor(source instanceof final Player player ? player.getEffectiveLocale() : null);
    }
}
