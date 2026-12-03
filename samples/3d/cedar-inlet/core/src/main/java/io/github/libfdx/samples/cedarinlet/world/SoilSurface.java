package io.github.libfdx.samples.cedarinlet.world;

import java.util.Arrays;

/** Spatial index of the rendered soil triangles. Structures never become planting surfaces. */
final class SoilSurface {
    private final float[] faces;
    private final int[] starts, members;
    private final int[] visited;
    private int visit;
    private final double x0, z0, step;
    private final int columns, rows;
    private final float[] highest;
    private float top = Float.NEGATIVE_INFINITY;

    static SoilSurface from(float[] vertices, int first, int end, int material, double step) {
        int stride = SceneryMesh.FLOATS, count = 0;
        double minX = Double.POSITIVE_INFINITY, minZ = minX, maxX = -minX, maxZ = -minX;
        for (int i = first * stride; i < end * stride; i += 3 * stride) {
            if (vertices[i + 8] != material) continue;
            count++;
            for (int j = i; j <= i + 2 * stride; j += stride) {
                minX = Math.min(minX, vertices[j]); maxX = Math.max(maxX, vertices[j]);
                minZ = Math.min(minZ, vertices[j + 2]); maxZ = Math.max(maxZ, vertices[j + 2]);
            }
        }
        return count == 0 ? null : new SoilSurface(vertices, first, end, material, count, step, minX, minZ, maxX, maxZ);
    }

    private SoilSurface(float[] data, int first, int end, int material, int count,
            double step, double minX, double minZ, double maxX, double maxZ) {
        this.step = step;
        x0 = minX; z0 = minZ;
        columns = col(maxX) + 1; rows = row(maxZ) + 1;
        starts = new int[columns * rows + 1];
        highest = new float[columns * rows];
        faces = new float[9 * count];
        visited = new int[count];
        int stride = SceneryMesh.FLOATS, face = 0;
        for (int i = first * stride; i < end * stride; i += 3 * stride) {
            if (data[i + 8] != material) continue;
            for (int j = 0; j < 3; j++) System.arraycopy(data, i + j * stride, faces, face + 3 * j, 3);
            bins(face, null);
            face += 9;
        }
        for (int i = 1; i < starts.length; i++) starts[i] += starts[i - 1];
        members = new int[starts[starts.length - 1]];
        int[] next = Arrays.copyOf(starts, starts.length - 1);
        for (int i = 0; i < faces.length; i += 9) bins(i, next);
    }

    private int col(double x) {
        return (int) Math.floor((x - x0) / step);
    }

    private int row(double z) {
        return (int) Math.floor((z - z0) / step);
    }

    private void bins(int i, int[] next) {
        double ax = faces[i], bx = faces[i + 3], cx = faces[i + 6];
        double az = faces[i + 2], bz = faces[i + 5], cz = faces[i + 8];
        int left = col(Math.min(ax, Math.min(bx, cx))), right = col(Math.max(ax, Math.max(bx, cx)));
        int near = row(Math.min(az, Math.min(bz, cz))), far = row(Math.max(az, Math.max(bz, cz)));
        for (int z = near; z <= far; z++) for (int x = left; x <= right; x++) {
            int cell = z * columns + x;
            if (next == null) {
                starts[cell + 1]++;
                float y = Math.max(faces[i+1], Math.max(faces[i+4], faces[i+7]));
                highest[cell] = Math.max(highest[cell], y);
                top = Math.max(top, y);
            } else members[next[cell]++] = i;
        }
    }

    boolean reaches(double x, double z, double radius, double minimum) {
        if (top < minimum) return false;
        int left = Math.max(0, col(x-radius)), right = Math.min(columns-1, col(x+radius));
        int near = Math.max(0, row(z-radius)), far = Math.min(rows-1, row(z+radius));
        for (int iz = near; iz <= far; iz++)
            for (int ix = left; ix <= right; ix++)
                if (highest[iz * columns + ix] >= minimum) return true;
        return false;
    }

    double height(double x, double z) {
        return height(x, z, null);
    }

