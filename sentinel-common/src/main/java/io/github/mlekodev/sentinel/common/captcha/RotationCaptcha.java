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
import java.util.Locale;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

/**
 * Six labelled pictures of one object (houses, trees or arrows); one to three stand straight, the rest are tilted
 * clearly sideways (never upside down). The player types the letters of the upright ones, so guessing has 41
 * possible answers. Upright means "as you would draw it", which a child judges at a glance.
 */
public final class RotationCaptcha implements CaptchaGenerator {

    /** Generator id, also the config family name. */
    public static final String ID = "rotation";

    /** Prompt key of the instruction. */
    public static final String PROMPT = "captcha.prompt.rotation";

    static final int COLUMNS = 3;
    static final int ROWS = 2;
    static final int SLOTS = COLUMNS * ROWS;

    /** Smallest tilt of a picture that is not upright, in degrees. */
    static final float MIN_TILT = 40f;

    /** Largest wobble of an upright picture, in degrees. */
    static final float UPRIGHT_JITTER = 6f;

    /** Objects with an obvious "up"; polygons in unit coordinates, y pointing down. */
    enum Thing {
        HOUSE(
                new float[][] {
                    {-0.6f, -0.1f, 0.6f, -0.1f, 0.6f, 0.8f, -0.6f, 0.8f},
                    {-0.8f, -0.1f, 0f, -0.85f, 0.8f, -0.1f}
                },
                new float[] {-0.15f, 0.35f, 0.15f, 0.35f, 0.15f, 0.8f, -0.15f, 0.8f}),
        TREE(
                new float[][] {
                    {-0.15f, 0.35f, 0.15f, 0.35f, 0.15f, 0.9f, -0.15f, 0.9f},
                    {
                        0.62f, -0.25f, 0.438f, 0.188f, 0.0f, 0.37f, -0.438f, 0.188f, -0.62f, -0.25f, -0.438f, -0.688f,
                        -0.0f, -0.87f, 0.438f, -0.688f
                    }
                },
                null),
        ARROW(
                new float[][] {
                    {-0.2f, 0.9f, 0.2f, 0.9f, 0.2f, -0.1f, 0.55f, -0.1f, 0f, -0.9f, -0.55f, -0.1f, -0.2f, -0.1f}
                },
                null);

        private final float[][] parts;
        private final float @Nullable [] hole;

        Thing(final float[][] parts, final float @Nullable [] hole) {
            this.parts = parts;
            this.hole = hole;
        }

        String key() {
            return "captcha.object." + name().toLowerCase(Locale.ROOT);
        }
    }

    record Slot(char label, boolean upright, float angle) {}

    record Scene(Thing thing, List<Slot> slots) {

        /** Labels of the upright pictures in reading order (top row first, left to right). */
        String answer() {
            final StringBuilder answer = new StringBuilder();
            for (final Slot slot : this.slots) {
                if (slot.upright()) {
                    answer.append(slot.label());
                }
            }
            return answer.toString();
        }
    }

