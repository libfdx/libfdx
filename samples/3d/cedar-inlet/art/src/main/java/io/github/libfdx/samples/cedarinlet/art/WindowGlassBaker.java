package io.github.libfdx.samples.cedarinlet.art;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** RGB are linear coverage of glass, glinting facets and dark fracture faces. Alpha is a separate rain film. */
public final class WindowGlassBaker {
    private static final int TILE = 256, SAMPLES = 4;
    private final Random random = new Random(47115);
    private final BufferedImage sheet = new BufferedImage(TILE * SAMPLES, TILE * SAMPLES, BufferedImage.TYPE_INT_RGB);
    private final Graphics2D pen = sheet.createGraphics();

    public static void main(String[] args) throws IOException {
        var baker = new WindowGlassBaker();
        try {
            ImageIO.write(baker.bake(), "png", Path.of(args[0]).toFile());
        } finally {
            baker.pen.dispose();
        }
    }

    private BufferedImage bake() {
        var atlas = new BufferedImage(4 * TILE, 4 * TILE, BufferedImage.TYPE_INT_ARGB);
        var film = new RainFilm();
        pen.scale(SAMPLES, SAMPLES);
        for (int tile = 0; tile < 16; tile++) {
            pen.setColor(Color.RED);
            pen.fillRect(0, 0, TILE, TILE);
            if (tile < 4) impact(tile);
            else breakOut(CONTOURS[tile - 4]);
            // Integrate narrow hairlines as coverage in linear space, including at the hole boundary.
            for (int y = 0; y < TILE; y++) {
                for (int x = 0; x < TILE; x++) {
                    int red = 0, green = 0, blue = 0;
                    for (int v = 0; v < SAMPLES; v++) {
                        for (int u = 0; u < SAMPLES; u++) {
                            int rgb = sheet.getRGB(x * SAMPLES + u, y * SAMPLES + v);
                            red += rgb >> 16 & 255;
                            green += rgb >> 8 & 255;
                            blue += rgb & 255;
                        }
                    }
                    int area = SAMPLES * SAMPLES;
                    int u = tile % 4 * TILE + x, v = tile / 4 * TILE + y;
                    atlas.setRGB(u, v, film.sample(u, v) << 24 | red / area << 16 | green / area << 8 | blue / area);
                }
            }
        }
        return atlas;
    }

    // A separate random stream keeps every break and hairline intact.
    // The rain texture wraps over the full sheet, including across tile edges.
    private static final class RainFilm {
        private static final int SIZE = 4 * TILE;
        private final Random random = new Random(912641);
        private final float[] deposit = new float[SIZE * SIZE];

        RainFilm() {
            for (int i = 0; i < 276; i++) {
                double x = random.nextDouble(SIZE), y = random.nextDouble(SIZE);
                double radius = random.nextDouble(1.15, 3.89);
                double life = random.nextDouble(43, 482);
                double salt = random.nextDouble(.18, .85);
                double dx = 0;
                for (int j = 0; j < life; j++) {
                    // Contact line of a descending bead. A wider wet patch
                    // leaves two faint tracks with a rinsed channel between.
                    double w = radius * (.45 + .55 * j / life);
                    double wet = salt * Math.min(1., j / 25.) * random.nextDouble(.7, 1.);
                    for (int k = (int) (x - w - 2); k <= x + w + 2; k++) {
                        double d = Math.abs(k - x) - w;
                        double ridge = Math.max(0., 1. - .74 * Math.abs(d));
                        leave(k, (int) y, wet * (.44 * ridge + (d < 0 ? -.081 : 0.)));
                    }
                    dx = dx * .85 + random.nextGaussian() * .042;
                    x += dx;
                    y++;
                }
                bead(x, y, 1.08 * radius, salt);
            }
            // Beads gather in damp patches, leaving crescents as the glass dries.
            for (int i = 0; i < 226; i++) {
                double x = random.nextDouble(SIZE), y = random.nextDouble(SIZE);
                double density = random.nextDouble(.17, .83);
                int specks = random.nextInt(12, 142);
                for (int j = 0; j < specks; j++) {
                    double radius = .31 + 2.7 * Math.pow(random.nextDouble(), 6.);
                    bead(x + 37 * random.nextGaussian(), y + 71 * random.nextGaussian(),
                            radius, density * random.nextDouble(.21, 1.));
                }
            }
        }

        private void bead(double x, double y, double radius, double salt) {
            double ry = radius * random.nextDouble(.83, 1.36);
            double skew = random.nextDouble(-.22, .22);
            for (int j = (int) (y - ry - 1); j <= y + ry + 1; j++) {
                for (int i = (int) (x - radius - 1); i <= x + radius + 1; i++) {
                    double v = (j - y) / ry;
                    double d = radius * (Math.hypot((i - x) / radius + skew * v, v) - 1. - .14 * v);
                    double ring = Math.max(0., 1. - Math.abs(d));
                    double crescent = ring * Math.max(0., .46 + .49 * v);
                    leave(i, j, salt * (crescent + (d < 0 ? .26 : 0.)) * random.nextDouble(.72, 1.));
                }
            }
        }

        private void leave(int x, int y, double amount) {
            deposit[Math.floorMod(y, SIZE) * SIZE + Math.floorMod(x, SIZE)] += (float) amount;
        }

        int sample(int x, int y) {
            // Keep RGB defined even in a browser decoder using premultiplied storage.
            return 128 + 4 * Math.round(31 * Math.clamp(.19355f + deposit[y * SIZE + x], 0f, 1f));
        }

    }

