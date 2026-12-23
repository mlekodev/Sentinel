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
package io.github.mlekodev.sentinel.spigot.listener;

import io.github.mlekodev.sentinel.api.event.BotDetectedEvent;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.detection.ChatClusterDetector;
import io.github.mlekodev.sentinel.common.detection.MovementReplayDetector;
import io.github.mlekodev.sentinel.common.detection.NicknameDetector;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jspecify.annotations.Nullable;

/**
 * Runs the in-game detectors on real players: chat waves, replayed movement and generated nicknames.
 *
 * <p>Only fresh players (online for less than {@link #FRESH}) are judged, because bot waves join and act at once.
 * The main thread only collects movement deltas; recording and the expensive replay search run on one background
 * thread. Every finding at the ban threshold fires {@link BotDetectedEvent} (asynchronously, as the event
 * requires) and bans the bot.
 */
public final class DetectionListener implements Listener {

    /** Players online for less than this are judged. */
    static final Duration FRESH = Duration.ofMinutes(10);

    /** Ticks between replay scans of fresh players. */
    static final long SCAN_TICKS = 100;

    private final SentinelPlugin plugin;
    private final ChatClusterDetector chat;
    private final NicknameDetector nicknames;
    private final MovementReplayDetector movement;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "Sentinel detection");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<UUID, Instant> joined = new ConcurrentHashMap<>();
    private final Map<UUID, Location> lastLocation = new HashMap<>();
    /** Players already flagged for movement, so a copy is reported once. Worker thread only. */
    private final Set<UUID> movementFlagged = new java.util.HashSet<>();
    /**
     * Players banned while online, so detectors firing together ban once. Cleared on quit: a late finding for an
     * offline player is ignored anyway, and a returning bot whose ban expired must be banned again. Main thread only.
     */
    private final Set<UUID> banned = new java.util.HashSet<>();

    private @Nullable BukkitTask ticker;
    private @Nullable BukkitTask scanner;

    public DetectionListener(final SentinelPlugin plugin) {
        this.plugin = plugin;
        this.chat = new ChatClusterDetector(
                Math.max(2, config().chat.clusterSize),
                Duration.ofSeconds(Math.max(1, config().chat.clusterWindowSeconds)));
        this.nicknames = new NicknameDetector(Math.max(2, config().nicknames.window), 3);
        this.movement = new MovementReplayDetector(
                Math.max(20, config().movement.windowTicks),
                Math.max(0, config().movement.maxLagTicks),
                Math.max(0.01, Math.min(config().movement.correlationThreshold, 1.0)));
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, this.plugin);
        if (config().movement.enabled) {
            this.ticker = Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 1, 1);
            this.scanner = Bukkit.getScheduler().runTaskTimer(this.plugin, this::scan, SCAN_TICKS, SCAN_TICKS);
        }
    }

    public void stop() {
        if (this.ticker != null) {
            this.ticker.cancel();
        }
        if (this.scanner != null) {
            this.scanner.cancel();
        }
        this.worker.shutdownNow();
    }

    // ---- events -------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(final PlayerJoinEvent event) {
        final Player player = event.getPlayer();
        this.joined.put(player.getUniqueId(), Instant.now());
        this.lastLocation.put(player.getUniqueId(), player.getLocation());
        if (!config().nicknames.enabled) {
            return;
        }
        final NicknameDetector.Result result;
        synchronized (this.nicknames) {
            result = this.nicknames.observe(player.getUniqueId(), player.getName());
        }
        if (result.risk() <= 0) {
            return;
        }
        final String reason = String.join(",", result.reasons());
        if (result.series().isEmpty()) {
            flag(player.getUniqueId(), BotDetectedEvent.Stage.NICKNAME, reason, result.risk());
        } else {
            for (final UUID member : result.series()) {
                flag(member, BotDetectedEvent.Stage.NICKNAME, reason, result.risk());
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(final PlayerQuitEvent event) {
        final UUID id = event.getPlayer().getUniqueId();
        this.joined.remove(id);
        this.lastLocation.remove(id);
        this.banned.remove(id);
        this.worker.execute(() -> {
            this.movement.remove(id);
            this.movementFlagged.remove(id);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(final AsyncPlayerChatEvent event) {
        final UUID id = event.getPlayer().getUniqueId();
        if (!config().chat.enabled || !isFresh(id)) {
            return;
        }
        final String text = event.getMessage();
        final Set<UUID> cluster;
        synchronized (this.chat) {
            cluster = this.chat.observe(id, text, Instant.now());
        }
        if (cluster.isEmpty()) {
            return;
        }
        // The message that completes a wave never reaches other players.
        event.setCancelled(true);
        for (final UUID member : cluster) {
            flag(member, BotDetectedEvent.Stage.CHAT, "chat-wave", 0.9);
        }
    }

    // ---- movement -----------------------------------------------------------------------------

    private record Sample(UUID player, double dx, double dy, double dz, double dyaw, double dpitch) {}

    /** Main thread: collect one tick of movement for every online player. */
    private void tick() {
        final List<Sample> samples = new ArrayList<>();
        for (final Player player : Bukkit.getOnlinePlayers()) {
            final Location now = player.getLocation();
            final Location before = this.lastLocation.put(player.getUniqueId(), now);
            // Vehicles carry several players along the same path; their movement is not their own.
            if (before == null || before.getWorld() != now.getWorld() || player.isInsideVehicle()) {
                samples.add(new Sample(player.getUniqueId(), 0, 0, 0, 0, 0));
                continue;
            }
            samples.add(new Sample(
                    player.getUniqueId(),
                    now.getX() - before.getX(),
                    now.getY() - before.getY(),
                    now.getZ() - before.getZ(),
                    wrap(now.getYaw() - before.getYaw()),
                    now.getPitch() - before.getPitch()));
        }
        this.worker.execute(() -> {
            for (final Sample s : samples) {
                this.movement.record(s.player(), s.dx(), s.dy(), s.dz(), s.dyaw(), s.dpitch());
            }
        });
    }

    /** Main thread: ask the worker to check every fresh player against everyone else. */
    private void scan() {
        final List<UUID> fresh = new ArrayList<>();
        for (final UUID id : this.joined.keySet()) {
            if (isFresh(id)) {
                fresh.add(id);
            }
        }
        this.worker.execute(() -> {
            for (final UUID suspect : fresh) {
                if (this.movementFlagged.contains(suspect)) {
                    continue;
                }
                // Followers of one leader match each other at lag 0; report the earliest (largest lag) source.
                this.movement.findLeaders(suspect).stream()
                        .max(java.util.Comparator.comparingInt(MovementReplayDetector.Match::lagTicks))
                        .ifPresent(match -> {
                            this.movementFlagged.add(suspect);
                            final Player leader = Bukkit.getPlayer(match.leader());
                            flag(
                                    suspect,
                                    BotDetectedEvent.Stage.MOVEMENT,
                                    String.format(
                                            Locale.ROOT,
                                            "movement-replay(%s, %d ticks)",
                                            leader != null ? leader.getName() : "?",
                                            match.lagTicks()),
                                    match.correlation());
                        });
            }
        });
    }

    // ---- reaction -----------------------------------------------------------------------------

    /**
     * Treats a finding at or above the ban threshold as a bot: fires {@link BotDetectedEvent} off the main thread,
     * then bans the account (and, unless it is a local or private address, the IP) on the main thread and tells
     * staff. Findings below the threshold are ignored.
     */
    private void flag(final UUID id, final BotDetectedEvent.Stage stage, final String reason, final double risk) {
        if (risk < config().banThreshold) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
            final Player player = Bukkit.getPlayer(id);
            final InetSocketAddress address = player == null ? null : player.getAddress();
            if (address == null || address.getAddress() == null) {
                return;
            }
            if (stage == BotDetectedEvent.Stage.NICKNAME
                    && this.plugin.prefixBans().isForgiven(player.getName())) {
                return;
            }
            final BotDetectedEvent event =
                    new BotDetectedEvent(id, player.getName(), address.getAddress(), stage, reason, RiskScore.of(risk));
            this.plugin.events().post(event);
            if (event.isCancelled()) {
                return;
            }
            Bukkit.getScheduler().runTask(this.plugin, () -> ban(player, address.getAddress(), stage, reason, risk));
        });
    }

    /** Main thread: bans a detected bot once, even when several detectors flag it at the same time. */
    private void ban(
            final Player player,
            final java.net.InetAddress address,
            final BotDetectedEvent.Stage stage,
            final String reason,
            final double risk) {
        if (!player.isOnline() || !this.banned.add(player.getUniqueId())) {
            return;
        }
        final java.time.Duration length =
                config().banMinutes > 0 ? java.time.Duration.ofMinutes(config().banMinutes) : null;
        final String source =
                "Sentinel (" + stage.name().toLowerCase(Locale.ROOT) + ": " + reason + ", " + player.getName() + ")";
        final String message = this.plugin.messages().legacy(player, "disconnect.bot");
        final @Nullable Date expires = length == null ? null : new Date(System.currentTimeMillis() + length.toMillis());
        this.plugin.statistics().recordBlocked();
        if (config().banIp && !io.github.mlekodev.sentinel.common.limiter.Throttle.isExempt(address)) {
            Bukkit.getBanList(BanList.Type.IP).addBan(address.getHostAddress(), message, expires, source);
            if (address instanceof java.net.Inet6Address) {
                // A bot can pick any address in its /64; Bukkit cannot ban a range, so Sentinel keeps one.
                try {
                    this.plugin.prefixBans().ban(address, length, source, player.getName());
                } catch (final java.io.IOException exception) {
                    this.plugin.slf4j().warn("Could not save the IPv6 ban for {}", player.getName(), exception);
                }
            }
        }
        Bukkit.getBanList(BanList.Type.NAME).addBan(player.getName(), message, expires, source);
        player.kickPlayer(message);
        this.plugin
                .messages()
                .broadcast(
                        "sentinel.alerts",
                        "alert.bot",
                        Placeholder.unparsed("stage", stage.name().toLowerCase(Locale.ROOT)),
                        Placeholder.unparsed("player", player.getName()),
                        Placeholder.unparsed("reason", reason),
                        Placeholder.unparsed("risk", String.format(Locale.ROOT, "%.2f", risk)));
    }

    private boolean isFresh(final UUID id) {
        final Instant since = this.joined.get(id);
        return since != null && Duration.between(since, Instant.now()).compareTo(FRESH) < 0;
    }

    private static double wrap(final double degrees) {
        double d = degrees % 360.0;
        if (d > 180) {
            d -= 360;
        } else if (d < -180) {
            d += 360;
        }
        return d;
    }

    /**
     * The current detection settings, read on every use so {@code /sentinel reload} applies to thresholds, bans and
     * the enabled switches. Detector window sizes are fixed when the detectors are built and need a restart.
     */
    private SentinelConfig.Detection config() {
        return this.plugin.sentinelConfig().detection;
    }
}
