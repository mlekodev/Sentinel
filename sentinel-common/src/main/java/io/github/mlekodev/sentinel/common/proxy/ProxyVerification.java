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
package io.github.mlekodev.sentinel.common.proxy;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Proof that Sentinel on the proxy verified a player, carried to the backend as a game profile property.
 *
 * <p>The value is {@code <epoch millis>:<HMAC-SHA256 of uuid and time>} keyed with {@code proxy.shared-secret},
 * so only a proxy that knows the secret can produce it, and an old value cannot be reused for long.
 */
public final class ProxyVerification {

    /** Name of the profile property. */
    public static final String PROPERTY = "sentinel_verified";

    /** How long a proof stays valid after the proxy issued it. */
    public static final Duration MAX_AGE = Duration.ofMinutes(2);

    private ProxyVerification() {}

    /** @throws IllegalArgumentException if {@code secret} is blank */
    public static String issue(final String secret, final UUID player, final long nowMillis) {
        if (secret.isBlank()) {
            throw new IllegalArgumentException("proxy.shared-secret is empty");
        }
        return nowMillis + ":" + mac(secret, player, nowMillis);
    }

    public static boolean valid(final String secret, final UUID player, final String value, final long nowMillis) {
        if (secret.isBlank()) {
            return false;
        }
        final int colon = value.indexOf(':');
        if (colon <= 0) {
            return false;
        }
        final long issued;
        try {
            issued = Long.parseLong(value.substring(0, colon));
        } catch (final NumberFormatException exception) {
            return false;
        }
        final long age = nowMillis - issued;
        if (age < -MAX_AGE.toMillis() || age > MAX_AGE.toMillis()) {
            return false;
        }
        final byte[] expected = mac(secret, player, issued).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, value.substring(colon + 1).getBytes(StandardCharsets.US_ASCII));
    }

    private static String mac(final String secret, final UUID player, final long millis) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            final byte[] digest = mac.doFinal((player + ":" + millis).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is unavailable", exception);
        }
    }
}
