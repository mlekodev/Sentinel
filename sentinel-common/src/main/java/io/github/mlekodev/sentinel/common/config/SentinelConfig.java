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
package io.github.mlekodev.sentinel.common.config;

import java.util.ArrayList;
import java.util.List;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Comment;

/**
 * Root of {@code config.yml}. Field defaults are the shipped defaults; missing keys are filled in
 * and written back on load, so new options appear automatically after an update.
 */
@ConfigSerializable
public final class SentinelConfig {

    /** Bumped whenever a migration is needed. Never edit by hand. */
    public static final int CURRENT_VERSION = 1;

    @Comment("Internal schema version. Do not edit.")
    public int version = CURRENT_VERSION;

    @Comment("Language used when a player's locale has no translation, and for the console.")
    public String defaultLanguage = "en_US";

    public PacketLimiter packetLimiter = new PacketLimiter();
    public Network network = new Network();
    public Limbo limbo = new Limbo();
    public Captcha captcha = new Captcha();
    public Detection detection = new Detection();
    public AttackMode attackMode = new AttackMode();

    @ConfigSerializable
    public static final class PacketLimiter {
        @Comment("Drop connections that exceed these limits before any packet is decoded.")
        public boolean enabled = true;

        public StateLimit handshake = new StateLimit(8, 4 * 1024, 1024);
        public StateLimit login = new StateLimit(40, 64 * 1024, 32 * 1024);
        public StateLimit configuration = new StateLimit(60, 256 * 1024, 64 * 1024);
        public StateLimit play = new StateLimit(300, 1024 * 1024, 2_097_151);

        @Comment("How long an IP is refused after tripping the limiter, in seconds.")
        public int throttleSeconds = 30;
    }

    @ConfigSerializable
    public static final class StateLimit {
        @Comment("Sustained packets per second; bursts up to twice this are tolerated.")
        public int packetsPerSecond;

        @Comment("Sustained bytes per second (compressed, on the wire).")
        public int bytesPerSecond;

        @Comment("Largest single frame accepted in this state, in bytes.")
        public int maxFrameBytes;

        public StateLimit() {}

        StateLimit(final int packetsPerSecond, final int bytesPerSecond, final int maxFrameBytes) {
            this.packetsPerSecond = packetsPerSecond;
            this.bytesPerSecond = bytesPerSecond;
            this.maxFrameBytes = maxFrameBytes;
        }
    }

    @ConfigSerializable
    public static final class Network {
        @Comment("Reject datacenter, VPN, proxy and Tor addresses. Uses offline data only, no API key.")
        public boolean enabled = true;

        @Comment("Allow addresses with no data. Turning this off is stricter but may block real players.")
        public boolean allowUnknown = true;

        @Comment("How often public datasets are refreshed, in hours.")
        public int refreshHours = 24;

        @Comment("Always allowed: IPs, CIDR ranges (1.2.3.0/24) or ASNs (AS12345).")
        public List<String> allow = new ArrayList<>();

        @Comment("Always denied, same formats as 'allow'.")
        public List<String> deny = new ArrayList<>();
    }

    @ConfigSerializable
    public static final class Limbo {
        @Comment("Hold new connections in a virtual world until they pass protocol checks.")
        public boolean enabled = true;

        @Comment("How many checks are drawn at random for each connection.")
        public int checksPerConnection = 4;

        @Comment("Checks to never run, by id.")
        public List<String> disabledChecks = new ArrayList<>();

        @Comment("Combined risk at or above which the connection is rejected (0.0 - 1.0).")
        public double rejectThreshold = 0.8;

        @Comment("Days a verified player can rejoin without passing the limbo again.")
        public int rememberDays = 14;
    }

    @ConfigSerializable
    public static final class Captcha {
        @Comment("When to show the captcha: NEVER, SUSPICIOUS, ATTACK, ALWAYS.")
        public Mode mode = Mode.SUSPICIOUS;

        @Comment("Risk from the limbo at or above which SUSPICIOUS mode shows a captcha.")
        public double suspiciousThreshold = 0.3;

        public int attempts = 3;
        public int timeoutSeconds = 45;

        @Comment("Captcha families to draw from. Remove one to disable it.")
        public List<String> families = new ArrayList<>(List.of("glyphs", "temporal", "counting", "rotation"));

        public enum Mode {
            NEVER,
            SUSPICIOUS,
            ATTACK,
            ALWAYS
        }
    }

    @ConfigSerializable
    public static final class Detection {
        public Chat chat = new Chat();
        public Movement movement = new Movement();
        public Nicknames nicknames = new Nicknames();

        @Comment("Risk at or above which a player is alerted to staff.")
        public double alertThreshold = 0.6;

        @Comment("Risk at or above which a player is kicked.")
        public double kickThreshold = 0.9;
    }

    @ConfigSerializable
    public static final class Chat {
        public boolean enabled = true;

        @Comment("Same or near-identical message from this many fresh players flags them all.")
        public int clusterSize = 3;

        @Comment("Window in which clustered messages are compared, in seconds.")
        public int clusterWindowSeconds = 20;
    }

    @ConfigSerializable
    public static final class Movement {
        public boolean enabled = true;

        @Comment("Ticks of movement history compared between players.")
        public int windowTicks = 200;

        @Comment("Largest replay delay searched for, in ticks.")
        public int maxLagTicks = 100;

        @Comment("Correlation (0.0 - 1.0) treated as a copied movement stream.")
        public double correlationThreshold = 0.97;
    }

    @ConfigSerializable
    public static final class Nicknames {
        public boolean enabled = true;

        @Comment("Recent joins kept for pattern analysis.")
        public int window = 200;
    }

    @ConfigSerializable
    public static final class AttackMode {
        @Comment("Joins per second that switch attack mode on automatically.")
        public int joinsPerSecond = 15;

        @Comment("Seconds below the threshold before attack mode switches off.")
        public int cooldownSeconds = 60;
    }
}
