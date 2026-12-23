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
package io.github.mlekodev.sentinel.velocity.listener;

import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.proxy.Player;
import io.github.mlekodev.sentinel.api.event.BotDetectedEvent;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import io.github.mlekodev.sentinel.common.ban.BanList;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.detection.ChatClusterDetector;
import io.github.mlekodev.sentinel.common.detection.NicknameDetector;
import io.github.mlekodev.sentinel.common.limiter.Throttle;
import io.github.mlekodev.sentinel.velocity.SentinelVelocity;
import io.github.mlekodev.sentinel.velocity.message.Messages;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

/**
 * Chat-wave and nickname-series detection on the proxy, plus Sentinel's own ban list: Velocity has none.
 *
 * <p>Movement replay needs player positions, which only the backend sees; it stays in Sentinel for Paper.
 */
public final class DetectionListener {

    /** Only players this fresh are checked by the chat detector. */
    private static final Duration FRESH = Duration.ofMinutes(10);

    private final SentinelVelocity plugin;
    private final BanList bans;
    private final ChatClusterDetector chat;
    private final NicknameDetector nicknames;
    private final Map<UUID, Instant> joined = new ConcurrentHashMap<>();
    private final Set<UUID> banned = ConcurrentHashMap.newKeySet();

    public DetectionListener(final SentinelVelocity plugin, final BanList bans) {
        this.plugin = plugin;
        this.bans = bans;
        this.chat = new ChatClusterDetector(
                Math.max(2, config().chat.clusterSize),
                Duration.ofSeconds(Math.max(1, config().chat.clusterWindowSeconds)));
        this.nicknames = new NicknameDetector(Math.max(2, config().nicknames.window), 3);
    }

    @Subscribe(priority = Short.MAX_VALUE)
    public void onPreLogin(final PreLoginEvent event) {
        if (!event.getResult().isAllowed()) {
            return;
        }
        final InetAddress address = event.getConnection().getRemoteAddress().getAddress();
        final UUID id = event.getUniqueId();
        if (this.bans.isBanned(address) || (id != null && this.bans.isBanned(id))) {
            this.plugin.statistics().recordBlocked();
            event.setResult(PreLoginEvent.PreLoginComponentResult.denied(bannedMessage()));
        }
    }

    /** The account id is only certain after authentication. */
    @Subscribe(priority = Short.MAX_VALUE)
    public void onLogin(final LoginEvent event) {
        if (event.getResult().isAllowed()
                && this.bans.isBanned(event.getPlayer().getUniqueId())) {
            this.plugin.statistics().recordBlocked();
            event.setResult(ResultedEvent.ComponentResult.denied(bannedMessage()));
        }
    }

    @Subscribe
    public void onPostLogin(final PostLoginEvent event) {
        final Player player = event.getPlayer();
        this.joined.put(player.getUniqueId(), Instant.now());
        if (!config().nicknames.enabled) {
            return;
        }
        final NicknameDetector.Result result;
        synchronized (this.nicknames) {
            result = this.nicknames.observe(player.getUniqueId(), player.getUsername());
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

    @Subscribe
    public void onDisconnect(final DisconnectEvent event) {
        this.joined.remove(event.getPlayer().getUniqueId());
        // A returning bot whose ban expired must be banned again; findings for offline players are ignored anyway.
        this.banned.remove(event.getPlayer().getUniqueId());
    }

    /**
     * Only observes: since 1.19.1 a proxy cannot cancel a signed chat message without breaking the client's
     * chat chain. Members of a wave are banned and kicked, which stops the wave anyway.
     */
    @Subscribe
    public void onChat(final PlayerChatEvent event) {
        final UUID id = event.getPlayer().getUniqueId();
        final Instant since = this.joined.get(id);
        if (!config().chat.enabled
                || since == null
                || Duration.between(since, Instant.now()).compareTo(FRESH) >= 0) {
            return;
        }
        final Set<UUID> cluster;
        synchronized (this.chat) {
            cluster = this.chat.observe(id, event.getMessage(), Instant.now());
        }
        for (final UUID member : cluster) {
            flag(member, BotDetectedEvent.Stage.CHAT, "chat-wave", 0.9);
        }
    }

    /** Bans a finding at or above the ban threshold: the account and, unless local or private, its address. */
    private void flag(final UUID id, final BotDetectedEvent.Stage stage, final String reason, final double risk) {
        if (risk < config().banThreshold) {
            return;
        }
        final Optional<Player> online = this.plugin.proxy().getPlayer(id);
        if (online.isEmpty()) {
            return;
        }
        final Player player = online.get();
        if (stage == BotDetectedEvent.Stage.NICKNAME && this.bans.isForgiven(player.getUsername())) {
            return;
        }
        final InetAddress address = player.getRemoteAddress().getAddress();
        final BotDetectedEvent detected = this.plugin
                .events()
                .post(new BotDetectedEvent(id, player.getUsername(), address, stage, reason, RiskScore.of(risk)));
        if (detected.isCancelled() || !this.banned.add(id)) {
            return;
        }

        final Duration length = config().banMinutes > 0 ? Duration.ofMinutes(config().banMinutes) : null;
        final String stageName = stage.name().toLowerCase(Locale.ROOT);
        final String source = "Sentinel (" + stageName + ": " + reason + ")";
        try {
            this.bans.ban(id, length, source, player.getUsername());
            if (config().banIp && !Throttle.isExempt(address)) {
                this.bans.ban(address, length, source, player.getUsername());
            }
        } catch (final IOException exception) {
            this.plugin.logger().warn("Could not save the ban for {}", player.getUsername(), exception);
        }
        this.plugin.statistics().recordBlocked();
        final Messages messages = this.plugin.messages();
        player.disconnect(messages.render(messages.localeOf(player), "disconnect.bot"));
        messages.broadcast(
                "sentinel.alerts",
                "alert.bot",
                Placeholder.unparsed("stage", stageName),
                Placeholder.unparsed("player", player.getUsername()),
                Placeholder.unparsed("reason", reason),
                Placeholder.unparsed("risk", String.format(Locale.ROOT, "%.2f", risk)));
    }

    private net.kyori.adventure.text.Component bannedMessage() {
        final Messages messages = this.plugin.messages();
        return messages.render(messages.defaultLocale(), "disconnect.bot");
    }

    /**
     * The current detection settings, read on every use so {@code /sentinel reload} applies to thresholds, bans and
     * the enabled switches. Detector window sizes are fixed when the detectors are built and need a restart.
     */
    private SentinelConfig.Detection config() {
        return this.plugin.sentinelConfig().detection;
    }
}
