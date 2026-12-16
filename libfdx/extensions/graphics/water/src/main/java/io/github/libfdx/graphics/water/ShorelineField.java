package io.github.libfdx.graphics.water;

import java.util.Arrays;
import java.util.Objects;

/**
 * Approximate signed distance to an elevation contour on a square-spaced XZ grid. Positive
 * values are offshore (elevation below water), negative on land. Distance and spacing use the
 * same world units. Two chamfer sweeps and a symmetric five-tap filter round sharp corners.
 * Intended for shoaling, foam and material blending. Do not use as an exact collision distance.
 *
 * <p>The caller owns this mutable field. Rebuild after changing the bed or water level. No
 * texture packing, scene assets, GPU objects or caller references are retained. Concurrent
 * readers are safe after publication while no rebuild is taking place.</p>
 */
public final class ShorelineField {
    /** OPEN_WATER forces the outer sample ring to the positive distance limit. */
    public enum Border { OPEN_WATER, CLAMP }

    @FunctionalInterface
    public interface Bed {
        float elevation(int column, int row);

    }

    private final int width, height;
    private final float spacing, limit;
    private final Border border;
    private final float[] levels, distance;
    private boolean ready;

    public ShorelineField(int width, int height, float spacing, float limit, Border border) {
        if (width < 3 || height < 3 || !(spacing > 0 && limit > 0) || !Float.isFinite(spacing + limit)) {
            throw new IllegalArgumentException("Expected a finite shoreline grid of at least 3x3");
        }
        this.width = width;
        this.height = height;
        this.spacing = spacing;
        this.limit = limit;
        this.border = Objects.requireNonNull(border);
        levels = new float[Math.multiplyExact(width, height)];
        distance = new float[levels.length];
    }

    /** Read each bed sample exactly once. Input and water level must share a vertical datum. */
    public void rebuild(Bed bed, float waterLevel) {
        ready = false;
        Arrays.fill(distance, limit);
        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                int i = x + z * width;
                levels[i] = bed.elevation(x, z) - waterLevel;
                if (!Float.isFinite(levels[i])) throw new IllegalArgumentException("Invalid elevation");
                if (x > 0) seed(i, i - 1);
                if (z > 0) seed(i, i - width);
            }
        }
        sweep(1);
        sweep(-1);
        for (int i = 0; i < distance.length; i++) {
            if (levels[i] > 0) distance[i] = -distance[i];
        }
        // Reuse the height scratch as output once the dry side has been marked.
        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                int i = z * width + x;
                if (x == 0 || x == width - 1 || z == 0 || z == height - 1) {
                    levels[i] = border == Border.OPEN_WATER ? limit : distance[i];
                } else {
                    levels[i] = .5f * distance[i] + .125f * (distance[i - 1] + distance[i + 1]
                            + distance[i - width] + distance[i + width]);
                }
            }
        }
        ready = true;
    }

    private void seed(int i, int j) {
        if ((levels[i] > 0) == (levels[j] > 0)) return;
        float fraction = levels[i] / (levels[i] - levels[j]);
        distance[i] = Math.min(distance[i], spacing * fraction);
        distance[j] = Math.min(distance[j], spacing * (1 - fraction));
    }

    private void sweep(int step) {
        int edge = border == Border.OPEN_WATER ? 1 : 0;
        for (int z = edge; z < height - edge; z++) {
            int row = (step > 0 ? z : height - 1 - z) * width;
            for (int x = edge; x < width - edge; x++) {
                int i = row + (step > 0 ? x : width - 1 - x), j = i - step * width;
                float along = x > 0 ? distance[i - step] : limit;
                if (z > 0) {
                    along = Math.min(along, distance[j]);
                    float diagonal = Math.min(x > 0 ? distance[j - step] : limit,
                            x < width - 1 ? distance[j + step] : limit);
                    distance[i] = Math.min(distance[i], 1.414214f * spacing + diagonal);
                }
                distance[i] = Math.min(distance[i], spacing + along);
            }
        }
    }

    private int index(int x, int z) {
        if (!ready) throw new IllegalStateException("Rebuild the shoreline before sampling");
        return Objects.checkIndex(z, height) * width + Objects.checkIndex(x, width);
    }

    public float distance(int x, int z) {
        return levels[index(x, z)];
    }

    /** Bilinear sample in local world units from grid point (0,0), clamped to the grid. */
    public double sample(double x, double z) {
        double gx = Math.clamp(x / spacing, 0., width - 1.);
        double gz = Math.clamp(z / spacing, 0., height - 1.);
        int i = Math.min((int) gx, width - 2), j = Math.min((int) gz, height - 2);
        double u = gx - i, v = gz - j;
        return ((1 - u) * distance(i, j) + u * distance(i + 1, j)) * (1 - v)
                + ((1 - u) * distance(i, j + 1) + u * distance(i + 1, j + 1)) * v;
    }

    /** Central difference in X, zero at an outer column. */
    public float gradientX(int x, int z) {
        int i = index(x, z);
        if (x == 0 || x == width - 1) return 0;
        return (levels[i + 1] - levels[i - 1]) / (2 * spacing);
    }

    /** Central difference in Z, zero at an outer row. */
    public float gradientZ(int x, int z) {
        int i = index(x, z);
        if (z == 0 || z == height - 1) return 0;
        return (levels[i + width] - levels[i - width]) / (2 * spacing);
    }

}
