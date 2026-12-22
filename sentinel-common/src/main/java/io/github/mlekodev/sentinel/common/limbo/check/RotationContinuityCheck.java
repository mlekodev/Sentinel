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

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.check.CheckContext;
import io.github.mlekodev.sentinel.api.check.CheckResult;
import io.github.mlekodev.sentinel.api.check.CheckSession;
import io.github.mlekodev.sentinel.common.limbo.ConfigurationFingerprint;
import io.github.mlekodev.sentinel.common.limbo.RotationContinuity;
import java.time.Duration;

/**
 * Teleports the client to a yaw far outside one turn, then applies a relative yaw change, and
 * checks that the next rotation the client reports continues from the unbounded value.
 */
public final class RotationContinuityCheck implements Check {

    /** Relative-flag bit for yaw in the player-position packet. */
    private static final byte RELATIVE_YAW = 0x08;
    /** Relative position on all axes, so the client stays where it is. */
    private static final byte RELATIVE_POSITION = 0x01 | 0x02 | 0x04;

    @Override
    public String id() {
        return RotationContinuity.ID;
    }

    @Override
    public Duration timeout() {
        return Duration.ofSeconds(5);
    }

    @Override
    public CheckSession start(final CheckContext context) {
        if (context.protocolVersion() < ConfigurationFingerprint.PROTOCOL_1_9) {
            // Clients before 1.9 never confirm teleports; the check would fail every real player.
            return SkippedCheck.INSTANCE;
        }
        final float base = RotationContinuity.baseYaw(context.random());
        final float delta = RotationContinuity.delta(context.random());
        final int first = context.random().nextInt(1, Integer.MAX_VALUE);
        final int second = context.random().nextInt(1, Integer.MAX_VALUE);
        final float pitch = context.random().nextFloat(-30f, 30f);
        // Absolute yaw and pitch, unchanged position.
        context.send(new WrapperPlayServerPlayerPositionAndLook(0, 0, 0, base, pitch, RELATIVE_POSITION, first, false));
        // Relative yaw only; pitch stays absolute at the same value.
        context.send(new WrapperPlayServerPlayerPositionAndLook(
                0, 0, 0, delta, pitch, (byte) (RELATIVE_POSITION | RELATIVE_YAW), second, false));
        return new Session(first, second, RotationContinuity.expected(base, delta));
    }

    private static final class Session implements CheckSession {

        private final int first;
        private final int second;
        private final float expected;
        private int confirmed;
        private CheckResult result = CheckResult.PENDING;

        Session(final int first, final int second, final float expected) {
            this.first = first;
            this.second = second;
            this.expected = expected;
        }

        @Override
        public boolean handle(final Object packet) {
            if (!(packet instanceof final PacketReceiveEvent event) || this.result.finished()) {
                return false;
            }
            if (event.getPacketType() == PacketType.Play.Client.TELEPORT_CONFIRM) {
                final int id = new WrapperPlayClientTeleportConfirm(event).getTeleportId();
                final int wanted = this.confirmed == 0 ? this.first : this.second;
                if (id == wanted) {
                    this.confirmed++;
                    return true;
                }
                return false;
            }
            final boolean rotation = event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION
                    || event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;
            if (this.confirmed < 2 || !rotation) {
                return false;
            }
            final float reported =
                    new WrapperPlayClientPlayerFlying(event).getLocation().getYaw();
            this.result = switch (RotationContinuity.judge(this.expected, reported)) {
                case MATCH -> CheckResult.PASSED;
                case DEVIATION -> CheckResult.flag(0.5, "yaw-jump");
                case IMPOSSIBLE -> CheckResult.fail("yaw-discontinuity");
            };
            return true;
        }

        @Override
        public CheckResult result() {
            return this.result;
        }
    }
}
