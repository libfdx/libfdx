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

    void prototype(SceneryMesh mesh, int shape, boolean close) {
        write(mesh, shape + (close ? 2 * count() : 0), p(0, 0, 0), 1, 0, close ? 35 : 36);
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
