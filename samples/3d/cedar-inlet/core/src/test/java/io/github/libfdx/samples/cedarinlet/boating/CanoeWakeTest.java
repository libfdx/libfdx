package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class CanoeWakeTest {
    @Test
    void hullRadiatesLaterallyAndWavesContinueAfterItStops() {
        var lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        var wake = new CanoeWake();
        float dt = 1f / 60, z = 0;
        for (int i = 0; i < 60; i++) wake.update(dt, 40, z, 0, 40, z, 0, lake);
        assertFalse(wake.active());
        for (int i = 0; i < 300; i++) {
            float ahead = z + 3.6f * dt;
            wake.update(dt, 40, z, 0, 40, ahead, 0, lake);
            z = ahead;
        }
        float outsideHull = 0;
        for (float s = z - 10; s < z; s += .16f) {
            float port = wake.height(38, s);
            assertEquals(port, wake.height(42, s), .003);
            outsideHull = Math.max(outsideHull, Math.abs(port));
        }
        assertTrue(outsideHull > .025f, "Outward wave height " + outsideHull);
        float old = wake.height(42, z - 4);
        wake.update(0, 40, z, 0, 40, z, 0, lake);
        assertEquals(old, wake.height(42, z - 4));
        wake.update(dt, 40, z, 0, 40, z, 0, lake);
        float halfStep = wake.height(42, z - 4);
        wake.update(dt, 40, z, 0, 40, z, 0, lake);
        float endStep = wake.height(42, z - 4);
        assertNotEquals(old, endStep, .0001);
        assertEquals(.5f * (old + endStep), halfStep, .00001);
        for (int i = 2; i < 60; i++) wake.update(dt, 40, z, 0, 40, z, 0, lake);
        assertNotEquals(old, wake.height(42, z - 4), .005);
        wake.reset();
        assertEquals(0, wake.height(42, z - 4));
    }

    @Test
    void aeratedWaterStaysAtTheContactAndDissipatesAfterTheStroke() {
        var lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        var bank = new SceneryMesh();
        bank.box(42, -1, -60, 2, 2, 120, SceneryMesh.EARTH, SceneryMesh.WHITE);
        bank.survey(lake, 0, true);
        var wake = new CanoeWake();
        wake.update(1f / 30, 40, 0, 0, 40, .1f, 0, lake);
        wake.aerate(40, 0, .7, .8);
        wake.aerate(43, 0, .7, .8);
        int fresh = foamByte(wake, 40, 0);
        assertTrue(fresh > 190);
        assertEquals(0, foamByte(wake, 43, 0));
        wake.update(.000001f, 40, 4, 0, 40, 4, 0, lake);
        assertEquals(fresh, foamByte(wake, 40, 0));
        for (int i = 0; i < 60; i++) wake.update(1f / 30, 40, 4, 0, 40, 4, 0, lake);
        int aged = foamByte(wake, 40, 0);
        assertTrue(aged > 0 && aged < fresh / 2);
        wake.reset();
        wake.update(1f / 30, 40, 0, 0, 40, .1f, 0, lake);
        assertEquals(0, foamByte(wake, 40, 0));
    }

    private static int foamByte(CanoeWake wake, float x, float z) {
        int col = (int) Math.floor((x - wake.originX()) / CanoeWake.CELL);
        int row = (int) Math.floor((z - wake.originZ()) / CanoeWake.CELL);
        return wake.pack().get(4 * ((3 * row + 2) * CanoeWake.SIZE + col)) & 255;
    }

    @Test
    void textureContentsAreIndependentOfUploadCadenceAsTheCanoeMoves() {
        var lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        var everyFrame = new CanoeWake();
        var occasional = new CanoeWake();
        for (int frame = 0; frame < 85; frame++) {
            float z = .12f * frame;
            everyFrame.update(1f / 60, 40, z, 0, 40, z + .12f, 0, lake);
            occasional.update(1f / 60, 40, z, 0, 40, z + .12f, 0, lake);
            everyFrame.aerate(40, z, .7, .8);
            occasional.aerate(40, z, .7, .8);
            var pixels = everyFrame.pack();
            if (frame % 5 == 0) assertEquals(occasional.pack(), pixels, "Frame " + frame);
        }
    }

    @Test
    void aDryBankBlocksPropagationAndScrollingPreservesWorldSpaceWaves() {
        var lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        var bank = new SceneryMesh();
        bank.box(42, -1, -60, 2, 2, 120, SceneryMesh.EARTH, SceneryMesh.WHITE);
        bank.survey(lake, 0, true);
        var wake = new CanoeWake();
        for (int i = 0; i < 210; i++) {
            wake.update(1f / 30, 40, i * .1f, 0, 40, (i + 1) * .1f, 0, lake);
        }
        float peak = 0;
        for (int i = 0; i < 60; i++) {
            double z = 9 + i * .16;
            peak = Math.max(peak, Math.abs(wake.height(38, z)));
            assertEquals(0, wake.height(45, z));
        }
        assertTrue(peak > .02f);
        float at = wake.height(38, 17), origin = wake.originZ();
        // Recenter between physics steps. The overlapping cells must retain their lake coordinates.
        wake.update(.000001f, 40, 27, 0, 40, 27, 0, lake);
        assertNotEquals(origin, wake.originZ());
        assertEquals(at, wake.height(38, 17), .00001f);
    }

}
