package io.github.libfdx.graphics.g3d.terrain;

import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.BoundingBox;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TerrainHorizon3DTest {
    private static BoundingBox box(float x, float y, float z) {
        return BoundingBox.of(Vector3.of(x - 1, y - 1, z - 1), Vector3.of(x + 1, y + 1, z + 1));
    }

    @Test
    void partialOcclusionPreservesPeaksGapsAndTheClippedEye() {
        var horizon = new TerrainHorizon3D(512, new double[]{40, 130, 200}, 2, 1, 5);
        var mountain = BoundingBox.of(Vector3.of(230, 8, -3), Vector3.of(245, 120, 3));
        assertEquals(Double.NEGATIVE_INFINITY, horizon.occlusionHeight(mountain, false));
        horizon.begin(0, 6, 0, -6, 2, 65);
        horizon.add(100, 0, 22, 45);
        horizon.finish();
        assertFalse(horizon.hidden(mountain, false));
        assertFalse(horizon.hidden(null, false));
        assertEquals(Double.NEGATIVE_INFINITY, horizon.occlusionHeight(null, false));
        double height = horizon.occlusionHeight(mountain, false);
        assertTrue(height > 60 && height < 90);
        assertEquals(Double.NEGATIVE_INFINITY, horizon.occlusionHeight(mountain, true));
        for (int y = 9; y <= 119; y++) {
            if (y + 1 < height) assertTrue(horizon.hidden(box(240, y, 0), false));
        }
        horizon.begin(0, 6, 0);
        horizon.add(100, -22, 22, 45);
        horizon.add(100, 22, 22, 45);
        horizon.finish();
        assertEquals(Double.NEGATIVE_INFINITY, horizon.occlusionHeight(mountain, false));
    }

    @Test
    void noFalseRejectionsAgainstSolidMesaFromMovingAndClippedEyes() {
        double[] distances = {40, 85, 110, 130, 200, 350};
        var terrain = new TerrainHorizon3D(512, distances, 2, 1, 5);
        distances[0] = 550;
        terrain.begin(0, 6, 0, -6, 2, 65);
        terrain.add(100, 0, 22, 45);
        terrain.add(-100, 0, 22, 45);
        terrain.finish();
        int rejected = 0, visible = 0;
        for (int side : new int[]{1, -1}) {
            for (int iz = -60; iz <= 60; iz += 2) {
                for (int h = 2; h < 110; h += 3) {
                    var target = box(side * 240, h, iz);
                    for (boolean reflected : new boolean[]{false, true}) {
                        if (!terrain.hidden(target, reflected)) {
                            visible++;
                            continue;
                        }
                        rejected++;
                        // Direct ray/cylinder intersections for all corners, including eye drift.
                        for (int step = 0; step < 16; step++) {
                            double ex = 2 * Math.cos(step * Math.PI / 8), ez = 2 * Math.sin(step * Math.PI / 8);
                            for (int i = 0; i < 16; i++) {
                                double ey = (reflected ? -6 : 6) + ((i & 8) == 0 ? -1 : 1);
                                double dx = side * 240 + ((i & 1) == 0 ? -1 : 1) - ex;
                                double dy = h + ((i & 2) == 0 ? -1 : 1) - ey;
                                double dz = iz + ((i & 4) == 0 ? -1 : 1) - ez;
                                double x = ex - side * 100;
                                double t = -(x * dx + ez * dz) / (dx * dx + dz * dz);
                                assertTrue(t > 0 && t < 1);
                                assertTrue(Math.hypot(x + dx * t, ez + dz * t) <= 22);
                                assertTrue(ey + t * dy <= 45);
                                if (reflected) assertTrue(ey + t * dy > 2);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(rejected > 1000 && visible > 1000);
        assertTrue(terrain.covers(.5, 6.8, -.8, -6.8));
        assertFalse(terrain.covers(1.9, 6, 1.9, -6));
        assertFalse(terrain.covers(0, 6, 0, -4));
        assertTrue(terrain.hidden(box(240, 12, 0), false));
        assertFalse(terrain.hidden(box(240, 12, 0), true));
    }

    @Test
    void aDescendingRayCanClearTheSideOfASolidCylinder() {
        var horizon = new TerrainHorizon3D(512, new double[]{120}, 0, 0, 5);
        for (boolean paired : new boolean[]{false, true}) {
            if (paired) horizon.begin(0, 100, 0, -100, 0, 60);
            else horizon.begin(0, 100, 0);
            horizon.add(100, 0, 20, 75);
            horizon.finish((x, z, radius) -> Double.NaN, 0);
            // The centre ray exits the cylinder before it reaches the 75 m roof.
            assertFalse(horizon.hidden(box(200, 56, 36), false));
            assertTrue(horizon.hidden(box(200, 31, 0), false));
        }
    }

    @Test
    void downhillVisibilityRequiresSolidCoverageUpToTheBlockingRange() {
        var horizon = new TerrainHorizon3D(256, new double[]{50, 100, 150}, 3, 1, 5);
        TerrainHorizon3D.HeightField hill = (x, z, r) -> x - r >= 90 && x + r <= 110 && Math.abs(z) + r < 30
                ? 75 : Double.NaN;
        horizon.begin(0, 100, 0, -100, 1, 60);
        horizon.finish(hill, 0);
        assertTrue(horizon.hidden(box(200, 0, 0), false));
        assertTrue(horizon.hidden(box(200, 30, 0), false));
        assertFalse(horizon.hidden(box(200, 0, 0), true));
        assertFalse(horizon.hidden(box(200, 55, 0), false));
        assertFalse(horizon.hidden(box(200, 0, 54), false));
        assertFalse(horizon.hidden(box(200, -150, 0), false));
        assertFalse(horizon.hidden(box(80, 0, 0), false));
        assertThrows(IllegalStateException.class, () -> horizon.finish(hill, 0));
        horizon.begin(0, 100, 0);
        assertThrows(IllegalArgumentException.class, () -> horizon.finish(hill, Double.NaN));
        horizon.add(100, 0, 15, 160);
        horizon.finish();
        assertFalse(horizon.hidden(box(200, 0, 0), false));
    }

    @Test
    void bothEyesKeepRaysThatCanPassUnderTheSurveyedVolume() {
        var horizon = new TerrainHorizon3D(256, new double[]{100}, 1, 1, 5);
        horizon.begin(0, 5, 0, 4, 0, 60);
        horizon.finish((x, z, radius) -> 75, 30);
        var low = box(200, 35, 0);
        assertFalse(horizon.hidden(low, false));
        assertFalse(horizon.hidden(low, true));
        assertTrue(horizon.hidden(box(200, 115, 0), true));
    }

    @Test
    void longBoxesUseTheirTangentCornersAcrossEveryAxis() {
        var horizon = new TerrainHorizon3D(512, new double[]{40, 100, 150}, 1, 1, 2);
        for (int side : new int[]{-1, 1}) {
            for (boolean alongX : new boolean[]{false, true}) {
                horizon.begin(0, 50, 0);
                horizon.finish((x, z, r) -> {
                    double along = side * (alongX ? x : z), across = alongX ? z : x;
                    return along - r > 85 && Math.abs(across) + r < 22 ? 100 : Double.NaN;
                }, 0);
                // A bounding sphere would span much more of the skyline than this narrow strip.
                float low = side < 0 ? -1200 : 200, high = side < 0 ? -200 : 1200;
                for (int width : new int[]{12, 55}) {
                    var bounds = alongX
                            ? BoundingBox.of(Vector3.of(low, 0, -width), Vector3.of(high, 4, width))
                            : BoundingBox.of(Vector3.of(-width, 0, low), Vector3.of(width, 4, high));
                    assertEquals(width == 12, horizon.hidden(bounds, false));
                }
            }
        }
    }

    @Test
    void incompleteBinOrEyeDriftMustNotBridgeANarrowGap() {
        var horizon = new TerrainHorizon3D(128, new double[]{50, 100, 150}, 3, 1, 5);
        horizon.begin(0, 6, 0);
        horizon.finish((x, z, r) -> Math.abs(z) <= r || x - r < 80 ? Double.NEGATIVE_INFINITY : 70, -2);
        assertFalse(horizon.hidden(box(240, 2, 0), false));
        assertTrue(horizon.hidden(box(240, 2, -60), false));
        assertTrue(horizon.hidden(box(240, 2, 60), false));
    }

    @Test
    void partialAndInvalidatedDataCannotCull() {
        var horizon = new TerrainHorizon3D(128, new double[]{50, 150, 300}, 0, 0, 1);
        var target = box(200, 20, 0);
        assertFalse(horizon.hidden(target, false));
        horizon.begin(0, 0, 0);
        horizon.add(100, 0, 18, 40);
        int pending = horizon.revision();
        assertFalse(horizon.hidden(target, false));
        horizon.finish();
        int published = horizon.revision();
        assertNotEquals(pending, published);
        assertTrue(horizon.hidden(target, false));
        assertFalse(horizon.hidden(target, true));
        assertFalse(horizon.hidden(box(125, 20, 0), false));
        assertFalse(horizon.hidden(box(200, 100, 0), false));
        assertFalse(horizon.hidden(box(200, 20, 37), false));
        horizon.invalidate();
        assertNotEquals(published, horizon.revision());
        assertFalse(horizon.hidden(target, false));
        assertThrows(IllegalStateException.class, horizon::finish);
        horizon.begin(0, 0, 0);
        horizon.add(100, 0, 18, Double.NaN);
        horizon.finish();
        assertFalse(horizon.hidden(target, false));
        assertThrows(IllegalArgumentException.class, () -> new TerrainHorizon3D(128, new double[]{2, 1}, 1, 1, 0));
    }

}
