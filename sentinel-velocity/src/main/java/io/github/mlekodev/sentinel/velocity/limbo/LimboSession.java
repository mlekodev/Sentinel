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
package io.github.mlekodev.sentinel.velocity.limbo;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.nbt.NBTCompound;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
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
import com.github.retrooper.packetevents.util.KnownPack;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientSelectKnownPacks;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientSettings;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerConfigurationEnd;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerDisconnect;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerRegistryData;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerSelectKnownPacks;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerUpdateEnabledFeatures;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChangeGameState;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerConfigurationStart;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisconnect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerJoinGame;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerKeepAlive;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerAbilities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import com.velocitypowered.api.event.Continuation;
import com.velocitypowered.api.proxy.Player;
import io.github.mlekodev.sentinel.api.captcha.CaptchaGenerator;
import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.event.BotDetectedEvent;
import io.github.mlekodev.sentinel.api.event.PlayerVerifiedEvent;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.captcha.CaptchaPolicy;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.limbo.CaptchaStage;
import io.github.mlekodev.sentinel.common.limbo.CheckRunner;
import io.github.mlekodev.sentinel.common.limbo.ConfigurationFingerprint;
import io.github.mlekodev.sentinel.common.limbo.LimboContext;
import io.github.mlekodev.sentinel.velocity.SentinelVelocity;
import io.netty.channel.Channel;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.Nullable;

/**
 * One player's trip through the limbo on the proxy, before Velocity connects them to a backend.
 *
 * <p>The client is already in the configuration state. Sentinel agrees on the vanilla data pack, sends the
 * registries as names, finishes configuration and runs the checks and captcha in a virtual world. On success it
 * sends the client back to configuration and resumes Velocity, which then connects the backend as usual. Every
 * client packet during the trip is cancelled inside PacketEvents' decoder, so Velocity never sees it. Everything
 * runs on the connection's event loop.
 *
 * <p>Clients on 1.20.2-1.20.4 get their registries as full data instead of names. Older clients have no configuration
 * phase: they enter the limbo straight from login, and since they cannot be handed back to Velocity afterwards, a
 * player who passes gets a one-time pass and is asked to join again.
 */
final class LimboSession {

    private enum Phase {
        KNOWN_PACKS,
        FINISHING,
        IN_LIMBO,
        RETURNING,
        DONE
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ResourceLocation OVERWORLD = ResourceLocation.minecraft("overworld");
    private static final int OVERWORLD_SECTIONS = 24;
    private static final long KEEP_ALIVE_MILLIS = 5_000;

    private final SentinelVelocity plugin;
    private final Player player;
    private final User user;
    private final Channel channel;
    private @Nullable Continuation continuation;
    private final Consumer<Player> block;
    private final ClientVersion version;
    private final List<WrapperConfigServerRegistryData> registryPackets;
    /** {@code null} before 1.20.5: those clients keep working without tags until the backend sends its own. */
    private final @Nullable ConfigurationTags tagsPacket;
    /** The dimension in the join packet; {@code null} when the data has no overworld. */
    private final @Nullable DimensionTypeRef dimension;
    /** Registry data inside the join packet, 1.16-1.20.1 only. */
    private final @Nullable NBTCompound joinCodec;
    /** Whether the client has a configuration phase (1.20.2+) to go through and return to. */
    private final boolean configurable;
    /** Whether the client agrees on known packs (1.20.5+). */
    private final boolean knownPacks;

    private final ConfigurationFingerprint fingerprint = new ConfigurationFingerprint();

    private Phase phase = Phase.KNOWN_PACKS;
    private long startedNanos;
    private int spawnTeleportId;
    private boolean spawnConfirmed;
    private boolean inLimboCounted;
    /** A {@link BotDetectedEvent} listener vouched for a failed player: skip the limbo and hand them over. */
    private boolean vouched;

    private RiskScore risk = RiskScore.NONE;
    private @Nullable String locale;
    private @Nullable CheckRunner checks;
    private @Nullable CaptchaStage captcha;
    private @Nullable ScheduledFuture<?> deadline;
    private @Nullable ScheduledFuture<?> ticker;
    private @Nullable ScheduledFuture<?> keepAlive;

    LimboSession(
            final SentinelVelocity plugin,
            final Player player,
            final User user,
            final LimboData data,
            final Consumer<Player> block) {
        // Built up front: if PacketEvents changed, the listener sees the failure before the player is held.
        this(
                plugin,
                player,
                user,
                block,
                data.registryPackets(),
                data.tagsPacket(),
                dimensionOf(data),
                null,
                true,
                true);
    }

