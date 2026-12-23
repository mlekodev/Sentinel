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
package io.github.mlekodev.sentinel.spigot.limbo;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientKeepAlive;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientSettings;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisconnect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerKeepAlive;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerAbilities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import io.github.mlekodev.sentinel.api.captcha.CaptchaGenerator;
import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.event.PlayerVerifiedEvent;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.captcha.CaptchaPolicy;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.limbo.CaptchaStage;
import io.github.mlekodev.sentinel.common.limbo.CheckRunner;
import io.github.mlekodev.sentinel.common.limbo.ConfigurationFingerprint;
import io.github.mlekodev.sentinel.common.limbo.LimboContext;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import io.netty.channel.Channel;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/**
 * One connection's trip through the limbo on a server without a configuration phase (before 1.20.2).
 *
 * <p>The server has already put the player into its world, so Sentinel lets through only what the client needs to
 * show a world (the join packet, terrain, the spawn position) and blocks everything else: chat, entities, other
 * players, inventories. The server's keep-alives are answered on the player's behalf and the player's own packets
 * never reach the server. The checks and the captcha then run as in the normal limbo. A player who passes gets a
 * one-time pass and is asked to join again; that next join goes straight in. Everything runs on the event loop.
 */
final class LegacyLimboSession {

    /** Server packets that build the world the client stands in; they keep it out of the loading screen. */
    private static final Set<PacketTypeCommon> WORLD = Set.of(
            PacketType.Play.Server.CHUNK_DATA,
            PacketType.Play.Server.MAP_CHUNK_BULK,
            PacketType.Play.Server.UNLOAD_CHUNK,
            PacketType.Play.Server.UPDATE_LIGHT,
            PacketType.Play.Server.UPDATE_VIEW_POSITION,
            PacketType.Play.Server.UPDATE_VIEW_DISTANCE,
            PacketType.Play.Server.UPDATE_SIMULATION_DISTANCE,
            PacketType.Play.Server.SPAWN_POSITION,
            PacketType.Play.Server.TIME_UPDATE,
            PacketType.Play.Server.SERVER_DIFFICULTY,
            PacketType.Play.Server.TAGS,
            PacketType.Play.Server.DECLARE_RECIPES,
            PacketType.Play.Server.WORLD_BORDER,
            PacketType.Play.Server.INITIALIZE_WORLD_BORDER,
            PacketType.Play.Server.BLOCK_CHANGE,
            PacketType.Play.Server.MULTI_BLOCK_CHANGE,
            PacketType.Play.Server.PLAYER_POSITION_AND_LOOK);

    private final SentinelPlugin plugin;
    private final User user;
    private final Channel channel;
    private final Duration timeout;

    private boolean joined;
    private boolean started;
    private boolean done;
    private boolean positionSeen;
    private boolean spawnConfirmed;
    private int spawnTeleportId = Integer.MIN_VALUE;
    private long startedNanos;
    private RiskScore risk = RiskScore.NONE;
    private @Nullable String locale;
    private @Nullable CheckRunner checks;
    private @Nullable CaptchaStage captcha;
    private @Nullable ScheduledFuture<?> deadline;
    private @Nullable ScheduledFuture<?> ticker;

    LegacyLimboSession(final SentinelPlugin plugin, final User user, final Duration timeout) {
        this.plugin = plugin;
        this.user = user;
        this.channel = (Channel) user.getChannel();
        this.timeout = timeout;
    }

    boolean done() {
        return this.done;
    }

    void onServerPacket(final PacketSendEvent event) {
        final PacketTypeCommon type = event.getPacketType();
        if (!this.joined) {
            if (type == PacketType.Play.Server.JOIN_GAME) {
                this.joined = true;
                event.getTasksAfterSend().add(() -> this.channel.eventLoop().execute(this::start));
            }
            return;
        }
        if (this.done) {
            return;
        }
        if (type == PacketType.Play.Server.DISCONNECT) {
            // A ban, a kick or a server stop: the player must see the reason.
            return;
        }
        if (type == PacketType.Play.Server.KEEP_ALIVE) {
            // Answer for the player, so the server never times them out while they are in the limbo.
            final long id = new WrapperPlayServerKeepAlive(event).getId();
            event.setCancelled(true);
            this.user.receivePacketSilently(new WrapperPlayClientKeepAlive(id));
            return;
        }
        if (!WORLD.contains(type)) {
            event.setCancelled(true);
            return;
        }
        if (type == PacketType.Play.Server.PLAYER_POSITION_AND_LOOK && !this.positionSeen) {
            this.positionSeen = true;
            if (protocol() >= ConfigurationFingerprint.PROTOCOL_1_9) {
                this.spawnTeleportId = new WrapperPlayServerPlayerPositionAndLook(event).getTeleportId();
            } else {
                // Clients before 1.9 leave the loading screen on the position packet and confirm nothing.
                this.spawnConfirmed = true;
                event.getTasksAfterSend().add(() -> this.channel.eventLoop().execute(this::settleSafely));
            }
        }
    }

