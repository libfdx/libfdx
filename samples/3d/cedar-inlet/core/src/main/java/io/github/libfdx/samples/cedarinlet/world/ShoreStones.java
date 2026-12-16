package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import io.github.libfdx.graphics.g3d.GlbGeometry;

/** Normalized photogrammetry meshes. Every placement retains the UVs of the scanned surface. */
public final class ShoreStones {
    private record Vertex(Point offset, Point normal, double u, double v, int distant) {}

    private final Vertex[][] stones;
    private final ForestStands forest;

    private final ModelGeometry driftwood;

    public ShoreStones(byte[] asset, byte[] driftwood, ForestStands forest) {
        this.driftwood = new ModelGeometry(new GlbGeometry(driftwood), "driftwood");
        this.forest = forest;
        var scene = new GlbGeometry(asset);
        if (scene.meshCount() == 0 || scene.meshCount() % 3 != 0)
            throw new IllegalArgumentException("Expected three LODs for each shore stone");
        stones = new Vertex[scene.meshCount()][];
        // Placement IDs refer to medium, distant and then close scans.
        // Load the distant scans before their corresponding medium scans.
        for (int shape = stones.length - 1; shape >= 0; shape--) {
            int level = (shape / count() + 1) % 3;
            int rock = 1 + shape % count();
            var scan = new ModelGeometry(scene, "rock-" + (rock < 10 ? "0" : "") + rock + "-" + level);
            var vertices = stones[shape] = new Vertex[scan.triangles.cornerCount()];
            var shared = new Vertex[scan.triangles.vertexCount()];
            for (int i = 0; i < vertices.length; i++) {
                int id = scan.triangles.index(i);
                if (shared[id] == null) {
                    var p = scan.position(id);
                    int distant = shape < count() ? distantNormal(p, stones[shape + count()]) : WHITE;
                    shared[id] = new Vertex(p, scan.normal(id), scan.uv.get(id, 0), scan.uv.get(id, 1), distant);
                }
                vertices[i] = shared[id];
            }
        }
        forest.surveySolids(this);
    }

    // Exported by the Windfall scene. The survey and both mesh levels share this prototype.
    void windfall(SceneryMesh mesh) {
        var color = driftwood.triangles.attribute("COLOR_0", 3);
        for (int i = 0; i < driftwood.triangles.cornerCount(); i++) {
            int id = driftwood.triangles.index(i);
            int tint = Math.round(color.get(id, 0) * 255) << 16 | Math.round(color.get(id, 1) * 255) << 8
                    | Math.round(color.get(id, 2) * 255);
            mesh.vertex(driftwood.position(id), driftwood.normal(id),
                    driftwood.uv.get(id, 0), driftwood.uv.get(id, 1), BARK, tint);
        }
    }

    LakeTerrain terrain() {
        return forest.terrain;
    }

    int count() {
        return stones.length / 3;
    }

    double radius(int shape) {
        return forest.stoneRadius(shape);
    }

    /** Embed a glacial erratic in a sloping bank. Loose cobbles still use the flat contact fitter. */
    void outcrop(int shape, Point root, float size, double yaw) {
        LakeTerrain lake = terrain();
        double x = root.x(), z = root.z();
        double gx = Math.rint((lake.plantingHeight(x + size, z) - lake.plantingHeight(x - size, z)) * 256 / size) / 512.;
        double gz = Math.rint((lake.plantingHeight(x, z + size) - lake.plantingHeight(x, z - size)) * 256 / size) / 512.;
        if (gx * gx + gz * gz > 1.5) return;
        // Fine shore triangles often break slope just beyond a small scan. Check
        // the envelope of all three actual meshes before sinking it any further.
        boolean island = lake.onStartingIsland(x, z);
        boolean fine = island || NorthShore.riverBank(x, z);
        double radius = size * (fine ? radius(shape) : BasinTalus.RADIUS);
        for (double depth = fine ? .066 : .11; depth < .40; depth += fine ? .070 : .12) {
            double y = root.y() - depth * size;
            if (island ? lake.buriedOnIsland(x, z, y, gx, gz, radius)
                    : lake.buriedOnPoint(x, z, y, gx, gz, radius)) {
                forest.placeFittedStone(shape, p(x, y, z), size, yaw, new double[]{gx, gz});
                return;
            }
        }
    }

    void place(int shape, Point base, double radius, double angle) {
        forest.placeStone(shape, base, radius, -angle);
    }

