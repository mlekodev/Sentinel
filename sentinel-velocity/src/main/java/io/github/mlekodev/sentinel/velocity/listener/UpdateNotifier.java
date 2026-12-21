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
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.proxy.Player;
import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.update.UpdateChecker;
import io.github.mlekodev.sentinel.velocity.SentinelVelocity;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/** Tells the console and players with {@link #PERMISSION} when a newer Sentinel release is out. */
public final class UpdateNotifier {

    public static final String PERMISSION = "sentinel.updates";

    /** Delay after a join, so the message is not buried under the backend's own join messages. */
    private static final long JOIN_DELAY_SECONDS = 2;

    private final SentinelVelocity plugin;
    private final UpdateChecker checker;

    public UpdateNotifier(final SentinelVelocity plugin) {
        this.plugin = plugin;
        this.checker = new UpdateChecker(
                plugin.version(),
                plugin.logger(),
                release -> plugin.messages().broadcast(PERMISSION, "update.available", placeholders(release)));
    }

    public void configure(final SentinelConfig.Updates config) {
        this.checker.configure(config);
    }

    public void shutdown() {
        this.checker.shutdown();
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void onPostLogin(final PostLoginEvent event) {
        final UpdateChecker.Release release = this.checker.available();
        final Player player = event.getPlayer();
        if (release == null || !player.hasPermission(PERMISSION)) {
            return;
        }
        this.plugin
                .proxy()
                .getScheduler()
                .buildTask(
                        this.plugin,
                        () -> this.plugin.messages().send(player, "update.available", placeholders(release)))
                .delay(JOIN_DELAY_SECONDS, TimeUnit.SECONDS)
                .schedule();
    }

    private TagResolver[] placeholders(final UpdateChecker.Release release) {
        return new TagResolver[] {
            Placeholder.unparsed("current", this.checker.currentVersion()),
            Placeholder.unparsed("latest", release.version()),
            Placeholder.styling("download", ClickEvent.openUrl(release.url())),
        };
    }
}
