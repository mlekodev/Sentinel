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
package io.github.mlekodev.sentinel.paper.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import io.github.mlekodev.sentinel.common.network.Addresses;
import io.github.mlekodev.sentinel.paper.SentinelPlugin;
import io.github.mlekodev.sentinel.paper.message.Messages;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;

/** {@code /sentinel}: status, reload, attack on|off and manual verification. */
public final class SentinelCommand {

    private final SentinelPlugin plugin;

    private SentinelCommand(final SentinelPlugin plugin) {
        this.plugin = plugin;
    }

    public static LiteralCommandNode<CommandSourceStack> create(final SentinelPlugin plugin) {
        final SentinelCommand command = new SentinelCommand(plugin);
        return Commands.literal("sentinel")
                .requires(permission("sentinel.command"))
                .executes(command::status)
                .then(Commands.literal("status").executes(command::status))
                .then(Commands.literal("reload")
                        .requires(permission("sentinel.command.reload"))
                        .executes(command::reload))
                .then(Commands.literal("attack")
                        .requires(permission("sentinel.command.attack"))
                        .then(Commands.literal("on").executes(context -> command.attack(context, true)))
                        .then(Commands.literal("off").executes(context -> command.attack(context, false))))
                .then(Commands.literal("lookup")
                        .requires(permission("sentinel.command.lookup"))
                        .then(Commands.argument("ip", StringArgumentType.greedyString())
                                .executes(command::lookup)))
                .then(Commands.literal("verify")
                        .requires(permission("sentinel.command.verify"))
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(command::verify)))
                .build();
    }

    private int status(final CommandContext<CommandSourceStack> context) {
        final var stats = this.plugin.statistics();
        this.plugin
                .messages()
                .send(
                        sender(context),
                        "command.status",
                        Placeholder.unparsed(
                                "attack", this.plugin.attack().source().name()),
                        Placeholder.unparsed("verified", Long.toString(stats.verifiedLastMinute())),
                        Placeholder.unparsed("blocked", Long.toString(stats.blockedLastMinute())),
                        Placeholder.unparsed(
                                "limbo", Integer.toString(stats.inLimbo().get())));
        return Command.SINGLE_SUCCESS;
    }

    private int reload(final CommandContext<CommandSourceStack> context) {
        final long start = System.nanoTime();
        try {
            this.plugin.reload();
        } catch (final IOException exception) {
            this.plugin.getSLF4JLogger().error("Reload failed", exception);
            return 0;
        }
        final long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();
        this.plugin
                .messages()
                .send(sender(context), "command.reloaded", Placeholder.unparsed("ms", Long.toString(millis)));
        return Command.SINGLE_SUCCESS;
    }

    private int attack(final CommandContext<CommandSourceStack> context, final boolean on) {
        this.plugin.attack().setManual(on);
        if (on) {
            // Captchas collected before the attack stop matching right away.
            this.plugin.captchaSeed().rotateNow();
        }
        this.plugin.messages().broadcast("sentinel.alerts", on ? "command.attack.enabled" : "command.attack.disabled");
        return Command.SINGLE_SUCCESS;
    }

    private int verify(final CommandContext<CommandSourceStack> context) {
        final String name = StringArgumentType.getString(context, "player");
        final OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(name);
        if (target == null) {
            this.plugin
                    .messages()
                    .send(sender(context), "command.unknown-player", Placeholder.unparsed("player", name));
            return 0;
        }
        this.plugin
                .verified()
                .markVerified(target.getUniqueId(), Duration.ofDays(this.plugin.sentinelConfig().limbo.rememberDays));
        this.plugin.messages().send(sender(context), "command.verify", Placeholder.unparsed("player", name));
        return Command.SINGLE_SUCCESS;
    }

    private int lookup(final CommandContext<CommandSourceStack> context) {
        final String input = StringArgumentType.getString(context, "ip").strip();
        final CommandSender sender = sender(context);
        final Messages messages = this.plugin.messages();
        final Optional<InetAddress> address = Addresses.parseLiteral(input);
        if (address.isEmpty()) {
            messages.send(sender, "command.invalid-ip", Placeholder.unparsed("input", input));
            return 0;
        }
        final NetworkInfo info = this.plugin.network().lookup(address.get());
        final String locale = messages.localeOf(sender);
        messages.send(
                sender,
                "command.lookup",
                Placeholder.unparsed("ip", address.get().getHostAddress()),
                Placeholder.component("category", messages.render(locale, Messages.categoryKey(info.category()))),
                Placeholder.unparsed("asn", Integer.toString(info.asn())),
                Placeholder.unparsed("org", Objects.requireNonNullElse(info.organization(), "")));
        return Command.SINGLE_SUCCESS;
    }

    private static CommandSender sender(final CommandContext<CommandSourceStack> context) {
        return context.getSource().getSender();
    }

    private static Predicate<CommandSourceStack> permission(final String node) {
        return source -> source.getSender().hasPermission(node);
    }
}
