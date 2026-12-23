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
package io.github.mlekodev.sentinel.spigot;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;
import io.github.mlekodev.sentinel.api.SentinelProvider;
import io.github.mlekodev.sentinel.common.SentinelImpl;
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
import io.github.mlekodev.sentinel.common.network.AsnClassifier;
import io.github.mlekodev.sentinel.common.network.NetworkService;
import io.github.mlekodev.sentinel.common.registry.Registries;
import io.github.mlekodev.sentinel.common.state.AttackState;
import io.github.mlekodev.sentinel.common.state.InMemoryVerifiedStore;
import io.github.mlekodev.sentinel.common.state.VerifiedStore;
import io.github.mlekodev.sentinel.common.stats.Statistics;
import io.github.mlekodev.sentinel.spigot.command.SentinelCommand;
import io.github.mlekodev.sentinel.spigot.limbo.LegacyLimbo;
import io.github.mlekodev.sentinel.spigot.limbo.LimboListener;
import io.github.mlekodev.sentinel.spigot.listener.AttackMonitor;
import io.github.mlekodev.sentinel.spigot.listener.DetectionListener;
import io.github.mlekodev.sentinel.spigot.listener.NetworkListener;
import io.github.mlekodev.sentinel.spigot.message.Messages;
import io.github.mlekodev.sentinel.spigot.netty.PacketLimiterInjector;
import io.github.mlekodev.sentinel.spigot.platform.JulLogger;
import io.github.mlekodev.sentinel.spigot.update.UpdateService;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Plugin entry point for Bukkit, Spigot and Paper 1.8.8+: wires configuration, translations, state and commands. */
public final class SentinelPlugin extends JavaPlugin implements LimboHost {

    private final AttackState attack = new AttackState();
    private final VerifiedStore verified = new InMemoryVerifiedStore(Clock.systemUTC());
    private final Statistics statistics = Statistics.system();
    private final Throttle throttle = Throttle.system();
    private final FailurePenalty penalty = FailurePenalty.system(this.throttle);
    private final SimpleEventBus events = new SimpleEventBus((event, error) ->
            slf4j().warn("A listener failed while handling {}", event.getClass().getSimpleName(), error));

    private volatile SentinelConfig config = new SentinelConfig();
    private org.slf4j.@org.jspecify.annotations.Nullable Logger logger;
    private BukkitAudiences audiences;
    private PacketListenerCommon limiterListener;
    private Messages messages;
    private SentinelImpl api;
    private PacketLimiterInjector limiter;
    private NetworkService network;
    private PacketListenerCommon limboListener;
    private CaptchaSeed captchaSeed;
    private DetectionListener detection;
    private AttackMonitor attackMonitor;
    private UpdateService updates;
    /** IPv6 bans by /64; Bukkit's own IP ban list only holds single addresses. */
    private io.github.mlekodev.sentinel.common.ban.BanList prefixBans;

    @Override
    public void onLoad() {
        // PacketEvents is bundled (relocated) inside Sentinel, so Sentinel starts it itself.
        PacketEvents.setAPI(SpigotPacketEventsBuilder.build(
                this,
                new PacketEventsSettings()
                        .checkForUpdates(false)
                        .customResourceProvider(new PackedMappings(() -> getResource("mappings.xz")))));
        PacketEvents.getAPI().load();
    }

