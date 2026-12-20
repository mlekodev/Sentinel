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
package io.github.mlekodev.sentinel.paper.message;

import io.github.mlekodev.sentinel.api.network.NetworkCategory;
import io.github.mlekodev.sentinel.common.i18n.Translator;
import io.github.mlekodev.sentinel.common.theme.Theme;
import java.util.Arrays;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Renders translated, themed messages for a recipient's locale. */
public final class Messages {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final TagResolver THEME = TagResolver.builder()
            .resolvers(Arrays.stream(Theme.values())
                    .map(colour -> Placeholder.styling(colour.tag(), TextColor.fromHexString(colour.hex())))
                    .toList())
            .resolver(Placeholder.parsed("wordmark", Theme.wordmark()))
            .build();

    private volatile Translator translator;
    private volatile String consoleLocale;
    private volatile boolean playerLanguage;

    /**
     * @param consoleLocale the server language, used for the console and, unless {@code playerLanguage}, players
     * @param playerLanguage whether players get messages in their own game language
     */
    public Messages(final Translator translator, final String consoleLocale, final boolean playerLanguage) {
        this.translator = translator;
        this.consoleLocale = consoleLocale;
        this.playerLanguage = playerLanguage;
    }

    /** Swaps languages after {@code /sentinel reload}. */
    public void update(final Translator newTranslator, final String newConsoleLocale, final boolean newPlayerLanguage) {
        this.translator = newTranslator;
        this.consoleLocale = newConsoleLocale;
        this.playerLanguage = newPlayerLanguage;
    }

    public Component render(final String locale, final String key, final TagResolver... placeholders) {
        final Translator current = this.translator;
        final TagResolver resolver = TagResolver.builder()
                .resolver(THEME)
                .resolver(Placeholder.parsed("prefix", current.template(locale, "prefix")))
                .resolvers(placeholders)
                .build();
        return MINI.deserialize(current.template(locale, key), resolver);
    }

    public Component render(final CommandSender recipient, final String key, final TagResolver... placeholders) {
        return render(localeOf(recipient), key, placeholders);
    }

    public void send(final CommandSender recipient, final String key, final TagResolver... placeholders) {
        recipient.sendMessage(render(recipient, key, placeholders));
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
        return "network.category." + category.name().toLowerCase(Locale.ROOT);
    }

    /** Whether players get messages in their own game language instead of the server language. */
    public boolean playerLanguage() {
        return this.playerLanguage;
    }

    /** The server language, used for the console and for players unless {@link #playerLanguage()}. */
    public String defaultLocale() {
        return this.consoleLocale;
    }

    public String localeOf(final CommandSender sender) {
        if (this.playerLanguage && sender instanceof final Player player) {
            final Locale locale = player.locale();
            return locale.toString();
        }
        return this.consoleLocale;
    }
}
