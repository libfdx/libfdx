package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.Random;

/** A georeferenced height field of the Swiftcurrent basin. UVs follow the same survey square. */
public final class MountainBasin {
    static final int MATERIAL = 12;
    public static final int SAMPLES = 321;
    public static final int COVER_SIDE = 512;
    private static final double EXTENT = 18000;
    private static final double BEARING = Math.toRadians(276);

    public static final double COS = Math.cos(BEARING),
            SIN = Math.sin(BEARING),
            SPACING = EXTENT / (SAMPLES - 1);

    public static void build(
            SceneryMesh mesh,
            byte[] elevations,
            byte[] ridgeData,
            byte[] canopy,
            ForestStands forest,
            ShoreStones stones,
            LakeTerrain terrain) {
        if (elevations.length != SAMPLES * SAMPLES * 2) {
            throw new IllegalArgumentException("Unexpected Swiftcurrent elevation grid size");
        }
        if (canopy.length != COVER_SIDE * COVER_SIDE)
            throw new IllegalArgumentException("Unexpected basin forest coverage grid size");
        Point[] positions = new Point[SAMPLES * SAMPLES];
        Point[] normals = new Point[positions.length];
        double lakeLevel = metres(elevations, positions.length / 2);
        BasinRidges ridges = new BasinRidges(ridgeData, lakeLevel);
        terrain.basinSurface(ridges, canopy);
        double cs = Math.cos(BEARING), sn = Math.sin(BEARING);
        for (int row = 0; row < SAMPLES; row++) {
            for (int col = 0; col < SAMPLES; col++) {
                int index = row * SAMPLES + col;
                double east = (col / (SAMPLES - 1.) - .5) * EXTENT;
                double north = (.5 - row / (SAMPLES - 1.)) * EXTENT;
                double height = metres(elevations, index) - lakeLevel - 1.5;
                positions[index] =
                        p(
                                east * cs - north * sn,
                                surfaceHeight(east, -north, height),
                                -east * sn - north * cs);
                terrain.surveyPoint(index, positions[index].y());
            }
        }
        for (int row = 0; row < SAMPLES; row++) {
            for (int col = 0; col < SAMPLES; col++) {
                int index = row * SAMPLES + col;
                Point east =
                        positions[row * SAMPLES + Math.min(SAMPLES - 1, col + 1)].minus(
                                positions[row * SAMPLES + Math.max(0, col - 1)]);
                Point south =
                        positions[Math.min(SAMPLES - 1, row + 1) * SAMPLES + col].minus(
                                positions[Math.max(0, row - 1) * SAMPLES + col]);
                normals[index] = south.cross(east).unit();
            }
        }
        for (int row = 0; row < SAMPLES - 1; row++) {
            for (int col = 0; col < SAMPLES - 1; col++) {
                int a = row * SAMPLES + col, b = a + 1, c = b + SAMPLES, d = a + SAMPLES;
                int cell = row * (SAMPLES - 1) + col;
                double low = Math.min(Math.min(positions[a].y(), positions[b].y()), Math.min(positions[c].y(), positions[d].y()));
                forest.basin.cell(row, col, ridges.minimum(cell, low));
                if (ridges.emit(mesh, cell, normals[a], normals[b], normals[d], normals[c])) continue;
                vertex(mesh, positions, normals, a);
                vertex(mesh, positions, normals, d);
                vertex(mesh, positions, normals, c);
                vertex(mesh, positions, normals, a);
                vertex(mesh, positions, normals, c);
                vertex(mesh, positions, normals, b);
            }
        }
        farForest(forest, positions, normals, terrain, ridges, canopy);
        woodedPoint(mesh, forest, stones);
    }

    // Both survey resolutions meet the modeled inlet bed along the same surface.
    static double surfaceHeight(double east, double south, double height) {
        double squaredDistance = east * east + south * south;
        if (squaredDistance >= 920 * 920) return height;
        double t = Math.max(0., (Math.sqrt(squaredDistance) - 540) / 380);
        return -15 + (height + 15) * t * t * (3 - 2 * t);
    }

    // The sampled headland is 440 m across. Trunks are rooted on its triangulated surface.
    private static double spur(double x, double z) {
        double across = (x - 140 + .35 * (z + 240)) / 230.;
        double along = (z + 240) / 79.;
        double edge = 1 - across * across - along * along + .09 * Math.sin(.054 * x + .023 * z);
        return -5
                + 17 * Math.max(0, edge)
                + 1.4 * Math.sin(.043 * x + .031 * z)
                + .7 * Math.sin(.078 * z - .061 * x);
    }

