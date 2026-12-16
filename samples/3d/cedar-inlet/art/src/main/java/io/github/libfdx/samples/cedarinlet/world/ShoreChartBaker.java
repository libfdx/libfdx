package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.world.SceneryMesh.Point;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;

/** Fit continuous, metre-scaled coordinates for the shingle scan on both islands. */
public final class ShoreChartBaker {
    private record Edge(Node other, double weight) {}

    private static final class Node {
        final Point p;
        final ArrayList<Edge> neighbours = new ArrayList<>(12);
        double sx, sz, sum, u, v;

        Node(Point p) {
            this.p = p;
        }

        void fit() {
            if (sum == 0) return;
            double x = sx, z = sz;
            for (int i = 0; i < neighbours.size(); i++) {
                var edge = neighbours.get(i);
                x += edge.weight * edge.other.u;
                z += edge.weight * edge.other.v;
            }
            u = x / sum;
            v = z / sum;
        }

    }

    public static void main(String[] args) throws IOException {
        var mesh = new SceneryMesh();
        // A rim may repeat the first row. Both copies must have the same coordinates.
        var points = new HashMap<Point, Node>();
        var order = new ArrayList<Node>();
        mesh.shingle = p -> {
            order.add(points.computeIfAbsent(p, Node::new));
            return 0;
        };
        NorthShore.surface(mesh);
        new AlpineShore(mesh, null).groundSurface();
        float[] data = mesh.copyVertices();
        int stride = SceneryMesh.FLOATS;
        for (int i = 0; i < data.length; i += 3 * stride) {
            triangle(site(points, data, i), site(points, data, i + stride), site(points, data, i + 2 * stride));
        }
        // Relax the edge differences in construction order for a deterministic least-squares fit.
        for (int pass = 0; pass < 256; pass++)
            for (var node : order) node.fit();

        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(Path.of(args[0]))))) {
            out.writeInt(ShoreChart.MAGIC);
            out.writeInt(order.size());
            for (var node : order) {
                out.writeShort(pack(node.u * ShoreChart.UNITS));
                out.writeShort(pack(node.v * ShoreChart.UNITS));
            }
        }
    }

    private static Node site(HashMap<Point, Node> points, float[] data, int at) {
        return points.get(new Point(data[at], data[at + 1], data[at + 2]));
    }

    private static int pack(double value) {
        long n = Math.round(value);
        if (!Double.isFinite(value) || n < Short.MIN_VALUE || n > Short.MAX_VALUE)
            throw new IllegalArgumentException("Shingle offset outside packed range");
        return (int) n;
    }

    private static void triangle(Node a, Node b, Node c) {
        var ab = b.p.minus(a.p);
        var ac = c.p.minus(a.p);
        double det = ab.x() * ac.z() - ab.z() * ac.x();
        if (Math.abs(det) < 1e-9) return;
        double gx = (ab.y() * ac.z() - ab.z() * ac.y()) / det;
        double gz = (ab.x() * ac.y() - ab.y() * ac.x()) / det;
        double length = Math.sqrt(1 + gx * gx + gz * gz);
        // Rotate this plane to horizontal about a contour line. Each edge gains
        // its rise times (gx,gz)/(1+length). Deep and high faces use other scans.
        double height = Math.abs((a.p.y() + b.p.y() + c.p.y()) / 3.);
        double margin = Math.clamp((3 - height) / 1.6, 0., 1.);
        double factor = margin * margin * (3 - 2 * margin) / (1 + length);
        double area = Math.abs(det) * length;
        edge(a, b, area, factor * gx, factor * gz);
        edge(b, c, area, factor * gx, factor * gz);
        edge(c, a, area, factor * gx, factor * gz);
    }

    private static void edge(Node a, Node b, double area, double gx, double gz) {
        var delta = b.p.minus(a.p);
        double x = delta.x(), y = delta.y(), z = delta.z();
        // Compare strain per metre and weight by surface area. Long diagonals
        // should have no more influence than the two sides of their quad.
        double w = area / (x * x + z * z + y * y);
        a.neighbours.add(new Edge(b, w));
        b.neighbours.add(new Edge(a, w));
        a.sum += w;
        b.sum += w;
        a.sx -= w * y * gx;
        b.sx += w * y * gx;
        a.sz -= w * y * gz;
        b.sz += w * y * gz;
    }

}
