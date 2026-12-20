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
package io.github.mlekodev.sentinel.api.captcha;

/**
 * Server-specific visual style derived from a secret seed created on first start.
 *
 * <p>Every server renders its captchas from a different distribution, so a solver trained on one
 * server does not transfer to another.
 *
 * @param seed the secret per-server seed
 * @param difficulty value in {@code [0, 1]}; higher means more noise and distortion
 */
public record CaptchaStyle(long seed, double difficulty) {

    public CaptchaStyle {
        if (difficulty < 0.0 || difficulty > 1.0) {
            throw new IllegalArgumentException("difficulty must be within [0, 1]");
        }
    }

    public CaptchaStyle withDifficulty(final double newDifficulty) {
        return new CaptchaStyle(this.seed, newDifficulty);
    }
}
