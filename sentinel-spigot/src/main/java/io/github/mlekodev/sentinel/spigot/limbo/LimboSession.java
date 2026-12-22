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
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.nbt.NBTCompound;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.Difficulty;
import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.protocol.world.chunk.LightData;
import com.github.retrooper.packetevents.protocol.world.chunk.TileEntity;
import com.github.retrooper.packetevents.protocol.world.chunk.impl.v_1_18.Chunk_v1_18;
import com.github.retrooper.packetevents.protocol.world.dimension.DimensionTypeRef;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientKeepAlive;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientPong;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientSelectKnownPacks;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientSettings;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerDisconnect;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerKeepAlive;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerPing;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerRegistryData;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChangeGameState;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerConfigurationStart;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisconnect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerJoinGame;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerAbilities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import io.github.mlekodev.sentinel.api.captcha.CaptchaGenerator;
import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.event.PlayerVerifiedEvent;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.captcha.CaptchaPolicy;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.limbo.BubblePort;
import io.github.mlekodev.sentinel.common.limbo.CaptchaStage;
import io.github.mlekodev.sentinel.common.limbo.CheckRunner;
import io.github.mlekodev.sentinel.common.limbo.ConfigurationFingerprint;
import io.github.mlekodev.sentinel.common.limbo.LimboContext;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.ClientPacket;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.Decision;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.Phase;
import io.github.mlekodev.sentinel.common.limbo.ReconfigurationBubble.ServerPacket;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.Nullable;

/**
 * One connection's trip through the limbo. Everything runs on the connection's event loop.
 *
 * <p>PacketEvents switches its own codec states on the configuration hand-off before Sentinel's
 * listener runs and ignores cancellation. Two consequences are handled here: its encoder is put
 * back to {@code CONFIGURATION} while the server is held in configuration, and every packet
 * Sentinel writes is sent silently so it never triggers those switches.
 */
final class LimboSession implements BubblePort<LimboPacket> {

    private static final ResourceLocation OVERWORLD = ResourceLocation.minecraft("overworld");
    private static final ResourceLocation DIMENSION_TYPE = ResourceLocation.minecraft("dimension_type");

    /** Sections in a vanilla overworld column (y -64 to 319). */
    private static final int OVERWORLD_SECTIONS = 24;

    private final SentinelPlugin plugin;
    private final User user;
    private final Channel channel;
    private final Duration timeout;
    private final ReconfigurationBubble<LimboPacket> bubble = new ReconfigurationBubble<>(this);
    private final ConfigurationFingerprint fingerprint = new ConfigurationFingerprint();

    private boolean done;
    private boolean inPlay;
    private boolean closing;
    /** Position of {@code minecraft:overworld} in the dimension registry the server sent; -1 until seen. */
    private int overworldId = -1;
    /** The spawn teleport takes the client out of the loading screen; its confirmation is expected first. */
    private int spawnTeleportId;

    private boolean spawnConfirmed;
    private long startedNanos;
    private RiskScore risk = RiskScore.NONE;
    private @Nullable CheckRunner checks;
    private @Nullable ScheduledFuture<?> deadline;
    private @Nullable ScheduledFuture<?> ticker;
    private @Nullable ScheduledFuture<?> serverGuard;
    private @Nullable CaptchaStage captcha;
    private @Nullable String locale;

    LimboSession(final SentinelPlugin plugin, final User user, final Duration timeout, final boolean bypass) {
        this.plugin = plugin;
        this.user = user;
        this.channel = (Channel) user.getChannel();
        this.timeout = timeout;
        this.done = bypass;
    }

    boolean done() {
        return this.done;
    }

    void onServerPacket(final PacketType.Configuration.Server type, final PacketSendEvent event) {
        if (type == PacketType.Configuration.Server.REGISTRY_DATA) {
            recordDimensions(event);
        }
        if (type == PacketType.Configuration.Server.SELECT_KNOWN_PACKS && this.bubble.phase() == Phase.CONFIGURING) {
            this.fingerprint.onKnownPacksRequested();
        }
        final ServerPacket kind = classify(type);
        if (kind == ServerPacket.FINISH_CONFIGURATION) {
            // PacketEvents already moved its encoder to PLAY, but the server stays in configuration
            // until it sees the acknowledgement we are about to hold back.
            this.user.setEncoderState(ConnectionState.CONFIGURATION);
        }
        final Phase phase = this.bubble.phase();
        final LimboPacket packet = switch (kind) {
            case KEEP_ALIVE -> new LimboPacket.KeepAlive(new WrapperConfigServerKeepAlive(event).getId());
            case PING -> new LimboPacket.Ping(new WrapperConfigServerPing(event).getId());
            case REPLAYABLE, FINISH_CONFIGURATION -> copy(event);
            case OTHER -> phase == Phase.IN_LIMBO || phase == Phase.RETURNING ? copy(event) : LimboPacket.Marker.NONE;
        };
        if (this.bubble.onServerPacket(kind, packet) == Decision.DROP) {
            event.setCancelled(true);
        }
    }

