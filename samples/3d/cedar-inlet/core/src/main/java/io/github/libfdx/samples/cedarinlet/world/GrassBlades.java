package io.github.libfdx.samples.cedarinlet.world;

import java.util.Random;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.Point;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;

/** A stand of tussocks. All levels share the same roots, outward growth and tip heights. */
final class GrassBlades {
    static final int MATERIAL = 46, LEVELS = 5;
    static final double RADIUS = 3.15;
    // Interleaved metres on the supporting triangle. The first crowns are scattered across the stand.
    static final double[] ROOTS = {-.62,.46, 1.28,.77, -1.33,-.87, .51,-1.49, -.20,1.77,
            2.04,-.24, .24,.19, -1.86,.60, .73,1.59, -.49,-1.69, 1.63,-.97, -.90,1.20,
            -.14,-.65, -.99,-.09, .66,-.67};

    private GrassBlades() {}

    static void model(SceneryMesh mesh, int level) {
        if (level >= 3) {
            // At this size neighbouring crowns overlap in the image. Trace three broken
            // fans between their actual roots, retaining the raised tips and the gaps.
            fan(mesh, 2, 13, 0, .47, level == 4);
            fan(mesh, 3, 14, 1, -.59, level == 4);
            fan(mesh, 4, 8, 5, .53, level == 4);
            return;
        }
        int crowns = level == 2 ? 9 : ROOTS.length / 2;
        int blades = level == 0 ? 59 : 14;
        int segments = level == 0 ? 4 : 2;
        for (int crown = 0; crown < crowns; crown++) {
            var seed = new Random(315371L + crown * 7919L);
            double vigor = .66 + .45 * seed.nextDouble(), yaw = 6.28 * seed.nextDouble();
            double x = ROOTS[2 * crown], z = ROOTS[2 * crown + 1];
            if (level == 2) {
                sprays(mesh, x, z, crown, vigor, 4);
                continue;
            }
            for (int i = 0; i < blades; i++) {
                double a = yaw + i * 2.39996 + .59 * seed.nextDouble();
                double inner = seed.nextDouble(), height = (.15 + .41 * inner) * vigor;
                double lean = (.13 + .47 * (1 - inner) + .10 * seed.nextDouble()) * vigor;
                double width = (.0045 + .0072 * seed.nextDouble()) * vigor * (level == 0 ? 1 : 3.6);
                double gold = seed.nextDouble(), root = .018 + .061 * (1 - inner);
                int tip = rgb(77 + 63 * gold, 82 + 53 * gold, 54 + 31 * gold);
                int base = rgb(30 + 22 * gold, 33 + 18 * gold, 21 + 12 * gold);
                leaf(mesh, x + root * Math.cos(a), z + root * Math.sin(a), a, height, lean, width,
                        .38 + 1.65 * (1 - inner), .24 * Math.sin(2 * a + yaw), segments, base, tip);
            }
        }
    }

    private static void fan(SceneryMesh mesh, int a, int b, int c, double bend, boolean distant) {
        int[] roots = {a, b, c};
        for (int i = 0; i < 2; i++) {
            int u = 2 * roots[i], v = 2 * roots[i + 1];
            double x = ROOTS[u], z = ROOTS[u + 1], dx = ROOTS[v] - x, dz = ROOTS[v + 1] - z;
            double len = Math.hypot(dx, dz), lx = bend * dz / len, lz = -bend * dx / len;
            Point a0 = p(x, 0, z), b0 = p(x + dx, 0, z + dz);
            Point left = p(x + .08 * dx + lx, .40 + .07 * i, z + .08 * dz + lz);
            Point notch = p(x + .57 * dx + .36 * lx, .20, z + .57 * dz + .36 * lz);
            Point right = p(x + .95 * dx + .84 * lx, .34 + .06 * (1 - i), z + .95 * dz + .84 * lz);
            Point n = p(lx, .81, lz).unit();
            if (distant) {
                triangle(mesh, a0, left, b0, n, 0x353a24, 0x89875a, 0x40432a);
                triangle(mesh, b0, left, right, n, 0x40432a, 0x89875a, 0x7d8150);
                continue;
            }
            triangle(mesh, a0, left, notch, n, 0x353a24, 0x89875a, 0x62663e);
            triangle(mesh, a0, notch, b0, n, 0x353a24, 0x62663e, 0x40432a);
            triangle(mesh, b0, notch, right, n, 0x40432a, 0x62663e, 0x7d8150);
        }
    }

