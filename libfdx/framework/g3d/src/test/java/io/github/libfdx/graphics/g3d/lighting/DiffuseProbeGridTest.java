package io.github.libfdx.graphics.g3d.lighting;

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

    @Test
    void pathRowsCanSpanRoomsAndEndInAPartialRow() {
        var room = new DiffuseProbeGrid(2, 3, 2);
        var loft = new DiffuseProbeGrid(1, 1, 2);
        var atlas = new DiffuseProbeGrid.PathAtlas(room.count() + loft.count(), 5, 7);
        assertEquals(105, atlas.width());
        assertEquals(3, atlas.height());
        assertEquals("vec2u(5u,7u)", atlas.wgslDimensions());
        int[] packed = new int[atlas.width() * atlas.height()];
        for (int probe = 0; probe < atlas.probes(); probe++) {
            for (int path = 0; path < atlas.pathsPerProbe(); path++) {
                int address = atlas.offset(probe, path);
                assertEquals(probe / 5, address / atlas.width());
                assertEquals(21 * (probe % 5) + 3 * path, address % atlas.width());
                DiffuseProbeGrid.encodePath(packed, address, .25f, 0, .75f, 0, 1, 0, 1, 0, 0);
                assertEquals(0xf00, packed[address + 2] & 4095);
            }
        }
        for (int i = atlas.offset(13, 6) + 3; i < packed.length; i++) assertEquals(0, packed[i]);
        assertThrows(IndexOutOfBoundsException.class, () -> atlas.offset(14, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> atlas.offset(1, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> atlas.offset(1, 7));
        assertThrows(IllegalArgumentException.class, () -> new DiffuseProbeGrid.PathAtlas(1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new DiffuseProbeGrid.PathAtlas(Integer.MAX_VALUE, 12, 4));
        assertThrows(IllegalArgumentException.class, () -> new DiffuseProbeGrid.PathAtlas(1, 1 << 26, 1 << 29));
    }

}
