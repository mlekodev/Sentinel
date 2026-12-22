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
package io.github.mlekodev.sentinel.spigot.update;

import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import io.github.mlekodev.sentinel.common.update.UpdateChecker;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Tells the console and players with {@link #PERMISSION} when a newer Sentinel release is out. */
public final class UpdateService implements Listener {

    public static final String PERMISSION = "sentinel.updates";

    /** Ticks to wait after a join, so the message is not buried under the server's own join messages. */
    private static final long JOIN_DELAY_TICKS = 40;

    private final SentinelPlugin plugin;
    private final UpdateChecker checker;

    public UpdateService(final SentinelPlugin plugin) {
        this.plugin = plugin;
        this.checker = new UpdateChecker(
                plugin.getDescription().getVersion(),
                plugin.slf4j(),
                release -> plugin.getServer()
                        .getScheduler()
                        .runTask(
                                plugin,
                                () -> plugin.messages()
                                        .broadcast(PERMISSION, "update.available", placeholders(release))));
    }

    /** Applies {@code updates} settings and (re)starts the check schedule. */
    public void configure(final SentinelConfig.Updates config) {
        this.checker.configure(config);
    }

    public void shutdown() {
        this.checker.shutdown();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(final PlayerJoinEvent event) {
        final UpdateChecker.Release release = this.checker.available();
        final Player player = event.getPlayer();
        if (release == null || !player.hasPermission(PERMISSION)) {
            return;
        }
        this.plugin
                .getServer()
                .getScheduler()
                .runTaskLater(
                        this.plugin,
                        () -> {
                            if (player.isOnline()) {
                                this.plugin.messages().send(player, "update.available", placeholders(release));
                            }
                        },
                        JOIN_DELAY_TICKS);
    }

    private TagResolver[] placeholders(final UpdateChecker.Release release) {
        return new TagResolver[] {
            Placeholder.unparsed("current", this.checker.currentVersion()),
            Placeholder.unparsed("latest", release.version()),
            Placeholder.styling("download", ClickEvent.openUrl(release.url())),
        };
    }
}
