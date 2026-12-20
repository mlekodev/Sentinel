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
package io.github.mlekodev.sentinel.common.registry;

import io.github.mlekodev.sentinel.api.captcha.CaptchaGenerator;
import io.github.mlekodev.sentinel.api.captcha.CaptchaRegistry;
import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.check.CheckRegistry;

/** Concrete registries backing the public API. */
public final class Registries {

    private Registries() {}

    public static final class Checks extends SimpleRegistry<Check> implements CheckRegistry {
        public Checks() {
            super(Check::id);
        }
    }

    public static final class Captchas extends SimpleRegistry<CaptchaGenerator> implements CaptchaRegistry {
        public Captchas() {
            super(CaptchaGenerator::id);
        }
    }
}
