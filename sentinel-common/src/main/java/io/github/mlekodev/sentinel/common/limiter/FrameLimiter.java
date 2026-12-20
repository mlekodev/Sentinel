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
 * Decides whether one connection's next frame is acceptable.
 *
 * <p>Frames are checked before decompression and decoding, so a crash or flood packet is dropped
 * without the server spending any work on it. Not thread-safe; owned by one channel.
 */
public final class FrameLimiter {

    /** Outcome of checking one frame. */
    public enum Verdict {
        ALLOWED,
        FRAME_TOO_LARGE,
        PACKET_RATE,
        BYTE_RATE
    }

    private final int maxFrameBytes;
    private final TokenBucket packets;
    private final TokenBucket bytes;

    public FrameLimiter(final LimiterSettings settings, final long nowNanos) {
        this.maxFrameBytes = settings.maxFrameBytes();
        this.packets = new TokenBucket(
                settings.packetsPerSecond(), settings.packetsPerSecond() * settings.burstSeconds(), nowNanos);
        // The byte bucket must always fit one maximum-size frame, or such a frame could never pass.
        final double byteCapacity =
                Math.max(settings.bytesPerSecond() * settings.burstSeconds(), settings.maxFrameBytes());
        this.bytes = new TokenBucket(settings.bytesPerSecond(), byteCapacity, nowNanos);
    }

    public Verdict check(final int frameBytes, final long nowNanos) {
        if (frameBytes > this.maxFrameBytes) {
            return Verdict.FRAME_TOO_LARGE;
        }
        if (!this.packets.tryConsume(1, nowNanos)) {
            return Verdict.PACKET_RATE;
        }
        if (!this.bytes.tryConsume(frameBytes, nowNanos)) {
            return Verdict.BYTE_RATE;
        }
        return Verdict.ALLOWED;
    }
}
