package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ChaseCameraTest {
    @Test
    void zoomedOutCameraFindsNarrowObstructionsAndRecoversGradually() {
        var lake = new LakeTerrain();
        var wall = new SceneryMesh();
        wall.box(29, 0, -5.25, 2, 6, .5, 1, 0);
        wall.survey(lake, 0, true);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(800, 600);
        var chase = new ChaseCamera();
        chase.follow(camera, lake, 1f / 60, 30, .8f, 0, 0, 1, .3f, 30);
        float before = camera.position().z();
        assertTrue(before > -4.75 && before < -4);
        assertTrue(camera.position().y() < 3);

        chase.follow(camera, lake, 1f / 60, 35, .8f, 0, 0, 1, .3f, 30);
        assertTrue(camera.position().z() < before && camera.position().z() > -10);
        for (int frame = 0; frame < 90; frame++)
            chase.follow(camera, lake, 1f / 60, 35, .8f, 0, 0, 1, .3f, 30);
        assertEquals(-30 * Math.cos(.3), camera.position().z(), .001);
    }

}
