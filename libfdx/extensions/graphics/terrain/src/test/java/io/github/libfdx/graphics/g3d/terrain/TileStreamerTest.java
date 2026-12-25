package io.github.libfdx.graphics.g3d.terrain;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TileStreamerTest {
    private static final class Rocks implements TileStreamer.Builder<Integer> {
        final ArrayList<Integer> slots = new ArrayList<>();
        final long[] values = new long[9];
        int cancelled;
        long scratch;
        boolean failOnce;

        @Override
        public boolean step(Integer seed, int x, int z, int step) {
            if (step == 0) scratch = seed + x * 71L + z;
            scratch = scratch * 31 + step;
            return step == 3;
        }

        @Override
        public void publish(Integer seed, int slot, int x, int z) {
            if (failOnce) {
                failOnce = false;
                throw new IllegalStateException("upload interrupted");
            }
            assertEquals(Math.floorMod(z, 3) * 3 + Math.floorMod(x, 3), slot);
            values[slot] = scratch;
            slots.add(slot);
        }

        @Override
        public void cancel(int x, int z) {
            cancelled++;
        }

    }

    @Test
    void stableNearestFirstOrderAndOnlyDirtySlotsRebuilt() {
        var rocks = new Rocks();
        var queue = new TileStreamer<>(3, rocks);
        assertFalse(queue.settled());
        assertTrue(queue.update(18, 0, 0, Long.MAX_VALUE));
        assertEquals(java.util.List.of(0, 6, 2, 1, 3, 8, 7, 5, 4), rocks.slots);
        assertTrue(queue.settled());
        assertFalse(queue.update(18, 0, 0, Long.MAX_VALUE));
        queue.invalidate(0, 0);
        assertFalse(queue.settled());
        queue.update(32, 0, 0, Long.MAX_VALUE);
        assertEquals(10, rocks.slots.size());
        queue.update(32, -1, 0, Long.MAX_VALUE);
        assertEquals(13, rocks.slots.size());
        queue.invalidate();
        queue.update(32, -1, 0, Long.MAX_VALUE);
        assertEquals(22, rocks.slots.size());
        assertThrows(IllegalArgumentException.class, () -> new TileStreamer<>(2, rocks));
        assertThrows(IllegalArgumentException.class, () -> queue.update(1, Integer.MAX_VALUE, 0, 0));
    }

    @Test
    void splitWorkAndTeleportAgreeWithCleanBuildAfterFailedPublish() {
        var rocks = new Rocks();
        var queue = new TileStreamer<>(3, rocks);
        for (int i = 0; i < 3; i++) assertFalse(queue.update(7, 0, 0, System.nanoTime()));
        assertTrue(rocks.slots.isEmpty());
        assertTrue(queue.update(7, 0, 1, System.nanoTime()));
        assertEquals(0, rocks.cancelled);
        assertFalse(queue.update(7, 0, 1, System.nanoTime()));
        rocks.failOnce = true;
        assertThrows(IllegalStateException.class, () -> queue.update(7, -600, 923, Long.MAX_VALUE));
        assertEquals(2, rocks.cancelled);
        assertEquals(1, rocks.slots.size());
        int steps = 0;
        while (!queue.settled()) {
            queue.update(7, -600, 923, System.nanoTime());
            assertTrue(++steps <= 36);
        }
        assertEquals(36, steps);
        var clean = new Rocks();
        new TileStreamer<>(3, clean).update(7, -600, 923, Long.MAX_VALUE);
        assertArrayEquals(clean.values, rocks.values);
    }

}
