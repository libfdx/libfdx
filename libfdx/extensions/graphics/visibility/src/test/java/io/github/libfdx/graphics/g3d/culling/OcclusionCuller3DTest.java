package io.github.libfdx.graphics.g3d.culling;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.BoundingBox;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class OcclusionCuller3DTest {
    private static Camera camera() {
        return new Camera().projection(CameraProjection.PERSPECTIVE).position(0, 0, 0)
                .direction(0, 0, -1).viewport(1600, 1000).fieldOfView(60).nearFar(.1f, 200).update();
    }

    private static void wall(OcclusionCuller3D occlusion, float left, float right) {
        panel(occlusion, left, right, -3, 3, -2);
    }

    private static void panel(OcclusionCuller3D c, float l, float r, float bottom, float top, float z) {
        assertTrue(c.addQuad(Vector3.of(l,bottom,z), Vector3.of(r,bottom,z),
                Vector3.of(r,top,z), Vector3.of(l,top,z), 40));
    }

    @Test
    void overlappingDepthsHideTheWholeBoundOnlyBehindBothPanels() {
        var c = new OcclusionCuller3D(3);
        wall(c, -3, .3f);
        panel(c, -.5f, 5, -3, 3, -4);
        var eye = camera();
        c.update(eye, 0, 1);
        assertTrue(c.coversView());
        assertTrue(c.hidden(0, 0, -9, 2, c.mask()));
        assertFalse(c.hidden(0, 0, -9, 2, 1));
        assertFalse(c.hidden(0, 0, -9, 2, 2));
        assertFalse(c.hidden(0, 0, -4, 1.5, c.mask()));
        var parent = BoundingBox.of(Vector3.of(-4,-4,-11), Vector3.of(4,4,-1));
        int candidates = c.intersectingOccluders(parent, c.mask());
        assertEquals(c.mask(), candidates);
        assertEquals(-1, c.intersectingOccluders(
                BoundingBox.of(Vector3.of(-2,-1,-9), Vector3.of(2,1,-8)), candidates));
        c.update(eye, 0, 1.5);
        assertFalse(c.coversView());
        c.update(eye, .7, 1);
        assertFalse(c.coversView());
        assertFalse(c.hidden(0, 0, -15, 2, c.mask()));
        c.disable();
        assertFalse(c.coversView());
    }

    @Test
    void threePanelsCloseOnlyTheOverlappingPortions() {
        var c = new OcclusionCuller3D(3);
        wall(c, -4, -.3f);
        wall(c, -.5f, .5f);
        wall(c, .3f, 4);
        c.update(camera(), 0, 1);
        assertTrue(c.coversView());
        assertTrue(c.hidden(0, 0, -10, 3, c.mask()));
        assertFalse(c.hidden(0, 0, -10, 3, c.mask() & (c.mask()-1)));
    }

    @Test
    void offsetSlitSurvivesEvenWithCornersAndCentreBlocked() {
        var c = new OcclusionCuller3D(4);
        wall(c, -4, .2f);
        wall(c, .201f, 4);
        panel(c, -2, 2, .4f, 3, -2);
        panel(c, -2, 2, -3, .395f, -2);
        c.update(camera(), 0, 1);
        assertFalse(c.coversView());
        assertFalse(c.hidden(0, 0, -8, 2, c.mask()));
        assertTrue(c.hidden(0, 0, -8, 0, c.mask()));
        assertFalse(c.hidden(.802, 1.59, -8, 0, c.mask()));
    }

    @Test
    void movingEyesSeeOnlySolidHitsForCombinedRejections() {
        var c = new OcclusionCuller3D(3);
        float[][] surfaces = {{-4, -.2f, -2}, {-1, .8f, -4}, {.1f, 4, -3}};
        for (var surface : surfaces) panel(c, surface[0], surface[1], -3, 3, surface[2]);
        c.update(camera(), .12);
        var random = new Random(21999);
        int combined = 0;
        for (int sample = 0; sample < 1500; sample++) {
            double x = random.nextDouble()*12-6, y = random.nextDouble()*14-7;
            double z = -random.nextDouble()*16, r = random.nextDouble()*2+.2;
            if (!c.hidden(x,y,z,r,c.mask()) || c.hidden(x,y,z,r,1)
                    || c.hidden(x,y,z,r,2) || c.hidden(x,y,z,r,4)) continue;
            combined++;
            for (int k = 0; k < 8; k++) {
                double ox = (k&1) == 0 ? -.069 : .069;
                double oy = (k&2) == 0 ? -.069 : .069;
                double oz = (k&4) == 0 ? -.069 : .069;
                for (int i = -2; i <= 2; i++) for (int j = -1; j <= 1; j++) for (int l = -1; l <= 1; l++) {
                    boolean hit = false;
                    for (var surface : surfaces) {
                        double t = (surface[2]-oz)/(z+l*r-oz);
                        double u = ox + (x+i*r*.5-ox)*t, v = oy + (y+j*r-oy)*t;
                        if (t > 0 && t < 1 && u > surface[0] && u < surface[1] && Math.abs(v) < 3) hit = true;
                    }
                    assertTrue(hit);
                }
            }
        }
        assertTrue(combined > 50);
    }

    @Test
    void openingsEdgesAndTheBlockerItselfStayVisible() {
        var c = new OcclusionCuller3D(4);
        wall(c, -4, -.5f);
        wall(c, .5f, 4);
        c.update(camera(), 0, 1);
        assertFalse(c.coversView());
        assertTrue(c.hidden(4, 0, -8, .25, c.mask()));
        assertTrue(c.hidden(-4, 0, -8, .25, c.mask()));
        assertFalse(c.hidden(0, 0, -8, .25, c.mask()));
        assertFalse(c.hidden(2, 0, -8, 0, c.mask()));
        assertFalse(c.hidden(2, 0, -2, .5, c.mask()));
        assertFalse(c.hidden(1, 0, -1, .1, c.mask()));
        assertFalse(c.hidden(Double.NaN, 0, -8, 0, c.mask()));
        assertEquals(c.mask(), c.intersectingOccluders(null, c.mask()));
        c.disable();
        assertEquals(0, c.mask());
    }

    @Test
    void fullCoverageRequiresAllGuardedRaysAndAValidEye() {
        var c = new OcclusionCuller3D(1);
        wall(c, -2, 2);
        var eye = camera();
        c.update(eye, 0, 1);
        assertTrue(c.coversView());
        assertTrue(c.hidden(20, 0, -8, 0, c.mask()));
        c.update(eye, 0, 1.25);
        assertFalse(c.coversView());
        assertFalse(c.hidden(20, 0, -8, 0, c.mask()));
        c.update(eye, .4, 1);
        assertFalse(c.coversView());
        c.update(eye.position(0, 0, -1.99f).update(), 0);
        assertEquals(0, c.mask());
        c.update(eye.position(0, 0, -6).direction(0, 0, 1).update(), 0);
        assertTrue(c.hidden(0, 0, 3, .1, c.mask()));
        c.update(eye.position(0, 0, -80).update(), 0);
        assertEquals(0, c.mask());
        c.update(camera().projection(CameraProjection.ORTHOGRAPHIC).update(), 0);
        assertEquals(0, c.mask());
    }

    @Test
    void uncertainGeometryCannotBecomeAnOccluder() {
        var c = new OcclusionCuller3D(2);
        var a = Vector3.of(-1, -1, -2);
        var b = Vector3.of(1, -1, -2);
        var d = Vector3.of(-1, 1, -2);
        assertFalse(c.addQuad(a, b, d, a, 30));
        assertFalse(c.addQuad(a, b, Vector3.of(1, 1, -3), d, 30));
        assertFalse(c.addQuad(b, a, Vector3.of(1, 1, -2), d, 30));
        assertFalse(c.addQuad(a, b, Vector3.of(Float.NaN, 1, -2), d, 30));
        c.update(camera(), 0);
        assertEquals(0, c.mask());
    }

    @Test
    void allCornersOfRejectedBoxesCrossTheSolidForEveryAllowedEye() {
        var c = new OcclusionCuller3D(1);
        wall(c, -2, 2);
        c.update(camera(), .25);
        var random = new Random(7084);
        int rejected = 0;
        for (int i = 0; i < 4000; i++) {
            float x = random.nextFloat()*40-20, y = random.nextFloat()*40-20, z = -random.nextFloat()*20;
            var box = BoundingBox.of(Vector3.of(x-1, y-1, z-1), Vector3.of(x+1, y+1, z+1));
            if (c.intersectingOccluders(box, c.mask()) >= 0) continue;
            rejected++;
            for (int j = 0; j < 64; j++) {
                double ex = (j&8)==0 ? -.144 : .144, ey = (j&16)==0 ? -.144 : .144, ez = (j&32)==0 ? -.144 : .144;
                double t = (-2-ez)/(z+((j&4)==0 ? -1 : 1)-ez);
                assertTrue(t > 0 && t < 1);
                assertTrue(Math.abs(ex + (x+((j&1)==0 ? -1 : 1)-ex)*t) < 2);
                assertTrue(Math.abs(ey + (y+((j&2)==0 ? -1 : 1)-ey)*t) < 3);
            }
        }
        assertTrue(rejected > 200);
    }

}
