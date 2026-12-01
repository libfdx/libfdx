package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.Random;

/** Builds the local bank and vegetation. Shoreline objects share the same elevation function. */
public final class AlpineShore {
    private static final double TAU = 2 * Math.PI;
    private final SceneryMesh mesh;
    private final ShoreStones stones;
    private final Random random = new Random(94079);

    private static final int BARK = 13;

    public AlpineShore(SceneryMesh mesh, ShoreStones stones) {
        this.mesh = mesh;
        this.stones = stones;
    }

    public void sky() {
        // A sky vault carries only sky texels. All land below it has its own depth.
        for (int i = 0; i < 80; i++)
            for (int j = 0; j < 12; j++) {
                double a = TAU * i / 80,
                        b = TAU * (i + 1) / 80,
                        low = -Math.PI / 2 + j * Math.PI / 12,
                        high = low + Math.PI / 12;
                mesh.quad(
                        skyPoint(a, low),
                        skyPoint(b, low),
                        skyPoint(b, high),
                        skyPoint(a, high),
                        HORIZON,
                        WHITE,
                        1,
                        1);
            }
    }


    private static Point skyPoint(double a, double h) {
        return p(
                18000 * Math.sin(a) * Math.cos(h),
                18000 * Math.sin(h),
                -18000 * Math.cos(a) * Math.cos(h));
    }

    public static double coast(double z) {
        double landing = (z - 10.25) / 2.3;
        double foreground = (z - 14.0) / 2.9, woodedPoint = (z + 24) / 5.4;
        return .28 * z
                - .7
                + 1.21 * Math.sin(.24 * z + 1)
                + .46 * Math.sin(.52 * z)
                + 2.65 * Math.exp(-landing * landing)
                + 2.3 * Math.exp(-foreground * foreground)
                + 7.8 * Math.exp(-woodedPoint * woodedPoint);
    }

    static double height(double x, double z) {
        double bank = coast(z) - x;
        double rise = 1 - Math.exp(-Math.max(0, bank) * .65);
        double relief =
                .23 * Math.sin(.32 * z + .43 * x)
                        + .13 * Math.cos(.72 * x - .36 * z)
                        + .04 * Math.sin(2 * x + z * 1.6);
        double h =
                bank < 0
                        ? -.17 + .56 * bank
                        : -.17 + rise * (1.58 + relief) + .034 * Math.max(0, bank - 11);
        // The builder leveled the land beneath the cabin and its porch.
        double cx = cabinX(x, z), cz = cabinZ(x, z);
        double dx = Math.max(0, Math.max(-10.5 - cx, cx + 3.85)),
                dz = Math.max(0, Math.max(-10.8 - cz, cz + 2.25));
        double pad = Math.max(0, 1 - Math.hypot(dx, dz) / 1.45);
        // Shallow glacial shelves run along the shore. Most fine relief comes
        // from the individual stones, litter and roots above this ground.
        double fold = Math.sin(.41 * z - .25 * x);
        double hummocks = .068 * fold * Math.sin(.94 * x + .71 * z + 1.65 * fold)
                + .032 * Math.cos(1.76 * z - .84 * x + 2.3 * fold);
        double ground = (h + rise * hummocks) * (1 - pad) + 1.48 * pad;
        return Landing.grade(x, z, cx, cz, ground);
    }

    public void groundSurface() {
        outerBank();
        // Adjacent triangles share their height, trail weight and finite-difference normal.
        // Keep just two rows while emitting the same triangulation as the survey.
        double[] banks = new double[121 * 3 + 1];
        int columns = 0;
        for (int i = 0; i < 121; i++) {
            double bank = -26.1 + .5 * i;
            int steps = bankSteps(bank);
            for (int j = 0; j < steps; j++) banks[columns++] = bank + .5 * j / steps;
        }
        banks[columns++] = -26.1 + .5 * 121;
        GroundVertex[] near = new GroundVertex[columns], far = new GroundVertex[columns];
        sampleRow(near, banks, -49);
        for (int iz = 0; iz < 191; iz++) {
            double z = -49 + .5 * iz;
            int steps = rowSteps(z);
            for (int j = 1; j <= steps; j++) {
                sampleRow(far, banks, z + .5 * j / steps);
                for (int i = 0; i < columns - 1; i++) {
                    groundVertex(near[i]);
                    groundVertex(far[i]);
                    groundVertex(far[i + 1]);
                    groundVertex(near[i]);
                    groundVertex(far[i + 1]);
                    groundVertex(near[i + 1]);
                }
                GroundVertex[] swap = near;
                near = far;
                far = swap;
            }
        }
    }

