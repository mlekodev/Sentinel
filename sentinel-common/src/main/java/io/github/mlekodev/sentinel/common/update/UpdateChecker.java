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
package io.github.mlekodev.sentinel.common.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.mlekodev.sentinel.common.concurrent.Background;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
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
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Asks GitHub for the latest Sentinel release. Only the public release endpoint is read; nothing about the
 * server is sent.
 */
public final class UpdateChecker {

    /** A release newer than the running version. */
    public record Release(String version, String url) {}

    private static final URI LATEST_RELEASE =
            URI.create("https://api.github.com/repos/mlekodev/Sentinel/releases/latest");
    private static final String USER_AGENT = "Sentinel-Antibot";

    private final String currentRaw;
    private final Optional<Version> current;
    private final Logger logger;
    private final Consumer<Release> announce;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(Background.daemonThreads("Sentinel Updates"));

    private volatile @Nullable Release available;
    private @Nullable ScheduledFuture<?> task;

    /**
     * @param currentRaw the running plugin version
     * @param announce called on the checker's thread once for each newly found release
     */
    public UpdateChecker(final String currentRaw, final Logger logger, final Consumer<Release> announce) {
        this.currentRaw = currentRaw;
        this.current = Version.parse(currentRaw);
        this.logger = logger;
        this.announce = announce;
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
            this.logger.warn("Not checking for updates: '{}' is not a version", this.currentRaw);
            return;
        }
        final long hours = Math.max(1, config.checkHours);
        this.task = this.executor.scheduleWithFixedDelay(this::check, 0, hours, TimeUnit.HOURS);
    }

    /** The newer release found by the last check, if any. */
    public @Nullable Release available() {
        return this.available;
    }

    public String currentVersion() {
        return this.currentRaw;
    }

    public void shutdown() {
        this.executor.shutdownNow();
        Background.shutdownNow(this.http);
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
                this.logger.debug("Update check returned HTTP {}", response.statusCode());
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
                this.announce.accept(release);
            }
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (final Exception exception) {
            // Offline servers and GitHub outages are normal; never spam the console about them.
            this.logger.debug("Could not check for updates", exception);
        }
    }
}
