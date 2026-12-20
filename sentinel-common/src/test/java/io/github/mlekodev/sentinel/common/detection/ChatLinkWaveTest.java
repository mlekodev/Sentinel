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

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ChatLinkWaveTest {

    private static Set<UUID> wave(final List<String> messages) {
        final ChatClusterDetector detector = new ChatClusterDetector(3, Duration.ofSeconds(20));
        final Instant now = Instant.now();
        Set<UUID> result = Set.of();
        for (int i = 0; i < messages.size(); i++) {
            result = detector.observe(UUID.randomUUID(), messages.get(i), now.plusSeconds(i));
        }
        return result;
    }

    @Test
    void longRandomSuffixesDoNotHideAWave() {
        assertThat(wave(List.of(
                        "Purpleproxy najlepsze!! dc.gg/askfkasfka | xQ7fP2kL",
                        "Purpleproxy najlepsze!! dc.gg/askfkasfka | Mn4tZ8wR",
                        "Purpleproxy najlepsze!! dc.gg/askfkasfka | aB9cD3eF")))
                .hasSize(3);
    }

    @Test
    void differentInvitesAndTextsStillFormAWave() {
        assertThat(wave(List.of(
                        "wbijajcie discord.gg/aK3fQz9", "najlepsze proxy dc.gg/Zx81pQ", "tanio!! discord.gg/Lm2Rt7")))
                .hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "discord . gg / abc",
                "discord(dot)gg/abc",
                "d i s c o r d . g g / abc",
                "ｄｉｓｃｏｒｄ．ｇｇ/abc",
                "disc\u200Bord.gg/abc",
                "discord [.] gg/abc"
            })
    void hiddenInvitesAreFound(final String message) {
        assertThat(LinkExtractor.extract("proxy " + message).targets()).containsExactly("discord");
    }

    @Test
    void lookAlikeLettersAndSubdomainsPointToOneSite() {
        assertThat(LinkExtractor.extract("kupuj purpleprоxy.net").targets()).containsExactly("purpleproxy.net");
        assertThat(LinkExtractor.extract("www.shop.purpleproxy.net/x").targets())
                .containsExactly("purpleproxy.net");
        assertThat(LinkExtractor.extract("graj na 51.75.12.3").targets()).containsExactly("51.75.12.3");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "fajnie. co tam",
                "mam 3.5 serca",
                "wersja 1.20.6 jest spoko",
                "no. to gramy dalej",
                "ok. idę spać"
            })
    void ordinarySentencesHaveNoLinks(final String message) {
        assertThat(LinkExtractor.extract(message).targets()).isEmpty();
    }

    @Test
    void sharingAPopularSiteIsNotAWave() {
        assertThat(wave(List.of(
                        "zobaczcie youtube.com/watch?v=abc",
                        "lol youtube.com/watch?v=xyz jakie dobre",
                        "a to znacie youtube.com/watch?v=qwe")))
                .isEmpty();
    }

    @Test
    void normalChatIsNotAWave() {
        assertThat(wave(List.of(
                        "siema, ktos chce isc na kopalnie?",
                        "hej, macie moze jakies jedzenie",
                        "lol ten creeper wysadzil mi dom")))
                .isEmpty();
        assertThat(wave(List.of("mam 64 diaxy", "mam 32 zelaza", "mam 12 golda")))
                .isEmpty();
    }
}