    public void plantGround() {
        cobbleBeds();
        for (int i = 0; i < 320; i++) {
            double z = -29 + random.nextDouble() * 55;
            double distance = (random.nextDouble() * random.nextDouble() * 7) - .9;
            double x = coast(z) - distance;
            if (inBuilding(x, z) || inDock(x, z)) continue;
            double r = (.10 + .72 * Math.pow(random.nextDouble(), 2)) * (distance < 1.2 ? 1.4 : 1);
            if (Landing.reserved(x, z, r)) continue;
            stones.place(
                    random.nextInt(stones.count()),
                    p(x, height(x, z) - .16 * r, z),
                    r,
                    random.nextDouble() * TAU);
        }
        // Broken outcrops hold the bank while finer cobbles collect along the waterline.
        for (int i = 0; i < 720; i++) {
            double z = -30 + random.nextDouble() * 51, bank = random.nextDouble() * 1.80 - .30;
            double x = coast(z) - bank;
            if (inDock(x, z) || inBuilding(x, z)) continue;
            double r = .032 + .20 * Math.pow(random.nextDouble(), 2);
            stones.place(
                    random.nextInt(stones.count()),
                    p(x, height(x, z) + r * .04, z),
                    r,
                    random.nextDouble() * TAU);
        }
        for (double[] site :
                new double[][] {
                    {-.68, 12.8, .86},
                    {-1.32, 12.90, .59},
                    {3.65, 13.5, .59},
                    {-2.05, 7.2, .81},
                    {-1.25, 7.4, .48},
                    {1.41, -22.2, .69},
                    {-.17, -19.7, .75}
                }) {
            double x = site[0], z = site[1];
            stones.place(
                    random.nextInt(stones.count()),
                    p(x, height(x, z) - .05, z),
                    site[2],
                    random.nextDouble() * TAU);
        }
        // Sedges spread in colonies where the bank holds water. Broken edges and bare
        // gravel between colonies keep the path and the waterline readable.
        for (int i = 0; i < 410; i++) {
            double z = -26 + random.nextDouble() * 51,
                    x = coast(z) - .35 - random.nextDouble() * 12;
            int clumps = 3 + random.nextInt(6);
            for (int j = 0; j < clumps; j++) {
                double cx = x + .95 * (random.nextDouble() - random.nextDouble());
                double cz = z + 1.6 * (random.nextDouble() - random.nextDouble());
                if (cx > coast(cz) - .25 || inBuilding(cx, cz) || inDock(cx, cz)
                        || Landing.reserved(cx, cz, .12)) continue;
                grass(cx, height(cx, cz) - .025, cz);
            }
        }
        for (int i = 0; i < 440; i++) {
            double z = -22 + random.nextDouble() * 48,
                    x = coast(z) - .75 - 12 * random.nextDouble();
            if (inBuilding(x, z) || inDock(x, z)) continue;
            Point base = p(x, height(x, z) - .02, z);
            fern(base, .20 + .31 * random.nextDouble());
        }
        for (int i = 0; i < 520; i++) {
            double z = -28 + random.nextDouble() * 54;
            double x = coast(z) - .55 - 18 * Math.pow(random.nextDouble(), 1.6);
            if (inBuilding(x, z) || inDock(x, z) || height(x, z) < .14) continue;
            double patch = .5 + .5 * Math.sin(.95 * x - .71 * z) * Math.cos(.33 * z + .7 * x);
            if (patch < .46) continue;
            shrub(p(x, height(x, z) - .025, z), .21 + .52 * patch * random.nextDouble());
        }
    }

