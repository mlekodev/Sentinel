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
package io.github.mlekodev.sentinel.velocity;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.PluginContainer;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import io.github.mlekodev.sentinel.api.SentinelProvider;
import io.github.mlekodev.sentinel.common.SentinelImpl;
import io.github.mlekodev.sentinel.common.ban.BanList;
import io.github.mlekodev.sentinel.common.captcha.CaptchaSeed;
import io.github.mlekodev.sentinel.common.captcha.CountingCaptcha;
import io.github.mlekodev.sentinel.common.captcha.GlyphsCaptcha;
import io.github.mlekodev.sentinel.common.captcha.RotationCaptcha;
import io.github.mlekodev.sentinel.common.captcha.TemporalCaptcha;
import io.github.mlekodev.sentinel.common.config.ConfigLoader;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.event.SimpleEventBus;
import io.github.mlekodev.sentinel.common.i18n.LanguageFiles;
import io.github.mlekodev.sentinel.common.i18n.Translator;
import io.github.mlekodev.sentinel.common.limbo.LimboHost;
import io.github.mlekodev.sentinel.common.limbo.check.ChunkBatchCheck;
import io.github.mlekodev.sentinel.common.limbo.check.RotationContinuityCheck;
import io.github.mlekodev.sentinel.common.limbo.check.TeleportEchoCheck;
import io.github.mlekodev.sentinel.common.limiter.FailurePenalty;
import io.github.mlekodev.sentinel.common.limiter.Throttle;
import io.github.mlekodev.sentinel.common.netty.ConnectionLimiter;
import io.github.mlekodev.sentinel.common.network.AsnClassifier;
import io.github.mlekodev.sentinel.common.network.NetworkService;
import io.github.mlekodev.sentinel.common.registry.Registries;
import io.github.mlekodev.sentinel.common.state.AttackState;
import io.github.mlekodev.sentinel.common.state.InMemoryVerifiedStore;
import io.github.mlekodev.sentinel.common.state.VerifiedStore;
import io.github.mlekodev.sentinel.common.stats.Statistics;
import io.github.mlekodev.sentinel.velocity.command.SentinelCommand;
import io.github.mlekodev.sentinel.velocity.limbo.LimboListener;
import io.github.mlekodev.sentinel.velocity.listener.AttackMonitor;
import io.github.mlekodev.sentinel.velocity.listener.DetectionListener;
import io.github.mlekodev.sentinel.velocity.listener.NetworkListener;
import io.github.mlekodev.sentinel.velocity.listener.UpdateNotifier;
import io.github.mlekodev.sentinel.velocity.message.Messages;
import io.github.mlekodev.sentinel.velocity.netty.ChannelHook;
import io.github.retrooper.packetevents.velocity.factory.VelocityPacketEventsBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** Velocity entry point: wires configuration, translations, state, listeners and commands. */
public final class SentinelVelocity implements LimboHost {

    private final ProxyServer proxy;
    private final PluginContainer container;
    private final Logger logger;
    private final Path dataDirectory;

    private final AttackState attack = new AttackState();
    private final VerifiedStore verified = new InMemoryVerifiedStore(Clock.systemUTC());
    private final Statistics statistics = Statistics.system();
    private final Throttle throttle = Throttle.system();
    private final FailurePenalty penalty = FailurePenalty.system(this.throttle);
    private final SimpleEventBus events;
    private final BanList bans;
    /** Lower-case names allowed to skip the limbo once; the proxy cannot resolve offline players to UUIDs. */
    /** Name-based passes and when they expire (nanoTime); unused ones lapse after 10 minutes like UUID passes. */
    private final java.util.Map<String, Long> namePasses = new java.util.concurrent.ConcurrentHashMap<>();

    private volatile SentinelConfig config = new SentinelConfig();
    private @Nullable Messages messages;
    private @Nullable SentinelImpl api;
    private @Nullable NetworkService network;
    private @Nullable CaptchaSeed captchaSeed;
    private @Nullable AttackMonitor attackMonitor;
    private @Nullable UpdateNotifier updates;
    private @Nullable ChannelHook channelHook;

    @Inject
    public SentinelVelocity(
            final ProxyServer proxy,
            final PluginContainer container,
            final Logger logger,
            @DataDirectory final Path dataDirectory) {
        this.proxy = proxy;
        this.container = container;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
        this.bans = new BanList(dataDirectory.resolve("bans.tsv"), Clock.systemUTC());
        this.events = new SimpleEventBus((event, error) -> logger.warn(
                "A listener failed while handling {}", event.getClass().getSimpleName(), error));
    }

