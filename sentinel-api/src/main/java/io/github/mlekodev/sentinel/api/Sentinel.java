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
package io.github.mlekodev.sentinel.api;

import io.github.mlekodev.sentinel.api.captcha.CaptchaRegistry;
import io.github.mlekodev.sentinel.api.check.CheckRegistry;
import io.github.mlekodev.sentinel.api.event.EventBus;
import io.github.mlekodev.sentinel.api.network.NetworkIntelligence;
import java.util.UUID;

/**
 * Entry point to the Sentinel API.
 *
 * <p>Obtain the running instance with {@link SentinelProvider#get()}.
 */
public interface Sentinel {

    /** Registry of verification checks that run inside the limbo. */
    CheckRegistry checks();

    /** Registry of captcha generator families. */
    CaptchaRegistry captchas();

    /** Sentinel's events: {@code BotDetectedEvent} and {@code PlayerVerifiedEvent}. */
    EventBus events();

    /** Offline classification of IP addresses (residential, mobile, hosting, VPN, Tor). */
    NetworkIntelligence network();

    /** Returns {@code true} if the player with this UUID has passed verification. */
    boolean isVerified(UUID uniqueId);

    /** Returns {@code true} while attack mode is active. */
    boolean isUnderAttack();
}
