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
package io.github.mlekodev.sentinel.common.limbo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigurationFingerprintTest {

    private static final int MODERN = ConfigurationFingerprint.PROTOCOL_1_20_5;

    @Test
    void vanillaLikeClientHasNoRisk() {
        final ConfigurationFingerprint print = new ConfigurationFingerprint();
        print.onBrand("vanilla");
        print.onKnownPacksRequested();
        print.onKnownPacks(List.of("minecraft:core"));
        assertThat(print.evaluate(MODERN)).isEqualTo(ConfigurationFingerprint.Evaluation.NONE);
    }

    @Test
    void botWithoutBrandAndWithEmptyPacksExceedsTheRejectThreshold() {
        final ConfigurationFingerprint print = new ConfigurationFingerprint();
        print.onKnownPacksRequested();
        print.onKnownPacks(List.of());
        final var evaluation = print.evaluate(MODERN);
        assertThat(evaluation.risk().value()).isCloseTo(0.84, within(1e-9)).isGreaterThan(0.8);
        assertThat(evaluation.reasons())
                .containsExactly("configuration-fingerprint:no-brand", "configuration-fingerprint:empty-known-packs");
    }

    @Test
    void oneSignalAloneStaysBelowTheRejectThreshold() {
        final ConfigurationFingerprint print = new ConfigurationFingerprint();
        print.onKnownPacksRequested();
        print.onKnownPacks(List.of("minecraft:core"));
        assertThat(print.evaluate(MODERN).risk().value()).isLessThan(0.8);
    }

    @Test
    void olderProtocolsAreNotJudgedOnFeaturesTheyLack() {
        final ConfigurationFingerprint print = new ConfigurationFingerprint();
        print.onKnownPacksRequested();
        assertThat(print.evaluate(ConfigurationFingerprint.PROTOCOL_1_20_2 - 1)
                        .risk()
                        .value())
                .isZero();
        assertThat(print.evaluate(ConfigurationFingerprint.PROTOCOL_1_20_2).reasons())
                .containsExactly("configuration-fingerprint:no-brand");
    }

    @Test
    void onlyTheFirstKnownPacksAnswerCounts() {
        final ConfigurationFingerprint print = new ConfigurationFingerprint();
        print.onBrand("vanilla");
        print.onKnownPacksRequested();
        print.onKnownPacks(List.of("minecraft:core"));
        print.onKnownPacks(List.of());
        assertThat(print.evaluate(MODERN).risk().value()).isZero();
    }

    @Test
    void decodesVarIntPrefixedBrand() {
        final byte[] brand = "vanilla".getBytes(StandardCharsets.UTF_8);
        final byte[] payload = new byte[brand.length + 1];
        payload[0] = (byte) brand.length;
        System.arraycopy(brand, 0, payload, 1, brand.length);
        assertThat(ConfigurationFingerprint.decodeBrand(payload)).isEqualTo("vanilla");
    }

    @Test
    void rejectsMalformedBrandPayloads() {
        assertThat(ConfigurationFingerprint.decodeBrand(new byte[0])).isNull();
        assertThat(ConfigurationFingerprint.decodeBrand(new byte[] {5, 'a'})).isNull();
        assertThat(ConfigurationFingerprint.decodeBrand(
                        new byte[] {(byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80}))
                .isNull();
    }
}