    /** A client before 1.20.5. */
    LimboSession(
            final SentinelVelocity plugin,
            final Player player,
            final User user,
            final LegacyRegistries data,
            final boolean configurable,
            final Consumer<Player> block) {
        this(
                plugin,
                player,
                user,
                block,
                configurable ? List.of(new WrapperConfigServerRegistryData(data.codec())) : List.of(),
                null,
                data.dimension(),
                configurable ? null : data.codec(),
                configurable,
                false);
    }

    private LimboSession(
            final SentinelVelocity plugin,
            final Player player,
            final User user,
            final Consumer<Player> block,
            final List<WrapperConfigServerRegistryData> registryPackets,
            final @Nullable ConfigurationTags tagsPacket,
            final @Nullable DimensionTypeRef dimension,
            final @Nullable NBTCompound joinCodec,
            final boolean configurable,
            final boolean knownPacks) {
        this.block = block;
        this.registryPackets = registryPackets;
        this.tagsPacket = tagsPacket;
        this.dimension = dimension;
        this.joinCodec = joinCodec;
        this.configurable = configurable;
        this.knownPacks = knownPacks;
        this.plugin = plugin;
        this.player = player;
        this.user = user;
        this.channel = (Channel) user.getChannel();
        this.version = user.getClientVersion();
    }

    private static @Nullable DimensionTypeRef dimensionOf(final LimboData data) {
        // Since 1.20.5 the dimension is sent as its index in the registry from configuration.
        final int index = data.indexOf("minecraft:dimension_type", OVERWORLD.toString());
        return index < 0 ? null : new DimensionTypeRef.IdRef(index);
    }

    /** Attaches the paused login event; returns this session. */
    LimboSession begin(final Continuation paused) {
        this.continuation = paused;
        return this;
    }

    private void resume() {
        final Continuation paused = this.continuation;
        if (paused != null) {
            this.continuation = null;
            paused.resume();
        }
    }

    Channel channel() {
        return this.channel;
    }

    boolean done() {
        return this.phase == Phase.DONE;
    }

    /** Starts the trip; event loop. */
    void start() {
        if (!this.channel.isActive()) {
            // Another listener disconnected the player before the limbo began.
            onClose();
            return;
        }
        this.startedNanos = System.nanoTime();
        final String brand = this.player.getClientBrand();
        if (brand != null) {
            this.fingerprint.onBrand(brand);
        }
        final SentinelConfig.Limbo config = this.plugin.sentinelConfig().limbo;
        this.deadline = this.channel
                .eventLoop()
                .schedule(() -> fail("timeout"), Math.max(1, config.timeoutSeconds), TimeUnit.SECONDS);
        if (!this.configurable) {
            enterLimbo();
            return;
        }
        if (!this.knownPacks) {
            sendRegistries();
            return;
        }
        // Offer the core pack for every release that shares this protocol; the client answers with its own.
        final List<KnownPack> packs = new ArrayList<>();
        for (final String release : this.player.getProtocolVersion().getVersionsSupportedBy()) {
            packs.add(new KnownPack("minecraft", "core", release));
        }
        this.fingerprint.onKnownPacksRequested();
        this.user.sendPacketSilently(new WrapperConfigServerSelectKnownPacks(packs));
    }

    /** Handles a client packet; it is always cancelled. Event loop. */
    void onClientPacket(final PacketReceiveEvent event) {
        event.setCancelled(true);
        switch (this.phase) {
            case KNOWN_PACKS, FINISHING -> configurationPacket(event);
            case IN_LIMBO -> limboPacket(event);
            case RETURNING -> {
                if (event.getPacketType() == PacketType.Play.Client.CONFIGURATION_ACK) {
                    release();
                }
            }
            case DONE -> {}
        }
    }

    /** An internal error must end in a clean rejection, never in letting the player through. */
    void error(final RuntimeException error) {
        this.plugin.logger().warn("Limbo: internal error for {}, closing the connection", name(), error);
        fail("internal-error");
    }

    /** The channel closed; resume Velocity so it can clean up the player. */
    void onClose() {
        if (this.phase != Phase.DONE) {
            finish();
            this.block.accept(this.player);
            resume();
        }
    }

    // ---- configuration ------------------------------------------------------------------------

