package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** Metre-scale trout, swallowtails and mosquitoes. Local +Z points forward. */
final class WildlifeModels {
    private final SceneryMesh m;
    private final int material;

    WildlifeModels(SceneryMesh mesh, int material) {
        m = mesh;
        this.material = material;
    }

    void build(Wildlife.Kind kind) {
        switch (kind) {
            case TROUT -> trout();
            case SWALLOW -> throw new IllegalArgumentException("Birds use the articulated bird meshes");
            case BUTTERFLY -> butterfly();
            case MOSQUITO -> mosquito();
        }
    }

    private void skin(Point p, Point normal, int color) {
        m.vertex(p, normal, p.x(), p.z(), material, color);
    }

    private void face(Point a, Point b, Point c, int color) {
        Point n = b.minus(a).cross(c.minus(a)).unit();
        skin(a, n, color);
        skin(b, n, color);
        skin(c, n, color);
    }

    private Point rounded(
            double x, double y, double z, double rx, double ry, double rz, double lat, double lon) {
        return p(
                x + rx * Math.cos(lat) * Math.cos(lon),
                y + ry * Math.sin(lat),
                z + rz * Math.cos(lat) * Math.sin(lon));
    }

    private void oval(
            double x, double y, double z, double rx, double ry, double rz, int dorsal, int belly) {
        for (int row = 0; row < 8; row++)
            for (int k = 0; k < 14; k++) {
                double lo = Math.PI * (row / 8. - .5),
                        hi = lo + Math.PI / 8,
                        a = k * Math.PI / 7,
                        b = a + Math.PI / 7;
                Point p0 = rounded(x, y, z, rx, ry, rz, lo, a),
                        p1 = rounded(x, y, z, rx, ry, rz, hi, a);
                Point p2 = rounded(x, y, z, rx, ry, rz, hi, b),
                        p3 = rounded(x, y, z, rx, ry, rz, lo, b);
                for (Point v : new Point[] {p0, p1, p2, p0, p2, p3}) {
                    Point n =
                            p(
                                            (v.x() - x) / (rx * rx),
                                            (v.y() - y) / (ry * ry),
                                            (v.z() - z) / (rz * rz))
                                    .unit();
                    double t = Math.clamp((v.y() - y) / ry + .55, 0., 1.);
                    skin(v, n, mix(belly, dorsal, t));
                }
            }
    }

    private static int mix(int a, int b, double t) {
        int rgb = 0;
        for (int i = 0; i <= 16; i += 8)
            rgb |= (int) (((a >> i) & 255) * (1 - t) + ((b >> i) & 255) * t) << i;
        return rgb;
    }

    // Cambered, two-sided fins and wings with distinct upper/lower colour.
    private void membrane(
            Point root, Point tip, Point trailing, Point inner, double rise, int upper, int lower) {
        Point center = root.add(tip).add(trailing).add(inner).times(.25).add(p(0, rise, 0));
        Point[] edge = {root, tip, trailing, inner};
        for (int k = 0; k < 4; k++) {
            Point a = edge[k], b = edge[(k + 1) % 4];
            if (b.minus(a).cross(center.minus(a)).y() < 0) {
                Point tmp = a;
                a = b;
                b = tmp;
            }
            Point n = b.minus(a).cross(center.minus(a)).unit();
            skin(a, n, mix(upper, lower, .22));
            skin(b, n, mix(upper, lower, .32));
            skin(center, n, upper);
        }
    }

    private void trout() {
        oval(0, 0, 0, .060, .091, .235, 0x546c52, 0xcfd9bd);
        oval(0, -.006, .166, .052, .062, .095, 0x687a63, 0xd2d6ba);
        oval(0, .001, -.193, .029, .041, .09, 0x657c62, 0xb4c5ad);
        Point root = p(0, 0, -.22);
        face(root, p(.003, .097, -.337), p(.006, 0, -.30), 0x6b7966);
        face(root, p(.006, 0, -.30), p(.003, -.086, -.337), 0x758372);
        face(p(0, .063, .012), p(0, .153, -.083), p(0, .063, -.112), 0x6d7b61);
        for (int side : new int[] {-1, 1}) {
            oval(.043 * side, .012, .206, .014, .013, .013, 0xe1cb80, 0x8d865b);
            oval(.054 * side, .014, .207, .006, .008, .008, 0x151d19, 0x142020);
            membrane(
                    p(.04 * side, -.018, .093),
                    p(.108 * side, -.062, .006),
                    p(.085 * side, -.063, -.024),
                    p(.044 * side, -.038, .036),
                    .005,
                    0x929b78,
                    0xb2b492);
        }
    }

    private void butterfly() {
        oval(0, 0, 0, .0026, .0027, .015, 0x413b2f, 0x877352);
        for (int s : new int[] {-1, 1}) {
            Point root = p(.002 * s, 0, .008);
            membrane(
                    root,
                    p(.026 * s, .003, .029),
                    p(.038 * s, .003, .016),
                    p(.024 * s, .001, -.006),
                    .004,
                    0xffc249,
                    0xd8aa54);
            membrane(
                    p(.002 * s, 0, 0),
                    p(.026 * s, .002, .005),
                    p(.029 * s, .001, -.018),
                    p(.012 * s, 0, -.021),
                    .003,
                    0xeaa941,
                    0xd19b4b);
            face(p(.017 * s, 0, -.013), p(.021 * s, 0, -.032), p(.023 * s, 0, -.015), 0x383630);
            m.timber(
                    p(.001 * s, .001, .009),
                    p(.006 * s, .005, .022),
                    .00045,
                    4,
                    material,
                    0x413c2d);
        }
    }

    private void mosquito() {
        oval(0, 0, 0, .0008, .0009, .0042, 0x473824, 0x887156);
        for (int s : new int[] {-1, 1}) {
            membrane(
                    p(0, .0006, .001),
                    p(.004 * s, .001, .0015),
                    p(.0048 * s, .0009, -.004),
                    p(.001 * s, .0005, -.003),
                    .0003,
                    0xa39f88,
                    0x888071);
            for (int k = 0; k < 3; k++) {
                Point hip = p(.0005 * s, 0, .0018 - k * .0015),
                        knee = p(.004 * s, -.0015, .003 - k * .003);
                m.timber(hip, knee, .00014, 3, material, 0x52402d);
                m.timber(knee, p(.005 * s, -.005, .004 - k * .004), .00010, 3, material, 0x604733);
            }
        }
        m.timber(p(0, 0, .003), p(0, -.0004, .0072), .00014, 3, material, 0x40372c);
    }

}
