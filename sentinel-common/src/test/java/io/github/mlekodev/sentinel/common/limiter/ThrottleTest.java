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
package io.github.mlekodev.sentinel.common.limiter;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ThrottleTest {

    private final AtomicLong now = new AtomicLong();
    private final Throttle throttle = new Throttle(this.now::get);

    @Test
    void throttlesPublicAddressesUntilExpiry() throws Exception {
        final InetAddress address = InetAddress.getByName("203.0.113.7");
        assertThat(this.throttle.throttle(address, Duration.ofSeconds(30))).isTrue();
        assertThat(this.throttle.throttle(address, Duration.ofSeconds(30))).isFalse();
        assertThat(this.throttle.isThrottled(address)).isTrue();

        this.now.addAndGet(Duration.ofSeconds(30).toNanos());
        assertThat(this.throttle.isThrottled(address)).isFalse();
    }

    @Test
    void neverThrottlesProxyOrLocalAddresses() throws Exception {
        for (final String host : new String[] {"127.0.0.1", "10.0.0.5", "192.168.1.2", "::1"}) {
            final InetAddress address = InetAddress.getByName(host);
            assertThat(this.throttle.throttle(address, Duration.ofSeconds(30)))
                    .as(host)
                    .isFalse();
            assertThat(this.throttle.isThrottled(address)).as(host).isFalse();
        }
    }

    @Test
    void zeroDurationDisablesThrottling() throws Exception {
        final InetAddress address = InetAddress.getByName("203.0.113.8");
        assertThat(this.throttle.throttle(address, Duration.ZERO)).isFalse();
        assertThat(this.throttle.isThrottled(address)).isFalse();
    }

    @Test
    void neverThrottlesIpv6UniqueLocalAddresses() throws Exception {
        final Throttle throttle = new Throttle(() -> 0L);
        final InetAddress ula = InetAddress.getByName("fd12:3456:789a::1");
        assertThat(Throttle.isExempt(ula)).isTrue();
        assertThat(throttle.throttle(ula, Duration.ofSeconds(30))).isFalse();
        assertThat(throttle.isThrottled(ula)).isFalse();
        assertThat(Throttle.isExempt(InetAddress.getByName("2001:db8::1"))).isFalse();
    }
}
