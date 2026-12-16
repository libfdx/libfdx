package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class LakeBedSurveyTest {
    @Test
    void recenteringPreservesTheLakebedTexelGridInBothDirections() {
        checkGrid(LakeWaves.LOCAL_BED_RADIUS, 8);
        checkGrid(LakeWaves.BASIN_BED_RADIUS, 64);
    }

    @Test
    void aDescentAndAnUnderwaterReturnDemandAValidFineTile() {
        var survey = new LakeBedSurvey(LakeWaves.LOCAL_BED_RADIUS);
        assertTrue(survey.captureLocal(0, 25, 0, false));
        assertFalse(survey.detailed());
        assertFalse(survey.captureLocal(0, LakeWaves.BED_DETAIL_RANGE, 0, false));
        assertTrue(survey.captureLocal(0, 5.99f, 0, true));
        assertTrue(survey.detailed());
        assertFalse(survey.captureLocal(6.5f, 1, -6.5f, true));
        assertTrue(survey.captureLocal(6.5f, 1, -6.5f, false));
        assertTrue(survey.captureLocal(90, 9, 43, true));
        assertFalse(survey.detailed());
        assertTrue(survey.captureLocal(90, -1, 43, true));
        survey.ready = false;
        assertTrue(survey.captureLocal(90, -1, 43, true));
        assertTrue(survey.detailed());
    }

    @Test
    void evenDeferredCapturesKeepTheFineFilterFootprintInsideItsTile() {
        var survey = new LakeBedSurvey(LakeWaves.LOCAL_BED_RADIUS);
        float radius = (float) LakeWaves.LOCAL_BED_RADIUS / LakeWaves.BED_DETAIL_SCALE;
        float texel = 2 * radius / LakeWaves.BED_SIZE;
        for (int grid = -512; grid <= 512; grid += 8) {
            survey.ready = false;
            assertTrue(survey.captureLocal(grid, 0, -grid, false));
            for (int side : new int[]{-1, 1}) {
                float x = grid + side * 7, z = -grid + side * 7;
                assertFalse(survey.captureLocal(x, 0, z, true));
                float margin = Math.max(Math.abs(x - survey.x), Math.abs(z - survey.z));
                assertTrue(margin + LakeWaves.BED_DETAIL_RANGE + texel < radius);
                assertEquals(Math.round(survey.x / texel), survey.x / texel);
                assertEquals(Math.round(survey.z / texel), survey.z / texel);
            }
            assertTrue(survey.captureLocal(grid + 7.01f, 0, -grid, true));
        }
    }

    private static void checkGrid(int radius, int grid) {
        float texel = 2f * radius / LakeWaves.BED_SIZE;
        var survey = new LakeBedSurvey(radius);
        assertFalse(survey.ready);
        for (int i = -1024; i <= 1024; i += grid) {
            survey.capture(i, -i);
            assertTrue(survey.ready);
            assertEquals(i, survey.x, texel * .5f);
            assertEquals(-i, survey.z, texel * .5f);
            assertEquals(Math.round(survey.x / texel), survey.x / texel);
            assertEquals(Math.round(survey.z / texel), survey.z / texel);
            // Rounding the projection must not request another capture at the same grid point.
            assertFalse(survey.moved(i, -i, 0));
            assertFalse(survey.moved(i - 124, -i + 124, 124));
            assertTrue(survey.moved(i + grid, -i, 0));
            assertTrue(survey.moved(i, -i - 125, 124));
        }
    }

}
