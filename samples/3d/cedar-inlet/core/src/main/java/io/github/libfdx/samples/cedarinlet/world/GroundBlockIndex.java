package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.graphics.g3d.InstanceRangeIndex;
import io.github.libfdx.math.BoundingBox;
import java.util.Arrays;

/** Eight-by-eight sectors in the ground catalogue, with separate eye and mirror terrain tests. */
final class GroundBlockIndex {
    private static final int SIDE = 8;
    private final int limit, width;
    private final InstanceRangeIndex index;
    private final InstanceRangeIndex.Selection selection = new InstanceRangeIndex.Selection();
    int[] ranges = selection.ranges();
    private int[] horizon = new int[0];

    GroundBlockIndex(int limit) {
        this.limit = limit;
        width = (2 * limit + SIDE - 1) / SIDE;
        index = new InstanceRangeIndex(width * width);
    }

    void add(int x, int z, BoundingBox bounds, double scale, double padding) {
        int cell = ((z + limit) / SIDE) * width + (x + limit) / SIDE;
        index.add(cell, bounds, scale, padding);
    }

    /** Consume immediately. The following view reuses the range storage. */
    int select(FrustumCuller3D frustum, double x, double y, double z, double reach) {
        if (horizon.length < 2 * index.size()) horizon = Arrays.copyOf(horizon, 2 * index.size());
        index.select(selection, frustum, x, y, z, reach);
        ranges = selection.ranges();
        return 2 * selection.rangeCount();
    }

    boolean hidden(BasinVisibility basin, BoundingBox bounds, int block, boolean reflected) {
        // The terrain horizon depends on the eye position. A camera turn only changes the frustum.
        int revision = basin.revision();
        int slot = block * 2 + (reflected ? 1 : 0);
        int previous = horizon[slot];
        if (Math.abs(previous) != revision) {
            previous = basin.hidden(bounds, reflected) ? -revision : revision;
            horizon[slot] = previous;
        }
        return previous < 0;
    }

}
