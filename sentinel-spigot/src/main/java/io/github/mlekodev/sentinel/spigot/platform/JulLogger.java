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
package io.github.mlekodev.sentinel.spigot.platform;

import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;
import org.slf4j.Marker;
import org.slf4j.helpers.LegacyAbstractLogger;
import org.slf4j.helpers.MessageFormatter;

/**
 * An SLF4J logger that writes to the plugin's own {@link Logger}. Spigot has no SLF4J, so Sentinel bundles the
 * API (relocated) and routes the shared code's logging through this adapter on every server.
 */
public final class JulLogger extends LegacyAbstractLogger {

    private static final long serialVersionUID = 1L;

    private final transient Logger delegate;

    public JulLogger(final Logger delegate) {
        this.delegate = delegate;
        this.name = delegate.getName();
    }

    @Override
    protected String getFullyQualifiedCallerName() {
        return JulLogger.class.getName();
    }

    @Override
    protected void handleNormalizedLoggingCall(
            final org.slf4j.event.Level level,
            final @Nullable Marker marker,
            final String messagePattern,
            final Object @Nullable [] arguments,
            final @Nullable Throwable throwable) {
        final Level julLevel = toJul(level);
        if (!this.delegate.isLoggable(julLevel)) {
            return;
        }
        final String message = MessageFormatter.basicArrayFormat(messagePattern, arguments);
        if (throwable == null) {
            this.delegate.log(julLevel, message);
        } else {
            this.delegate.log(julLevel, message, throwable);
        }
    }

    private static Level toJul(final org.slf4j.event.Level level) {
        switch (level) {
            case ERROR:
                return Level.SEVERE;
            case WARN:
                return Level.WARNING;
            case INFO:
                return Level.INFO;
            case DEBUG:
                return Level.FINE;
            default:
                return Level.FINEST;
        }
    }

    @Override
    public boolean isTraceEnabled() {
        return this.delegate.isLoggable(Level.FINEST);
    }

    @Override
    public boolean isDebugEnabled() {
        return this.delegate.isLoggable(Level.FINE);
    }

    @Override
    public boolean isInfoEnabled() {
        return this.delegate.isLoggable(Level.INFO);
    }

    @Override
    public boolean isWarnEnabled() {
        return this.delegate.isLoggable(Level.WARNING);
    }

    @Override
    public boolean isErrorEnabled() {
        return this.delegate.isLoggable(Level.SEVERE);
    }
}
