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

    @Test
    void similarNamesOfRealPlayersAreNotASeries() {
        for (final List<String> names : List.of(
                List.of("Kuba_PL", "Maja_PL", "Olek_PL"),
                List.of("Kacper12", "Kacper07", "Kacper99"),
                List.of("xXDarekXx", "xXMarekXx", "xXJarekXx"),
                List.of("Marcin", "Marian", "Marlon"))) {
            for (final String name : names) {
                assertThat(detector.observe(UUID.randomUUID(), name).risk())
                        .as(name)
                        .isZero();
            }
        }
    }

    @Test
    void joinsMinutesApartAreNotASeries() {
        final java.time.Instant start = java.time.Instant.parse("2026-01-01T00:00:00Z");
        for (int i = 0; i < 5; i++) {
            assertThat(detector.observe(UUID.randomUUID(), "Bot_123" + i, start.plusSeconds(61L * i))
                            .risk())
                    .isZero();
        }
    }

    @Test
    void flagsGeneratedPatterns() {
        for (final List<String> names : List.of(
                List.of("liproxy1", "liproxy2", "liproxy3"),
                List.of("liproxy9", "liproxy11", "liproxy10"),
                List.of("liproxy_rUT", "liproxy_ogO", "liproxy_kWz"),
                List.of("liproxyrUT", "liproxyogO", "liproxykWz"),
                List.of("83749201", "19384756", "55820174", "90127364"),
                List.of("a8f3k2q9", "z1x7c4v2", "p0o9i8u7", "m3n5b6v1"))) {
            final NicknameDetector fresh = new NicknameDetector(200, 3);
            NicknameDetector.Result last = null;
            for (final String name : names) {
                last = fresh.observe(UUID.randomUUID(), name);
            }
            assertThat(last.risk()).as(names.toString()).isEqualTo(NicknameDetector.SERIES_RISK);
            assertThat(last.series()).as(names.toString()).hasSize(names.size());
        }
    }

    @Test
    void namesWithACommonWordAreNotGenerated() {
        for (final List<String> names : List.of(
                List.of("Mateusz1", "Mateusz5", "Mateusz9"),
                List.of("Team_Kuba", "Team_Maja", "Team_Olek"),
                List.of("ProGamer", "ProMiner", "ProKiller"),
                List.of("DarkAngel", "DarkKnight", "DarkWolf"),
                List.of("Kuba2010", "Maja2011", "Olek2012"))) {
            final NicknameDetector fresh = new NicknameDetector(200, 3);
            for (final String name : names) {
                assertThat(fresh.observe(UUID.randomUUID(), name).risk())
                        .as(name)
                        .isZero();
            }
        }
    }
}
