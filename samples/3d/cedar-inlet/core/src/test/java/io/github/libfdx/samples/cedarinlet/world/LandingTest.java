package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class LandingTest {
    @Test
    void bankClearsTheUndersideOfDeckAndGangway() {
        for (double z = Landing.PIER_Z; z <= Landing.PIER_Z + Landing.PIER_LENGTH; z += .05)
            for (double x = Landing.PIER_X; x <= Landing.PIER_X + Landing.PIER_WIDTH; x += .05)
                assertTrue(
                        AlpineShore.height(x, z) < 0,
                        "Pier must be over open water at " + x + ", " + z);
        for (double z = Landing.WALK_Z - Landing.WALK_WIDTH * .5;
                z <= Landing.WALK_Z + Landing.WALK_WIDTH * .5;
                z += .04)
            for (double x = Landing.SILL_X; x <= Landing.PIER_X; x += .04)
                assertTrue(
                        AlpineShore.height(x, z) < Landing.gangwayY(x) - .23,
                        "Bank crosses a gangway stringer");
    }

    @Test
    void stairTreadsClearTheGradedApproach() {
        for (int i = 0; i < Landing.TREADS; i++) {
            double top = Landing.PORCH_Y - (i + 1) * Landing.STAIR_RISE;
            for (double x = -7.90; x <= -6.32; x += .05)
                for (double run = .01; run < Landing.STAIR_RUN; run += .04) {
                    var p = Boathouse.world(x, 0, Landing.PORCH_Z + i * Landing.STAIR_RUN + run);
                    assertTrue(
                            AlpineShore.height(p.x(), p.z()) < top - .054, "Bank crosses a tread");
                }
        }
        var foot = Boathouse.world(-7.11, 0, Landing.PORCH_Z + Landing.TREADS * Landing.STAIR_RUN);
        assertEquals(Landing.FOOT, AlpineShore.height(foot.x(), foot.z()), .01);
    }

    @Test
    void launchClearsTheActualDockGeometry() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++)
            lake.surveyPoint(i, -8);
        SceneryMesh mesh = new SceneryMesh();
        new Boathouse(mesh).dock();
        mesh.survey(lake, 0, true);
        Canoe boat = new Canoe();
        boat.reset();
        assertTrue(
                Canoe.clear(
                        lake,
                        boat.x,
                        boat.z,
                        (float) Math.sin(boat.yaw),
                        (float) Math.cos(boat.yaw)));
        assertFalse(Canoe.clear(lake, (float) (Landing.PIER_X + .5), boat.z, 0, 1));
        for (int i = 0; i < 210; i++) boat.update(1f / 60, 1, 0, true, lake);
        assertTrue(boat.z < Landing.PIER_Z);
    }

}
