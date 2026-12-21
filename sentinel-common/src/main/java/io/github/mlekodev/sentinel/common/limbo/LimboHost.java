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
package io.github.mlekodev.sentinel.common.limbo;

import io.github.mlekodev.sentinel.common.captcha.CaptchaSeed;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.registry.Registries;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/** What the shared limbo code needs from the running plugin, on any platform. */
public interface LimboHost {

    SentinelConfig sentinelConfig();

    /** Captcha families, built-in and registered by other plugins. */
    Registries.Captchas captchas();

    /** The rotating secret seed behind every captcha style. */
    CaptchaSeed captchaSeed();

    /** Renders a translated, themed message in {@code locale}. */
    Component render(String locale, String key, TagResolver... placeholders);
}
