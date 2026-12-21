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

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.scheduler.ScheduledTask;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.state.AttackDetector;
import io.github.mlekodev.sentinel.velocity.SentinelVelocity;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;

/**
 * Counts login attempts and switches attack mode on and off automatically.
 *
 * <p>Every attempt counts, including ones the network filter rejects, so a bot wave is seen even when it is
 * already blocked. When attack mode starts the captcha seed rotates at once.
 */
public final class AttackMonitor {

    private final SentinelVelocity plugin;
    private final AttackDetector detector;
    private final AtomicLong joins = new AtomicLong();
    private @Nullable ScheduledTask task;

    public AttackMonitor(final SentinelVelocity plugin) {
        this.plugin = plugin;
        final SentinelConfig.AttackMode config = plugin.sentinelConfig().attackMode;
        this.detector = new AttackDetector(Math.max(1, config.joinsPerSecond), Math.max(1, config.cooldownSeconds));
    }

    public void start() {
        this.task = this.plugin
                .proxy()
                .getScheduler()
                .buildTask(this.plugin, this::second)
                .delay(1, TimeUnit.SECONDS)
                .repeat(1, TimeUnit.SECONDS)
                .schedule();
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
        }
    }

    @Subscribe(priority = Short.MAX_VALUE)
    public void onPreLogin(final PreLoginEvent event) {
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
