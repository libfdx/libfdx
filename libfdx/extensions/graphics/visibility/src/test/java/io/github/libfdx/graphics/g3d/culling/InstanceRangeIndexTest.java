package io.github.libfdx.graphics.g3d.culling;

import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.BoundingBox;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class InstanceRangeIndexTest {
    @Test
    void interleavedGroupsHaveIndependentStableContiguousRanges() {
        var index = new InstanceRangeIndex(3);
        var near = new InstanceRangeIndex.Selection();
        var far = new InstanceRangeIndex.Selection();
        var first = box(0, 0, 0);
        index.add(0, first, 1, 0);
        index.add(1, box(100, 0, 0), 1, 0);
        index.add(0, box(1, 0, 0), 1, 0);
        index.add(2, box(3, 0, 0), 1, 2);
        first.min().set(500, 1, 1);
        index.select(near, null, 0, 0, 0, 2);
        index.select(far, null, 100, 0, 0, 2);
        assertEquals(2, near.rangeCount());
        assertArrayEquals(new int[]{0, 1, 2, 4}, Arrays.copyOf(near.ranges(), 4));
        assertEquals(1, far.rangeCount());
        assertArrayEquals(new int[]{1, 2}, Arrays.copyOf(far.ranges(), 2));
        index.add(1, box(101, 0, 0), 0, 1);
        index.select(far, null, 0, 0, 0, Double.POSITIVE_INFINITY);
        assertEquals(1, far.rangeCount());
        assertArrayEquals(new int[]{0, 5}, Arrays.copyOf(far.ranges(), 2));
        int[] storage = far.ranges();
        index.select(far, null, -50, -50, -50, 2);
        assertEquals(0, far.rangeCount());
        assertSame(storage, far.ranges());
        assertThrows(IllegalArgumentException.class, () -> index.add(1, first, 1, 0));
    }

    private static BoundingBox box(float x, float y, float z) {
        return BoundingBox.of(Vector3.of(x - 1, y - 1, z - 1), Vector3.of(x + 1, y + 1, z + 1));
    }

}
