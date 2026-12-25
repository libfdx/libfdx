package io.github.libfdx.graphics.g3d.terrain;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable grid of Y-up triangles for vertical contact and placement queries.
 * Supply positions in one coordinate space, with Y measured in the same units as X and Z.
 * Either winding works. Faces with no projected area cannot support a point.
 * Rebuild after editing positions. Independent callers can share the grid, with one
 * {@link Hit}, {@link Range} and {@link Scratch} per concurrent query as needed.
 *
 * <p>Choose a cell size comparable to a typical triangle. Construction rejects grids
 * above 4,194,304 cells or 16,777,216 cell references. Split sparse worlds into tiles
 * or increase the cell size. Queries do not allocate.
 */
public final class TriangleSurface3D {
    private static final int MAX_CELLS = 1 << 22;
    private static final int MAX_REFERENCES = 1 << 24;
    private static final double EDGE_EPSILON = 1e-6;

    private final float[] faces, highest;
    private final int[] source, starts, members;
    private final double x0, z0, step;
    private final int columns, rows;
    private final float top;

    /** Mutable result. A miss leaves the previous values intact. */
    public static final class Hit {
        private double height, dx, dz, edgeDistance;
        private int face;

        public double height() {
            return height;
        }

        /** Change in height per unit of X on the supporting face. */
        public double dx() {
            return dx;
        }

        /** Change in height per unit of Z on the supporting face. */
        public double dz() {
            return dz;
        }

        /** Largest radius of a disk centered at the query that stays on this face in XZ. */
        public double edgeDistance() {
            return edgeDistance;
        }

        /** Original triangle number or the caller's ID from the builder. */
        public int face() {
            return face;
        }

    }

    /** Accumulates vertical differences across one or more segments. */
    public static final class Range {
        private double low = Double.POSITIVE_INFINITY;
        private double high = Double.NEGATIVE_INFINITY;

        public void reset() {
            low = Double.POSITIVE_INFINITY;
            high = Double.NEGATIVE_INFINITY;
        }

        public boolean empty() {
            return low > high;
        }

        public double minimum() {
            return low;
        }

        public double maximum() {
            return high;
        }

    }

    /** Per-worker workspace for operations spanning multiple cells. */
    public static final class Scratch {
        private final int[] visited;
        private int visit;

        private Scratch(int count) {
            visited = new int[count];
        }

        private int begin(int count) {
            if (visited.length < count) throw new IllegalArgumentException("Scratch too small for this surface");
            if (++visit == 0) {
                Arrays.fill(visited, 0);
                visit++;
            }
            return visit;
        }

    }

    /** Allocates reusable workspace sized for this surface or any smaller face count. */
    public Scratch newScratch() {
        return new Scratch(source.length);
    }

    /**
     * Builds from a triangle list. Stride and position offset are in floats, relative
     * to the start of a vertex. Null indices select consecutive triples of vertices.
     * Face IDs start at zero. Input arrays are only borrowed during construction.
     */
    public static TriangleSurface3D from(float[] vertices, int stride, int offset, int[] indices, double cellSize) {
        if (stride < 3 || offset < 0 || offset > stride - 3 || vertices.length % stride != 0)
            throw new IllegalArgumentException("Expected complete vertices with an XYZ position");
        int size = vertices.length / stride;
        int count = indices != null ? indices.length : size;
        if (count % 3 != 0) throw new IllegalArgumentException("Expected complete triangles");
        Builder builder = new Builder(count / 3);
        for (int i = 0; i < count; i += 3) {
            int a = indices == null ? i : Objects.checkIndex(indices[i], size);
            int b = indices == null ? i + 1 : Objects.checkIndex(indices[i + 1], size);
            int c = indices == null ? i + 2 : Objects.checkIndex(indices[i + 2], size);
            builder.add(i / 3, vertices, a * stride + offset, b * stride + offset, c * stride + offset);
        }
        return builder.build(cellSize);
    }

    /** One-shot builder for selected triangles from one or more vertex buffers. */
    public static final class Builder {
        private float[] faces;
        private final int[] source;
        private int size;

        /** Reserve the exact number of triangles to add. */
        public Builder(int count) {
            if (count < 0 || count > MAX_REFERENCES) throw new IllegalArgumentException("Invalid triangle count");
            faces = new float[count * 9];
            source = new int[count];
        }

