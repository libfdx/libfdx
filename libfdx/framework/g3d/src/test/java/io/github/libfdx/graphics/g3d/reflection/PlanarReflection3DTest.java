package io.github.libfdx.graphics.g3d.reflection;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.texture.TextureOrigin;
import io.github.libfdx.math.Vector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class PlanarReflection3DTest {
    private static Camera camera() {
        return new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1600, 900)
                .fieldOfView(64).nearFar(.3f, 3000).position(6, 5, 1).direction(-.19f, -.4f, -1).update();
    }

    @Test
    void lakeRaisedFloorAndTiltedMirrorReverseWindingExactlyOnce() {
        var source = camera();
        float[] original = new float[16], recorded = new float[16];
        source.combined().copyValues(original, 0);
        var lake = new PlanarReflection3D(0, 1, 0, 0);
        var floor = new PlanarReflection3D(0, 2, 0, -6);
        var wall = new PlanarReflection3D(1, 0, 1, -4);
        var slanted = new PlanarReflection3D(1, -3, 2, 4);
        for (var mirror : new PlanarReflection3D[]{lake, floor, wall, slanted}) {
            mirror.update(source, .69);
            var point = Vector3.of(8, .5f, -30);
            var reflected = Vector3.of(0, 0, 0);
            var clip = Vector3.of(0, 0, 0);
            for (int i = 0; i < 12; i++) {
                point.set(8 + i, .5f - i, -30 + i);
                mirror.reflection().transformPosition(point, reflected);
                assertEquals(-mirror.distance(point.x(), point.y(), point.z()),
                        mirror.distance(reflected.x(), reflected.y(), reflected.z()), 1e-5);
                mirror.worldToClip().transformProjective(point, clip);
                mirror.camera().combined().transformProjective(reflected, reflected);
                assertEquals(clip.x(), reflected.x(), 1e-5);
                assertEquals(clip.y(), reflected.y(), 1e-5);
                assertEquals(clip.z(), reflected.z(), 1e-5);
            }
            var m = mirror.reflection();
            float det = m.get(0, 0) * (m.get(1, 1) * m.get(2, 2) - m.get(1, 2) * m.get(2, 1))
                    - m.get(0, 1) * (m.get(1, 0) * m.get(2, 2) - m.get(1, 2) * m.get(2, 0))
                    + m.get(0, 2) * (m.get(1, 0) * m.get(2, 1) - m.get(1, 1) * m.get(2, 0));
            assertEquals(-1, det, 1e-5);
            assertNotSame(source, mirror.camera());
            assertEquals(source.clipDepthRange(), mirror.camera().clipDepthRange());
            assertTrue(mirror.camera().fieldOfView() > source.fieldOfView());
            source.combined().copyValues(recorded, 0);
            assertArrayEquals(original, recorded);
        }
        assertEquals(-5, lake.eye().y());
        assertEquals(1, floor.eye().y());
        assertEquals(3, wall.eye().x(), 1e-5);
        assertEquals(-2, wall.eye().z(), 1e-5);
        assertTrue(floor.clipDistance(3, 4, 2) > 0);
        floor.update(source.position(6, 2, 1), 1);
        assertTrue(floor.clipDistance(3, 4, 2) < 0);
        assertTrue(floor.clipDistance(3, 1, 2) > 0);
        assertThrows(IllegalArgumentException.class, () -> new PlanarReflection3D(0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> CaptureHistory3D.guarded(source, source, 10, 10, 1));
    }

    @Test
    void timedReuseRespectsBothClocksAndNeverOverridesInvalidation() {
        var view = camera();
        var history = new CaptureHistory3D();
        var origin = TextureOrigin.TOP_LEFT;
        history.publish(view, view, 800, 600, origin, 1);
        assertFalse(history.withinLifetime(10, 1, .125, 3, .5));
        history.publish(view, view, 800, 600, origin, 1, 10, 1);
        assertTrue(history.withinLifetime(11, 1.25, .125, 3, .5));
        assertTrue(history.withinLifetime(30, 1.0625, .125, 3, .5));
        assertTrue(history.withinLifetime(30, 1, .125, 3, .5));
        assertFalse(history.withinLifetime(11, 1.5, .125, 3, .5));
        assertFalse(history.withinLifetime(13, 1.125, .125, 3, .5));
        assertFalse(history.withinLifetime(11, 1.125, .125, 0, .5));
        assertFalse(history.withinLifetime(9, 1.01, .125, 3, .5));
        assertFalse(history.withinLifetime(10, .9, .125, 3, .5));
        assertFalse(history.withinLifetime(10, Double.NaN, .125, 3, .5));
        assertFalse(history.withinLifetime(10, 1, Double.NaN, 3, .5));
        assertThrows(IllegalArgumentException.class, () -> history.publish(view, view, 800, 600, origin, 1, -1, 0));
        history.invalidate();
        assertFalse(history.withinLifetime(10, 1, .125, 3, .5));
        history.publish(view, view, 800, 600, origin, 1, 10, 1);
        history.publish(view, view, 800, 600, origin, 1);
        assertFalse(history.withinLifetime(10, 1, .125, 3, .5));
    }

    @Test
    void reuseRequiresCoverageUnchangedProjectionAndPublishedRevision() {
        var source = camera();
        var capture = new Camera();
        var history = new CaptureHistory3D();
        var top = TextureOrigin.TOP_LEFT;
        var bottom = TextureOrigin.BOTTOM_LEFT;
        CaptureHistory3D.guarded(source, capture, 1600, 900, .75);
        assertFalse(history.coversViewport(source, 0));
        history.publish(source, capture, 1600, 900, top, 31);
        assertTrue(history.matches(source, 1600, 900, top, 31));
        assertTrue(history.coversViewport(source, 4));
        assertFalse(history.matches(source, 1600, 900, bottom, 31));
        assertFalse(history.matches(source, 800, 450, top, 31));
        assertFalse(history.matches(source, 1600, 900, top, 32));
        assertFalse(history.matches(source.nearFar(.2f, 3000), 1600, 900, top, 31));
        assertTrue(history.matchesRays(source, 1600, 900, top, 31));
        source = camera().position(6.1f, 5, 1);
        assertTrue(history.withinMotion(source, .2, Math.toRadians(1)));
        assertFalse(history.withinMotion(source, .05, Math.toRadians(1)));
        source.up(1, 0, 0);
        assertFalse(history.withinMotion(source, .2, Math.toRadians(1)));
        assertFalse(history.coversViewport(source, 4));
        assertFalse(history.coversViewport(source.direction(0, 0, 1), 0));
        history.invalidate();
        assertFalse(history.matches(camera(), 1600, 900, top, 31));
        assertFalse(history.withinMotion(camera(), 1000, Math.PI));
        assertThrows(IllegalStateException.class, () -> history.copyProjection(new float[16], 0));
        history.publish(camera(), capture, 1600, 900, bottom, 32);
        assertTrue(history.matches(camera(), 1600, 900, bottom, 32));
        assertFalse(history.matches(camera().fieldOfView(60), 1600, 900, bottom, 32));
    }

    @Test
    void zeroTravelKeepsTheComputedEyeButRejectsOneFloatStep() {
        var source = camera();
        float x = source.position().x() * .55f;
        source.position(x, 2.91f, 16.75f).update();
        var history = new CaptureHistory3D();
        history.publish(source, source, 800, 450, TextureOrigin.TOP_LEFT, 1);
        assertEquals(x, history.eyeX());
        assertTrue(history.withinMotion(source, 0, 0));
        source.position(Math.nextUp(x), 2.91f, 16.75f).update();
        assertFalse(history.withinMotion(source, 0, 0));
    }

    @Test
    void independentRayChartsRejectStaleTargetsAndKeepExactStationaryPoses() {
        var source = camera().position(-8931.514f, 1241.224f, 70123.1f);
        var capture = CaptureHistory3D.guarded(source, new Camera(), 1600, 900, 1 / 1.16);
        var sky = new CaptureHistory3D();
        var reflection = new CaptureHistory3D();
        var origin = TextureOrigin.BOTTOM_LEFT;
        sky.publish(source, capture, 640, 360, origin, 7);
        reflection.publish(source, capture, 320, 180, origin, 8);
        assertTrue(sky.withinMotion(source, 0, 0));
        assertEquals(source.position().z(), sky.eyeZ());
        assertTrue(sky.coversViewport(source, 7.4, 4.6));
        assertFalse(sky.coversViewport(source, 7.4, 40));
        assertTrue(sky.matchesTarget(640, 360, origin, 7));
        assertFalse(sky.matchesTarget(640, 360, origin, 8));
        assertFalse(sky.matchesTarget(640, 360, TextureOrigin.TOP_LEFT, 7));
        source.fieldOfView(54);
        assertFalse(sky.matchesRays(source, 640, 360, origin, 7));
        assertTrue(sky.coversViewport(source, 7.4, 4.6));
        sky.invalidate(); // a capture that aborted before publication
        assertFalse(sky.matchesTarget(640, 360, origin, 7));
        assertTrue(reflection.matchesTarget(320, 180, origin, 8));
        assertTrue(reflection.coversViewport(source, 4.2, 2.8));
        source.direction(-.19001f, -.4f, -1);
        assertFalse(reflection.withinMotion(source, 0, 0));
        assertTrue(reflection.withinMotion(source, 0, .0001));
        source.direction(0, 1, 0).up(0, 0, 1);
        assertFalse(reflection.coversViewport(source, 0));
        CaptureHistory3D.guarded(source, capture, 1600, 900, 1 / 1.16);
        sky.publish(source, capture, 640, 360, origin, 9);
        assertTrue(sky.coversViewport(source, 7.4, 4.6));
        assertFalse(reflection.coversViewport(source, 4.2, 2.8));
    }

}
