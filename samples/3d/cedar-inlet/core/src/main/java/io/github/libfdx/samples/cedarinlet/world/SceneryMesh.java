package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Builds the static shoreline once. Surface coordinates are in repeats of the material. */
public final class SceneryMesh {
    public static final int CEDAR = 0,
            SHAKES = 1,
            EARTH = 2,
            GRANITE = 3,
            PINE = 4,
            HORIZON = 5,
            WATER = 6,
            HULL = 7,
            GLASS = 8,
            GRASS = 9,
            END_GRAIN = 10,
            CANOE_WOOD = 11,
            DOCK_WOOD = 15,
            MOSS_STONE = 16,
            FOREST_SOIL = 17,
            WEATHERED_SHAKE = 18,
            METAL = 22,
            PADDLE = 23;
    public static final int FLOATS = 12;
    public static final int VERTEX_BYTES = 28;
    public static final int WHITE = 0xffffff;
    private float[] data = new float[32768];
    private int used;

    public record Point(float x, float y, float z) {
        public Point add(Point v) {
            return p(x + v.x, y + v.y, z + v.z);
        }

        public Point minus(Point v) {
            return p(x - v.x, y - v.y, z - v.z);
        }

        public Point times(double k) {
            return p(x * k, y * k, z * k);
        }

        public Point cross(Point v) {
            return p(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x);
        }

        float length() {
            return (float) Math.sqrt(x * x + y * y + z * z);
        }

        public Point unit() {
            return times(1.0 / Math.max(.00001f, length()));
        }
    }

    public static Point p(double x, double y, double z) {
        return new Point((float) x, (float) y, (float) z);
    }

    public void survey(LakeTerrain terrain, int first, boolean local) {
        terrain.bake(data, first, count(), local);
    }

    public void surveyObstacle(LakeTerrain terrain, ForestStands.Cover cover, int first) {
        terrain.prototype(cover, data, first, count());
    }

    void tagCover(int first) {
        for (int i = first * FLOATS + 8; i < used; i += FLOATS)
            data[i] = data[i] == GRASS ? 38 : 39;
    }

    /** Partition opaque wood from alpha-tested needles without splitting triangles. */
    public int partitionNeedles(int first) {
        int wood = first;
        for (int i = first; i < count(); i += 3) {
            float material = data[i * FLOATS + 8];
            if (material == PINE || material == 31) continue;
            if (wood != i) {
                for (int j = 0; j < 3 * FLOATS; j++) {
                    float old = data[wood * FLOATS + j];
                    data[wood * FLOATS + j] = data[i * FLOATS + j];
                    data[i * FLOATS + j] = old;
                }
            }
            wood += 3;
        }
        return wood;
    }

    void tagInstancedFir(int start) {
        for (int p = start * FLOATS + 8; p < used; p += FLOATS) data[p] = data[p] == PINE ? 31 : 32;
    }

    public float[] copyVertices() {
        return Arrays.copyOf(data, used);
    }

    public int count() {
        return used / FLOATS;
    }

    void place(int first, double pivotX, double pivotZ, double x, double z, double yaw) {
        double c = Math.cos(yaw), s = Math.sin(yaw);
        for (int i = first * FLOATS; i < used; i += FLOATS) {
            double px = data[i] - pivotX, pz = data[i + 2] - pivotZ;
            data[i] = (float) (x + c * px + s * pz);
            data[i + 2] = (float) (z - s * px + c * pz);
            double nx = data[i + 3], nz = data[i + 5];
            data[i + 3] = (float) (c * nx + s * nz);
            data[i + 5] = (float) (-s * nx + c * nz);
        }
    }

    // Group static triangles once using an in-place counting sort. Separate ranges keep their
    // material bindings.
    public SceneryCells cells(int begin, int end, int metres) {
        return new SceneryCells(data, begin, end, metres);
    }

    /** A shared prototype is indexed once, independently of its placements and camera. */
    public record Indexed(Buffer vertices, Buffer indices, int count)
            implements io.github.libfdx.core.Disposable {
        public void draw(io.github.libfdx.graphics.RenderPass pass, Buffer placement, int instances) {
            pass.setVertexBuffer(vertices);
            pass.setVertexBuffer(1, placement);
            pass.setIndexBuffer(indices);
            pass.drawIndexed(count, instances, 0, 0, 0);
        }

        @Override
        public boolean isDisposed() {
            return vertices.isDisposed();
        }

        @Override
        public void dispose() {
            indices.dispose();
            vertices.dispose();
        }
    }