    void onClientPacket(final PacketReceiveEvent event) {
        final Phase before = this.bubble.phase();
        if (before == Phase.CONFIGURING) {
            observeConfiguration(event);
        }
        final Decision decision = this.bubble.onClientPacket(classify(event.getPacketType()), LimboPacket.Marker.NONE);
        switch (decision) {
            case DROP -> event.setCancelled(true);
            case LIMBO -> {
                event.setCancelled(true);
                handleLimboPacket(event);
            }
            case FORWARD -> {
                if (before != Phase.RELEASED && this.bubble.phase() == Phase.RELEASED) {
                    released();
                }
            }
        }
    }

    /** The channel closed; release everything without treating it as a detection. */
    void onClose() {
        this.closing = true;
        if (!this.done) {
            this.bubble.reject("disconnected");
        }
    }

    /** An internal error must end in a clean rejection, never in letting the connection through. */
    void fail(final RuntimeException error) {
        this.plugin.slf4j().warn("Limbo: internal error for {}, closing the connection", name(), error);
        try {
            this.bubble.reject("internal-error");
        } finally {
            this.channel.close();
        }
    }

    // ---- checks -------------------------------------------------------------------------------

    private void handleLimboPacket(final PacketReceiveEvent event) {
        final CheckRunner runner = this.checks;
        if (runner == null || this.bubble.phase() != Phase.IN_LIMBO) {
            return;
        }
        if (this.captcha != null) {
            this.captcha.onPacket(event);
            return;
        }
        if (!this.spawnConfirmed && event.getPacketType() == PacketType.Play.Client.TELEPORT_CONFIRM) {
            if (new WrapperPlayClientTeleportConfirm(event).getTeleportId() == this.spawnTeleportId) {
                this.spawnConfirmed = true;
                settle();
                return;
            }
        }
        runner.handle(event);
        settle();
    }

    private void tick() {
        try {
            final CheckRunner runner = this.checks;
            if (runner == null || this.bubble.phase() != Phase.IN_LIMBO) {
                return;
            }
            runner.tick();
            settle();
        } catch (final RuntimeException error) {
            fail(error);
        }
    }

    /** Completes the limbo once every check finished and the client has left the loading screen. */
    private void settle() {
        final CheckRunner runner = this.checks;
        if (this.captcha != null) {
            return;
        }
        if (runner == null || !runner.finished() || !this.spawnConfirmed || this.bubble.phase() != Phase.IN_LIMBO) {
            return;
        }
        stopTicking();
        final CheckRunner.Outcome outcome = runner.outcome();
        final ConfigurationFingerprint.Evaluation printed = evaluateFingerprint();
        this.risk = outcome.risk().combine(printed.risk());

        final List<String> reasons = new ArrayList<>();
        if (!outcome.reason().equals("passed")) {
            reasons.add(outcome.reason());
        }
        reasons.addAll(printed.reasons());
        final boolean passed = !this.risk.atLeast(this.plugin.sentinelConfig().limbo.rejectThreshold);
        final String reason = reasons.isEmpty() ? "passed" : String.join(",", reasons);
        if (passed && startCaptcha(reason)) {
            return;
        }
        this.bubble.complete(passed, reason);
    }

    private void expire() {
        if (this.done) {
            return;
        }
        if (this.bubble.phase() == Phase.IN_LIMBO) {
            stopTicking();
            final boolean inCaptcha = stopCaptcha();
            this.bubble.complete(false, inCaptcha ? "captcha-timeout" : "timeout");
        } else {
            this.bubble.reject("timeout");
        }
    }

    private void released() {
        cancelTimers();
        this.done = true;
        // The real join starts now; let PacketEvents read the server's play traffic again.
        this.user.setEncoderState(ConnectionState.PLAY);

        final UUID uniqueId = this.user.getUUID();
        final long millis =
                Duration.ofNanos(System.nanoTime() - this.startedNanos).toMillis();
        this.plugin.statistics().recordVerified();
        if (uniqueId != null) {
            this.plugin
                    .verified()
                    .markVerified(uniqueId, Duration.ofDays(this.plugin.sentinelConfig().limbo.rememberDays));
        }
        this.plugin.slf4j().info("Limbo: {} passed in {} ms (risk {})", name(), millis, this.risk.value());
        if (uniqueId != null && this.channel.remoteAddress() instanceof final InetSocketAddress remote) {
            this.plugin.events().post(new PlayerVerifiedEvent(uniqueId, name(), remote.getAddress(), this.risk));
        }
    }