    private static void sprays(SceneryMesh mesh, double x, double z, int crown, double size, int count) {
        Point root = p(x, 0, z);
        for (int i = 0; i < count; i++) {
            double angle = (i + .23 * crown) * (2 * Math.PI / count) + .39 * Math.sin(crown + 1.9 * i);
            double cs = Math.cos(angle), sn = Math.sin(angle);
            double reach = (.55 + .14 * Math.sin(angle + crown)) * size;
            double height = (.37 + .13 * Math.cos(1.3 * angle)) * size;
            double width = .26 * size;
            Point left = p(x + cs * reach * .24 - sn * width, height * .52, z + sn * reach * .24 + cs * width);
            Point right = p(x + cs * reach * .34 + sn * width, height * .43, z + sn * reach * .34 - cs * width);
            Point tip = p(x + cs * reach, height, z + sn * reach);
            Point n = p(cs * .55, .79, sn * .55).unit();
            triangle(mesh, root, left, tip, n, 0x333724, 0x595e38, 0x808053);
            triangle(mesh, root, tip, right, n, 0x333724, 0x808053, 0x555b35);
        }
    }

    private static void leaf(SceneryMesh mesh, double x, double z, double a, double h, double lean,
            double width, double droop, double twist, int segments, int base, int tip) {
        double dx = Math.cos(a), dz = Math.sin(a);
        // The midrib folds the ribbon. Even the last blade has depth from every azimuth.
        Point left = p(x - dz * width, 0, z + dx * width);
        Point right = p(x + dz * width, 0, z - dx * width);
        Point mid = p(x + dx * width * .42, 0, z + dz * width * .42);
        Point normalL = p(dx * .62 - dz * .52, .83, dz * .62 + dx * .52).unit();
        Point normalR = p(dx * .62 + dz * .52, .83, dz * .62 - dx * .52).unit();
        for (int j = 1; j <= segments; j++) {
            double t = (double) j / segments, old = (double) (j - 1) / segments;
            double reach = lean * (.12 * t + .88 * t * t);
            double cross = twist * lean * t * t;
            double px = x + dx * reach - dz * cross, pz = z + dz * reach + dx * cross;
            double py = h * t * (1 + droop * (1 - t));
            double span = width * (1 - t) * (1 + .27 * Math.sin(t * Math.PI));
            Point nextMid = p(px + dx * span * .42, py, pz + dz * span * .42);
            Point nextL = p(px - dz * span, py, pz + dx * span);
            Point nextR = p(px + dz * span, py, pz - dx * span);
            int from = pigment(base, tip, old), to = pigment(base, tip, t);
            triangle(mesh, left, mid, nextMid, normalL, from, from, to);
            triangle(mesh, mid, right, nextMid, normalR, from, from, to);
            if (j < segments) {
                triangle(mesh, left, nextMid, nextL, normalL, from, to, to);
                triangle(mesh, right, nextR, nextMid, normalR, from, to, to);
            }
            left = nextL; right = nextR; mid = nextMid;
        }
    }

    private static void triangle(SceneryMesh mesh, Point a, Point b, Point c, Point n, int ca, int cb, int cc) {
        mesh.vertex(a, n, 0, 0, MATERIAL, ca);
        mesh.vertex(b, n, 0, 0, MATERIAL, cb);
        mesh.vertex(c, n, 0, 0, MATERIAL, cc);
    }

    private static int pigment(int base, int tip, double t) {
        return rgb((base >> 16) * (1 - t) + (tip >> 16) * t,
                (base >> 8 & 255) * (1 - t) + (tip >> 8 & 255) * t,
                (base & 255) * (1 - t) + (tip & 255) * t);
    }

    private static int rgb(double r, double g, double b) {
        return ((int) r << 16) | ((int) g << 8) | (int) b;
    }

}
