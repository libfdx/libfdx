package io.github.libfdx.graphics.g3d.lod;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.camera.ProjectedBounds;
import io.github.libfdx.graphics.g3d.culling.FrustumCuller3D;
import io.github.libfdx.graphics.g3d.culling.InstanceRangeIndex;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.BoundingBox;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class InstanceLodViewTest {
    @Test
    void movingViewsMatchIndividualCullingAndModelSelection() {
        int count = 512;
        var objects = new BoundingBox[count];
        var individual = new ModelLodView[count];
        var config = new ModelLodConfig(80, 38, 14);
        var view = new InstanceLodView(count, 4);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1600, 900)
                .fieldOfView(60).nearFar(.1f, 200).direction(0, 0, -1);
        int[][][] expected = new int[4][4][count];
        int[][] sizes = new int[4][4];
        for (int i = 0; i < count; i++) {
            float x = (i % 16 - 8) * 3, y = ((i / 16) % 4 - 2) * 4, z = 4 - i / 64 * 14;
            objects[i] = box(x, y, z);
            individual[i] = new ModelLodView();
        }
        var frustum = new FrustumCuller3D();
        var bounds = new ProjectedBounds();
        for (int step = 0; step < 10; step++) {
            int width = step < 5 ? 1600 : 800;
            int height = step < 5 ? 900 : 450;
            camera.position(step % 2 == 0 ? 5 : -7, step, step * 4).fieldOfView(60 + step).update();
            frustum.update(camera);
            bounds.update(camera, width, height);
            view.begin(camera, width, height);
            for (int[] row : sizes) Arrays.fill(row, 0);
            int selected = 0;
            for (int id = 0; id < count; id++) {
                int prototype = id % 4;
                int level = view.add(id, prototype, config, objects[id], null);
                if (!frustum.isVisible(objects[id], null)) {
                    assertEquals(-1, level);
                    continue;
                }
                int detail = individual[id].select(config, bounds.diameterPixels(objects[id]));
                assertEquals(detail, level);
                expected[prototype][detail][sizes[prototype][detail]++] = id;
                selected++;
            }
            assertTrue(selected > 0);
            if (step == 0) assertTrue(selected < count);
            for (int p = 0; p < 4; p++) for (int level = 0; level < 4; level++) {
                int n = sizes[p][level];
                assertEquals(n, view.count(p, level));
                assertArrayEquals(Arrays.copyOf(expected[p][level], n), Arrays.copyOf(view.ids(p, level), n));
            }
        }
    }

    @Test
    void hysteresisAndBorrowedGroupsAreIndependentBetweenEyes() {
        var a = new InstanceLodView(4, 2);
        var b = new InstanceLodView(4, 2);
        var policy = new InstanceLodView.ScreenError(1.15, 1.45);
        a.reserve(0, 1, 4);
        int[] storage = a.ids(0, 1);
        assertEquals(1, a.addByError(3, 0, policy, 100, 10));
        assertEquals(0, b.addByError(3, 0, policy, 100, 16));
        a.begin();
        b.begin();
        assertEquals(1, a.addByError(3, 0, policy, 100, 13));
        assertEquals(0, b.addByError(3, 0, policy, 100, 13));
        assertEquals(1, a.addByError(1, 0, policy, 100, 10));
        assertSame(storage, a.ids(0, 1));
        assertArrayEquals(new int[]{3, 1}, Arrays.copyOf(storage, 2));
        assertEquals(0, a.count(1, 1));
        a.begin();
        a.resetHistory(3);
        assertEquals(0, a.addByError(3, 0, policy, 100, 13));
        assertEquals(0, a.addByError(2, 0, policy, 0, 1));
        assertEquals(0, a.addByError(1, 0, policy, 100, Double.NaN));
        var config = new ModelLodConfig(50);
        a.begin();
        assertEquals(1, a.addProjected(0, 1, config, 20));
        a.begin();
        assertEquals(1, a.addProjected(0, 1, config, 52));
        a.begin();
        a.resetHistory();
        assertEquals(0, a.addProjected(0, 1, config, 52));
        a.begin();
        assertEquals(0, a.addProjected(0, 1, config, Float.NaN));
        assertThrows(IllegalStateException.class, () -> a.add(1, 1, config, box(0, 0, 0), null));
        assertThrows(IllegalArgumentException.class, () -> new InstanceLodView.ScreenError(2, 1));
    }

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
