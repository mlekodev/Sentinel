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
package io.github.mlekodev.sentinel.api.check;

import io.github.mlekodev.sentinel.api.risk.RiskScore;
import java.util.Objects;

/**
 * Outcome of a check: either still running, or finished with a risk contribution.
 *
 * @param finished whether the check has completed
 * @param risk the risk this check adds; {@link RiskScore#NONE} for a clean pass
 * @param reason short machine-friendly reason shown in logs, e.g. {@code "wrong-teleport-id"}
 */
public record CheckResult(boolean finished, RiskScore risk, String reason) {

    public static final CheckResult PENDING = new CheckResult(false, RiskScore.NONE, "pending");
    public static final CheckResult PASSED = new CheckResult(true, RiskScore.NONE, "passed");

    public CheckResult {
        Objects.requireNonNull(risk, "risk");
        Objects.requireNonNull(reason, "reason");
    }

    public static CheckResult flag(final double risk, final String reason) {
        return new CheckResult(true, RiskScore.of(risk), reason);
    }

    public static CheckResult fail(final String reason) {
        return new CheckResult(true, RiskScore.CERTAIN, reason);
    }
}
