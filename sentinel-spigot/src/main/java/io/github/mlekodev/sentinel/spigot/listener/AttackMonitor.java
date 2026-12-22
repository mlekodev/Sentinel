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

import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.state.AttackDetector;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jspecify.annotations.Nullable;

/**
 * Counts login attempts and switches attack mode on and off automatically.
 *
 * <p>Every attempt counts, including ones the network filter rejects, so a bot wave is seen even when it is
 * already blocked. When attack mode starts the captcha seed rotates at once, so captchas collected during the
 * wave go stale immediately.
 */
public final class AttackMonitor implements Listener {

    private final SentinelPlugin plugin;
    private final AttackDetector detector;
    private final AtomicLong joins = new AtomicLong();
    private @Nullable BukkitTask task;

    public AttackMonitor(final SentinelPlugin plugin) {
        this.plugin = plugin;
        final SentinelConfig.AttackMode config = plugin.sentinelConfig().attackMode;
        this.detector = new AttackDetector(Math.max(1, config.joinsPerSecond), Math.max(1, config.cooldownSeconds));
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, this.plugin);
        this.task = Bukkit.getScheduler().runTaskTimerAsynchronously(this.plugin, this::second, 20, 20);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(final AsyncPlayerPreLoginEvent event) {
        this.joins.incrementAndGet();
        this.plugin.statistics().recordJoinAttempt();
    }

    private void second() {
        switch (this.detector.second(this.joins.getAndSet(0))) {
            case STARTED -> {
                if (this.plugin.attack().setAutomatic(true)) {
                    this.plugin.captchaSeed().rotateNow();
                    this.plugin.messages().broadcast("sentinel.alerts", "alert.attack-started");
                }
            }
            case ENDED -> {
                if (this.plugin.attack().setAutomatic(false)) {
                    this.plugin.messages().broadcast("sentinel.alerts", "alert.attack-ended");
                }
            }
            case NONE -> {}
        }
    }
}
