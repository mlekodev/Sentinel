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

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BanListTest {

    private static final Instant NOW = Instant.parse("2026-12-21T12:00:00Z");

    @Test
    void bansSurviveReload(@TempDir final Path directory) throws Exception {
        final Path file = directory.resolve("bans.tsv");
        final UUID account = UUID.randomUUID();
        final InetAddress address = InetAddress.getByName("203.0.113.7");
        final BanList bans = new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC));
        bans.ban(account, null, "chat-wave", "Bot_One");
        bans.ban(address, null, "chat\twave", "Bot_One");

        final BanList reloaded = new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC));
        reloaded.load();

        assertThat(reloaded.isBanned(account)).isTrue();
        assertThat(reloaded.isBanned(address)).isTrue();
        assertThat(reloaded.isBanned(UUID.randomUUID())).isFalse();
    }

    @Test
    void temporaryBansExpire(@TempDir final Path directory) throws Exception {
        final Path file = directory.resolve("bans.tsv");
        final UUID account = UUID.randomUUID();
        new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC)).ban(account, Duration.ofMinutes(30), "nickname", "Bot_One");

        final BanList later = new BanList(file, Clock.fixed(NOW.plus(Duration.ofHours(1)), ZoneOffset.UTC));
        later.load();

        assertThat(later.isBanned(account)).isFalse();
    }

    @Test
    void skipsMalformedLines(@TempDir final Path directory) throws Exception {
        final Path file = directory.resolve("bans.tsv");
        Files.writeString(file, "garbage\nip\t198.51.100.1\tnot-a-number\tx\nip\t198.51.100.2\t0\tok\n");

        final BanList bans = new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC));
        bans.load();

        assertThat(bans.isBanned(InetAddress.getByName("198.51.100.1"))).isFalse();
        assertThat(bans.isBanned(InetAddress.getByName("198.51.100.2"))).isTrue();
    }

    @Test
    void ipv6BansCoverTheWholeSlash64(@TempDir final Path directory) throws Exception {
        final BanList bans = new BanList(directory.resolve("bans.tsv"), Clock.fixed(NOW, ZoneOffset.UTC));
        bans.ban(java.net.InetAddress.getByName("2001:db8:1:2::5"), null, "bot", "Bot_One");
        assertThat(bans.isBanned(java.net.InetAddress.getByName("2001:db8:1:2:ffff::9")))
                .isTrue();
        assertThat(bans.isBanned(java.net.InetAddress.getByName("2001:db8:1:3::5")))
                .isFalse();
        assertThat(BanList.addressKey(java.net.InetAddress.getByName("203.0.113.4")))
                .isEqualTo("203.0.113.4");
    }

    @Test
    void honoursIpv6EntriesSavedAsFullAddresses(@TempDir final Path directory) throws Exception {
        final Path file = directory.resolve("bans.tsv");
        final java.net.InetAddress address = java.net.InetAddress.getByName("2001:db8::7");
        java.nio.file.Files.writeString(file, "ip\t" + address.getHostAddress() + "\t0\told\n");
        final BanList bans = new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC));
        bans.load();
        assertThat(bans.isBanned(address)).isTrue();
    }

    @Test
    void unbansByPlayerNameAndByAddress(@TempDir final Path directory) throws Exception {
        final Path file = directory.resolve("bans.tsv");
        final UUID account = UUID.randomUUID();
        final InetAddress first = InetAddress.getByName("2001:db8:1:2::5");
        final InetAddress second = InetAddress.getByName("2001:db8:7:7::5");
        final BanList bans = new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC));
        bans.ban(account, null, "nickname", "Bot_One");
        bans.ban(first, null, "nickname", "Bot_One");
        bans.ban(second, null, "nickname", "Bot_Two");

        final BanList reloaded = new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC));
        reloaded.load();
        assertThat(reloaded.isForgiven("Bot_One")).isFalse();
        assertThat(reloaded.unban("bot_one")).isTrue();
        assertThat(reloaded.isForgiven("Bot_One")).isTrue();
        assertThat(reloaded.unban("bot_one")).isFalse();
        assertThat(reloaded.isBanned(account)).isFalse();
        assertThat(reloaded.isBanned(first)).isFalse();
        assertThat(reloaded.isBanned(second)).isTrue();
        assertThat(reloaded.unban(InetAddress.getByName("2001:db8:7:7::99"))).isTrue();

        final BanList again = new BanList(file, Clock.fixed(NOW, ZoneOffset.UTC));
        again.load();
        assertThat(again.isBanned(second)).isFalse();
    }
}
