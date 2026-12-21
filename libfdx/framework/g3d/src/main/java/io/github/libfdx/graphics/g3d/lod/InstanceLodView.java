package io.github.libfdx.graphics.g3d.lod;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.ProjectedBounds;
import io.github.libfdx.graphics.g3d.culling.FrustumCuller3D;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.spatial.BoundingBox;
import java.util.Arrays;
import java.util.Objects;

/**
 * Groups opaque instances by prototype and detail level for one view. The caller
 * owns the selector and assigns dense, stable IDs in [0, instanceCount). Supply
 * each ID at most once between calls to begin. Unseen IDs retain hysteresis.
 * Give independent cameras their own selector. All selection is CPU-only and
 * single-thread confined. No camera, bounds, transform or GPU resources are retained.
 *
 * <p>Groups preserve input order within each prototype and level only. Group buffers
 * grow on demand and are reused. Call reserve before the first frame to avoid growth
 * during rendering. Reset history when reusing IDs or changing a scene discontinuously.
 */
public final class InstanceLodView {
    private static final int LEVELS = 1 + ModelLodConfig.MAX_REDUCED_LEVELS;
    private static final int[] EMPTY = new int[0];
    private final FrustumCuller3D frustum = new FrustumCuller3D();
    private final ProjectedBounds projection = new ProjectedBounds();
    private final int[][] ids;
    private final int[] counts, active;
    private final byte[] levels;
    private final Object[] policies;
    private boolean cameraReady;
    private int activeCount;

    /** Thresholds in pixels of projected geometric error for two levels of a prototype. */
    public record ScreenError(double reduceBelow, double restoreAbove) {
        public ScreenError {
            if (!(reduceBelow > 0) || restoreAbove < reduceBelow || !Double.isFinite(restoreAbove))
                throw new IllegalArgumentException("Expected finite, ordered, positive thresholds");
        }

        /**
         * Compares without a square root. Projected error at unit distance is the
         * object-space error times world scale times the focal length in pixels.
         * Uncertain inputs and placement at the eye choose the full mesh.
         */
        public boolean reduced(double distanceSquared, double errorAtUnitDistance, boolean previous) {
            if (!(distanceSquared > 0) || !Double.isFinite(distanceSquared) || !(errorAtUnitDistance >= 0)) return false;
            double range = errorAtUnitDistance / (previous ? restoreAbove : reduceBelow);
            return distanceSquared > range * range;
        }

    }

    public InstanceLodView(int instanceCount, int prototypeCount) {
        if (instanceCount < 0 || prototypeCount <= 0 || prototypeCount > Integer.MAX_VALUE / LEVELS)
            throw new IllegalArgumentException("Invalid instance or prototype count");
        levels = new byte[instanceCount];
        policies = new Object[instanceCount];
        ids = new int[prototypeCount * LEVELS][];
        counts = new int[ids.length];
        active = new int[ids.length];
        Arrays.fill(ids, EMPTY);
    }

    /** Clear the visible groups, keeping history. Use for pre-culled inputs. */
    public void begin() {
        for (int i = 0; i < activeCount; i++) counts[active[i]] = 0;
        activeCount = 0;
        cameraReady = false;
    }

    /** Start a new selection with a snapshot of the updated camera and actual render size. */
    public void begin(Camera camera, float pixelWidth, float pixelHeight) {
        begin();
        frustum.update(camera);
        projection.update(camera, pixelWidth, pixelHeight);
        cameraReady = true;
    }

    /** Test conservative bounds. A null transform means world-space bounds. Returns -1 when culled. */
    public int add(int id, int prototype, ModelLodConfig config, BoundingBox bounds, Matrix4 transform) {
        if (!cameraReady) throw new IllegalStateException("Begin with a camera before submitting bounds");
        if (!frustum.isVisible(bounds, transform)) return -1;
        return addProjected(id, prototype, config, projection.diameterPixels(bounds, transform));
    }

    /** Queue a pre-culled object using the same transitions as {@link ModelLodView}. */
    public int addProjected(int id, int prototype, ModelLodConfig config, float pixels) {
        Objects.requireNonNull(config);
        int previous = policies[id] == config ? levels[id] : -1;
        return append(id, prototype, config, ModelLodView.choose(config, pixels, previous));
    }

    /** Queue a pre-culled object based on projected mesh simplification error. */
    public int addByError(int id, int prototype, ScreenError policy, double distanceSquared, double errorAtUnitDistance) {
        Objects.requireNonNull(policy);
        boolean previous = policies[id] == policy && levels[id] == 1;
        return append(id, prototype, policy, policy.reduced(distanceSquared, errorAtUnitDistance, previous) ? 1 : 0);
    }

    private int append(int id, int prototype, Object policy, int level) {
        int group = group(prototype, level);
        if (counts[group] == ids[group].length) {
            int capacity = Math.min(levels.length, Math.max(16, counts[group] * 2));
            if (capacity <= counts[group]) throw new IllegalStateException("More submissions than instance IDs");
            ids[group] = Arrays.copyOf(ids[group], capacity);
        }
        if (counts[group] == 0) active[activeCount++] = group;
        ids[group][counts[group]++] = id;
        levels[id] = (byte) level;
        policies[id] = policy;
        return level;
    }

    private int group(int prototype, int level) {
        Objects.checkIndex(prototype, ids.length / LEVELS);
        return prototype * LEVELS + Objects.checkIndex(level, LEVELS);
    }

    /** Reserve space for at least count visible instances in a group. Preserves current selections. */
    public void reserve(int prototype, int level, int count) {
        int group = group(prototype, level);
        if (count < 0 || count > levels.length) throw new IllegalArgumentException("Invalid group capacity");
        if (ids[group].length < count) ids[group] = Arrays.copyOf(ids[group], count);
    }

    public int count(int prototype, int level) {
        return counts[group(prototype, level)];
    }

    /** Borrowed read-only prefix of length {@link #count}. Valid until the next mutation of this view. */
    public int[] ids(int prototype, int level) {
        return ids[group(prototype, level)];
    }

    /** Forget decisions for a camera cut or a new scene. Existing visible groups remain until begin. */
    public void resetHistory() {
        Arrays.fill(policies, null);
    }

    /** Call when a stable ID is reassigned to another object. */
    public void resetHistory(int id) {
        policies[id] = null;
    }

}