    @Subscribe
    public void onInitialize(final ProxyInitializeEvent event) {
        // PacketEvents is bundled (relocated) inside Sentinel, so Sentinel starts it itself.
        PacketEvents.setAPI(VelocityPacketEventsBuilder.build(
                this.proxy,
                this.container,
                this.logger,
                this.dataDirectory,
                new PacketEventsSettings().checkForUpdates(false)));
        PacketEvents.getAPI().load();
        PacketEvents.getAPI().init();
        this.logger.info("Sentinel: bundled PacketEvents ready");
        try {
            this.config = ConfigLoader.load(this.dataDirectory.resolve("config.yml"));
            this.messages = new Messages(
                    this.proxy, loadTranslator(), this.config.defaultLanguage, this.config.usePlayerLanguage);
            this.bans.load();
            this.network = new NetworkService(this.dataDirectory.resolve("data"), AsnClassifier.bundled(), this.logger);
        } catch (final IOException exception) {
            throw new IllegalStateException("Could not start Sentinel", exception);
        }

        this.api = new SentinelImpl(this.attack, this.verified, this.events);
        SentinelProvider.register(this.api);
        this.api.checks().register(new TeleportEchoCheck());
        this.api.checks().register(new ChunkBatchCheck());
        this.api.checks().register(new RotationContinuityCheck());
        this.api.captchas().register(new GlyphsCaptcha());
        this.api.captchas().register(new TemporalCaptcha());
        this.api.captchas().register(new CountingCaptcha());
        this.api.captchas().register(new RotationCaptcha());
        this.captchaSeed = CaptchaSeed.everyMinutes(Math.max(1, this.config.captcha.seedRotationMinutes));
        this.network.configure(this.config.network);
        this.api.network(this.network);

        // Velocity's frame splitter is "frame-decoder"; compression is added later, behind the limiter.
        final ConnectionLimiter limiter = new ConnectionLimiter(
                () -> this.config.packetLimiter, this.throttle, this.statistics, this.logger, "frame-decoder");
        this.channelHook = new ChannelHook(this.proxy, this.logger);
        this.channelHook.install(limiter::install);

        this.proxy.getEventManager().register(this, new NetworkListener(this));
        this.proxy.getEventManager().register(this, new DetectionListener(this, this.bans));
        final LimboListener limbo = new LimboListener(this);
        PacketEvents.getAPI().getEventManager().registerListener(limbo);
        this.proxy.getEventManager().register(this, limbo);
        this.attackMonitor = new AttackMonitor(this);
        this.proxy.getEventManager().register(this, this.attackMonitor);
        this.attackMonitor.start();
        this.updates = new UpdateNotifier(this);
        this.proxy.getEventManager().register(this, this.updates);
        this.updates.configure(this.config.updates);

        final CommandMeta meta = this.proxy
                .getCommandManager()
                .metaBuilder("sentinel")
                .aliases("antibot")
                .plugin(this)
                .build();
        this.proxy.getCommandManager().register(meta, SentinelCommand.create(this));
        if (this.proxy.getPluginManager().getPlugin("luckperms").isEmpty()) {
            // Velocity has no operators: without a permission plugin only the console may use /sentinel or get alerts.
            this.logger.info("No permission plugin found: only the console can use /sentinel and see alerts."
                    + " Install LuckPerms and grant sentinel.command, sentinel.alerts and sentinel.updates to staff.");
        }
    }

    @Subscribe
    public void onShutdown(final ProxyShutdownEvent event) {
        if (PacketEvents.getAPI() != null) {
            PacketEvents.getAPI().terminate();
        }
        if (this.channelHook != null) {
            this.channelHook.uninstall();
        }
        if (this.attackMonitor != null) {
            this.attackMonitor.stop();
        }
        if (this.updates != null) {
            this.updates.shutdown();
        }
        if (this.network != null) {
            this.network.shutdown();
        }
        if (this.api != null) {
            SentinelProvider.unregister(this.api);
        }
    }