    private void configurationPacket(final PacketReceiveEvent event) {
        final var type = event.getPacketType();
        if (type == PacketType.Configuration.Client.PLUGIN_MESSAGE) {
            final WrapperConfigClientPluginMessage message = new WrapperConfigClientPluginMessage(event);
            if ("minecraft:brand".equals(message.getChannelName())) {
                final String brand = ConfigurationFingerprint.decodeBrand(message.getData());
                if (brand != null) {
                    this.fingerprint.onBrand(brand);
                }
            }
        } else if (type == PacketType.Configuration.Client.CLIENT_SETTINGS) {
            this.locale = new WrapperConfigClientSettings(event).getLocale();
        } else if (type == PacketType.Configuration.Client.SELECT_KNOWN_PACKS && this.phase == Phase.KNOWN_PACKS) {
            final List<KnownPack> answer = new WrapperConfigClientSelectKnownPacks(event).getKnownPacks();
            this.fingerprint.onKnownPacks(answer.stream()
                    .map(pack -> pack.getNamespace() + ':' + pack.getId())
                    .toList());
            final boolean core = answer.stream()
                    .anyMatch(pack -> pack.getNamespace().equals("minecraft")
                            && pack.getId().equals("core"));
            if (!core) {
                // Without the vanilla pack the registries would need their full data; a vanilla client always has it.
                fail(ConfigurationFingerprint.ID + ":empty-known-packs");
                return;
            }
            sendRegistries();
        } else if (type == PacketType.Configuration.Client.CONFIGURATION_END_ACK && this.phase == Phase.FINISHING) {
            enterLimbo();
        }
    }

    private void sendRegistries() {
        for (final var packet : this.registryPackets) {
            this.user.sendPacketSilently(packet);
        }
        if (this.tagsPacket != null) {
            this.user.sendPacketSilently(this.tagsPacket);
        }
        this.user.sendPacketSilently(
                new WrapperConfigServerUpdateEnabledFeatures(Set.of(ResourceLocation.minecraft("vanilla"))));
        this.phase = Phase.FINISHING;
        this.user.sendPacketSilently(new WrapperConfigServerConfigurationEnd());
    }

    // ---- limbo --------------------------------------------------------------------------------

    private void enterLimbo() {
        if (this.vouched) {
            // The client just entered PLAY; send it straight back to configuration and release it on the ack.
            this.user.setDecoderState(ConnectionState.PLAY);
            this.user.setEncoderState(ConnectionState.PLAY);
            returnToConfiguration();
            return;
        }
        final DimensionTypeRef overworld = this.dimension;
        if (overworld == null) {
            fail("no-overworld-dimension");
            return;
        }
        this.phase = Phase.IN_LIMBO;
        this.user.setDecoderState(ConnectionState.PLAY);
        this.user.setEncoderState(ConnectionState.PLAY);
        this.inLimboCounted = true;
        this.plugin.statistics().inLimbo().incrementAndGet();

        final SplittableRandom random = new SplittableRandom(RANDOM.nextLong());
        this.spawnTeleportId = random.nextInt(1, Integer.MAX_VALUE);
        this.user.sendPacketSilently(joinGame(random.nextInt(1, Integer.MAX_VALUE), overworld, this.joinCodec));
        this.user.sendPacketSilently(new WrapperPlayServerPlayerPositionAndLook(
                0.5, 100.0, 0.5, random.nextFloat(-180f, 180f), 0f, (byte) 0, this.spawnTeleportId, false));
        // Clients before 1.9 leave the loading screen on the position packet and confirm nothing.
        this.spawnConfirmed = this.version.isOlderThan(ClientVersion.V_1_9);
        sendTerrain();
        this.keepAlive = this.channel
                .eventLoop()
                .scheduleAtFixedRate(
                        () -> this.user.sendPacketSilently(new WrapperPlayServerKeepAlive(RANDOM.nextLong())),
                        KEEP_ALIVE_MILLIS,
                        KEEP_ALIVE_MILLIS,
                        TimeUnit.MILLISECONDS);

        final SentinelConfig.Limbo config = this.plugin.sentinelConfig().limbo;
        final List<Check> available = this.plugin.checks().all().stream()
                .filter(check -> !config.disabledChecks.contains(check.id()))
                .toList();
        this.checks = new CheckRunner(
                available, config.checksPerConnection, new LimboContext(this.user, this.channel, random));
        this.checks.start();
        this.ticker = this.channel
                .eventLoop()
                .scheduleAtFixedRate(
                        this::tick, CheckRunner.TICK_MILLIS, CheckRunner.TICK_MILLIS, TimeUnit.MILLISECONDS);
    }