    public Indexed extract(GraphicsDevice device, int first) {
        int length = count() - first;
        if (length == 0) return null;
        int[] table = new int[Integer.highestOneBit(length) * 4], ids = new int[length];
        var unique =
                ByteBuffer.allocateDirect(length * VERTEX_BYTES).order(ByteOrder.nativeOrder());
        var indices = ByteBuffer.allocateDirect(length * 2).order(ByteOrder.nativeOrder());
        int next = 0;
        for (int i = 0; i < length; i++) {
            int at = (first + i) * FLOATS, hash = 1;
            for (int k = 0; k < FLOATS; k++) hash = hash * 31 + Float.floatToIntBits(data[at + k]);
            int slot = (hash ^ (hash >>> 16)) & (table.length - 1);
            while (table[slot] != 0) {
                int other = (first + table[slot] - 1) * FLOATS;
                if (Arrays.equals(data, at, at + FLOATS, data, other, other + FLOATS)) break;
                slot = (slot + 1) & (table.length - 1);
            }
            if (table[slot] == 0) {
                if (next >= 65536)
                    throw new IllegalStateException("Prototype exceeds 16-bit indices");
                table[slot] = i + 1;
                ids[i] = next++;
                packVertex(unique, at);
            }
            indices.putShort((short) ids[table[slot] - 1]);
        }
        unique.flip();
        indices.flip();
        Buffer v =
                device.createBuffer(
                        BufferDescriptor.staticVertex("Shore prototype", unique.remaining()));
        Buffer index = null;
        try {
            index =
                    device.createBuffer(
                            BufferDescriptor.staticIndex("Shore triangles", indices.remaining()));
            device.writeBuffer(v, unique);
            device.writeBuffer(index, indices);
            used = first * FLOATS;
            return new Indexed(v, index, length);
        } catch (RuntimeException | Error e) {
            v.dispose();
            if (index != null) index.dispose();
            throw e;
        }
    }

    // Positions and UVs remain floats. Octahedral 16+16 normals preserve fine specular detail.
    private void packVertex(ByteBuffer dst, int at) {
        dst.putFloat(data[at]).putFloat(data[at + 1]).putFloat(data[at + 2]);
        float x = data[at + 3], y = data[at + 4], z = data[at + 5];
        float scale = Math.abs(x) + Math.abs(y) + Math.abs(z);
        if (scale > 0) {
            x /= scale;
            y /= scale;
        }
        if (z < 0) {
            float oldX = x;
            x = Math.copySign(1 - Math.abs(y), x);
            y = Math.copySign(1 - Math.abs(oldX), y);
        }
        int u = Math.round((x * .5f + .5f) * 65535), v = Math.round((y * .5f + .5f) * 65535);
        dst.put((byte) (u >>> 8)).put((byte) u).put((byte) (v >>> 8)).put((byte) v);
        dst.putFloat(data[at + 6]).putFloat(data[at + 7]);
        dst.put((byte) Math.round(data[at + 9] * 255))
                .put((byte) Math.round(data[at + 10] * 255))
                .put((byte) Math.round(data[at + 11] * 255))
                .put((byte) data[at + 8]);
    }

    public Buffer upload(GraphicsDevice device) {
        var bytes =
                ByteBuffer.allocateDirect(count() * VERTEX_BYTES).order(ByteOrder.nativeOrder());
        for (int i = 0; i < used; i += FLOATS) packVertex(bytes, i);
        bytes.flip();
        Buffer result =
                device.createBuffer(
                        BufferDescriptor.staticVertex("Cedar Inlet geometry", bytes.capacity()));
        try {
            device.writeBuffer(result, bytes);
            return result;
        } catch (RuntimeException | Error failure) {
            result.dispose();
            throw failure;
        }
    }

    public void vertex(Point point, Point normal, double u, double v, int material, int tint) {
        if (used + FLOATS > data.length) data = Arrays.copyOf(data, data.length * 2);
        data[used++] = point.x;
        data[used++] = point.y;
        data[used++] = point.z;
        data[used++] = normal.x;
        data[used++] = normal.y;
        data[used++] = normal.z;
        data[used++] = (float) u;
        data[used++] = (float) v;
        data[used++] = material;
        data[used++] = (tint >> 16 & 255) / 255f;
        data[used++] = (tint >> 8 & 255) / 255f;
        data[used++] = (tint & 255) / 255f;
    }

