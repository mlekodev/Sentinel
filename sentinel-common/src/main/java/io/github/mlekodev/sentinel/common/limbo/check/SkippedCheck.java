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
package io.github.mlekodev.sentinel.common.limbo.check;

import io.github.mlekodev.sentinel.api.check.CheckResult;
import io.github.mlekodev.sentinel.api.check.CheckSession;

/**
 * A check that does not apply to the client's protocol version: it passes at once, because whatever an older client
 * (or a translator such as ViaVersion) answers would prove nothing.
 */
final class SkippedCheck implements CheckSession {

    static final SkippedCheck INSTANCE = new SkippedCheck();

    private SkippedCheck() {}

    @Override
    public boolean handle(final Object packet) {
        return false;
    }

    @Override
    public CheckResult result() {
        return CheckResult.PASSED;
    }
}
