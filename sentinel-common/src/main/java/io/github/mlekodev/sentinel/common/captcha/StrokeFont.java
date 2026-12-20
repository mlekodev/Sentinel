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

import java.util.HashMap;
import java.util.Map;

/**
 * A tiny vector font made of polylines, so captcha glyphs never depend on system fonts and every control point
 * can be perturbed independently (per server and per challenge).
 *
 * <p>Glyphs live on a {@value #WIDTH}x{@value #HEIGHT} grid with the origin at the top-left corner and y growing
 * downwards. The alphabet deliberately leaves out characters that distortion makes ambiguous: 0/O/Q, 1/I/L, 5/S,
 * 2/Z, 8/B and 6/G.
 */
public final class StrokeFont {

    /** Grid width of every glyph. */
    public static final float WIDTH = 4f;

    /** Grid height of every glyph. */
    public static final float HEIGHT = 6f;

    /** Characters a captcha answer may contain. */
    public static final String ALPHABET = "ACDEFHJKMNPRTUVWXY34679";

    private static final Map<Character, float[][]> GLYPHS = new HashMap<>();

    static {
        define('A', "0,6 2,0 4,6 | 0.8,3.8 3.2,3.8");
        define('C', "4,1 3,0 1,0 0,1 0,5 1,6 3,6 4,5");
        define('D', "0,0 0,6 2.5,6 4,4.5 4,1.5 2.5,0 0,0");
        define('E', "4,0 0,0 0,6 4,6 | 0,3 3,3");
        define('F', "4,0 0,0 0,6 | 0,3 3,3");
        define('H', "0,0 0,6 | 4,0 4,6 | 0,3 4,3");
        define('J', "4,0 4,5 3,6 1,6 0,5");
        define('K', "0,0 0,6 | 4,0 0,3.6 | 1.3,2.5 4,6");
        define('M', "0,6 0,0 2,3.5 4,0 4,6");
        define('N', "0,6 0,0 4,6 4,0");
        define('P', "0,6 0,0 3,0 4,1 4,2.5 3,3.5 0,3.5");
        define('R', "0,6 0,0 3,0 4,1 4,2.5 3,3.5 0,3.5 | 2,3.5 4,6");
        define('T', "0,0 4,0 | 2,0 2,6");
        define('U', "0,0 0,5 1,6 3,6 4,5 4,0");
        define('V', "0,0 2,6 4,0");
        define('W', "0,0 1,6 2,2.5 3,6 4,0");
        define('X', "0,0 4,6 | 4,0 0,6");
        define('Y', "0,0 2,3 4,0 | 2,3 2,6");
        define('3', "0,1 1,0 3,0 4,1 4,2 3,3 1.5,3 | 3,3 4,4 4,5 3,6 1,6 0,5");
        define('4', "0,0 0,3.8 4,3.8 | 3,1.2 3,6");
        define('6', "4,1 3,0 1,0 0,1 0,5 1,6 3,6 4,5 4,4 3,3 0,3");
        define('7', "0,0 4,0 1.5,6");
        define('9', "4,3 1,3 0,2 0,1 1,0 3,0 4,1 4,5 3,6 1,6 0,5");
        for (final char c : ALPHABET.toCharArray()) {
            if (!GLYPHS.containsKey(c)) {
                throw new ExceptionInInitializerError("missing glyph for " + c);
            }
        }
    }

    private StrokeFont() {}

    /** Returns whether the font can draw {@code c}. */
    public static boolean contains(final char c) {
        return GLYPHS.containsKey(c);
    }

    /**
     * Returns a fresh copy of the strokes of {@code c}. Each stroke is a flat array of x,y pairs; callers may
     * mutate the result freely.
     *
     * @throws IllegalArgumentException if the font has no glyph for {@code c}
     */
    public static float[][] strokes(final char c) {
        final float[][] glyph = GLYPHS.get(c);
        if (glyph == null) {
            throw new IllegalArgumentException("no glyph for '" + c + "'");
        }
        final float[][] copy = new float[glyph.length][];
        for (int i = 0; i < glyph.length; i++) {
            copy[i] = glyph[i].clone();
        }
        return copy;
    }

    private static void define(final char c, final String spec) {
        final String[] parts = spec.split("\\|");
        final float[][] strokes = new float[parts.length][];
        for (int s = 0; s < parts.length; s++) {
            final String[] points = parts[s].strip().split("\\s+");
            if (points.length < 2) {
                throw new IllegalArgumentException("stroke needs two points: " + c);
            }
            final float[] stroke = new float[points.length * 2];
            for (int p = 0; p < points.length; p++) {
                final String[] xy = points[p].split(",");
                stroke[p * 2] = Float.parseFloat(xy[0]);
                stroke[p * 2 + 1] = Float.parseFloat(xy[1]);
            }
            strokes[s] = stroke;
        }
        GLYPHS.put(c, strokes);
    }
}
