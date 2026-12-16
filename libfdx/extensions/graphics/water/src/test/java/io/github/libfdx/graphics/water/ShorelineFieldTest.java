package io.github.libfdx.graphics.water;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ShorelineFieldTest {
    @Test
    void contourMovesWithWaterLevelAndTracksBothSlopes() {
        var field = new ShorelineField(45, 17, .5f, 8, ShorelineField.Border.CLAMP);
        assertThrows(IllegalStateException.class, () -> field.sample(1, 1));
        for (float grade : new float[]{.25f, 2f}) {
            ShorelineField.Bed bed = (x, z) -> (10.25f - x * .5f) * grade;
            for (float level : new float[]{0, .5f, -.25f}) {
                field.rebuild(bed, level);
                double crossing = 10.25 - level / grade;
                assertEquals(0, field.sample(crossing, 4), 1e-6);
                assertEquals(1.7, field.sample(crossing + 1.7, 5), 1e-6);
                assertEquals(-1.7, field.sample(crossing - 1.7, 5), 1e-6);
                assertEquals(1, field.gradientX(20, 5), 1e-6);
                assertEquals(0, field.gradientZ(20, 5), 1e-6);
            }
        }
    }

    @Test
    void edgesIslandsAndRebuildFailure() {
        var field = new ShorelineField(31, 41, 1, 5, ShorelineField.Border.OPEN_WATER);
        field.rebuild((x, z) -> 7.5f - (float) Math.hypot(x - 15, z - 20), 0);
        assertEquals(-5, field.distance(15, 20));
        assertEquals(5, field.distance(0, 0));
        assertTrue(field.gradientZ(15, 27) > .9f);
        assertTrue(field.gradientZ(15, 13) < -.9f);
        assertThrows(IllegalArgumentException.class, () -> field.rebuild((x, z) -> Float.NaN, 0));
        assertThrows(IllegalStateException.class, () -> field.distance(0, 1));
        assertThrows(IllegalStateException.class, () -> field.gradientX(0, 1));
        field.rebuild((x, z) -> -1, 0);
        assertEquals(5, field.distance(15, 20));
        assertThrows(IndexOutOfBoundsException.class, () -> field.gradientZ(31, 0));
    }

}
