package io.github.libfdx.math.spatial;

import java.util.Arrays;

/**
 * Conservative broad phase for sparse integer grids. Mark cells containing objects, then skip
 * empty runs before querying the actual spatial index. Coordinates wrap independently at the
 * configured width and height. A candidate may therefore belong to another period, but a
 * marked cell is never skipped. A region smaller than one period on both axes has no aliases
 * if all marks and queries lie in that region.
 *
 * <p>Caller-owned, single-threaded, one bit per cell and no allocations after construction.
 * Rebuild after removals if stale candidates matter. Clearing individual bits would be unsafe
 * when several objects or coordinates share a bit.</p>
 */
public final class GridOccupancy2D {
    private final int[] bits;
    private final int wordMask, rowMask;

    /** Width and height are powers of two. Width must be at least 32 cells. */
    public GridOccupancy2D(int width, int height) {
        if (width < 32 || height < 1 || Integer.bitCount(width) != 1 || Integer.bitCount(height) != 1
                || (long) (width >>> 5) * height > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid occupancy grid dimensions");
        }
        wordMask = (width >>> 5) - 1;
        rowMask = height - 1;
        bits = new int[(wordMask + 1) * height];
    }

    /** Mark one cell, including negative coordinates. Repeated marks have no effect. */
    public void mark(int x, int y) {
        int row = (y & rowMask) * (wordMask + 1);
        bits[row + ((x >> 5) & wordMask)] |= 1 << (x & 31);
    }

    /**
     * First possible occupied X in [fromX, endX) on row y, or endX if none.
     * For each result below endX, test the actual objects and resume at result + 1.
     */
    public int nextCandidateX(int fromX, int endX, int y) {
        if (fromX >= endX) return endX;
        int row = (y & rowMask) * (wordMask + 1);
        int first = fromX >> 5;
        // At most one full period plus the masked prefix of the first word.
        int last = Math.min((endX - 1) >> 5, first + wordMask + 1);
        int mask = -1 << (fromX & 31);
        for (int word = first; word <= last; word++) {
            int set = bits[row + (word & wordMask)] & mask;
            if (set != 0) return Math.min(endX, (word << 5) + Integer.numberOfTrailingZeros(set));
            mask = -1;
        }
        return endX;
    }

    /** Forget all marks, retaining storage. */
    public void clear() {
        Arrays.fill(bits, 0);
    }

}
