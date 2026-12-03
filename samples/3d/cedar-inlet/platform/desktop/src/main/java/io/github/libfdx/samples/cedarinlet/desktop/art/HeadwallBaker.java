package io.github.libfdx.samples.cedarinlet.desktop.art;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Packs cliff-face lightness and a periodic height gradient into a single filterable sample. */
public final class HeadwallBaker {
    private static final int SIDE = 768, OVERLAP = 64;

    public static void main(String[] args) throws Exception {
        BufferedImage source = ImageIO.read(Path.of(args[0]).toFile());
        var patch = new BufferedImage(SIDE + OVERLAP, SIDE + OVERLAP, BufferedImage.TYPE_INT_RGB);
        var paint = patch.createGraphics();
        try {
            paint.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            paint.drawImage(source, 0, 0, patch.getWidth(), patch.getHeight(), null);
        } finally {
            paint.dispose();
        }
        var height = new float[SIDE * SIDE];
        for (int y = 0; y < SIDE; y++) {
            double sy = overlap(y);
            for (int x = 0; x < SIDE; x++) {
                double sx = overlap(x);
                int right = x < OVERLAP ? x + SIDE : x, bottom = y < OVERLAP ? y + SIDE : y;
                double topRow = (1 - sx) * lightness(patch, x, y) + sx * lightness(patch, right, y);
                double lowerRow = (1 - sx) * lightness(patch, x, bottom) + sx * lightness(patch, right, bottom);
                height[y * SIDE + x] = (float) ((1 - sy) * topRow + sy * lowerRow);
            }
        }
        var material = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < SIDE; y++) {
            for (int x = 0; x < SIDE; x++) {
                double gx = gradient(height, x, y, 1, 0), gy = gradient(height, x, y, 0, 1);
                material.setRGB(x, y, byteValue(.5 + .5 * gx) << 16 | byteValue(.5 + .5 * gy) << 8
                        | byteValue(height[y * SIDE + x]));
            }
        }
        ImageIO.write(material, "png", Path.of(args[1]).toFile());
    }

    private static double overlap(int i) {
        double t = Math.max(0, 1. - i / (double) OVERLAP);
        return t * t * (3 - 2 * t);
    }

    private static double lightness(BufferedImage image, int x, int y) {
        int rgb = image.getRGB(x, y);
        return (.23 * (rgb >> 16 & 255) + .62 * (rgb >> 8 & 255) + .15 * (rgb & 255)) / 255.;
    }

    private static double gradient(float[] height, int x, int y, int dx, int dy) {
        return 1.35 * difference(height, x, y, dx, dy) + .90 * difference(height, x, y, 4 * dx, 4 * dy)
                + .48 * difference(height, x, y, 12 * dx, 12 * dy);
    }

    private static double difference(float[] height, int x, int y, int dx, int dy) {
        return height[Math.floorMod(y + dy, SIDE) * SIDE + Math.floorMod(x + dx, SIDE)]
                - height[Math.floorMod(y - dy, SIDE) * SIDE + Math.floorMod(x - dx, SIDE)];
    }

    private static int byteValue(double value) {
        return (int) Math.round(255 * Math.clamp(value, 0., 1.));
    }

}
