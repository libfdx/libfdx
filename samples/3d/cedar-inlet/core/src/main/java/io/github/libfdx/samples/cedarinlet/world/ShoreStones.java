package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Normalized photogrammetry meshes. Every placement retains the UVs of the scanned surface. */
public final class ShoreStones {
    private record Vertex(Point offset, Point normal, double u, double v) {}

    private final Vertex[][] stones;
    private final ForestStands forest;

    public ShoreStones(byte[] asset, ForestStands forest) {
        this.forest = forest;
        ByteBuffer bytes = ByteBuffer.wrap(asset).order(ByteOrder.LITTLE_ENDIAN);
        stones = new Vertex[bytes.getInt()][];
        for (int shape = 0; shape < stones.length; shape++) {
            Vertex[] vertices = stones[shape] = new Vertex[bytes.getInt()];
            for (int i = 0; i < vertices.length; i++) {
                Point offset = vector(bytes, 15000);
                Point normal = vector(bytes, 32767);
                vertices[i] =
                        new Vertex(
                                offset,
                                normal,
                                (bytes.getShort() & 65535) / 65535.,
                                (bytes.getShort() & 65535) / 65535.);
            }
        }
        forest.surveySolids(this);
    }

    LakeTerrain terrain() {
        return forest.terrain;
    }

    private static Point vector(ByteBuffer bytes, double scale) {
        return p(bytes.getShort() / scale, bytes.getShort() / scale, bytes.getShort() / scale);
    }

    int count() {
        return stones.length / 3;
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
