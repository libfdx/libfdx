package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ShoreDistanceTest {
    private static final LakeTerrain lake = new LakeTerrain();
    private static final ByteBuffer atlas = ByteBuffer.allocate(LakeFootprint.SIZE * LakeFootprint.SIZE * 4);

    @BeforeAll
    static void survey() {
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; ++i) lake.surveyPoint(i, -15);
        var island = new SceneryMesh();
        new AlpineShore(island, null).groundSurface();
        island.survey(lake, 0, true);
        var north = new SceneryMesh();
        NorthShore.surface(north);
        north.survey(lake, 0, false);
        new LakeFootprint(lake, atlas);
    }

    @Test
    void packedContoursMatchTheSimulationAndFaceOutFromTheRocks() {
        for (int z : new int[] {-36, -12, 16, 31, 36}) {
            int x = (int) Math.round(AlpineShore.coast(z));
            assertTrue(lake.distanceToBank(x - 2, z) < 0);
            assertTrue(lake.distanceToBank(x + 2, z) > 0);
            int index = 4 * ((z + 752) * LakeFootprint.SIZE + x + 752);
            assertEquals(lake.distanceToBank(x, z), Short.toUnsignedInt(atlas.getShort(index)) / 1024. - 32.);
            assertTrue(Byte.toUnsignedInt(atlas.get(index + 2)) > 128);
        }
        int x = (int) NorthShore.channel(-250);
        int index = 4 * ((1088 - 250) * LakeFootprint.SIZE + x + 148);
        assertEquals(lake.distanceToBank(x, -250), Short.toUnsignedInt(atlas.getShort(index)) / 1024. - 32.);
        assertTrue(lake.distanceToBank(x, -250) > 1);
        assertTrue(lake.distanceToBank(x + 16, -250) < 0);
    }

    @Test
    void crestsTravelTowardsTheBankAndStayWithinTheCullingEnvelope() {
        double x = AlpineShore.coast(36);
        int offshore = crestTime(x + 2.3), near = crestTime(x + .55);
        assertTrue(near > offshore && near - offshore < 120, "Crests should arrive offshore first");
        for (int n = 0; n < 600; n++) {
            double t = n / 60.;
            for (double d = -1; d <= 9; d += .25) {
                double height = LakeWaves.height(x + d, 36, t, lake);
                assertTrue(Math.abs(height) + 1 < LakeWaves.SURFACE_BOUND);
                assertTrue(Math.abs(height - LakeWaves.height(x + d, 36, t + .01, lake)) < .04);
            }
            assertEquals(LakeWaves.height(33, -188, t), LakeWaves.height(33, -188, t, lake));
            assertEquals(LakeWaves.height(80, 12, t), LakeWaves.height(80, 12, t, lake));
        }
    }

    private static int crestTime(double x) {
        int peak = 0;
        double height = -1;
        for (int n = 0; n < 200; n++) {
            double wave = LakeWaves.height(x, 36, n / 60., lake);
            if (wave > height) {
                height = wave;
                peak = n;
            }
        }
        assertTrue(height > .14, "Expected a distinct crest");
        return peak;
    }

}
