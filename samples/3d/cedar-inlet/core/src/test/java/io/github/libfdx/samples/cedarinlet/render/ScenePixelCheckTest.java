package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.TextureOrigin;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static io.github.libfdx.samples.cedarinlet.render.ScenePixelCheck.View.*;
import static org.junit.jupiter.api.Assertions.*;

class ScenePixelCheckTest {
    private final boolean[] active = new boolean[values().length];
    private static final int COLUMNS = 10;
    private static final int ROWS = 11;
    private final int stride = COLUMNS * values().length;

    private ByteBuffer emptyCheck() {
        Arrays.fill(active, true);
        ByteBuffer pixels = ByteBuffer.allocate(4 + 4 * stride * ROWS).position(4);
        for (int index = pixels.position(); index < pixels.limit(); index += 4) {
            pixels.put(index, (byte) 128);
            pixels.put(index + 3, (byte) 255);
        }
        return pixels;
    }

    private int index(ScenePixelCheck.View view, int x, int bottomRow) {
        return 4 + 4 * (bottomRow * stride + view.ordinal() * COLUMNS + x);
    }

    @Test
    void separatesWaterAndNeedlesAndMapsPointerToTopLeftAcrossPartialRows() {
        ByteBuffer pixels = emptyCheck();
        pixels.put(index(WATER_DEPTH, 3, 9) + 2, (byte) 17);
        pixels.put(index(WATER_DEPTH, 9, 0) + 2, (byte) 1);
        pixels.put(index(NEEDLE_DEPTH, 1, 0) + 2, (byte) 3);
        pixels.put(index(CONTROL, 2, 8) + 1, (byte) 25);
        var check = ScenePixelCheck.summarize(pixels, 77, 83, active, TextureOrigin.TOP_LEFT, 26, 12);
        assertTrue(check.report().contains("Raw scene invalid=0 black/clear=25"));
        assertTrue(check.report().contains("Skip water depth lifted=18 local=17 peak=17 at 24,8"));
        assertTrue(check.report().contains("Skip needle depth lifted=3 local=0 peak=3 at 8,80"));
        assertTrue(check.status().contains("Water 18   Needles 3"));
        assertEquals(4, pixels.position());

        active[NEEDLE_DEPTH.ordinal()] = false;
        check = ScenePixelCheck.summarize(pixels, 77, 83, active, TextureOrigin.BOTTOM_LEFT, 26, 12);
        assertTrue(check.report().contains("Skip water depth lifted=18 local=17 peak=17 at 24,3"));
        assertTrue(check.report().contains("Skip needle depth inactive"));
        assertTrue(check.status().contains("Needles off"));
    }

    @Test
    void reportsNonfiniteInputAndUnstableControlsWithoutBlamingTheDepthPass() {
        ByteBuffer pixels = emptyCheck();
        pixels.put(index(RESOLVED, 2, 7), (byte) (128 + 11));
        var check = ScenePixelCheck.summarize(pixels, 80, 88, active, TextureOrigin.TOP_LEFT, 0, 0);
        assertTrue(check.status().contains("Invalid RGB"));
        assertTrue(check.report().contains("After relief/contacts invalid=11"));
        pixels.put(index(CONTROL, 0, 0) + 2, (byte) 64);
        check = ScenePixelCheck.summarize(pixels, 80, 88, active, TextureOrigin.TOP_LEFT, 0, 0);
        assertTrue(check.status().contains("Unstable repeat"));
    }

    @Test
    void missingTilesCannotPassAsClean() {
        ByteBuffer pixels = emptyCheck();
        pixels.put(index(OUTPUT, 4, 0), (byte) 0);
        assertThrows(IllegalStateException.class,
                () -> ScenePixelCheck.summarize(pixels, 80, 88, active, TextureOrigin.TOP_LEFT, 0, 0));
        pixels.limit(pixels.limit() - 1);
        assertThrows(IllegalStateException.class,
                () -> ScenePixelCheck.summarize(pixels, 80, 88, active, TextureOrigin.TOP_LEFT, 0, 0));
    }

}