    @Override
    public void onEnable() {
        PacketEvents.getAPI().init();
        this.audiences = BukkitAudiences.create(this);
        try {
            this.config = ConfigLoader.load(dataPath().resolve("config.yml"));
            this.messages = new Messages(
                    this.audiences, loadTranslator(), this.config.defaultLanguage, this.config.usePlayerLanguage);
        } catch (final IOException exception) {
            throw new IllegalStateException("Could not load Sentinel configuration", exception);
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

        this.limiter =
                new PacketLimiterInjector(() -> this.config.packetLimiter, this.throttle, this.statistics, slf4j());
        this.limiterListener = PacketEvents.getAPI()
                .getEventManager()
                .registerListener(this.limiter, com.github.retrooper.packetevents.event.PacketListenerPriority.LOWEST);

        try {
            this.network = new NetworkService(dataPath().resolve("data"), AsnClassifier.bundled(), slf4j());
        } catch (final IOException exception) {
            throw new IllegalStateException("Could not load the bundled ASN list", exception);
        }
        this.network.configure(this.config.network);
        this.api.network(this.network);
        getServer().getPluginManager().registerEvents(new NetworkListener(this), this);
        getServer()
                .getPluginManager()
                .registerEvents(new io.github.mlekodev.sentinel.spigot.listener.ProxyTrustListener(this), this);
        // Servers before 1.20.2 have no configuration phase; their players go through the legacy limbo instead.
        final LegacyLimbo legacy = LegacyLimbo.applies() ? new LegacyLimbo(this) : null;
        if (legacy != null) {
            getServer().getPluginManager().registerEvents(legacy, this);
            slf4j().info("Limbo: this server has no configuration phase; verified players are asked to join again");
        }
        this.prefixBans = new io.github.mlekodev.sentinel.common.ban.BanList(
                dataPath().resolve("ipv6-bans.tsv"), Clock.systemUTC());
        try {
            this.prefixBans.load();
        } catch (final IOException exception) {
            slf4j().warn("Could not read ipv6-bans.tsv; starting with no IPv6 bans", exception);
        }
        this.detection = new DetectionListener(this);
        this.detection.start();
        this.attackMonitor = new AttackMonitor(this);
        this.attackMonitor.start();
        this.updates = new UpdateService(this);
        getServer().getPluginManager().registerEvents(this.updates, this);
        this.updates.configure(this.config.updates);

        this.limboListener = PacketEvents.getAPI().getEventManager().registerListener(new LimboListener(this, legacy));

        final PluginCommand command = getCommand("sentinel");
        if (command != null) {
            final SentinelCommand executor = new SentinelCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        if (PacketEvents.getAPI() != null) {
            PacketEvents.getAPI().terminate();
        }
        if (this.detection != null) {
            this.detection.stop();
        }
        if (this.attackMonitor != null) {
            this.attackMonitor.stop();
        }
        if (this.limboListener != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(this.limboListener);
        }
        if (this.network != null) {
            this.network.shutdown();
        }
        if (this.updates != null) {
            this.updates.shutdown();
        }
        if (this.limiterListener != null && PacketEvents.getAPI() != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(this.limiterListener);
        }
        if (this.audiences != null) {
            this.audiences.close();
        }
        if (this.api != null) {
            SentinelProvider.unregister(this.api);
        }
    }

    /** Reloads {@code config.yml} and all languages. */
    public void reload() throws IOException {
        final SentinelConfig newConfig = ConfigLoader.load(dataPath().resolve("config.yml"));
        this.messages.update(loadTranslator(), newConfig.defaultLanguage, newConfig.usePlayerLanguage);
        this.network.configure(newConfig.network);
        this.updates.configure(newConfig.updates);
        this.config = newConfig;
    }

    private Translator loadTranslator() throws IOException {
        return LanguageFiles.load(dataPath().resolve("lang"), slf4j());
    }

    /** Sentinel's SLF4J logger, writing to the plugin's own logger on every server (Spigot has no SLF4J). */
    public org.slf4j.Logger slf4j() {
        org.slf4j.Logger current = this.logger;
        if (current == null) {
            current = new JulLogger(getLogger());
            this.logger = current;
        }
        return current;
    }

    /** {@code getDataPath()} only exists on newer Paper; this works everywhere. */
    private Path dataPath() {
        return getDataFolder().toPath();
    }

    @Override
    public net.kyori.adventure.text.Component render(
            final String locale,
            final String key,
            final net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... placeholders) {
        return this.messages.render(locale, key, placeholders);
    }

    @Override
    public SentinelConfig sentinelConfig() {
        return this.config;
    }

    public Messages messages() {
        return this.messages;
    }

    public AttackState attack() {
        return this.attack;
    }

    public VerifiedStore verified() {
        return this.verified;
    }

    /** Limbo checks, built-in and registered by other plugins. */
    public Registries.Checks checks() {
        return this.api.checks();
    }

    @Override
    public Registries.Captchas captchas() {
        return this.api.captchas();
    }

    /** The rotating secret seed behind every captcha style. */
    @Override
    public CaptchaSeed captchaSeed() {
        return this.captchaSeed;
    }

    /** IPv6 bans by /64 prefix, checked at pre-login. */
    public io.github.mlekodev.sentinel.common.ban.BanList prefixBans() {
        return this.prefixBans;
    }

    public NetworkService network() {
        return this.network;
    }

    /** Where Sentinel's API events are posted. */
    public SimpleEventBus events() {
        return this.events;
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
}
