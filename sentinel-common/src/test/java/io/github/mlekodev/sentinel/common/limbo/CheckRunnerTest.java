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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.mlekodev.sentinel.api.check.Check;
import io.github.mlekodev.sentinel.api.check.CheckContext;
import io.github.mlekodev.sentinel.api.check.CheckResult;
import io.github.mlekodev.sentinel.api.check.CheckSession;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class CheckRunnerTest {

    private final List<String> started = new ArrayList<>();

    /** Finishes with {@code result} when it receives the packet equal to its id. */
    private Check check(final String id, final CheckResult result) {
        return new Check() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public Duration timeout() {
                return Duration.ofSeconds(1);
            }

            @Override
            public CheckSession start(final CheckContext context) {
                CheckRunnerTest.this.started.add(id);
                return new CheckSession() {
                    private CheckResult current = CheckResult.PENDING;

                    @Override
                    public boolean handle(final Object packet) {
                        if (packet.equals(id)) {
                            this.current = result;
                            return true;
                        }
                        return false;
                    }

                    @Override
                    public CheckResult result() {
                        return this.current;
                    }
                };
            }
        };
    }

    private static CheckContext context(final long seed) {
        final RandomGenerator random = new SplittableRandom(seed);
        return new CheckContext() {
            @Override
            public UUID uniqueId() {
                return new UUID(0, 0);
            }

            @Override
            public String username() {
                return "test";
            }

            @Override
            public InetSocketAddress address() {
                return InetSocketAddress.createUnresolved("127.0.0.1", 0);
            }

            @Override
            public int protocolVersion() {
                return 766;
            }

            @Override
            public RandomGenerator random() {
                return random;
            }

            @Override
            public void send(final Object packet) {}
        };
    }

    @Test
    void runsChecksOneAtATimeAndPassesWhenAllPass() {
        final CheckRunner runner =
                new CheckRunner(List.of(check("a", CheckResult.PASSED), check("b", CheckResult.PASSED)), 2, context(1));
        runner.start();
        assertThat(this.started).hasSize(1);
        runner.handle(this.started.getFirst());
        assertThat(this.started).hasSize(2);
        runner.handle(this.started.get(1));
        assertThat(runner.finished()).isTrue();
        assertThat(runner.outcome().risk().value()).isZero();
        assertThat(runner.outcome().reason()).isEqualTo("passed");
    }

    @Test
    void runsOnlyTheRequestedNumberOfChecks() {
        final CheckRunner runner = new CheckRunner(
                List.of(check("a", CheckResult.PASSED), check("b", CheckResult.PASSED), check("c", CheckResult.PASSED)),
                1,
                context(2));
        runner.start();
        runner.handle(this.started.getFirst());
        assertThat(runner.finished()).isTrue();
        assertThat(this.started).hasSize(1);
    }

    @Test
    void orderDependsOnTheConnectionRandom() {
        final List<Check> checks = List.of(
                check("a", CheckResult.PASSED),
                check("b", CheckResult.PASSED),
                check("c", CheckResult.PASSED),
                check("d", CheckResult.PASSED));
        final java.util.Set<String> firsts = new java.util.HashSet<>();
        for (long seed = 0; seed < 50; seed++) {
            this.started.clear();
            new CheckRunner(checks, 4, context(seed)).start();
            firsts.add(this.started.getFirst());
        }
        assertThat(firsts).hasSizeGreaterThan(1);
    }

    @Test
    void combinesRisksAndReportsFlags() {
        final CheckRunner runner = new CheckRunner(
                List.of(check("a", CheckResult.flag(0.5, "odd")), check("b", CheckResult.flag(0.5, "odd"))),
                2,
                context(3));
        runner.start();
        runner.handle(this.started.getFirst());
        runner.handle(this.started.get(1));
        assertThat(runner.outcome().risk().value()).isCloseTo(0.75, within(1e-9));
        assertThat(runner.outcome().reason()).contains("a:odd", "b:odd");
    }

    @Test
    void silentCheckTimesOutWithinItsJitteredBudget() {
        final CheckRunner runner = new CheckRunner(List.of(check("a", CheckResult.PASSED)), 1, context(4));
        runner.start();
        int ticks = 0;
        while (!runner.finished()) {
            runner.tick();
            ticks++;
        }
        // 1 s is 20 ticks; jitter keeps it within 16..24.
        assertThat(ticks).isBetween(16, 24);
        assertThat(runner.outcome().risk().value()).isEqualTo(1.0);
        assertThat(runner.outcome().reason()).isEqualTo("a:timeout");
    }

    @Test
    void noChecksFinishesImmediately() {
        final CheckRunner runner = new CheckRunner(List.of(), 4, context(5));
        runner.start();
        assertThat(runner.finished()).isTrue();
        assertThat(runner.outcome().reason()).isEqualTo("passed");
    }

    @Test
    void outcomeIsUnavailableWhileRunning() {
        final CheckRunner runner = new CheckRunner(List.of(check("a", CheckResult.PASSED)), 1, context(6));
        runner.start();
        assertThatThrownBy(runner::outcome).isInstanceOf(IllegalStateException.class);
    }
}
