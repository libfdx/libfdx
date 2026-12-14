package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;
import static org.junit.jupiter.api.Assertions.*;

class MeadowPatchesTest {
    @Test
    void evenTheLastGrassModelHasUprightBladesAndOpenSpaceBetweenCrowns() {
        int previous = Integer.MAX_VALUE;
        for (int level = 0; level < GrassBlades.LEVELS; level++) {
            var mesh = new SceneryMesh();
            MODELS.append(mesh, "grass", level);
            float[] v = mesh.copyVertices();
            int stride = SceneryMesh.FLOATS;
            assertTrue(mesh.count() < previous);
            previous = mesh.count();
            double tallest = 0, widest = 0;
            int grounded = 0;
            for (int i = 0; i < v.length; i += 3 * stride) {
                double min = Double.POSITIVE_INFINITY, max = -min;
                for (int j = i; j < i + 3 * stride; j += stride) {
                    assertEquals(GrassBlades.MATERIAL, v[j + 8]);
                    assertTrue(v[j + 1] >= 0);
                    min = Math.min(min, v[j + 1]); max = Math.max(max, v[j + 1]);
                    widest = Math.max(widest, Math.hypot(v[j], v[j + 2]));
                }
                assertTrue(max > .001, "A grass triangle was flattened onto the soil");
                if (level == GrassBlades.LEVELS - 1) assertTrue(max - min > .15);
                if (min == 0) grounded++;
                tallest = Math.max(tallest, max);
            }
            assertTrue(grounded >= 12 && tallest > .35 && widest > 1.5 && widest <= GrassBlades.RADIUS);
        }
    }

    @Test
    void modelRootsFollowTheSlopeAndLeaveRoomForTrunksAndLooseStones() {
        var lake = new LakeTerrain();
        var ground = new SceneryMesh();
        // Keep the test meadow in the temperate part of the island, above the sand line.
        ground.quad(p(50, 10, -250), p(50, 10, -180), p(130, 30, -180), p(130, 30, -250),
                SceneryMesh.FOREST_SOIL, SceneryMesh.WHITE, 1, 1);
        ground.survey(lake, 0, false);
        lake.trunk(p(85, 18.75, -215), 18);
        var grass = lake.grassStands(ByteBuffer.allocate(4).putInt(MeadowPatches.MAGIC).array());
        grass.plantIslands();
        int stands = 0;
        for (var block : grass.blocks) {
            float[] poses = grass.poses(block);
            for (int i = 0; i < poses.length; i += 6) {
                double x = poses[i], y = poses[i + 1], z = poses[i + 2], scale = poses[i + 3];
                assertEquals(lake.plantingHeight(x, z), y, .0001);
                assertFalse(lake.nearTrunk(x, z, scale * GrassBlades.RADIUS));
                int packed = (int) poses[i + 5];
                assertEquals(128, (packed & 2047) - 1024);
                assertEquals(0, (packed >> 11) - 1024);
                double cs = scale * Math.cos(poses[i + 4]), sn = scale * Math.sin(poses[i + 4]);
                double rx = x + cs * GrassBlades.ROOTS[0] - sn * GrassBlades.ROOTS[1];
                double rz = z + sn * GrassBlades.ROOTS[0] + cs * GrassBlades.ROOTS[1];
                assertEquals(lake.plantingHeight(rx, rz), y + .25 * (rx - x), .009);
                assertTrue(grass.overlapsStone(rx, rz, .15));
                stands++;
            }
        }
        assertTrue(stands > 20);
    }

}
