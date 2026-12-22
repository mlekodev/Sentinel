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
package io.github.mlekodev.sentinel.common.captcha;

import io.github.mlekodev.sentinel.api.captcha.CaptchaChallenge;
import java.util.Arrays;

/**
 * A 128x128 drawing surface that writes map palette bytes directly, so nothing is ever converted from RGB after
 * the fact. Every pixel holds an opaque palette colour; transparent entries are never written.
 */
public final class MapCanvas {

    /** Width and height in pixels. */
    public static final int SIZE = CaptchaChallenge.MAP_SIZE;

    private final byte[] pixels = new byte[SIZE * SIZE];

    /** Creates a canvas filled with {@code background}. */
    public MapCanvas(final byte background) {
        fill(background);
    }

    /** Fills the whole canvas with one colour. */
    public void fill(final byte color) {
        requireOpaque(color);
        Arrays.fill(this.pixels, color);
    }

    /** Sets one pixel; coordinates outside the canvas are ignored. */
    public void set(final int x, final int y, final byte color) {
        if (x >= 0 && y >= 0 && x < SIZE && y < SIZE) {
            this.pixels[y * SIZE + x] = color;
        }
    }

    /** Returns the colour of one pixel. */
    public byte get(final int x, final int y) {
        return this.pixels[y * SIZE + x];
    }

    /** Fills a disc of the given radius centred on a sub-pixel position. */
    public void disc(final float cx, final float cy, final float radius, final byte color) {
        requireOpaque(color);
        final float r2 = radius * radius;
        final int minX = (int) Math.floor(cx - radius);
        final int maxX = (int) Math.ceil(cx + radius);
        final int minY = (int) Math.floor(cy - radius);
        final int maxY = (int) Math.ceil(cy + radius);
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                final float dx = x + 0.5f - cx;
                final float dy = y + 0.5f - cy;
                if (dx * dx + dy * dy <= r2) {
                    set(x, y, color);
                }
            }
        }
    }

    /** Draws a line segment of the given width with round caps. */
    public void line(
            final float x0, final float y0, final float x1, final float y1, final float width, final byte color) {
        requireOpaque(color);
        final float radius = Math.max(0.5f, width / 2f);
        final float r2 = radius * radius;
        final int minX = (int) Math.floor(Math.min(x0, x1) - radius);
        final int maxX = (int) Math.ceil(Math.max(x0, x1) + radius);
        final int minY = (int) Math.floor(Math.min(y0, y1) - radius);
        final int maxY = (int) Math.ceil(Math.max(y0, y1) + radius);
        final float vx = x1 - x0;
        final float vy = y1 - y0;
        final float length2 = vx * vx + vy * vy;
        for (int y = Math.max(0, minY); y <= Math.min(SIZE - 1, maxY); y++) {
            for (int x = Math.max(0, minX); x <= Math.min(SIZE - 1, maxX); x++) {
                final float px = x + 0.5f - x0;
                final float py = y + 0.5f - y0;
                final float t = length2 == 0f ? 0f : Math.max(0f, Math.min((px * vx + py * vy) / length2, 1f));
                final float dx = px - t * vx;
                final float dy = py - t * vy;
                if (dx * dx + dy * dy <= r2) {
                    this.pixels[y * SIZE + x] = color;
                }
            }
        }
    }

    /** Draws a polyline given as a flat array of x,y pairs. */
    public void polyline(final float[] points, final float width, final byte color) {
        for (int i = 0; i + 3 < points.length; i += 2) {
            line(points[i], points[i + 1], points[i + 2], points[i + 3], width, color);
        }
    }

    /** Fills a polygon given as a flat array of x,y pairs (even-odd rule, so concave shapes such as stars work). */
    public void polygon(final float[] points, final byte color) {
        requireOpaque(color);
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int i = 0; i < points.length; i += 2) {
            minX = Math.min(minX, points[i]);
            maxX = Math.max(maxX, points[i]);
            minY = Math.min(minY, points[i + 1]);
            maxY = Math.max(maxY, points[i + 1]);
        }
        for (int y = Math.max(0, (int) Math.floor(minY)); y <= Math.min(SIZE - 1, (int) Math.ceil(maxY)); y++) {
            for (int x = Math.max(0, (int) Math.floor(minX)); x <= Math.min(SIZE - 1, (int) Math.ceil(maxX)); x++) {
                if (contains(points, x + 0.5f, y + 0.5f)) {
                    this.pixels[y * SIZE + x] = color;
                }
            }
        }
    }

    private static boolean contains(final float[] p, final float x, final float y) {
        boolean inside = false;
        final int n = p.length / 2;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            final float xi = p[i * 2];
            final float yi = p[i * 2 + 1];
            final float xj = p[j * 2];
            final float yj = p[j * 2 + 1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
                inside = !inside;
            }
        }
        return inside;
    }

    /** Returns a copy of the pixel data. */
    public byte[] toBytes() {
        return this.pixels.clone();
    }

    private static void requireOpaque(final byte color) {
        if (MapPalette.isTransparent(color)) {
            throw new IllegalArgumentException("transparent map colours are not allowed: " + (color & 0xFF));
        }
    }
}
