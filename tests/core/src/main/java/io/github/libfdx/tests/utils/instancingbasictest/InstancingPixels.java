package io.github.libfdx.tests.utils.instancingbasictest;

import io.github.libfdx.core.FdxException;

/** Same checks for native RGBA readback and a browser screenshot of the actual canvas. */
public final class InstancingPixels {
    private InstancingPixels() {
    }

    @FunctionalInterface
    public interface PixelReader {
        int rgb(int x, int y);

    }

    public static void verify(int width, int height, PixelReader pixels) {
        // Sample the middle row, away from triangle borders, independent of Y orientation.
        // High/low channels tolerate both linear and sRGB targets.
        check(width, height, pixels, .22f, 0xffff00, "multiple instances");
        check(width, height, pixels, .88f, 0x0000ff, "single vertex stream");
        check(width, height, pixels, 0, 0x00ff00, "one instance after a pipeline switch");
        check(width, height, pixels, -.88f, 0, "clear background");
    }

    private static void check(int width, int height, PixelReader pixels, float center, int expected, String draw) {
        int x = (int) ((center + 1f) * .5f * width);
        int y = height / 2;
        int actual = pixels.rgb(x, y) & 0xffffff;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = (actual >>> shift) & 255;
            if (((expected >>> shift) & 255) == 0 ? channel > 150 : channel < 185)
                throw new FdxException("InstancingBasicTest failed for " + draw + " at " + x + ", " + y
                        + " (expected RGB near " + Integer.toHexString(expected) + ", got " + Integer.toHexString(actual) + ")");
        }
    }

}