    private void cobbleBeds() {
        Random gravel = new Random(6671);
        for (int cluster = 0; cluster < 86; cluster++) {
            double along = -28 + gravel.nextDouble() * 48;
            double bank = -.95 + gravel.nextDouble() * 3.6;
            for (int rock = 0; rock < 12; rock++) {
                double z = along + gravel.nextGaussian() * .61;
                double x = coast(z) - bank + gravel.nextGaussian() * .39;
                double ground = height(x, z);
                double r = .044 + .20 * Math.pow(gravel.nextDouble(), 1.6);
                if (inBuilding(x, z) || (inDock(x, z) && ground + r > .21)) continue;
                stones.place(
                        gravel.nextInt(stones.count()),
                        p(x, ground - .09 * r, z),
                        r,
                        gravel.nextDouble() * TAU);
            }
        }
    }

    public static boolean inBuilding(double x, double z) {
        double cx = cabinX(x, z), cz = cabinZ(x, z);
        return cx > -10.65 && cx < -3.53 && cz > -10.95 && cz < -1.40
                || Math.abs(cx + 7.11) < 1.19
                        && cz > Landing.PORCH_Z - .2
                        && cz < Landing.PORCH_Z + 2.2;
    }

    private static double cabinX(double x, double z) {
        return -7
                + Math.cos(Boathouse.YAW) * (x - Boathouse.X)
                - Math.sin(Boathouse.YAW) * (z - Boathouse.Z);
    }

    private static double cabinZ(double x, double z) {
        return -7.2
                + Math.sin(Boathouse.YAW) * (x - Boathouse.X)
                + Math.cos(Boathouse.YAW) * (z - Boathouse.Z);
    }

    private static boolean inDock(double x, double z) {
        return Landing.reserved(x, z, .30);
    }

    // Continue the surveyed bank into a rounded peninsula beyond the detailed half-metre mesh.
    // Each first ring uses the exact boundary vertices of that mesh, including its submerged end.
    private static int bankSteps(double along) {
        return along >= -9 && along < 15 ? 3 : 1;
    }

    private static int rowSteps(double z) {
        return z >= -12 && z < 16 ? 3 : 1;
    }

    private void outerBank() {
        for (int side = 0; side < 4; side++) {
            int intervals = side % 2 == 0 ? 121 : 191;
            for (int i = 0; i < intervals; i++) {
                double along = -26.1 + .5 * i, z = -49 + .5 * i;
                int steps = side % 2 == 0 ? bankSteps(along) : rowSteps(z);
                for (int k = 0; k < steps; k++) {
                    double t0 = (i + (double) k / steps) / intervals,
                            t1 = (i + (double) (k + 1) / steps) / intervals;
                    for (int ring = 0; ring < 8; ring++) {
                        Point a = rim(side, t0, ring), b = rim(side, t1, ring);
                        Point c = rim(side, t1, ring + 1), d = rim(side, t0, ring + 1);
                        Point n = b.minus(a).cross(d.minus(a)).unit();
                        if (n.y() < 0) n = n.times(-1);
                        terrainFace(a, b, c, n);
                        terrainFace(a, c, d, n);
                    }
                }
            }
        }
    }

    private static Point rim(int side, double t, int ring) {
        double low = -26.1 - ring * 3, high = 34.4 + ring * 5;
        double south = -49 - ring * 5, north = 46.5 + ring * 5;
        double z = side == 0 ? south : side == 2 ? north : south + (north - south) * t;
        double bank = side == 1 ? high : side == 3 ? low : low + (high - low) * t;
        double x = coast(z) - bank;
        double fade = ring / 8.;
        fade = fade * fade * (3 - 2 * fade);
        return p(x, height(x, z) * (1 - fade) - 16 * fade, z);
    }

    private void terrainFace(Point a, Point b, Point c, Point n) {
        for (Point v : new Point[] {a, b, c})
            mesh.vertex(v, n, v.x() * .62, v.z() * .62, EARTH, 0x00ffff);
    }

    private record GroundVertex(Point position, Point normal, int tint) {}

