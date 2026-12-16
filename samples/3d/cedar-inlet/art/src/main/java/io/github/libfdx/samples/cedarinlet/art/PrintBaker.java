package io.github.libfdx.samples.cedarinlet.art;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Clock face, woven rug, book covers and labels for the cabin. Alpha records
 * the worn gold tooling independently of the underlying leather.
 */
public final class PrintBaker {
    private final BufferedImage sheet = new BufferedImage(1536, 768, BufferedImage.TYPE_INT_ARGB);
    private final Random jitter = new Random(95848);

    private PrintBaker() {
    }

    public static void main(String[] args) throws IOException {
        PrintBaker press = new PrintBaker();
        press.binding(8, 8, 512, 532, 0x793427, 0xe8bc68, false, false);
        press.binding(544, 8, 334, 508, 0x2b5048, 0xd5b779, true, false);
        press.binding(8, 558, 380, 60, 0x692d21, 0xe3b768, false, true);
        press.binding(8, 638, 380, 60, 0x244137, 0xe4bf78, true, true);
        press.labels();
        press.pantry();
        press.dial();
        press.runner();
        ImageIO.write(press.sheet, "png", Path.of(args[0]).toFile());
    }

    private static Graphics2D draw(BufferedImage source) {
        Graphics2D g = source.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(Color.WHITE);
        return g;
    }

    private static void title(Graphics2D g, String text, int x, int y, int width, int height, boolean roman) {
        var font = new Font(roman ? Font.SERIF : Font.SANS_SERIF, Font.BOLD, 72);
        var shape = font.createGlyphVector(g.getFontRenderContext(), text).getOutline();
        var bounds = shape.getBounds2D();
        var fit = AffineTransform.getTranslateInstance(x, y);
        fit.scale(width / bounds.getWidth(), height / bounds.getHeight());
        fit.translate(-bounds.getCenterX(), -bounds.getCenterY());
        g.fill(fit.createTransformedShape(shape));
    }

