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
package io.github.mlekodev.sentinel.paper;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;
import io.github.mlekodev.sentinel.api.SentinelProvider;
import io.github.mlekodev.sentinel.common.captcha.CaptchaSeed;
import io.github.mlekodev.sentinel.common.captcha.CountingCaptcha;
import io.github.mlekodev.sentinel.common.captcha.GlyphsCaptcha;
import io.github.mlekodev.sentinel.common.captcha.RotationCaptcha;
import io.github.mlekodev.sentinel.common.captcha.TemporalCaptcha;
import io.github.mlekodev.sentinel.common.config.ConfigLoader;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.event.SimpleEventBus;
import io.github.mlekodev.sentinel.common.i18n.Language;
import io.github.mlekodev.sentinel.common.i18n.LanguageLoader;
import io.github.mlekodev.sentinel.common.i18n.Translator;
import io.github.mlekodev.sentinel.common.limiter.Throttle;
import io.github.mlekodev.sentinel.common.network.AsnClassifier;
import io.github.mlekodev.sentinel.common.registry.Registries;
import io.github.mlekodev.sentinel.common.state.AttackState;
import io.github.mlekodev.sentinel.common.state.InMemoryVerifiedStore;
import io.github.mlekodev.sentinel.common.state.VerifiedStore;
import io.github.mlekodev.sentinel.common.stats.Statistics;
import io.github.mlekodev.sentinel.paper.command.SentinelCommand;
import io.github.mlekodev.sentinel.paper.limbo.LimboListener;
import io.github.mlekodev.sentinel.paper.limbo.check.ChunkBatchCheck;
import io.github.mlekodev.sentinel.paper.limbo.check.RotationContinuityCheck;
import io.github.mlekodev.sentinel.paper.limbo.check.TeleportEchoCheck;
import io.github.mlekodev.sentinel.paper.listener.AttackMonitor;
import io.github.mlekodev.sentinel.paper.listener.DetectionListener;
import io.github.mlekodev.sentinel.paper.listener.NetworkListener;
import io.github.mlekodev.sentinel.paper.message.Messages;
import io.github.mlekodev.sentinel.paper.netty.PacketLimiterInjector;
import io.github.mlekodev.sentinel.paper.network.NetworkService;
import io.github.mlekodev.sentinel.paper.update.UpdateService;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.bukkit.plugin.java.JavaPlugin;

/** Plugin entry point: wires configuration, translations, state and commands. */
public final class SentinelPlugin extends JavaPlugin {

    /** Languages shipped inside the jar and copied to {@code plugins/Sentinel/lang} on first start. */
    private static final List<String> BUNDLED_LANGUAGES = List.of("en_US", "pl_PL");

    private final AttackState attack = new AttackState();
    private final VerifiedStore verified = new InMemoryVerifiedStore(Clock.systemUTC());
    private final Statistics statistics = Statistics.system();
    private final Throttle throttle = Throttle.system();
    private final SimpleEventBus events = new SimpleEventBus((event, error) -> getSLF4JLogger()
            .warn("A listener failed while handling {}", event.getClass().getSimpleName(), error));

    private volatile SentinelConfig config = new SentinelConfig();
    private Messages messages;
    private SentinelImpl api;
    private PacketLimiterInjector limiter;
    private NetworkService network;
    private PacketListenerCommon limboListener;
    private CaptchaSeed captchaSeed;
    private DetectionListener detection;
    private AttackMonitor attackMonitor;
    private UpdateService updates;