    public void quad(Point a, Point b, Point c, Point d, int mat, int color, double u, double v) {
        Point n = b.minus(a).cross(d.minus(a)).unit();
        double offset = mat == SHAKES ? a.z * .217 + a.x * .671 : 0;
        double row = 0;
        if (mat == CEDAR || mat == DOCK_WOOD) {
            // Each scanned strip represents four metres along the fibre and 25 cm across it.
            if (d.minus(a).length() > b.minus(a).length()) {
                Point first = a;
                a = b;
                b = c;
                c = d;
                d = first;
            }
            u = b.minus(a).length() / 4.;
            v = Math.min(.985, d.minus(a).length() / .25);
            int grain =
                    Math.round(a.z * 100) * 19349663
                            ^ Math.round(a.x * 100) * 73856093
                            ^ Math.round(a.y * 100) * 83492791;
            row = (grain >>> 16) & 3;
            offset = (grain & 65535) / 65536.;
        }
        vertex(a, n, offset, row, mat, color);
        vertex(b, n, offset + u, row, mat, color);
        vertex(c, n, offset + u, row + v, mat, color);
        vertex(a, n, offset, row, mat, color);
        vertex(c, n, offset + u, row + v, mat, color);
        vertex(d, n, offset, row + v, mat, color);
    }

    public void box(double x, double y, double z, double w, double h, double d, int mat, int tint) {
        Point a = p(x, y, z), b = p(x + w, y, z), c = p(x + w, y + h, z), e = p(x, y + h, z);
        Point shift = p(0, 0, d),
                f = a.add(shift),
                g = b.add(shift),
                j = c.add(shift),
                k = e.add(shift);
        quad(f, g, j, k, mat, tint, w / 2, h / 1.4);
        quad(b, a, e, c, mat, tint, w / 2, h / 1.4);
        quad(g, b, c, j, mat, tint, d / 2, h / 1.4);
        quad(a, f, k, e, mat, tint, d / 2, h / 1.4);
        quad(k, j, c, e, mat, tint, w / 2, d / 1.4);
        quad(a, b, g, f, mat, tint, w / 2, d / 1.4);
    }

    void board(Point a, Point b, Point c, Point d, double depth, int tint) {
        Point down = p(0, -depth, 0);
        quad(a, b, c, d, DOCK_WOOD, tint, b.minus(a).length() / 2.4, .85);
        Point[] corners = {a, b, c, d};
        for (int i = 0; i < 4; i++) {
            Point u = corners[i], v = corners[(i + 1) % 4];
            quad(v, u, u.add(down), v.add(down), DOCK_WOOD, tint, u.minus(v).length() / 2.4, .20);
        }
        quad(
                d.add(down),
                c.add(down),
                b.add(down),
                a.add(down),
                DOCK_WOOD,
                tint,
                b.minus(a).length() / 2.4,
                .80);
    }

    void prism(Point a, Point b, double width, double height, int mat, int tint) {
        Point along = b.minus(a).unit(),
                side = p(-along.z(), 0, along.x()).unit().times(width * .5);
        Point up = side.unit().cross(along).times(height * .5);
        Point[] ring = {side.add(up), up.minus(side), side.add(up).times(-1), side.minus(up)};
        for (int i = 0; i < 4; i++) {
            Point u = ring[i], v = ring[(i + 1) % 4];
            quad(a.add(u), b.add(u), b.add(v), a.add(v), mat, tint, b.minus(a).length() / 2.4, .65);
        }
        quad(a.add(ring[0]), a.add(ring[1]), a.add(ring[2]), a.add(ring[3]), mat, tint, .1, .7);
        quad(b.add(ring[3]), b.add(ring[2]), b.add(ring[1]), b.add(ring[0]), mat, tint, .1, .7);
    }

    private static int timberRow(Point a) {
        return Math.floorMod((int) Math.floor(a.x * 19 + a.y * 57 + a.z * 17), 4);
    }

    public void timber(Point a, Point b, double r, int sides, int mat, int tint) {
        taperedTimber(a, b, r, r, sides, mat, tint);
    }

