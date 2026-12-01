package io.github.libfdx.samples.cedarinlet.world;

import java.util.Arrays;

/** Navigable water uses the same terrain triangles, dock and boulders that are rendered. */
public final class LakeTerrain {
    private static final int N = MountainBasin.SAMPLES;
    private final float[] elevation = new float[N * N];
    private BasinRidges ridges;
    private byte[] canopy;
    private final Grid landing = new Grid(-144, -92, 230, 186, .25f);
    private final Grid headland = new Grid(-140, -340, 572, 205, .5f);

    // Reuse the prototype's measured upper surface in local space for each shoreline obstacle.
    private final Grid[] shapes = new Grid[ForestStands.Cover.values().length];

    private record Obstacle(
            Grid shape, SceneryMesh.Point root, float scale, float cs, float sn, Obstacle next) {}

    private final Obstacle[] buckets = new Obstacle[16384];
    // Littoral gravel is dense and typically much smaller than a metre. The wake
    // samples a 32 cm grid, so keep its height queries local to a few rocks.
    private static final int OBSTACLE_CELL = 4;

    void prototype(ForestStands.Cover cover, float[] data, int first, int end) {
        Grid shape = new Grid(-3, -3, 6, 6, .05f);
        for (int i = first; i < end; i += 3)
            shape.triangle(data, i * SceneryMesh.FLOATS, SceneryMesh.FLOATS);
        shapes[cover.ordinal()] = shape;
    }

    private int bucket(int x, int z) {
        return ((x * 73856093) ^ (z * 19349663)) & (buckets.length - 1);
    }

    public void obstacle(ForestStands.Cover cover, SceneryMesh.Point p, float scale, float cs, float sn) {
        float radius = 3 * scale;
        for (int z = (int) Math.floor((p.z() - radius) / OBSTACLE_CELL);
                z <= Math.floor((p.z() + radius) / OBSTACLE_CELL);
                z++)
            for (int x = (int) Math.floor((p.x() - radius) / OBSTACLE_CELL);
                    x <= Math.floor((p.x() + radius) / OBSTACLE_CELL);
                    x++) {
                int i = bucket(x, z);
                buckets[i] = new Obstacle(shapes[cover.ordinal()], p, scale, cs, sn, buckets[i]);
            }
    }

    private record Trunk(double x, double z, double radius, Trunk next) {}

    private final Trunk[] trunks = new Trunk[16384];

    public void trunk(SceneryMesh.Point root, double height) {
        double radius = .017 * height;
        int index = bucket((int) Math.floor(root.x() / 16), (int) Math.floor(root.z() / 16));
        trunks[index] = new Trunk(root.x(), root.z(), radius, trunks[index]);
    }

    public boolean nearTrunk(double x, double z, double radius) {
        // The widest resident fir has a trunk radius below one metre.
        double margin = radius + 1;
        for (int iz = (int) Math.floor((z - margin) / 16);
                iz <= Math.floor((z + margin) / 16);
                iz++)
            for (int ix = (int) Math.floor((x - margin) / 16);
                    ix <= Math.floor((x + margin) / 16);
                    ix++)
                for (Trunk t = trunks[bucket(ix, iz)]; t != null; t = t.next) {
                    double dx = t.x - x, dz = t.z - z, reach = radius + t.radius;
                    if (dx * dx + dz * dz < reach * reach) return true;
                }
        return false;
    }

    public void surveyPoint(int index, float y) {
        elevation[index] = y;
    }

    void basinSurface(BasinRidges ridges, byte[] canopy) {
        this.ridges = ridges;
        this.canopy = canopy;
    }

    double canopy(double x, double z) {
        if (headland.height(x, z) > 0) return .84;
        double col = (x * MountainBasin.COS - z * MountainBasin.SIN) / MountainBasin.SPACING + (N - 1) * .5;
        double row = (x * MountainBasin.SIN + z * MountainBasin.COS) / MountainBasin.SPACING + (N - 1) * .5;
        return MountainBasin.canopyCover(canopy, col, row);
    }

    // Only the two mountain meshes own these plants. The authored landing has its own cover.
    public double floorHeight(double x, double z) {
        return Math.max(headland.interpolated(x, z), basinHeight(x, z, true));
    }

    void bake(float[] data, int first, int end, boolean local) {
        Grid grid = local ? landing : headland;
        int stride = SceneryMesh.FLOATS;
        for (int i = first * stride; i < end * stride; i += stride * 3) {
            int mat = (int) data[i + 8];
            if (mat == MountainBasin.MATERIAL
                    || mat == SceneryMesh.GRASS
                    || mat == SceneryMesh.PINE
                    || mat == 13
                    || mat == 21) continue;
            grid.triangle(data, i, stride);
        }
    }

    float basinHeight(double x, double z) {
        return basinHeight(x, z, false);
    }

    private float basinHeight(double x, double z, boolean detailed) {
        double col =
                (x * MountainBasin.COS - z * MountainBasin.SIN) / MountainBasin.SPACING
                        + (N - 1) * .5;
        double row =
                (x * MountainBasin.SIN + z * MountainBasin.COS) / MountainBasin.SPACING
                        + (N - 1) * .5;
        if (col < 0 || row < 0 || col >= N - 1 || row >= N - 1) return detailed ? -1000 : 10000;
        int c = (int) col, r = (int) row, i = r * N + c;
        double u = col - c, v = row - r;
        double height =
                (u > v
                        ? elevation[i] * (1 - u)
                                + elevation[i + 1] * (u - v)
                                + elevation[i + N + 1] * v
                        : elevation[i] * (1 - v)
                                + elevation[i + N] * (v - u)
                                + elevation[i + N + 1] * u);
        if (detailed && ridges != null) height = ridges.height(r * (N - 1) + c, col * 8, row * 8, height);
        return (float) height;
    }

