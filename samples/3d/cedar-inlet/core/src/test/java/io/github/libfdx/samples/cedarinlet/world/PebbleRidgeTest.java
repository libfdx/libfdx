package io.github.libfdx.samples.cedarinlet.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PebbleRidgeTest {
    @Test
    void keepsEnclosingTrianglesCrossingEdgesAndTangentPrisms() {
        assertTrue(PebbleRidge.touchesUnitDisk(-4, -3, 4, -3, 0, 4));
        assertTrue(PebbleRidge.touchesUnitDisk(0, 4, 4, -3, -4, -3));
        assertTrue(PebbleRidge.touchesUnitDisk(-2, .2, 2, .2, 2, .6));
        assertTrue(PebbleRidge.touchesUnitDisk(1, 0, 2, 0, 2, 2));
        assertFalse(PebbleRidge.touchesUnitDisk(2, -.2, 2, .2, .99, .99));
        assertFalse(PebbleRidge.touchesUnitDisk(1.02, -.01, 1.02, .1, 1.5, .1));
    }

}
