package io.github.libfdx.samples.cedarinlet.art;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Periodic wind slopes, their second moment and an independent foam field in alpha. */
public final class WindRippleBaker {
    private WindRippleBaker() {
    }

    // Warp the boundaries of air pockets at several scales. The strand and
    // crest sample this field with different velocities and mip footprints.
    private static final class Foam {
        private final double[] field = new Random(2418).doubles(256 * 256).toArray();

        private double grid(int x, int y, int size) {
            return field[(x & (size - 1)) + ((y & (size - 1)) << 8)];
        }

        private double noise(double x, double y, int n) {
            int i = (int) Math.floor(x * n), j = (int) Math.floor(y * n);
            double u = x * n - i, v = y * n - j;
            u *= u * (3 - 2 * u);
            v *= v * (3 - 2 * v);
            double a = grid(i, j, n) * (1 - u) + grid(i + 1, j, n) * u;
            double b = grid(i, j + 1, n) * (1 - u) + grid(i + 1, j + 1, n) * u;
            return a * (1 - v) + b * v;
        }

        private int coverage(double u, double v) {
            double x = u + .052 * noise(u, v, 8) + .014 * noise(v, u, 32) + .006 * noise(u, v, 128);
            double y = v + .048 * noise(v, u, 8) + .017 * noise(u, v, 32) + .005 * noise(v, u, 128);
            double body = .56 * noise(x, y, 8) + .29 * noise(x, y, 32) + .15 * noise(x, y, 128);
            double rim = Math.abs(.68 * noise(x, y, 16) + .32 * noise(y, x, 64) - .5);
            double strands = Math.exp(-490 * rim * rim);
            double bubbles = noise(x, y, 256) - .5;
            return Math.clamp(Math.round(255 * (1.26 * body - .24 + .34 * strands + .37 * bubbles)), 0, 255);
        }

    }

    public static void main(String[] args) throws IOException {
        int size = 512;
        double[] dx = new double[size * size], dz = new double[size * size];
        var random = new Random(0xceda4);
        for (int i = 0; i < 160; i++) {
            double frequency = 5 * Math.pow(20, (i + .5) / 160);
            double angle = .32 + random.nextGaussian() * (.36 + .34 * i / 160.);
            int kx = (int) Math.round(frequency * Math.cos(angle));
            int kz = (int) Math.round(frequency * Math.sin(angle));
            double phase = random.nextDouble() * 2 * Math.PI;
            double weight = .0105 / Math.hypot(kx, kz);
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    double crest = Math.cos(2 * Math.PI / size * (kx * x + kz * z) + phase) * weight;
                    dx[z * size + x] += kx * crest;
                    dz[z * size + x] += kz * crest;
                }
            }
        }
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var foam = new Foam();
        for (int i = 0; i < dx.length; i++) {
            int r = Math.clamp(Math.round(128 + 360 * dx[i]), 0, 255);
            int g = Math.clamp(Math.round(128 + 360 * dz[i]), 0, 255);
            int b = Math.clamp(Math.round(2500 * (dx[i] * dx[i] + dz[i] * dz[i])), 0, 255);
            int alpha = foam.coverage((i % size + .5) / size, (i / size + .5) / size);
            image.setRGB(i % size, i / size, alpha << 24 | r << 16 | g << 8 | b);
        }
        ImageIO.write(image, "png", Path.of(args[0]).toFile());
    }

}
