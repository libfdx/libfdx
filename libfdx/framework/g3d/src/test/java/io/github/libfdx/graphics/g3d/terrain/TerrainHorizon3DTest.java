package io.github.libfdx.graphics.g3d.terrain;

import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TerrainHorizon3DTest {
    private static BoundingBox box(float x, float y, float z) {
        return BoundingBox.of(Vector3.of(x - 1, y - 1, z - 1), Vector3.of(x + 1, y + 1, z + 1));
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