    private static void sampleRow(GroundVertex[] row, double[] banks, double z) {
        double coast = coast(z);
        for (int i = 0; i < row.length; i++) {
            double x = coast - banks[i];
            Point v = p(x, height(x, z), z);
            double sx = v.x(), sz = v.z();
            Point n = p(height(sx - .1, sz) - height(sx + .1, sz), .2,
                    height(sx, sz - .1) - height(sx, sz + .1)).unit();
            int track = (int) Math.round(255 * Landing.trail(sx, sz));
            row[i] = new GroundVertex(v, n, (track << 16) | 0xffff);
        }
    }

    private void groundVertex(GroundVertex v) {
        Point p = v.position;
        mesh.vertex(p, v.normal, p.x() * .62, p.z() * .62, EARTH, v.tint);
    }

    private void shrub(Point root, double size) {
        for (int shoot = 0; shoot < 7; shoot++) {
            double azimuth = shoot * 2.4 + .65 * random.nextDouble();
            Point dir = p(Math.cos(azimuth), 0, Math.sin(azimuth)), side = p(-dir.z(), 0, dir.x());
            double scale = size * (.58 + .55 * random.nextDouble());
            Point end = root.add(dir.times(scale * .89)).add(p(0, scale * .69, 0));
            mesh.taperedTimber(root, end, .009, .003, 3, BARK, 0x968778);
            for (int leaf = 0; leaf < 9; leaf++) {
                double t = .16 + leaf * .095, sign = leaf % 2 == 0 ? 1 : -1;
                Point start = root.add(end.minus(root).times(t));
                Point axis = dir.times(.52).add(side.times(sign * .85));
                double length = scale * (.15 + .17 * Math.sin(Math.PI * t));
                // Two curved margins meet at a raised midrib. The shaded underside
                // and taper keep a close leaf legible against the forest floor.
                Point across = p(-axis.z(), 0, axis.x()).times(length);
                Point low = start.add(axis.times(length * .28)).add(p(0, .23 * length, 0));
                Point high = start.add(axis.times(length * .71)).add(p(0, .31 * length, 0));
                Point ridge = start.add(axis.times(length * .49)).add(p(0, .38 * length, 0));
                Point tip = start.add(axis.times(length)).add(p(0, .17 * length, 0));
                for (int edge = -1; edge <= 1; edge += 2) {
                    Point a = low.add(across.times(edge * .13)), b = high.add(across.times(edge * .105));
                    Point n = p(-axis.x() * .28 - axis.z() * edge * .41, .86,
                            -axis.z() * .28 + axis.x() * edge * .41).unit();
                    int margin = leaf < 5 ? 0x425b35 : 0x617943, vein = leaf < 5 ? 0x64794a : 0x809356;
                    mesh.vertex(start, n, 0, .5, GRASS, 0x405532);
                    mesh.vertex(a, n, .28, 0, GRASS, margin);
                    mesh.vertex(ridge, n, .49, .5, GRASS, vein);
                    mesh.vertex(a, n, .28, 0, GRASS, margin);
                    mesh.vertex(b, n, .71, 0, GRASS, margin);
                    mesh.vertex(ridge, n, .49, .5, GRASS, vein);
                    mesh.vertex(ridge, n, .49, .5, GRASS, vein);
                    mesh.vertex(b, n, .71, 0, GRASS, margin);
                    mesh.vertex(tip, n, 1, .5, GRASS, margin);
                }
            }
        }
    }

