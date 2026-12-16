package io.github.libfdx.samples.cedarinlet.art;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** A seamless 2.38 m bed of needles over the forest scan. Heights are millimetres. */
final class NeedleLitter {
    private static final int COLOUR = 2048, SURFACE = COLOUR / 2, HEIGHT = COLOUR / 4;
    private static final int APRON = 8, SIZE = COLOUR - 2 * APRON;
    private static final double SCALE = SIZE / 2380.;
    private static final int[] NEEDLES = {0x916544, 0x945d32, 0x846345, 0x6c523d,
            0xbb8446, 0xc6995c, 0x9b7848, 0x7d6c3a, 0x705838, 0xa17848, 0xb99065, 0x656036};
    // Both bakers must reconstruct the same surface, including every sub-texel tip.
    private final Random random = new Random(0x5a7e9c8);
    private final float[] lift = new float[SIZE * SIZE];
    // Premultiplied coverage and colour over the unmodified ground scan.
    private final int[] paint = new int[SIZE * SIZE];

    NeedleLitter(Path materials) throws IOException {
        var shoot = ImageIO.read(materials.resolve("fir/fir-shoot.png").toFile());
        shed(364);
        for (int i = 0; i < 62; i++) {
            double x = range(0, SIZE), y = range(0, SIZE);
            double length = range(52, 270), radius = 1.16 + .037 * length * range(.39, 1.);
            twig(x, y, range(0, 2 * Math.PI), length, radius);
        }
        for (int i = 0; i < 16; i++) spray(shoot);
        shed(118);
    }

    // Sample side shoots along the curved branch. The tips lose their bark first.
    private void twig(double x, double y, double angle, double length, double radius) {
        double dx = Math.cos(angle), dy = Math.sin(angle);
        double bow = length * range(-.102, .102), phase = range(0, 3.);
        int wood = tint(0x564029, range(.62, 1.36));
        stroke(x, y, angle, length, radius, bow, wood, true, phase);
        int tips = length < 110 ? 0 : 1 + random.nextInt(3);
        double side = random.nextBoolean() ? -1 : 1;
        for (int i = 0; i < tips; i++) {
            double f = .19 + .57 * (i + range(.22, .91)) / tips;
            double along = SCALE * (f - .5) * length, across = SCALE * bend(f, bow, radius, phase);
            double u = x + dx * along - dy * across, v = y + dy * along + dx * across;
            side *= -1;
            double turn = angle + side * range(.39, 1.18) + 4 * (2 * f - 1) * bow / length;
            double extent = length * range(.18, .39), r = radius * .45;
            double arc = extent * range(-.061, .061), wave = range(0, 3.);
            double base = SCALE * bend(0, arc, r, wave), front = SCALE * extent * .5;
            stroke(u + front * Math.cos(turn) + base * Math.sin(turn),
                    v + front * Math.sin(turn) - base * Math.cos(turn),
                    turn, extent, r, arc, wood, true, wave);
        }
    }

    // Some intact sprigs still carry green needles. Filter the same shoot
    // that supplies the fir crowns, in premultiplied space before compositing.
    private void spray(BufferedImage shoot) {
        int x = random.nextInt(SIZE), y = random.nextInt(SIZE);
        double width = SCALE * range(115, 323), age = range(0., 1.), angle = range(0, 2 * Math.PI);
        double dx = Math.cos(angle) / width, dy = Math.sin(angle) / width;
        double flip = (random.nextBoolean() ? -1 : 1) * range(.93, 1.6);
        int limit = (int) (width * .66) + 1;
        int samples = 4;
        for (int j = -limit; j <= limit; j++) for (int i = -limit; i <= limit; i++) {
            double value = 0, coverage = 0;
            for (int sy = 0; sy < samples; sy++) for (int sx = 0; sx < samples; sx++) {
                double u = i + (sx + .5) / samples - .5;
                double v = j + (sy + .5) / samples - .5;
                int col = (int) Math.floor((.5 + u * dx + v * dy) * shoot.getWidth());
                int row = (int) Math.floor((.5 + flip * (v * dx - u * dy) * 1.5) * shoot.getHeight());
                if (col < 0 || row < 0 || col >= shoot.getWidth() || row >= .93 * shoot.getHeight()) continue;
                int p = shoot.getRGB(col, row);
                double alpha = (p >>> 24) / 255.;
                value += alpha * (.25 * (p >> 16 & 255) + .62 * (p >> 8 & 255) + .13 * (p & 255));
                coverage += alpha;
            }
            if (coverage == 0) continue;
            double luminance = value / coverage;
            int color = channel(luminance * (.8 + .88 * age)) << 16 |
                    channel(luminance * (1.07 + .09 * age)) << 8 | channel(luminance * .54);
            int k = index(x + i, y + j);
            double cover = coverage / (samples * samples);
            paint[k] = blend(paint[k], color, cover);
            lift[k] += (float) (cover * (1.72 + .012 * luminance));
        }
    }

