package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class BasinFloorTest {
    @Test
    void remoteFloorIsGroundedAndRevisitsRestoreTheSameInstances() {
        LakeTerrain terrain = new LakeTerrain();
        int n = MountainBasin.SAMPLES;
        for (int i = 0; i < n*n; i++) terrain.surveyPoint(i, 250 + .2f * (i % n));
        byte[] canopy = new byte[MountainBasin.COVER_SIDE * MountainBasin.COVER_SIDE];
        Arrays.fill(canopy, (byte) 255);
        terrain.basinSurface(null, canopy);
        BasinFloor floor = new BasinFloor();
        floor.update(terrain, -3730, 1400);
        int plants = 0, stones = 0;
        for (var tile : floor.tiles) {
            for (int j = 0; j < tile.count; j++) {
                var t = tile.instances;
                int at = j * 6;
                double ground = terrain.floorHeight(t[at], t[at + 2]);
                assertTrue(t[at + 1] <= ground && t[at + 1] > ground - t[at + 3]);
                if (tile.kind[j] >= BasinFloor.FIRST_STONE) stones++;
                else plants++;
            }
        }
        assertTrue(plants > 0 && stones > 0);
        var first = floor.tiles[0];
        var poses = Arrays.copyOf(first.instances, first.count * 6);
        var types = Arrays.copyOf(first.kind, first.count);
        floor.update(terrain, 15000, 0);
        for (var tile : floor.tiles) assertEquals(0, tile.count);
        floor.update(terrain, -3730, 1400);
        assertSame(first, floor.tiles[0]);
        assertArrayEquals(poses, Arrays.copyOf(first.instances, first.count * 6));
        assertArrayEquals(types, Arrays.copyOf(first.kind, first.count));
    }

    @Test
    void waterStaysClearAndAlpineScreeContainsOnlyRock() {
        LakeTerrain terrain = new LakeTerrain();
        byte[] canopy = new byte[MountainBasin.COVER_SIDE * MountainBasin.COVER_SIDE];
        terrain.basinSurface(null, canopy);
        int n = MountainBasin.SAMPLES;
        for (int i = 0; i < n * n; i++) terrain.surveyPoint(i, i % n < n / 2 ? -8 : 980);
        BasinFloor floor = new BasinFloor();
        floor.update(terrain, (float)(-5000 * MountainBasin.COS), (float)(5000 * MountainBasin.SIN));
        for (var tile : floor.tiles) assertEquals(0, tile.count);
        floor.update(terrain, (float)(5000 * MountainBasin.COS), (float)(-5000 * MountainBasin.SIN));
        int count = 0;
        for (var tile : floor.tiles) {
            count += tile.count;
            for (int j = 0; j < tile.count; j++) assertTrue(tile.kind[j] >= BasinFloor.FIRST_STONE);
        }
        assertTrue(count > 0);
    }

    @Test
    void coverUsesTheRefinedTriangleInsteadOfTheCoarseElevation() {
        int cells = MountainBasin.SAMPLES - 1, col = 190, row = 179;
        byte[] data = new byte[cells * cells + 18];
        data[row * cells + col] = 1;
        ByteBuffer triangle = ByteBuffer.wrap(data);
        triangle.position(cells * cells);
        triangle.putShort((short)(col*8)).putShort((short)(row*8)).putShort((short)102);
        triangle.putShort((short)(col*8+8)).putShort((short)(row*8)).putShort((short)182);
        triangle.putShort((short)(col*8+8)).putShort((short)(row*8+8)).putShort((short)222);
        LakeTerrain terrain = new LakeTerrain();
        terrain.basinSurface(new BasinRidges(data, .5), new byte[0]);
        double east = (col + .75 - cells*.5) * MountainBasin.SPACING;
        double south = (row + .25 - cells*.5) * MountainBasin.SPACING;
        double x = east * MountainBasin.COS + south * MountainBasin.SIN;
        double z = -east * MountainBasin.SIN + south * MountainBasin.COS;
        assertEquals(0, terrain.basinHeight(x, z));
        assertEquals(170, terrain.floorHeight(x, z), .001);
    }

}
