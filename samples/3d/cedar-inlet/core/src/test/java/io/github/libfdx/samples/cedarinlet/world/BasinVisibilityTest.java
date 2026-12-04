package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.render.Backdrop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import org.junit.jupiter.api.Test;

class BasinVisibilityTest {
    @Test
    void ridgeHidesOnlyObjectsEntirelyBehindItsSilhouette() {
        var basin = new BasinVisibility();
        for (int row = 160; row < 164; row++) {
            for (int col = 168; col < 172; col++) basin.cell(row, col, 170);
        }
        double east = 10 * MountainBasin.SPACING, south = 2 * MountainBasin.SPACING;
        float x = (float) (east * MountainBasin.COS + south * MountainBasin.SIN);
        float z = (float) (-east * MountainBasin.SIN + south * MountainBasin.COS);
        var behind = box(3 * x, 25, 3 * z);
        var index = new GroundBlockIndex(32);
        index.add((int) Math.floor(3 * x / MeadowPatches.METRES), (int) Math.floor(3 * z / MeadowPatches.METRES), behind, 1, 0);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(960, 540)
                .nearFar(.1f, 5000).position(0, 2, 0).direction(x, 0, z).update();
        var frustum = new FrustumCuller3D();
        frustum.update(camera);
        assertEquals(2, index.select(frustum, 0, 2, 0, 5000));
        basin.update(0, 2, 0);
        assertTrue(basin.hidden(behind, false));
        assertFalse(basin.hidden(behind, true));
        assertTrue(index.hidden(basin, behind, 0, false));
        assertFalse(index.hidden(basin, behind, 0, true));
        assertTrue(index.hidden(basin, behind, 0, false));
        assertTrue(basin.hidden(box(3 * x, 80, 3 * z), true));
        assertFalse(basin.hidden(box(3 * x, 800, 3 * z), true));
        assertFalse(basin.hidden(box(x / 2, 25, z / 2), false));
        assertFalse(basin.hidden(box(3 * x, 800, 3 * z), false));
        basin.update(3 * x, 2, 3 * z);
        assertFalse(basin.hidden(behind, false));
        assertFalse(index.hidden(basin, behind, 0, false));
    }

    @Test
    void liveCanopyFollowsFieldOfViewAndIncludesStandsCrossingTheBoundary() {
        float radius = Backdrop.liveCanopyRadius(800, 900);
        assertEquals(radius, Backdrop.liveCanopyRadius(1600, 1800), .001f);
        assertTrue(Backdrop.liveCanopyRadius(1600, 900) > radius);
        assertFalse(Backdrop.distant(box(140, 12, 0), 0, 0, radius));
        assertTrue(Backdrop.distant(box(1200, 12, 0), 0, 0, radius));
        assertFalse(Backdrop.distant(box(radius + 1, 10, 0), 0, 0, radius));
        assertTrue(Backdrop.distant(box(radius + 3, 10, 0), 0, 0, radius));
    }

    private static BoundingBox box(float x, float y, float z) {
        return BoundingBox.of(Vector3.of(x - 2, y - 2, z - 2), Vector3.of(x + 2, y + 2, z + 2));
    }

}
