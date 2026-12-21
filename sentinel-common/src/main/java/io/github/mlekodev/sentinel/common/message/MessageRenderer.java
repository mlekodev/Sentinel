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
package io.github.mlekodev.sentinel.common.message;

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
import org.jspecify.annotations.Nullable;

/** Renders translated, themed messages for a locale. Platform-independent; each platform adds its own senders. */
public final class MessageRenderer {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final TagResolver THEME = TagResolver.builder()
            .resolvers(Arrays.stream(Theme.values())
                    .map(colour -> Placeholder.styling(colour.tag(), TextColor.fromHexString(colour.hex())))
                    .toList())
            .resolver(Placeholder.parsed("wordmark", Theme.wordmark()))
            .build();

    private volatile Translator translator;
    private volatile String defaultLocale;
    private volatile boolean playerLanguage;

    /**
     * @param defaultLocale the server language, used for the console and, unless {@code playerLanguage}, players
     * @param playerLanguage whether players get messages in their own game language
     */
    public MessageRenderer(final Translator translator, final String defaultLocale, final boolean playerLanguage) {
        this.translator = translator;
        this.defaultLocale = defaultLocale;
        this.playerLanguage = playerLanguage;
    }

    /** Swaps languages after {@code /sentinel reload}. */
    public void update(final Translator newTranslator, final String newDefaultLocale, final boolean newPlayerLanguage) {
        this.translator = newTranslator;
        this.defaultLocale = newDefaultLocale;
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

    /** The language a player gets: their own only when the operator opted in, otherwise the server's. */
    public String localeFor(final @Nullable Locale playerLocale) {
        return this.playerLanguage && playerLocale != null ? playerLocale.toString() : this.defaultLocale;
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
        return this.defaultLocale;
    }
}
