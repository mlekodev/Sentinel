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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChatClusterDetectorTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private final ChatClusterDetector detector = new ChatClusterDetector(3, Duration.ofSeconds(20));

    @Test
    void flagsABotWaveWithSmallVariations() {
        final UUID a = UUID.randomUUID();
        final UUID b = UUID.randomUUID();
        final UUID c = UUID.randomUUID();
        assertThat(detector.observe(a, "join my server at example dot com for free ranks", T0))
                .isEmpty();
        assertThat(detector.observe(b, "JOIN MY SERVER at example dot com for FREE ranks!!", T0.plusSeconds(1)))
                .isEmpty();
        final Set<UUID> cluster =
                detector.observe(c, "j0in my s3rver at examp1e dot com for free ranks xk7", T0.plusSeconds(2));
        assertThat(cluster).containsExactlyInAnyOrder(a, b, c);
    }

    @Test
    void ignoresNormalConversation() {
        final String[] lines = {
            "hey anyone want to trade diamonds", "where is the spawn shop", "lol i just died in lava",
            "can someone help me build a house", "what version is this server", "gg that was a good fight",
        };
        for (int i = 0; i < lines.length; i++) {
            assertThat(detector.observe(UUID.randomUUID(), lines[i], T0.plusSeconds(i)))
                    .isEmpty();
        }
    }

    @Test
    void oneSpammerAloneIsNotACluster() {
        final UUID spammer = UUID.randomUUID();
        for (int i = 0; i < 10; i++) {
            assertThat(detector.observe(spammer, "buy cheap coins on my website now", T0.plusSeconds(i)))
                    .isEmpty();
        }
    }

    @Test
    void shortGreetingsAreNeverClustered() {
        for (int i = 0; i < 10; i++) {
            assertThat(detector.observe(UUID.randomUUID(), "hi", T0.plusSeconds(i)))
                    .isEmpty();
        }
    }

    @Test
    void forgetsMessagesOutsideTheWindow() {
        detector.observe(UUID.randomUUID(), "free ranks at example dot com", T0);
        detector.observe(UUID.randomUUID(), "free ranks at example dot com", T0.plusSeconds(1));
        assertThat(detector.observe(UUID.randomUUID(), "free ranks at example dot com", T0.plusSeconds(30)))
                .isEmpty();
    }

    @Test
    void normalizesSwapsAndRepeats() {
        assertThat(ChatClusterDetector.normalize("FR33  R4NKS!!! @ 3x4mpl3")).isEqualTo("freranksaexampie");
        assertThat(ChatClusterDetector.levenshtein("kitten", "sitting")).isEqualTo(3);
    }

    @Test
    void commonShortPhrasesAreNeverClustered() {
        for (final String phrase : new String[] {"dzień dobry", "siemanko", "hello everyone", "happy birthday!"}) {
            for (int i = 0; i < 5; i++) {
                assertThat(detector.observe(UUID.randomUUID(), phrase, T0.plusSeconds(i)))
                        .as(phrase)
                        .isEmpty();
            }
        }
    }

    @Test
    void shortMessagesWithTheSameLinkStillCluster() {
        detector.observe(UUID.randomUUID(), "play.evil-server.net", T0);
        detector.observe(UUID.randomUUID(), "go play.evil-server.net", T0.plusSeconds(1));
        assertThat(detector.observe(UUID.randomUUID(), "play.evil-server.net!", T0.plusSeconds(2)))
                .hasSize(3);
    }
}
