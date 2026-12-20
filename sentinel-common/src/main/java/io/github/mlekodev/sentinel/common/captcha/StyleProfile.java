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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * The server-specific part of every captcha, derived from a secret seed that is generated on first start and
 * never leaves the server.
 *
 * <p>The source code is public, so anyone can run the generators locally. The profile shifts the whole
 * distribution per server: each glyph gets its own permanent skeleton, and stroke, slant, warp and colour ranges
 * differ. A solver trained on public output has to generalise across every possible profile instead of fitting
 * one. Per-challenge randomness is then layered on top by the generators.
 */
public final class StyleProfile {

    /** Minimum perceived luminance gap between text and background colours, on a 0-255 scale. */
    static final double MIN_CONTRAST = 90.0;

    private final long seed;
    private final Map<Character, float[][]> skeletons = new HashMap<>();
    private final float strokeMin;
    private final float strokeMax;
    private final float slantMax;
    private final float warpMax;
    private final float glyphJitter;
    private final List<Byte> backgrounds;
    private final List<Byte> inks;

    private StyleProfile(final long seed) {
        this.seed = seed;
        final SplittableRandom random = new SplittableRandom(seed);
        final float skeletonJitter = 0.15f + (float) random.nextDouble() * 0.25f;
        for (final char c : StrokeFont.ALPHABET.toCharArray()) {
            final float[][] strokes = StrokeFont.strokes(c);
            final float squeeze = 0.85f + (float) random.nextDouble() * 0.3f;
            for (final float[] stroke : strokes) {
                for (int i = 0; i < stroke.length; i += 2) {
                    stroke[i] = stroke[i] * squeeze + jitter(random, skeletonJitter);
                    stroke[i + 1] = stroke[i + 1] + jitter(random, skeletonJitter);
                }
            }
            this.skeletons.put(c, strokes);
        }
        this.strokeMin = 2.2f + (float) random.nextDouble() * 0.8f;
        this.strokeMax = this.strokeMin + 0.8f + (float) random.nextDouble() * 1.2f;
        this.slantMax = 0.15f + (float) random.nextDouble() * 0.25f;
        this.warpMax = 1.5f + (float) random.nextDouble() * 2.5f;
        this.glyphJitter = 0.15f + (float) random.nextDouble() * 0.2f;
        this.backgrounds = pickColors(random, 6, true);
        this.inks = pickColors(random, 10, false);
    }

    private static volatile StyleProfile last;

    /**
     * Returns the profile for {@code seed}, reusing the previous one when the seed has not changed. Only the latest
     * profile is kept, so rotating seeds never accumulate in memory.
     */
    public static StyleProfile cached(final long seed) {
        final StyleProfile current = last;
        if (current != null && current.seed == seed) {
            return current;
        }
        final StyleProfile fresh = new StyleProfile(seed);
        last = fresh;
        return fresh;
    }

    /** Derives the profile for a server seed. The same seed always gives the same profile. */
    public static StyleProfile of(final long seed) {
        return new StyleProfile(seed);
    }

    /** The seed this profile was derived from. */
    public long seed() {
        return this.seed;
    }

    /** Returns a copy of this server's skeleton for {@code c}. */
    public float[][] skeleton(final char c) {
        final float[][] base = this.skeletons.get(c);
        if (base == null) {
            throw new IllegalArgumentException("no glyph for '" + c + "'");
        }
        final float[][] copy = new float[base.length][];
        for (int i = 0; i < base.length; i++) {
            copy[i] = base[i].clone();
        }
        return copy;
    }

    public float strokeMin() {
        return this.strokeMin;
    }

    public float strokeMax() {
        return this.strokeMax;
    }

    public float slantMax() {
        return this.slantMax;
    }

    public float warpMax() {
        return this.warpMax;
    }

    /** Extra per-challenge control point jitter, in glyph grid units. */
    public float glyphJitter() {
        return this.glyphJitter;
    }

    /** Background colours this server may use. */
    public List<Byte> backgrounds() {
        return this.backgrounds;
    }

    /** Text colours this server may use; callers must still check contrast against the chosen background. */
    public List<Byte> inks() {
        return this.inks;
    }

    /** Returns whether {@code ink} is readable on {@code background}. */
    public static boolean readable(final byte ink, final byte background) {
        return Math.abs(luminance(ink) - luminance(background)) >= MIN_CONTRAST;
    }

    /** Perceived luminance of a palette colour on a 0-255 scale. */
    public static double luminance(final byte color) {
        final int rgb = MapPalette.rgb(color);
        return 0.299 * (rgb >> 16 & 0xFF) + 0.587 * (rgb >> 8 & 0xFF) + 0.114 * (rgb & 0xFF);
    }

    private static float jitter(final SplittableRandom random, final float amount) {
        return (float) ((random.nextDouble() * 2.0 - 1.0) * amount);
    }

    /**
     * Picks distinct palette colours. Backgrounds come from the dark or light end so that inks of the opposite
     * end stay readable; inks are drawn from everything that contrasts with at least half of the backgrounds.
     */
    private static List<Byte> pickColors(final SplittableRandom random, final int count, final boolean background) {
        final List<Byte> candidates = new ArrayList<>();
        for (int i = 4; i < MapPalette.SIZE; i++) {
            final double l = luminance((byte) i);
            if (background ? (l < 70 || l > 185) : (l >= 25 && l <= 235)) {
                candidates.add((byte) i);
            }
        }
        final List<Byte> picked = new ArrayList<>(count);
        while (picked.size() < count && !candidates.isEmpty()) {
            picked.add(candidates.remove(random.nextInt(candidates.size())));
        }
        return List.copyOf(picked);
    }
}