    private void grass(double x, double y, double z) {
        double azimuth = random.nextDouble() * TAU, tall = .19 + .29 * random.nextDouble();
        boolean dry = random.nextDouble() < .28;
        Point root = p(x, y, z);
        for (int shoot = 0; shoot < 22; shoot++) {
            double a = azimuth + shoot * 2.4 + .31 * random.nextDouble();
            Point dir = p(Math.cos(a), 0, Math.sin(a));
            double radial = Math.sqrt(random.nextDouble());
            double h = tall * (1.34 - .61 * radial + .27 * random.nextDouble());
            double bend = .15 + 1.26 * radial * radial;
            Point foot = root.add(dir.times(tall * .25 * radial));
            Point middle = foot.add(dir.times(.29 * bend * h)).add(p(0, .76 * h, 0));
            Point tip = foot.add(dir.times(bend * h)).add(p(.09 * h, (1.18 - .56 * bend) * h, 0));
            double left = (shoot % 4) * .125;
            foliageStrip(foot, middle, tip, dir, .005 + .006 * random.nextDouble(),
                    left, left + .125, 0, 1, dry && radial > .65 ? 0xc0a47c : 0x9ba382);
        }
    }

    private void fern(Point root, double size) {
        double azimuth = random.nextDouble() * TAU;
        for (int frond = 0; frond < 8; frond++) {
            double a = azimuth + 2.40 * frond + .48 * random.nextDouble();
            double length = size * (.72 + .51 * random.nextDouble());
            Point dir = p(Math.cos(a), 0, Math.sin(a));
            Point middle = root.add(dir.times(.42 * length)).add(p(0, .57 * length, 0));
            Point tip = root.add(dir.times(.99 * length)).add(p(0, .33 * length, 0));
            double left = .5 + .25 * (frond % 2);
            foliageStrip(root, middle, tip, dir, .14 * length, left, left + .25, 0, 1, 0xe2dfc3);
        }
    }

    // Negative U selects the understory half of the shared texture. The two
    // edges follow the same curved spine, including in silhouettes and shadows.
    private void foliageStrip(Point foot, Point middle, Point tip, Point dir, double radius,
            double left, double right, double top, double bottom, int tint) {
        Point side = p(-dir.z(), 0, dir.x());
        // Pick the control point so the curve passes through the authored middle.
        Point control = middle.times(2).minus(foot.add(tip).times(.5));
        Point firstTangent = control.minus(foot), lastTangent = tip.minus(control);
        double u = -1 - (left + right) * .5, radiusU = (right - left) * .5;
        double width = left < .5 ? .74 : .19;
        double v = bottom;
        Point a = foot.minus(side.times(radius * width)), b = foot.add(side.times(radius * width));
        Point normal = side.cross(firstTangent).unit();
        int color = (tint & 0xfefefe) >>> 1;
        final int segments = 3;
        for (int step = 1; step <= segments; step++) {
            double t = step / (double) segments, s = 1 - t;
            Point spine = foot.times(s * s).add(control.times(2 * s * t)).add(tip.times(t * t));
            Point nextNormal = side.cross(firstTangent.times(s).add(lastTangent.times(t))).unit();
            double nextWidth = t < .5 ? width + (1 - width) * Math.sin(t * Math.PI) : Math.sin(t * Math.PI);
            Point c = spine.add(side.times(radius * nextWidth)), d = spine.minus(side.times(radius * nextWidth));
            double nextV = bottom + t * (top - bottom);
            mesh.vertex(a, normal, u + radiusU * width, v, GRASS, color);
            mesh.vertex(b, normal, u - radiusU * width, v, GRASS, color);
            mesh.vertex(c, nextNormal, u - radiusU * nextWidth, nextV, GRASS, tint);
            if (step < segments) {
                mesh.vertex(a, normal, u + radiusU * width, v, GRASS, color);
                mesh.vertex(c, nextNormal, u - radiusU * nextWidth, nextV, GRASS, tint);
                mesh.vertex(d, nextNormal, u + radiusU * nextWidth, nextV, GRASS, tint);
            }
            a = d;
            b = c;
            width = nextWidth;
            v = nextV;
            normal = nextNormal;
            color = tint;
        }
    }