    private void limboPacket(final PacketReceiveEvent event) {
        if (this.captcha != null) {
            this.captcha.onPacket(event);
            return;
        }
        final CheckRunner runner = this.checks;
        if (runner == null) {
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
            if (runner != null && this.phase == Phase.IN_LIMBO && this.captcha == null) {
                runner.tick();
                settle();
            }
        } catch (final RuntimeException error) {
            this.plugin.logger().warn("Limbo: internal error for {}", name(), error);
            fail("internal-error");
        }
    }

    private void settle() {
        final CheckRunner runner = this.checks;
        if (this.captcha != null
                || runner == null
                || !runner.finished()
                || !this.spawnConfirmed
                || this.phase != Phase.IN_LIMBO) {
            return;
        }
        cancel(this.ticker);
        final CheckRunner.Outcome outcome = runner.outcome();
        final ConfigurationFingerprint.Evaluation printed =
                this.plugin.sentinelConfig().limbo.disabledChecks.contains(ConfigurationFingerprint.ID)
                        ? ConfigurationFingerprint.Evaluation.NONE
                        : this.fingerprint.evaluate(this.version.getProtocolVersion());
        this.risk = outcome.risk().combine(printed.risk());
        final List<String> reasons = new ArrayList<>();
        if (!outcome.reason().equals("passed")) {
            reasons.add(outcome.reason());
        }
        reasons.addAll(printed.reasons());
        final String reason = reasons.isEmpty() ? "passed" : String.join(",", reasons);
        if (this.risk.atLeast(this.plugin.sentinelConfig().limbo.rejectThreshold)) {
            fail(reason);
            return;
        }
        if (!startCaptcha()) {
            returnToConfiguration();
        }
    }

    private boolean startCaptcha() {
        final SentinelConfig.Captcha config = this.plugin.sentinelConfig().captcha;
        final boolean attack = this.plugin.attack().active();
        if (!CaptchaPolicy.required(config, this.risk.value(), attack)) {
            return false;
        }
        final List<CaptchaGenerator> generators = CaptchaStage.available(this.plugin);
        if (generators.isEmpty()) {
            this.plugin.logger().warn("Limbo: captcha required for {} but no captcha family is enabled", name());
            return false;
        }
        cancel(this.deadline);
        this.deadline = this.channel
                .eventLoop()
                .schedule(() -> fail("captcha-timeout"), Math.max(10, config.timeoutSeconds), TimeUnit.SECONDS);
        final String language = this.plugin.messages().playerLanguage() && this.locale != null
                ? this.locale
                : this.plugin.messages().defaultLocale();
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
                        returnToConfiguration();
                    }

                    @Override
                    public void failed(final String why) {
                        LimboSession.this.captcha = null;
                        fail(why);
                    }