    private static void woodedPoint(SceneryMesh mesh, ForestStands forest, ShoreStones stones) {
        Random seeds = new Random(701);
        int step = 6;
        for (int z = -330; z < -150; z += step) {
            for (int x = -130; x < 420; x += step) {
                Point a = p(x, spur(x, z), z), b = p(x + step, spur(x + step, z), z);
                Point c = p(x + step, spur(x + step, z + step), z + step);
                Point d = p(x, spur(x, z + step), z + step);
                mesh.quad(a, d, c, b, FOREST_SOIL, WHITE, 1, 1);

                Point root = surfacePoint(a, b, c, d, seeds);
                if (root.y() > .40 && seeds.nextDouble() > .16)
                    forest.plant(root, 10 + 13 * seeds.nextDouble(), seeds);
                if (root.y() > -.85 && root.y() < 8) {
                    for (int n = 0; n < 5; n++) {
                        Point patch = surfacePoint(a, b, c, d, seeds);
                        dressBank(
                                forest,
                                seeds,
                                patch.x(),
                                patch.y(),
                                patch.z(),
                                .5 + .5 * Math.sin(.14 * patch.x() + .27 * patch.z()));
                    }
                }
                if (root.y() > -1.4 && root.y() < 2.3) {
                    if (seeds.nextDouble() < .32)
                        stones.place(
                                seeds.nextInt(stones.count()),
                                root,
                                1.2 + 2.2 * seeds.nextDouble(),
                                seeds.nextDouble() * 2 * Math.PI);
                }
            }
        }
    }

    private static Point surfacePoint(Point a, Point b, Point c, Point d, Random seeds) {
        double u = seeds.nextDouble(), v = seeds.nextDouble();
        return u > v
                ? a.add(b.minus(a).times(u - v)).add(c.minus(a).times(v))
                : a.add(d.minus(a).times(v - u)).add(c.minus(a).times(u));
    }

    private static void farForest(
            ForestStands forest,
            Point[] positions,
            Point[] normals,
            LakeTerrain terrain,
            BasinRidges ridges, byte[] canopy) {
        Random inlet = new Random(1489), outer = new Random(17291);
        for (int row = 0; row < SAMPLES - 1; row++) {
            for (int col = 0; col < SAMPLES - 1; col++) {
                int i = row * SAMPLES + col;
                Point a = positions[i];
                Point b = positions[i + 1],
                        c = positions[i + SAMPLES + 1],
                        d = positions[i + SAMPLES];
                double distance = Math.hypot(a.x(), a.z());
                double low = Math.min(Math.min(a.y(), b.y()), Math.min(c.y(), d.y()));
                double high = Math.max(Math.max(a.y(), b.y()), Math.max(c.y(), d.y()));
                if (low <= 0 && high > 0) {
                    beach(forest, terrain, inlet, a, b, c);
                    beach(forest, terrain, inlet, a, c, d);
                }
                if (low > 730 || high < .25) continue;
                Random seeds = distance <= 6900 ? inlet : outer;
                double far = Math.clamp((6800 - distance) / 3800., 0., 1.);
                // The registered forest colour continues beyond the last resolved crowns.
                int candidates = (int) (Math.clamp((high + 20) / 25., 0., 1.)
                        * (5 + 48 * far * far) * Math.clamp((730 - low) / 180., 0., 1.));
                for (int n = 0; n < candidates; n++) {
                    double u = seeds.nextDouble(), v = seeds.nextDouble();
                    double x = a.x() + u * (b.x() - a.x()) + v * (d.x() - a.x());
                    double z = a.z() + u * (b.z() - a.z()) + v * (d.z() - a.z());
                    double y = u > v ? a.y() + u * (b.y()-a.y()) + v * (c.y()-b.y())
                            : a.y() + v * (d.y()-a.y()) + u * (c.y()-d.y());
                    double grade = (1-v) * ((1-u)*normals[i].y() + u*normals[i+1].y())
                            + v * ((1-u)*normals[i+SAMPLES].y() + u*normals[i+SAMPLES+1].y());
                    double habitat = canopyCover(canopy, col + u, row + v);
                    double grove = .57 + .23 * Math.sin(.033*x + .9*Math.cos(.018*z))
                            + .20 * Math.cos(.011*z - .014*x);
                    double vigor = Math.clamp((grade - .50) * 2.8, 0., 1.)
                            * Math.clamp((735 - y) / 285., 0., 1.);
                    if (y < -.9 || seeds.nextDouble() > (.03 + .97*habitat) * (.28 + .72*grove) * vigor) continue;
                    Point root = ridges.root(row * (SAMPLES - 1) + col, p(x, y, z));
                    if (root.y() > .55) {
                        double height = 6 + (6 + 15*habitat) * (.43 + .57*seeds.nextDouble()) * vigor;
                        forest.plant(root, height, seeds);
                    }
                    if (root.y() > .22 && root.y() < 21) {
                        var kind =
                                seeds.nextDouble() < .72
                                        ? ForestStands.Cover.BRUSH
                                        : ForestStands.Cover.SEDGE;
                        forest.place(kind, root, .64 + 1.2 * seeds.nextDouble(), seeds);
                    }
                }
            }
        }
    }