    // At a few pixels in height each curved blade represents a tuft of grass or a leafy spray.
    void distantCover(boolean shrub) {
        Random seeds = new Random(shrub ? 777 : 523);
        for (int i = 0; i < (shrub ? 25 : 19); i++) {
            double angle = TAU * (i * .61803398875),
                    radius = seeds.nextDouble() * (shrub ? .9 : .53);
            double dx = Math.cos(angle), dz = Math.sin(angle);
            Point foot = p(dx * radius, 0, dz * radius);
            double h = shrub ? .32 + .67 * seeds.nextDouble() : .24 + .66 * seeds.nextDouble();
            Point side = p(-dz, 0, dx).times(shrub ? .145 : .044);
            Point mid = foot.add(p(dx * .13, h * .65, dz * .13)),
                    tip = foot.add(p(dx * (shrub ? .49 : .23), h, dz * (shrub ? .49 : .23)));
            mesh.quad(
                    foot,
                    mid.add(side),
                    tip,
                    mid.minus(side),
                    37,
                    shrub ? 0x788352 : 0x85865a,
                    1,
                    1);
        }
    }

    void bankPrototype(ForestStands.Cover cover) {
        random.setSeed(913 + cover.ordinal());
        if (cover == ForestStands.Cover.SNAG) {
            // Stranded trunk with a broken root plate and bleached branch stubs.
            Point base = p(-1.9, .23, .04), tip = p(1.85, .13, .14);
            mesh.taperedTimber(base, tip, .24, .105, 11, BARK, 0xb7ada0);
            for (int i = 0; i < 7; i++) {
                double angle = i * TAU / 7;
                Point elbow = base.add(p(-.18, Math.sin(angle) * .34, Math.cos(angle) * .38));
                mesh.taperedTimber(base, elbow, .09, .055, 6, BARK, 0xb4a48f);
                mesh.taperedTimber(
                        elbow, elbow.add(p(-.27, .14, .11)), .055, .014, 6, BARK, 0xae9e8f);
            }
            for (int i = 0; i < 3; i++) {
                Point limb = base.add(tip.minus(base).times(.29 + i * .24));
                mesh.taperedTimber(
                        limb,
                        limb.add(p(.28, .30, i % 2 == 0 ? .24 : -.24)),
                        .079,
                        .028,
                        6,
                        BARK,
                        0xb8aea1);
            }
        } else if (cover == ForestStands.Cover.BRUSH) {
            shrub(p(0, 0, 0), 1.15);
            fern(p(.56, 0, .31), .91);
            fern(p(-.39, 0, .43), .64);
        } else {
            for (int i = 0; i < 6; i++)
                grass(random.nextDouble() - .5, 0, random.nextDouble() - .5);
            for (int i = 0; i < 12; i++) {
                double z = random.nextDouble() - .5,
                        x = random.nextDouble() - .5,
                        h = .45 + random.nextDouble() * .51;
                Point root = p(x, 0, z), top = p(x + .11, h, z + .07);
                mesh.taperedTimber(root, top, .009, .004, 4, GRASS, 0x95905b);
                mesh.taperedTimber(
                        top, top.add(p(.022, .11, .015)), .019, .007, 5, GRASS, 0x987b4c);
            }
        }
    }

    public void forest(ForestStands forest) {
        random.setSeed(41379);
        tree(forest, -7.2, 3.2, 15.6, true);
        tree(forest, -16.8, 4.9, 18, true);
        tree(forest, -13, -3, 13, true);
        tree(forest, -11.9, -11.8, 14, true);
        tree(forest, -4.1, -12.7, 9.2, true);
        tree(forest, -20, 10, 17, true);
        for (int i = 0; i < 20; i++) {
            double z = -14 - i * 1.52 + .65 * Math.sin(i * 4.);
            double x = coast(z) - 1.2 - 3.4 * random.nextDouble();
            tree(forest, x, z, 8.5 + 6.6 * random.nextDouble(), false);
        }
        for (int i = 0; i < 118; i++) {
            double z = -43 + random.nextDouble() * 79,
                    x = coast(z) - 2.3 - random.nextDouble() * 30;
            if ((z > -12 && z < 22 && x > -13) || inBuilding(x, z)) continue;
            // A break in the stand runs down to the landing. Its irregular edges
            // leave individual crowns silhouetted against the lake and admit low sun.
            double clearing = z - (4.3 - .38 * (x + 17) + 1.7 * Math.sin(.31 * x));
            if (Math.abs(clearing) < 2.8 && x > -31) continue;
            tree(forest, x, z, 10.4 + 9.8 * random.nextDouble(), Math.hypot(x + 4, z + 6) < 18);
        }
    }