    void onClientPacket(final PacketReceiveEvent event) {
        if (!this.joined || this.done) {
            return;
        }
        if (event.getPacketType() == PacketType.Play.Client.CLIENT_SETTINGS) {
            this.locale = new WrapperPlayClientSettings(event).getLocale();
            return;
        }
        // Nothing the player does in the limbo reaches the server.
        event.setCancelled(true);
        // The confirmation can arrive before start() has run; it is sent only once, so it must not be lost.
        final boolean confirmsSpawn = !this.spawnConfirmed
                && event.getPacketType() == PacketType.Play.Client.TELEPORT_CONFIRM
                && new WrapperPlayClientTeleportConfirm(event).getTeleportId() == this.spawnTeleportId;
        if (confirmsSpawn) {
            this.spawnConfirmed = true;
        }
        if (!this.started) {
            return;
        }
        if (this.captcha != null) {
            this.captcha.onPacket(event);
            return;
        }
        if (!confirmsSpawn && this.checks != null) {
            this.checks.handle(event);
        }
        settle();
    }

    /** The channel closed; release everything without treating it as a detection. */
    void onClose() {
        if (!this.done) {
            this.done = true;
            cancelTimers();
            leaveLimbo();
        }
    }

    /** An internal error must end in a clean rejection, never in letting the connection through. */
    void fail(final RuntimeException error) {
        this.plugin.slf4j().warn("Limbo: internal error for {}, closing the connection", name(), error);
        finish(false, "internal-error");
    }

    // ---- flow ---------------------------------------------------------------------------------

    private void start() {
        if (this.done || this.started) {
            return;
        }
        this.started = true;
        this.startedNanos = System.nanoTime();
        this.plugin.statistics().inLimbo().incrementAndGet();
        // May fly, so it never falls through the world while it stands still in the limbo.
        this.user.sendPacketSilently(new WrapperPlayServerPlayerAbilities(true, true, true, false, 0.05f, 0.1f));

        final SentinelConfig.Limbo config = this.plugin.sentinelConfig().limbo;
        final List<Check> available = this.plugin.checks().all().stream()
                .filter(check -> !config.disabledChecks.contains(check.id()))
                .toList();
        this.checks = new CheckRunner(
                available,
                config.checksPerConnection,
                new LimboContext(this.user, this.channel, new SplittableRandom()));
        this.checks.start();
        this.deadline = this.channel.eventLoop().schedule(this::expire, this.timeout.toMillis(), TimeUnit.MILLISECONDS);
        this.ticker = this.channel
                .eventLoop()
                .scheduleAtFixedRate(
                        this::tick, CheckRunner.TICK_MILLIS, CheckRunner.TICK_MILLIS, TimeUnit.MILLISECONDS);
    }

    private void tick() {
        try {
            if (this.done || this.checks == null) {
                return;
            }
            this.checks.tick();
            settle();
        } catch (final RuntimeException error) {
            fail(error);
        }
    }

    private void settleSafely() {
        try {
            settle();
        } catch (final RuntimeException error) {
            fail(error);
        }
    }

    /** Moves on once every check finished and the client has left the loading screen. */
    private void settle() {
        final CheckRunner runner = this.checks;
        if (this.done || this.captcha != null || runner == null || !runner.finished() || !this.spawnConfirmed) {
            return;
        }
        if (this.ticker != null) {
            this.ticker.cancel(false);
            this.ticker = null;
        }
        final CheckRunner.Outcome outcome = runner.outcome();
        this.risk = outcome.risk();
        final boolean passed = !this.risk.atLeast(this.plugin.sentinelConfig().limbo.rejectThreshold);
        if (passed && startCaptcha(outcome.reason())) {
            return;
        }
        finish(passed, outcome.reason());
    }