    static double canopyCover(byte[] cover, double col, double row) {
        int side = COVER_SIDE;
        double x = Math.clamp(col * side / (SAMPLES - 1) - .5, 0., side - 1.001);
        double z = Math.clamp(row * side / (SAMPLES - 1) - .5, 0., side - 1.001);
        int i = (int) z * side + (int) x;
        double u = x - (int) x, v = z - (int) z;
        return ((1-v)*((1-u)*(cover[i]&255) + u*(cover[i+1]&255))
                + v*((1-u)*(cover[i+side]&255) + u*(cover[i+side+1]&255))) / 255.;
    }

    private static Point shoreCrossing(Point a, Point b) {
        if ((a.y() > 0) == (b.y() > 0)) return null;
        return a.add(b.minus(a).times(-a.y() / (b.y() - a.y())));
    }

    // Trace each actual triangle/water intersection. Work in metres on both sides
    // of the resulting contour so even steep banks have a continuous littoral belt.
    private static void beach(
            ForestStands forest, LakeTerrain lake, Random seed, Point a, Point b, Point c) {
        Point from = shoreCrossing(a, b), to = shoreCrossing(b, c);
        if (from == null) from = shoreCrossing(c, a);
        else if (to == null) to = shoreCrossing(c, a);
        if (from == null || to == null) return;
        double dx = to.x() - from.x(), dz = to.z() - from.z(), len = Math.hypot(dx, dz);
        if (len < .01) return;
        for (double at = seed.nextDouble() * .75; at < len; at += .88 + seed.nextDouble() * 1.03) {
            double side = (seed.nextDouble() - .43) * 11;
            double x = from.x() + (dx * at - dz * side) / len,
                    z = from.z() + (dz * at + dx * side) / len;
            double y = lake.basinHeight(x, z),
                    patch = .5 + .5 * Math.sin(x * .15 + .8 * Math.sin(z * .29));
            dressBank(forest, seed, x, y, z, patch);
        }
    }

    public static void dressBank(
            ForestStands forest, Random seed, double x, double y, double z, double patch) {
        if (y < -.85 || y > 9) return;
        double choice = seed.nextDouble();
        ForestStands.Cover kind;
        double scale;
        if (y < .15 || choice < .21) {
            kind = choice < .14 ? ForestStands.Cover.BOULDER : ForestStands.Cover.COBBLES;
            scale = .40 + Math.pow(seed.nextDouble(), 1.5) * 1.35;
        } else if (choice > .975 && y < 2.1) {
            kind = ForestStands.Cover.SNAG;
            scale = .68 + seed.nextDouble() * .72;
        } else {
            kind = y > .63 && patch > .49 ? ForestStands.Cover.BRUSH : ForestStands.Cover.SEDGE;
            scale = .63 + (.37 + .62 * patch) * seed.nextDouble();
        }
        forest.place(kind, p(x, y, z), scale, seed);
    }

    private static void vertex(SceneryMesh mesh, Point[] positions, Point[] normals, int index) {
        mesh.vertex(
                positions[index],
                normals[index],
                (index % SAMPLES) / (SAMPLES - 1.),
                (index / SAMPLES) / (SAMPLES - 1.),
                MATERIAL,
                WHITE);
    }

    private static int metres(byte[] data, int index) {
        return ((data[2 * index] & 255) << 8) | (data[2 * index + 1] & 255);
    }

}
