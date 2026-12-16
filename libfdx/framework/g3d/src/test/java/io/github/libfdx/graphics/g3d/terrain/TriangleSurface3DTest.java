package io.github.libfdx.graphics.g3d.terrain;

import io.github.libfdx.graphics.g3d.terrain.TriangleSurface3D.Hit;
import io.github.libfdx.graphics.g3d.terrain.TriangleSurface3D.Side;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TriangleSurface3DTest {
    @Test
    void supportsIndexedPaversAndQueriesUnderDecks() {
        float[] vertices = {
                9, -1, 0, -1, 9, 1, 0, -1, 9, 1, 0, 1, 9, -1, 0, 1,
                4, -1, .025f, -1, 4, 1, .025f, -1, 4, 1, .025f, 1, 4, -1, .025f, 1
        };
        int[] indices = {0, 1, 2, 2, 3, 0, 6, 5, 4, 4, 7, 6};
        var floor = TriangleSurface3D.from(vertices, 4, 1, indices, .25);
        vertices[18] = 99;
        indices[6] = 0;
        Hit hit = new Hit();
        assertTrue(floor.sampleHighest(0, 0, hit));
        assertEquals(.025f, hit.height());
        assertEquals(2, hit.face());
        assertEquals(0, hit.edgeDistance());
        assertTrue(floor.sampleBelow(1, 1, 0, hit));
        assertEquals(0, hit.height());
        assertEquals(0, hit.face());
        assertFalse(floor.sampleBelow(0, 0, -.1, hit));
        assertFalse(floor.sampleHighest(1.01, 1, hit));
        assertEquals(0, hit.face());
        assertEquals(0, hit.height());
    }

    @Test
    void negativeElevationsSourceIdsAndGradient() {
        float[] xyz = {0, -1205, 0, 2, -1201, 0, 0, -1203, 2, 0, 50, 0, 0, 40, 0, 0, 20, 0};
        var builder = new TriangleSurface3D.Builder(2);
        builder.add(47, xyz, 0, 3, 6).add(123, xyz, 9, 12, 15);
        var slope = builder.build(.25);
        assertThrows(IllegalStateException.class, () -> builder.build(1));
        assertThrows(IllegalStateException.class, () -> builder.add(9, xyz, 3, 6, 0));
        Hit hit = new Hit();
        assertTrue(slope.sampleHighest(.25, .5, hit));
        assertEquals(-1204, hit.height());
        assertEquals(2, hit.dx());
        assertEquals(1, hit.dz());
        assertEquals(.25, hit.edgeDistance());
        assertEquals(47, hit.face());
        assertTrue(slope.overlapsGrid(0, 0, 1));
        assertFalse(slope.overlapsGrid(-2, -2, 1));
        assertFalse(slope.reaches(0, 0, 1, -1100));
        assertTrue(slope.reaches(0, 0, 1, -1202));
        assertEquals(100, slope.heightOr(2, 2, 100));
        assertEquals(-1205, slope.heightOr(0, 0, 100));
        assertEquals(0, slope.riseAbovePlane(.25, .5, -1204, 2, 1, 1, slope.newScratch()), 1e-10);
    }

    @Test
    void clippedRidgeBetweenNinePointSamples() {
        float[] xyz = {-2, 0, -2, 2, 0, -2, -2, 0, 2, 2, 0, -2, 2, 0, 2, -2, 0, 2,
                .25f, 0, .125f, .75f, 0, .125f, .5f, .3f, .5f};
        var surface = TriangleSurface3D.from(xyz, 3, 0, null, .2);
        var scratch = surface.newScratch();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            assertEquals(0, surface.heightOr(x, z, -1));
        }
        assertEquals(.30, surface.riseAbovePlane(0, 0, 0, 0, 0, 1, scratch), 1e-6);
        assertFalse(surface.clearsPlane(0, 0, 0, 0, 0, 1, .2, Side.ABOVE, 0, false, scratch));
        assertTrue(surface.clearsPlane(0, 0, 0, 0, 0, 1, .6, Side.ABOVE, 1e-6, false, scratch));
        var range = new TriangleSurface3D.Range();
        surface.segmentRange(.5, -.1, -1, .5, -.1, 1, range, scratch);
        assertEquals(.1, range.minimum(), 1e-6);
        assertEquals(.4, range.maximum(), 1e-6);
        surface.segmentRange(.5, 2, -1, .5, 2, 1, range, scratch);
        assertEquals(-2, range.minimum());
        range.reset();
        surface.segmentRange(5, 2, 3, 3, 2, 5, range, scratch);
        assertTrue(range.empty());
    }

    @Test
    void recognizesApexAndMissingCornersInsideLargeFaces() {
        var surface = TriangleSurface3D.from(new float[]{-5, 1, -5, 5, 1, -5, 0, 1, 5}, 3, 0, null, 1);
        var scratch = surface.newScratch();
        assertEquals(.5, surface.riseAbovePlane(0, 0, .5, 0, 0, 1, scratch));
        assertFalse(surface.clearsPlane(0, 0, .5, 0, 0, 1, 1, Side.ABOVE, 0, false, scratch));
        assertTrue(surface.clearsPlane(0, 0, .5, 0, 0, 1, 0, Side.BELOW, 0, true, scratch));
        assertFalse(surface.clearsPlane(0, 0, .5, 0, 0, 4, 0, Side.BELOW, 0, true, scratch));
        assertTrue(surface.clearsPlane(0, 0, .5, 0, 0, 4, 0, Side.BELOW, 0, false, scratch));
    }

    @Test
    void workersCanShareOneIndex() throws Exception {
        var surface = TriangleSurface3D.from(new float[]{-5, 1, -5, 5, 1, -5, 0, 1, 5}, 3, 0, null, .1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> checkQueries(surface, 0));
            var b = pool.submit(() -> checkQueries(surface, .5));
            a.get();
            b.get();
        }
    }

    private static void checkQueries(TriangleSurface3D surface, double y) {
        var scratch = surface.newScratch();
        for (int i = 0; i < 1000; i++) {
            assertEquals(1 - y, surface.riseAbovePlane(0, 0, y, 0, 0, .2, scratch));
        }
    }

    @Test
    void validatesMeshAndGridBeforeLargeAllocations() {
        float[] points = {0, 0, 0, 1, 1, 1, 0, 1, 1};
        assertThrows(IllegalArgumentException.class, () -> TriangleSurface3D.from(points, 3, 1, null, 1));
        assertThrows(IllegalArgumentException.class, () -> TriangleSurface3D.from(points, 3, 0, null, 0));
        assertThrows(IllegalArgumentException.class, () -> TriangleSurface3D.from(points, 3, 0, null, 1e-30));
        assertThrows(IndexOutOfBoundsException.class, () -> TriangleSurface3D.from(points, 3, 0, new int[]{3, 2, 1}, 1));
        points[1] = Float.NaN;
        assertThrows(IllegalArgumentException.class, () -> TriangleSurface3D.from(points, 3, 0, null, 1));
        var empty = new TriangleSurface3D.Builder(0).build(1);
        assertFalse(empty.sampleHighest(0, 0, new Hit()));
        assertFalse(empty.reaches(0, 0, 1, -8));
        assertFalse(empty.overlapsGrid(0, 0, 1));
        assertEquals(0, empty.riseAbovePlane(0, 0, -5000, 0, 0, 1, empty.newScratch()));
    }

}
