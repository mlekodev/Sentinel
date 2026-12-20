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
import io.github.mlekodev.sentinel.api.captcha.CaptchaGenerator;
import io.github.mlekodev.sentinel.api.captcha.CaptchaStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Distorted characters with a per-challenge instruction.
 *
 * <p>Every challenge picks one of several instructions: type the characters, type them right to left, or type
 * only the characters of a named colour (the others are decoys in a second colour). A solver therefore has to
 * read the prompt and reason about colour, not only run OCR on the image. Glyph skeletons come from the server's
 * {@link StyleProfile}; each challenge adds its own jitter, rotation, slant, sine warp, distractor strokes in the
 * text colours and background-coloured cuts through the text.
 */
public final class GlyphsCaptcha implements CaptchaGenerator {

    /** Generator id, also the config family name. */
    public static final String ID = "glyphs";

    /** Prompt keys, one per instruction. */
    public static final String PROMPT_PLAIN = "captcha.prompt.glyphs";

    public static final String PROMPT_REVERSE = "captcha.prompt.glyphs-reverse";
    public static final String PROMPT_COLOR = "captcha.prompt.glyphs-color";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public CaptchaChallenge generate(final CaptchaStyle style, final RandomGenerator random) {
        final StyleProfile profile = StyleProfile.cached(style.seed());
        final double difficulty = style.difficulty();
        final int instruction = random.nextInt(3);
        final byte background = pick(profile.backgrounds(), random);

        // Longer strings stop being readable once warped; difficulty comes from distortion and instructions.
        final int length = 4 + (difficulty >= 0.5 ? 1 : 0) + (instruction == 2 ? 1 : 0);
        final char[] text = new char[length];
        for (int i = 0; i < length; i++) {
            text[i] = StrokeFont.ALPHABET.charAt(random.nextInt(StrokeFont.ALPHABET.length()));
        }

        final byte[] inks = new byte[length];
        final StringBuilder answer = new StringBuilder();
        final Map<String, String> args;
        final String promptKey;
        if (instruction == 2) {
            final NamedColor[] pair = NamedColor.distinctPair(background, random);
            final boolean[] target = new boolean[length];
            int targets = 0;
            for (int i = 0; i < length; i++) {
                target[i] = random.nextBoolean();
                targets += target[i] ? 1 : 0;
            }
            // Keep at least two characters of each colour so neither half is trivially empty.
            while (targets < 2 || targets > length - 2) {
                final int i = random.nextInt(length);
                target[i] = targets < 2;
                targets = 0;
                for (final boolean t : target) {
                    targets += t ? 1 : 0;
                }
            }
            for (int i = 0; i < length; i++) {
                inks[i] = target[i] ? pair[0].shade(random) : pair[1].shade(random);
                if (target[i]) {
                    answer.append(text[i]);
                }
            }
            promptKey = PROMPT_COLOR;
            args = Map.of("ink", pair[0].translationKey());
        } else {
            final byte ink = readableInk(profile, background, random);
            for (int i = 0; i < length; i++) {
                inks[i] = ink;
            }
            answer.append(text);
            if (instruction == 1) {
                answer.reverse();
                promptKey = PROMPT_REVERSE;
            } else {
                promptKey = PROMPT_PLAIN;
            }
            args = Map.of();
        }

        final MapCanvas canvas = new MapCanvas(background);
        speckle(canvas, background, random, difficulty);
        final Warp warp = Warp.random(profile, difficulty, random);

        for (final Stroke stroke : layoutText(profile, text, inks, difficulty, warp, random)) {
            canvas.polyline(stroke.points(), stroke.width(), stroke.ink());
        }

        // Distractor curves in the text colours, so colour alone cannot separate signal from noise. They stay
        // clearly thinner than the glyph strokes, which a human separates at a glance.
        final float thin = Math.max(1.0f, profile.strokeMin() * 0.45f);
        final int curves = 1 + (int) Math.round(difficulty * 2);
        for (int c = 0; c < curves; c++) {
            canvas.polyline(warp.apply(randomCurve(random)), thin, inks[random.nextInt(length)]);
        }
        // Thin background-coloured cuts break connected components without erasing whole strokes.
        final int cuts = 1 + (int) Math.round(difficulty * 2);
        for (int c = 0; c < cuts; c++) {
            canvas.polyline(warp.apply(randomCurve(random)), 1.0f, background);
        }

        return new CaptchaChallenge(List.of(List.of(canvas.toBytes())), 1, promptKey, args, answer.toString());
    }

