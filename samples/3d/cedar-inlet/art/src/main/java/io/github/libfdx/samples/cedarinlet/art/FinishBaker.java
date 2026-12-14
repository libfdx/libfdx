package io.github.libfdx.samples.cedarinlet.art;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** A half-metre patch of worn finish. RG are gradients, B is patina, A is intact coating. */
public final class FinishBaker {
    private static final int SIZE = 512;
    private final Random random = new Random(834125);
    private final double[] film = new double[SIZE * SIZE];
    private final double[] cuts = new double[SIZE * SIZE];

    public static void main(String[] args) throws IOException {
        ImageIO.write(new FinishBaker().bake(), "png", Path.of(args[0]).toFile());
    }

    private static int index(int x, int y) {
        return Math.floorMod(y, SIZE) * SIZE + Math.floorMod(x, SIZE);
    }

    private static int pack(double value) {
        return (int) Math.round(255 * Math.clamp(value, 0., 1.));
    }

    private void speckle(int period, double weight) {
        int width = SIZE / period;
        double[] field = random.doubles(width * width, -1., 1.).toArray();
        for (int y = 0; y < SIZE; ++y) {
            int top = y / period * width, bottom = (top + width) % field.length;
            double v = (double) (y % period) / period;
            v *= v * (3 - 2 * v);
            for (int x = 0; x < SIZE; ++x) {
                int left = x / period, right = (left + 1) % width;
                double u = (double) (x % period) / period;
                u *= u * (3 - 2 * u);
                double a = field[top + left] * (1 - u) + field[top + right] * u;
                double b = field[bottom + left] * (1 - u) + field[bottom + right] * u;
                film[index(x, y)] += weight * (a * (1 - v) + b * v);
            }
        }
    }

    private void nick(double x, double y, double size, double depth) {
        int reach = (int) Math.ceil(size);
        for (int j = (int) y - reach; j <= (int) y + reach; ++j) {
            for (int i = (int) x - reach; i <= (int) x + reach; ++i) {
                double radius = ((i - x) * (i - x) + (j - y) * (j - y)) / (size * size);
                int k = index(i, j);
                cuts[k] = Math.max(cuts[k], (1 - radius) * depth);
            }
        }
    }

    private BufferedImage bake() {
        speckle(128, .21);
        speckle(32, .17);
        speckle(16, .12);
        speckle(4, .107);
        speckle(2, .084);
        speckle(1, .095);
        for (int i = 0; i < 1750; i++) {
            double x = random.nextDouble() * SIZE, y = random.nextDouble() * SIZE;
            double angle = random.nextDouble() * Math.PI, bend = random.nextGaussian() * .003;
            int length = i < 185 ? 5 + random.nextInt(94) : 1;
            double size = length == 1 ? .72 + 2.6 * Math.pow(random.nextDouble(), 6) : .83;
            for (int j = 0; j < length; j++) {
                nick(x, y, size, .41 + .59 * random.nextDouble());
                x += .68 * Math.cos(angle);
                y += .68 * Math.sin(angle);
                angle += bend;
            }
        }
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int k = index(x, y);
                int r = pack(.5 + height(x + 1, y) - height(x - 1, y));
                int g = pack(.5 + height(x, y + 1) - height(x, y - 1));
                int b = pack(.5 + film[k]);
                int a = pack(1 - .76 * cuts[k]);
                image.setRGB(x, y, a << 24 | r << 16 | g << 8 | b);
            }
        }
        return image;
    }

    private double height(int x, int y) {
        int i = index(x, y);
        return .45 * film[i] - .58 * cuts[i];
    }

}
