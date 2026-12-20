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
import java.util.random.RandomGenerator;

/**
 * Characters spread across animation frames, with a random task.
 *
 * <p>Every character sits in a fixed slot and is visible for two consecutive frames only; no frame shows more
 * than half of the characters, so a single screenshot is never enough. Slot underlines stay visible so a player
 * knows how many characters there are. On top of that the player gets a random {@link CaptchaTask} (by colour,
 * type or position, either order). Each frame carries its own distractor curves, cuts and speckle, so naively
 * overlaying all frames also accumulates all of the noise.
 */
public final class TemporalCaptcha implements CaptchaGenerator {

    /** Generator id, also the config family name. */
    public static final String ID = "temporal";

    /** Ticks each frame stays on screen. */
    static final int FRAME_DELAY_TICKS = 12;

    /** Consecutive frames each character stays visible. */
    static final int RUN = 2;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public CaptchaChallenge generate(final CaptchaStyle style, final RandomGenerator random) {
        final StyleProfile profile = StyleProfile.cached(style.seed());
        final double difficulty = style.difficulty();
        final int length = 4 + (int) Math.round(difficulty * 2);
        final int frameCount = 6 + (int) Math.round(difficulty * 4);

        final byte background = GlyphsCaptcha.pick(profile.backgrounds(), random);
        // Slot underlines are always on screen, so underline-marking is not offered here.
        final CaptchaTask task =
                CaptchaTask.plan(length, background, profile, true, false, CaptchaTask.HINT_TEMPORAL, random);
        final char[] text = task.text();
        final byte[] inks = task.inks();
        final byte lineInk = GlyphsCaptcha.readableInk(profile, background, random);
        final boolean[][] visible = schedule(length, frameCount, random);

        // Glyph geometry is fixed per slot across frames so a human sees each character stay in place.
        final GlyphsCaptcha.Warp warp = GlyphsCaptcha.Warp.random(profile, difficulty, random);
        final float advance = 1.4f + (float) random.nextDouble() * 0.15f;
        final float cell = Math.min(118f / (length * advance), 16f);
        final float scale = cell / StrokeFont.WIDTH;
        final float totalWidth = (length - 1) * cell * advance + cell;
        final float left = (MapCanvas.SIZE - totalWidth) / 2f;
        final float top = MapCanvas.SIZE / 2f - StrokeFont.HEIGHT * scale / 2f;
        final List<List<float[]>> glyphs = new ArrayList<>(length);
        final float[] widths = new float[length];
        final float[][] underlines = new float[length][];
        for (int i = 0; i < length; i++) {
            final float x = left + i * cell * advance;
            widths[i] = profile.strokeMin() + (float) random.nextDouble() * (profile.strokeMax() - profile.strokeMin());
            final float angle = (float) ((random.nextDouble() * 2 - 1) * (0.1 + 0.12 * difficulty));
            final float slant = (float) ((random.nextDouble() * 2 - 1) * profile.slantMax());
            final List<float[]> paths = new ArrayList<>();
            for (final float[] path : profile.skeleton(text[i])) {
                final float[] placed =
                        GlyphsCaptcha.place(path, profile.glyphJitter(), scale, slant, angle, x, top, random);
                paths.add(warp.apply(GlyphsCaptcha.subdivide(placed, 4)));
            }
            glyphs.add(paths);
            final float lineY = top + StrokeFont.HEIGHT * scale + 6f;
            underlines[i] = warp.apply(GlyphsCaptcha.subdivide(new float[] {x, lineY, x + cell, lineY}, 4));
        }

        final float thin = Math.max(1.0f, profile.strokeMin() * 0.45f);
        final List<List<byte[]>> frames = new ArrayList<>(frameCount);
        for (int f = 0; f < frameCount; f++) {
            final MapCanvas canvas = new MapCanvas(background);
            GlyphsCaptcha.speckle(canvas, background, random, difficulty);
            for (int i = 0; i < length; i++) {
                canvas.polyline(underlines[i], 1.0f, lineInk);
                if (visible[f][i]) {
                    for (final float[] path : glyphs.get(i)) {
                        canvas.polyline(path, widths[i], inks[i]);
                    }
                }
            }
            final int curves = 1 + (int) Math.round(difficulty * 2);
            for (int c = 0; c < curves; c++) {
                canvas.polyline(warp.apply(GlyphsCaptcha.randomCurve(random)), thin, inks[random.nextInt(length)]);
            }
            canvas.polyline(warp.apply(GlyphsCaptcha.randomCurve(random)), 1.0f, background);
            frames.add(List.of(canvas.toBytes()));
        }
        return new CaptchaChallenge(frames, FRAME_DELAY_TICKS, task.promptKey(), task.args(), task.answer());
    }

    /**
     * Decides which characters each frame shows: every character gets one run of {@link #RUN} consecutive
     * (cyclic) frames, and no frame shows more than half of the characters.
     *
     * @return {@code visible[frame][character]}
     */
    static boolean[][] schedule(final int length, final int frames, final RandomGenerator random) {
        final int perFrame = Math.max(1, length / 2);
        if (frames * perFrame < length * RUN) {
            throw new IllegalArgumentException("not enough frames for " + length + " characters");
        }
        for (int attempt = 0; attempt < 1_000; attempt++) {
            final boolean[][] visible = new boolean[frames][length];
            final int[] count = new int[frames];
            boolean placedAll = true;
            for (int i = 0; i < length && placedAll; i++) {
                final List<Integer> starts = new ArrayList<>();
                for (int s = 0; s < frames; s++) {
                    boolean fits = true;
                    for (int r = 0; r < RUN; r++) {
                        fits &= count[(s + r) % frames] < perFrame;
                    }
                    if (fits) {
                        starts.add(s);
                    }
                }
                if (starts.isEmpty()) {
                    placedAll = false;
                    break;
                }
                final int start = starts.get(random.nextInt(starts.size()));
                for (int r = 0; r < RUN; r++) {
                    visible[(start + r) % frames][i] = true;
                    count[(start + r) % frames]++;
                }
            }
            if (placedAll) {
                return visible;
            }
        }
        throw new IllegalStateException("could not schedule " + length + " characters over " + frames + " frames");
    }
}