    /** Every translation key this family's prompts can reference. */
    public static List<String> translationKeys() {
        final List<String> keys = new ArrayList<>(List.of(PROMPT, CaptchaTask.HINT_STATIC));
        for (final Thing thing : Thing.values()) {
            keys.add(thing.key());
        }
        return keys;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public CaptchaChallenge generate(final CaptchaStyle style, final RandomGenerator random) {
        final StyleProfile profile = StyleProfile.cached(style.seed());
        final double difficulty = style.difficulty();
        final byte background = GlyphsCaptcha.pick(profile.backgrounds(), random);
        final Scene scene = plan(random);
        final List<NamedColor> colors = NamedColor.readableColors(background);
        final byte labelInk = StyleProfile.luminance(background) < 128 ? (byte) 34 : (byte) 119;

        final MapCanvas canvas = new MapCanvas(background);
        GlyphsCaptcha.speckle(canvas, background, random, difficulty);
        final int curves = 1 + (int) Math.round(difficulty * 2);
        for (int c = 0; c < curves; c++) {
            canvas.polyline(GlyphsCaptcha.randomCurve(random), 1.0f, labelInk);
        }
        final float cellWidth = (float) MapCanvas.SIZE / COLUMNS;
        final float cellHeight = (float) MapCanvas.SIZE / ROWS;
        for (int i = 0; i < SLOTS; i++) {
            final Slot slot = scene.slots().get(i);
            final int column = i % COLUMNS;
            final int row = i / COLUMNS;
            final float cx = column * cellWidth + cellWidth / 2 + jitter(random, 2);
            final float cy = row * cellHeight + 26 + jitter(random, 2);
            final float radius = 13 + (float) random.nextDouble() * 3;
            final byte ink = colors.isEmpty()
                    ? GlyphsCaptcha.readableInk(profile, background, random)
                    : colors.get(random.nextInt(colors.size())).shade(random);
            final double angle = Math.toRadians(slot.angle());
            for (final float[] part : scene.thing().parts) {
                canvas.polygon(transform(part, cx, cy, radius, angle), ink);
            }
            if (scene.thing().hole != null) {
                canvas.polygon(transform(scene.thing().hole, cx, cy, radius, angle), background);
            }
            final float scale = 1.7f;
            for (final float[] path : StrokeFont.strokes(slot.label())) {
                canvas.polyline(
                        GlyphsCaptcha.place(
                                path,
                                0.05f,
                                scale,
                                0f,
                                0f,
                                column * cellWidth + cellWidth / 2 - StrokeFont.WIDTH * scale / 2,
                                row * cellHeight + 46,
                                random),
                        1.8f,
                        labelInk);
            }
        }
        return new CaptchaChallenge(
                List.of(List.of(canvas.toBytes())),
                1,
                PROMPT,
                Map.of("hint", CaptchaTask.HINT_STATIC, "object", scene.thing().key()),
                scene.answer());
    }

    /** Picks the object, six distinct letter labels and which pictures stand upright. */
    static Scene plan(final RandomGenerator random) {
        final Thing[] things = Thing.values();
        final Thing thing = things[random.nextInt(things.length)];
        final List<Character> letters = new ArrayList<>();
        for (final char c : CaptchaTask.LETTER_CHARS.toCharArray()) {
            letters.add(c);
        }
        final boolean[] upright = new boolean[SLOTS];
        final int count = 1 + random.nextInt(3);
        for (int placed = 0; placed < count; ) {
            final int i = random.nextInt(SLOTS);
            if (!upright[i]) {
                upright[i] = true;
                placed++;
            }
        }
        final List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            final char label = letters.remove(random.nextInt(letters.size()));
            final float angle = upright[i] ? jitter(random, UPRIGHT_JITTER) : sidewaysTilt(random);
            slots.add(new Slot(label, upright[i], angle));
        }
        return new Scene(thing, List.copyOf(slots));
    }

    /**
     * A tilt that is clearly to one side: 40-140 or 220-320 degrees. Upside-down pictures are avoided because a
     * child may call an arrow pointing down "straight".
     */
    static float sidewaysTilt(final RandomGenerator random) {
        final float tilt = MIN_TILT + (float) random.nextDouble() * (180 - 2 * MIN_TILT);
        return random.nextBoolean() ? tilt : 180 + tilt;
    }

    private static float[] transform(
            final float[] part, final float cx, final float cy, final float radius, final double angle) {
        final float cos = (float) Math.cos(angle);
        final float sin = (float) Math.sin(angle);
        final float[] out = new float[part.length];
        for (int i = 0; i < part.length; i += 2) {
            out[i] = cx + (part[i] * cos - part[i + 1] * sin) * radius;
            out[i + 1] = cy + (part[i] * sin + part[i + 1] * cos) * radius;
        }
        return out;
    }

    private static float jitter(final RandomGenerator random, final float amount) {
        return (float) ((random.nextDouble() * 2 - 1) * amount);
    }
}
