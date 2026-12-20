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
package io.github.mlekodev.sentinel.api.event;

import io.github.mlekodev.sentinel.api.risk.RiskScore;
import java.net.InetAddress;
import java.util.UUID;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.Nullable;

/**
 * Fired asynchronously when Sentinel decides a connection or player is automated.
 *
 * <p>Cancelling the event suppresses Sentinel's configured punishment, but not the detection
 * itself: the decision is still logged.
 */
public final class BotDetectedEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    /** Where in the pipeline the bot was caught. */
    public enum Stage {
        PACKET_LIMITER,
        NETWORK_FILTER,
        LIMBO,
        CAPTCHA,
        CHAT,
        MOVEMENT,
        NICKNAME
    }

    private final @Nullable UUID uniqueId;
    private final @Nullable String username;
    private final InetAddress address;
    private final Stage stage;
    private final String reason;
    private final RiskScore risk;
    private boolean cancelled;

    public BotDetectedEvent(
            final @Nullable UUID uniqueId,
            final @Nullable String username,
            final InetAddress address,
            final Stage stage,
            final String reason,
            final RiskScore risk) {
        super(true);
        this.uniqueId = uniqueId;
        this.username = username;
        this.address = address;
        this.stage = stage;
        this.reason = reason;
        this.risk = risk;
    }

    /** The player UUID, or {@code null} if the connection was dropped before login. */
    public @Nullable UUID uniqueId() {
        return this.uniqueId;
    }

    public @Nullable String username() {
        return this.username;
    }

    public InetAddress address() {
        return this.address;
    }

    public Stage stage() {
        return this.stage;
    }

    public String reason() {
        return this.reason;
    }

    public RiskScore risk() {
        return this.risk;
    }

    @Override
    public boolean isCancelled() {
        return this.cancelled;
    }

    @Override
    public void setCancelled(final boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