    /** Reloads {@code config.yml} and all languages. */
    public void reload() throws IOException {
        final SentinelConfig newConfig = ConfigLoader.load(this.dataDirectory.resolve("config.yml"));
        messages().update(loadTranslator(), newConfig.defaultLanguage, newConfig.usePlayerLanguage);
        network().configure(newConfig.network);
        if (this.updates != null) {
            this.updates.configure(newConfig.updates);
        }
        this.config = newConfig;
    }

    private Translator loadTranslator() throws IOException {
        return LanguageFiles.load(this.dataDirectory.resolve("lang"), this.logger);
    }

    public ProxyServer proxy() {
        return this.proxy;
    }

    public Logger logger() {
        return this.logger;
    }

    /** The version from {@code velocity-plugin.json}. */
    public String version() {
        return this.proxy
                .getPluginManager()
                .ensurePluginContainer(this)
                .getDescription()
                .getVersion()
                .orElse("unknown");
    }

    @Override
    public net.kyori.adventure.text.Component render(
            final String locale,
            final String key,
            final net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... placeholders) {
        return messages().render(locale, key, placeholders);
    }

    /** Limbo checks, built-in and registered by other plugins. */
    public Registries.Checks checks() {
        if (this.api == null) {
            throw new IllegalStateException("Sentinel is not initialised");
        }
        return this.api.checks();
    }

    @Override
    public Registries.Captchas captchas() {
        if (this.api == null) {
            throw new IllegalStateException("Sentinel is not initialised");
        }
        return this.api.captchas();
    }

    @Override
    public SentinelConfig sentinelConfig() {
        return this.config;
    }

    public Messages messages() {
        if (this.messages == null) {
            throw new IllegalStateException("Sentinel is not initialised");
        }
        return this.messages;
    }

    public NetworkService network() {
        if (this.network == null) {
            throw new IllegalStateException("Sentinel is not initialised");
        }
        return this.network;
    }

    public AttackState attack() {
        return this.attack;
    }

    public VerifiedStore verified() {
        return this.verified;
    }

    /** Refuses an address for a growing time after each failed limbo. */
    public void penalize(final java.net.InetAddress address) {
        final SentinelConfig.Limbo limbo = this.config.limbo;
        this.penalty.fail(
                address,
                java.time.Duration.ofSeconds(Math.max(0, limbo.failurePenaltySeconds)),
                java.time.Duration.ofSeconds(Math.max(1, limbo.failurePenaltyMaxSeconds)));
    }

    public Statistics statistics() {
        return this.statistics;
    }

    /** Adds the signed "verified by the proxy" proof to {@code player}'s profile, when a shared secret is set. */
    public void stampVerified(final com.velocitypowered.api.proxy.Player player) {
        final String secret = this.config.proxy.sharedSecret;
        if (secret.isBlank()) {
            return;
        }
        final java.util.List<com.velocitypowered.api.util.GameProfile.Property> properties =
                new java.util.ArrayList<>(player.getGameProfileProperties());
        properties.removeIf(property ->
                property.getName().equals(io.github.mlekodev.sentinel.common.proxy.ProxyVerification.PROPERTY));
        properties.add(new com.velocitypowered.api.util.GameProfile.Property(
                io.github.mlekodev.sentinel.common.proxy.ProxyVerification.PROPERTY,
                io.github.mlekodev.sentinel.common.proxy.ProxyVerification.issue(
                        secret, player.getUniqueId(), System.currentTimeMillis()),
                ""));
        player.setGameProfileProperties(properties);
    }

    /** Accounts and addresses banned on this proxy. */
    public BanList bans() {
        return this.bans;
    }

    /** Lets {@code name} skip the limbo on their next join only. */
    public void grantPass(final String name) {
        final long now = System.nanoTime();
        this.namePasses.values().removeIf(expiry -> now - expiry >= 0);
        this.namePasses.put(
                name.toLowerCase(Locale.ROOT),
                now + java.time.Duration.ofMinutes(10).toNanos());
    }

    /** Uses up a pass granted with {@link #grantPass}; returns whether there was one. */
    public boolean consumePass(final String name) {
        final Long expiry = this.namePasses.remove(name.toLowerCase(Locale.ROOT));
        return expiry != null && System.nanoTime() - expiry < 0;
    }

    public SimpleEventBus events() {
        return this.events;
    }

    @Override
    public CaptchaSeed captchaSeed() {
        if (this.captchaSeed == null) {
            throw new IllegalStateException("Sentinel is not initialised");
        }
        return this.captchaSeed;
    }
}
