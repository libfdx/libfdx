package io.github.libfdx.tiled;

import io.github.libfdx.core.FdxException;

/** Compact cell transforms in image coordinates: diagonal axis swap, then horizontal/vertical flips. */
public final class TileTransform {
    public static final int EMPTY_TILE = 0;
    public static final int FLIP_X = 1;
    public static final int FLIP_Y = 2;
    public static final int DIAGONAL = 4;

    private TileTransform() { }

    public static void check(int transform) {
        if ((transform & ~7) != 0) { throw new FdxException("Unknown tile transform: " + transform); }
    }

}
