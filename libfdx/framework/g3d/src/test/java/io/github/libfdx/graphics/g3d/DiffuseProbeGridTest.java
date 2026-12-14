package io.github.libfdx.graphics.g3d;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class DiffuseProbeGridTest {
    @Test
    void slicesAreContiguousAndCannotWrap() {
        var grid = new DiffuseProbeGrid(3, 4, 2);
        assertEquals(6, grid.width());
        assertEquals(24, grid.count());
        assertEquals(3, grid.index(0, 0, 1));
        assertEquals(23, grid.index(2, 3, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> grid.index(3, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new DiffuseProbeGrid(4, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new DiffuseProbeGrid(100000, 100000, 1));
    }

    @Test
    void pathPreservesPositionAndFoldsTheNegativeHemisphere() {
        int[] pixels = new int[5];
        DiffuseProbeGrid.encodePath(pixels, 1, .5f, 1, 0, 0, 0, -1, 0, .25f, 1);
        assertArrayEquals(new int[]{0, 0x80ff00, 0x00ff00, 0xfff08f, 0}, pixels);
        assertThrows(IllegalArgumentException.class, () ->
                DiffuseProbeGrid.encodePath(pixels, 1, .5f, 1, 0, 0, 0, 0, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () ->
                DiffuseProbeGrid.encodePath(pixels, 1, .5f, 1, Float.NaN, 1, 0, 0, 1, 1, 1));
    }

}
