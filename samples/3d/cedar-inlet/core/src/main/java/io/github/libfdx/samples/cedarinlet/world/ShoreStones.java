package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import io.github.libfdx.graphics.g3d.GlbGeometry;

/** Normalized photogrammetry meshes. Every placement retains the UVs of the scanned surface. */
public final class ShoreStones {
    private record Vertex(Point offset, Point normal, double u, double v) {}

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
        for (int shape = 0; shape < stones.length; shape++) {
            int level = (shape / count() + 1) % 3;
            int rock = 1 + shape % count();
            var scan = new ModelGeometry(scene, "rock-" + (rock < 10 ? "0" : "") + rock + "-" + level);
            var vertices = stones[shape] = new Vertex[scan.triangles.cornerCount()];
            var shared = new Vertex[scan.triangles.vertexCount()];
            for (int i = 0; i < vertices.length; i++) {
                int id = scan.triangles.index(i);
                if (shared[id] == null) shared[id] = new Vertex(scan.position(id), scan.normal(id),
                        scan.uv.get(id, 0), scan.uv.get(id, 1));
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

    /** Embed a glacial erratic in the sloping point. Loose cobbles still use the flat contact fitter. */
    void outcrop(int shape, Point root, float size, double yaw) {
        LakeTerrain lake = terrain();
        double x = root.x(), z = root.z();
        double gx = Math.rint((lake.plantingHeight(x + size, z) - lake.plantingHeight(x - size, z)) * 256 / size) / 512.;
        double gz = Math.rint((lake.plantingHeight(x, z + size) - lake.plantingHeight(x, z - size)) * 256 / size) / 512.;
        if (gx * gx + gz * gz > 1.5) return;
        for (double depth = .11; depth < .40; depth += .12) {
            double y = root.y() - depth * size;
            if (lake.buriedOnPoint(x, z, y, gx, gz, BasinTalus.RADIUS * size)) {
                forest.placeFittedStone(shape, p(x, y, z), size, yaw, new double[]{gx, gz});
                return;
            }
        }
    }

    void place(int shape, Point base, double radius, double angle) {
        forest.placeStone(shape, base, radius, -angle);
    }

    // Keep the authored boulder at its full size on the uneven bank. One translation must clear
    // the actual triangles of all three meshes. Only the seven fixed landmarks need this search.
    void placeLandmark(int shape, Point base, double radius, double angle) {
        LakeTerrain lake = terrain();
        float scale = (float) radius;
        double x = base.x(), z = base.z(), yaw = -angle;
        double[] grade = new double[2];
        grade[0] = Math.rint((lake.plantingHeight(x + scale, z) - lake.plantingHeight(x - scale, z)) * 256 / scale) / 512.;
        grade[1] = Math.rint((lake.plantingHeight(x, z + scale) - lake.plantingHeight(x, z - scale)) * 256 / scale) / 512.;
        if (Math.hypot(grade[0], grade[1]) > 1.95) return;
        double[] poly = new double[18], scratch = new double[18];
        double cs = Math.cos(yaw), sn = Math.sin(yaw), height = Double.NEGATIVE_INFINITY;
        for (int level = 0; level < 3; level++) {
            Vertex[] vertices = stones[shape + level * count()];
            for (int i = 0; i < vertices.length; i += 3) {
                Point a = onBank(vertices[i].offset, base, scale, cs, sn, grade);
                Point b = onBank(vertices[i+1].offset, base, scale, cs, sn, grade);
                Point c = onBank(vertices[i+2].offset, base, scale, cs, sn, grade);
                height = lake.contactHeight(a, b, c, height, poly, scratch);
            }
        }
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
                    WHITE);
        }
    }

}