    /** Inner margin, in pixels, that text strokes never cross. */
    static final float MARGIN = 6f;

    /** One drawn polyline of the answer text. */
    record Stroke(float[] points, float width, byte ink) {}

    /**
     * Places, distorts and warps every character, then scales and centres the result so that no stroke crosses
     * {@link #MARGIN}, whatever the warp did.
     */
    static List<Stroke> layoutText(
            final StyleProfile profile,
            final char[] text,
            final byte[] inks,
            final double difficulty,
            final Warp warp,
            final RandomGenerator random) {
        final int length = text.length;
        // Advance per character: glyph width plus a gap of 40-55% of it, so neighbours never merge.
        final float advance = 1.4f + (float) random.nextDouble() * 0.15f;
        final float cell = Math.min(118f / (length * advance), 16f);
        final float scale = cell / StrokeFont.WIDTH;
        final float totalWidth = (length - 1) * cell * advance + cell;
        float x = (MapCanvas.SIZE - totalWidth) / 2f;
        final float baseline = MapCanvas.SIZE / 2f - StrokeFont.HEIGHT * scale / 2f;
        final List<Stroke> strokes = new ArrayList<>();
        for (int i = 0; i < length; i++) {
            final float width =
                    profile.strokeMin() + (float) random.nextDouble() * (profile.strokeMax() - profile.strokeMin());
            final float angle = (float) ((random.nextDouble() * 2 - 1) * (0.1 + 0.12 * difficulty));
            final float slant = (float) ((random.nextDouble() * 2 - 1) * profile.slantMax());
            final float dy = (float) ((random.nextDouble() * 2 - 1) * (2 + 3 * difficulty));
            for (final float[] path : profile.skeleton(text[i])) {
                final float[] placed =
                        place(path, profile.glyphJitter(), scale, slant, angle, x, baseline + dy, random);
                strokes.add(new Stroke(warp.apply(subdivide(placed, 4)), width, inks[i]));
            }
            x += cell * advance;
        }
        fit(strokes);
        return strokes;
    }

    /** Scales (never enlarges) and centres strokes so that every stroke edge stays inside the margin. */
    static void fit(final List<Stroke> strokes) {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float radius = 0f;
        for (final Stroke stroke : strokes) {
            radius = Math.max(radius, Math.max(0.5f, stroke.width() / 2f));
            final float[] p = stroke.points();
            for (int i = 0; i < p.length; i += 2) {
                minX = Math.min(minX, p[i]);
                maxX = Math.max(maxX, p[i]);
                minY = Math.min(minY, p[i + 1]);
                maxY = Math.max(maxY, p[i + 1]);
            }
        }
        if (strokes.isEmpty()) {
            return;
        }
        final float limit = MapCanvas.SIZE - 2 * MARGIN - 2 * radius;
        final float factor =
                Math.min(1f, Math.min(limit / Math.max(1e-3f, maxX - minX), limit / Math.max(1e-3f, maxY - minY)));
        final float cx = (minX + maxX) / 2f;
        final float cy = (minY + maxY) / 2f;
        final float centre = MapCanvas.SIZE / 2f;
        for (final Stroke stroke : strokes) {
            final float[] p = stroke.points();
            for (int i = 0; i < p.length; i += 2) {
                p[i] = centre + (p[i] - cx) * factor;
                p[i + 1] = centre + (p[i + 1] - cy) * factor;
            }
        }
    }

    /** Applies challenge jitter, scale, slant and rotation to a glyph stroke and moves it to its cell. */
    static float[] place(
            final float[] path,
            final float jitter,
            final float scale,
            final float slant,
            final float angle,
            final float originX,
            final float originY,
            final RandomGenerator random) {
        final float[] out = new float[path.length];
        final float cx = StrokeFont.WIDTH / 2f;
        final float cy = StrokeFont.HEIGHT / 2f;
        final float cos = (float) Math.cos(angle);
        final float sin = (float) Math.sin(angle);
        for (int i = 0; i < path.length; i += 2) {
            float px = path[i] + (float) ((random.nextDouble() * 2 - 1) * jitter) - cx;
            final float py = path[i + 1] + (float) ((random.nextDouble() * 2 - 1) * jitter) - cy;
            px -= py * slant;
            final float rx = px * cos - py * sin;
            final float ry = px * sin + py * cos;
            out[i] = originX + (rx + cx) * scale;
            out[i + 1] = originY + (ry + cy) * scale;
        }
        return out;
    }

