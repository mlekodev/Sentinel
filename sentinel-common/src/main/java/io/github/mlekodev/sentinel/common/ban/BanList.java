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
package io.github.mlekodev.sentinel.common.ban;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * Sentinel's own ban list, for platforms without one (Velocity). Accounts and addresses are banned on this
 * server only and kept in a small tab-separated file: {@code kind, key, until (epoch ms or 0), reason, player}.
 * The player name is missing in files written by older versions.
 */
public final class BanList {

    private record Entry(long untilMillis, String reason, String player) {

        boolean active(final Instant now) {
            return this.untilMillis == 0 || now.toEpochMilli() < this.untilMillis;
        }
    }

    private static final String ACCOUNT = "account";
    private static final String ADDRESS = "ip";

    private final Path file;
    private final Clock clock;
    private final Map<String, Entry> accounts = new ConcurrentHashMap<>();
    private final Map<String, Entry> addresses = new ConcurrentHashMap<>();
    /** Lower-case names staff unbanned since the start; kept in memory only. */
    private final Set<String> forgiven = ConcurrentHashMap.newKeySet();

    public BanList(final Path file, final Clock clock) {
        this.file = file;
        this.clock = clock;
    }

    /** Reads the file, skipping malformed lines; a missing file is an empty list. */
    public synchronized void load() throws IOException {
        this.accounts.clear();
        this.addresses.clear();
        if (Files.notExists(this.file)) {
            return;
        }
        for (final String line : Files.readAllLines(this.file, StandardCharsets.UTF_8)) {
            final String[] parts = line.split("\t", 5);
            if (parts.length < 4) {
                continue;
            }
            final long until;
            try {
                until = Long.parseLong(parts[2]);
            } catch (final NumberFormatException ignored) {
                continue;
            }
            final Entry entry = new Entry(until, parts[3], parts.length > 4 ? parts[4] : "");
            switch (parts[0]) {
                case ACCOUNT -> this.accounts.put(parts[1].toLowerCase(Locale.ROOT), entry);
                case ADDRESS -> this.addresses.put(parts[1], entry);
                default -> {}
            }
        }
    }

    public boolean isBanned(final UUID account) {
        return active(this.accounts, account.toString());
    }

    /** IPv4 by address; IPv6 by its /64, so a bot rotating inside its prefix stays banned. */
    public boolean isBanned(final InetAddress address) {
        // Entries saved before /64 keys existed hold the full IPv6 address.
        return active(this.addresses, addressKey(address)) || active(this.addresses, address.getHostAddress());
    }

    /** @param length {@code null} for a permanent ban */
    public void ban(final UUID account, final @Nullable Duration length, final String reason, final String player)
            throws IOException {
        put(this.accounts, account.toString(), length, reason, player);
    }

    /** @param length {@code null} for a permanent ban */
    public void ban(
            final InetAddress address, final @Nullable Duration length, final String reason, final String player)
            throws IOException {
        put(this.addresses, addressKey(address), length, reason, player);
    }

    /** Lifts every ban made because of {@code player}, account and address; returns whether there was one. */
    public synchronized boolean unban(final String player) throws IOException {
        this.forgiven.add(player.toLowerCase(Locale.ROOT));
        final boolean account =
                this.accounts.values().removeIf(entry -> entry.player().equalsIgnoreCase(player));
        final boolean address =
                this.addresses.values().removeIf(entry -> entry.player().equalsIgnoreCase(player));
        if (account || address) {
            save();
        }
        return account || address;
    }

    /** Whether staff unbanned {@code player} since the start, so a similar name must not ban them again. */
    public boolean isForgiven(final String player) {
        return this.forgiven.contains(player.toLowerCase(Locale.ROOT));
    }

    /** Lifts the ban on {@code address}, for IPv6 on its whole /64; returns whether there was one. */
    public synchronized boolean unban(final InetAddress address) throws IOException {
        final boolean current = this.addresses.remove(addressKey(address)) != null;
        final boolean old = this.addresses.remove(address.getHostAddress()) != null;
        if (current || old) {
            save();
        }
        return current || old;
    }

    /**
     * The key an address is banned under: the address itself for IPv4, its /64 prefix for IPv6. One IPv6 customer
     * usually gets a whole /64 and can pick any address in it, so banning a single one stops nothing.
     */
    public static String addressKey(final InetAddress address) {
        final byte[] bytes = address.getAddress();
        if (bytes.length != 16) {
            return address.getHostAddress();
        }
        final StringBuilder key = new StringBuilder();
        for (int i = 0; i < 8; i += 2) {
            key.append(Integer.toHexString(((bytes[i] & 0xFF) << 8) | (bytes[i + 1] & 0xFF)))
                    .append(':');
        }
        return key.append(":/64").toString();
    }

    private boolean active(final Map<String, Entry> entries, final String key) {
        final Entry entry = entries.get(key);
        return entry != null && entry.active(this.clock.instant());
    }

    private synchronized void put(
            final Map<String, Entry> entries,
            final String key,
            final @Nullable Duration length,
            final String reason,
            final String player)
            throws IOException {
        final long until =
                length == null ? 0 : this.clock.instant().plus(length).toEpochMilli();
        entries.put(key, new Entry(until, reason.replace('\t', ' ').replace('\n', ' '), player));
        save();
    }

    /** Writes every active entry atomically; expired ones are dropped. */
    private void save() throws IOException {
        final Instant now = this.clock.instant();
        final List<String> lines = new ArrayList<>();
        this.accounts.forEach((key, entry) -> {
            if (entry.active(now)) {
                lines.add(String.join(
                        "\t", ACCOUNT, key, Long.toString(entry.untilMillis()), entry.reason(), entry.player()));
            }
        });
        this.addresses.forEach((key, entry) -> {
            if (entry.active(now)) {
                lines.add(String.join(
                        "\t", ADDRESS, key, Long.toString(entry.untilMillis()), entry.reason(), entry.player()));
            }
        });
        final Path parent = this.file.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        final Path temp = Files.createTempFile(parent, "bans", ".part");
        try {
            Files.write(temp, lines, StandardCharsets.UTF_8);
            Files.move(temp, this.file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
