package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.Random;

/** A georeferenced height field of the Swiftcurrent basin. UVs follow the same survey square. */
public final class MountainBasin {
    static final int MATERIAL = 12;
    public static final int SAMPLES = 321;
    public static final int COVER_SIDE = 512;
    private static final int POINT_STEP = 6;
    private static final int POINT_MIN_X = -130, POINT_MAX_X = 420, POINT_MIN_Z = -330, POINT_MAX_Z = -150;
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
        int first = mesh.count();
        Point[] positions = new Point[SAMPLES * SAMPLES];
        Point[] ground = new Point[positions.length];
        Point[] normals = new Point[positions.length];
        double lakeLevel = metres(elevations, positions.length / 2);
        BasinRidges ridges = new BasinRidges(ridgeData, lakeLevel, canopy);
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
                var original = positions[index];
                float offset = ridges.offset(col * 8, row * 8);
                ground[index] = offset == 0 ? original : p(original.x(), original.y() + offset, original.z());
                terrain.surveyPoint(index, ground[index].y());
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
                double low = Math.min(Math.min(ground[a].y(), ground[b].y()), Math.min(ground[c].y(), ground[d].y()));
                forest.basin.cell(row, col, ridges.minimum(cell, low));
                if (ridges.emit(mesh, cell, normals[a], normals[b], normals[d], normals[c])) continue;
                vertex(mesh, ground, normals, a, ridges);
                vertex(mesh, ground, normals, d, ridges);
                vertex(mesh, ground, normals, c, ridges);
                vertex(mesh, ground, normals, a, ridges);
                vertex(mesh, ground, normals, c, ridges);
                vertex(mesh, ground, normals, b, ridges);
            }
        }
        headlandSurface(mesh);
        mesh.survey(terrain, first, false);
        farForest(forest, positions, ground, normals, terrain, ridges, canopy);
        woodedPoint(forest, stones, terrain);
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

    private static void headlandSurface(SceneryMesh mesh) {
        int columns = (POINT_MAX_X - POINT_MIN_X + POINT_STEP - 1) / POINT_STEP + 1;
        GroundVertex[] near = new GroundVertex[columns], far = new GroundVertex[columns];
        headlandRow(near, POINT_MIN_Z);
        for (int z = POINT_MIN_Z; z < POINT_MAX_Z; z += POINT_STEP) {
            headlandRow(far, z + POINT_STEP);
            for (int i = 0; i + 1 < columns; i++)
                mesh.groundQuad(near[i], far[i], far[i + 1], near[i + 1], FOREST_SOIL);
            GroundVertex[] swap = near;
            near = far;
            far = swap;
        }
    }

    private static void headlandRow(GroundVertex[] row, int z) {
        for (int i = 0; i < row.length; i++) {
            int x = POINT_MIN_X + i * POINT_STEP;
            Point normal = p(spur(x - POINT_STEP, z) - spur(x + POINT_STEP, z), 2 * POINT_STEP,
                    spur(x, z - POINT_STEP) - spur(x, z + POINT_STEP)).unit();
            row[i] = new GroundVertex(p(x, spur(x, z), z), normal, WHITE);
        }
    }

    private static void woodedPoint(ForestStands forest, ShoreStones stones, LakeTerrain terrain) {
        Random seeds = new Random(701);
        int step = POINT_STEP;
        for (int z = POINT_MIN_Z; z < POINT_MAX_Z; z += step) {
            for (int x = POINT_MIN_X; x < POINT_MAX_X; x += step) {
                Point root = pointOnSpur(x, z, step, seeds, terrain);
                if (root.y() > .40 && seeds.nextDouble() > .16)
                    forest.plant(root, 10 + 13 * seeds.nextDouble(), seeds);
                if (root.y() > -.85 && root.y() < 8) {
                    for (int n = 0; n < 5; n++) {
                        Point patch = pointOnSpur(x, z, step, seeds, terrain);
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

    private static Point pointOnSpur(int x, int z, int step, Random seeds, LakeTerrain terrain) {
        float px = (float) (x + seeds.nextDouble() * step), pz = (float) (z + seeds.nextDouble() * step);
        return p(px, terrain.plantingHeight(px, pz), pz);
    }

    private static void farForest(
            ForestStands forest,
            Point[] positions,
            Point[] ground,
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
                boolean altered = ridges.alteredCell(col, row);
                double far = Math.clamp((6800 - distance) / 3800., 0., 1.);
                // The registered forest colour continues beyond the last resolved crowns.
                int candidates = (int) (Math.clamp((high + 20) / 25., 0., 1.)
                        * (5 + 48 * far * far) * Math.clamp((730 - low) / 180., 0., 1.));
                for (int n = 0; n < candidates; n++) {
                    double u = seeds.nextDouble(), v = seeds.nextDouble();
                    double x = a.x() + u * (b.x() - a.x()) + v * (d.x() - a.x());
                    double z = a.z() + u * (b.z() - a.z()) + v * (d.z() - a.z());
                    double y = triangleHeight(positions, i, u, v);
                    double grade = (1-v) * ((1-u)*normals[i].y() + u*normals[i+1].y())
                            + v * ((1-u)*normals[i+SAMPLES].y() + u*normals[i+SAMPLES+1].y());
                    double habitat = canopyCover(canopy, col + u, row + v);
                    double grove = .57 + .23 * Math.sin(.033*x + .9*Math.cos(.018*z))
                            + .20 * Math.cos(.011*z - .014*x);
                    double vigor = Math.clamp((grade - .50) * 2.8, 0., 1.)
                            * Math.clamp((735 - y) / 285., 0., 1.);
                    if (y < -.9 || seeds.nextDouble() > (.03 + .97*habitat) * (.28 + .72*grove) * vigor) continue;
                    // Habitat uses the original survey. Roots use the rendered rock surface.
                    Point root = ridges.root(row * (SAMPLES - 1) + col, p(x, triangleHeight(ground, i, u, v), z));
                    if (root.y() > .55) {
                        double height = 6 + (6 + 15*habitat) * (.43 + .57*seeds.nextDouble()) * vigor;
                        double yaw = seeds.nextDouble() * 2 * Math.PI;
                        if (!altered || supportsFir(terrain, root))
                            forest.plant(root, height, yaw);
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

    private static double triangleHeight(Point[] points, int i, double u, double v) {
        double a = points[i].y(), b = points[i + 1].y(), c = points[i + SAMPLES + 1].y(), d = points[i + SAMPLES].y();
        return u > v ? a + u * (b - a) + v * (c - b) : a + v * (d - a) + u * (c - d);
    }

    private static boolean supportsFir(LakeTerrain terrain, Point root) {
        double x = root.x(), z = root.z();
        double dx = terrain.floorHeight(x + 1, z) - terrain.floorHeight(x - 1, z);
        double dz = terrain.floorHeight(x, z + 1) - terrain.floorHeight(x, z - 1);
        return root.y() < 735 && dx * dx + dz * dz <= 2.1 * 2.1;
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
            double y = lake.plantingHeight(x, z),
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

    static double meadowSoil(double cover, double height) {
        double upland = Math.clamp((height - 120) / 300, 0., 1.);
        double green = Math.clamp((cover - .018) * 2.6, 0., 1.);
        return 1 - upland * upland * (3 - 2 * upland) * (1 - green * green * (3 - 2 * green));
    }

    private static void vertex(SceneryMesh mesh, Point[] positions, Point[] normals, int index, BasinRidges ridges) {
        mesh.vertex(
                positions[index],
                normals[index],
                (index % SAMPLES) / (SAMPLES - 1.),
                (index / SAMPLES) / (SAMPLES - 1.),
                MATERIAL,
                ridges.groundColor(index % SAMPLES * 8, index / SAMPLES * 8, positions[index].y()));
    }

    private static int metres(byte[] data, int index) {
        return ((data[2 * index] & 255) << 8) | (data[2 * index + 1] & 255);
    }

}
