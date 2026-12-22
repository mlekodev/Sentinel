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
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.check.CheckContext;
import io.github.mlekodev.sentinel.api.check.CheckResult;
import io.github.mlekodev.sentinel.api.check.CheckSession;
import io.github.mlekodev.sentinel.common.limbo.ConfigurationFingerprint;
import java.time.Duration;

/** Teleports the client with a random id and expects that exact id to be confirmed. */
public final class TeleportEchoCheck implements Check {

    @Override
    public String id() {
        return "teleport-echo";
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
        final int teleportId = context.random().nextInt(1, Integer.MAX_VALUE);
        final float yaw = context.random().nextFloat(-180f, 180f);
        context.send(new WrapperPlayServerPlayerPositionAndLook(0.5, 100.0, 0.5, yaw, 0f, (byte) 0, teleportId, false));
        return new Session(teleportId);
    }

    private static final class Session implements CheckSession {

        private final int teleportId;
        private CheckResult result = CheckResult.PENDING;

        Session(final int teleportId) {
            this.teleportId = teleportId;
        }

        @Override
        public boolean handle(final Object packet) {
            if (!(packet instanceof final PacketReceiveEvent event)
                    || event.getPacketType() != PacketType.Play.Client.TELEPORT_CONFIRM) {
                return false;
            }
            final int confirmed = new WrapperPlayClientTeleportConfirm(event).getTeleportId();
            this.result = confirmed == this.teleportId ? CheckResult.PASSED : CheckResult.fail("wrong-teleport-id");
            return true;
        }

        @Override
        public CheckResult result() {
            return this.result;
        }
    }
}
