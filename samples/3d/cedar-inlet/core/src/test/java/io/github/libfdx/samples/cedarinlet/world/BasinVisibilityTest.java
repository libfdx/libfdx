package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.render.Backdrop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        basin.update(0, 2, 0);
        assertTrue(basin.hidden(behind, false));
        assertFalse(basin.hidden(behind, true));
        assertTrue(basin.hidden(box(3 * x, 80, 3 * z), true));
        assertFalse(basin.hidden(box(3 * x, 800, 3 * z), true));
        assertFalse(basin.hidden(box(x / 2, 25, z / 2), false));
        assertFalse(basin.hidden(box(3 * x, 800, 3 * z), false));
        basin.update(3 * x, 2, 3 * z);
        assertFalse(basin.hidden(behind, false));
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
