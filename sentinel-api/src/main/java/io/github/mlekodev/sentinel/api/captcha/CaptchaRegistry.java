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

import java.util.Collection;
import java.util.Optional;

/** Registry of captcha families. Third-party plugins may add their own. */
public interface CaptchaRegistry {

    void register(CaptchaGenerator generator);

    void unregister(String id);

    Optional<CaptchaGenerator> get(String id);

    Collection<CaptchaGenerator> all();
}
