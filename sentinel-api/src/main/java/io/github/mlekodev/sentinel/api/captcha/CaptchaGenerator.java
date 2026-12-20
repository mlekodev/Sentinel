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

import java.util.random.RandomGenerator;

/**
 * Produces captcha challenges of one family (distorted glyphs, counting, rotation, ...).
 *
 * <p>Generators must be thread-safe: Sentinel renders challenges off the main thread and in
 * parallel. All randomness has to come from the supplied {@link RandomGenerator} and {@link
 * CaptchaStyle}, so that a challenge is fully determined by its inputs.
 */
public interface CaptchaGenerator {

    /** Stable, lowercase identifier used in configuration, e.g. {@code "glyphs"}. */
    String id();

    CaptchaChallenge generate(CaptchaStyle style, RandomGenerator random);
}