    // ---- captcha ------------------------------------------------------------------------------

    /** Starts the captcha stage when the policy requires one; returns whether it started. */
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
        // Server language unless the operator opted into each player's own game language.
        final String language = this.plugin.messages().playerLanguage() && this.locale != null
                ? this.locale
                : this.plugin.messages().defaultLocale();
        final String passedReason = reason.equals("passed") ? "captcha-solved" : reason + ",captcha-solved";
        this.captcha = new CaptchaStage(
                this.plugin,
                this.user,
                this.channel,
                language,
                CaptchaPolicy.difficulty(config, this.risk.value(), attack),
                generators,
                new CaptchaStage.Listener() {
                    @Override
                    public void solved() {
                        LimboSession.this.captcha = null;
                        LimboSession.this.bubble.complete(true, passedReason);
                    }

                    @Override
                    public void failed(final String why) {
                        LimboSession.this.captcha = null;
                        LimboSession.this.bubble.complete(false, why);
                    }

                    @Override
                    public void error(final RuntimeException error) {
                        LimboSession.this.captcha = null;
                        fail(error);
                    }
                });
        this.captcha.start();
        return true;
    }

    /** Stops a running captcha stage; returns whether one was running. */
    private boolean stopCaptcha() {
        final CaptchaStage stage = this.captcha;
        if (stage == null) {
            return false;
        }
        this.captcha = null;
        stage.stop();
        return true;
    }

    // ---- BubblePort ---------------------------------------------------------------------------

    @Override
    public void toClient(final LimboPacket packet) {
        if (packet instanceof final LimboPacket.Raw raw) {
            this.user.sendPacketSilently(raw.buffer());
        } else if (packet instanceof final LimboPacket.Wrapped wrapped) {
            this.user.sendPacketSilently(wrapped.wrapper());
        } else {
            throw new IllegalArgumentException("cannot send " + packet);
        }
    }

    @Override
    public void toServer(final LimboPacket packet) {
        if (!(packet instanceof final LimboPacket.Wrapped wrapped)) {
            throw new IllegalArgumentException("cannot deliver " + packet);
        }
        this.user.receivePacketSilently(wrapped.wrapper());
    }

    @Override
    public LimboPacket replyTo(final LimboPacket serverPacket) {
        if (serverPacket instanceof final LimboPacket.KeepAlive keepAlive) {
            return new LimboPacket.Wrapped(new WrapperConfigClientKeepAlive(keepAlive.id()));
        }
        if (serverPacket instanceof final LimboPacket.Ping ping) {
            return new LimboPacket.Wrapped(new WrapperConfigClientPong(ping.id()));
        }
        throw new IllegalArgumentException("no reply for " + serverPacket);
    }

    @Override
    public LimboPacket startConfiguration() {
        return new LimboPacket.Wrapped(new WrapperPlayServerConfigurationStart());
    }

    @Override
    public void enterLimbo() {
        if (this.overworldId < 0) {
            throw new IllegalStateException("server sent no minecraft:dimension_type registry");
        }
        this.inPlay = true;
        this.startedNanos = System.nanoTime();
        this.plugin.statistics().inLimbo().incrementAndGet();

        final SplittableRandom random = new SplittableRandom();
        this.spawnTeleportId = random.nextInt(1, Integer.MAX_VALUE);
        this.user.sendPacketSilently(joinGame(random.nextInt(1, Integer.MAX_VALUE), this.overworldId));
        this.user.sendPacketSilently(new WrapperPlayServerPlayerPositionAndLook(
                0.5, 100.0, 0.5, random.nextFloat(-180f, 180f), 0f, (byte) 0, this.spawnTeleportId, false));
        sendTerrain();

        // The server stops its keep-alives once FinishConfiguration is sent and drops the connection 15 s later;
        // keep pushing that deadline back while the player is in the limbo.
        ServerTimeoutGuard.refresh(this.channel, this.plugin.slf4j());
        this.serverGuard = this.channel
                .eventLoop()
                .scheduleAtFixedRate(
                        () -> ServerTimeoutGuard.refresh(this.channel, this.plugin.slf4j()),
                        ServerTimeoutGuard.REFRESH_MILLIS,
                        ServerTimeoutGuard.REFRESH_MILLIS,
                        TimeUnit.MILLISECONDS);

        final SentinelConfig.Limbo config = this.plugin.sentinelConfig().limbo;
        final List<Check> available = this.plugin.checks().all().stream()
                .filter(check -> !config.disabledChecks.contains(check.id()))
                .toList();
        this.checks = new CheckRunner(
                available, config.checksPerConnection, new LimboContext(this.user, this.channel, random));
        this.checks.start();

        this.deadline = this.channel.eventLoop().schedule(this::expire, this.timeout.toMillis(), TimeUnit.MILLISECONDS);
        this.ticker = this.channel
                .eventLoop()
                .scheduleAtFixedRate(
                        this::tick, CheckRunner.TICK_MILLIS, CheckRunner.TICK_MILLIS, TimeUnit.MILLISECONDS);
    }

    @Override
    public void leaveLimbo() {
        exitPlay();
    }

    @Override
    public void reject(final String reason) {
        cancelTimers();
        final boolean wasInPlay = this.inPlay;
        exitPlay();
        this.done = true;
        if (this.closing) {
            return;
        }
        this.plugin.statistics().recordBlocked();
        this.plugin.slf4j().info("Limbo: {} rejected ({})", name(), reason);
        if (this.channel.remoteAddress() instanceof final InetSocketAddress remote && remote.getAddress() != null) {
            this.plugin.penalize(remote.getAddress());
        }

        final Component message =
                this.plugin.messages().render(this.plugin.messages().defaultLocale(), "disconnect.failed");
        if (wasInPlay) {
            this.user.sendPacketSilently(new WrapperPlayServerDisconnect(message));
        } else {
            this.user.sendPacketSilently(new WrapperConfigServerDisconnect(message));
        }
        this.channel.close();
    }

    @Override
    public void discard(final LimboPacket packet) {
        if (packet instanceof final LimboPacket.Raw raw) {
            raw.buffer().release();
        }
    }

    // ---- helpers ------------------------------------------------------------------------------

    /** Collects the passive configuration signals the client sends before the limbo starts. */
    private void observeConfiguration(final PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Configuration.Client.PLUGIN_MESSAGE) {
            final WrapperConfigClientPluginMessage message = new WrapperConfigClientPluginMessage(event);
            if ("minecraft:brand".equals(message.getChannelName())) {
                final String brand = ConfigurationFingerprint.decodeBrand(message.getData());
                if (brand != null) {
                    this.fingerprint.onBrand(brand);
                }
            }
        } else if (event.getPacketType() == PacketType.Configuration.Client.CLIENT_SETTINGS) {
            this.locale = new WrapperConfigClientSettings(event).getLocale();
        } else if (event.getPacketType() == PacketType.Configuration.Client.SELECT_KNOWN_PACKS) {
            this.fingerprint.onKnownPacks(new WrapperConfigClientSelectKnownPacks(event)
                    .getKnownPacks().stream()
                            .map(pack -> pack.getNamespace() + ':' + pack.getId())
                            .toList());
        }
    }

    private ConfigurationFingerprint.Evaluation evaluateFingerprint() {
        if (this.plugin.sentinelConfig().limbo.disabledChecks.contains(ConfigurationFingerprint.ID)) {
            return ConfigurationFingerprint.Evaluation.NONE;
        }
        return this.fingerprint.evaluate(this.user.getClientVersion().getProtocolVersion());
    }

    private void recordDimensions(final PacketSendEvent event) {
        final WrapperConfigServerRegistryData data = new WrapperConfigServerRegistryData(event);
        if (data.getRegistryKey() == null
                || !DIMENSION_TYPE.toString().equals(data.getRegistryKey().toString())) {
            return;
        }
        final List<WrapperConfigServerRegistryData.RegistryElement> elements = data.getElements();
        if (elements == null) {
            return;
        }
        for (int i = 0; i < elements.size(); i++) {
            if (OVERWORLD.toString().equals(elements.get(i).getId().toString())) {
                this.overworldId = i;
                return;
            }
        }
    }

    /**
     * Lets a vanilla client leave the "Loading terrain" screen: it waits for the START_LOADING_CHUNKS game event
     * and then for the chunk under the player. The player may fly so it never falls into the empty world.
     */
    private void sendTerrain() {
        this.user.sendPacketSilently(new WrapperPlayServerPlayerAbilities(true, true, true, false, 0.05f, 0.1f));
        this.user.sendPacketSilently(
                new WrapperPlayServerChangeGameState(WrapperPlayServerChangeGameState.Reason.START_LOADING_CHUNKS, 0f));
        final BaseChunk[] sections = new BaseChunk[OVERWORLD_SECTIONS];
        for (int i = 0; i < sections.length; i++) {
            final Chunk_v1_18 section = new Chunk_v1_18(this.user.getClientVersion());
            // Fresh palettes have no entries; the client reads entry 0 for every block and biome and crashes
            // ("Missing Palette entry for index 0"). Give both palettes one valid entry: air and biome id 0.
            section.getChunkData().set(0, 0, 0, 0);
            for (int x = 0; x < 4; x++) {
                for (int y = 0; y < 4; y++) {
                    for (int z = 0; z < 4; z++) {
                        section.getBiomeData().set(x, y, z, 0);
                    }
                }
            }
            sections[i] = section;
        }
        final Column column = new Column(0, 0, true, sections, new TileEntity[0], new NBTCompound());
        final LightData light = new LightData(
                true, new BitSet(), new BitSet(), new BitSet(), new BitSet(), 0, 0, new byte[0][], new byte[0][]);
        this.user.sendPacketSilently(new WrapperPlayServerChunkData(column, light));
    }

    private void exitPlay() {
        if (this.inPlay) {
            this.inPlay = false;
            this.plugin.statistics().inLimbo().decrementAndGet();
        }
    }

    private void stopTicking() {
        if (this.ticker != null) {
            this.ticker.cancel(false);
            this.ticker = null;
        }
    }

    private void cancelTimers() {
        stopTicking();
        if (this.serverGuard != null) {
            this.serverGuard.cancel(false);
            this.serverGuard = null;
        }
        stopCaptcha();
        if (this.deadline != null) {
            this.deadline.cancel(false);
            this.deadline = null;
        }
    }

    private String name() {
        final String name = this.user.getProfile().getName();
        return name != null ? name : String.valueOf(this.channel.remoteAddress());
    }

    /** Copies the whole encoded packet; outbound buffers start at index 0 with the packet id. */
    private static LimboPacket copy(final PacketSendEvent event) {
        final ByteBuf buffer = (ByteBuf) event.getByteBuf();
        return new LimboPacket.Raw(buffer.copy(0, buffer.writerIndex()));
    }

    private static WrapperPlayServerJoinGame joinGame(final int entityId, final int dimensionId) {
        return new WrapperPlayServerJoinGame(
                entityId,
                false,
                GameMode.ADVENTURE,
                GameMode.ADVENTURE,
                List.of(OVERWORLD.toString()),
                null,
                // Since 1.20.5 the dimension is sent as its index in the registry from configuration.
                new DimensionTypeRef.IdRef(dimensionId),
                Difficulty.PEACEFUL,
                OVERWORLD.toString(),
                0L,
                1,
                2,
                2,
                false,
                true,
                false,
                false,
                true,
                null,
                0,
                63,
                false);
    }

    private static ServerPacket classify(final PacketType.Configuration.Server type) {
        if (type == PacketType.Configuration.Server.REGISTRY_DATA
                || type == PacketType.Configuration.Server.UPDATE_TAGS
                || type == PacketType.Configuration.Server.UPDATE_ENABLED_FEATURES
                || type == PacketType.Configuration.Server.SELECT_KNOWN_PACKS) {
            return ServerPacket.REPLAYABLE;
        }
        if (type == PacketType.Configuration.Server.KEEP_ALIVE) {
            return ServerPacket.KEEP_ALIVE;
        }
        if (type == PacketType.Configuration.Server.PING) {
            return ServerPacket.PING;
        }
        if (type == PacketType.Configuration.Server.CONFIGURATION_END) {
            return ServerPacket.FINISH_CONFIGURATION;
        }
        return ServerPacket.OTHER;
    }

    private static ClientPacket classify(final PacketTypeCommon type) {
        if (type == PacketType.Configuration.Client.CONFIGURATION_END_ACK) {
            return ClientPacket.FINISH_ACK;
        }
        if (type == PacketType.Configuration.Client.SELECT_KNOWN_PACKS) {
            return ClientPacket.KNOWN_PACKS;
        }
        if (type == PacketType.Configuration.Client.KEEP_ALIVE || type == PacketType.Configuration.Client.PONG) {
            return ClientPacket.KEEP_ALIVE_OR_PONG;
        }
        if (type == PacketType.Play.Client.CONFIGURATION_ACK) {
            return ClientPacket.CONFIGURATION_ACK;
        }
        if (type instanceof PacketType.Play.Client) {
            return ClientPacket.PLAY;
        }
        return ClientPacket.OTHER;
    }
}
