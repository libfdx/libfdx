package io.github.libfdx.math.spatial;

import io.github.libfdx.math.Vector3;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class BoundingBoxTest {
    @Test
    void distanceUsesTheClosestFaceEdgeOrCornerAndTracksChanges() {
        var bounds = BoundingBox.of(Vector3.of(-2, 1, -3), Vector3.of(4, 5, 6));
        assertEquals(0, bounds.distanceSquared(1, 3, 5));
        assertEquals(0, bounds.distanceSquared(-2, 5, -3));
        assertEquals(16, bounds.distanceSquared(0, -3, 0));
        assertEquals(25, bounds.distanceSquared(-5, 9, 0));
        assertEquals(29, bounds.distanceSquared(-5, 9, 8));
        bounds.max().set(4, 5, 8);
        assertEquals(25, bounds.distanceSquared(-5, 9, 8));
        bounds.min().set(5, 0, 0);
        assertTrue(Double.isNaN(bounds.distanceSquared(2, 2, 2)));
    }

}
