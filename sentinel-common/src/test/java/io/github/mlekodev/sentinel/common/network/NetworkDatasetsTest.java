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
package io.github.mlekodev.sentinel.common.network;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mlekodev.sentinel.api.network.NetworkCategory;
import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NetworkDatasetsTest {

    private static final String IP2ASN = String.join(
            "\n",
            "1.0.0.0\t1.0.0.255\t13335\tUS\tCLOUDFLARENET - Cloudflare, Inc.",
            "5.0.0.0\t5.0.255.255\t64500\tPL\tEXAMPLE-ISP - Example Broadband",
            "6.0.0.0\t6.0.255.255\t64501\tDE\tEXAMPLE-HOST - Example Hosting GmbH",
            "7.0.0.0\t7.0.255.255\t0\tNone\tNot routed",
            "malformed line",
            "2001:db8::\t2001:db8:ffff:ffff:ffff:ffff:ffff:ffff\t64502\tPL\tEXAMPLE-MOBILE - Example Mobile",
            "");

    @TempDir
    static Path dir;

    private static NetworkDatabase database;

    @BeforeAll
    static void writeDatasets() throws IOException {
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(dir.resolve(NetworkDatasets.IP2ASN)))) {
            out.write(IP2ASN.getBytes(StandardCharsets.UTF_8));
        }
        Files.writeString(dir.resolve(NetworkDatasets.DATACENTER), "# comment\n5.0.1.0/24\nbogus\n");
        Files.writeString(dir.resolve(NetworkDatasets.VPN), "5.0.2.0/24\n");
        Files.writeString(dir.resolve(NetworkDatasets.TOR), "5.0.3.7\n");
        database = NetworkDatasets.load(dir, new AsnClassifier(Map.of(13335, NetworkCategory.HOSTING)));
    }

    @Test
    void classifiesEverySource() {
        assertThat(lookup("1.0.0.1").category()).isEqualTo(NetworkCategory.HOSTING);
        assertThat(lookup("5.0.1.9").category()).isEqualTo(NetworkCategory.HOSTING);
        assertThat(lookup("5.0.2.1").category()).isEqualTo(NetworkCategory.VPN);
        assertThat(lookup("5.0.3.7").category()).isEqualTo(NetworkCategory.TOR);
        assertThat(lookup("6.0.0.1").category()).isEqualTo(NetworkCategory.HOSTING);
        assertThat(lookup("2001:db8::1").category()).isEqualTo(NetworkCategory.MOBILE);
    }

    @Test
    void reportsAsnDetailsForResidentialAddresses() {
        assertThat(lookup("5.0.0.1"))
                .isEqualTo(
                        new NetworkInfo(NetworkCategory.RESIDENTIAL, 64500, "EXAMPLE-ISP - Example Broadband", "PL"));
    }

    @Test
    void keepsAsnDetailsWhenAListOverridesTheCategory() {
        assertThat(lookup("5.0.1.9").asn()).isEqualTo(64500);
    }

    @Test
    void unroutedAndUnknownSpaceIsUnknown() {
        assertThat(lookup("7.0.0.1")).isEqualTo(NetworkInfo.UNKNOWN);
        assertThat(lookup("8.8.8.8")).isEqualTo(NetworkInfo.UNKNOWN);
    }

    @Test
    void missingFilesGiveAnEmptyDatabase(@TempDir final Path empty) throws IOException {
        final NetworkDatabase none = NetworkDatasets.load(empty, new AsnClassifier(Map.of()));
        assertThat(none.lookup(Addresses.parseLiteral("5.0.0.1").orElseThrow())).isEqualTo(NetworkInfo.UNKNOWN);
    }

    private static NetworkInfo lookup(final String literal) {
        return database.lookup(Addresses.parseLiteral(literal).orElseThrow());
    }
}
