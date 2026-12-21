package io.github.libfdx.math.spatial;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class GridOccupancy2DTest {
    @Test
    void wordBoundariesWrapAndClearWithoutLosingNegativeCoordinates() {
        var cells = new GridOccupancy2D(64, 8);
        for (int x : new int[] {-64, -33, -32, -1}) cells.mark(x, -1);
        assertEquals(-64, cells.nextCandidateX(-64, 0, -1));
        assertEquals(-33, cells.nextCandidateX(-63, 0, -1));
        assertEquals(-32, cells.nextCandidateX(-32, 0, -1));
        assertEquals(-1, cells.nextCandidateX(-31, 0, -1));
        assertEquals(0, cells.nextCandidateX(-64, 0, 0));
        assertEquals(31, cells.nextCandidateX(1, 40, 7));
        assertEquals(12, cells.nextCandidateX(1, 12, -1));
        cells.clear();
        assertEquals(Integer.MAX_VALUE, cells.nextCandidateX(Integer.MIN_VALUE, Integer.MAX_VALUE, -1));
    }

    @Test
    void randomizedQueriesMatchWrappedDenseGrid() {
        var random = new Random(31294);
        for (int width : new int[]{32, 64, 256}) {
            var cells = new GridOccupancy2D(width, 16);
            var expected = new boolean[16][width];
            for (int i = 0; i < 100; i++) {
                int x = random.nextInt(), y = random.nextInt();
                cells.mark(x, y);
                expected[y & 15][x & (width - 1)] = true;
            }
            for (int i = 0; i < 5000; i++) {
                int start = random.nextInt(-5000, 5000), end = start + random.nextInt(1000);
                int y = random.nextInt();
                int x = start;
                while (x < end && !expected[y & 15][x & (width - 1)]) x++;
                assertEquals(x, cells.nextCandidateX(start, end, y));
            }
        }
    }

    @Test
    void extremeCoordinatesAndInvalidDimensions() {
        assertThrows(IllegalArgumentException.class, () -> new GridOccupancy2D(16, 4));
        assertThrows(IllegalArgumentException.class, () -> new GridOccupancy2D(96, 16));
        assertThrows(IllegalArgumentException.class, () -> new GridOccupancy2D(64, 0));
        assertThrows(IllegalArgumentException.class, () -> new GridOccupancy2D(64, 3));
        assertThrows(IllegalArgumentException.class, () -> new GridOccupancy2D(1 << 24, 4096));
        var cells = new GridOccupancy2D(64, 1);
        cells.mark(-2, 0);
        assertEquals(Integer.MAX_VALUE - 1, cells.nextCandidateX(Integer.MAX_VALUE - 32, Integer.MAX_VALUE, 0));
        assertEquals(Integer.MIN_VALUE + 62, cells.nextCandidateX(Integer.MIN_VALUE, Integer.MAX_VALUE, 0));
        assertEquals(1, cells.nextCandidateX(2, 1, 0));
    }

}
