package io.github.libfdx.graphics.water;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class RippleGridTest {
    private static final RippleGrid.Bed POND = (x, z) -> x >= 3 ? 1 : -2;
    private static final float STEP = 1f / 60;

    private static RippleGrid grid() {
        return new RippleGrid(new RippleGrid.Settings(48, .25f, STEP, 3, .98f, .96f, 6, .32f));
    }

    @Test
    void waterDropAndFoamStayFixedThroughGridShifts() {
        var field = grid();
        field.center(-.5f, -.5f, 1, POND, 0);
        field.impulse(0, 0, .56, .05);
        field.aerate(0, 0, .64, .5);
        field.advance(STEP * 1.5f, null);
        float height = field.height(.04, .08);
        assertTrue(height > .02);
        int foam = foamAtCenter(field);
        assertTrue(foam > 100);
        field.center(1, 1.5f, 1, POND, 0);
        assertEquals(height, field.height(.04, .08));
        assertEquals(foam, foamAtCenter(field));
        for (int i = 0; i < 100; i++) field.advance(STEP, null);
        assertTrue(foamAtCenter(field) < foam);
        assertEquals(0, field.height(3.25, 0));
        field.center(-300, 0, 1, POND, 0);
        field.center(0, 0, 1, POND, 0);
        assertEquals(0, field.height(0, 0));
        assertEquals(0, foamAtCenter(field));
    }

    private static int foamAtCenter(RippleGrid grid) {
        int index = (-grid.firstRow() * 3 + 2) * 48 - grid.firstColumn();
        return grid.pack().get(4 * index) & 255;
    }

    @Test
    void dryCellsBecomeWetOnRebuildAndOnlyCompletedStepsApplyForcing() {
        var field = grid();
        field.center(3, 0, 1, POND, 0);
        field.impulse(4, 0, .5, .2);
        field.advance(STEP, null);
        assertEquals(0, field.height(4, 0));
        field.reset();
        assertFalse(field.active());
        field.center(3, 0, 1, POND, 2);
        int[] steps = {0};
        field.advance(STEP * 2.5f, (grid, fraction) -> {
            assertEquals(++steps[0] / 2.5, fraction, 1e-6);
            grid.impulse(4, 0, .5, .1);
        });
        assertEquals(2, steps[0]);
        assertTrue(field.height(4, 0) > 0);
        assertThrows(IllegalArgumentException.class,
                () -> new RippleGrid.Settings(24, .1f, .1f, 2, .9f, .9f, 4, .3f));
    }

    @Test
    void packingClipsExtremeValuesWithoutWrappingAndRejectsInvalidInputs() {
        var field = grid();
        field.center(0, 0, 1, POND, 0);
        field.impulse(0, 0, .1, 1e8);
        field.impulse(-.25, 0, .1, -1e8);
        int offset = 4 * ((-field.firstRow() * 3 + 1) * 48 - field.firstColumn());
        var packed = field.pack();
        assertEquals(65535, packed.getShort(offset) & 65535);
        assertEquals(0, packed.getShort(offset - 4));
        assertEquals(255, packed.get(offset + 2) & 255);
        assertThrows(IllegalArgumentException.class, () -> field.impulse(0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> field.aerate(0, 0, 1, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> field.aerate(0, 0, 1, 2));
        field.reset();
        assertThrows(IllegalStateException.class, field::pack);
    }

}