    /** Splits each segment into {@code parts} pieces so that warping bends straight strokes into curves. */
    static float[] subdivide(final float[] path, final int parts) {
        final int segments = path.length / 2 - 1;
        final float[] out = new float[(segments * parts + 1) * 2];
        int o = 0;
        for (int s = 0; s < segments; s++) {
            final float x0 = path[s * 2];
            final float y0 = path[s * 2 + 1];
            final float x1 = path[s * 2 + 2];
            final float y1 = path[s * 2 + 3];
            for (int p = 0; p < parts; p++) {
                final float t = (float) p / parts;
                out[o++] = x0 + (x1 - x0) * t;
                out[o++] = y0 + (y1 - y0) * t;
            }
        }
        out[o++] = path[path.length - 2];
        out[o] = path[path.length - 1];
        return out;
    }

    static float[] randomCurve(final RandomGenerator random) {
        final int points = 12;
        final float[] curve = new float[points * 2];
        final float y0 = 20 + (float) random.nextDouble() * 88;
        final float y1 = 20 + (float) random.nextDouble() * 88;
        final float bend = (float) ((random.nextDouble() * 2 - 1) * 25);
        for (int i = 0; i < points; i++) {
            final float t = (float) i / (points - 1);
            curve[i * 2] = -4 + t * 136;
            curve[i * 2 + 1] = y0 + (y1 - y0) * t + bend * (float) Math.sin(t * Math.PI);
        }
        return curve;
    }

    static void speckle(
            final MapCanvas canvas, final byte background, final RandomGenerator random, final double difficulty) {
        // Neighbouring shades of the background colour: visible texture, no contrast against the text.
        final int base = (background & 0xFF) & ~3;
        final int dots = 300 + (int) (difficulty * 600);
        for (int i = 0; i < dots; i++) {
            final byte shade = (byte) (base + random.nextInt(4));
            if (StyleProfile.readable(shade, background)) {
                continue;
            }
            canvas.set(random.nextInt(MapCanvas.SIZE), random.nextInt(MapCanvas.SIZE), shade);
        }
    }

    static byte readableInk(final StyleProfile profile, final byte background, final RandomGenerator random) {
        final List<Byte> readable = new ArrayList<>();
        for (final byte ink : profile.inks()) {
            if (StyleProfile.readable(ink, background)) {
                readable.add(ink);
            }
        }
        if (!readable.isEmpty()) {
            return pick(readable, random);
        }
        // The profile guarantees nothing per background, so fall back to the strongest contrast.
        return StyleProfile.luminance(background) < 128 ? (byte) 34 : (byte) 119;
    }

    static byte pick(final List<Byte> options, final RandomGenerator random) {
        return options.get(random.nextInt(options.size()));
    }

    /** A sine displacement field, different per challenge, bounded by the server profile. */
    record Warp(float ax, float fx, float px, float ay, float fy, float py) {

        static Warp random(final StyleProfile profile, final double difficulty, final RandomGenerator random) {
            final float max = profile.warpMax() * (float) (0.5 + 0.5 * difficulty);
            return new Warp(
                    (float) random.nextDouble() * max,
                    0.03f + (float) random.nextDouble() * 0.06f,
                    (float) (random.nextDouble() * Math.PI * 2),
                    (float) random.nextDouble() * max,
                    0.03f + (float) random.nextDouble() * 0.06f,
                    (float) (random.nextDouble() * Math.PI * 2));
        }

        float[] apply(final float[] path) {
            final float[] out = new float[path.length];
            for (int i = 0; i < path.length; i += 2) {
                final float x = path[i];
                final float y = path[i + 1];
                out[i] = x + this.ax * (float) Math.sin(y * this.fx + this.px);
                out[i + 1] = y + this.ay * (float) Math.sin(x * this.fy + this.py);
            }
            return out;
        }
    }
}
