package io.github.libfdx.samples.cedarinlet.boating;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import io.github.libfdx.samples.cedarinlet.world.ForestStands;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

final class CanoeTest {
    @Test
    void hullShellIsWatertightAtTheStemsKeelAndRails() {
        assertClosed("hull");
    }

    @Test
    void paddleHasNoSplitsAcrossTheLaminationsOrNeck() {
        assertClosed("paddle");
    }

    private static void assertClosed(String model) {
        record Edge(SceneryMesh.Point from, SceneryMesh.Point to) {}
        SceneryMesh shell = new SceneryMesh();
        MODELS.append(shell, model);
        float[] vertices = shell.copyVertices();
        var edges = new HashSet<Edge>();
        var face = new SceneryMesh.Point[3];
        for (int i = 0; i < shell.count(); i += 3) {
            for (int j = 0; j < 3; j++) {
                int k = (i + j) * SceneryMesh.FLOATS;
                face[j] = SceneryMesh.p(vertices[k], vertices[k + 1], vertices[k + 2]);
            }
            for (int j = 0; j < 3; j++) {
                assertNotEquals(face[j], face[(j + 1) % 3], "Collapsed edge");
                assertTrue(edges.add(new Edge(face[j], face[(j + 1) % 3])), "Overlapping faces");
            }
        }
        assertFalse(edges.isEmpty());
        for (Edge edge : edges)
            assertTrue(edges.contains(new Edge(edge.to(), edge.from())), () -> "Open " + model + " edge " + edge);
    }

    @Test
    void cameraClearanceFollowsTheTiltedCanoeAtBothStems() {
        Canoe boat = new Canoe();
        boat.reset();
        LakeWaves.Hull hull = new LakeWaves.Hull();
        hull.heave = .12f;
        hull.trim = .103f;
        hull.heel = -.095f;
        for (int i = 0; i < 8; i++) {
            boat.yaw = (float) (i * Math.PI / 4);
            float sn = (float) Math.sin(boat.yaw), cs = (float) Math.cos(boat.yaw);
            for (float z : new float[] {-2.5f, 0, 2.5f}) {
                float x = z == 0 ? -.56f : 0;
                float eyeX = boat.x + cs * x + sn * z, eyeZ = boat.z - sn * x + cs * z;
                float eyeY = hull.heave + .80f + x * hull.heel + z * hull.trim;
                assertTrue(boat.cameraClearance(eyeX, eyeY, eyeZ, hull) <= 0);
                assertTrue(boat.cameraClearance(eyeX, eyeY + 1, eyeZ, hull) > .5);
            }
        }
    }

    private LakeTerrain deepLake() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++)
            lake.surveyPoint(i, -8);
        return lake;
    }

    @Test
    void driveTurnsCoastsAndResetsFromTheSamePositionAtDifferentFrameRates() {
        LakeTerrain lake = deepLake();
        Canoe slow = new Canoe(), fast = new Canoe();
        slow.reset();
        fast.reset();
        for (int i = 0; i < 240; i++) fast.update(1f / 60, 1, -.40f, true, lake);
        for (int i = 0; i < 120; i++) slow.update(1f / 30, 1, -.40f, true, lake);
        assertEquals(fast.x, slow.x, .001f);
        assertEquals(fast.z, slow.z, .001f);
        assertTrue(fast.speed > 5 && fast.yaw < Canoe.DOCK_YAW - .5f);
        float oldSpeed = fast.speed;
        for (int i = 0; i < 65; i++) fast.update(1f / 60, 0, 0, false, lake);
        assertTrue(fast.speed > 0 && fast.speed < oldSpeed);
        assertTrue(fast.effort < .05f);
        fast.reset();
        assertEquals(Canoe.DOCK_X, fast.x);
        assertEquals(0, fast.speed);
        assertFalse(fast.wake.active());
        assertEquals(0, fast.wake.height(fast.x, fast.z));
    }

    @Test
    void bowStopsAtTheDockAndCanReverseOut() {
        LakeTerrain lake = deepLake();
        SceneryMesh pier = new SceneryMesh();
        pier.box(32, -1, 8, 16, 1.4, 1, SceneryMesh.CEDAR, SceneryMesh.WHITE);
        pier.survey(lake, 0, true);
        Canoe boat = new Canoe();
        boat.reset();
        boat.x = 40;
        boat.z = boat.yaw = 0;
        for (int i = 0; i < 480; i++) boat.update(1f / 60, 1, 0, true, lake);
        assertTrue(boat.z > 5 && boat.z < 5.55);
        assertTrue(Canoe.clear(lake, boat.x, boat.z, 0, 1));
        assertTrue(boat.speed < .1f);
        for (int i = 0; i < 120; i++) boat.update(1f / 60, -1, 0, false, lake);
        assertTrue(boat.z < 4 && boat.speed < -1.5f);
    }

    @Test
    void turningOrReversingByTheLandingStopsTheHullAtTimber() {
        LakeTerrain lake = deepLake();
        Canoe boat = new Canoe();
        boat.reset();
        assertTrue(Canoe.clear(lake, boat.x, boat.z, 0, -1));
        // Both orientations fit. The crew handles its own paddle clearance.
        assertTrue(Canoe.clear(lake, boat.x, boat.z, 0, 1));
        for (int i = 0; i < 360; i++) boat.update(1f / 60, 0, 1, false, lake);
        assertTrue(Canoe.clear(lake, boat.x, boat.z, (float)Math.sin(boat.yaw), (float)Math.cos(boat.yaw)));
        assertTrue(Math.abs(boat.yaw - Canoe.DOCK_YAW) < 1);
        // Approach the real pier and gangway over deep water from both directions.
        for (double x : new double[]{Landing.PIER_X + .9, Landing.SILL_X + 2}) {
            double near = x > Landing.PIER_X ? Landing.PIER_Z : Landing.WALK_Z - Landing.WALK_WIDTH * .5;
            double far = x > Landing.PIER_X ? Landing.PIER_Z + Landing.PIER_LENGTH : Landing.WALK_Z + Landing.WALK_WIDTH * .5;
            for (int direction : new int[]{1,-1}) {
                boat.reset();
                boat.x = (float)x;
                boat.yaw = 0;
                double edge = direction > 0 ? near : far;
                boat.z = (float)(edge - direction * 9);
                for (int i = 0; i < 600; i++) boat.update(1f / 60, direction, 0, false, lake);
                double left = (edge - boat.z) * direction;
                assertTrue(left >= 2.5 && left < 3, "Distance from end of landing " + left);
                assertEquals(0, boat.speed, .01);
            }
        }
    }

    @Test
    void solidInstancesUseTheirRotatedScaledSurfaceBeyondTheInlet() {
        LakeTerrain lake = deepLake();
        SceneryMesh snag = new SceneryMesh();
        snag.box(-2, 0, -.14, 4, .5, .28, SceneryMesh.CEDAR, SceneryMesh.WHITE);
        var kind = ForestStands.Cover.SNAG;
        snag.surveyObstacle(lake, kind, 0);
        lake.obstacle(kind, SceneryMesh.p(800, -.2, 206), 1.5f, 0, 1);
        assertEquals(.55f, lake.height(800, 208.7), .01f);
        assertEquals(-8f, lake.height(802.7, 206));
        assertFalse(Canoe.clear(lake, 800, 209, 0, 1));
    }

}