    private void dial() {
        var face = new BufferedImage(512, 512, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = draw(face);
        var black = new Color(0x272024);
        g.setColor(new Color(0xe5d6af));
        g.fillRect(0, 0, 512, 512);
        g.translate(256, 256);
        g.setColor(black);
        g.setStroke(new BasicStroke(2.6f));
        g.drawOval(-226, -226, 452, 452);
        g.setStroke(new BasicStroke(1.2f));
        g.drawOval(-232, -232, 464, 464);
        g.drawOval(-198, -198, 396, 396);
        for (int i = 0; i < 60; i++) {
            if (i % 5 == 0) {
                g.fillRect(-4, -225, 8, 26);
                g.fillOval(-3, -239, 6, 6);
            } else {
                g.fillRect(-1, -225, 2, 13);
            }
            g.rotate(Math.PI / 30);
        }
        for (int i = 1; i <= 12; i++) {
            double angle = Math.PI * i / 6;
            int x = (int) Math.round(Math.sin(angle) * 163), y = (int) Math.round(-Math.cos(angle) * 163);
            title(g, Integer.toString(i), x, y, i >= 10 ? 59 : i == 1 ? 24 : 34, 50, true);
        }
        g.setColor(new Color(0x906532));
        g.drawOval(-119, -119, 238, 238);
        g.drawOval(-115, -115, 230, 230);
        g.setColor(new Color(0x44382d));
        g.setStroke(new BasicStroke(1.8f));
        fir(g, 0, -64, 40);
        fir(g, -11, -64, 29);
        fir(g, 9, -64, 24);
        g.drawLine(-24, -64, 24, -64);
        title(g, "8 DAYS", 0, 83, 60, 11, true);
        g.dispose();
        for (int y = 0; y < 512; y++) {
            for (int x = 0; x < 512; x++) {
                double rim = Math.clamp((Math.hypot(x - 256, y - 256) - 212) / 34, 0., 1.);
                double stain = Math.max(0., grain(x, y, 19) + .51 * grain(x, y, 5) - .315);
                double wear = .047 * grain(x, y, 35) + .029 * jitter.nextGaussian() - rim * rim * .23;
                int source = face.getRGB(x, y);
                int pigment = 0xff000000;
                for (int shift = 0; shift <= 16; shift += 8) {
                    double ink = (source >> shift & 255) * (1. + wear - stain * (.74 - .021 * shift));
                    pigment |= Math.clamp((int) Math.round(ink), 0, 255) << shift;
                }
                sheet.setRGB(1024 + x, y, pigment);
            }
        }
    }

    // One quarter of a reversible, two-axis symmetric wool runner.
    // Sample at 3.5 mm intervals. The two selvedges have a denser binding.
    private void runner() {
        for (int j = -8; j < 248; j++) {
            for (int i = -8; i < 358; i++) {
                int x = Math.clamp(i, 0, 349), y = Math.clamp(j, 0, 239);
                int end = (int) Math.round(x + 1.8 * grain(y, x, 24) + noise(y, x));
                int side = (int) Math.round(y + 1.4 * grain(x, y, 27) + noise(x, y));
                int yarn = yarn(end, side);
                double pick = ((x ^ y) & 1) == 0 ? .047 : -.047;
                double light = 1. + pick + grain(x, y, 13) * .17 + grain(x, y, 41) * .23
                        + noise(x, 0) * .148 + noise(0, y) * .109 + .073 * jitter.nextGaussian();
                int fiber = 0xff000000;
                for (int shift = 0; shift <= 16; shift += 8) {
                    double value = (yarn >> shift & 255) * light;
                    fiber |= Math.clamp((int) Math.round(value), 0, 255) << shift;
                }
                sheet.setRGB(1032 + i, 520 + j, fiber);
            }
        }
    }

    private static int yarn(int end, int side) {
        int pine = 0x345552, teal = 0x55766d, dark = 0x233e3b, red = 0x993e2f, ochre = 0xb7824c, flax = 0xdac099;
        int hem = Math.min(side, end);
        if (hem < 4) return hem < 2 ? dark : teal;
        if (hem < 11) return pine;
        if (hem < 17) return hem == 13 || hem == 14 ? ochre : dark;
        if (hem < 36) {
            int along = end < side ? side : end;
            int tooth = Math.abs(Math.floorMod(along - 27, 20) - 10) + Math.abs(hem - 26);
            if (tooth < 3) return ochre;
            if (tooth < 7) return pine;
            if (tooth == 7) return flax;
            return end < side ? red : teal;
        }
        if (hem < 43) return hem == 39 ? flax : dark;
        if (end < 66) return end >= 48 && end < 57 ? red : pine;
        double x = Math.abs(Math.IEEEremainder(349.5 - end, 174.));
        double y = 1.2 * Math.abs(Math.IEEEremainder(239.5 - side, 130.));
        double diamond = x + y;
        if (diamond < 9) return flax;
        if (diamond < 16) return dark;
        if (diamond < 19) return ochre;
        if (diamond < 35 && (Math.min(x, y) < 8 || Math.abs(x - y) < 7)) return red;
        if (diamond < 45) return teal;
        if (diamond < 50) return dark;
        if (diamond < 52) return ochre;
        if (diamond < 61) return red;
        if (diamond < 65 || diamond > 135) return dark;
        if (diamond > 125) return teal;
        return pine;
    }

    private void binding(int x, int y, int width, int height, int leather, int foil, boolean marine, boolean spine) {
        var stamp = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = draw(stamp);
        if (spine) {
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(14, 6, width - 28, height - 12, 9, 9);
            title(g, marine ? "TIDE TABLES" : "CEDAR INLET", width / 2, height / 2, 262, 21, true);
            g.fillOval(27, 26, 8, 8);
            g.fillOval(width - 35, 26, 8, 8);
        } else {
            g.setStroke(new BasicStroke(2.4f));
            g.drawRoundRect(44, 25, width - 68, height - 50, 11, 11);
            g.setStroke(new BasicStroke(1.2f));
            g.drawRoundRect(50, 31, width - 80, height - 62, 11, 11);
            for (int a : new int[] {55, width - 35}) {
                for (int b : new int[] {36, height - 36}) {
                    g.fillPolygon(new int[] {a, a + 7, a, a - 7}, new int[] {b - 7, b, b + 7, b}, 4);
                }
            }
            int mid = width / 2 + 10;
            if (marine) {
                title(g, "TIDE", mid, 100, 117, 32, true);
                title(g, "TABLES", mid, 142, 169, 30, true);
                title(g, "NORTH PACIFIC", mid, 410, 162, 14, false);
                compass(g, mid, 272);
            } else {
                title(g, "CEDAR INLET", mid, 104, 341, 36, true);
                title(g, "F I E L D   N O T E S", mid, 439, 221, 18, false);
                title(g, "V O L .   I I I", mid, 474, 96, 10, true);
                g.drawLine(mid - 135, 146, mid - 10, 146);
                g.drawLine(mid + 10, 146, mid + 135, 146);
                g.fillOval(mid - 4, 142, 8, 8);
                landscape(g, mid, 283);
            }
        }
        g.dispose();
        for (int j = -8; j < height + 8; j++) {
            for (int i = -8; i < width + 8; i++) {
                int u = Math.clamp(i, 0, width - 1), v = Math.clamp(j, 0, height - 1);
                double edge = Math.min(Math.min(u, v), Math.min(width - 1 - u, height - 1 - v));
                double fold = spine ? 0 : Math.exp(-.059 * (u - 19.) * (u - 19.));
                double scuff = Math.exp(-.093 * edge) * (.46 + .54 * jitter.nextDouble());
                double wear = grain(i, j, 17) * .13 + grain(i, j, 49) * .18 + grain(i, j, 2) * .16;
                double light = 1. + .38 * scuff - .4 * fold + .06 * jitter.nextGaussian() + wear;
                double gold = (stamp.getRGB(u, v) & 255) / 255.;
                gold *= Math.clamp(.958 + .62 * wear + .127 * jitter.nextGaussian(), .19, 1.);
                int pixel = (32 + (int) Math.round(gold * 215)) << 24;
                for (int shift = 0; shift <= 16; shift += 8) {
                    double stock = (leather >> shift & 255) * light + 24 * scuff;
                    double leaf = (foil >> shift & 255) * (1. + .6 * wear);
                    pixel |= Math.clamp((int) Math.round(stock + gold * (leaf - stock)), 0, 255) << shift;
                }
                sheet.setRGB(x + i, y + j, pixel);
            }
        }
    }

    private static double grain(int x, int y, int size) {
        double u = x / (double) size, v = y / (double) size;
        int a = (int) Math.floor(u), b = (int) Math.floor(v);
        u -= a;
        v -= b;
        return (noise(a, b) * (1 - u) + noise(a + 1, b) * u) * (1 - v)
                + (noise(a, b + 1) * (1 - u) + noise(a + 1, b + 1) * u) * v;
    }

    private static double noise(int x, int y) {
        int h = (x * 14731 + y * 83677) * 0x9e3779b9;
        h = (h ^ h >>> 16) * 0x85ebca6b;
        return ((h ^ h >>> 13) & 65535) / 65536. - .5;
    }

    private void landscape(Graphics2D g, int x, int y) {
        g.translate(x, y);
        g.setStroke(new BasicStroke(2));
        g.drawOval(-123, -119, 246, 238);
        g.setClip(new Ellipse2D.Double(-118, -114, 236, 228));
        g.drawOval(34, -80, 28, 28);
        g.setStroke(new BasicStroke(2.5f));
        int[] peaks = {-131, -88, -54, -36, 6, 47, 73, 102, 132};
        int[] ridge = {-3, -42, -19, -26, -75, -24, -48, -17, -30};
        g.drawPolyline(peaks, ridge, peaks.length);
        for (int i = 1; i < peaks.length; i++) {
            for (int u = peaks[i - 1] + 2; u < peaks[i]; u += 4) {
                double t = (u - peaks[i - 1]) / (double) (peaks[i] - peaks[i - 1]);
                int v = 2 + (int) Math.round(ridge[i - 1] * (1 - t) + ridge[i] * t);
                int h = jitter.nextInt(5, i % 2 == 0 ? 19 : 39);
                g.drawLine(u, v, u + (int) (h * (i % 2 == 0 ? .27 : -.51)), v + h);
            }
        }
        g.setStroke(new BasicStroke(1.4f));
        for (int u = -118; u < 118; u += 4) {
            int root = 25 - u * u / 560;
            fir(g, u, root, jitter.nextInt(8, 31));
        }
        g.setStroke(new BasicStroke(2));
        for (int row = 29; row < 120; row += 6) {
            for (int u = -120; u < 120; u += jitter.nextInt(21, 58)) {
                g.drawLine(u, row, u + jitter.nextInt(9, 32), row);
            }
        }
        g.setColor(Color.BLACK);
        g.fillPolygon(new int[]{-130, 0, -26, -130}, new int[]{25, 86, 121, 121}, 4);
        g.setColor(Color.WHITE);
        g.drawLine(-120, 34, 1, 88);
        fir(g, -74, 69, 145);
        fir(g, -38, 85, 85);
        fir(g, 86, 88, 106);
        g.setStroke(new BasicStroke(3));
        g.drawArc(0, 32, 66, 24, 185, 169);
        g.drawLine(15, 52, 53, 52);
        g.setStroke(new BasicStroke(2));
        g.drawLine(29, 50, 51, 68);
    }

    private void fir(Graphics2D g, int x, int foot, int length) {
        int top = foot - length;
        g.drawLine(x, foot, x, top);
        for (int i = 3; i < length * .89; i += 3) {
            int reach = (int) (i * (.11 + .14 * jitter.nextFloat()));
            g.drawLine(x - reach, top + i + reach / 2, x, top + i);
            g.drawLine(x, top + i, x + reach, top + i + reach / 3);
        }
    }

    private static void compass(Graphics2D g, int x, int y) {
        g.translate(x, y);
        g.setStroke(new BasicStroke(1.7f));
        g.drawOval(-83, -83, 166, 166);
        g.drawOval(-89, -89, 178, 178);
        for (int i = 0; i < 16; i++) {
            double length = i % 4 == 0 ? 101 : i % 2 == 0 ? 72 : 46;
            var ray = new Path2D.Float();
            ray.moveTo(0, -length);
            ray.lineTo(7, -14);
            ray.lineTo(0, -10);
            ray.closePath();
            g.fill(ray);
            g.rotate(Math.PI / 8);
        }
        g.fillOval(-6, -6, 12, 12);
    }

    private void labels() {
        var g = draw(sheet);
        g.setColor(new Color(0xd5c49c));
        g.fillRect(528, 524, 257, 144);
        g.setColor(new Color(0x71352b));
        g.setStroke(new BasicStroke(3.3f));
        g.drawRoundRect(543, 538, 228, 116, 21, 21);
        title(g, "WILD BERRY", 657, 598, 188, 23, true);
        title(g, "P R E S E R V E", 657, 629, 119, 12, false);
        g.fillOval(644, 560, 14, 15);
        g.fillOval(657, 561, 13, 16);
        g.setColor(new Color(0x394f38));
        g.fillArc(633, 550, 26, 17, 5, 170);
        g.fillArc(653, 550, 26, 18, 10, 175);
        g.drawLine(563, 565, 622, 565);
        g.drawLine(691, 565, 749, 565);
        g.setColor(new Color(0xc49658));
        g.fillRect(794, 526, 190, 152);
        g.setColor(new Color(0x422318));
        g.drawRect(808, 540, 162, 124);
        title(g, "MAPLE", 889, 609, 124, 24, true);
        title(g, "S Y R U P", 889, 640, 82, 14, false);
        g.setColor(new Color(0x8c3323));
        g.fillPolygon(new int[] {889, 896, 898, 911, 905, 912, 892, 889, 886, 866, 873, 867, 880, 882},
                new int[] {547, 563, 555, 551, 566, 569, 581, 588, 581, 569, 566, 551, 555, 563}, 14);
        g.setColor(new Color(0x16383a));
        g.fillRect(887, 4, 134, 134);
        g.setColor(new Color(0xeacc88));
        g.drawOval(901, 18, 106, 106);
        g.drawPolyline(new int[] {914, 942, 960, 971, 995}, new int[] {72, 47, 67, 53, 72}, 5);
        fir(g, 953, 77, 43);
        title(g, "SUMMIT", 954, 89, 74, 13, false);
        g.dispose();
    }

    private void pantry() {
        label(888, 142, 134, 94, "MILK", "CREAMERY", 0xe7d6b4, 0x344c60, MOUNTAINS);
        label(888, 236, 134, 94, "HONEY", "WILDFLOWER", 0xe1bd72, 0x65381d, FRUIT);
        label(888, 330, 134, 94, "OATS", "STONE MILL", 0xb33925, 0xecc785, LEAVES);
        label(888, 424, 134, 94, "SALT", "PACIFIC", 0x2c494b, 0xdbc99b, FRAME);
        label(398, 550, 128, 106, "CIDER", "ORCHARD", 0xc8ad7f, 0x642727, FRUIT);
        label(398, 656, 128, 106, "OIL", "OLIVE", 0x34472d, 0xeacf83, MOUNTAINS);
        label(1, 708, 131, 59, "THYME", "", 0xdfce90, 0x4c542e, LEAVES);
        label(132, 708, 131, 59, "CLOVES", "", 0xcda66a, 0x702420, FRAME);
        label(263, 708, 131, 59, "SAGE", "", 0x37594a, 0xd7c198, LEAVES);
        label(526, 684, 99, 84, "PLUM", "PRESERVE", 0xe4ca9a, 0x572640, FRUIT);
        label(625, 684, 99, 84, "TEA", "PEKOE", 0x6f2829, 0xe8cda1, FRAME);
        label(724, 684, 99, 84, "PEAR", "CHUTNEY", 0xd6bd73, 0x41553a, FRUIT);
        label(823, 684, 99, 84, "COCOA", "DUTCH", 0x4a2d20, 0xe1be78, FRAME);
        label(922, 684, 99, 84, "DILL", "PICKLES", 0xe4ce94, 0x355239, LEAVES);
    }

    private static final int MOUNTAINS = 0;
    private static final int FRUIT = 1;
    private static final int LEAVES = 2;
    private static final int FRAME = 3;

    private void label(int x, int y, int width, int height, String name, String note, int paper, int ink, int design) {
        var g = draw(sheet);
        g.translate(x, y);
        g.setColor(new Color(paper));
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(ink));
        g.setStroke(new BasicStroke(2f));
        int cx = width / 2;
        int cy = height / 2;
        boolean strip = note.isEmpty();
        if (design == FRAME) {
            g.drawRoundRect(11, 11, width - 22, height - 22, 20, 20);
            g.setStroke(new BasicStroke(1f));
            g.drawRoundRect(14, 14, width - 28, height - 28, 17, 17);
        } else {
            g.drawRect(11, 11, width - 22, height - 22);
            for (int a : new int[] {12, width - 12}) {
                for (int b : new int[] {12, height - 12}) {
                    g.fillOval(a - 3, b - 3, 6, 6);
                }
            }
        }
        int wide = Math.min(width - 40, name.length() * 15);
        int letter = strip ? 14 : Math.min(height / 5, 19);
        if (strip) {
            title(g, name, cx, cy, wide, letter, true);
        } else {
            int baseline = cy + (design == FRAME ? -5 : 1);
            title(g, name, cx, baseline, wide, letter, true);
            title(g, note, cx, baseline + letter / 2 + 9, Math.min(width - 44, note.length() * 7), 8, false);
            int hy = baseline - letter / 2 - 9;
            if (design == FRUIT) {
                g.fillOval(cx - 6, hy - 3, 7, 8);
                g.fillOval(cx, hy - 3, 7, 8);
                g.fillArc(cx - 2, hy - 7, 11, 9, 15, 150);
                g.drawLine(18, hy, cx - 14, hy);
                g.drawLine(cx + 15, hy, width - 18, hy);
            } else if (design == MOUNTAINS) {
                g.drawPolyline(new int[] {cx - 26, cx - 10, cx + 4, cx + 10, cx + 26},
                        new int[] {hy + 3, hy - 8, hy + 2, hy - 4, hy + 3}, 5);
            } else if (design == LEAVES) {
                g.drawLine(cx - 18, hy + 4, cx + 16, hy - 3);
                for (int a = -1; a <= 1; a++) {
                    g.fillArc(cx + a * 7 - 5, hy - a - 5, 9, 9, 25, 130);
                }
            } else {
                g.drawLine(cx - 9, height - 23, cx + 8, height - 23);
            }
        }
        g.dispose();
    }

}