    private void tree(ForestStands forest, double x, double z, double h, boolean near) {
        Point root = p(x, height(x, z) - .04, z);
        if (near) {
            forest.matureTrunk(root, h);
            tree(root, h, true, 20, true);
        } else forest.plant(root, h, random);
    }

    public void coniferPrototype(int tiers, boolean branchWood) {
        // Common root and leader for all detail levels. Angular positions are drawn from the same
        // seed.
        random.setSeed(1729);
        tree(p(0, 0, 0), 16, false, tiers, branchWood);
    }

    private void tree(Point base, double h, boolean near, int tiers, boolean branchWood) {
        double x = base.x(), y = base.y(), z = base.z();
        Point crown = p(x + .12, y + h, z - .11);
        boolean mature = h > 12;
        // The trunk tapers linearly. A single frustum has the same outline as the four
        // close-up sections, and the intermediate end caps cannot be seen from outside.
        int sections = branchWood ? 4 : 1;
        for (int segment = 0; segment < sections; segment++) {
            double lo = segment / (double) sections, hi = (segment + 1.) / sections;
            Point a = base.add(crown.minus(base).times(lo)),
                    b = base.add(crown.minus(base).times(hi));
            double radius = h * (mature ? .017 : .010);
            mesh.taperedTimber(
                    a,
                    b,
                    radius * (1 - lo),
                    Math.max(.006, radius * (1 - hi)),
                    near ? 11 : 5,
                    BARK,
                    0xc1aba0);
        }
        if (mature) {
            for (int k = 0; k < 8; k++) {
                double a = random.nextDouble() * TAU, level = .18 + .25 * random.nextDouble();
                if (!branchWood)
                    continue; // Bare 8 cm branch stubs are subpixel at this detail range.
                Point root = base.add(p(0, h * level, 0));
                Point elbow = root.add(p(Math.cos(a) * .7, .17, Math.sin(a) * .7));
                mesh.branch(root, elbow, elbow.add(p(Math.cos(a) * .41, .32, Math.sin(a) * .41)),
                        .083, .038, .007, 7, BARK, 0xbaafa0);
            }
        }
        // Long bare limbs on mature shoreline pines carry irregular clusters of younger shoots.
        double seed = random.nextDouble() * TAU;
        // In older pines the shaded lower crown self-prunes. Exposed shoots persist on
        // branch tips, with a different live crown length and windward side on each tree.
        boolean oldPine = near && mature;
        double crownBase = oldPine ? .40 + .10 * Math.sin(seed) : .28;
        for (int i = 0; i < tiers; i++) {
            double level = (i + .5) / tiers;
            double start = crownBase + (.99 - crownBase) * (level + .28 / tiers * Math.sin(2.13 * i + seed));
            int limbs = near ? 5 : 4;
            for (int j = 0; j < limbs; j++) {
                double a = seed + 2.40 * i + TAU * j / limbs + .88 * random.nextDouble();
                // Broken lower whorls leave gaps between the live boughs of older trees.
                if (oldPine && level < .67 && Math.sin(a * 2 + seed + .7 * i) > .60) continue;
                double light = .5 + .5 * Math.cos(a - seed + level);
                double len = h * (.15 + .09 * random.nextDouble()) * (.89 + .29 * light)
                        * Math.pow(1 - level, .65);
                Point dir = p(Math.cos(a), 0, Math.sin(a)), side = p(-dir.z(), 0, dir.x());
                Point root =
                        base.add(
                                p(.12 * start, h * (start + .020 * Math.sin(a + i)), -.11 * start));
                Point elbow = root.add(dir.times(len * .52)).add(p(0, len * (-.21 + .39 * level), 0));
                Point end = elbow.add(dir.times(len * .48)).add(side.times(.11 * len * Math.sin(a + i)))
                        .add(p(0, len * (.13 + .24 * level), 0));
                if (branchWood) {
                    mesh.branch(root, elbow, end, Math.max(.012, len * .032), .018, .006, 5, BARK, 0xb1a995);
                }
                int tint = random.nextBoolean() ? 0xc5c59d : 0xa5b298;
                double exposure = .5 + .5 * Math.cos(a - seed + .9 * i);
                double liveFrom = oldPine ? .14 + (1 - level) * (.18 + .32 * exposure) : .09;
                Point joint = root.add(elbow.minus(root).times(Math.min(1, 2 * liveFrom)));
                spray(joint, dir, (.97 - liveFrom) * len,
                        oldPine ? .29 : .37, .03 + .10 * level, -.18 + .26 * level, tint);
                int forks = near ? 6 : tiers >= 12 ? 5 : 2;
                for (int k = 0; k < forks; k++) {
                    double t = (.4 + k) / forks, sign = (k % 2 == 0 ? 1 : -1);
                    Point fork = elbow.add(end.minus(elbow).times(t));
                    Point axis = dir.times(.47 + .35 * t).add(side.times(sign * (.91 - .33 * t)));
                    double size = len * (.42 + .24 * random.nextDouble()) * (1 - .43 * t);
                    spray(fork, axis, size, .44, .03 + .17 * level,
                            -.30 + .41 * level + .16 * Math.sin(a + k), tint);
                    if (near && (!oldPine || t + .45 * level > .22 + .35 * exposure))
                        spray(
                                fork.add(axis.times(size * .33)),
                                dir,
                                size * .57,
                                .46,
                                .09,
                                -.18,
                                tint);
                }
                spray(end.minus(dir.times(.22 * len)), dir, .48 * len, .52, .15, .13, tint);
            }
        }
        for (int tier = 0; tier < 4; tier++)
            for (int j = 0; j < 5; j++) {
                double a = TAU * j / 5 + seed + tier * 1.92;
                spray(
                        crown.add(p(0, -h * (.060 - .014 * tier), 0)),
                        p(Math.cos(a), 0, Math.sin(a)),
                        h * (.033 - .007 * tier),
                        .40,
                        .04,
                        -.26,
                        0xa5b28a);
            }
    }