    @Override
    public void onLoad() {
        // PacketEvents is bundled (relocated) inside Sentinel, so Sentinel starts it itself.
        PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this, new PacketEventsSettings().checkForUpdates(false)));
        PacketEvents.getAPI().load();
    }

    @Override
    public void onEnable() {
        PacketEvents.getAPI().init();
        try {
            this.config = ConfigLoader.load(dataPath().resolve("config.yml"));
            this.messages = new Messages(loadTranslator(), this.config.defaultLanguage, this.config.usePlayerLanguage);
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

        this.limiter = new PacketLimiterInjector(
                () -> this.config.packetLimiter, this.throttle, this.statistics, getSLF4JLogger());
        this.limiter.register();

        try {
            this.network = new NetworkService(dataPath().resolve("data"), loadClassifier(), getSLF4JLogger());
        } catch (final IOException exception) {
            throw new IllegalStateException("Could not load the bundled ASN list", exception);
        }
        this.network.configure(this.config.network);
        this.api.network(this.network);
        getServer().getPluginManager().registerEvents(new NetworkListener(this), this);
        this.detection = new DetectionListener(this);
        this.detection.start();
        this.attackMonitor = new AttackMonitor(this);
        this.attackMonitor.start();
        this.updates = new UpdateService(this);
        getServer().getPluginManager().registerEvents(this.updates, this);
        this.updates.configure(this.config.updates);

        this.limboListener = PacketEvents.getAPI().getEventManager().registerListener(new LimboListener(this));

        getLifecycleManager()
                .registerEventHandler(
                        LifecycleEvents.COMMANDS,
                        event -> event.registrar()
                                .register(SentinelCommand.create(this), "Sentinel antibot", List.of("antibot")));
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
        if (this.limiter != null) {
            this.limiter.unregister();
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
        final Path directory = dataPath().resolve("lang");
        Files.createDirectories(directory);
        for (final String tag : BUNDLED_LANGUAGES) {
            final Path target = directory.resolve(tag + ".yml");
            if (Files.notExists(target)) {
                try (InputStream in = getResource("lang/" + tag + ".yml")) {
                    if (in != null) {
                        Files.copy(in, target);
                    }
                }
            }
        }

        final Map<String, Language> languages = new HashMap<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (final Path file :
                    files.filter(path -> path.toString().endsWith(".yml")).toList()) {
                final String tag = file.getFileName().toString().replace(".yml", "");
                try (InputStream in = Files.newInputStream(file)) {
                    languages.put(tag, LanguageLoader.load(tag, in));
                }
            }
        }
        // Files on disk are written once and never overwritten, so keys added by a plugin update would be
        // missing there. Fill every gap from the bundled copy; keys the operator edited keep their wording.
        for (final String tag : BUNDLED_LANGUAGES) {
            try (InputStream in = getResource("lang/" + tag + ".yml")) {
                if (in == null) {
                    continue;
                }
                final Language bundled = LanguageLoader.load(tag, in);
                final Language onDisk = languages.get(tag);
                if (onDisk == null) {
                    languages.put(tag, bundled);
                    continue;
                }
                final long missing = bundled.messages().keySet().stream()
                        .filter(key -> !onDisk.messages().containsKey(key))
                        .count();
                final long outdated = onDisk.outdatedKeys(bundled);
                if (missing > 0 || outdated > 0) {
                    getSLF4JLogger()
                            .info(
                                    "lang/{}.yml: {} message(s) missing and {} outdated; using the bundled text for them",
                                    tag,
                                    missing,
                                    outdated);
                }
                languages.put(tag, onDisk.withDefaults(bundled));
            }
        }
        return new Translator(languages);
    }

    /** {@code getDataPath()} only exists on newer Paper; this works on 1.20.6+. */
    private Path dataPath() {
        return getDataFolder().toPath();
    }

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

    public Registries.Captchas captchas() {
        return this.api.captchas();
    }

    /** The rotating secret seed behind every captcha style. */
    public CaptchaSeed captchaSeed() {
        return this.captchaSeed;
    }

    public NetworkService network() {
        return this.network;
    }

    private AsnClassifier loadClassifier() throws IOException {
        try (InputStream in = getResource("network/asns.txt")) {
            if (in == null) {
                throw new IOException("network/asns.txt is missing from the plugin jar");
            }
            return AsnClassifier.load(in);
        }
    }

    /** Where Sentinel's API events are posted. */
    public SimpleEventBus events() {
        return this.events;
    }

    public Statistics statistics() {
        return this.statistics;
    }
}