    // The root is embedded in the trunk. Both spans share a bark ring at the bend;
    // the only exposed cut surface is the end of the branch.
    void branch(Point root, Point elbow, Point tip, double rootRadius, double jointRadius,
                double tipRadius, int sides, int mat, int tint) {
        Point lower = elbow.minus(root).unit(), upper = tip.minus(elbow).unit();
        Point tangent = lower.add(upper).unit();
        Point side = tangent.cross(p(0, 1, 0)).unit();
        Point[] centres = {root, elbow, tip};
        Point[] axes = {lower, tangent, upper};
        double[] radii = {rootRadius, jointRadius, tipRadius};
        double u = .38 * Math.sin(1.73 * root.y + 1.1 * root.z);
        double v = .5 * Math.cos(root.x * .7 + root.y * 2.1);
        double jointU = u + elbow.minus(root).length() / 2.4;
        double[] us = {u, jointU, jointU + tip.minus(elbow).length() / 2.4};
        Point[][] ring = new Point[3][sides], normals = new Point[3][sides];
        for (int j = 0; j < 3; j++) {
            Point up = axes[j].cross(side).unit(), right = up.cross(axes[j]);
            for (int i = 0; i < sides; i++) {
                double angle = 2 * Math.PI * i / sides;
                normals[j][i] = right.times(Math.cos(angle)).add(up.times(Math.sin(angle)));
                ring[j][i] = centres[j].add(normals[j][i].times(radii[j]));
            }
        }
        for (int i = 0; i < sides; i++) {
            int next = (i + 1) % sides;
            double va = v + .986 * i / sides, vb = v + .986 * (i + 1) / sides;
            for (int j = 0; j < 2; j++) {
                vertex(ring[j][i], normals[j][i], us[j], va, mat, tint);
                vertex(ring[j][next], normals[j][next], us[j], vb, mat, tint);
                vertex(ring[j+1][next], normals[j+1][next], us[j+1], vb, mat, tint);
                vertex(ring[j][i], normals[j][i], us[j], va, mat, tint);
                vertex(ring[j+1][next], normals[j+1][next], us[j+1], vb, mat, tint);
                vertex(ring[j+1][i], normals[j+1][i], us[j+1], va, mat, tint);
            }
            vertex(tip, upper, us[2], v, mat, tint);
            vertex(ring[2][i], upper, us[2], va, mat, tint);
            vertex(ring[2][next], upper, us[2], vb, mat, tint);
        }
    }

    public void taperedTimber(Point a, Point b, double r, double endRadius, int sides, int mat, int tint) {
        Point axis = b.minus(a).unit();
        Point side = axis.cross(Math.abs(axis.y) < .85 ? p(0, 1, 0) : p(1, 0, 0)).unit();
        Point up = axis.cross(side);
        double length = b.minus(a).length();
        double u = .38 * Math.sin(1.73 * a.y + 1.1 * a.z),
                offset =
                        mat == CEDAR || mat == DOCK_WOOD
                                ? timberRow(a)
                                : .50 * Math.cos(a.x * .7 + a.y * 2.1);
        for (int i = 0; i < sides; i++) {
            double t = 2 * Math.PI * i / sides, s = 2 * Math.PI * (i + 1) / sides;
            Point n = side.times(Math.cos(t)).add(up.times(Math.sin(t)));
            Point m = side.times(Math.cos(s)).add(up.times(Math.sin(s)));
            Point a0 = a.add(n.times(r)),
                    a1 = a.add(m.times(r)),
                    b0 = b.add(n.times(endRadius)),
                    b1 = b.add(m.times(endRadius));
            double v0 = offset + .986 * i / sides, v1 = offset + .986 * (i + 1) / sides;
            vertex(a0, n, u, v0, mat, tint);
            vertex(a1, m, u, v1, mat, tint);
            vertex(b1, m, u + length / 2.4, v1, mat, tint);
            vertex(a0, n, u, v0, mat, tint);
            vertex(b1, m, u + length / 2.4, v1, mat, tint);
            vertex(b0, n, u + length / 2.4, v0, mat, tint);
            int end = mat == CEDAR ? END_GRAIN : mat;
            vertex(a, axis.times(-1), .5, .5, end, tint);
            vertex(a1, axis.times(-1), .5 + .5 * Math.cos(s), .5 + .5 * Math.sin(s), end, tint);
            vertex(a0, axis.times(-1), .5 + .5 * Math.cos(t), .5 + .5 * Math.sin(t), end, tint);
            vertex(b, axis, .5, .5, end, tint);
            vertex(b0, axis, .5 + .5 * Math.cos(t), .5 + .5 * Math.sin(t), end, tint);
            vertex(b1, axis, .5 + .5 * Math.cos(s), .5 + .5 * Math.sin(s), end, tint);
        }
    }

}
