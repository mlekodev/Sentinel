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
package io.github.mlekodev.sentinel.common.detection;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NicknameDetectorTest {

    private final NicknameDetector detector = new NicknameDetector(200, 3);

    @Test
    void flagsAGeneratedSeries() {
        final List<UUID> bots = new ArrayList<>();
        NicknameDetector.Result last = null;
        for (final String name : List.of("Bot_1234", "Bot_5521", "Bot_9013")) {
            final UUID id = UUID.randomUUID();
            bots.add(id);
            last = detector.observe(id, name);
        }
        assertThat(last.risk()).isEqualTo(NicknameDetector.SERIES_RISK);
        assertThat(last.reasons()).contains("name-series");
        assertThat(last.series()).containsExactlyInAnyOrderElementsOf(bots);
    }

    @Test
    void flagsABurstOfRandomNames() {
        NicknameDetector.Result last = null;
        for (final String name : List.of("xQzKpvbR", "mTrkWqzL", "pLbnRtkS", "vWxzQmrN")) {
            last = detector.observe(UUID.randomUUID(), name);
        }
        assertThat(last.reasons()).contains("random-name-burst");
        assertThat(last.series()).hasSize(4);
    }

    @Test
    void ordinaryNamesStayClean() {
        final List<String> names = List.of(
                "Notch",
                "jeb_",
                "Dinnerbone",
                "xX_Gamer_Xx",
                "Steve2010",
                "MinecraftKid",
                "Strzelec",
                "Szczepan",
                "Kasia_07",
                "ProBuilder",
                "creeper4life",
                "TheRealAlex",
                "Player839",
                "Wojtek2012",
                "LunaMoon");
        for (final String name : names) {
            assertThat(detector.observe(UUID.randomUUID(), name).risk())
                    .as(name)
                    .isZero();
        }
    }

    @Test
    void oneRandomNameStaysBelowAlerts() {
        final NicknameDetector.Result result = detector.observe(UUID.randomUUID(), "xQzKpvbR");
        assertThat(result.risk()).isEqualTo(NicknameDetector.RANDOM_RISK).isLessThan(0.6);
        assertThat(result.series()).isEmpty();
    }

    @Test
    void sameShapeWithoutSharedAffixIsNotASeries() {
        for (final String name : List.of("Anna2010", "Kuba2011", "Olek2012")) {
            assertThat(detector.observe(UUID.randomUUID(), name).risk())
                    .as(name)
                    .isZero();
        }
    }

    @Test
    void oldJoinsFallOutOfTheWindow() {
        final NicknameDetector small = new NicknameDetector(2, 3);
        small.observe(UUID.randomUUID(), "Bot_1111");
        small.observe(UUID.randomUUID(), "Steve");
        small.observe(UUID.randomUUID(), "Alex");
        small.observe(UUID.randomUUID(), "Bot_2222");
        assertThat(small.observe(UUID.randomUUID(), "Bot_3333").risk()).isZero();
    }

    @Test
    void shapesNames() {
        assertThat(NicknameDetector.shape("Bot_12a")).isEqualTo("Aaa_99a");
        assertThat(NicknameDetector.coarse("Aaa_99a")).isEqualTo("aaa_99a");
    }
}