    double height(double x, double z, double[] plane) {
        int col = col(x), row = row(z);
        if (col < 0 || row < 0 || col >= columns || row >= rows) return -1000;
        int cell = row * columns + col;
        double highestY = -1000;
        for (int j = starts[cell]; j < starts[cell + 1]; j++) {
            int i = members[j];
            double ax = faces[i], az = faces[i + 2], ux = faces[i + 3] - ax, uz = faces[i + 5] - az;
            double vx = faces[i + 6] - ax, vz = faces[i + 8] - az, det = ux * vz - uz * vx;
            if (Math.abs(det) < 1e-12) continue;
            double u = ((x - ax) * vz - (z - az) * vx) / det, v = (ux * (z - az) - uz * (x - ax)) / det;
            if (u >= -.000001 && v >= -.000001 && u + v <= 1.000001) {
                double h = faces[i + 1] + u * (faces[i + 4] - faces[i + 1]) + v * (faces[i + 7] - faces[i + 1]);
                if (h <= highestY) continue;
                highestY = h;
                if (plane != null) {
                    double uy = faces[i + 4] - faces[i + 1], vy = faces[i + 7] - faces[i + 1];
                    plane[0] = (uy * vz - vy * uz) / det;
                    plane[1] = (ux * vy - vx * uy) / det;
                    // A disk of this radius lies entirely on this triangle's plane.
                    plane[2] = Math.abs(det) * Math.min(u / Math.hypot(vx, vz), Math.min(v / Math.hypot(ux, uz),
                            (1 - u - v) / Math.hypot(ux - vx, uz - vz)));
                }
            }
        }
        return highestY;
    }