        /** Copy XYZ triples at absolute float offsets a, b and c. The face ID is application-defined. */
        public Builder add(int face, float[] data, int a, int b, int c) {
            if (faces == null || size >= source.length) throw new IllegalStateException("Builder already full");
            int start = size * 9;
            System.arraycopy(data, a, faces, start, 3);
            System.arraycopy(data, b, faces, start + 3, 3);
            System.arraycopy(data, c, faces, start + 6, 3);
            source[size++] = face;
            return this;
        }

        /** Transfer the copied positions into a new grid. Cell size must be finite and positive. */
        public TriangleSurface3D build(double cellSize) {
            if (faces == null || size != source.length) throw new IllegalStateException("Builder finished or incomplete");
            TriangleSurface3D surface = new TriangleSurface3D(faces, source, cellSize);
            faces = null;
            return surface;
        }

    }

    private TriangleSurface3D(float[] faces, int[] source, double step) {
        if (!(step > 0) || !Double.isFinite(step)) throw new IllegalArgumentException("Invalid cell size");
        this.faces = faces;
        this.source = source;
        this.step = step;
        float minX = Float.POSITIVE_INFINITY, minZ = minX, maxX = -minX, maxZ = -minX, maxY = -minX;
        for (int i = 0; i < faces.length; i += 3) {
            float x = faces[i], y = faces[i + 1], z = faces[i + 2];
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z))
                throw new IllegalArgumentException("Non-finite vertex");
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
            maxY = Math.max(maxY, y);
        }
        top = maxY;
        x0 = faces.length == 0 ? 0 : minX;
        z0 = faces.length == 0 ? 0 : minZ;
        int lastX = faces.length == 0 ? 0 : col(maxX);
        int lastZ = faces.length == 0 ? 0 : row(maxZ);
        if ((lastX + 1L) * (lastZ + 1L) > MAX_CELLS)
            throw new IllegalArgumentException("Too many cells. Increase the cell size or split the mesh");
        columns = lastX + 1;
        rows = lastZ + 1;
        starts = new int[columns * rows + 1];
        highest = new float[columns * rows];
        Arrays.fill(highest, Float.NEGATIVE_INFINITY);
        long references = 0;
        for (int i = 0; i < faces.length; i += 9) references = bins(i, null, references);
        for (int i = 1; i < starts.length; i++) starts[i] += starts[i - 1];
        members = new int[starts[starts.length - 1]];
        int[] next = Arrays.copyOf(starts, starts.length - 1);
        for (int i = 0; i < faces.length; i += 9) bins(i, next, 0);
    }

    private int col(double x) {
        return (int) Math.floor((x - x0) / step);
    }

    private int row(double z) {
        return (int) Math.floor((z - z0) / step);
    }

    private long bins(int i, int[] next, long references) {
        double ax = faces[i], bx = faces[i + 3], cx = faces[i + 6];
        double az = faces[i + 2], bz = faces[i + 5], cz = faces[i + 8];
        int left = col(Math.min(ax, Math.min(bx, cx))), right = col(Math.max(ax, Math.max(bx, cx)));
        int near = row(Math.min(az, Math.min(bz, cz))), far = row(Math.max(az, Math.max(bz, cz)));
        if (Math.abs((bx - ax) * (cz - az) - (bz - az) * (cx - ax)) < 1e-12) return references;
        references += (long) (far - near + 1) * (right - left + 1);
        if (references > MAX_REFERENCES)
            throw new IllegalArgumentException("Too many cell references. Increase the cell size or split the mesh");
        for (int z = near; z <= far; z++) for (int x = left; x <= right; x++) {
            int cell = z * columns + x;
            if (next == null) {
                starts[cell + 1]++;
                float y = Math.max(faces[i + 1], Math.max(faces[i + 4], faces[i + 7]));
                highest[cell] = Math.max(highest[cell], y);
            } else members[next[cell]++] = i;
        }
        return references;
    }

    /**
     * Whether an XZ square overlaps the grid, including empty cells and the unused
     * part of the last row and column. This is a broad-phase test only.
     */
    public boolean overlapsGrid(double x, double z, double radius) {
        checkSquare(x, z, radius);
        return source.length > 0 && col(x + radius) >= 0 && col(x - radius) < columns
                && row(z + radius) >= 0 && row(z - radius) < rows;
    }

    /** Conservative maximum-height test over cells touching an XZ square. False positives are possible. */
    public boolean reaches(double x, double z, double radius, double minimum) {
        checkSquare(x, z, radius);
        if (top < minimum || source.length == 0) return false;
        int left = Math.max(0, col(x - radius)), right = Math.min(columns - 1, col(x + radius));
        int near = Math.max(0, row(z - radius)), far = Math.min(rows - 1, row(z + radius));
        for (int iz = near; iz <= far; iz++)
            for (int ix = left; ix <= right; ix++)
                if (highest[iz * columns + ix] >= minimum && highest[iz * columns + ix] > Float.NEGATIVE_INFINITY) return true;
        return false;
    }

    /** Sample the uppermost face at a finite XZ point. Equal heights select the first submitted face. */
    public boolean sampleHighest(double x, double z, Hit hit) {
        return sampleBelow(x, z, Double.POSITIVE_INFINITY, hit);
    }

    /** As {@link #sampleHighest}, with an inclusive ceiling for stacked surfaces such as bridges. */
    public boolean sampleBelow(double x, double z, double ceiling, Hit hit) {
        Objects.requireNonNull(hit);
        return sample(x, z, ceiling, hit) != Double.NEGATIVE_INFINITY;
    }

    /** Height-only form. Returns the supplied fallback on a miss. */
    public double heightOr(double x, double z, double fallback) {
        double h = sample(x, z, Double.POSITIVE_INFINITY, null);
        return h == Double.NEGATIVE_INFINITY ? fallback : h;
    }

    private double sample(double x, double z, double ceiling, Hit hit) {
        return sample(x, z, ceiling, hit, 1);
    }

    private double sample(double x, double z, double ceiling, Hit hit, int side) {
        int col = col(x), row = row(z);
        if (col < 0 || row < 0 || col >= columns || row >= rows) return Double.NEGATIVE_INFINITY;
        int cell = row * columns + col;
        double highestY = Double.NEGATIVE_INFINITY;
        for (int j = starts[cell]; j < starts[cell + 1]; j++) {
            int i = members[j];
            double ax = faces[i], az = faces[i + 2], ux = faces[i + 3] - ax, uz = faces[i + 5] - az;
            double vx = faces[i + 6] - ax, vz = faces[i + 8] - az, det = ux * vz - uz * vx;
            if (Math.abs(det) < 1e-12) continue;
            double u = ((x - ax) * vz - (z - az) * vx) / det, v = (ux * (z - az) - uz * (x - ax)) / det;
            if (u >= -EDGE_EPSILON && v >= -EDGE_EPSILON && u + v <= 1 + EDGE_EPSILON) {
                double h = side * (faces[i + 1] + u * (faces[i + 4] - faces[i + 1]) + v * (faces[i + 7] - faces[i + 1]));
                if (h <= highestY || h > ceiling) continue;
                highestY = h;
                if (hit != null) {
                    hit.height = h;
                    hit.face = source[i / 9];
                    double uy = faces[i + 4] - faces[i + 1], vy = faces[i + 7] - faces[i + 1];
                    hit.dx = (uy * vz - vy * uz) / det;
                    hit.dz = (ux * vy - vx * uy) / det;
                    // A disk of this radius lies entirely on this triangle's plane.
                    hit.edgeDistance = Math.max(0, Math.abs(det) * Math.min(u / Math.hypot(vx, vz), Math.min(v / Math.hypot(ux, uz),
                            (1 - u - v) / Math.hypot(ux - vx, uz - vz))));
                }
            }
        }
        return highestY;
    }

    private static void checkSquare(double x, double z, double radius) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || radius < 0 || !Double.isFinite(radius))
            throw new IllegalArgumentException("Expected finite coordinates and non-negative half extent");
    }

    /**
     * Maximum positive height above y + gx * (X - x) + gz * (Z - z) on a square of
     * half extent r. Includes edge crossings and enclosed corners. Returns zero for
     * empty space and does not imply coverage over holes.
     */
    public double riseAbovePlane(double x, double z, double y, double gx, double gz, double r, Scratch scratch) {
        checkSquare(x, z, r);
        int left = Math.max(0, col(x - r)), right = Math.min(columns - 1, col(x + r));
        int near = Math.max(0, row(z - r)), far = Math.min(rows - 1, row(z + r));
        double rise = 0;
        if (left > right || near > far) return rise;
        int visit = scratch.begin(source.length);
        int[] visited = scratch.visited;
        for (int iz = near; iz <= far; iz++) for (int ix = left; ix <= right; ix++) {
            int cell = iz * columns + ix;
            for (int j = starts[cell]; j < starts[cell + 1]; j++) {
                int i = members[j], face = i / 9;
                if (visited[face] == visit) continue;
                visited[face] = visit;
                for (int edge = 0; edge < 3; edge++) {
                    int a = i + edge * 3, b = i + ((edge + 1) % 3) * 3;
                    double ax = faces[a] - x, az = faces[a + 2] - z;
                    double bx = faces[b] - x, bz = faces[b + 2] - z;
                    if (Math.min(ax, bx) > r || Math.max(ax, bx) < -r
                            || Math.min(az, bz) > r || Math.max(az, bz) < -r) continue;
                    double ha = faces[a + 1] - y - gx * ax - gz * az, hb = faces[b + 1] - y - gx * bx - gz * bz;
                    if (Math.max(ha, hb) <= rise) continue;
                    double dx = bx - ax, dz = bz - az, start = 0, end = 1;
                    if (dx != 0) {
                        double t0 = (-r - ax) / dx, t1 = (r - ax) / dx;
                        start = Math.max(start, Math.min(t0, t1)); end = Math.min(end, Math.max(t0, t1));
                    }
                    if (dz != 0) {
                        double t0 = (-r - az) / dz, t1 = (r - az) / dz;
                        start = Math.max(start, Math.min(t0, t1)); end = Math.min(end, Math.max(t0, t1));
                    }
                    if (start <= end) rise = Math.max(rise, ha + (hb - ha) * (hb > ha ? end : start));
                }
            }
        }
        for (int iz = -1; iz <= 1; iz += 2) for (int ix = -1; ix <= 1; ix += 2) {
            double dx = ix * r, dz = iz * r;
            rise = Math.max(rise, heightOr(x + dx, z + dz, Double.NEGATIVE_INFINITY) - y - gx * dx - gz * dz);
        }
        return rise;
    }

    /**
     * Extend range with the minimum and maximum surface Y minus segment Y for every
     * portion of AB overlapping a projected triangle. Includes all layers. The caller
     * can accumulate several edges before resetting range.
     */
    public void segmentRange(double ax, double ay, double az, double bx, double by, double bz,
            Range range, Scratch scratch) {
        int left = Math.max(0, col(Math.min(ax, bx)));
        int right = Math.min(columns - 1, col(Math.max(ax, bx)));
        int near = Math.max(0, row(Math.min(az, bz)));
        int far = Math.min(rows - 1, row(Math.max(az, bz)));
        int visit = scratch.begin(source.length);
        int[] visited = scratch.visited;
        for (int iz = near; iz <= far; iz++) for (int ix = left; ix <= right; ix++) {
            int cell = iz * columns + ix;
            facesInCell:
            for (int j = starts[cell]; j < starts[cell + 1]; j++) {
                int i = members[j];
                if (visited[i / 9] == visit) continue;
                visited[i / 9] = visit;
                double x = faces[i], y = faces[i + 1], z = faces[i + 2];
                double ux = faces[i + 3] - x, uy = faces[i + 4] - y, uz = faces[i + 5] - z;
                double vx = faces[i + 6] - x, vy = faces[i + 7] - y, vz = faces[i + 8] - z;
                double det = ux * vz - uz * vx;
                if (Math.abs(det) < 1e-12) continue;
                double ua = ((ax - x) * vz - (az - z) * vx) / det;
                double va = (ux * (az - z) - uz * (ax - x)) / det;
                double ub = ((bx - x) * vz - (bz - z) * vx) / det;
                double vb = (ux * (bz - z) - uz * (bx - x)) / det;
                double start = 0, end = 1;
                for (int k = 0; k < 3; k++) {
                    double from = k == 0 ? ua : k == 1 ? va : 1 - ua - va;
                    double to = k == 0 ? ub : k == 1 ? vb : 1 - ub - vb;
                    if (from < 0 && to < 0) continue facesInCell;
                    if (from < 0) start = Math.max(start, from / (from - to));
                    if (to < 0) end = Math.min(end, from / (from - to));
                }
                if (end < start) continue;
                double h = y + ua * uy + va * vy - ay;
                double slope = y + ub * uy + vb * vy - by - h;
                double first = h + start * slope, last = h + end * slope;
                range.low = Math.min(range.low, Math.min(first, last));
                range.high = Math.max(range.high, Math.max(first, last));
            }
        }
    }

    /** Which side of the reference plane must be free of triangles. */
    public enum Side { ABOVE, BELOW }

    /**
     * Tests the square against the given side of a plane. At horizontal offset (u,v)
     * the allowed intrusion is tolerance + rise * max(abs(u), abs(v)). Use zero rise
     * for a flat base or positive rise for a tapered volume. If requireCorners is true,
     * every corner must be over a triangle. Interior holes do not imply contact.
     */
    public boolean clearsPlane(double x, double z, double y, double gx, double gz, double radius, double rise,
            Side clearSide, double tolerance, boolean requireCorners, Scratch scratch) {
        checkSquare(x, z, radius);
        if (rise < 0 || !Double.isFinite(rise) || tolerance < 0 || !Double.isFinite(tolerance))
            throw new IllegalArgumentException("Expected non-negative rise and tolerance");
        int side = Objects.requireNonNull(clearSide) == Side.ABOVE ? 1 : -1;
        int left = Math.max(0, col(x - radius)), right = Math.min(columns - 1, col(x + radius));
        int near = Math.max(0, row(z - radius)), far = Math.min(rows - 1, row(z + radius));
        if (left > right || near > far) return !requireCorners;
        if (rise > 0 && sample(x, z, Double.POSITIVE_INFINITY, null, side) - side * y > tolerance) return false;
        int visit = scratch.begin(source.length);
        int[] visited = scratch.visited;
        for (int iz = near; iz <= far; iz++) for (int ix = left; ix <= right; ix++) {
            int cell = iz * columns + ix;
            for (int j = starts[cell]; j < starts[cell + 1]; j++) {
                int i = members[j], face = i / 9;
                if (visited[face] == visit) continue;
                visited[face] = visit;
                double ax = faces[i] - x, az = faces[i + 2] - z, bx = faces[i + 3] - x, bz = faces[i + 5] - z;
                double cx = faces[i + 6] - x, cz = faces[i + 8] - z;
                if (Math.min(ax, Math.min(bx, cx)) > radius || Math.max(ax, Math.max(bx, cx)) < -radius
                        || Math.min(az, Math.min(bz, cz)) > radius || Math.max(az, Math.max(bz, cz)) < -radius) continue;
                double a = side * (faces[i + 1] - y - gx * ax - gz * az);
                double b = side * (faces[i + 4] - y - gx * bx - gz * bz);
                double c = side * (faces[i + 7] - y - gx * cx - gz * cz);
                if (Math.max(a, Math.max(b, c)) <= tolerance) continue;
                if (!clearEdge(ax, az, a, bx, bz, b, radius, rise, tolerance)
                        || !clearEdge(bx, bz, b, cx, cz, c, radius, rise, tolerance)
                        || !clearEdge(cx, cz, c, ax, az, a, radius, rise, tolerance)) return false;
            }
        }
        // A large face can cover the footprint without an edge crossing any corner.
        for (int iz = -1; iz <= 1; iz += 2) for (int ix = -1; ix <= 1; ix += 2) {
            double dx = ix * radius, dz = iz * radius;
            double h = sample(x + dx, z + dz, Double.POSITIVE_INFINITY, null, side);
            if (requireCorners && h == Double.NEGATIVE_INFINITY) return false;
            if (h - side * (y + gx * dx + gz * dz) > rise * radius + tolerance) return false;
        }
        return true;
    }

    private static boolean clearEdge(double x, double z, double h, double bx, double bz, double bh, double r, double rise, double tolerance) {
        if (Math.max(h, bh) <= tolerance) return true;
        double dx = bx - x, dz = bz - z, dh = bh - h;
        return clearAt(0, x, z, h, dx, dz, dh, r, rise, tolerance)
                && clearAt(1, x, z, h, dx, dz, dh, r, rise, tolerance)
                && clearAt((r - x) / dx, x, z, h, dx, dz, dh, r, rise, tolerance)
                && clearAt((-r - x) / dx, x, z, h, dx, dz, dh, r, rise, tolerance)
                && clearAt((r - z) / dz, x, z, h, dx, dz, dh, r, rise, tolerance)
                && clearAt((-r - z) / dz, x, z, h, dx, dz, dh, r, rise, tolerance)
                && clearAt((z - x) / (dx - dz), x, z, h, dx, dz, dh, r, rise, tolerance)
                && clearAt((-z - x) / (dx + dz), x, z, h, dx, dz, dh, r, rise, tolerance);
    }

    private static boolean clearAt(double t, double x, double z, double h, double dx, double dz, double dh, double r, double rise, double tolerance) {
        if (!(t >= 0 && t <= 1)) return true;
        double extent = Math.max(Math.abs(x + t * dx), Math.abs(z + t * dz));
        return extent > r + EDGE_EPSILON || h + t * dh <= rise * extent + tolerance;
    }

}
