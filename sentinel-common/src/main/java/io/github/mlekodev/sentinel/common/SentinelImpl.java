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
package io.github.mlekodev.sentinel.common;

import io.github.mlekodev.sentinel.api.Sentinel;
import io.github.mlekodev.sentinel.api.network.NetworkInfo;
import io.github.mlekodev.sentinel.api.network.NetworkIntelligence;
import io.github.mlekodev.sentinel.common.event.SimpleEventBus;
import io.github.mlekodev.sentinel.common.registry.Registries;
import io.github.mlekodev.sentinel.common.state.AttackState;
import io.github.mlekodev.sentinel.common.state.VerifiedStore;
import java.util.UUID;

/** Backs the public {@link Sentinel} API with the plugin's live services, on every platform. */
public final class SentinelImpl implements Sentinel {

    private final Registries.Checks checks = new Registries.Checks();
    private final Registries.Captchas captchas = new Registries.Captchas();
    private final AttackState attack;
    private final VerifiedStore verified;
    private final SimpleEventBus events;
    private volatile NetworkIntelligence network = address -> NetworkInfo.UNKNOWN;

    public SentinelImpl(final AttackState attack, final VerifiedStore verified, final SimpleEventBus events) {
        this.attack = attack;
        this.verified = verified;
        this.events = events;
    }

    public void network(final NetworkIntelligence intelligence) {
        this.network = intelligence;
    }

    @Override
    public Registries.Checks checks() {
        return this.checks;
    }

    @Override
    public Registries.Captchas captchas() {
        return this.captchas;
    }

    @Override
    public SimpleEventBus events() {
        return this.events;
    }

    @Override
    public NetworkIntelligence network() {
        return this.network;
    }

    @Override
    public boolean isVerified(final UUID uniqueId) {
        return this.verified.isVerified(uniqueId);
    }

    @Override
    public boolean isUnderAttack() {
        return this.attack.active();
    }
}
