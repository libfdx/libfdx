package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.math.Vector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CabinViewTest {
    private final CabinView view = new CabinView();
    private final Camera camera = new Camera().projection(CameraProjection.PERSPECTIVE).nearFar(.18f, 22000)
            .viewport(1280, 800).fieldOfView(68);
    private final float[] matrix = new float[16];

    private boolean look(double x, double z, double toX, double toZ) {
        var eye = Boathouse.world(x, 3.2, z);
        var at = Boathouse.world(toX, 3.2, toZ);
        camera.position(eye.x(), eye.y(), eye.z()).lookAt(at.x(), at.y(), at.z()).update();
        camera.combined().copyValues(matrix, 0);
        return view.update(camera, matrix, 1280, 800);
    }

    @Test
    void skipsClosedRearWallOnlyFromWellInside() {
        assertTrue(look(-7, -9, -7, -10));
        assertTrue(view.empty());
        assertFalse(look(-7, -4.1, -7, -10));
        assertFalse(look(-7, -2, -7, -10));
        assertFalse(look(-28, 10, -7, -10));
    }

    @Test
    void retainsDoorAndWindowViewsAtObliqueAngles() {
        int trimmed = 0;
        for (int yaw = 0; yaw < 360; yaw += 3) {
            double angle = Math.toRadians(yaw);
            if (!look(-6.1, -7, -6.1 + Math.cos(angle), -7 + Math.sin(angle))) continue;
            trimmed++;
            checkProjection(-7, -4);
            for (var w : Boathouse.WINDOWS) {
                checkProjection(w.x(), w.z());
                checkProjection(w.x1(), w.z1());
                checkProjection((w.x() + w.x1()) * .5, (w.z() + w.z1()) * .5);
            }
        }
        assertTrue(trimmed > 50);
    }

    private void checkProjection(double x, double z) {
        var p = Boathouse.world(x, 3.2, z);
        var world = new Vector3(p.x(), p.y(), p.z());
        var screen = camera.project(world, new Vector3());
        if (world.subtract(camera.position()).dot(camera.direction()) < camera.near()) return;
        float u = screen.x(), v = 800 - screen.y();
        if (u < 0 || u >= 1280 || v < 0 || v >= 800) return;
        assertFalse(view.empty());
        assertTrue(u >= view.x() && u < view.x() + view.width());
        assertTrue(v >= view.y() && v < view.y() + view.height());
    }

}
