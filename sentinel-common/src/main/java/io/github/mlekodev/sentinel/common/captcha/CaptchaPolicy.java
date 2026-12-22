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
package io.github.mlekodev.sentinel.common.captcha;

import io.github.mlekodev.sentinel.common.config.SentinelConfig;

/** Decides when a player who passed the limbo checks must also solve a captcha, and how hard it is. */
public final class CaptchaPolicy {

    private CaptchaPolicy() {}

    /**
     * Returns whether a captcha is required.
     *
     * @param config captcha settings
     * @param risk combined limbo risk in [0, 1]
     * @param attack whether attack mode is active
     */
    public static boolean required(final SentinelConfig.Captcha config, final double risk, final boolean attack) {
        return switch (config.mode) {
            case NEVER -> false;
            case ALWAYS -> true;
            case ATTACK -> attack;
            case SUSPICIOUS -> attack || risk >= config.suspiciousThreshold;
        };
    }

    /** Returns the captcha difficulty in [0, 1]: harder for riskier connections and during attacks. */
    public static double difficulty(final double risk, final boolean attack) {
        return Math.min(0.25 + Math.max(0.0, Math.min(risk, 1.0)) * 0.5 + (attack ? 0.35 : 0.0), 1.0);
    }

    /** Returns the difficulty from {@link #difficulty(double, boolean)}, never below the configured minimum. */
    public static double difficulty(final SentinelConfig.Captcha config, final double risk, final boolean attack) {
        return Math.max(Math.max(0.0, Math.min(config.minDifficulty, 1.0)), difficulty(risk, attack));
    }
}
