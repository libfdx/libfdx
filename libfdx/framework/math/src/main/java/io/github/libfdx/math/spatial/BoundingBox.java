package io.github.libfdx.math.spatial;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.math.Vector3;

/**
 * Represents a bounding box.
 *
 * @author xpenatan
 */
public final class BoundingBox {
    private final Vector3 min;
    private final Vector3 max;

    /**
     * Creates a bounding box.
     *
     * @param min the min
     * @param max the max
     */
    public BoundingBox(Vector3 min, Vector3 max) {
        if (min == null || max == null) {
            throw new FdxException("BoundingBox min and max cannot be null");
        }
        this.min = min;
        this.max = max;
    }

    /**
     * Creates a bounding box.
     *
     * @return a new bounding box
     */
    public static BoundingBox empty() {
        return new BoundingBox(Vector3.ZERO, Vector3.ZERO);
    }

    /**
     * Creates a bounding box from the supplied values.
     *
     * @param min the min
     * @param max the max
     * @return a new bounding box
     */
    public static BoundingBox of(Vector3 min, Vector3 max) {
        return new BoundingBox(min, max);
    }

    /**
     * Returns the min.
     *
     * @return the min
     */
    public Vector3 min() {
        return min;
    }

    /**
     * Returns the max.
     *
     * @return the max
     */
    public Vector3 max() {
        return max;
    }

    /**
     * Squared Euclidean distance to the nearest point of this closed box. Returns zero inside or
     * on the boundary. An inverted box returns NaN so distance-based culling keeps uncertain bounds.
     * Reads the current corners without allocating temporary vectors.
     */
    public double distanceSquared(double x, double y, double z) {
        if (min.x() > max.x() || min.y() > max.y() || min.z() > max.z()) return Double.NaN;
        double dx = Math.max(0, Math.max(min.x() - x, x - max.x()));
        double dy = Math.max(0, Math.max(min.y() - y, y - max.y()));
        double dz = Math.max(0, Math.max(min.z() - z, z - max.z()));
        return dx * dx + dy * dy + dz * dz;
    }

}
