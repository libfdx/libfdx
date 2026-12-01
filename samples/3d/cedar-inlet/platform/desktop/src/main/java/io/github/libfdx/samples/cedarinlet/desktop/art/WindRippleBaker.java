package io.github.libfdx.samples.cedarinlet.desktop.art;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Periodic wind-wave slopes and their second moment, filtered together in the runtime mip chain. */
public final class WindRippleBaker {
    private WindRippleBaker() {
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
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < dx.length; i++) {
            int r = Math.clamp(Math.round(128 + 360 * dx[i]), 0, 255);
            int g = Math.clamp(Math.round(128 + 360 * dz[i]), 0, 255);
            int b = Math.clamp(Math.round(2500 * (dx[i] * dx[i] + dz[i] * dz[i])), 0, 255);
            image.setRGB(i % size, i / size, r << 16 | g << 8 | b);
        }
        ImageIO.write(image, "png", Path.of(args[0]).toFile());
    }

}
