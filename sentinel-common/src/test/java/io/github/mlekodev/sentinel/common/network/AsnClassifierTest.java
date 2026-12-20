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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mlekodev.sentinel.api.network.NetworkCategory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AsnClassifierTest {

    private final AsnClassifier classifier = new AsnClassifier(Map.of(16509, NetworkCategory.HOSTING));

    @Test
    void curatedListWinsOverTheName() {
        assertThat(this.classifier.classify(16509, "AMAZON-02 - Amazon.com, Inc."))
                .isEqualTo(NetworkCategory.HOSTING);
    }

    @Test
    void classifiesByKeywords() {
        assertThat(this.classifier.classify(1, "EXAMPLE - Example Hosting GmbH"))
                .isEqualTo(NetworkCategory.HOSTING);
        assertThat(this.classifier.classify(2, "NORDVPN-AS")).isEqualTo(NetworkCategory.VPN);
        assertThat(this.classifier.classify(3, "TMOBILE - T-Mobile USA, Inc.")).isEqualTo(NetworkCategory.MOBILE);
        assertThat(this.classifier.classify(4, "ACME-CLOUD - Acme Cloud Services"))
                .isEqualTo(NetworkCategory.HOSTING);
    }

    @Test
    void anythingElseIsResidential() {
        assertThat(this.classifier.classify(5, "COMCAST-7922 - Comcast Cable Communications"))
                .isEqualTo(NetworkCategory.RESIDENTIAL);
        assertThat(this.classifier.classify(6, "CLOUDFLARENET - Cloudflare, Inc."))
                .as("no word match inside 'CLOUDFLARENET'")
                .isEqualTo(NetworkCategory.RESIDENTIAL);
        assertThat(this.classifier.classify(7, null)).isEqualTo(NetworkCategory.RESIDENTIAL);
    }

    @Test
    void bundledListLoads() throws IOException {
        try (var in = AsnClassifier.class.getResourceAsStream("/network/asns.txt")) {
            final AsnClassifier bundled = AsnClassifier.load(in);
            assertThat(bundled.curatedCount()).isGreaterThan(20);
            assertThat(bundled.classify(13335, "CLOUDFLARENET")).isEqualTo(NetworkCategory.HOSTING);
        }
    }

    @Test
    void rejectsMalformedLines() {
        final var input = new ByteArrayInputStream("AS1 hosting\nnot a line\n".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> AsnClassifier.load(input))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("line 2");
    }
}
