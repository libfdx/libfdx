package io.github.libfdx.samples.cedarinlet.wildlife;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.world.BirdPerches;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BirdFlightTest {
    private static LakeTerrain shore() {
        var lake = new LakeTerrain();
        var kinds = BirdPerches.Kind.values();
        for (int i = 0; i < 20; i++)
            lake.perches.add(
                    kinds[i % kinds.length], SceneryMesh.p((i % 4) * 4, 1.4 + (i % 3) * .7, (i / 4) * 4), 1, .2);
        return lake;
    }

    @Test
    void anAirborneBirdCanLandAfterAnotherBirdFreesTheOnlyPerch() {
        var lake = new LakeTerrain();
        lake.perches.add(BirdPerches.Kind.POST, SceneryMesh.p(0, 1.2, 29), 0, 1);
        var perch = lake.perches.get(0);
        perch.occupy(11);
        var flight = new BirdFlight(0);
        var bird = new Wildlife.Animal();
        var canoe = new Canoe();
        flight.settle(bird, 0, 0, lake);
        assertNull(flight.home);
        for (int i = 0; i < 600; i++)
            flight.update(bird, 1. / 30, lake, canoe);
        assertEquals(BirdFlight.Stage.CRUISE, flight.stage);
        perch.release(11);
        for (int i = 0; i < 1200 && flight.stage != BirdFlight.Stage.REST; i++) {
            flight.update(bird, 1. / 30, lake, canoe);
        }
        assertSame(perch, flight.home);
        assertEquals(BirdFlight.Stage.REST, flight.stage);
    }

    @Test
    void eachBirdCompletesBankedApproachesRestsAndDepartsFromAFreeSupport() {
        var lake = shore();
        var canoe = new Canoe();
        var paths = new BirdFlight[12];
        var birds = new Wildlife.Animal[12];
        boolean[] rested = new boolean[12], launched = new boolean[12];
        for (int i = 0; i < birds.length; i++) {
            birds[i] = new Wildlife.Animal();
            paths[i] = new BirdFlight(i);
            paths[i].settle(birds[i], 0, 0, lake);
            assertNotNull(paths[i].home);
        }
        for (int frame = 0; frame < 140 * 30; frame++) {
            var occupied = new HashSet<BirdPerches.Site>();
            for (int i = 0; i < birds.length; i++) {
                var a = birds[i];
                var flight = paths[i];
                double yaw = a.bearing, speed = Math.hypot(a.vx, a.vz), x = a.x, y = a.y, z = a.z;
                flight.update(a, 1. / 30, lake, canoe);
                assertTrue(Math.hypot(Math.hypot(a.x - x, a.z - z), a.y - y) < .55);
                if (speed > 1 && Math.hypot(a.vx, a.vz) > 1) {
                    double turn = Math.atan2(Math.sin(a.bearing - yaw), Math.cos(a.bearing - yaw));
                    assertTrue(Math.abs(turn) * 30 < 1.65);
                }
                if (flight.stage == BirdFlight.Stage.REST) {
                    assertTrue(occupied.add(flight.home));
                    assertEquals(flight.home.x, a.x);
                    assertEquals(flight.home.y, a.y);
                    assertEquals(flight.home.z, a.z);
                    rested[i] |= a.fold == 1.;
                }
                if (flight.stage == BirdFlight.Stage.LAUNCH) launched[i] = true;
            }
        }
        for (int i = 0; i < birds.length; i++) {
            assertTrue(rested[i]);
            assertTrue(launched[i]);
            paths[i].release();
        }
        for (int i = 0; i < lake.perches.size(); i++)
            assertTrue(lake.perches.get(i).available(100));
    }

    @Test
    void positionsAtContactAndThroughTurnsAgreeAcrossFrameRatesAndPause() {
        var coarseLake = shore();
        var fineLake = shore();
        var canoe = new Canoe();
        var coarse = new BirdFlight(3);
        var fine = new BirdFlight(3);
        var a = new Wildlife.Animal();
        var b = new Wildlife.Animal();
        coarse.settle(a, 0, 0, coarseLake);
        fine.settle(b, 0, 0, fineLake);
        for (int i = 0; i < 3200; i++) {
            coarse.update(a, .025, coarseLake, canoe);
            for (int j = 0; j < 3; j++)
                fine.update(b, .025 / 3, fineLake, canoe);
            assertEquals(a.x, b.x, 1e-7);
            assertEquals(a.z, b.z, 1e-7);
            assertEquals(a.y, b.y, 1e-7);
        }
        double phase = a.phase, x = a.x;
        coarse.update(a, 0, coarseLake, canoe);
        assertEquals(x, a.x);
        assertEquals(phase, a.phase);
        var offshore = new BirdFlight(0);
        offshore.settle(a, 0, 0, new LakeTerrain());
        assertNull(offshore.home);
        assertEquals(BirdFlight.Stage.CRUISE, offshore.stage);
    }

    @Test
    void everySpeciesKeepsThreeMeshesAndUsesHysteresisAtEachBoundary() {
        for (var species : BirdSpecies.values()) {
            int previous = Integer.MAX_VALUE;
            for (int level = 0; level < 3; level++) {
                var mesh = new SceneryMesh();
                MODELS.append(mesh, species.model, level);
                int triangles = mesh.count() / 3;
                assertTrue(triangles < previous / 3 && triangles > 50);
                previous = triangles;
            }
        }
        assertEquals(0, BirdRenderer.level(110, 2));
        assertEquals(0, BirdRenderer.level(90, 0));
        assertEquals(1, BirdRenderer.level(90, 1));
        assertEquals(1, BirdRenderer.level(15, 1));
        assertEquals(2, BirdRenderer.level(15, 2));
        assertEquals(2, BirdRenderer.level(8, 0));
    }

}