    // Set all three scans on the same bank. Only their trimmed rims must stay
    // below the surface. Resting on the highest point left the other side open.
    void placeLandmark(int shape, Point base, double radius, double angle) {
        LakeTerrain lake = terrain();
        float scale = (float) radius;
        double x = base.x(), z = base.z(), yaw = -angle;
        double[] grade = new double[2];
        grade[0] = Math.rint((lake.plantingHeight(x + scale, z) - lake.plantingHeight(x - scale, z)) * 256 / scale) / 512.;
        grade[1] = Math.rint((lake.plantingHeight(x, z + scale) - lake.plantingHeight(x, z - scale)) * 256 / scale) / 512.;
        if (Math.hypot(grade[0], grade[1]) > 1.95) return;
        var rim = new SoilSurface.Rim();
        double cs = Math.cos(yaw), sn = Math.sin(yaw);
        for (int level = 0; level < 3; level++) {
            Vertex[] vertices = stones[shape + level * count()];
            for (int i = 0; i < vertices.length; i++) {
                Point a = vertices[i].offset;
                if (a.y() != 0) continue;
                Point b = vertices[i % 3 == 2 ? i - 2 : i + 1].offset;
                if (b.y() != 0) continue;
                lake.fitIslandRim(onBank(a, base, scale, cs, sn, grade), onBank(b, base, scale, cs, sn, grade), rim);
            }
        }
        double height = rim.buriedHeight(scale);
        if (Double.isFinite(height)) forest.placeFittedStone(shape, p(x, height, z), scale, yaw, grade);
    }

    private static Point onBank(Point vertex, Point base, float scale, double cs, double sn, double[] grade) {
        double dx = scale * (cs * vertex.x() - sn * vertex.z()), dz = scale * (sn * vertex.x() + cs * vertex.z());
        return p(base.x() + dx, scale * vertex.y() + grade[0] * dx + grade[1] * dz, base.z() + dz);
    }

    void prototype(SceneryMesh mesh, int shape, boolean close) {
        write(mesh, shape + (close ? 2 * count() : 0), p(0, 0, 0), 1, 0, close ? 35 : 36);
    }

    void distantPrototype(SceneryMesh mesh, int shape) {
        write(mesh, shape + count(), p(0, 0, 0), 1, 0, 36);
    }

    void pebble(SceneryMesh mesh, int shape, Point base, double radius, double angle) {
        write(mesh, shape + (radius < .27 ? count() : 0), base, radius, angle, MOSS_STONE);
    }

    // Project the medium scan onto the reduced surface at load time. Its
    // otherwise unused tint holds the direction used for light and snow
    // near the smallest LOD, with the original normals at closer range.
    private static int distantNormal(Point p, Vertex[] distant) {
        double best = Double.POSITIVE_INFINITY;
        Point result = null;
        for (int i = 0; i < distant.length; i += 3) {
            var a = distant[i];
            var b = distant[i + 1];
            var c = distant[i + 2];
            Point u = b.offset.minus(a.offset), v = c.offset.minus(a.offset), h = p.minus(a.offset);
            double uu = dot(u, u), uv = dot(u, v), vv = dot(v, v);
            double uh = dot(u, h), vh = dot(v, h);
            double det = uu * vv - uv * uv;
            if (det <= 1e-12) continue;
            double y = (uh * vv - vh * uv) / det;
            double z = (vh * uu - uh * uv) / det;
            double x = Math.max(0, 1 - y - z);
            y = Math.max(0, y);
            z = Math.max(0, z);
            double inverse = 1 / (x + y + z);
            y *= inverse;
            z *= inverse;
            double error = dot(h, h) + y * (y * uu - 2 * uh) + z * (z * vv - 2 * vh + 2 * y * uv);
            if (error >= best) continue;
            best = error;
            result = a.normal.times(1 - y - z).add(b.normal.times(y)).add(c.normal.times(z)).unit();
        }
        if (result == null) return WHITE;
        return Math.round(127.5f * (1 + result.x())) << 16 | Math.round(127.5f * (1 + result.y())) << 8
                | Math.round(127.5f * (1 + result.z()));
    }

    private static double dot(Point a, Point b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z();
    }

    private void write(
            SceneryMesh mesh,
            int prototype,
            Point base,
            double radius,
            double angle,
            int material) {
        double cs = Math.cos(angle), sn = Math.sin(angle);
        for (Vertex v : stones[prototype]) {
            Point pos = v.offset, n = v.normal;
            mesh.vertex(
                    base.add(
                            p(cs * pos.x() + sn * pos.z(), pos.y(), cs * pos.z() - sn * pos.x())
                                    .times(radius)),
                    p(cs * n.x() + sn * n.z(), n.y(), cs * n.z() - sn * n.x()),
                    v.u,
                    v.v,
                    material,
                    material == 36 ? v.distant : WHITE);
        }
    }

}
