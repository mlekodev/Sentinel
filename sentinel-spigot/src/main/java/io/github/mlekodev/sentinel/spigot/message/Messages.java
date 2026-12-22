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
package io.github.mlekodev.sentinel.spigot.message;

import io.github.mlekodev.sentinel.api.network.NetworkCategory;
import io.github.mlekodev.sentinel.common.i18n.Translator;
import io.github.mlekodev.sentinel.common.message.MessageRenderer;
import java.util.Locale;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Paper senders on top of the shared {@link MessageRenderer}. */
public final class Messages {

    private final MessageRenderer renderer;
    /** Sends Adventure components on every server version, Spigot 1.8 included. */
    private final BukkitAudiences audiences;

    /**
     * @param consoleLocale the server language, used for the console and, unless {@code playerLanguage}, players
     * @param playerLanguage whether players get messages in their own game language
     */
    public Messages(
            final BukkitAudiences audiences,
            final Translator translator,
            final String consoleLocale,
            final boolean playerLanguage) {
        this.audiences = audiences;
        this.renderer = new MessageRenderer(translator, consoleLocale, playerLanguage);
    }

    /** Swaps languages after {@code /sentinel reload}. */
    public void update(final Translator newTranslator, final String newConsoleLocale, final boolean newPlayerLanguage) {
        this.renderer.update(newTranslator, newConsoleLocale, newPlayerLanguage);
    }

    public Component render(final String locale, final String key, final TagResolver... placeholders) {
        return this.renderer.render(locale, key, placeholders);
    }

    /**
     * {@code key} as section-sign text, for kick and login-denied messages, which Bukkit takes only as strings on
     * older servers. Hex colours are downsampled to the nearest of the 16 legacy colours.
     */
    public String legacy(final String locale, final String key, final TagResolver... placeholders) {
        return LegacyComponentSerializer.legacySection().serialize(render(locale, key, placeholders));
    }

    /** {@code key} as section-sign text in {@code recipient}'s language. */
    public String legacy(final CommandSender recipient, final String key, final TagResolver... placeholders) {
        return legacy(localeOf(recipient), key, placeholders);
    }

    public Component render(final CommandSender recipient, final String key, final TagResolver... placeholders) {
        return render(localeOf(recipient), key, placeholders);
    }

    public void send(final CommandSender recipient, final String key, final TagResolver... placeholders) {
        this.audiences.sender(recipient).sendMessage(render(recipient, key, placeholders));
    }

    /** Sends to every online player with {@code permission}, and to the console. */
    public void broadcast(final String permission, final String key, final TagResolver... placeholders) {
        for (final Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(permission)) {
                send(player, key, placeholders);
            }
        }
        send(Bukkit.getConsoleSender(), key, placeholders);
    }

    /** Translation key of a network category's display name. */
    public static String categoryKey(final NetworkCategory category) {
        return MessageRenderer.categoryKey(category);
    }

    /** Whether players get messages in their own game language instead of the server language. */
    public boolean playerLanguage() {
        return this.renderer.playerLanguage();
    }

    /** The server language, used for the console and for players unless {@link #playerLanguage()}. */
    public String defaultLocale() {
        return this.renderer.defaultLocale();
    }

    public String localeOf(final CommandSender sender) {
        if (!(sender instanceof final Player player)) {
            return this.renderer.localeFor(null);
        }
        final Locale locale = this.audiences.player(player).get(Identity.LOCALE).orElse(null);
        return this.renderer.localeFor(locale);
    }
}
