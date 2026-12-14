package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ShoreWalkTest {
    private static final LakeTerrain lake = new LakeTerrain();
    private static Warehouse warehouse;
    private final Camera camera = new Camera().projection(CameraProjection.PERSPECTIVE)
            .nearFar(.18f, 22000).viewport(1280, 800);

    @BeforeAll
    static void landing() throws IOException {
        var forest = new ForestStands(lake);
        var shore = new SceneryMesh();
        var stones = ShoreAssets.stones(forest);
        new AlpineShore(shore, stones).groundSurface();
        shore.survey(lake, 0, true);
        new AlpineShore(new SceneryMesh(), stones).forest(forest);
        try (var file = ShoreWalkTest.class.getResourceAsStream("/structures/warehouse.glb")) {
            assertNotNull(file);
            var hall = new SceneryMesh();
            warehouse = new Warehouse(file.readAllBytes(), hall);
            hall.survey(lake, 0, true);
        }
    }

    @Test
    void ascendOpenEnterCloseAndReturnToTheTrail() {
        for (int rate : new int[]{15, 120}) {
            var walk = new ShoreWalk(lake, warehouse);
            var foot = Boathouse.world(-7, 5, -.95);
            camera.position(foot.x(), foot.y(), foot.z())
                    .direction((float) -Math.sin(Boathouse.YAW), 0, (float) -Math.cos(Boathouse.YAW)).update();
            walk.start(camera, true);
            assertEquals(Landing.FOOT + 1.65, camera.position().y(), .10);
            for (int i = 0; i < rate * 2; i++) walk.update(camera, 1f / rate, 1, 0, false);
            assertTrue(walk.nearDoor());
            assertEquals(Landing.PORCH_Y + 1.65, camera.position().y(), .02);
            assertTrue(localZ() > -4);
            walk.toggleDoor();
            for (int i = 0; i < rate; i++) walk.swing(1f / rate, true);
            assertEquals(Math.PI * .5, walk.doorAngle(), 1e-6);
            for (int i = 0; i < rate && localZ() > -5.35; i++) walk.update(camera, 1f / rate, 1, 0, false);
            assertTrue(localZ() <= -5.35 && walk.nearDoor());
            walk.toggleDoor();
            walk.swing(1, true);
            assertEquals(0, walk.doorAngle(), 1e-6);
            for (int i = 0; i < rate; i++) walk.update(camera, 1f / rate, -1, 0, false);
            assertTrue(localZ() < -4);
            walk.toggleDoor();
            for (int i = 0; i < rate; i++) walk.update(camera, 1f / rate, 1, 0, false);
            walk.swing(1, true);
            for (int i = 0; i < rate * 3; i++) walk.update(camera, 1f / rate, -1, 0, false);
            assertTrue(localZ() > -1.15);
        }
    }

    private double localZ() {
        return AlpineShore.cabinZ(camera.position().x(), camera.position().z());
    }

    @Test
    void theDoorReversesBeforeItCanSweepThroughTheWalker() {
        var walk = new ShoreWalk(lake, warehouse);
        var front = Boathouse.world(-7, 3, -3.4);
        camera.position(front.x(), front.y(), front.z()).direction(-1, 0, 0).update();
        walk.start(camera, true);
        walk.toggleDoor();
        walk.swing(1, true);
        var inside = Boathouse.world(-7, 3, -4.66);
        camera.position(inside.x(), inside.y(), inside.z()).update();
        walk.start(camera, true);
        walk.toggleDoor();
        walk.swing(1, true);
        assertTrue(walk.doorAngle() > 0 && walk.doorAngle() < Math.PI * .5);
        walk.swing(1, true);
        assertEquals(Math.PI * .5, walk.doorAngle(), 1e-6);
    }

    @Test
    void furnitureBlocksFeetButLeavesTheAisleOpen() {
        assertTrue(warehouse.cabinFurniture(-8.9, -9, .26));
        assertTrue(warehouse.cabinFurniture(-4.9, -7.5, .26));
        assertTrue(warehouse.cabinFurniture(-6.25, -10, .26));
        assertFalse(warehouse.cabinFurniture(-7, -6.4, .26));
    }

    @Test
    void bothDoorwaysAreOpenAndTheRoofIsNeverTheFloor() {
        for (int rate : new int[] {15, 120}) {
            var walk = new ShoreWalk(lake, warehouse);
            walk.start(camera, false);
            assertTrue(camera.position().z() < Warehouse.FRONT);
            for (int i = 0; i < rate * 12; i++) {
                walk.update(camera, 1f / rate, 1, 0, false);
                float z = camera.position().z();
                if (z > Warehouse.FRONT + 1 && z < Warehouse.BACK)
                    assertEquals(Warehouse.FLOOR + 1.65, camera.position().y(), .002);
            }
            assertEquals(47.53, camera.position().z(), .1);
        }
    }

    @Test
    void theAisleAndBothPersonnelDoorsLeadThroughTheWing() {
        var walk = new ShoreWalk(lake, warehouse);
        for (float z : new float[] {20.6f, 29.4f, 38.2f}) {
            camera.position(-14, 4, z).direction(-1, 0, 0).update();
            walk.start(camera, true);
            for (int i = 0; i < 280; i++) walk.update(camera, 1f / 60, 1, 0, false);
            assertTrue(camera.position().x() < -27, "Blocked door at " + z);
        }
        camera.position(-27.375f, 4, 20.6f).direction(0, 0, 1).update();
        walk.start(camera, true);
        for (int i = 0; i < 380; i++) walk.update(camera, 1f / 60, 1, 0, false);
        assertTrue(camera.position().z() > 38);
    }

    @Test
    void dispatchLeadsAroundTheLightBaffleToTheUnlitSwitchboards() {
        for (int rate : new int[]{15, 120}) {
            var walk = new ShoreWalk(lake, warehouse);
            camera.position(-14, 4, 20.6f).direction(-1, 0, 0).update();
            walk.start(camera, true);
            for (int i = 0; i < rate * 8; i++) walk.update(camera, 1f / rate, 1, 0, false);
            assertEquals(-35.46, camera.position().x(), .10, "The baffle must stop a straight approach");
            assertFalse(Warehouse.behindBaffle(camera.position().x(), camera.position().z()));
            for (int i = 0; i < rate * 5 / 4; i++) walk.update(camera, 1f / rate, 0, 1, false);
            assertTrue(camera.position().z() < 17.4);
            assertFalse(Warehouse.behindBaffle(-36.4f, 17.1f));
            assertTrue(Warehouse.behindBaffle(-37, 18.4f));
            for (int i = 0; i < rate * 2; i++) walk.update(camera, 1f / rate, 1, 0, false);
            assertEquals(-39.726, camera.position().x(), .10, "Stop at the switchboard");
            assertTrue(Warehouse.behindBaffle(camera.position().x(), camera.position().z()));
            assertEquals(Warehouse.FLOOR + 1.65, camera.position().y(), .002);
        }
    }

    @Test
    void indoorExposureFadesAcrossThresholdsAndAboveTheRoof() {
        assertEquals(.94f, Warehouse.exposure(-13, 4, 10), .001f);
        assertEquals(.94f, Warehouse.exposure(-13, 19, 23), .001f);
        assertTrue(Warehouse.exposure(-13, 4, Warehouse.FRONT) > .94f);
        assertEquals(2.60f, Warehouse.exposure(-13, 4, 26), .001f);
        assertEquals(2.60f, Warehouse.exposure(-28, 4, 26), .001f);
    }

    @Test
    void headMotionSettlesWithoutDriftingAim() {
        var walk = new ShoreWalk(lake, warehouse);
        walk.start(camera, false);
        float x = camera.direction().x(), y = camera.direction().y();
        for (int i = 0; i < 40; i++) walk.update(camera, 1f / 60, 1, 0, false);
        assertNotEquals(y, camera.direction().y(), .0001);
        for (int i = 0; i < 80; i++) walk.update(camera, 1f / 60, 0, 0, false);
        assertEquals(x, camera.direction().x(), .00001);
        assertEquals(y, camera.direction().y(), .00001);
    }

    @Test
    void sprintCannotCrossCargoEvenAfterAFrameStall() {
        camera.position(Warehouse.X, 40, 24).direction(1, 0, 0).update();
        var walk = new ShoreWalk(lake, warehouse);
        walk.start(camera, true);
        assertEquals(24, camera.position().z(), .001);
        walk.update(camera, 2f, 1, 0, true);
        var eye = camera.position();
        assertTrue(eye.x() > Warehouse.X + 1 && eye.x() < Warehouse.X + 7);
        assertFalse(warehouse.blocked(eye.x(), eye.z(), .25));
        assertTrue(warehouse.blocked(eye.x() + .1, eye.z(), .26));
    }

    @Test
    void followTheTrackFromTheApronToTheFootOfTheGangway() {
        var walk = new ShoreWalk(lake, warehouse);
        float dx = -1.55f - Warehouse.X, dz = (float) Landing.WALK_Z - 12.5f;
        camera.position(Warehouse.X, 30, 12.5f).direction(dx, 0, dz).update();
        walk.start(camera, true);
        int frames = (int) (Math.hypot(dx, dz) / 2.9 * 60);
        for (int i = 0; i < frames; i++) walk.update(camera, 1f / 60, 1, 0, false);
        assertEquals(-1.55, camera.position().x(), .06);
        assertEquals(Landing.WALK_Z, camera.position().z(), .06);
    }

    @Test
    void crossTheGangwayAndStopBeforeOpenWater() {
        camera.position(-1, 20, (float) Landing.WALK_Z).direction(1, 0, 0).update();
        var walk = new ShoreWalk(lake, warehouse);
        walk.start(camera, true);
        for (int i = 0; i < 90; i++) walk.update(camera, 1f / 30, 1, 0, false);
        assertEquals(Landing.PIER_X + Landing.PIER_WIDTH, camera.position().x(), .1);
        assertEquals(Landing.DECK + 1.65, camera.position().y(), .001);
        for (int i = 0; i < 85; i++) walk.update(camera, 1f / 30, -1, 0, false);
        assertTrue(camera.position().x() < Landing.BANK_X);
    }

    @Test
    void flightOverWaterFallsBackToDryGroundAndDiagonalSpeedIsLimited() {
        var walk = new ShoreWalk(lake, warehouse);
        camera.position(80, 52, -6).direction(0, -1, .1f).update();
        walk.start(camera, true);
        float x = camera.position().x(), z = camera.position().z();
        assertEquals(Warehouse.X, x, 1);
        walk.update(camera, .25f, 1, 1, false);
        assertEquals(2.9 * .25, Math.hypot(camera.position().x() - x, camera.position().z() - z), .001);
    }

}
