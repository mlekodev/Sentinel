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
package io.github.mlekodev.sentinel.paper.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.update.Version;
import io.github.mlekodev.sentinel.paper.SentinelPlugin;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Asks GitHub for the latest Sentinel release and tells the console and players with {@link #PERMISSION} when it is
 * newer than the running version. Only the public release endpoint is read; nothing about the server is sent.
 */
public final class UpdateService implements Listener {

    public static final String PERMISSION = "sentinel.updates";

    private static final URI LATEST_RELEASE =
            URI.create("https://api.github.com/repos/mlekodev/Sentinel/releases/latest");
    private static final String USER_AGENT = "Sentinel-Antibot";
    /** Ticks to wait after a join, so the message is not buried under the server's own join messages. */
    private static final long JOIN_DELAY_TICKS = 40;

    private final SentinelPlugin plugin;
    private final Optional<Version> current;
    private final String currentRaw;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("Sentinel Updates").daemon().factory());

    private volatile Release available;
    private ScheduledFuture<?> task;

    /** A release newer than the running version. */
    private record Release(String version, String url) {}

    public UpdateService(final SentinelPlugin plugin) {
        this.plugin = plugin;
        this.currentRaw = plugin.getPluginMeta().getVersion();
        this.current = Version.parse(this.currentRaw);
    }

    /** Applies {@code updates} settings and (re)starts the check schedule. */
    public synchronized void configure(final SentinelConfig.Updates config) {
        if (this.task != null) {
            this.task.cancel(false);
            this.task = null;
        }
        if (!config.enabled) {
            this.available = null;
            return;
        }
        if (this.current.isEmpty()) {
            this.plugin.getSLF4JLogger().warn("Not checking for updates: '{}' is not a version", this.currentRaw);
            return;
        }
        final long hours = Math.max(1, config.checkHours);
        this.task = this.executor.scheduleWithFixedDelay(this::check, 0, hours, TimeUnit.HOURS);
    }

    public void shutdown() {
        this.executor.shutdownNow();
        this.http.shutdownNow();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(final PlayerJoinEvent event) {
        final Release release = this.available;
        final Player player = event.getPlayer();
        if (release == null || !player.hasPermission(PERMISSION)) {
            return;
        }
        player.getScheduler()
                .runDelayed(
                        this.plugin,
                        ignored -> this.plugin.messages().send(player, "update.available", placeholders(release)),
                        null,
                        JOIN_DELAY_TICKS);
    }

    private void check() {
        try {
            final HttpRequest request = HttpRequest.newBuilder(LATEST_RELEASE)
                    .timeout(Duration.ofSeconds(20))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            final HttpResponse<String> response = this.http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) {
                return; // No release published yet.
            }
            if (response.statusCode() != 200) {
                this.plugin.getSLF4JLogger().debug("Update check returned HTTP {}", response.statusCode());
                return;
            }

            final JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            final String tag = json.get("tag_name").getAsString();
            final String url = json.get("html_url").getAsString();
            final Optional<Version> latest = Version.parse(tag);
            if (latest.isEmpty() || !latest.get().isNewerThan(this.current.orElseThrow())) {
                this.available = null;
                return;
            }

            final String shown = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
            final Release release = new Release(shown, url);
            final Release previous = this.available;
            this.available = release;
            if (previous == null || !previous.version().equals(release.version())) {
                this.plugin
                        .getServer()
                        .getGlobalRegionScheduler()
                        .execute(
                                this.plugin,
                                () -> this.plugin
                                        .messages()
                                        .broadcast(PERMISSION, "update.available", placeholders(release)));
            }
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (final Exception exception) {
            // Offline servers and GitHub outages are normal; never spam the console about them.
            this.plugin.getSLF4JLogger().debug("Could not check for updates", exception);
        }
    }

    private TagResolver[] placeholders(final Release release) {
        return new TagResolver[] {
            Placeholder.unparsed("current", this.currentRaw),
            Placeholder.unparsed("latest", release.version()),
            Placeholder.styling("download", ClickEvent.openUrl(release.url())),
        };
    }
}
