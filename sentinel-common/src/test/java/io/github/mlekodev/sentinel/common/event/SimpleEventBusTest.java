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
package io.github.mlekodev.sentinel.common.event;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mlekodev.sentinel.api.event.BotDetectedEvent;
import io.github.mlekodev.sentinel.api.event.EventBus;
import io.github.mlekodev.sentinel.api.risk.RiskScore;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimpleEventBusTest {

    private final List<RuntimeException> errors = new ArrayList<>();
    private final SimpleEventBus bus = new SimpleEventBus((event, error) -> this.errors.add(error));

    @Test
    void deliversMatchingEventsAndHonoursCancellation() {
        final List<String> seen = new ArrayList<>();
        this.bus.subscribe(String.class, seen::add);
        this.bus.subscribe(BotDetectedEvent.class, event -> event.setCancelled(true));

        this.bus.post("hello");
        final BotDetectedEvent detected = this.bus.post(detected());

        assertThat(seen).containsExactly("hello");
        assertThat(detected.isCancelled()).isTrue();
    }

    @Test
    void closedSubscriptionStopsDelivery() {
        final List<Object> seen = new ArrayList<>();
        final EventBus.Subscription subscription = this.bus.subscribe(Object.class, seen::add);
        subscription.close();
        subscription.close();

        this.bus.post("ignored");

        assertThat(seen).isEmpty();
    }

    @Test
    void failingListenerDoesNotStopOthers() {
        final List<String> seen = new ArrayList<>();
        this.bus.subscribe(String.class, value -> {
            throw new IllegalStateException("boom");
        });
        this.bus.subscribe(String.class, seen::add);

        this.bus.post("still delivered");

        assertThat(seen).containsExactly("still delivered");
        assertThat(this.errors).hasSize(1);
    }

    private static BotDetectedEvent detected() {
        return new BotDetectedEvent(
                null,
                null,
                InetAddress.getLoopbackAddress(),
                BotDetectedEvent.Stage.NETWORK_FILTER,
                "test",
                RiskScore.CERTAIN);
    }
}
