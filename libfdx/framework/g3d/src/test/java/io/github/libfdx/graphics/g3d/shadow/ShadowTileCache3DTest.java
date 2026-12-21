package io.github.libfdx.graphics.g3d.shadow;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ShadowTileCache3DTest {
    @Test
    void independentTilesSnapAndOnlyReseedAfterSuccessfulStaticPublication() {
        var near = new ShadowTileCache3D(4);
        var far = new ShadowTileCache3D(16);
        assertThrows(IllegalStateException.class, near::publishStatic);
        assertTrue(near.follow(-6, 11, 6));
        assertEquals(-4, near.centerX());
        assertEquals(12, near.centerY());
        assertTrue(far.follow(-6, 11, 24));
        near.publishStatic();
        far.publishStatic();
        assertTrue(near.needsMerge(0, .25));
        near.publishMerged(0);
        assertFalse(near.follow(2, 6, 6));
        assertFalse(near.needsMerge(.125, .25));
        assertTrue(near.needsMerge(.25, .25));
        assertTrue(near.needsMerge(-1, .25));
        near.invalidateMerged(); // actor teleported or a new moving layer was allocated
        assertTrue(near.staticReady());
        assertTrue(near.needsMerge(.125, .25));
        near.publishMerged(.125);
        near.invalidate(); // moving light
        assertFalse(near.staticReady());
        assertThrows(IllegalStateException.class, () -> near.publishMerged(.125));
        assertFalse(near.follow(2, 6, 6));
        near.publishStatic();
        assertTrue(near.needsMerge(.125, .25));
        assertTrue(near.follow(2.1f, 6, 6));
        assertFalse(near.staticReady());
        assertFalse(far.follow(2.1f, 6, 24));
        assertTrue(far.staticReady());
        far.reset();
        assertTrue(far.follow(2.1f, 6, 24));
        assertFalse(far.staticReady());
    }

    @Test
    void invalidInputsLeaveTheLastSuccessfulTileIntact() {
        var cache = new ShadowTileCache3D(.5f);
        cache.follow(2, 6, .25f);
        cache.publishStatic();
        cache.publishMerged(12);
        assertThrows(IllegalArgumentException.class, () -> cache.follow(9, 10, .2f));
        assertThrows(IllegalArgumentException.class, () -> cache.publishMerged(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> cache.needsMerge(13, -1));
        assertEquals(2, cache.centerX());
        assertFalse(cache.needsMerge(12, .1));
        assertTrue(cache.needsMerge(12, 0));
    }

}
