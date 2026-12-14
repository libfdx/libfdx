package io.github.libfdx.samples.cedarinlet.sky;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class CloudSkyTest {
    @Test
    void densityFadesOutBeforeTheUpperAndLowerPlanes() throws IOException {
        var atlas = volume();
        assertEquals(2064, atlas.getWidth());
        assertEquals(1746, atlas.getHeight());
        int occupied = 0;
        for (int z = 1; z <= 256; z++) {
            for (int x = 1; x <= 256; x++) {
                assertEquals(0, atlas.getRGB(x, z) & 0xff0000);
                assertEquals(0, atlas.getRGB(7 * 258 + x, 5 * 258 + z) & 0xff0000);
                if ((atlas.getRGB(x, 2 * 258 + z) & 0xff0000) != 0) occupied++;
            }
        }
        assertTrue(occupied > 0 && occupied < 256 * 256);
    }

    @Test
    void interpolatingAcrossTheWindWrapCannotReadTheAdjacentAltitude() throws IOException {
        var atlas = volume();
        for (int i = 0; i < 48; i++) checkWrap(atlas, i % 8 * 258, i / 8 * 258, 256);
        for (int i = 0; i < 64; i++) checkWrap(atlas, i % 30 * 66, 1548 + i / 30 * 66, 64);
    }

    private static BufferedImage volume() throws IOException {
        try (var data = CloudSkyTest.class.getResourceAsStream("/sky/cloud-density.png")) {
            return ImageIO.read(Objects.requireNonNull(data));
        }
    }

    private static void checkWrap(BufferedImage image, int x, int y, int side) {
        for (int i = 0; i < side + 2; i++) {
            assertEquals(image.getRGB(x + side, y + i), image.getRGB(x, y + i));
            assertEquals(image.getRGB(x + 1, y + i), image.getRGB(x + side + 1, y + i));
            assertEquals(image.getRGB(x + i, y + side), image.getRGB(x + i, y));
            assertEquals(image.getRGB(x + i, y + 1), image.getRGB(x + i, y + side + 1));
        }
    }

}
