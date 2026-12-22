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
package io.github.mlekodev.sentinel.common.network;

import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import io.github.mlekodev.sentinel.api.network.NetworkIntelligence;
import io.github.mlekodev.sentinel.common.concurrent.Background;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Keeps the public network datasets up to date and answers lookups from the latest snapshot.
 *
 * <p>Datasets are downloaded with plain GET requests: no API keys, and nothing about players ever
 * leaves the server. Lookups never wait on the network; until the first download finishes every
 * address is {@code UNKNOWN} and handled by {@code network.allow-unknown}.
 */
public final class NetworkService implements NetworkIntelligence {

    private record Dataset(String file, URI source) {}

    private static final List<Dataset> DATASETS = List.of(
            new Dataset(NetworkDatasets.IP2ASN, URI.create("https://iptoasn.com/data/ip2asn-combined.tsv.gz")),
            new Dataset(
                    NetworkDatasets.DATACENTER,
                    URI.create("https://raw.githubusercontent.com/X4BNet/lists_vpn/main/output/datacenter/ipv4.txt")),
            new Dataset(
                    NetworkDatasets.VPN,
                    URI.create("https://raw.githubusercontent.com/X4BNet/lists_vpn/main/output/vpn/ipv4.txt")),
            new Dataset(NetworkDatasets.TOR, URI.create("https://check.torproject.org/torbulkexitlist")));

    private static final String USER_AGENT = "Sentinel-Antibot";

    private final Path directory;
    private final AsnClassifier classifier;
    private final Logger logger;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(Background.daemonThreads("Sentinel Network"));

    private volatile NetworkDatabase database = NetworkDatabase.EMPTY;
    /** Set once the plugin is disabling; a refresh still running then ends quietly. */
    private volatile boolean closed;

    private volatile NetworkFilter filter;
    private @Nullable ScheduledFuture<?> refreshTask;

    public NetworkService(final Path directory, final AsnClassifier classifier, final Logger logger) {
        this.directory = directory;
        this.classifier = classifier;
        this.logger = logger;
        this.filter = new NetworkFilter(this, AddressRules.none(), true);
    }

    /** Applies {@code network} settings and (re)starts the refresh schedule. */
    public synchronized void configure(final SentinelConfig.Network config) {
        final AddressRules rules = AddressRules.parse(
                config.allow, config.deny, invalid -> this.logger.warn("Ignoring invalid network rule '{}'", invalid));
        this.filter = new NetworkFilter(this, rules, config.allowUnknown);

        if (this.refreshTask != null) {
            this.refreshTask.cancel(false);
            this.refreshTask = null;
        }
        if (config.enabled) {
            final Duration interval = Duration.ofHours(Math.max(1, config.refreshHours));
            this.refreshTask = this.executor.scheduleWithFixedDelay(
                    () -> refresh(interval), 0, interval.toMinutes(), TimeUnit.MINUTES);
        }
    }

    @Override
    public NetworkInfo lookup(final InetAddress address) {
        return this.database.lookup(address);
    }

    public NetworkFilter.Verdict check(final InetAddress address) {
        return this.filter.check(address);
    }

    public void shutdown() {
        this.closed = true;
        this.executor.shutdownNow();
        Background.shutdownNow(this.http);
        try {
            // The plugin's jar closes right after disable; a refresh still loading classes from it would fail.
            if (!this.executor.awaitTermination(5, TimeUnit.SECONDS)) {
                this.logger.warn("Network refresh did not stop within 5 s");
            }
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void refresh(final Duration maxAge) {
        try {
            Files.createDirectories(this.directory);
            boolean changed = false;
            for (final Dataset dataset : DATASETS) {
                changed |= download(dataset, maxAge);
            }
            if (changed || this.database == NetworkDatabase.EMPTY) {
                reload();
            }
        } catch (final IOException | RuntimeException exception) {
            if (!this.closed) {
                this.logger.warn("Could not refresh network datasets", exception);
            }
        }
    }

    private void reload() throws IOException {
        final long start = System.nanoTime();
        final NetworkDatabase loaded = NetworkDatasets.load(this.directory, this.classifier);
        this.database = loaded;
        this.logger.info(
                "Network database loaded in {} ms: {}",
                Duration.ofNanos(System.nanoTime() - start).toMillis(),
                loaded.describe());
    }

    /** Downloads {@code dataset} if the local copy is missing or older than {@code maxAge}. */
    private boolean download(final Dataset dataset, final Duration maxAge) {
        final Path target = this.directory.resolve(dataset.file());
        try {
            final boolean present = Files.isRegularFile(target);
            final Instant modified = present ? Files.getLastModifiedTime(target).toInstant() : Instant.EPOCH;
            if (present && modified.isAfter(Instant.now().minus(maxAge))) {
                return false;
            }

            final HttpRequest.Builder request = HttpRequest.newBuilder(dataset.source())
                    .timeout(Duration.ofMinutes(2))
                    .header("User-Agent", USER_AGENT)
                    .GET();
            if (present) {
                request.header(
                        "If-Modified-Since",
                        DateTimeFormatter.RFC_1123_DATE_TIME.format(modified.atZone(ZoneOffset.UTC)));
            }

            final Path temp = Files.createTempFile(this.directory, dataset.file(), ".part");
            try {
                final HttpResponse<Path> response =
                        this.http.send(request.build(), HttpResponse.BodyHandlers.ofFile(temp));
                if (response.statusCode() == 304) {
                    Files.setLastModifiedTime(target, FileTime.from(Instant.now()));
                    return false;
                }
                if (response.statusCode() != 200) {
                    this.logger.warn("Downloading {} failed: HTTP {}", dataset.source(), response.statusCode());
                    return false;
                }
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return true;
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (final IOException exception) {
            this.logger.warn("Downloading {} failed: {}", dataset.source(), exception.toString());
            return false;
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
