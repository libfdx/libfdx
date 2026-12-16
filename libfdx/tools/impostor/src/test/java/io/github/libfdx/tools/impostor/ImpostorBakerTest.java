package io.github.libfdx.tools.impostor;

import io.github.libfdx.graphics.g3d.impostor.ImpostorAtlas;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ImpostorBakerTest {
    private final ImpostorAtlas layout = new ImpostorAtlas(3, 2, 8, 1.42, .2, .65);
    private final ImpostorBaker baker = new ImpostorBaker(32, 32, 3);
    private final ImpostorBaker.Frame frame = new ImpostorBaker.Frame(1, 2, -3, 4, 4, 4);

    private BufferedImage image() {
        return new BufferedImage(layout.columns() * 32, layout.rows() * 32, BufferedImage.TYPE_INT_ARGB);
    }

    @Test
    void asymmetricIndexedWedgeHasDistinctPoleAndSideCaptures() {
        float[] data = {
                7, 0, 1, -3, 0, 0, 1,
                7, 2, 1, -3, 0, 0, 1,
                7, .6f, 3, -3, 0, 0, 1,
                7, 1, 2, -2, 0, 0, 1
        };
        var mesh = new ImpostorBaker.Mesh(data, new int[]{0, 1, 2, 0, 1, 3, 1, 2, 3, 2, 0, 3}, 7, 1, 4);
        var colors = image();
        var surface = image();
        baker.bake(layout, 2, frame, mesh, (d, i, j, k, a, b, c) -> k == 14 ? 0xff00ff00 : 0xffff0000,
                colors, surface);
        var front = layout.capture(2, 16);
        var back = layout.capture(2, 20);
        int x = front.column() * 32 + 16, y = front.row() * 32 + 16;
        assertEquals(0xffff0000, colors.getRGB(x, y));
        assertEquals(0xff00ff00, colors.getRGB(back.column() * 32 + 16, y));
        assertEquals(0x7f7fff, surface.getRGB(x, y) & 0xffffff);
        assertTrue((surface.getRGB(x, y) >>> 24) > 160);
        int poleX = (layout.columns() - 1) * 32 + 16;
        assertEquals(0xffff0000, colors.getRGB(poleX, 5 * 32 + 18));
        assertEquals(0, colors.getRGB(poleX, 5 * 32 + 13));
        assertEquals(0xffff0000, colors.getRGB(poleX, 4 * 32 + 13));
        assertEquals(0, colors.getRGB(16, 16));
        int partial = 0;
        for (int i = 0; i < 32; i++) {
            int pixel = colors.getRGB(x + i - 16, y);
            int coverage = pixel >>> 24;
            if (coverage > 0 && coverage < 255) {
                assertEquals(coverage, (pixel >>> 16 & 255) + (pixel >>> 8 & 255), 1);
                partial++;
            }
        }
        assertTrue(partial > 0);
        baker.bake(layout, 2, frame, mesh, (d, i, j, k, a, b, c) -> k == 14 ? 0xff00ff00 : 0,
                colors, surface);
        assertEquals(0xff00ff00, colors.getRGB(x, y));
        assertEquals(0, colors.getRGB(poleX, 5 * 32 + 18));
        assertEquals(0, surface.getRGB(poleX, 5 * 32 + 18));
    }

    @Test
    void rejectsCorruptGeometryAndAliasedOutputs() {
        assertThrows(IndexOutOfBoundsException.class,
                () -> new ImpostorBaker.Mesh(new float[18], new int[]{0, 1, 3}, 6, 0, 3));
        assertThrows(IllegalArgumentException.class,
                () -> new ImpostorBaker.Mesh(new float[18], null, 6, 0, 4));
        var image = image();
        var mesh = new ImpostorBaker.Mesh(new float[18], null, 6, 0, 3);
        assertThrows(IllegalArgumentException.class, () -> baker.bake(layout, 0, frame, mesh,
                (d, i, j, k, a, b, c) -> 0, image, image));
    }

}
