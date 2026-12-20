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
import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MovementReplayDetectorTest {

    private final MovementReplayDetector detector = new MovementReplayDetector(200, 100, 0.97);

    /** A plausible walking pattern: smooth speed and turning changes, occasional jumps. */
    private static List<double[]> walk(final long seed, final int ticks) {
        final SplittableRandom random = new SplittableRandom(seed);
        final List<double[]> path = new ArrayList<>();
        double heading = random.nextDouble(360);
        double turn = 0;
        double speed = 0.2;
        int jump = 0;
        for (int t = 0; t < ticks; t++) {
            turn = turn * 0.9 + random.nextGaussian() * 2;
            heading += turn;
            speed = Math.clamp(speed + random.nextGaussian() * 0.02, 0.0, 0.28);
            if (jump == 0 && random.nextDouble() < 0.03) {
                jump = 12;
            }
            final double dy = jump > 6 ? 0.2 : jump > 0 ? -0.2 : 0;
            jump = Math.max(0, jump - 1);
            final double rad = Math.toRadians(heading);
            path.add(new double[] {-Math.sin(rad) * speed, dy, Math.cos(rad) * speed, turn, random.nextGaussian()});
        }
        return path;
    }

    private void feed(final UUID player, final double[] s) {
        detector.record(player, s[0], s[1], s[2], s[3], s[4]);
    }

    @Test
    void findsADelayedCopy() {
        final UUID leader = UUID.randomUUID();
        final UUID bot = UUID.randomUUID();
        final SplittableRandom noise = new SplittableRandom(9);
        final List<double[]> path = walk(1, 400);
        final int lag = 37;
        for (int t = 0; t < path.size(); t++) {
            feed(leader, path.get(t));
            if (t >= lag) {
                final double[] copied = path.get(t - lag).clone();
                for (int c = 0; c < copied.length; c++) {
                    copied[c] += noise.nextGaussian() * 0.001;
                }
                feed(bot, copied);
            } else {
                feed(bot, new double[5]);
            }
        }
        assertThat(detector.findLeaders(bot)).singleElement().satisfies(match -> {
            assertThat(match.leader()).isEqualTo(leader);
            assertThat(match.lagTicks()).isEqualTo(lag);
            assertThat(match.correlation()).isGreaterThan(0.99);
        });
    }

    @Test
    void independentPlayersDoNotMatch() {
        final List<UUID> players = new ArrayList<>();
        final List<List<double[]>> paths = new ArrayList<>();
        for (int p = 0; p < 20; p++) {
            players.add(UUID.randomUUID());
            paths.add(walk(100 + p, 400));
        }
        for (int t = 0; t < 400; t++) {
            for (int p = 0; p < players.size(); p++) {
                feed(players.get(p), paths.get(p).get(t));
            }
        }
        for (final UUID player : players) {
            assertThat(detector.findLeaders(player)).isEmpty();
        }
    }

    @Test
    void idlePlayersNeverMatch() {
        final UUID a = UUID.randomUUID();
        final UUID b = UUID.randomUUID();
        for (int t = 0; t < 400; t++) {
            feed(a, new double[5]);
            feed(b, new double[5]);
        }
        assertThat(detector.findLeaders(b)).isEmpty();
    }

    @Test
    void playersPushedTogetherWithoutTurningNeverMatch() {
        final UUID a = UUID.randomUUID();
        final UUID b = UUID.randomUUID();
        final SplittableRandom random = new SplittableRandom(5);
        for (int t = 0; t < 400; t++) {
            // An AFK water elevator: both drift the same way, nobody turns their head.
            final double dx = Math.sin(t / 7.0) * 0.1 + random.nextGaussian() * 0.01;
            final double dy = 0.2 + random.nextGaussian() * 0.02;
            feed(a, new double[] {dx, dy, 0.05, 0, 0});
            feed(b, new double[] {dx, dy, 0.05, 0, 0});
        }
        assertThat(detector.findLeaders(b)).isEmpty();
    }

    @Test
    void delaysBeyondTheSearchRangeAreMissed() {
        final UUID leader = UUID.randomUUID();
        final UUID bot = UUID.randomUUID();
        final List<double[]> path = walk(3, 600);
        final int lag = 150;
        for (int t = 0; t < path.size(); t++) {
            feed(leader, path.get(t));
            feed(bot, t >= lag ? path.get(t - lag) : new double[5]);
        }
        assertThat(detector.findLeaders(bot)).isEmpty();
    }

    @Test
    void removedPlayersAreForgotten() {
        final UUID leader = UUID.randomUUID();
        final UUID bot = UUID.randomUUID();
        final List<double[]> path = walk(4, 300);
        for (int t = 0; t < path.size(); t++) {
            feed(leader, path.get(t));
            feed(bot, t >= 10 ? path.get(t - 10) : new double[5]);
        }
        assertThat(detector.findLeaders(bot)).hasSize(1);
        detector.remove(leader);
        assertThat(detector.findLeaders(bot)).isEmpty();
    }
}
