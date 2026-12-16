package io.github.libfdx.graphics.g3d.terrain;

import java.util.Arrays;
import java.util.Objects;

/**
 * Nearest-first scheduling for an odd square of integer XZ tiles. The client owns one scratch
 * tile and side² published slots. A move preserves overlapping slots and interrupts a partial tile
 * only if it leaves the new square. Invalidate explicitly when source data changes.
 *
 * <p>Single-threaded and non-reentrant. All callbacks run synchronously on the caller's thread.
 * No executor, frame resources or per-step allocations. The context passed to {@link #update}
 * is borrowed for that call only. A deadline limits work between steps, never inside one.</p>
 *
 * @param <C> caller's terrain, asset or other build context
 */
public final class TileStreamer<C> {
    public interface Builder<C> {
        /** Start at step zero, then resume on increasing steps. Return true when ready to publish. */
        boolean step(C context, int x, int z, int step);

        /** Replace the previous contents of slot with a complete tile. Leave them intact on failure. */
        void publish(C context, int slot, int x, int z);

        /** Discard scratch work on a move, invalidation or failed callback. Must not throw. */
        default void cancel(int x, int z) {
        }

    }

    private final Builder<C> builder;
    private final int side, half;
    private final int[] order, tileX, tileZ;
    private final boolean[] valid;
    private int centerX, centerZ, cursor, x, z, slot, step;
    private boolean centered, pending;

    /** Resolve distance ties by row then column. Slot indices are floorMod(z,side)*side + floorMod(x,side). */
    public TileStreamer(int side, Builder<C> builder) {
        if (side < 1 || (side & 1) == 0 || side > 46340) {
            throw new IllegalArgumentException("Expected an odd tile side with side squared in int range");
        }
        this.builder = Objects.requireNonNull(builder);
        this.side = side;
        half = side / 2;
        int count = side * side;
        order = new int[count];
        tileX = new int[count];
        tileZ = new int[count];
        valid = new boolean[count];
        long[] keys = new long[count];
        for (int i = 0; i < count; i++) {
            int dx = i % side - half, dz = i / side - half;
            keys[i] = ((long) (dx * dx + dz * dz) << 32) | i;
        }
        Arrays.sort(keys);
        for (int i = 0; i < count; i++) order[i] = (int) keys[i];
    }

    /** Whether the last requested square has been scanned completely. False before the first update. */
    public boolean settled() {
        return centered && !pending && cursor == order.length;
    }

    /** Forget all slots and cancel a pending tile. The caller decides how to retire published data. */
    public void invalidate() {
        cancel();
        Arrays.fill(valid, false);
        centered = false;
    }

    /** Forget a single tile. Its previous contents may remain visible until the next publication. */
    public void invalidate(int x, int z) {
        int index = index(x, z);
        if (pending && this.x == x && this.z == z) {
            cancel();
            cursor = 0;
        }
        if (valid[index] && tileX[index] == x && tileZ[index] == z) {
            valid[index] = false;
            cursor = 0;
        }
    }

    private void cancel() {
        if (!pending) return;
        pending = false;
        builder.cancel(x, z);
    }

    private int index(int x, int z) {
        return Math.floorMod(z, side) * side + Math.floorMod(x, side);
    }

    /**
     * Center on cell (cx, cz) and try at least one pending step, even with an expired deadline.
     * Use System.nanoTime() plus the budget in nanoseconds or Long.MAX_VALUE for unlimited work.
     * Returns true if any tiles were published. Exceptions discard the partial tile and propagate.
     */
    public boolean update(C context, int cx, int cz, long deadline) {
        if (!centered || cx != centerX || cz != centerZ) {
            if (cx < Integer.MIN_VALUE + half || cx > Integer.MAX_VALUE - half
                    || cz < Integer.MIN_VALUE + half || cz > Integer.MAX_VALUE - half) {
                throw new IllegalArgumentException("Tile square would overflow");
            }
            centered = true;
            centerX = cx;
            centerZ = cz;
            cursor = 0;
            if (pending && (Math.abs((long) cx - x) > half || Math.abs((long) cz - z) > half)) cancel();
        }
        boolean published = false;
        do {
            if (!pending && !next()) break;
            try {
                if (builder.step(context, x, z, step++)) {
                    builder.publish(context, slot, x, z);
                    tileX[slot] = x;
                    tileZ[slot] = z;
                    valid[slot] = true;
                    pending = false;
                    published = true;
                }
            } catch (RuntimeException | Error e) {
                cancel();
                cursor = 0;
                throw e;
            }
        } while (deadline == Long.MAX_VALUE || System.nanoTime() - deadline < 0);
        return published;
    }

    private boolean next() {
        while (cursor < order.length) {
            int offset = order[cursor++];
            x = centerX + (offset % side - half);
            z = centerZ + (offset / side - half);
            slot = index(x, z);
            if (valid[slot] && tileX[slot] == x && tileZ[slot] == z) continue;
            step = 0;
            pending = true;
            return true;
        }
        return false;
    }

}
