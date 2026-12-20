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

/**
 * Coloured shapes to count.
 *
 * <p>Every challenge asks two questions at once ("how many red triangles, how many blue circles"), so guessing has
 * 36 possible answers instead of 6. Decoys share either the colour or the shape of a target, so a solver has to
 * combine both features. Shapes never overlap and use clearly different hues, so a child can count them.
 */
public final class CountingCaptcha implements CaptchaGenerator {

    /** Generator id, also the config family name. */
    public static final String ID = "counting";

    /** Prompt key of the instruction. */
    public static final String PROMPT = "captcha.prompt.counting";

    /** Largest count asked for. */
    static final int MAX_COUNT = 6;

    static final float BASE_RADIUS = 6.5f;

    /** Largest distance from a shape's centre to its edge (radius jitter times the widest shape). */
    static final float MAX_EXTENT = BASE_RADIUS * 1.1f * 1.2f;

    static final float MARGIN = 6f;

    /** Shapes a player can name. */
    enum Shape {
        CIRCLE,
        TRIANGLE,
        SQUARE,
        STAR;

        String key() {
            return "captcha.shape." + name().toLowerCase(Locale.ROOT);
        }
    }

    record Item(Shape shape, NamedColor color, float x, float y, float radius, float angle) {}

    record Scene(
            List<Item> items,
            NamedColor colorA,
            Shape shapeA,
            int countA,
            NamedColor colorB,
            Shape shapeB,
            int countB) {

        String answer() {
            return Integer.toString(this.countA) + this.countB;
        }
    }

