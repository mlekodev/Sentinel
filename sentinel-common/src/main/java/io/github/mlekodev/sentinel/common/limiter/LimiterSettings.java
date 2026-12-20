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
package io.github.mlekodev.sentinel.common.limiter;

/**
 * Per-connection limits applied to raw frames.
 *
 * @param maxFrameBytes largest single frame accepted
 * @param packetsPerSecond sustained frame rate
 * @param bytesPerSecond sustained byte rate
 * @param burstSeconds how many seconds of traffic may arrive at once above the sustained rate
 */
public record LimiterSettings(int maxFrameBytes, int packetsPerSecond, int bytesPerSecond, double burstSeconds) {

    public LimiterSettings {
        if (maxFrameBytes <= 0 || packetsPerSecond <= 0 || bytesPerSecond <= 0 || burstSeconds <= 0) {
            throw new IllegalArgumentException("all limiter settings must be positive");
        }
    }
}
