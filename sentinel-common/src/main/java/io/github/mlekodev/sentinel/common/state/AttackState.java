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
package io.github.mlekodev.sentinel.common.state;

import java.util.concurrent.atomic.AtomicReference;

/** Whether attack mode is on, and whether it was switched by staff or automatically. */
public final class AttackState {

    public enum Source {
        OFF,
        AUTOMATIC,
        MANUAL
    }

    private final AtomicReference<Source> source = new AtomicReference<>(Source.OFF);

    public boolean active() {
        return this.source.get() != Source.OFF;
    }

    public Source source() {
        return this.source.get();
    }

    /** Staff override; always wins over automatic switching. */
    public void setManual(final boolean on) {
        this.source.set(on ? Source.MANUAL : Source.OFF);
    }

    /** Automatic switch; never overrides a manual decision. Returns {@code true} if it changed. */
    public boolean setAutomatic(final boolean on) {
        if (on) {
            return this.source.compareAndSet(Source.OFF, Source.AUTOMATIC);
        }
        return this.source.compareAndSet(Source.AUTOMATIC, Source.OFF);
    }
}
