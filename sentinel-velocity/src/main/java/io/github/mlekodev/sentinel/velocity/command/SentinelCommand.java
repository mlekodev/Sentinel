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
package io.github.mlekodev.sentinel.velocity.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandSource;
import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import io.github.mlekodev.sentinel.common.message.MessageRenderer;
import io.github.mlekodev.sentinel.common.network.Addresses;
import io.github.mlekodev.sentinel.common.stats.Statistics;
import io.github.mlekodev.sentinel.velocity.SentinelVelocity;
import io.github.mlekodev.sentinel.velocity.message.Messages;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

/** {@code /sentinel} on the proxy: status, reload, attack on|off, IP lookup and manual verification. */
public final class SentinelCommand {

    private final SentinelVelocity plugin;

    private SentinelCommand(final SentinelVelocity plugin) {
        this.plugin = plugin;
    }

    public static BrigadierCommand create(final SentinelVelocity plugin) {
        final SentinelCommand command = new SentinelCommand(plugin);
        return new BrigadierCommand(BrigadierCommand.literalArgumentBuilder("sentinel")
                .requires(permission("sentinel.command"))
                .executes(command::status)
                .then(BrigadierCommand.literalArgumentBuilder("status").executes(command::status))
                .then(BrigadierCommand.literalArgumentBuilder("reload")
                        .requires(permission("sentinel.command.reload"))
                        .executes(command::reload))
                .then(BrigadierCommand.literalArgumentBuilder("attack")
                        .requires(permission("sentinel.command.attack"))
                        .then(BrigadierCommand.literalArgumentBuilder("on").executes(context -> command.attack(true)))
                        .then(BrigadierCommand.literalArgumentBuilder("off")
                                .executes(context -> command.attack(false))))
                .then(BrigadierCommand.literalArgumentBuilder("lookup")
                        .requires(permission("sentinel.command.lookup"))
                        .then(BrigadierCommand.requiredArgumentBuilder("ip", StringArgumentType.greedyString())
                                .executes(command::lookup)))
                .then(BrigadierCommand.literalArgumentBuilder("verify")
                        .requires(permission("sentinel.command.verify"))
                        .then(BrigadierCommand.requiredArgumentBuilder("player", StringArgumentType.word())
                                .executes(command::verify)))
                .then(BrigadierCommand.literalArgumentBuilder("unban")
                        .requires(permission("sentinel.command.unban"))
                        .then(BrigadierCommand.requiredArgumentBuilder("target", StringArgumentType.greedyString())
                                .executes(command::unban))));
    }

    private int status(final CommandContext<CommandSource> context) {
        final Statistics stats = this.plugin.statistics();
        this.plugin
                .messages()
                .send(
                        context.getSource(),
                        "command.status",
                        Placeholder.unparsed(
                                "attack", this.plugin.attack().source().name()),
                        Placeholder.unparsed("verified", Long.toString(stats.verifiedLastMinute())),
                        Placeholder.unparsed("blocked", Long.toString(stats.blockedLastMinute())),
                        Placeholder.unparsed(
                                "limbo", Integer.toString(stats.inLimbo().get())));
        return Command.SINGLE_SUCCESS;
    }

    private int reload(final CommandContext<CommandSource> context) {
        final long start = System.nanoTime();
        try {
            this.plugin.reload();
        } catch (final IOException exception) {
            this.plugin.logger().error("Reload failed", exception);
            return 0;
        }
        final long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();
        this.plugin
                .messages()
                .send(context.getSource(), "command.reloaded", Placeholder.unparsed("ms", Long.toString(millis)));
        return Command.SINGLE_SUCCESS;
    }

    private int attack(final boolean on) {
        this.plugin.attack().setManual(on);
        if (on) {
            // Captchas collected before the attack stop matching right away.
            this.plugin.captchaSeed().rotateNow();
        }
        this.plugin.messages().broadcast("sentinel.alerts", on ? "command.attack.enabled" : "command.attack.disabled");
        return Command.SINGLE_SUCCESS;
    }

    private int verify(final CommandContext<CommandSource> context) {
        final String name = StringArgumentType.getString(context, "player");
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            this.plugin
                    .messages()
                    .send(context.getSource(), "command.unknown-player", Placeholder.unparsed("player", name));
            return 0;
        }
        // One join without the limbo and captcha; later joins are verified again as usual.
        this.plugin.grantPass(name);
        this.plugin.messages().send(context.getSource(), "command.verify", Placeholder.unparsed("player", name));
        return Command.SINGLE_SUCCESS;
    }

    private int unban(final CommandContext<CommandSource> context) {
        final String target = StringArgumentType.getString(context, "target").strip();
        final Optional<InetAddress> address = Addresses.parseLiteral(target);
        final boolean lifted;
        try {
            lifted = address.isPresent()
                    ? this.plugin.bans().unban(address.get())
                    : this.plugin.bans().unban(target);
        } catch (final IOException exception) {
            this.plugin.logger().error("Could not save the bans", exception);
            return 0;
        }
        this.plugin
                .messages()
                .send(
                        context.getSource(),
                        lifted ? "command.unban" : "command.not-banned",
                        Placeholder.unparsed("target", target));
        return Command.SINGLE_SUCCESS;
    }

    private int lookup(final CommandContext<CommandSource> context) {
        final String input = StringArgumentType.getString(context, "ip").strip();
        final CommandSource source = context.getSource();
        final Messages messages = this.plugin.messages();
        final Optional<InetAddress> address = Addresses.parseLiteral(input);
        if (address.isEmpty()) {
            messages.send(source, "command.invalid-ip", Placeholder.unparsed("input", input));
            return 0;
        }
        final NetworkInfo info = this.plugin.network().lookup(address.get());
        final String locale = messages.localeOf(source);
        messages.send(
                source,
                "command.lookup",
                Placeholder.unparsed("ip", address.get().getHostAddress()),
                Placeholder.component(
                        "category", messages.render(locale, MessageRenderer.categoryKey(info.category()))),
                Placeholder.unparsed("asn", Integer.toString(info.asn())),
                Placeholder.unparsed("org", Objects.requireNonNullElse(info.organization(), "")));
        return Command.SINGLE_SUCCESS;
    }

    private static Predicate<CommandSource> permission(final String node) {
        return source -> source.hasPermission(node);
    }
}
