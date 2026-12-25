package io.github.libfdx.graphics.g2d;

import io.github.libfdx.core.FdxException;

/** UV transforms for {@link Batch2D}. Swap image axes first, then flip horizontally or vertically. */
public final class ImageTransform {
    public static final int FLIP_X = 1;
    public static final int FLIP_Y = 2;
    public static final int DIAGONAL = 4;

    private ImageTransform() {
    }

    /** Rejects flags outside the three supported bits. */
    public static void check(int transform) {
        if ((transform & ~(FLIP_X | FLIP_Y | DIAGONAL)) != 0) {
            throw new FdxException("Unknown image transform: " + transform);
        }
    }

    /** Returns the destination index in bottom-left, top-left, top-right, bottom-right order. */
    public static int corner(int source, int transform) {
        if (source < 0 || source > 3) throw new FdxException("Corner must be in [0, 3]");
        check(transform);
        int x = source >= 2 ? 1 : 0;
        int y = source == 0 || source == 3 ? 1 : 0;
        if ((transform & DIAGONAL) != 0) {
            int swap = x;
            x = y;
            y = swap;
        }
        if ((transform & FLIP_X) != 0) x = 1 - x;
        if ((transform & FLIP_Y) != 0) y = 1 - y;
        return x == 0 ? (y == 0 ? 1 : 0) : (y == 0 ? 2 : 3);
    }

}