    private static double bend(double f, double bow, double radius, double phase) {
        double t = 2 * f - 1;
        return bow * t * t + .26 * radius * Math.sin(phase + f * 12);
    }

    private void shed(int heaps) {
        for (int i = 0; i < heaps; i++) {
            double x = range(0, SIZE), y = range(0, SIZE);
            double bearing = range(0, Math.PI), spread = range(15, 86);
            double age = range(.53, 1.44);
            int count = 12 + random.nextInt(99);
            for (int j = 0; j < count; j++) {
                int color = NEEDLES[random.nextInt(NEEDLES.length)];
                double length = range(17, 72), radius = range(.73, 1.24);
                double angle = bearing + random.nextGaussian() * 1.1 + (random.nextBoolean() ? Math.PI : 0);
                stroke(x + spread * random.nextGaussian(), y + spread * random.nextGaussian(),
                        angle, length, radius, length * range(-.12, .12), tint(color, age), false, 0);
            }
        }
    }

    private double range(double lo, double hi) {
        return lo + random.nextDouble() * (hi - lo);
    }

    // Walk perpendicular to the long dimension. The edge is integrated over
    // a texel so fine tips survive reduction without a line of isolated dots.
    private void stroke(double x, double y, double angle, double length, double radius, double bow,
                        int color, boolean wood, double phase) {
        double dx = Math.cos(angle), dy = Math.sin(angle);
        double span = (1.3 * radius + Math.abs(bow)) * SCALE + 1;
        double extent = length * SCALE;
        boolean vertical = Math.abs(dy) > Math.abs(dx);
        double along = vertical ? dy : dx, across = vertical ? dx : dy;
        double a = vertical ? y : x, b = vertical ? x : y;
        int start = (int) Math.floor(a - Math.abs(extent * along) * .5 - span);
        int end = (int) Math.ceil(a + Math.abs(extent * along) * .5 + span);
        for (int i = start; i <= end; i++) {
            double line = b + (i - a) * across / along;
            double extentB = span / Math.abs(along);
            for (int j = (int) Math.floor(line - extentB); j <= line + extentB; j++) {
                int u = vertical ? j : i, v = vertical ? i : j;
                double f = .5 + ((u - x) * dx + (v - y) * dy) / extent;
                if (f < 0 || f > 1) continue;
                double t = 2 * f - 1;
                double bend = wood ? bend(f, bow, radius, phase) : bow * t * t;
                double lateral = ((v - y) * dx - (u - x) * dy) / SCALE - bend;
                double half = radius * (wood ? 1 - .51 * f : .57 + 2.23 * f - 2.72 * f * f);
                double cover = Math.min(1., .5 + (half - Math.abs(lateral)) * SCALE);
                if (cover <= 0) continue;
                double crest = Math.sqrt(Math.max(0., 1. - lateral * lateral / (half * half)));
                double height = half * (.38 + .75 * crest);
                double light = .79 + .22 * f + .12 * crest;
                if (wood) {
                    light += .16 * Math.cos(1.9 * lateral - 3 * f + phase) + range(-.13, .13);
                    if (f < .021 || f > .95) light *= 1.59;
                }
                int k = index(u, v);
                paint[k] = blend(paint[k], tint(color, light), cover);
                lift[k] += (float) (cover * Math.max(.23 * height, height - .47 * lift[k]));
            }
        }
    }

    private static int index(int x, int y) {
        return Math.floorMod(y, SIZE) * SIZE + Math.floorMod(x, SIZE);
    }

    private static int channel(double v) {
        return (int) Math.clamp(v + .5, 0., 255.);
    }

    private static int tint(int c, double light) {
        return channel(light * (c >> 16 & 255)) << 16
                | channel(light * (c >> 8 & 255)) << 8 | channel(light * (c & 255));
    }

