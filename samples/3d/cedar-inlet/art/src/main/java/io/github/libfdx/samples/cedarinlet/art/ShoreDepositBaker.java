package io.github.libfdx.samples.cedarinlet.art;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** One periodic data texture for the wind-blown deposits and the focused light in the shallows.
 * RG store signed slopes, B stores fine reflectance and A stores refracted ray density. */
public final class ShoreDepositBaker {
    private static final int SIZE = 768;
    private static final double TAU = Math.PI * 2;

    private ShoreDepositBaker() {}

    public static void main(String[] args) throws IOException {
        var rng = new Random(24801);
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        double[] profile = new double[SIZE * SIZE], pigment = new double[profile.length];
        double[] rays = caustics();
        // Combine wind ripples, eroded crests and a finer aggregate. Offsets and
        // frequencies wrap along both axes, even for grains straddling an edge.
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            double u = TAU * x / SIZE, v = TAU * y / SIZE;
            double sweep = .74 * Math.sin(3 * u - v) + .51 * Math.sin(2 * u + 3 * v)
                    + .13 * Math.sin(7 * u + 5 * v);
            double ripple = Math.sin(2 * u + 9 * v + sweep) * (.58 + .27 * Math.sin(u + v))
                    + .21 * Math.sin(u - 14 * v + 1.5 * sweep) + .09 * Math.cos(3 * u + 24 * v - sweep);
            double grit = Math.clamp(rng.nextGaussian(), -2.5, 2.5);
            int i = y * SIZE + x;
            profile[i] = 1.32 * ripple + .14 * grit;
            pigment[i] = 126 + 12 * ripple + 23 * grit + 6 * Math.sin(3 * u + 4 * v);
        }
        for (int i = 0; i < 1400; i++) {
            int sx = rng.nextInt(SIZE), sy = rng.nextInt(SIZE);
            double a = 1.2 + Math.pow(rng.nextDouble(), 5) * 8, b = a * (.38 + .55 * rng.nextDouble());
            double angle = rng.nextDouble() * TAU, cs = Math.cos(angle), sn = Math.sin(angle);
            double color = rng.nextDouble() < .22 ? 231 : 16 + 64 * rng.nextDouble();
            int r = (int) Math.ceil(a);
            for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) {
                double dx = (cs * x + sn * y) / a, dy = (cs * y - sn * x) / b;
                double h = 1 - dx * dx - dy * dy;
                if (h <= 0) continue;
                int k = index(sx + x, sy + y);
                profile[k] += b * .51 * Math.sqrt(h);
                pigment[k] += (color - pigment[k]) * Math.min(1, 3 * h);
            }
        }
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            double dx = profile[index(x - 1, y)] - profile[index(x + 1, y)];
            double dy = profile[index(x, y - 1)] - profile[index(x, y + 1)];
            int i = y * SIZE + x;
            image.setRGB(x, y, (channel(48 + 64 * rays[i]) << 24) | (channel(128 + dx * 111) << 16)
                    | (channel(128 + dy * 111) << 8) | channel(pigment[i]));
        }
        ImageIO.write(image, "png", Path.of(args[0]).toFile());
    }

    private static int channel(double value) {
        return (int) Math.clamp(Math.round(value), 0, 255);
    }

    private static int index(int x, int y) {
        return Math.floorMod(y, SIZE) * SIZE + Math.floorMod(x, SIZE);
    }

    // Project sun rays through a periodic wave field onto a horizontal bed. The
    // small-angle refracted displacement is proportional to the surface gradient.
    private static double[] caustics() {
        var rng = new Random(1747);
        double[] rays = new double[SIZE * SIZE];
        double[] xs = new double[rays.length], ys = new double[rays.length];
        for (int i = 0; i < 32; i++) {
            double angle = rng.nextDouble() * TAU;
            int kx = (int) Math.round((6 + i * .4) * Math.cos(angle));
            int ky = (int) Math.round((6 + i * .4) * Math.sin(angle));
            double phase = rng.nextDouble() * TAU;
            double amplitude = SIZE * .0065 / Math.hypot(kx, ky);
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                double slope = amplitude * Math.cos(TAU * (kx * x + ky * y) / SIZE + phase);
                xs[y * SIZE + x] += kx * slope;
                ys[y * SIZE + x] += ky * slope;
            }
        }
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            double u = x + xs[y * SIZE + x], v = y + ys[y * SIZE + x];
            int sx = (int) Math.floor(u), sy = (int) Math.floor(v);
            for (int j = sy; j <= sy + 1; j++) for (int i = sx; i <= sx + 1; i++)
                rays[index(i, j)] += (1 - Math.abs(u - i)) * (1 - Math.abs(v - j));
        }
        for (int i = 0; i < 6; i++) {
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++)
                xs[y * SIZE + x] = .25 * (rays[index(x - 1, y)] + rays[index(x + 1, y)]
                        + rays[index(x, y - 1)] + rays[index(x, y + 1)]);
            double[] swap = rays;
            rays = xs;
            xs = swap;
        }
        return rays;
    }

}
