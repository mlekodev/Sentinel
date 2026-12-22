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

import io.github.mlekodev.sentinel.api.risk.RiskScore;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Passive check of what a client sends during the configuration phase.
 *
 * <p>Vanilla clients announce their brand during configuration (since 1.20.2) and answer the
 * known-packs request with at least {@code minecraft:core} (since 1.20.5). Many bot frameworks
 * send the brand only after joining and answer the request with an empty list. Neither depends
 * on latency, so a lagging player is never affected. Each signal alone stays below the default
 * reject threshold; both together exceed it.
 */
public final class ConfigurationFingerprint {

    /** Stable id, usable in {@code limbo.disabled-checks}. */
    public static final String ID = "configuration-fingerprint";

    /** Protocol of 1.9, the first client that confirms teleports. */
    public static final int PROTOCOL_1_9 = 107;
    /** Protocol of 1.20.2, which introduced the configuration phase. */
    public static final int PROTOCOL_1_20_2 = 764;
    /** Protocol of 1.20.5, which introduced known packs. */
    public static final int PROTOCOL_1_20_5 = 766;

    static final double SIGNAL_RISK = 0.6;

    /**
     * @param risk combined risk of all signals
     * @param reasons flagged signals as {@code configuration-fingerprint:<signal>}
     */
    public record Evaluation(RiskScore risk, List<String> reasons) {

        public static final Evaluation NONE = new Evaluation(RiskScore.NONE, List.of());

        public Evaluation {
            reasons = List.copyOf(reasons);
        }
    }

    private @Nullable String brand;
    private boolean knownPacksRequested;
    private boolean knownPacksAnswered;
    private boolean knownPacksEmpty;

    public void onBrand(final String value) {
        if (this.brand == null) {
            this.brand = value;
        }
    }

    public void onKnownPacksRequested() {
        this.knownPacksRequested = true;
    }

    /** Records the first answer only; Sentinel's replay triggers a second one. */
    public void onKnownPacks(final List<String> packs) {
        if (!this.knownPacksAnswered) {
            this.knownPacksAnswered = true;
            this.knownPacksEmpty = packs.isEmpty();
        }
    }

    public @Nullable String brand() {
        return this.brand;
    }

    public Evaluation evaluate(final int protocolVersion) {
        RiskScore risk = RiskScore.NONE;
        final List<String> reasons = new ArrayList<>();
        if (protocolVersion >= PROTOCOL_1_20_2 && (this.brand == null || this.brand.isBlank())) {
            risk = risk.combine(RiskScore.of(SIGNAL_RISK));
            reasons.add(ID + ":no-brand");
        }
        if (protocolVersion >= PROTOCOL_1_20_5
                && this.knownPacksRequested
                && (!this.knownPacksAnswered || this.knownPacksEmpty)) {
            risk = risk.combine(RiskScore.of(SIGNAL_RISK));
            reasons.add(ID + ":empty-known-packs");
        }
        return new Evaluation(risk, reasons);
    }

    /**
     * Decodes a {@code minecraft:brand} payload: a VarInt length followed by UTF-8 bytes.
     *
     * @return the brand, or {@code null} if the payload is malformed
     */
    public static @Nullable String decodeBrand(final byte[] data) {
        int length = 0;
        int index = 0;
        for (int shift = 0; ; shift += 7) {
            if (index >= data.length || shift > 28) {
                return null;
            }
            final byte current = data[index++];
            length |= (current & 0x7F) << shift;
            if ((current & 0x80) == 0) {
                break;
            }
        }
        if (length < 0 || length > 256 || index + length > data.length) {
            return null;
        }
        return new String(data, index, length, StandardCharsets.UTF_8);
    }
}