    // The difference of two planes reaches its maximum at a corner of their clipped polygon.
    // Cover both triangle edges crossing the square and square corners enclosed by a large face.
    double riseAbovePlane(double x, double z, double y, double gx, double gz, double r) {
        int left = Math.max(0, col(x - r)), right = Math.min(columns - 1, col(x + r));
        int near = Math.max(0, row(z - r)), far = Math.min(rows - 1, row(z + r));
        double rise = 0;
        if (left > right || near > far) return rise;
        if (++visit == 0) { Arrays.fill(visited, 0); visit++; }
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
            rise = Math.max(rise, height(x + dx, z + dz) - y - gx * dx - gz * dz);
        }
        return rise;
    }

    // For fixed shoreline landmarks, measure the actual scan against every overlapping soil face.
    // In terrain barycentric coordinates the vertical clearance is linear, even on a near-vertical rock edge.
    double contactHeight(SceneryMesh.Point a, SceneryMesh.Point b, SceneryMesh.Point c, double best,
            double[] poly, double[] scratch) {
        int left = Math.max(0, col(Math.min(a.x(), Math.min(b.x(), c.x()))));
        int right = Math.min(columns - 1, col(Math.max(a.x(), Math.max(b.x(), c.x()))));
        int near = Math.max(0, row(Math.min(a.z(), Math.min(b.z(), c.z()))));
        int far = Math.min(rows - 1, row(Math.max(a.z(), Math.max(b.z(), c.z()))));
        if (left > right || near > far) return best;
        if (++visit == 0) { Arrays.fill(visited, 0); visit++; }
        double bottom = Math.min(a.y(), Math.min(b.y(), c.y()));
        for (int iz = near; iz <= far; iz++) for (int ix = left; ix <= right; ix++) {
            int cell = iz * columns + ix;
            if (highest[cell] - bottom <= best) continue;
            for (int j = starts[cell]; j < starts[cell + 1]; j++) {
                int i = members[j];
                if (visited[i/9] == visit) continue;
                visited[i/9] = visit;
                double x = faces[i], y = faces[i+1], z = faces[i+2];
                double ux = faces[i+3]-x, uy = faces[i+4]-y, uz = faces[i+5]-z;
                double vx = faces[i+6]-x, vy = faces[i+7]-y, vz = faces[i+8]-z;
                double det = ux*vz - uz*vx;
                if (Math.abs(det) < 1e-12 || Math.max(y, Math.max(faces[i+4], faces[i+7])) - bottom <= best) continue;
                for (int k = 0; k < 3; k++) {
                    var point = k == 0 ? a : k == 1 ? b : c;
                    double dx = point.x()-x, dz = point.z()-z;
                    double u = (dx*vz - dz*vx)/det, v = (ux*dz - uz*dx)/det;
                    poly[3*k] = u; poly[3*k+1] = v; poly[3*k+2] = y + u*uy + v*vy - point.y();
                }
                int n = clipFace(poly, 3, scratch, 0);
                n = clipFace(scratch, n, poly, 1);
                n = clipFace(poly, n, scratch, 2);
                for (int k = 0; k < n; k++) best = Math.max(best, scratch[3*k+2]);
            }
        }
        return best;
    }

    private static int clipFace(double[] src, int count, double[] dest, int side) {
        int out = 0;
        for (int i = 0; i < count; i++) {
            int a = 3 * (i == 0 ? count - 1 : i - 1), b = 3*i;
            double da = side < 2 ? src[a+side] : 1 - src[a] - src[a+1];
            double db = side < 2 ? src[b+side] : 1 - src[b] - src[b+1];
            if ((da < 0 && db > 0) || (db < 0 && da > 0)) {
                double t = da / (da - db);
                for (int k = 0; k < 3; k++) dest[out++] = src[a+k] + t*(src[b+k]-src[a+k]);
            }
            if (db >= 0) {
                System.arraycopy(src, b, dest, out, 3);
                out += 3;
            }
        }
        return out / 3;
    }

    // The gathered blades, including their wind travel, stand above a shallow four-sided
    // pyramid from the root. Intersect its footprint with the actual soil triangles. The
    // height difference is linear on either side of each diagonal, so testing the polygon
    // corners also protects the interior between sampled rays on a hummock or a ridge.
    boolean clearsCrown(double x, double z, double y, double gx, double gz, double radius, double rise) {
        return clearsPlane(x, z, y, gx, gz, radius, rise, 1);
    }

    boolean clearsPlane(double x, double z, double y, double gx, double gz, double radius, double rise, int side) {
        int left = Math.max(0, col(x - radius)), right = Math.min(columns - 1, col(x + radius));
        int near = Math.max(0, row(z - radius)), far = Math.min(rows - 1, row(z + radius));
        if (left > right || near > far) return true;
        if (++visit == 0) { Arrays.fill(visited, 0); visit++; }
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
                if (Math.max(a, Math.max(b, c)) <= .00005) continue;
                if (!clearEdge(ax, az, a, bx, bz, b, radius, rise)
                        || !clearEdge(bx, bz, b, cx, cz, c, radius, rise)
                        || !clearEdge(cx, cz, c, ax, az, a, radius, rise)) return false;
            }
        }
        // A large face can cover the footprint without an edge crossing any corner.
        for (int iz = -1; iz <= 1; iz += 2) for (int ix = -1; ix <= 1; ix += 2) {
            double dx = ix * radius, dz = iz * radius;
            if (side * (height(x + dx, z + dz) - y - gx * dx - gz * dz) > rise * radius + .00005) return false;
        }
        return true;
    }

    private static boolean clearEdge(double x, double z, double h, double bx, double bz, double bh, double r, double rise) {
        if (Math.max(h, bh) <= .00005) return true;
        double dx = bx - x, dz = bz - z, dh = bh - h;
        return clearAt(0, x, z, h, dx, dz, dh, r, rise)
                && clearAt(1, x, z, h, dx, dz, dh, r, rise)
                && clearAt((r - x) / dx, x, z, h, dx, dz, dh, r, rise)
                && clearAt((-r - x) / dx, x, z, h, dx, dz, dh, r, rise)
                && clearAt((r - z) / dz, x, z, h, dx, dz, dh, r, rise)
                && clearAt((-r - z) / dz, x, z, h, dx, dz, dh, r, rise)
                && clearAt((z - x) / (dx - dz), x, z, h, dx, dz, dh, r, rise)
                && clearAt((-z - x) / (dx + dz), x, z, h, dx, dz, dh, r, rise);
    }

    private static boolean clearAt(double t, double x, double z, double h, double dx, double dz, double dh, double r, double rise) {
        if (!(t >= 0 && t <= 1)) return true;
        double extent = Math.max(Math.abs(x + t * dx), Math.abs(z + t * dz));
        return extent > r + .000001 || h + t * dh <= rise * extent + .00005;
    }

}
