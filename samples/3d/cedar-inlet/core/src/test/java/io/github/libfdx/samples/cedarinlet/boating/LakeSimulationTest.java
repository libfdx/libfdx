package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.sky.MistHabitat;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import io.github.libfdx.samples.cedarinlet.wildlife.Wildlife;
import io.github.libfdx.samples.cedarinlet.world.BasinRidges;
import io.github.libfdx.samples.cedarinlet.world.ForestStands;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class LakeSimulationTest {
    @Test
    void hullFollowsTheSharedWaveSpectrumAndConvergesAcrossFrameRates() {
        Canoe boat = new Canoe();
        boat.reset();
        boat.x = 280;
        boat.z = -160;
        LakeWaves.Hull slow = new LakeWaves.Hull(), fast = new LakeWaves.Hull();
        slow.update(0, 0, boat);
        fast.update(0, 0, boat);
        double min = 1, max = -1, peakRoll = 0, peakPitch = 0;
        for (int n = 1; n <= 1440; n++) {
            float heave = fast.heave, heel = fast.heel, trim = fast.trim;
            fast.update(n / 120., 1. / 120, boat);
            assertEquals(120. * (fast.heave - heave), fast.heaveRate(), .00001);
            assertEquals(120. * (fast.heel - heel), fast.heelRate(), .00001);
            assertEquals(120. * (fast.trim - trim), fast.trimRate(), .00001);
            if (n % 4 == 0) {
                slow.update(n / 120., 1. / 30, boat);
                assertEquals(fast.heave, slow.heave, .006);
                assertEquals(fast.heel, slow.heel, .006);
                assertEquals(fast.trim, slow.trim, .006);
            }
            min = Math.min(min, fast.heave);
            max = Math.max(max, fast.heave);
            peakRoll = Math.max(peakRoll, Math.abs(fast.heel));
            peakPitch = Math.max(peakPitch, Math.abs(fast.trim));
        }
        assertTrue(max - min > .20 && peakRoll > .055 && peakPitch > .035);
        float old = fast.heave;
        fast.update(12, 0, boat);
        assertEquals(old, fast.heave);
        double expected = 0;
        for (int i = 0; i < LakeWaves.COUNT; i++) {
            float[] w = LakeWaves.parameters(i);
            double along = 17. * w[0] - 21. * w[1], across = -17. * w[1] - 21. * w[0];
            double group = .17 * (along - 2. * w[3]) + (i % 2 == 0 ? .34 : -.34) * across + 1.73 * i;
            double phase = along - w[3] * 4. + i * (2.40 + .47 * i) + LakeWaves.CREST_BEND * Math.cos(group);
            double amplitude = w[2] * (LakeWaves.GROUP_MEAN + LakeWaves.GROUP_CONTRAST * Math.sin(group));
            expected += amplitude * (Math.sin(phase) - .5 * LakeWaves.CREST_SHAPE * Math.cos(2 * phase));
        }
        assertEquals(expected * LakeWaves.exposure(17, -21), LakeWaves.height(17, -21, 4), 1e-6);
        assertEquals(1., LakeWaves.exposure(boat.x, boat.z), 1e-7);
    }

    @Test
    void longSwellSpreadsAcrossTheFetchWithoutReversingTheWindSea() {
        // In deep water the transport speed of a wave group is half
        // its phase speed. Weight the directions by energy times speed.
        double east = 0, south = 0, transport = 0, oblique = 0, swell = 0;
        for (int i = 0; i < LakeWaves.COUNT; i++) {
            var w = LakeWaves.parameters(i);
            double k = Math.hypot(w[0], w[1]);
            double weight = w[2] * w[2] * w[3] / (2 * k);
            east += weight * w[0] / k;
            south += weight * w[1] / k;
            transport += weight;
            if (2 * Math.PI / k >= 18) {
                double cross = (.78 * w[0] - .62 * w[1]) / k;
                oblique += weight * cross * cross;
                swell += weight;
            }
        }
        assertTrue((.62 * east + .78 * south) / transport > .72);
        assertTrue(oblique > .12 * swell, "Allow crossing swells after the short waves fade");
    }

    @Test
    void windWavesPassTheIdleLandingAndBuildTowardOpenWater() {
        double dockRange = typicalHeightRange(Canoe.DOCK_X, Canoe.DOCK_Z);
        assertTrue(dockRange > .18 && dockRange < .32, "Sheltered wind waves in metres: " + dockRange);
        for (double[] site : new double[][] {{180, -120}, {-280, 320}, {120, 1780}, {430, 2020}}) {
            double openRange = typicalHeightRange(site[0], site[1]);
            assertTrue(openRange > .50 && openRange > 1.8 * dockRange, "Exposed wind waves in metres: " + openRange);
        }
    }

    private static double typicalHeightRange(double x, double z) {
        double[] heights = new double[120 * 30];
        for (int i = 0; i < heights.length; i++) heights[i] = LakeWaves.height(x, z, i / 30.);
        java.util.Arrays.sort(heights);
        return heights[heights.length * 95 / 100] - heights[heights.length * 5 / 100];
    }

    @Test
    void hullAttitudeRotatesWithTheCanoeAtTheSameCrest() {
        Canoe boat = new Canoe();
        boat.reset();
        LakeWaves.Hull hull = new LakeWaves.Hull();
        hull.update(3, 0, boat);
        float y = hull.heave, heel = hull.heel, trim = hull.trim;
        boat.yaw += Math.PI;
        hull.reset();
        hull.update(3, 0, boat);
        assertEquals(y, hull.heave, .00001);
        assertEquals(-heel, hull.heel, .00001);
        assertEquals(-trim, hull.trim, .00001);
    }

    @Test
    void leeWaterRetainsMistWhileTheExposedLakeStaysClear() {
        var lake = new LakeTerrain();
        int side = MountainBasin.SAMPLES;
        for (int row = 0; row < side; row++) {
            for (int col = 0; col < side; col++) {
                double east = (col - side / 2) * MountainBasin.SPACING;
                double south = (row - side / 2) * MountainBasin.SPACING;
                double x = east * MountainBasin.COS + south * MountainBasin.SIN;
                double z = -east * MountainBasin.SIN + south * MountainBasin.COS;
                float y = (float) (-4 + 31 * Math.exp(-((x+120)*(x+120)+z*z) / 9500.));
                lake.surveyPoint(row * side + col, y);
            }
        }
        var columns = MistHabitat.columns(lake);
        assertTrue(mistTexel(columns, 55, 0, 1024, 0) > 35);
        assertEquals(255, mistTexel(columns, 55, 0, 1024, 2));
        assertEquals(0, mistTexel(columns, 2400, -1200, 12000, 1));
        assertEquals(255, mistTexel(columns, 2400, -1200, 12000, 3));
        // Both maps must stay dry even under bilinear filtering at the shoreline.
        int[] spans = {1024, 12000};
        for (int channel = 0; channel < spans.length; channel++) {
            double halfTexel = .5 * spans[channel] / MistHabitat.SIDE;
            for (int z = -110; z <= 110; z += 5)
                for (int x = -260; x <= 35; x += 5) {
                    if (lake.ground(x, z) < 0) continue;
                    for (int dz = -1; dz <= 1; dz += 2)
                        for (int dx = -1; dx <= 1; dx += 2)
                            assertEquals(0, mistTexel(columns, x + dx * halfTexel, z + dz * halfTexel,
                                    spans[channel], channel + 2));
                }
        }
    }

    private static int mistTexel(java.nio.ByteBuffer columns, double x, double z, int span, int channel) {
        int side = MistHabitat.SIDE;
        int col = (int) Math.floor((.5 + x / span) * side);
        int row = (int) Math.floor((.5 + z / span) * side);
        return columns.get((row * side + col) * 4 + channel) & 255;
    }

    @Test
    void treeRootFollowsTheSameSurveyTriangleThatIsDrawn() {
        int cells = MountainBasin.SAMPLES - 1;
        int cell = (cells / 2) * cells + cells / 2;
        byte[] survey = new byte[cells * cells + 18];
        survey[cell] = 1;
        var data = java.nio.ByteBuffer.wrap(survey);
        data.position(cells * cells);
        for (int value : new int[] {1280, 1280, 110, 1280, 1288, 130, 1288, 1280, 150})
            data.putShort((short) value);
        var ridges = new BasinRidges(survey, 100);
        var mesh = new SceneryMesh();
        var up = SceneryMesh.p(0, 1, 0);
        assertTrue(ridges.emit(mesh, cell, up, up, up, up));
        assertEquals(3, mesh.count());
        float[] vs = mesh.copyVertices();
        int stride = SceneryMesh.FLOATS;
        var centre =
                SceneryMesh.p(
                        (vs[0] + vs[stride] + vs[2 * stride]) / 3.,
                        0,
                        (vs[2] + vs[stride + 2] + vs[2 * stride + 2]) / 3.);
        assertEquals(
                (vs[1] + vs[stride + 1] + vs[2 * stride + 1]) / 3.,
                ridges.root(cell, centre).y(),
                .0001);
        assertFalse(ridges.emit(mesh, cell - 1, up, up, up, up));
        assertSame(centre, ridges.root(cell - 1, centre));
    }

    @Test
    void animalsStayInTheirHabitatAndPauseWithTheSimulation() {
        Canoe boat = new Canoe();
        boat.reset();
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++)
            lake.surveyPoint(i, -8);
        SceneryMesh bank = new SceneryMesh();
        bank.box(-75, -3, -60, 78, 3.42, 120, SceneryMesh.EARTH, SceneryMesh.WHITE);
        bank.survey(lake, 0, true);
        Wildlife life = new Wildlife();
        life.update(0, 0, boat, lake);
        for (Wildlife.Kind kind : Wildlife.Kind.values()) assertTrue(life.present(kind, 0));
        var fish = life.animal(Wildlife.Kind.TROUT, 0);
        for (int i = 1; i <= 480; i++) {
            life.update(i / 60., 1. / 60, boat, lake);
            assertTrue(fish.y < -.12 && fish.y >= lake.ground(fish.x, fish.z));
        }
        for (Wildlife.Kind kind : Wildlife.Kind.values()) {
            var a = life.animal(kind, 0);
            double x = a.x, z = a.z, p = a.phase;
            life.update(8, 0, boat, lake);
            assertEquals(x, a.x);
            assertEquals(z, a.z);
            assertEquals(p, a.phase);
            life.update(8.025, .025, boat, lake);
            assertTrue(Math.hypot(a.x - x, a.z - z) > 1e-7);
            assertNotEquals(p, a.phase);
        }
        boat.x = 720;
        boat.z = 190;
        life.update(9, 1. / 60, boat, lake);
        assertFalse(life.present(Wildlife.Kind.BUTTERFLY, 0));
        assertFalse(life.present(Wildlife.Kind.MOSQUITO, 0));
        assertTrue(life.present(Wildlife.Kind.TROUT, 0));
    }

    @Test
    void troutCanSwimBeneathTheDeckButAvoidItsEightPiles() {
        double outer = Landing.PIER_X + Landing.PIER_WIDTH - .15;
        for (double x : new double[]{Landing.PIER_X + .15, outer}) {
            for (int i = 0; i < 4; i++) {
                double z = Landing.PIER_Z + .18 + i * (Landing.PIER_LENGTH - .36) / 3;
                assertTrue(Landing.hitsPile(x, z, 0));
                assertTrue(Landing.hitsPile(x + .29, z, .18));
                assertFalse(Landing.hitsPile(x + .30, z, .18));
                assertFalse(Landing.hitsPile(Landing.PIER_X + Landing.PIER_WIDTH * .5, z, .35));
            }
        }
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -6);
        var boat = new Canoe();
        boat.reset();
        var wildlife = new Wildlife();
        wildlife.airborne = false;
        wildlife.update(0, 0, boat, lake);
        var lead = wildlife.animal(Wildlife.Kind.TROUT, 0);
        lead.x = outer + 1.25;
        lead.z = Landing.PIER_Z + .18;
        lead.bearing = -Math.PI / 2;
        lead.vx = -1;
        lead.vz = 0;
        for (int frame = 1; frame <= 35 * 30; frame++) {
            wildlife.update(frame / 30., 1. / 30, boat, lake);
            for (int i = 0; i < 32; i++) {
                var fish = wildlife.animal(Wildlife.Kind.TROUT, i);
                assertFalse(Landing.hitsPile(fish.x, fish.z, .34 * fish.size));
            }
        }
    }

    @Test
    void troutTurnAwayFromAShoalWithoutReversingOrBeingMovedBackToSchool() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -6);
        SceneryMesh bank = new SceneryMesh();
        bank.box(9, -3, -12, 3, 4, 24, SceneryMesh.EARTH, SceneryMesh.WHITE);
        bank.survey(lake, 0, true);
        Canoe canoe = new Canoe();
        canoe.reset();
        for (int hz : new int[]{30, 120}) {
            Wildlife wildlife = new Wildlife();
            wildlife.update(0, 0, canoe, lake);
            var fish = wildlife.animal(Wildlife.Kind.TROUT, 0);
            fish.x = 8.65;
            fish.z = .5;
            fish.bearing = Math.PI / 2;
            fish.vx = 1;
            double travelled = 0;
            for (int frame = 1; frame <= 15 * hz; frame++) {
                double x = fish.x, y = fish.y, z = fish.z, yaw = fish.bearing;
                wildlife.update((double) frame / hz, 1. / hz, canoe, lake);
                double step = Math.hypot(x - fish.x, z - fish.z);
                travelled += step;
                assertTrue(step <= 2.83 / hz && Math.abs(y - fish.y) <= 2.5 / hz);
                assertTrue(Math.abs(fish.bearing - yaw) <= 3.201 / hz);
                assertTrue(lake.height(fish.x, fish.z) < fish.y);
            }
            assertTrue(travelled > 4);
        }
    }

    @Test
    void schoolingTroutTurnInForwardArcsEvenWhenTheCanoeCrossesAndFramesVary() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        for (double[] frameTimes : new double[][]{{1. / 30}, {1. / 120}, {.016, .034, .065, .021}}) {
            var canoe = new Canoe();
            canoe.reset();
            var life = new Wildlife();
            life.airborne = false;
            life.update(0, 0, canoe, lake);
            double[] rate = new double[32], yaw = new double[32], x = new double[32], z = new double[32];
            double time = 0, lastDt = 0, distance = 0;
            for (int frame = 0; time < 16; frame++) {
                double dt = frameTimes[frame % frameTimes.length];
                for (int i = 0; i < rate.length; i++) {
                    var fish = life.animal(Wildlife.Kind.TROUT, i);
                    yaw[i] = fish.bearing;
                    x[i] = fish.x;
                    z[i] = fish.z;
                }
                time += dt;
                canoe.x = Canoe.DOCK_X + 6 * (float) Math.sin(time * .37);
                canoe.z = Canoe.DOCK_Z + 4 * (float) Math.sin(time * .55);
                canoe.speed = 1.8f;
                life.update(time, dt, canoe, lake);
                for (int i = 0; i < rate.length; i++) {
                    var fish = life.animal(Wildlife.Kind.TROUT, i);
                    double next = (fish.bearing - yaw[i]) / dt;
                    assertTrue(Math.abs(next) <= 1.78, "Trout turned through its length too quickly");
                    if (frame > 0) assertTrue(Math.abs(next - rate[i]) <= 3.65 * .5 * (dt + lastDt),
                            "Trout flipped its steering direction between frames");
                    rate[i] = next;
                    double dx = fish.x - x[i], dz = fish.z - z[i];
                    double forward = dx * Math.sin(fish.bearing) + dz * Math.cos(fish.bearing);
                    assertTrue(forward >= .99 * Math.hypot(dx, dz) - 1e-8);
                    assertTrue(lake.height(fish.x, fish.z) + .10 < fish.y);
                    distance += forward;
                }
                lastDt = dt;
            }
            assertTrue(distance > 32 * 8, "School stopped during the canoe pass");
        }
    }

    @Test
    void aSchoolMovesToAnotherHabitatOnlyWhenItIsInvisible() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -6);
        Canoe boat = new Canoe();
        boat.reset();
        Wildlife life = new Wildlife();
        var kind = Wildlife.Kind.TROUT;
        life.update(0, 0, boat, lake);
        var fish = life.animal(kind, 0);
        int settlements = 0;
        for (int frame = 1; frame <= 3600; frame++) {
            double x = fish.x, z = fish.z, previous = life.visibility(kind, 0);
            boat.x += 3.7f / 60;
            life.update(frame / 60., 1. / 60, boat, lake);
            double visibility = life.visibility(kind, 0);
            assertTrue(Math.abs(visibility - previous) <= .026);
            if (Math.hypot(fish.x - x, fish.z - z) > .05) {
                settlements++;
                assertTrue(previous < .001 && visibility == 0);
            }
        }
        assertTrue(settlements >= 2);
    }

    @Test
    void aBlockedBearCanWalkAroundATrunkWithContinuousFootingAndGait() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, 1);
        Canoe boat = new Canoe();
        boat.x = boat.z = 210;
        ShoreMammals life = new ShoreMammals();
        life.update(0, boat, lake);
        var bear = life.animals[0];
        double startX = bear.x, startZ = bear.z;
        lake.trunk(SceneryMesh.p(startX, 1, startZ + 1.2), 23);
        bear.heading = 0;
        bear.targetX = startX;
        bear.targetZ = startZ + 8;
        bear.decision = 20;
        double sideways = 0;
        for (int i = 0; i < 720; i++) {
            double x = bear.x, z = bear.z, gait = bear.gait, y = bear.footY, heading = bear.heading;
            life.update(1. / 60, boat, lake);
            assertTrue(Math.abs(bear.heading - heading) <= 2.601 / 60);
            assertTrue(Math.abs(bear.gait - gait) < .097 && Math.abs(bear.footY - y) < .01);
            assertTrue(Math.hypot(bear.x - x, bear.z - z) < 3.11 / 60);
            assertFalse(lake.nearTrunk(bear.x, bear.z, .55));
            sideways = Math.max(sideways, Math.abs(bear.x - startX));
        }
        assertTrue(sideways > 1);
    }

    @Test
    void aThinRockAtTheFirstStepTriggersADetour() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, 1);
        Canoe boat = new Canoe();
        boat.x = boat.z = 210;
        ShoreMammals life = new ShoreMammals();
        life.update(0, boat, lake);
        var bear = life.animals[0];
        double x = bear.x, z = bear.z;
        var stone = ForestStands.Cover.STONE_0;
        SceneryMesh ridge = new SceneryMesh();
        ridge.box(-1, 0, .07, 2, .5, .12, SceneryMesh.EARTH, SceneryMesh.WHITE);
        ridge.surveyObstacle(lake, stone, 0);
        lake.obstacle(stone, SceneryMesh.p(x, 1, z), 1, 1, 0);
        bear.heading = 0;
        bear.targetX = x;
        bear.targetZ = z + 4;
        bear.decision = 20;
        life.update(1. / 60, boat, lake);
        assertTrue(bear.detourTime > 0);
        for (int i = 0; i < 360; i++) {
            life.update(1. / 60, boat, lake);
            assertTrue(lake.height(bear.x, bear.z) < 1.28);
        }
        assertTrue(Math.hypot(bear.x - x, bear.z - z) > 1);
    }

    @Test
    void disablingFishAndAirborneAnimalsPausesOnlyTheSelectedGroup() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        Canoe canoe = new Canoe();
        canoe.reset();
        Wildlife wildlife = new Wildlife();
        wildlife.update(0, 0, canoe, lake);
        var fish = wildlife.animal(Wildlife.Kind.TROUT, 0);
        var bird = wildlife.animal(Wildlife.Kind.SWALLOW, 0);
        double fishPhase = fish.phase, birdPhase = bird.phase;

        wildlife.fish = false;
        wildlife.update(.1, .1, canoe, lake);
        assertEquals(fishPhase, fish.phase);
        assertNotEquals(birdPhase, bird.phase);

        wildlife.fish = true;
        wildlife.airborne = false;
        birdPhase = bird.phase;
        wildlife.update(.2, .1, canoe, lake);
        assertNotEquals(fishPhase, fish.phase);
        assertEquals(birdPhase, bird.phase);
    }

    @Test
    void mammalsAvoidWaterAndTrunksAndReactToTheBoat() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++)
            lake.surveyPoint(i, -6);
        SceneryMesh bank = new SceneryMesh();
        bank.box(-55, -3, -70, 56, 4, 115, SceneryMesh.EARTH, SceneryMesh.WHITE);
        bank.survey(lake, 0, true);
        lake.trunk(SceneryMesh.p(-8, 1, -24), 24);
        ShoreMammals life = new ShoreMammals();
        Canoe boat = new Canoe();
        boat.x = 220;
        boat.z = 220;
        life.update(0, boat, lake);
        var bear = life.animals[0];
        var wolf = life.animals[2];
        assertTrue(bear.placed && wolf.placed);
        assertFalse(lake.nearTrunk(bear.x, bear.z, .55));
        double x = bear.x, z = bear.z;
        boat.x = (float) (x + 1);
        boat.z = (float) (z + 1);
        life.update(1. / 60, boat, lake);
        assertEquals(ShoreMammals.Activity.FLEE, bear.activity);
        for (int i = 0; i < 300; i++) life.update(1. / 60, boat, lake);
        assertTrue(Math.hypot(boat.x - bear.x, boat.z - bear.z) > 3);
        boat.x = 200;
        for (int i = 0; i < 3600; i++) {
            life.update(1. / 30, boat, lake);
            for (int j = 0; j < life.animals.length; j++) {
                var a = life.animals[j];
                for (int k = j + 1; k < life.animals.length; k++) {
                    var b = life.animals[k];
                    if (a.placed && b.placed)
                        assertTrue(Math.hypot(a.x - b.x, a.z - b.z) >= a.bodyRadius + b.bodyRadius);
                }
            }
            for (var a : life.animals)
                if (a.placed) {
                    assertTrue(lake.ground(a.x, a.z) > .11);
                    assertFalse(lake.nearTrunk(a.x, a.z, .55));
                }
        }
        assertTrue(Math.hypot(wolf.x + 16, wolf.z - 18) > 1);
        x = wolf.x;
        z = wolf.z;
        double phase = wolf.phase;
        life.update(0, boat, lake);
        assertEquals(x, wolf.x);
        assertEquals(z, wolf.z);
        assertEquals(phase, wolf.phase);
    }
}
