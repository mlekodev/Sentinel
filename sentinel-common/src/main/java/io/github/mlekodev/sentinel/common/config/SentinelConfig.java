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

    @Comment("Language of every message, a file from lang/ such as en_US or pl_PL.")
    public String defaultLanguage = "pl_PL";

    @Comment("Show players messages in their own game language instead of the server language.")
    public boolean usePlayerLanguage = false;

    public PacketLimiter packetLimiter = new PacketLimiter();
    public Network network = new Network();
    public Limbo limbo = new Limbo();
    public Captcha captcha = new Captcha();
    public Detection detection = new Detection();
    public AttackMode attackMode = new AttackMode();
    public Updates updates = new Updates();
    public Proxy proxy = new Proxy();

    @ConfigSerializable
    public static final class Proxy {
        @Comment("Only for a Paper server behind a Velocity proxy that also runs Sentinel.\n"
                + "Put the same long random text here on the proxy and on every backend. Players the proxy\n"
                + "already checked then skip the check on the backend. Leave empty to always check here.\n"
                + "Keep it secret, like the Velocity forwarding secret.")
        public String sharedSecret = "";
    }

    @ConfigSerializable
    public static final class Updates {
        @Comment("Check GitHub for a new Sentinel release and tell the console and players with the\n"
                + "sentinel.updates permission (ops by default). Sends no server data, only reads the latest release.")
        public boolean enabled = true;

        @Comment("How often to check, in hours.")
        public int checkHours = 6;
    }

    @ConfigSerializable
    public static final class PacketLimiter {
        @Comment("Close connections that send oversized frames or flood packets. Runs on raw frames,\n"
                + "before decompression, ViaVersion and packet decoding.")
        public boolean enabled = true;

        @Comment("Largest single frame accepted, in bytes (compressed, as sent on the wire).")
        public int maxFrameBytes = 131_072;

        @Comment("Sustained packets per second per connection. Paper's built-in limiter allows 500.")
        public int packetsPerSecond = 500;

        @Comment("Sustained bytes per second per connection.")
        public int bytesPerSecond = 1_048_576;

        @Comment("Seconds of traffic that may arrive at once above the sustained rates.")
        public double burstSeconds = 2.0;

        @Comment("How long an IP is refused after tripping the limiter, in seconds. Local and private\n"
                + "addresses are never refused. Set to 0 if your proxy forwards from a public IP.")
        public int throttleSeconds = 30;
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

        @Comment("Days a verified player can rejoin without passing the limbo and captcha again.\n"
                + "0 means every join is verified, which is the safest setting.")
        public int rememberDays = 0;

        @Comment("Seconds a connection may spend in the limbo before it counts as failed.")
        public int timeoutSeconds = 15;

        @Comment("Seconds an IP is refused after failing the limbo or captcha. Each further failure within an\n"
                + "hour doubles it, up to failure-penalty-max-seconds. Local and private addresses are never\n"
                + "refused. 0 turns this off.")
        public int failurePenaltySeconds = 10;

        @Comment("Longest refusal after repeated failures, in seconds.")
        public int failurePenaltyMaxSeconds = 3600;
    }

    @ConfigSerializable
    public static final class Captcha {
        @Comment("When to show the captcha: NEVER, SUSPICIOUS, ATTACK, ALWAYS.")
        public Mode mode = Mode.ALWAYS;

        @Comment("Risk from the limbo at or above which SUSPICIOUS mode shows a captcha.")
        public double suspiciousThreshold = 0.3;

        public int attempts = 3;
        public int timeoutSeconds = 45;

        @Comment(
                "Minutes between new secret captcha style seeds. The seed is random, lives only in memory\n"
                        + "and never touches disk; a restart also draws a new one. Lower means collected captchas go stale faster.")
        public int seedRotationMinutes = 60;

        @Comment("Lowest captcha difficulty, 0.0-1.0. Risk and attack mode can only raise it. The default 1.0\n"
                + "always uses the hardest settings that stay readable for a human.")
        public double minDifficulty = 1.0;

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

        @Comment("Risk at or above which a player counts as a bot and is banned.\n"
                + "A chat wave, a copied movement stream or a series of generated names all reach it;\n"
                + "one odd-looking name alone does not.")
        public double banThreshold = 0.6;

        @Comment("Ban length in minutes. 0 bans forever.")
        public int banMinutes = 0;

        @Comment("Also ban the bot's IP address. Local and private addresses (127.x, 192.168.x, 10.x)\n"
                + "are never IP-banned, so one bot behind a shared network cannot lock everyone out.")
        public boolean banIp = true;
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
        public double correlationThreshold = 0.8;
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
