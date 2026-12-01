package io.github.libfdx.samples.cedarinlet.desktop.art;

import io.github.libfdx.samples.cedarinlet.world.MountainBasin;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Fraction of forest-coloured samples in each 35 m survey footprint. */
public final class BasinCoverBaker {
    public static void main(String[] args) throws Exception {
        Path directory = Path.of(args[0]);
        BufferedImage image = ImageIO.read(directory.resolve("terrain/basin.jpg").toFile());
        int side = MountainBasin.COVER_SIDE, width = image.getWidth(), height = image.getHeight();
        byte[] cover = new byte[side * side];
        for (int z = 0; z < side; z++)
            for (int x = 0; x < side; x++) {
                int total = 0;
                double sum = 0;
                for (int j = z * height / side; j < (z + 1) * height / side; j++)
                    for (int i = x * width / side; i < (x + 1) * width / side; i++) {
                        int rgb = image.getRGB(i, j);
                        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                        // Red scree, blue water and neutral snow cannot seed conifer stands.
                        double green = Math.min((g - r) / (g + 12.), (g - b) / (g + 12.));
                        sum += Math.clamp((green - .006) * 10, 0., 1.);
                        total++;
                    }
                cover[z * side + x] = (byte) Math.round(255 * sum / total);
            }
        Files.write(directory.resolve("terrain/basin-cover.bin"), cover);
    }

}
