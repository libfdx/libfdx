package io.github.libfdx.tests.utils.graphicsregressiontest;

import io.github.libfdx.validation.scenario.capture.VisualRegression.Image;

/** Final opaque colors at pixel centers. Independent of the texture generator and shader. */
public final class GraphicsReference {
    private static final int C = 0xff00ffff, Y = 0xffffff00, W = 0xffffffff, K = 0xff000000;
    private static final int R = 0xffff0000, G = 0xff00ff00, B = 0xff0000ff;
    private static final int[][] COLORS = {
            {C, C, C, C, C, C, Y, Y},
            {W, W, C, G, C, C, Y, Y},
            {C, C, G, G, G, C, C, C},
            {C, C, C, G, C, C, C, C},
            {C, C, G, G, G, C, C, C},
            {C, G, G, G, G, G, C, C},
            {B, B, B, K, B, B, B, R},
            {B, B, B, B, B, R, R, R}
    };

    private GraphicsReference() {
    }

    public static Image expected(int width, int height) {
        if (width < 64 || height < 64) throw new IllegalArgumentException("Frame too small to verify all cells");
        return new Image(width, height, (x, y) -> COLORS[(8 * y + 4) / height][(8 * x + 4) / width]);
    }

}