    private void spray(
            Point root, Point axis, double len, double width, double arch, double tipY, int tint) {
        Point side = p(-axis.z(), 0, axis.x());
        Point mid = root.add(axis.times(len * .46)).add(p(0, len * arch, 0));
        Point tip = root.add(axis.times(len)).add(p(0, len * tipY, 0));
        Point left = mid.add(side.times(len * width)).add(p(0, -len * width * .85, 0));
        Point right = mid.minus(side.times(len * width)).add(p(0, -len * width * .85, 0));
        Point ln = p(axis.x() * .24 + side.x() * .56, .8, axis.z() * .24 + side.z() * .56);
        Point rn = p(axis.x() * .24 - side.x() * .56, .8, axis.z() * .24 - side.z() * .56);
        Point leader = p(-arch * axis.x(), 1, -arch * axis.z()).unit();
        Point terminal = p((arch-tipY)*axis.x(), 1, (arch-tipY)*axis.z()).unit();
        // Needle clusters curve over the central twig. Sharing the ridge vertices
        // also lets the indexed near mesh transform each point only once.
        mesh.vertex(root, leader, 0, .5, PINE, tint);
        mesh.vertex(mid, leader, .46, .5, PINE, tint);
        mesh.vertex(left, ln, .46, 0, PINE, tint);
        mesh.vertex(root, leader, 0, .5, PINE, tint);
        mesh.vertex(right, rn, .46, 1, PINE, tint);
        mesh.vertex(mid, leader, .46, .5, PINE, tint);
        mesh.vertex(mid, leader, .46, .5, PINE, tint);
        mesh.vertex(tip, terminal, 1, .5, PINE, tint);
        mesh.vertex(left, ln, .46, 0, PINE, tint);
        mesh.vertex(mid, leader, .46, .5, PINE, tint);
        mesh.vertex(right, rn, .46, 1, PINE, tint);
        mesh.vertex(tip, terminal, 1, .5, PINE, tint);
    }

}