    public float height(double x, double z) {
        float y = ground(x, z);
        for (Obstacle o = buckets[bucket((int) Math.floor(x / OBSTACLE_CELL), (int) Math.floor(z / OBSTACLE_CELL))];
                o != null;
                o = o.next) {
            double dx = (x - o.root.x()) / o.scale, dz = (z - o.root.z()) / o.scale;
            if (Math.abs(dx) > 3 || Math.abs(dz) > 3) continue;
            float upper = o.shape.height(o.cs * dx + o.sn * dz, o.cs * dz - o.sn * dx);
            y = Math.max(y, o.root.y() + o.scale * upper);
        }
        return y;
    }

    public float ground(double x, double z) {
        return Math.max(basinHeight(x, z), Math.max(landing.height(x, z), headland.height(x, z)));
    }

    public double pawGround(double x, double z) {
        return Math.max(basinHeight(x, z), Math.max(landing.interpolated(x, z), headland.interpolated(x, z)));
    }

    /** Highest surveyed solid under a paddle section, including obstacle buckets across cell edges. */
    public double paddleSurface(double x, double z, double radius) {
        double top = Math.max(Landing.timberTop(x, z, radius), basinHeight(x, z));
        top = Math.max(top, Math.max(landing.highest(x, z, radius), headland.highest(x, z, radius)));
        for (int iz = (int)Math.floor((z - radius) / OBSTACLE_CELL); iz <= Math.floor((z + radius) / OBSTACLE_CELL); iz++) {
            for (int ix = (int)Math.floor((x - radius) / OBSTACLE_CELL); ix <= Math.floor((x + radius) / OBSTACLE_CELL); ix++) {
                for (Obstacle o = buckets[bucket(ix, iz)]; o != null; o = o.next) {
                    double dx = (x - o.root.x()) / o.scale, dz = (z - o.root.z()) / o.scale;
                    double r = radius / o.scale;
                    if (Math.abs(dx) > 3 + r || Math.abs(dz) > 3 + r) continue;
                    float y = o.shape.highest(o.cs * dx + o.sn * dz, o.cs * dz - o.sn * dx, r);
                    top = Math.max(top, o.root.y() + o.scale * y);
                }
            }
        }
        return top;
    }

    private static final class Grid {
        final int width, height;
        final float x0, z0, step;
        final float[] bed;

        Grid(float x0, float z0, int metresX, int metresZ, float step) {
            this.x0 = x0;
            this.z0 = z0;
            this.step = step;
            width = (int) (metresX / step) + 1;
            height = (int) (metresZ / step) + 1;
            bed = new float[width * height];
            Arrays.fill(bed, -1000);
        }

        void triangle(float[] a, int i, int stride) {
            float x = (a[i] - x0) / step, z = (a[i + 2] - z0) / step, y = a[i + 1];
            float ux = (a[i + stride] - a[i]) / step,
                    uz = (a[i + stride + 2] - a[i + 2]) / step,
                    uy = a[i + stride + 1] - y;
            float vx = (a[i + 2 * stride] - a[i]) / step,
                    vz = (a[i + 2 * stride + 2] - a[i + 2]) / step,
                    vy = a[i + 2 * stride + 1] - y;
            float det = ux * vz - uz * vx;
            if (Math.abs(det) < .00001f) return;
            int left = Math.max(0, (int) Math.ceil(x + Math.min(0, Math.min(ux, vx))));
            int right = Math.min(width - 1, (int) Math.floor(x + Math.max(0, Math.max(ux, vx))));
            int top = Math.max(0, (int) Math.ceil(z + Math.min(0, Math.min(uz, vz))));
            int bottom = Math.min(height - 1, (int) Math.floor(z + Math.max(0, Math.max(uz, vz))));
            for (int row = top; row <= bottom; row++)
                for (int col = left; col <= right; col++) {
                    float u = ((col - x) * vz - (row - z) * vx) / det,
                            v = (ux * (row - z) - uz * (col - x)) / det;
                    if (u >= -.0001f && v >= -.0001f && u + v <= 1.0001f) {
                        int cell = row * width + col;
                        bed[cell] = Math.max(bed[cell], y + u * uy + v * vy);
                    }
                }
        }

        float height(double x, double z) {
            int col = (int) Math.floor((x - x0) / step + .5),
                    row = (int) Math.floor((z - z0) / step + .5);
            return col >= 0 && col < width && row >= 0 && row < height
                    ? bed[row * width + col]
                    : -1000;
        }

        float highest(double x, double z, double radius) {
            int left = Math.max(0, (int)Math.floor((x - radius - x0) / step + .5));
            int right = Math.min(width - 1, (int)Math.floor((x + radius - x0) / step + .5));
            int near = Math.max(0, (int)Math.floor((z - radius - z0) / step + .5));
            int far = Math.min(height - 1, (int)Math.floor((z + radius - z0) / step + .5));
            float top = -1000;
            for (int row = near; row <= far; row++)
                for (int col = left; col <= right; col++) top = Math.max(top, bed[row * width + col]);
            return top;
        }

        double interpolated(double x, double z) {
            double u = (x - x0) / step, v = (z - z0) / step;
            int col = (int)Math.floor(u), row = (int)Math.floor(v);
            if (col < 0 || row < 0 || col >= width - 1 || row >= height - 1) return height(x, z);
            int i = row * width + col;
            float a = bed[i], b = bed[i + 1], c = bed[i + width], d = bed[i + width + 1];
            if (Math.min(Math.min(a, b), Math.min(c, d)) <= -1000) return height(x, z);
            u -= col;
            v -= row;
            return (1 - v) * (a + u * (b - a)) + v * (c + u * (d - c));
        }
    }

}