    private record Point(double x, double y) {
        Point along(double angle, double length) {
            return new Point(x + length * Math.cos(angle), y + length * Math.sin(angle));
        }

    }

    // Clockwise outlines of the lost pieces in pane coordinates. Extend cuts
    // beyond the sash so a break can take out a corner or most of a light.
    private static final int[][] CONTOURS = {
        {73, 91, 91, 67, 96, 78, 133, 63, 118, 89, 122, 102, 99, 113, 81, 145, 85, 111, 61, 100},
        {111, -4, 201, -4, 150, 19, 133, 68, 124, 49, 101, 34, 98, 25, 54, 5},
        {-5, 148, 69, 178, 75, 201, 132, 230, 118, 238, 142, 264, -5, 264},
        {129, 173, 109, 148, 133, 141, 168, 96, 166, 132, 195, 139, 218, 175, 192, 171,
                177, 198, 142, 211, 98, 206},
        {-5, -5, 199, -5, 153, 44, 125, 54, 117, 115, 102, 156, 88, 101, 44, 151, -5, 169},
        {31, -5, 265, -5, 265, 105, 216, 81, 175, 104, 146, 97, 128, 113, 88, 185, 100, 95, 72, 74},
        {30, 120, 56, 101, 53, 65, 122, 87, 211, 45, 181, 82, 215, 111, 196, 147, 215, 188,
                165, 169, 122, 188, 111, 227, 93, 198, 53, 179},
        {-5, 66, 116, 103, 145, 43, 148, 74, 212, 13, 264, 3, 264, 159, 211, 139, 174, 156,
                91, 159, 65, 208, 31, 205, -5, 219},
        {-5, -5, 63, -5, 92, 82, 94, 33, 156, -5, 260, -5, 260, 80, 231, 111, 226, 152,
                160, 146, 121, 177, 106, 236, 26, 174, -5, 171},
        {-5, 14, 105, 39, 161, -5, 228, -5, 188, 108, 234, 95, 263, 163, 263, 260,
                81, 260, 72, 213, 38, 177, 31, 101, -5, 115},
        {-5, -5, 261, -5, 261, 198, 189, 121, 210, 168, 205, 184, 137, 225, 56, 241, 22, 197, -5, 204},
        {-5, 101, 65, 61, 72, 14, 150, -5, 240, -5, 234, 64, 261, 121, 261, 247, 158, 199, 192, 262,
                64, 262, 17, 163, -5, 153}
    };

    private void impact(int tile) {
        Point hit = new Point(random.nextDouble(45, 211), tile % 2 == 0 ? 10 : random.nextDouble(75, 181));
        int rays = 4 + tile;
        for (int i = 0; i < rays; i++) {
            double angle = (i + random.nextDouble()) * 2 * Math.PI / rays;
            split(hit, angle, random.nextDouble(48, 205), 1);
        }
    }

    private void breakOut(int[] contour) {
        var hole = new Path2D.Double();
        Point a = new Point(contour[0], contour[1]);
        hole.moveTo(a.x, a.y);
        for (int i = 2; i <= contour.length; i += 2) {
            int j = i % contour.length;
            var b = new Point(contour[j], contour[j + 1]);
            chip(hole, a, b);
            if (b.x > 0 && b.y > 0 && b.x < TILE && b.y < TILE && random.nextDouble() < .59) {
                double angle = Math.atan2(b.y - a.y, b.x - a.x) - random.nextDouble(.11, 1.41);
                split(b, angle, random.nextDouble(26, 151), 1);
            }
            a = b;
        }
        pen.setColor(Color.BLACK);
        pen.fill(hole);
    }

    private void split(Point p, double heading, double remaining, double strength) {
        while (remaining > 0) {
            double length = random.nextDouble(5, 24);
            heading += random.nextGaussian() * .16;
            Point tip = p.along(heading, length);
            double weight = strength * Math.min(1., remaining / 35.);
            facet(p, tip, .38 + .92 * weight, weight);
            if (strength == 1 && remaining > 30 && random.nextDouble() < .28) {
                double turn = random.nextBoolean() ? .94 : -.94;
                split(tip, heading + turn, random.nextDouble(8, 43), .48);
            }
            p = tip;
            remaining -= length;
        }
    }

    private void chip(Path2D.Double hole, Point a, Point b) {
        double distance = Math.hypot(b.y - a.y, b.x - a.x);
        if (distance > 9) {
            double f = random.nextDouble(.27, .73);
            double bend = random.nextGaussian() * (distance > 28 ? .023 : .046);
            var mid = new Point(a.x + (b.x - a.x) * f - (b.y - a.y) * bend,
                    a.y + (b.y - a.y) * f + (b.x - a.x) * bend);
            chip(hole, a, mid);
            chip(hole, mid, b);
            return;
        }
        facet(a, b, random.nextDouble(2.3, 5.1), 1);
        hole.lineTo(b.x, b.y);
    }

    private void facet(Point a, Point b, double width, double strength) {
        var line = new Line2D.Double(a.x, a.y, b.x, b.y);
        pen.setColor(new Color(255, 0, (int) (strength * random.nextInt(115, 256))));
        pen.setStroke(new BasicStroke((float) width));
        pen.draw(line);
        pen.setColor(new Color(255, (int) (strength * random.nextInt(35, 256)), 0));
        pen.setStroke(new BasicStroke((float) (width * random.nextDouble(.24, .68))));
        pen.draw(line);
    }

}