    private static int blend(int old, int color, double cover) {
        double keep = 1 - cover;
        int alpha = channel((old >>> 24) * keep + cover * 255);
        int rgb = 0;
        for (int s = 0; s < 24; s += 8) {
            int value = channel(keep * (old >> s & 255) + cover * (color >> s & 255));
            rgb |= Math.min(value, alpha) << s;
        }
        return alpha << 24 | rgb;
    }

    void colour(int[] chart) {
        for (int y = 0; y < COLOUR; y++) for (int x = 0; x < COLOUR; x++) {
            int at = y * COLOUR + x, k = index(x - APRON, y - APRON);
            int c = chart[at], cover = paint[k];
            double r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            double luma = .26 * r + .61 * g + .13 * b;
            // The bright broadleaf remnants have weathered under the conifers.
            double age = Math.clamp((r - b - 38.) / 81., 0., 1.);
            int soil = channel(r + (.98 * luma - r) * age * .64) << 16
                    | channel(g + (.89 * luma - g) * age * .65) << 8
                    | channel(b + (.67 * luma - b) * age * .64);
            chart[at] = tint(soil, 1. - (cover >>> 24) / 255.) + (cover & 0xffffff);
        }
    }

    private double mean(int x, int y) {
        return .25 * (lift[index(x, y)] + lift[index(x + 1, y)] + lift[index(x, y + 1)] + lift[index(x + 1, y + 1)]);
    }

    // Downsample in the shared UV chart. The height derivative is measured in
    // metres per metre and Y points up in the OpenGL normal scan.
    void material(BufferedImage atlas, int panel) {
        // Restore contrast lost when a narrow crest shares a normal texel with the soil.
        double slope = 1.85 * SCALE / 4;
        int[] shadows = new int[HEIGHT * HEIGHT];
        int left = panel % 4 * SURFACE, top = panel / 4 * SURFACE;
        for (int y = 0; y < SURFACE; y++) for (int x = 0; x < SURFACE; x++) {
            int u = 2 * x - APRON, v = 2 * y - APRON;
            double h = mean(u, v);
            double a = mean(u - 2, v), b = mean(u + 2, v), c = mean(u, v - 2), d = mean(u, v + 2);
            double weight = Math.min(.87, .82 * h);
            int material = atlas.getRGB(left + x, top + y);
            double nx = (material >> 16 & 255) / 127.5 - 1, ny = (material >> 8 & 255) / 127.5 - 1;
            double nz = Math.sqrt(Math.max(.001, 1 - nx * nx - ny * ny));
            nx = (1 - .72 * weight) * nx / nz - (b - a) * slope;
            ny = (1 - .72 * weight) * ny / nz + (d - c) * slope;
            double inv = 127.5 / Math.sqrt(1 + nx * nx + ny * ny);
            double rough = (1 - weight) * (material & 255) + weight * (178 + 27 * Math.min(1, h / 3));
            atlas.setRGB(left + x, top + y,
                    channel(127.5 + nx * inv) << 16 | channel(127.5 + ny * inv) << 8 | channel(rough));
            double hollow = Math.max(0, a - h) + Math.max(0, b - h) + Math.max(0, c - h) + Math.max(0, d - h);
            shadows[(y / 2) * HEIGHT + x / 2] += channel(255. / (1. + .268 * hollow));
        }
        for (int i = 0; i < shadows.length; i++) {
            int x = panel * HEIGHT + i % HEIGHT, y = 2 * SURFACE + i / HEIGHT;
            int open = atlas.getRGB(x, y) & 255;
            atlas.setRGB(x, y, 0x010101 * channel(open * shadows[i] / (4. * 255)));
        }
    }

    void displacement(BufferedImage atlas, int panel) {
        var heights = atlas.getRaster();
        for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < HEIGHT; x++) {
            int u = 4 * x - APRON, v = 4 * y - APRON;
            double h = .25 * (mean(u, v) + mean(u + 2, v) + mean(u, v + 2) + mean(u + 2, v + 2));
            // The soil profile uses 82 mm of relief with a chart gain of 0.9.
            int level = heights.getSample(panel * HEIGHT + x, y, 0);
            heights.setSample(panel * HEIGHT + x, y, 0, channel(level + h * 255. / (82. * .9)));
        }
    }

}