    /** Every translation key this family's prompts can reference. */
    public static List<String> translationKeys() {
        final List<String> keys = new ArrayList<>(List.of(PROMPT, CaptchaTask.HINT_STATIC));
        for (final Shape shape : Shape.values()) {
            keys.add(shape.key());
        }
        for (final NamedColor color : NamedColor.values()) {
            keys.add(color.countKey());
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
        final Scene scene = plan(background, difficulty, random);

        final MapCanvas canvas = new MapCanvas(background);
        GlyphsCaptcha.speckle(canvas, background, random, difficulty);
        for (final Item item : scene.items()) {
            draw(canvas, item, item.color().shade(random));
        }
        final int curves = 1 + (int) Math.round(difficulty * 2);
        for (int c = 0; c < curves; c++) {
            final Item item = scene.items().get(random.nextInt(scene.items().size()));
            canvas.polyline(
                    GlyphsCaptcha.randomCurve(random), 1.0f, item.color().shade(random));
        }
        final Map<String, String> args = Map.of(
                "hint", CaptchaTask.HINT_STATIC,
                "ink-a", scene.colorA().countKey(),
                "shape-a", scene.shapeA().key(),
                "ink-b", scene.colorB().countKey(),
                "shape-b", scene.shapeB().key());
        return new CaptchaChallenge(List.of(List.of(canvas.toBytes())), 1, PROMPT, args, scene.answer());
    }

    /** Picks the two targets, their counts and the decoys, and places every shape without overlaps. */
    static Scene plan(final byte background, final double difficulty, final RandomGenerator random) {
        final List<NamedColor> colors = NamedColor.readableColors(background);
        if (colors.size() < 2) {
            throw new IllegalStateException("fewer than two named colours are readable on " + (background & 0xFF));
        }
        final Shape[] shapes = Shape.values();
        final NamedColor colorA = colors.get(random.nextInt(colors.size()));
        final Shape shapeA = shapes[random.nextInt(shapes.length)];
        NamedColor colorB;
        Shape shapeB;
        do {
            colorB = colors.get(random.nextInt(colors.size()));
            shapeB = shapes[random.nextInt(shapes.length)];
        } while (colorB == colorA && shapeB == shapeA);
        final int countA = 1 + random.nextInt(MAX_COUNT);
        final int countB = 1 + random.nextInt(MAX_COUNT);

        final List<Shape> kindShapes = new ArrayList<>();
        final List<NamedColor> kindColors = new ArrayList<>();
        for (int i = 0; i < countA; i++) {
            kindShapes.add(shapeA);
            kindColors.add(colorA);
        }
        for (int i = 0; i < countB; i++) {
            kindShapes.add(shapeB);
            kindColors.add(colorB);
        }
        // Decoys share the colour or the shape of a target, so one feature alone never gives the count.
        final int decoys = 2 + (int) Math.round(difficulty * 2);
        for (int d = 0; d < decoys; d++) {
            Shape shape;
            NamedColor color;
            int guard = 0;
            do {
                final boolean fromA = random.nextBoolean();
                shape = fromA ? shapeA : shapeB;
                color = fromA ? colorA : colorB;
                if (random.nextBoolean()) {
                    color = colors.get(random.nextInt(colors.size()));
                } else {
                    shape = shapes[random.nextInt(shapes.length)];
                }
                if (++guard > 20) {
                    color = colors.get(random.nextInt(colors.size()));
                    shape = shapes[random.nextInt(shapes.length)];
                }
            } while ((color == colorA && shape == shapeA) || (color == colorB && shape == shapeB));
            kindShapes.add(shape);
            kindColors.add(color);
        }

        final float[][] centres = place(kindShapes.size(), random);
        final List<Item> items = new ArrayList<>();
        for (int i = 0; i < centres.length; i++) {
            items.add(new Item(
                    kindShapes.get(i),
                    kindColors.get(i),
                    centres[i][0],
                    centres[i][1],
                    BASE_RADIUS * (0.9f + 0.2f * (float) random.nextDouble()),
                    (float) (random.nextDouble() * Math.PI * 2)));
        }
        return new Scene(List.copyOf(items), colorA, shapeA, countA, colorB, shapeB, countB);
    }

    /** Random centres at least two extents apart, shrinking the spacing only as far as shapes still never touch. */
    private static float[][] place(final int count, final RandomGenerator random) {
        final float low = MARGIN + MAX_EXTENT;
        final float high = MapCanvas.SIZE - MARGIN - MAX_EXTENT;
        for (float distance = 2 * MAX_EXTENT + 4; distance >= 2 * MAX_EXTENT; distance -= 0.5f) {
            final float[][] centres = new float[count][];
            int placed = 0;
            for (int attempt = 0; attempt < 5_000 && placed < count; attempt++) {
                final float x = low + (float) random.nextDouble() * (high - low);
                final float y = low + (float) random.nextDouble() * (high - low);
                boolean free = true;
                for (int i = 0; i < placed && free; i++) {
                    final float dx = centres[i][0] - x;
                    final float dy = centres[i][1] - y;
                    free = dx * dx + dy * dy >= distance * distance;
                }
                if (free) {
                    centres[placed++] = new float[] {x, y};
                }
            }
            if (placed == count) {
                return centres;
            }
        }
        throw new IllegalStateException("could not place " + count + " shapes");
    }

    static void draw(final MapCanvas canvas, final Item item, final byte ink) {
        final float x = item.x();
        final float y = item.y();
        final float r = item.radius();
        switch (item.shape()) {
            case CIRCLE -> canvas.disc(x, y, r, ink);
            case TRIANGLE -> canvas.polygon(regular(x, y, r * 1.2f, 3, item.angle()), ink);
            case SQUARE -> canvas.polygon(regular(x, y, r * 1.15f, 4, item.angle()), ink);
            case STAR -> canvas.polygon(star(x, y, r * 1.2f, r * 0.5f, item.angle()), ink);
        }
    }

    private static float[] regular(final float x, final float y, final float r, final int sides, final float angle) {
        final float[] points = new float[sides * 2];
        for (int i = 0; i < sides; i++) {
            final double a = angle + i * 2 * Math.PI / sides;
            points[i * 2] = x + r * (float) Math.cos(a);
            points[i * 2 + 1] = y + r * (float) Math.sin(a);
        }
        return points;
    }

    private static float[] star(final float x, final float y, final float outer, final float inner, final float angle) {
        final float[] points = new float[20];
        for (int i = 0; i < 10; i++) {
            final double a = angle + i * Math.PI / 5;
            final float r = i % 2 == 0 ? outer : inner;
            points[i * 2] = x + r * (float) Math.cos(a);
            points[i * 2 + 1] = y + r * (float) Math.sin(a);
        }
        return points;
    }
}