                    @Override
                    public void error(final RuntimeException error) {
                        LimboSession.this.captcha = null;
                        LimboSession.this.plugin.logger().warn("Limbo: captcha error for {}", name(), error);
                        fail("internal-error");
                    }
                });
        this.captcha.start();
        return true;
    }

    // ---- outcome ------------------------------------------------------------------------------

    private void returnToConfiguration() {
        if (!this.configurable) {
            askToRejoin();
            return;
        }
        this.phase = Phase.RETURNING;
        cancel(this.ticker);
        this.user.sendPacketSilently(new WrapperPlayServerConfigurationStart());
    }

    /** The client acknowledged the switch back to configuration: hand it to Velocity. */
    private void release() {
        this.user.setDecoderState(ConnectionState.CONFIGURATION);
        this.user.setEncoderState(ConnectionState.CONFIGURATION);
        finish();
        recordPassed();
        resume();
    }

    /** A client without a configuration phase cannot be handed to Velocity: its next join goes straight in. */
    private void askToRejoin() {
        finish();
        this.plugin.verified().grantPass(this.player.getUniqueId());
        recordPassed();
        this.user.sendPacketSilently(new WrapperPlayServerDisconnect(
                this.plugin.messages().render(this.plugin.messages().defaultLocale(), "disconnect.verified")));
        this.block.accept(this.player);
        this.channel.close();
        resume();
    }

    private void recordPassed() {
        final long millis =
                Duration.ofNanos(System.nanoTime() - this.startedNanos).toMillis();
        this.plugin.statistics().recordVerified();
        this.plugin
                .verified()
                .markVerified(
                        this.player.getUniqueId(), Duration.ofDays(this.plugin.sentinelConfig().limbo.rememberDays));
        this.plugin.logger().info("Limbo: {} passed in {} ms (risk {})", name(), millis, this.risk.value());
        this.plugin.stampVerified(this.player);
        this.plugin
                .events()
                .post(new PlayerVerifiedEvent(
                        this.player.getUniqueId(),
                        name(),
                        this.player.getRemoteAddress().getAddress(),
                        this.risk));
    }

    private void fail(final String reason) {
        if (this.phase == Phase.DONE) {
            return;
        }
        final Phase failedIn = this.phase;
        final boolean inPlay = failedIn == Phase.IN_LIMBO || failedIn == Phase.RETURNING;
        finish();
        final BotDetectedEvent detected = this.plugin
                .events()
                .post(new BotDetectedEvent(
                        this.player.getUniqueId(),
                        name(),
                        this.player.getRemoteAddress().getAddress(),
                        reason.startsWith("captcha") ? BotDetectedEvent.Stage.CAPTCHA : BotDetectedEvent.Stage.LIMBO,
                        reason,
                        RiskScore.CERTAIN));
        if (detected.isCancelled()) {
            vouch(failedIn);
            return;
        }
        this.plugin.statistics().recordBlocked();
        this.plugin.logger().info("Limbo: {} rejected ({})", name(), reason);
        this.plugin.penalize(this.player.getRemoteAddress().getAddress());
        final Component message =
                this.plugin.messages().render(this.plugin.messages().defaultLocale(), "disconnect.failed");
        if (inPlay) {
            this.user.sendPacketSilently(new WrapperPlayServerDisconnect(message));
        } else {
            this.user.sendPacketSilently(new WrapperConfigServerDisconnect(message));
        }
        this.block.accept(this.player);
        this.channel.close();
        resume();
    }

    /**
     * A listener vouched for a player the limbo rejected. Velocity may only carry on once the client is back in
     * configuration, so a client that is in (or entering) PLAY goes through the normal return path first.
     */
    private void vouch(final Phase failedIn) {
        this.vouched = true;
        switch (failedIn) {
            case KNOWN_PACKS -> resume();
            case FINISHING -> this.phase = Phase.FINISHING;
            case IN_LIMBO -> returnToConfiguration();
            case RETURNING -> this.phase = Phase.RETURNING;
            case DONE -> {}
        }
        if (this.phase != Phase.DONE) {
            this.deadline = this.channel
                    .eventLoop()
                    .schedule(
                            () -> {
                                this.channel.close();
                            },
                            10,
                            TimeUnit.SECONDS);
        }
    }

    private void finish() {
        this.phase = Phase.DONE;
        cancel(this.deadline);
        cancel(this.ticker);
        cancel(this.keepAlive);
        if (this.captcha != null) {
            this.captcha.stop();
            this.captcha = null;
        }
        if (this.inLimboCounted) {
            this.inLimboCounted = false;
            this.plugin.statistics().inLimbo().decrementAndGet();
        }
    }

    // ---- helpers ------------------------------------------------------------------------------

    private String name() {
        return this.player.getUsername();
    }

    private static void cancel(final @Nullable ScheduledFuture<?> task) {
        if (task != null) {
            task.cancel(false);
        }
    }

    /** Lets a vanilla client leave the "Loading terrain" screen; it may fly so it never falls. */
    private void sendTerrain() {
        this.user.sendPacketSilently(new WrapperPlayServerPlayerAbilities(true, true, true, false, 0.05f, 0.1f));
        if (this.version.isOlderThan(ClientVersion.V_1_18)) {
            // These clients leave the loading screen on the position packet and need no chunk.
            return;
        }
        if (this.version.isNewerThanOrEquals(ClientVersion.V_1_20_3)) {
            this.user.sendPacketSilently(new WrapperPlayServerChangeGameState(
                    WrapperPlayServerChangeGameState.Reason.START_LOADING_CHUNKS, 0f));
        }
        final BaseChunk[] sections = new BaseChunk[OVERWORLD_SECTIONS];
        for (int i = 0; i < sections.length; i++) {
            final Chunk_v1_18 section = new Chunk_v1_18(this.version);
            // Both palettes need one valid entry (air, biome 0) or the client crashes on index 0.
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

    private static WrapperPlayServerJoinGame joinGame(
            final int entityId, final DimensionTypeRef dimension, final @Nullable NBTCompound codec) {
        return new WrapperPlayServerJoinGame(
                entityId,
                false,
                GameMode.ADVENTURE,
                GameMode.ADVENTURE,
                List.of(OVERWORLD.toString()),
                codec,
                dimension,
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
}
