package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.terrain.TriangleSurface3D;

/** Select only soil and retain Cedar's placement tolerances and off-map fallback. */
final class SoilSurface {
    private final TriangleSurface3D surface;
    private final TriangleSurface3D.Scratch scratch;
    private final TriangleSurface3D.Hit hit = new TriangleSurface3D.Hit();

    static SoilSurface from(float[] vertices, int first, int end, int material, double step) {
        int stride = SceneryMesh.FLOATS, count = 0;
        for (int i = first * stride; i < end * stride; i += 3 * stride) {
            if (vertices[i + 8] == material) count++;
        }
        if (count == 0) return null;
        var builder = new TriangleSurface3D.Builder(count);
        for (int i = first * stride; i < end * stride; i += 3 * stride) {
            if (vertices[i + 8] == material) builder.add(i / (3 * stride), vertices, i, i + stride, i + 2 * stride);
        }
        return new SoilSurface(builder.build(step));
    }

    private SoilSurface(TriangleSurface3D surface) {
        this.surface = surface;
        scratch = surface.newScratch();
    }

    boolean reaches(double x, double z, double radius, double minimum) {
        // At the waterline a neighbouring survey can affect a stone even over a
        // submerged or empty cell. Keep the full footprint fit on that boundary.
        return minimum <= 0 ? surface.overlapsGrid(x, z, radius) : surface.reaches(x, z, radius, minimum);
    }

    double height(double x, double z) {
        return surface.heightOr(x, z, -1000);
    }

    double height(double x, double z, double[] plane) {
        if (plane == null) return height(x, z);
        if (!surface.sampleHighest(x, z, hit)) return -1000;
        plane[0] = hit.dx();
        plane[1] = hit.dz();
        plane[2] = hit.edgeDistance();
        return hit.height();
    }

    double riseAbovePlane(double x, double z, double y, double gx, double gz, double r) {
        return surface.riseAbovePlane(x, z, y, gx, gz, r, scratch);
    }

    static final class Rim {
        final TriangleSurface3D.Range range = new TriangleSurface3D.Range();

        // Keep soil over the deepest dip and hide the straight cut on flat shelves.
        double buriedHeight(double scale) {
            return Math.min(range.minimum() - .025 * scale, range.maximum() - .087 * scale);
        }

    }

    void fitRim(SceneryMesh.Point a, SceneryMesh.Point b, Rim rim) {
        surface.segmentRange(a.x(), a.y(), a.z(), b.x(), b.y(), b.z(), rim.range, scratch);
    }

    boolean clearsCrown(double x, double z, double y, double gx, double gz, double radius, double rise) {
        return clearsPlane(x, z, y, gx, gz, radius, rise, 1);
    }

    boolean clearsPlane(double x, double z, double y, double gx, double gz, double radius, double rise, int side) {
        var direction = side > 0 ? TriangleSurface3D.Side.ABOVE : TriangleSurface3D.Side.BELOW;
        return surface.clearsPlane(x, z, y, gx, gz, radius, rise, direction, .00005, side < 0, scratch);
    }

}
