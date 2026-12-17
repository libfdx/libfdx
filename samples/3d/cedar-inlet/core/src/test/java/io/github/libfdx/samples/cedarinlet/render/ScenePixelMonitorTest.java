package io.github.libfdx.samples.cedarinlet.render;

import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

import static io.github.libfdx.samples.cedarinlet.render.ScenePixelMonitor.*;
import static org.junit.jupiter.api.Assertions.*;

class ScenePixelMonitorTest {
    private final ScenePixelMonitor monitor = new ScenePixelMonitor();
    private final ByteBuffer counts = ByteBuffer.allocate(4 + ROWS * COLUMNS * 8).position(4);

    ScenePixelMonitorTest() {
        for (int i = counts.position(); i < counts.limit(); i += 4) {
            counts.put(i, (byte) 128);
            counts.put(i + 3, (byte) 255);
        }
    }

    private int tile(boolean output, int x, int y) {
        return counts.position() + 4 * (((ROWS - 1 - y) * 2 + (output ? 1 : 0)) * COLUMNS + x);
    }

    private void fill(boolean output, int channel, int tiles, int value) {
        for (int i = 0; i < tiles; i++)
            counts.put(tile(output, i % COLUMNS, i / COLUMNS) + channel, (byte) value);
    }

    @Test
    void reportsOnlyPersistentDaylightBlackAndRearmsAfterRecovery() {
        fill(false, 1, 12, 16);
        assertNull(monitor.check(counts, true));
        assertNull(monitor.check(counts, true));
        fill(false, 1, 20, 16);
        assertNull(monitor.check(counts, true));
        monitor.reset();
        assertNull(monitor.check(counts, true));
        var finding = monitor.check(counts, true);
        assertEquals(new Finding(Kind.BLACK, false, 320, 0), finding);
        assertTrue(finding.describe(2560, 1600).contains("20,20 from top left"));
        assertNull(monitor.check(counts, true));
        fill(false, 1, 20, 0);
        assertNull(monitor.check(counts, true));
        fill(false, 1, 20, 16);
        assertNull(monitor.check(counts, true));
        assertEquals(finding, monitor.check(counts, true));
        assertEquals(4, counts.position());
    }

    @Test
    void distinguishesOutputFromRawAndIgnoresOrdinaryNightDarkness() {
        fill(true, 1, 1000, 16);
        assertNull(monitor.check(counts, false));
        assertNull(monitor.check(counts, false));
        assertNull(monitor.check(counts, true));
        assertEquals(new Finding(Kind.BLACK, true, 16000, 0), monitor.check(counts, true));
        fill(false, 2, 20, 16);
        assertNull(monitor.check(counts, true));
        assertEquals(new Finding(Kind.CLEAR, false, 320, 0), monitor.check(counts, true));
        fill(true, 1, COLUMNS * ROWS, 16);
        assertNull(monitor.check(counts, false));
        assertEquals(SAMPLES, monitor.check(counts, false).count());
    }

    @Test
    void reportsInvalidImmediatelyAndNamesEarliestInvalidStage() {
        fill(false, 1, 20, 16);
        counts.put(tile(true, 63, 39), (byte) 129);
        var finding = monitor.check(counts, true);
        assertEquals(new Finding(Kind.INVALID, true, 1, ROWS * COLUMNS - 1), finding);
        assertTrue(finding.describe(2560, 1600).contains("2540,1580 from top left"));
        counts.put(tile(false, 4, 2), (byte) 130);
        assertEquals(new Finding(Kind.INVALID, false, 2, 2 * COLUMNS + 4), monitor.check(counts, false));
        assertNull(monitor.check(counts, false));
    }

    @Test
    void rejectsMissingAndImpossibleCountsInsteadOfPassingAsClean() {
        counts.put(tile(false, 0, 0), (byte) 0);
        assertThrows(IllegalStateException.class, () -> monitor.check(counts, true));
        counts.put(tile(false, 0, 0), (byte) 136);
        counts.put(tile(false, 0, 0) + 1, (byte) 9);
        assertThrows(IllegalStateException.class, () -> monitor.check(counts, true));
        counts.limit(counts.limit() - 4);
        assertThrows(IllegalStateException.class, () -> monitor.check(counts, true));
    }

}