    private void expire() {
        if (this.done) {
            return;
        }
        final boolean inCaptcha = this.captcha != null;
        finish(false, inCaptcha ? "captcha-timeout" : "timeout");
    }

    private boolean startCaptcha(final String reason) {
        final SentinelConfig.Captcha config = this.plugin.sentinelConfig().captcha;
        final boolean attack = this.plugin.attack().active();
        if (!CaptchaPolicy.required(config, this.risk.value(), attack)) {
            return false;
        }
        final List<CaptchaGenerator> generators = CaptchaStage.available(this.plugin);
        if (generators.isEmpty()) {
            this.plugin.slf4j().warn("Limbo: captcha required for {} but no captcha family is enabled", name());
            return false;
        }
        if (this.deadline != null) {
            this.deadline.cancel(false);
        }
        this.deadline =
                this.channel.eventLoop().schedule(this::expire, Math.max(10, config.timeoutSeconds), TimeUnit.SECONDS);
        final String passedReason = reason.equals("passed") ? "captcha-solved" : reason + ",captcha-solved";
        this.captcha = new CaptchaStage(
                this.plugin,
                this.user,
                this.channel,
                language(),
                CaptchaPolicy.difficulty(config, this.risk.value(), attack),
                generators,
                new CaptchaStage.Listener() {
                    @Override
                    public void solved() {
                        LegacyLimboSession.this.captcha = null;
                        finish(true, passedReason);
                    }

                    @Override
                    public void failed(final String why) {
                        LegacyLimboSession.this.captcha = null;
                        finish(false, why);
                    }

                    @Override
                    public void error(final RuntimeException error) {
                        LegacyLimboSession.this.captcha = null;
                        fail(error);
                    }
                });
        this.captcha.start();
        return true;
    }

    private void finish(final boolean passed, final String reason) {
        if (this.done) {
            return;
        }
        this.done = true;
        cancelTimers();
        leaveLimbo();
        final UUID uniqueId = this.user.getUUID();
        final @Nullable InetSocketAddress remote =
                this.channel.remoteAddress() instanceof final InetSocketAddress address ? address : null;
        final String key;
        if (passed) {
            key = "disconnect.verified";
            this.plugin.statistics().recordVerified();
            if (uniqueId != null) {
                // The next join, within a few minutes, skips the limbo.
                this.plugin.verified().grantPass(uniqueId);
                this.plugin
                        .verified()
                        .markVerified(uniqueId, Duration.ofDays(this.plugin.sentinelConfig().limbo.rememberDays));
            }
            final long millis =
                    Duration.ofNanos(System.nanoTime() - this.startedNanos).toMillis();
            this.plugin
                    .slf4j()
                    .info(
                            "Limbo: {} passed in {} ms (risk {}); asked to join again",
                            name(),
                            millis,
                            this.risk.value());
            if (uniqueId != null && remote != null) {
                this.plugin.events().post(new PlayerVerifiedEvent(uniqueId, name(), remote.getAddress(), this.risk));
            }
        } else {
            key = "disconnect.failed";
            this.plugin.statistics().recordBlocked();
            this.plugin.slf4j().info("Limbo: {} rejected ({})", name(), reason);
            if (remote != null && remote.getAddress() != null) {
                this.plugin.penalize(remote.getAddress());
            }
        }
        this.user.sendPacketSilently(new WrapperPlayServerDisconnect(this.plugin.render(language(), key)));
        this.channel.close();
    }

    // ---- helpers ------------------------------------------------------------------------------

    private void leaveLimbo() {
        if (this.started) {
            this.started = false;
            this.plugin.statistics().inLimbo().decrementAndGet();
        }
    }

    private void cancelTimers() {
        if (this.ticker != null) {
            this.ticker.cancel(false);
            this.ticker = null;
        }
        if (this.deadline != null) {
            this.deadline.cancel(false);
            this.deadline = null;
        }
        final CaptchaStage stage = this.captcha;
        if (stage != null) {
            this.captcha = null;
            stage.stop();
        }
    }

    /** Server language unless the operator opted into each player's own game language. */
    private String language() {
        return this.plugin.messages().playerLanguage() && this.locale != null
                ? this.locale
                : this.plugin.messages().defaultLocale();
    }

    private int protocol() {
        return this.user.getClientVersion().getProtocolVersion();
    }

    private String name() {
        final String name = this.user.getProfile().getName();
        return name != null ? name : String.valueOf(this.channel.remoteAddress());
    }
}
