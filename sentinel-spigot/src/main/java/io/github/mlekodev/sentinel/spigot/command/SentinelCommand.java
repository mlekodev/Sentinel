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
package io.github.mlekodev.sentinel.spigot.command;

import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import io.github.mlekodev.sentinel.common.network.Addresses;
import io.github.mlekodev.sentinel.spigot.SentinelPlugin;
import io.github.mlekodev.sentinel.spigot.message.Messages;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.BanEntry;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * {@code /sentinel}: status, reload, attack on|off, IP lookup, manual verification and unban.
 *
 * <p>A plain Bukkit command, declared in {@code plugin.yml}, so it works on every server from Spigot 1.8 up.
 */
public final class SentinelCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
            Arrays.asList("status", "reload", "attack", "lookup", "verify", "unban");

    private final SentinelPlugin plugin;

    public SentinelCommand(final SentinelPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            final CommandSender sender, final Command command, final String label, final String[] args) {
        if (!sender.hasPermission("sentinel.command")) {
            this.plugin.messages().send(sender, "command.no-permission");
            return true;
        }
        final String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status":
                status(sender);
                break;
            case "reload":
                if (allowed(sender, "sentinel.command.reload")) {
                    reload(sender);
                }
                break;
            case "attack":
                if (allowed(sender, "sentinel.command.attack")) {
                    if (args.length == 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
                        attack(args[1].equalsIgnoreCase("on"));
                    } else {
                        usage(sender, label + " attack <on|off>");
                    }
                }
                break;
            case "lookup":
                if (allowed(sender, "sentinel.command.lookup")) {
                    if (args.length >= 2) {
                        lookup(sender, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                    } else {
                        usage(sender, label + " lookup <ip>");
                    }
                }
                break;
            case "verify":
                if (allowed(sender, "sentinel.command.verify")) {
                    if (args.length == 2) {
                        verify(sender, args[1]);
                    } else {
                        usage(sender, label + " verify <player>");
                    }
                }
                break;
            case "unban":
                if (allowed(sender, "sentinel.command.unban")) {
                    if (args.length == 2) {
                        unban(sender, args[1]);
                    } else {
                        usage(sender, label + " unban <player|ip>");
                    }
                }
                break;
            default:
                usage(sender, label + " <" + String.join("|", SUBCOMMANDS) + ">");
                break;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(
            final CommandSender sender, final Command command, final String alias, final String[] args) {
        if (!sender.hasPermission("sentinel.command")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            final List<String> matches = new ArrayList<>();
            for (final String sub : SUBCOMMANDS) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))
                        && (sub.equals("status") || sender.hasPermission("sentinel.command." + sub))) {
                    matches.add(sub);
                }
            }
            return matches;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("attack")) {
            return filter(Arrays.asList("on", "off"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("verify")) {
            final List<String> names = new ArrayList<>();
            for (final Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            return filter(names, args[1]);
        }
        return Collections.emptyList();
    }

    private void status(final CommandSender sender) {
        final var stats = this.plugin.statistics();
        this.plugin
                .messages()
                .send(
                        sender,
                        "command.status",
                        Placeholder.unparsed(
                                "attack", this.plugin.attack().source().name()),
                        Placeholder.unparsed("verified", Long.toString(stats.verifiedLastMinute())),
                        Placeholder.unparsed("blocked", Long.toString(stats.blockedLastMinute())),
                        Placeholder.unparsed(
                                "limbo", Integer.toString(stats.inLimbo().get())));
    }

    private void reload(final CommandSender sender) {
        final long start = System.nanoTime();
        try {
            this.plugin.reload();
        } catch (final IOException exception) {
            this.plugin.slf4j().error("Reload failed", exception);
            return;
        }
        final long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();
        this.plugin.messages().send(sender, "command.reloaded", Placeholder.unparsed("ms", Long.toString(millis)));
    }

    private void attack(final boolean on) {
        this.plugin.attack().setManual(on);
        if (on) {
            // Captchas collected before the attack stop matching right away.
            this.plugin.captchaSeed().rotateNow();
        }
        this.plugin.messages().broadcast("sentinel.alerts", on ? "command.attack.enabled" : "command.attack.disabled");
    }

    @SuppressWarnings("deprecation") // getOfflinePlayer(String) is the only name lookup that exists on 1.8.
    private void verify(final CommandSender sender, final String name) {
        final Player online = Bukkit.getPlayerExact(name);
        final UUID id;
        if (online != null) {
            id = online.getUniqueId();
        } else {
            // Only players this server has seen; an unknown name would otherwise trigger a blocking web lookup.
            final OfflinePlayer cached = Bukkit.getOfflinePlayer(name);
            if (!cached.hasPlayedBefore()) {
                this.plugin.messages().send(sender, "command.unknown-player", Placeholder.unparsed("player", name));
                return;
            }
            id = cached.getUniqueId();
        }
        // One join without the limbo and captcha; later joins are verified again as usual.
        this.plugin.verified().grantPass(id);
        this.plugin.messages().send(sender, "command.verify", Placeholder.unparsed("player", name));
    }

    /** Lifts Sentinel's bans only; a ban made by staff or another plugin stays. */
    private void unban(final CommandSender sender, final String target) {
        final Optional<InetAddress> address = Addresses.parseLiteral(target);
        final BanList names = Bukkit.getBanList(BanList.Type.NAME);
        final BanList addresses = Bukkit.getBanList(BanList.Type.IP);
        boolean lifted = false;
        for (final BanEntry entry : addresses.getBanEntries()) {
            final String source = entry.getSource();
            final boolean matches = address.isPresent()
                    ? Addresses.parseLiteral(entry.getTarget())
                            .filter(banned -> sameKey(banned, address.get()))
                            .isPresent()
                    : endsWithName(source, target);
            if (matches && bySentinel(source)) {
                addresses.pardon(entry.getTarget());
                lifted = true;
            }
        }
        if (address.isEmpty()) {
            final BanEntry entry = names.getBanEntry(target);
            if (entry != null && bySentinel(entry.getSource())) {
                names.pardon(entry.getTarget());
                lifted = true;
            }
        }
        try {
            lifted |= address.isPresent()
                    ? this.plugin.prefixBans().unban(address.get())
                    : this.plugin.prefixBans().unban(target);
        } catch (final IOException exception) {
            this.plugin.slf4j().error("Could not save the IPv6 bans", exception);
        }
        this.plugin
                .messages()
                .send(sender, lifted ? "command.unban" : "command.not-banned", Placeholder.unparsed("target", target));
    }

    private static boolean bySentinel(final String source) {
        return source != null && source.startsWith("Sentinel (");
    }

    private static boolean endsWithName(final String source, final String name) {
        return source != null && source.toLowerCase(Locale.ROOT).endsWith(", " + name.toLowerCase(Locale.ROOT) + ")");
    }

    private static boolean sameKey(final InetAddress first, final InetAddress second) {
        return io.github.mlekodev.sentinel.common.ban.BanList.addressKey(first)
                .equals(io.github.mlekodev.sentinel.common.ban.BanList.addressKey(second));
    }

    private void lookup(final CommandSender sender, final String raw) {
        final String input = raw.strip();
        final Messages messages = this.plugin.messages();
        final Optional<InetAddress> address = Addresses.parseLiteral(input);
        if (address.isEmpty()) {
            messages.send(sender, "command.invalid-ip", Placeholder.unparsed("input", input));
            return;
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
    }

    private boolean allowed(final CommandSender sender, final String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        this.plugin.messages().send(sender, "command.no-permission");
        return false;
    }

    private void usage(final CommandSender sender, final String usage) {
        this.plugin.messages().send(sender, "command.usage", Placeholder.unparsed("usage", "/" + usage));
    }

    private static List<String> filter(final List<String> options, final String prefix) {
        final String lower = prefix.toLowerCase(Locale.ROOT);
        final List<String> matches = new ArrayList<>();
        for (final String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
