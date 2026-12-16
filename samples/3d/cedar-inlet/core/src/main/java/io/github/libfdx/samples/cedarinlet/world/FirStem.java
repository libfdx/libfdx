package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** The close trees have individual ridges continuing into the soil between their roots. */
final class FirStem {
    private static final int SIDES = 36;
    private static final double BARK_REPEAT = 1.58;
    // Heights are fractions of the tree height. Most rings follow the abrupt
    // change in slope between the spreading roots and the bottom of the stem.
    private static final double[] LEVELS = {-.012, -.003, .0004, .0021, .0048, .008, .015, .025, .048, .08,
            .15, .23, .32, .51, .70, .86, 1};

    private FirStem() {}

    static void build(SceneryMesh mesh, Point root, double height, FirCrown form, LakeTerrain terrain) {
        int last = LEVELS.length - 1;
        var ring = new Point[last + 1][SIDES];
        var normal = new Point[last + 1][SIDES];
        var u = new double[last + 1][SIDES];
        double seed = 1.13 * root.x() + 1.69 * root.z();
        int ribs = 5 + (Math.sin(seed) < 0 ? 0 : 1);
        for (int j = 0; j <= last; j++) {
            double t = LEVELS[j], level = Math.max(0, t);
            Point centre = AlpineShore.stemAt(root, height, level, form);
            double bole = Math.max(.006, height * (height > 12 ? .0124 : .0082) * Math.pow(1 - level, .80));
            double flare = Math.exp(-level * 52);
            for (int i = 0; i < SIDES; i++) {
                double a = 2 * Math.PI * i / SIDES;
                double w = .55 + .22 * Math.sin(2 * a + seed) + .23 * Math.sin(3 * a + 1.6 * seed);
                double lobe = ribs * a + seed + .84 * Math.sin(a + seed) + .54 * Math.sin(2 * a - seed)
                        + flare * (.73 + .84 * Math.sin(3 * a + 1.1 * seed));
                double rib = Math.pow(.5 + .5 * Math.cos(lobe), 2.28);
                double trace = .036 * Math.cos(3 * a + .21 * centre.y() + seed) + .032 * Math.sin(7 * a - t + seed)
                        + .019 * Math.cos(13 * a + .87 * Math.sin(11 * a + centre.y()));
                double radius = bole * (1 + trace + flare * (.23 + .64 * rib));
                radius += height * .038 * w * rib * Math.exp(-level * (170 + 94 * Math.cos(seed - 2 * a)));
                double x = centre.x() + radius * Math.cos(a), z = centre.z() - radius * Math.sin(a);
                double grade = 0;
                if (level < .048) {
                    grade = AlpineShore.surfaceHeight(x, z) - root.y();
                    grade *= 1 - level / .048;
                    grade -= height * .0045 * (1 - w) * flare;
                    grade += .026 * Math.sin(11 * a - seed) * Math.cos(3 * a + seed) * flare;
                }
                ring[j][i] = p(x, root.y() + height * t + grade, z);
            }
        }
        // Follow only the exposed ridges with a contact shadow, including
        // the tips that extend past the central trunk's occluded area.
        for (int i = 0; i < SIDES; i++) {
            int prev = (i + SIDES - 1) % SIDES, next = (i + 1) % SIDES;
            Point toe = ring[3][i];
            double reach = toe.minus(root).length();
            if (reach < .023 * height || ring[3][prev].minus(root).length() > reach
                    || ring[3][next].minus(root).length() >= reach) continue;
            for (int k = 0; k < 4; k++) {
                double t = .46 + .19 * k;
                terrain.exposedRoot(root.x() + (toe.x() - root.x()) * t,
                        root.z() + (toe.z() - root.z()) * t, height * (.023 - .008 * t));
            }
        }
        for (int i = 0; i < SIDES; i++) {
            int next = (i + 1) % SIDES, prev = (i + SIDES - 1) % SIDES;
            u[last][i] = height / BARK_REPEAT + .42 + .45 * Math.sin(seed);
            for (int j = last; j >= 0; j--) {
                Point across = ring[j][next].minus(ring[j][prev]);
                Point up = ring[Math.min(j + 1, last)][i].minus(ring[Math.max(0, j - 1)][i]);
                normal[j][i] = across.cross(up).unit();
                if (j < last) u[j][i] = u[j + 1][i] - ring[j + 1][i].minus(ring[j][i]).length() / BARK_REPEAT;
            }
        }
        Point tip = AlpineShore.stemAt(root, height, 1, form);
        Point up = p(0, 1, 0);
        double seam = .31 * Math.cos(seed);
        for (int i = 0; i < SIDES; i++) {
            int next = (i + 1) % SIDES;
            double a = seam + (double) i / SIDES, b = a + 1.0 / SIDES;
            for (int j = 0; j < last; j++) {
                int k = j + 1;
                int lo = bark(j), hi = bark(k);
                mesh.vertex(ring[j][i], normal[j][i], u[j][i], a, BARK, lo);
                mesh.vertex(ring[j][next], normal[j][next], u[j][next], b, BARK, lo);
                mesh.vertex(ring[k][next], normal[k][next], u[k][next], b, BARK, hi);
                mesh.vertex(ring[j][i], normal[j][i], u[j][i], a, BARK, lo);
                mesh.vertex(ring[k][next], normal[k][next], u[k][next], b, BARK, hi);
                mesh.vertex(ring[k][i], normal[k][i], u[k][i], a, BARK, hi);
            }
            mesh.vertex(tip, up, u[last][i], a, BARK, bark(last));
            mesh.vertex(ring[last][i], up, u[last][i], a, BARK, bark(last));
            mesh.vertex(ring[last][next], up, u[last][next], b, BARK, bark(last));
        }
    }

    private static int bark(int level) {
        return switch (level) {
            case 0, 1 -> 0x625d56;
            case 2 -> 0x79776d;
            case 3 -> 0x8e8e7a;
            case 4 -> 0x979a86;
            case 5 -> 0xacaca0;
            default -> 0xb2b6b3;
        };
    }

}
