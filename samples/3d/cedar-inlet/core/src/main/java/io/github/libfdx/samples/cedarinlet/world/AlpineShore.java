package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Random;
import java.util.function.DoubleToIntFunction;
import java.util.function.ObjIntConsumer;

/** Builds the local bank and vegetation. Shoreline objects share the same elevation function. */
public final class AlpineShore {
    private static final double TAU = 2 * Math.PI;
    // Spend the eight strips at the waterline and on dry ground. The outer strips descend into the lake bed.
    private static final double[] RIM_LEVELS = {0, .4, .8, 1.2, 1.6, 2.1, 3, 5, 8};
    // Only widen the warehouse side. Keep the dock, the trail and the detailed bank grid fixed.
    private static final double YARD_START = 19.4;
    private static final double[] BANKS = stations(-26.1, 121, AlpineShore::bankSteps);
    private static final double[] ROWS = stations(-49, 205, AlpineShore::rowSteps);
    private static final double LAST_BANK = BANKS[BANKS.length - 1];
    private static final double LAST_ROW = ROWS[ROWS.length - 1];
    private final SceneryMesh mesh;
    private final ShoreStones stones;
    private final Random random = new Random(94079);
    private final HashMap<Integer, ArrayList<GrassRoot>> grassRoots = new HashMap<>();

    private record GrassRoot(double x, double z, double inverseWidth, double inverseDepth) {}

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
                if (j == 0 || j == 11) {
                    // One triangle reaches each pole. Two coincident corners
                    // would produce a zero-area triangle in every longitude.
                    Point pole = p(0, j == 0 ? -18000 : 18000, 0);
                    Point left = skyPoint(a, j == 0 ? high : low);
                    Point right = skyPoint(b, j == 0 ? high : low);
                    mesh.vertex(j == 0 ? pole : left, pole.unit(), 0, 0, HORIZON, WHITE);
                    mesh.vertex(right, pole.unit(), 1, 1, HORIZON, WHITE);
                    mesh.vertex(j == 0 ? left : pole, pole.unit(), 0, 1, HORIZON, WHITE);
                    continue;
                }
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
        // The porch and footpath rest on a low gravel fan. Keep enough
        // ground beyond the graded path for a sloping, broken waterline.
        double apron = (z + 6.75) / 5.1;
        double gravel = Math.exp(-apron * apron) * (3.43 + .28 * Math.sin(2.1 * z) + .21 * Math.sin(.87 * z));
        return .28 * z
                - .7
                + gravel
                + 1.21 * Math.sin(.24 * z + 1)
                + .46 * Math.sin(.52 * z)
                + 2.65 * Math.exp(-landing * landing)
                + 2.3 * Math.exp(-foreground * foreground)
                + 7.8 * Math.exp(-woodedPoint * woodedPoint);
    }

    // Ease the submerged slope into the deep bed with zero grade at the toe.
    private static double shelf(double distance) {
        if (distance <= 12) return -.17 - .56 * distance;
        double t = Math.min(1., (distance - 12) / 23);
        return -6.89 - t * (12.88 - t * (1.43 + 3.34 * t));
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
                        ? shelf(-bank)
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
        return Warehouse.grade(x, z, Landing.grade(x, z, cx, cz, ground));
    }

    // The shoreline rows move with the coast. Interpolate the same diagonal used by groundSurface.
    static double surfaceHeight(double x, double z) {
        double row = -49 + .5 * Math.floor((z + 49) * 2);
        double dz = .5 / rowSteps(row);
        double z0 = row + dz * Math.floor((z - row) / dz), z1 = z0 + dz;
        double v = (z - z0) / dz, c0 = coast(z0), c1 = coast(z1);
        double bank = c0 + v * (c1 - c0) - x;
        double scale0 = 1, scale1 = 1;
        if (bank > YARD_START) {
            scale0 += widening(z0) / (LAST_BANK - YARD_START);
            scale1 += widening(z1) / (LAST_BANK - YARD_START);
            bank = YARD_START + (bank - YARD_START) / (scale0 + v * (scale1 - scale0));
        }
        double col = -26.1 + .5 * Math.floor((bank + 26.1) * 2);
        double db = .5 / bankSteps(col);
        double b0 = col + db * Math.floor((bank - col) / db), b1 = b0 + db;
        // The west row widths vary. Intersect the diagonal in world space.
        double w = (bank - b0) * (scale0 + v * (scale1 - scale0)) / db;
        double u = w <= v * scale1 ? w / scale1 : v + (w - v * scale1) / scale0;
        double a = height(bankX(b0, z0), z0), c = height(bankX(b1, z1), z1);
        return u <= v ? (1 - v) * a + (v - u) * height(bankX(b0, z1), z1) + u * c
                : (1 - u) * a + v * c + (u - v) * height(bankX(b1, z0), z0);
    }

    /** Next row, bank column or shared diagonal crossed by a line on the detailed shore mesh. */
    static double nextGroundEdge(Point from, Point to, double after) {
        double dx = to.x() - from.x(), dz = to.z() - from.z();
        double inside = Math.min(1, after + .000002), z = from.z() + inside * dz;
        double row = -49 + .5 * Math.floor((z + 49) * 2);
        double depth = .5 / rowSteps(row), z0 = row + depth * Math.floor((z - row) / depth);
        double coast0 = coast(z0), coastSlope = (coast(z0 + depth) - coast0) / depth;
        double bank0 = coast0 + (from.z() - z0) * coastSlope - from.x(), db = dz * coastSlope - dx;
        double bank = bank0 + inside * db;
        double v = (from.z() - z0) / depth, dv = dz / depth;
        double scale = 1, rate = 0, farScale = 1;
        if (bank > YARD_START) {
            double nearScale = 1 + widening(z0) / (LAST_BANK - YARD_START);
            farScale += widening(z0 + depth) / (LAST_BANK - YARD_START);
            scale = nearScale + v * (farScale - nearScale);
            rate = dv * (farScale - nearScale);
            bank = YARD_START + (bank - YARD_START) / (scale + inside * rate);
        }
        double col = -26.1 + .5 * Math.floor((bank + 26.1) * 2);
        double width = .5 / bankSteps(col), b0 = col + width * Math.floor((bank - col) / width);
        double next = 1;
        if (Math.abs(dz) > 1e-10) next = Math.min(next, ((dz > 0 ? z0 + depth : z0) - from.z()) / dz);
        // Measure from the moving edge of this column. The opposite edge
        // moves by an additional width * rate, and the diagonal ends at z1.
        double offset = bank0 - b0 - (b0 - YARD_START) * (scale - 1);
        double speed = db - (b0 - YARD_START) * rate;
        if (speed < -1e-10) next = Math.min(next, -offset / speed);
        if (speed > width * rate + 1e-10) next = Math.min(next, (width * scale - offset) / (speed - width * rate));
        double slope = speed - width * farScale * dv;
        if (Math.abs(slope) > 1e-10) {
            double diagonal = (width * farScale * v - offset) / slope;
            if (diagonal > inside) next = Math.min(next, diagonal);
        }
        return next > after + 1e-8 ? next : 1;
    }

    /** A small, camera-local sample of the same grade until the fitted soil pages arrive. */
    public static void previewGround(SceneryMesh mesh) {
        var row = new Point[61];
        for (int z = -50; z <= 46; z += 2) {
            Point left = null;
            for (int i = 0; i < row.length; i++) {
                double x = coast(z) + (i - 59) * .75;
                var next = p(x, height(x, z), z);
                if (i > 0 && row[i] != null) mesh.quad(left, row[i - 1], next, row[i], EARTH, 0x40ffff, 1, 1);
                left = row[i];
                row[i] = next;
            }
        }
    }

    public void groundSurface() {
        double[] banks = BANKS, rows = ROWS;
        outerBank(banks, rows);
        GroundVertex[] near = new GroundVertex[banks.length], far = new GroundVertex[banks.length];
        sampleRow(near, banks, rows[0]);
        for (int row = 1; row < rows.length; row++) {
            mesh.budget.checkpoint();
            sampleRow(far, banks, rows[row]);
            for (int i = 0; i + 1 < banks.length; i++)
                mesh.groundQuad(near[i], near[i + 1], far[i + 1], far[i], EARTH);
            GroundVertex[] swap = near;
            near = far;
            far = swap;
        }
    }

    private static double[] stations(double start, int intervals, DoubleToIntFunction subdivisions) {
        double[] values = new double[3 * intervals + 1];
        int used = 0;
        for (int i = 0; i < intervals; i++) {
            double position = start + .5 * i;
            int steps = subdivisions.applyAsInt(position);
            for (int j = 0; j < steps; j++) values[used++] = position + .5 * j / steps;
        }
        values[used++] = start + .5 * intervals;
        return Arrays.copyOf(values, used);
    }

    public void plantGround() {
        plantGround(mesh);
    }

    /** Keep the photographed sedges and ferns together for fine leaf edges near the viewer. */
    public void plantGround(SceneryMesh foliage) {
        cobbleBeds();
        for (int i = 0; i < 320; i++) {
            mesh.budget.checkpoint();
            double z = -29 + random.nextDouble() * 55;
            double distance = (random.nextDouble() * random.nextDouble() * 7) - .9;
            double x = coast(z) - distance;
            if (inBuilding(x, z) || inDock(x, z)) continue;
            double r = (.10 + .72 * Math.pow(random.nextDouble(), 2)) * (distance < 1.2 ? 1.4 : 1);
            if (Landing.reserved(x, z, r)) continue;
            stones.place(
                    random.nextInt(stones.count()),
                    p(x, surfaceHeight(x, z), z),
                    r,
                    random.nextDouble() * TAU);
        }
        // Broken outcrops hold the bank while finer cobbles collect along the waterline.
        for (int i = 0; i < 720; i++) {
            mesh.budget.checkpoint();
            double z = -30 + random.nextDouble() * 51, bank = random.nextDouble() * 1.80 - .30;
            double x = coast(z) - bank;
            if (inDock(x, z) || inBuilding(x, z)) continue;
            double r = .032 + .20 * Math.pow(random.nextDouble(), 2);
            stones.place(
                    random.nextInt(stones.count()),
                    p(x, surfaceHeight(x, z), z),
                    r,
                    random.nextDouble() * TAU);
        }
        // Preserve the landmark silhouettes even when the scatter above changes.
        landmark(-.68, 12.8, .86, 3, 2.779451);
        landmark(-1.32, 12.9, .59, 3, 5.681087);
        landmark(3.65, 13.5, .59, 1, .077475);
        landmark(-2.05, 7.2, .81, 4, .185544);
        landmark(-1.25, 7.4, .48, 0, .297701);
        landmark(1.41, -22.2, .69, 1, 1.536498);
        landmark(-.17, -19.7, .75, 4, 1.236471);
        pathShoulders();
        // Sedges spread in colonies where the bank holds water. Broken edges and bare
        // gravel between colonies keep the path and the waterline readable.
        boolean boulderSedgePlaced = false;
        var terrain = stones.terrain();
        var sedges = new SedgeTuft(foliage, terrain);
        for (int i = 0; i < 410; i++) {
            mesh.budget.checkpoint();
            double z = -26 + random.nextDouble() * 51,
                    x = coast(z) - .35 - random.nextDouble() * 12;
            int clumps = 3 + random.nextInt(6);
            for (int j = 0; j < clumps; j++) {
                double cx = x + .95 * (random.nextDouble() - random.nextDouble());
                double cz = z + 1.6 * (random.nextDouble() - random.nextDouble());
                if (!canPlant(cx, cz)) continue;
                boolean replace = !boulderSedgePlaced && SedgeTuft.atBoulder(cx, cz);
                var site = sedges.plant(cx, cz, random, replace);
                if (replace) boulderSedgePlaced = true;
                if (site == null) continue;
                shadeRoot(site.x(), site.z(), replace ? .35 : .65 * site.size(), replace ? .29 : .54 * site.size());
                terrain.reserveGrass(site.x(), site.z(), replace ? .54 : 2.3 * site.size() + GroundCoverSite.WIND);
            }
        }
        if (!boulderSedgePlaced && sedges.fill()) {
            shadeRoot(SedgeTuft.X, SedgeTuft.Z, .35, .29);
            terrain.reserveGrass(SedgeTuft.X, SedgeTuft.Z, .54);
        }
        pathTussocks(sedges, terrain);
        record FernSite(double x, double z, ShoreFern fern) {}
        var ferns = new ArrayList<FernSite>();
        int specimen = -1;
        double nearestFern = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 440; i++) {
            mesh.budget.checkpoint();
            double z = -22 + random.nextDouble() * 48,
                    x = coast(z) - .75 - 12 * random.nextDouble();
            if (inBuilding(x, z) || inDock(x, z)) continue;
            double distance = Math.hypot(x - ShoreFern.X, z - ShoreFern.Z);
            if (distance < nearestFern) {
                nearestFern = distance;
                specimen = ferns.size();
            }
            double size = .20 + .31 * random.nextDouble();
            ferns.add(new FernSite(x, z, ShoreFern.varied(foliage, terrain, size, random)));
        }
        if (specimen >= 0 && !new ShoreFern(foliage, terrain).plant()) specimen = -1;
        for (int i = 0; i < ferns.size(); i++) {
            mesh.budget.checkpoint();
            if (i == specimen) continue;
            var site = ferns.get(i);
            for (int j = 0; j < 9; j++) {
                double angle = (i + j) * 2.39996, distance = j == 0 ? 0 : .21 + .075 * j;
                double x = site.x + Math.cos(angle) * distance, z = site.z + Math.sin(angle) * distance;
                if (!canPlant(x, z) || j > 0 && terrain.nearGrassRoot(x, z, .18)) continue;
                if (site.fern.plantAt(x, z, 7)) break;
            }
        }
        var brush = new ShoreShrub(mesh, terrain);
        for (int i = 0; i < 520; i++) {
            mesh.budget.checkpoint();
            double z = -28 + random.nextDouble() * 54;
            double x = coast(z) - .55 - 18 * Math.pow(random.nextDouble(), 1.6);
            if (inBuilding(x, z) || inDock(x, z) || height(x, z) < .14) continue;
            double patch = .5 + .5 * Math.sin(.95 * x - .71 * z) * Math.cos(.33 * z + .7 * x);
            if (patch < .46) continue;
            double size = .21 + .52 * patch * random.nextDouble();
            Point root = brush.plant(x, z, size, random);
            if (root != null) {
                shadeRoot(root.x(), root.z(), .64 * size, .63 * size);
                terrain.reserveGrass(root.x(), root.z(), size);
            }
        }
        new ShoreGrass(mesh, terrain).plant(this);
        skirtGravel();
    }

    // Place stones before fitting blades. Independent seeds allow the border to
    // change without reseeding the rest of the island.
    private void pathShoulders() {
        var terrain = stones.terrain();
        var gravel = new Random(901375);
        for (int bed = 0; bed < 41; bed++) {
            mesh.budget.checkpoint();
            int side = gravel.nextDouble() < .44 ? 1 : -1;
            double start = -7.3 + gravel.nextDouble() * 11.6;
            double offset = .85 + gravel.nextDouble() * .52;
            for (int j = 0; j < 8; j++) {
                double z = start + .31 * gravel.nextGaussian();
                double x = Landing.trailX(z) + side * (offset + .22 * gravel.nextGaussian());
                double size = j == 0 ? .21 + .19 * gravel.nextDouble() : .038 + .112 * Math.pow(gravel.nextDouble(), 2);
                int shape = gravel.nextInt(stones.count());
                double span = stones.radius(shape) * size;
                if (!Landing.onVerge(x, z, span) || terrain.blocksPlant(x, z, .74 * span)) continue;
                stones.outcrop(shape, p(x, surfaceHeight(x, z), z), (float) size, gravel.nextDouble() * TAU);
            }
        }
    }

    // Splash from the roof and meltwater wash loose gravel into short runs
    // along the three exposed foundation walls. Stay off the porch and path.
    private void skirtGravel() {
        var lake = stones.terrain();
        var gravel = new Random(670304);
        for (int side = -1; side <= 1; side++) {
            for (int run = 0; run < 24; run++) {
                mesh.budget.checkpoint();
                double along = -3.1 + 6.29 * gravel.nextDouble();
                double offset = .036 + .23 * gravel.nextDouble();
                int count = 5 + gravel.nextInt(11);
                for (int i = 0; i < count; i++) {
                    double position = along + .22 * gravel.nextGaussian();
                    double size = .013 + .048 * Math.pow(gravel.nextDouble(), 2);
                    int shape = gravel.nextInt(stones.count());
                    double span = size * stones.radius(shape);
                    double gap = offset + .072 * gravel.nextGaussian();
                    if (gap < span || gap > .39 || Math.abs(position) > 3.16) continue;
                    double x = side == 0 ? position : side * (3.15 + gap);
                    double z = side == 0 ? -3.33 - gap : position;
                    Point site = Boathouse.world(x - 7, 0, z - 7.2);
                    if (lake.blocksPlant(site.x(), site.z(), .92 * span)
                            || lake.stoneTouchesGrass(BasinFloor.FIRST_STONE + shape, site.x(), site.z(), size)) continue;
                    double y = lake.plantingHeight(site.x(), site.z());
                    stones.place(shape, p(site.x(), y, site.z()), size, TAU * gravel.nextDouble());
                    // Piles also catch needles in the sheltered drip line.
                    if (i < 2) shadeRoot(site.x(), site.z(), .14 + 2.6 * size, .136 + 1.6 * size);
                }
            }
        }
    }

    private void pathTussocks(SedgeTuft sedges, LakeTerrain terrain) {
        var seed = new Random(762831);
        for (int bed = 0; bed < 67; bed++) {
            mesh.budget.checkpoint();
            int side = seed.nextBoolean() ? 1 : -1;
            double start = -7 + seed.nextDouble() * 11.4;
            double offset = .77 + seed.nextDouble() * .78;
            for (int j = 0; j < 7; j++) {
                double z = start + .39 * seed.nextGaussian();
                double x = Landing.trailX(z) + side * (offset + .24 * seed.nextGaussian());
                double size = .101 + .17 * seed.nextDouble();
                if (!Landing.onVerge(x, z, .53 * size + GroundCoverSite.WIND)
                        || terrain.nearGrassRoot(x, z, .71 * size)
                        || !sedges.verge(x, z, size, seed)) continue;
                shadeRoot(x, z, .88 * size, .83 * size);
                terrain.reserveGrass(x, z, 2.3 * size + GroundCoverSite.WIND);
            }
        }
    }

    private void landmark(double x, double z, double radius, int shape, double angle) {
        stones.placeLandmark(shape, p(x, surfaceHeight(x, z), z), radius, angle);
    }

    private void cobbleBeds() {
        Random gravel = new Random(6671);
        for (int cluster = 0; cluster < 86; cluster++) {
            mesh.budget.checkpoint();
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
                        p(x, ground, z),
                        r,
                        gravel.nextDouble() * TAU);
            }
        }
    }

    public static boolean inBuilding(double x, double z) {
        return inBuilding(x, z, 0);
    }

    /** Include the space required to turn a body of the given radius beside a wall. */
    public static boolean inBuilding(double x, double z, double radius) {
        return Warehouse.reserved(x, z, .4) || inCabin(x, z, radius);
    }

    static boolean inCabin(double x, double z) {
        return inCabin(x, z, 0);
    }

    private static boolean inCabin(double x, double z, double radius) {
        double cx = cabinX(x, z), cz = cabinZ(x, z);
        return cx > -10.65 - radius && cx < -3.53 + radius
                        && cz > -10.95 - radius && cz < -1.40 + radius
                || Math.abs(cx + 7.11) < 1.19 + radius
                        && cz > Landing.PORCH_Z - .2 - radius
                        && cz < Landing.PORCH_Z + 2.2 + radius;
    }

    static double cabinX(double x, double z) {
        return -7
                + Math.cos(Boathouse.YAW) * (x - Boathouse.X)
                - Math.sin(Boathouse.YAW) * (z - Boathouse.Z);
    }

    static double cabinZ(double x, double z) {
        return -7.2
                + Math.sin(Boathouse.YAW) * (x - Boathouse.X)
                + Math.cos(Boathouse.YAW) * (z - Boathouse.Z);
    }

    private static boolean inDock(double x, double z) {
        return Landing.reserved(x, z, .30);
    }

    static boolean canPlant(double x, double z) {
        return x <= coast(z) - .25 && !inBuilding(x, z) && !inDock(x, z) && !Landing.reserved(x, z, .12);
    }

    static double meadowWeight(double x, double z) {
        double upland = Math.clamp(Math.max(Math.abs(z) - 25, coast(z) - x - 11.8) / 3., 0., 1.);
        if (upland == 1) return 1;
        double opening = .63 + .26 * Math.sin(.54 * x + .34 * z + Math.sin(.82 * z))
                + .11 * Math.cos(x * 1.41 - z * 1.82);
        return Math.max(upland, opening);
    }

    // Continue the surveyed bank into a rounded peninsula beyond the detailed half-metre mesh.
    // Each first ring uses the exact boundary vertices of that mesh, including its submerged end.
    private static int bankSteps(double along) {
        return along >= -9 && along < 15 ? 3 : 1;
    }

    private static int rowSteps(double z) {
        return z >= -12 && z < 16 ? 3 : 1;
    }

    private void outerBank(double[] banks, double[] rows) {
        int cols = banks.length - 1, lines = rows.length - 1, perimeter = 2 * (cols + lines);
        Point[][] rings = new Point[RIM_LEVELS.length][perimeter];
        for (int r = 0; r < rings.length; r++) {
            Point[] ring = rings[r];
            for (int i = 0; i < cols; i++) {
                ring[i] = rim(banks[i], rows[0], RIM_LEVELS[r]);
                ring[cols + lines + i] = rim(banks[cols - i], rows[lines], RIM_LEVELS[r]);
            }
            for (int i = 0; i < lines; i++) {
                ring[cols + i] = rim(banks[cols], rows[i], RIM_LEVELS[r]);
                ring[2 * cols + lines + i] = rim(banks[0], rows[lines - i], RIM_LEVELS[r]);
            }
        }
        GroundVertex[] inner = new GroundVertex[perimeter], outer = new GroundVertex[perimeter];
        for (int i = 0; i < perimeter; i++) inner[i] = landingVertex(rings[0][i]);
        for (int r = 1; r < rings.length; r++) {
            Point[] ring = rings[r], beyond = rings[Math.min(r + 1, rings.length - 1)];
            for (int i = 0; i < perimeter; i++) {
                Point around = ring[(i + 1) % perimeter].minus(ring[(i + perimeter - 1) % perimeter]);
                Point outward = beyond[i].minus(rings[r - 1][i]);
                outer[i] = mesh.bankPoint(ring[i], outward.cross(around).unit(), 0x00ffff);
            }
            for (int i = 0; i < perimeter; i++) {
                int j = (i + 1) % perimeter;
                // Keep the survey diagonal on all four sides, including where the loop reverses.
                if (i < cols + lines) mesh.groundQuad(inner[i], outer[i], outer[j], inner[j], EARTH);
                else mesh.groundQuad(inner[j], inner[i], outer[i], outer[j], EARTH);
            }
            GroundVertex[] swap = inner;
            inner = outer;
            outer = swap;
        }
    }

    private static double widening(double z) {
        double t = Math.clamp((z + 16) / 29, 0., 1.);
        return 20 * t * t * (3 - 2 * t);
    }

    private static double bankX(double bank, double z) {
        double t = Math.clamp((bank - YARD_START) / (LAST_BANK - YARD_START), 0., 1.);
        return coast(z) - bank - t * widening(z);
    }

    private static Point rim(double bank, double z, double ring) {
        double u = (bank - BANKS[0]) / (LAST_BANK - BANKS[0]);
        z += ring * (-5 + 10 * (z - ROWS[0]) / (LAST_ROW - ROWS[0]));
        double x = bankX(bank, z) + ring * (3 - 8 * u);
        return p(x, rimHeight(x, z, ring), z);
    }

    // The basin uses these exact edges, in increasing x or z order.
    static Point[] bedEdge(boolean alongX, boolean high) {
        Point[] edge = new Point[alongX ? BANKS.length : ROWS.length];
        double ring = RIM_LEVELS[RIM_LEVELS.length - 1];
        for (int i = 0; i < edge.length; i++) {
            edge[i] = alongX ? rim(BANKS[edge.length - 1 - i], high ? LAST_ROW : ROWS[0], ring)
                    : rim(high ? BANKS[0] : LAST_BANK, ROWS[i], ring);
        }
        return edge;
    }

    static double rimDistance(double x, double z) {
        double bank = coast(z) - x;
        return Math.max(Math.max((BANKS[0] - bank) / 3, (bank - LAST_BANK - widening(z)) / 5),
                Math.max((ROWS[0] - z) / 5, (z - LAST_ROW) / 5));
    }

    static double rimHeight(double x, double z, double ring) {
        double fade = ring / 8.;
        fade = fade * fade * (3 - 2 * fade);
        return height(x, z) * (1 - fade) - InletBed.DEPTH * fade;
    }

    void shadeRoot(double x, double z, double width, double depth) {
        var root = new GrassRoot(x, z, 1 / width, 1 / depth);
        for (int bx = (int) Math.floor(x - width); bx <= Math.floor(x + width); bx++) {
            for (int bz = (int) Math.floor(z - depth); bz <= Math.floor(z + depth); bz++) {
                grassRoots.computeIfAbsent(bx << 16 | (bz & 0xffff), key -> new ArrayList<>()).add(root);
            }
        }
    }

    public void shadeGround(int first) {
        mesh.shadeGround(first, this);
    }

    int groundVisibility(double x, double z) {
        var roots = grassRoots.get((int) Math.floor(x) << 16 | ((int) Math.floor(z) & 0xffff));
        double cover = 0;
        if (roots != null) {
            for (var root : roots) {
                double dx = (x - root.x) * root.inverseWidth, dz = (z - root.z) * root.inverseDepth;
                cover = Math.max(cover, 1 - dx * dx - dz * dz);
            }
        }
        return 255 - (int) Math.round(153 * cover * cover);
    }

    private void sampleRow(GroundVertex[] row, double[] banks, double z) {
        for (int i = 0; i < row.length; i++) {
            double x = bankX(banks[i], z);
            row[i] = landingVertex(p(x, height(x, z), z));
        }
    }

    private GroundVertex landingVertex(Point position) {
        double x = position.x(), z = position.z();
        Point n = p(height(x - .1, z) - height(x + .1, z), .2, height(x, z - .1) - height(x, z + .1)).unit();
        // RGB stores path coverage, visible soil between plants and visible sky under timbers.
        int track = (int) Math.round(255 * Math.max(Landing.trail(x, z), Warehouse.approach(x, z)));
        int sky = (int) Math.round(255 * Landing.visibility(x, z));
        int visibility = grassRoots.isEmpty() ? 255 : groundVisibility(x, z);
        return mesh.bankPoint(position, n, (track << 16) | (visibility << 8) | sky);
    }

    public void forest(ForestStands forest) {
        forest(forest, null);
    }

    // The window bake needs the vertex range of each individually grown tree.
    void forest(ForestStands forest, ObjIntConsumer<Point> start) {
        random.setSeed(41379);
        tree(forest, start, -7.2, 3.2, 15.6, true);
        tree(forest, start, -16.8, 4.9, 18, true);
        // Allow the full swept boughs to clear the cabin's rear corners.
        tree(forest, start, -15.6, -2.5, 13, true);
        tree(forest, start, -13.7, -14, 14, true);
        tree(forest, start, -6, -13.4, 9.2, true);
        tree(forest, start, -20, 10, 17, true);
        for (int i = 0; i < 20; i++) {
            double z = -14 - i * 1.52 + .65 * Math.sin(i * 4.);
            double x = coast(z) - 1.2 - 3.4 * random.nextDouble();
            tree(forest, start, x, z, 8.5 + 6.6 * random.nextDouble(), false);
        }
        for (int i = 0; i < 118; i++) {
            mesh.budget.checkpoint();
            double z = -43 + random.nextDouble() * 79,
                    x = coast(z) - 2.3 - random.nextDouble() * 30;
            if ((z > -12 && z < 22 && x > -13) || inBuilding(x, z)) continue;
            // A break in the stand runs down to the landing. Its irregular edges
            // leave individual crowns silhouetted against the lake and admit low sun.
            double clearing = z - (4.3 - .38 * (x + 17) + 1.7 * Math.sin(.31 * x));
            if (Math.abs(clearing) < 2.8 && x > -31) continue;
            tree(forest, start, x, z, 10.4 + 9.8 * random.nextDouble(), Math.hypot(x + 4, z + 6) < 18);
        }
    }

    private void tree(ForestStands forest, ObjIntConsumer<Point> start, double x, double z, double h, boolean near) {
        if (Warehouse.reserved(x, z, 2.2) || Warehouse.approach(x, z) > 0) return;
        Point root = treeSite(forest.terrain, x, z, h);
        if (near) {
            forest.matureTrunk(root, h);
            int first = mesh.count();
            if (start != null) start.accept(root, first);
            shoreTree(root, h, forest.terrain, FirCrown.at(root));
            mesh.shadeFirCrown(first, root, h);
            mesh.rigTree(first, root, h);
        } else forest.plant(root, h, random);
    }

    // Preserve the crown variety and the random sequence of the rest of the stand.
    // Give the two flared bases room to grow even where their canopies overlap.
    private static Point treeSite(LakeTerrain terrain, double x, double z, double height) {
        Point start = p(x, surfaceHeight(x, z), z);
        double space = .048 * height;
        if (!terrain.nearTrunk(x, z, space)) return start;
        FirCrown form = FirCrown.at(start);
        for (int k = 1; k <= 96; k++) {
            double angle = k * 2.399963 + x + z, r = .24 * Math.sqrt(k);
            double a = x + r * Math.cos(angle), b = z + r * Math.sin(angle);
            if (terrain.nearTrunk(a, b, space) || inBuilding(a, b) || inDock(a, b)
                    || Warehouse.reserved(a, b, 2.2) || Warehouse.approach(a, b) > 0 || Landing.trail(a, b) > .05)
                continue;
            Point site = p(a, surfaceHeight(a, b), b);
            if (site.y() > .45 && FirCrown.at(site) == form) return site;
        }
        return start;
    }

    static Point stemAt(Point base, double height, double t, FirCrown form) {
        double bow = height * Math.sin(Math.PI * t) * t * (.022 + .047 * form.asymmetry);
        double turn = base.x() * .71 + base.z() * .38 + form.ordinal() * 2.4 + .55 * t;
        return base.add(p(.12 * t + bow * Math.cos(turn), height * t, -.11 * t + bow * Math.sin(turn)));
    }

    // Hermite interpolation follows the limb through each attachment, including the fork bearing the needles.
    private static Point limbAt(Point[] knots, int span, double t) {
        Point a = knots[span], b = knots[span + 1];
        double length = b.minus(a).length(), s = 1 - t;
        Point in = b.minus(knots[Math.max(0, span - 1)]).unit();
        Point out = knots[Math.min(knots.length - 1, span + 2)].minus(a).unit();
        return a.add(b.minus(a).times(t * t * (3 - 2 * t)))
                .add(in.times(length * t * s * s)).minus(out.times(length * s * t * t));
    }

    // Interpolate the centerline between the same rings used for the bark.
    // A continuous spline or a horizontal offset can leave a gap on bent branches.
    private static Point onLimb(Point[] path, double step) {
        int span = Math.min((int) step, path.length - 2);
        return path[span].add(path[span + 1].minus(path[span]).times(step - span));
    }

    private void brokenFork(Point joint, Point across, Point forward, double span, double seed) {
        Point dir = across.times(.62 * Math.sin(seed * 5.)).add(forward.times(.47));
        span *= .68 + .18 * Math.sin(seed * 5.8);
        Point elbow = joint.add(dir.times(span)).add(p(0, span * .35 * Math.sin(seed * 2.81), 0));
        Point end = elbow.add(dir.times(.3 * span)).add(p(0, span * (.17 + .28 * Math.cos(seed)), 0));
        mesh.limb(new Point[]{joint, elbow, end}, new double[]{.011, .006, .002}, 3, 0xab9c86);
    }

    // Lower lateral branches self-prune in shade. The younger ends still have needles
    // where gaps between adjacent boughs admit enough light.
    private void laterals(Point[] limb, Point dir, Point side, double length, double level, double seed, int tint) {
        for (int i = 0; i < 3; i++) {
            double sign = (i == 1 ? 1 : -1) * Math.copySign(1., Math.cos(seed));
            double angle = seed * 3.61 + i * 5.6;
            double t = .20 + .20 * Math.sin(angle);
            double size = length * (.176 + .071 * i + .068 * Math.cos(angle));
            Point joint = onLimb(limb, i == 0 ? 2 + t : 3 + .54 * (i - 1) + t);
            Point out = side.times(sign * (.77 + .15 * Math.sin(angle))).add(dir.times(.48 + .13 * Math.cos(angle)));
            if (i == 0 && Math.sin(seed * 7.2) < .38) {
                brokenFork(joint, side, dir, .85 * size, angle);
                continue;
            }
            double lift = .19 * Math.sin(1.97 * angle) + .28 * level - .11;
            Point crook = joint.add(out.times(.53 * size)).add(p(0, size * (lift - .085), 0));
            Point end = crook.add(dir.times(size * .39)).add(side.times(size * .24 * sign))
                    .add(p(0, size * (.027 + .16 * Math.cos(seed)), 0));
            double radius = .016 * size;
            mesh.limb(new Point[]{joint, crook, end}, new double[]{radius, radius * .63, .003}, 3, 0x938d7a);
            Point onward = dir.add(out.times(.43)).unit();
            double drape = -.28 + .21 * Math.cos(2.79 * angle);
            spray(crook, out, size * .76, .35, .07, drape, tint);
            spray(end, onward, size * .71, .37, .06, .15 + .11 * Math.sin(angle), tint);
            if (i == 2) {
                spray(end, dir.minus(side.times(sign * .52)), size * .61, .37, .05, drape, tint);
                spray(crook, dir, size * .83, .33, .04, drape - .15, tint);
            }
        }
    }

    // The main limb and its hanging shoots share the same growth direction.
    // Keep them clear of rising ground and arch over the freight path.
    private static double branchSlope(Point root, Point dir, double len, double level, double droop) {
        double x = root.x() + dir.x() * len * .84, z = root.z() + dir.z() * len * .84;
        double grade = surfaceHeight(x, z);
        if (root.y() - grade < 1.8 * len) {
            double outer = surfaceHeight(x + .38 * dir.x() * len, z + .38 * dir.z() * len);
            double lift = (Math.max(grade, outer) + .19 - root.y()) / len;
            droop = Math.max(droop, .34 + .66 * lift - .39 * level);
        }
        double reach = 1.32 + .69 * len - Warehouse.approachDistance(x, z);
        if (len > 1.5 && reach > 0) {
            double clear = grade + 3.28 + .17 * len;
            double target = Math.min(.18, (clear - root.y()) / len - .39 * level);
            double s = Math.min(1., reach / (.42 * len));
            droop += Math.max(0., target - droop) * s * s * (3 - 2 * s);
        }
        return droop;
    }

    private void shoreTree(Point base, double h, LakeTerrain terrain, FirCrown form) {
        int tiers = 20;
        double x = base.x(), y = base.y(), z = base.z();
        Point crown = stemAt(base, h, 1, form);
        boolean mature = h > 12;
        FirStem.build(mesh, base, h, form, terrain);
        if (mature) {
            for (int k = 0; k < 8; k++) {
                double a = random.nextDouble() * TAU, level = .18 + .25 * random.nextDouble();
                Point root = stemAt(base, h, level, form);
                double reach = .58 + .49 * Math.sin(2.3 * a + k);
                Point elbow = root.add(p(Math.cos(a) * reach, .08 + .21 * Math.sin(a + k), Math.sin(a) * reach));
                Point tip = elbow.add(p(Math.cos(a + .26) * reach * .49, .12 + .23 * reach, Math.sin(a + .26) * reach * .49));
                Point[] snag = {root, elbow, tip};
                double heel = .021 + .031 * reach, fork = .009 + .019 * reach;
                Point perch = root.add(elbow.minus(root).times(.90));
                double perchRadius = .10 * heel + .90 * fork;
                mesh.limb(new Point[]{root, perch, elbow, limbAt(snag, 1, .45), tip},
                        new double[]{heel, perchRadius, fork, .55 * fork, .005}, 7, 0xb3b2a8);
                if (reach > .42) {
                    Point side = p(-Math.sin(a), 0, Math.cos(a));
                    Point joint = root.add(elbow.minus(root).times(.47 + .17 * Math.cos(k)));
                    brokenFork(joint, side, elbow.minus(root).unit(), .48 * reach, a + k);
                }
                if (Math.cos(a) > .1 && reach > .47) {
                    // The feet straddle the upward-facing side of this exposed piece of branch.
                    Point seat = perch.add(p(0, perchRadius, 0));
                    terrain.perches.branch(seat, Math.cos(a), Math.sin(a),
                            VegetationWind.bend(h, seat.y() - y, Math.hypot(seat.x() - x, seat.z() - z)));
                }
            }
        }
        // Long bare limbs on mature shoreline pines carry irregular clusters of younger shoots.
        double seed = random.nextDouble() * TAU;
        // In older pines the shaded lower crown self-prunes. Exposed shoots persist on
        // branch tips, with a different live crown length and windward side on each tree.
        double crownBase = form.crownBase + (mature ? .075 + .055 * Math.sin(seed) : 0);
        // Lower boughs spread toward the clear spaces left by the preceding whorl.
        int limbs = 5;
        double[] previous = new double[limbs], current = new double[limbs];
        for (int i = 0; i < tiers; i++) {
            double[] swap = previous;
            previous = current;
            current = swap;
            Arrays.fill(current, Double.NaN);
            double level = (i + .5) / tiers;
            double start = crownBase + (.99 - crownBase) * (level + .28 / tiers * Math.sin(2.13 * i + seed));
            for (int j = 0; j < limbs; j++) {
                double a = seed + 2.40 * i + TAU * j / limbs + .88 * random.nextDouble();
                // Broken lower whorls leave gaps between the live boughs of older trees.
                if (mature && level < .67 && Math.sin(a * 2 + seed + .7 * i) > .60) continue;
                if (mature && i > 0 && level < .49) {
                    for (double below : previous) {
                        if (Double.isNaN(below)) continue;
                        double gap = a - below;
                        gap -= TAU * Math.floor(gap / TAU + .5);
                        if (Math.abs(gap) < .39)
                            a += Math.copySign((.39 - Math.abs(gap)) * (1. - level), gap);
                    }
                }
                current[j] = a;
                double light = .5 + .5 * Math.cos(a - seed + level);
                double windward = Math.cos(a - seed);
                double len = h * form.width * (.15 + .09 * random.nextDouble()) * (.92 + form.asymmetry * windward)
                        * Math.pow(1 - level, form.taper);
                Point dir = p(Math.cos(a), 0, Math.sin(a)), side = p(-dir.z(), 0, dir.x());
                Point root = stemAt(base, h, start + .020 * Math.sin(a + i), form);
                double droop = form.droop + .186 * Math.cos(2 * a + seed) - .083 * Math.sin(1.9 * i);
                if (level < .5) droop = branchSlope(root, dir, len, level, droop);
                double twist = Math.sin(a * 1.7 + .8 * i);
                double bend = .078 * Math.sin(seed + 3.87 * a + 1.7 * j) * (1 - level);
                Point elbow = root.add(dir.times(len * .52)).add(side.times(len * .13 * twist))
                        .add(p(0, len * (droop + .39 * level), 0));
                Point end = elbow.add(dir.times(len * .48)).add(side.times(.11 * len * Math.sin(a + i)))
                        .add(p(0, len * (.13 + .24 * level), 0));
                Point collar = root.add(dir.times(len * .17)).add(side.times(len * .37 * bend))
                        .add(p(0, len * (.23 * droop + .13 * level + bend), 0));
                Point[] limb = {root, collar, elbow, end};
                double heel = Math.max(.012, len * .023), neck = Math.max(.008, len * .013);
                Point[] spine = {root, limbAt(limb, 0, .5), collar, limbAt(limb, 1, .5), elbow, limbAt(limb, 2, .5), end};
                mesh.limb(spine,
                        new double[]{heel, .5 * (heel + neck), neck, .5 * (neck + .012), .012, .007, .003},
                        6, 0x9aa296);
                int tint = random.nextBoolean() ? form.pigment : form.pigment - 0x0c0d09;
                if (mature && level < .48 && len > 1.92)
                    laterals(spine, dir, side, len, level, a + seed + j * .32, tint);
                double exposure = .5 + .5 * Math.cos(a - seed + .9 * i);
                double liveFrom = mature ? .14 + (1 - level) * (.18 + .32 * exposure) : .09;
                double startStep = liveFrom < .17 ? 2 * liveFrom / .17
                        : liveFrom < .52 ? 2 + 2 * (liveFrom - .17) / .35 : 4 + 2 * (liveFrom - .52) / .48;
                Point joint = onLimb(spine, startStep);
                curvedSpray(joint, dir, (.97 - liveFrom) * len,
                        mature ? .29 : .37, .03 + .10 * level, droop + .24 * level, tint);
                int forks = 6;
                for (int k = 0; k < forks; k++) {
                    double t = (.4 + k) / forks, sign = (k % 2 == 0 ? 1 : -1);
                    Point fork = onLimb(spine, 4 + 2 * t);
                    Point axis = dir.times(.47 + .35 * t).add(side.times(sign * (.91 - .33 * t)));
                    double size = len * (.42 + .24 * random.nextDouble()) * (1 - .43 * t);
                    double fall = droop - .12 + .38 * level + .17 * Math.sin(a + k);
                    double arch = .03 + .17 * level;
                    boolean stem = woody(fork, size);
                    Point[] twig = curvedSpray(fork, axis, size, .38, arch, fall, tint);
                    // Pendant secondary shoots give shade-grown firs foliage below the limb.
                    // In open pines most new growth sits in upturned tufts at the ends.
                    double curtain = form == FirCrown.SLENDER ? -.82 : form == FirCrown.BROAD ? -.59
                            : form == FirCrown.OPEN_PINE ? .27 : -.39;
                    if ((k & 1) == 0) {
                        Point young = onLimb(twig, 4 * .68);
                        Point onward = axis.times(.75).add(side.times(sign * .22));
                        spray(stem, young, onward, size * (.58 + .18 * light), .29, .05, curtain + .13 * twist, tint + 0x090c07);
                        if (k == 4 && ((i + j) & 1) == 0 && size > .48)
                            needleShoot(young, onward, Math.min(.29, size * .31), curtain, tint);
                    }
                    if (size > .78) {
                        Point split = onLimb(twig, 4 * .41);
                        Point shoot = axis.times(.46).add(dir.times(.67)).add(side.times(-sign * .23));
                        spray(stem, split, shoot, .59 * size, .33, .17, fall + .18, tint + 0x080905);
                    }
                    if (!mature || t + .45 * level > .22 + .35 * exposure)
                        spray(stem,
                                onLimb(twig, 4 * .33),
                                dir,
                                size * .57,
                                .46,
                                .09,
                                -.18,
                                tint);
                }
                spray(onLimb(spine, 6 - 2 * .22 / .48), dir, .48 * len, .52, .15, .13, tint);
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

    // Radial needles on the terminal shoots of the close mesh break up the silhouette edge-on.
    private void needleShoot(Point root, Point along, double length, double fall, int tint) {
        Point axis = p(along.x(), fall, along.z()).unit();
        Point side = p(-axis.z(), 0, axis.x()).unit(), up = side.cross(axis).unit();
        Point tip = root.add(axis.times(length));
        mesh.limb(new Point[]{root, tip}, new double[]{.0029, .0011}, 3, 0x92977c);
        for (int i = 0; i < 30; i++) {
            double t = (i + .4) / 30., angle = 2.4 * i;
            Point radial = side.times(Math.cos(angle)).add(up.times(Math.sin(angle)));
            Point ridge = root.add(axis.times(length * t));
            Point point = ridge.add(axis.times(.031 + .013 * t)).add(radial.times(.045 * (1 - .57 * t)));
            Point edge = axis.cross(radial).times(.0017);
            Point n = radial.add(p(0, .6, 0)).unit();
            // Opaque needle pigment from the bough chart, sampled by both sides of the modeled needle.
            mesh.vertex(ridge.minus(edge), n, FirCrown.NEEDLE_U, FirCrown.NEEDLE_V, PINE, tint);
            mesh.vertex(ridge.add(edge), n, FirCrown.NEEDLE_U, FirCrown.NEEDLE_V, PINE, tint);
            mesh.vertex(point, n, FirCrown.NEEDLE_U, FirCrown.NEEDLE_V, PINE, tint + 0x11140b);
        }
    }

    private static Point shootSpine(Point root, Point axis, double length, double arch, double tipY, double t) {
        double twist = .0946 * Math.sin(root.x() * .83 + root.y() * 1.7 + root.z() * .53);
        return root.add(axis.times(length * t)).add(p(-axis.z() * length * twist * t * t,
                length * (4 * arch * t * (1 - t) + tipY * t * t), axis.x() * length * twist * t * t));
    }

    private static Point[] shootPath(Point root, Point axis, double length, double arch, double tipY, int spans) {
        Point[] path = new Point[spans + 1];
        path[0] = root;
        for (int i = 1; i <= spans; i++)
            path[i] = shootSpine(root, axis, length, arch, tipY, i / (double) spans);
        return path;
    }

    private static boolean woody(Point root, double length) {
        return length >= 1.55 && root.y() < surfaceHeight(root.x(), root.z()) + 7.7;
    }

    // A twisted, cambered run of shoots. The thin outer sprays expose the twig and the sky between tiers.
    private Point[] curvedSpray(Point root, Point axis, double length, double width, double arch, double tipY, int tint) {
        Point side = p(-axis.z(), 0, axis.x());
        Point[] path = shootPath(root, axis, length, arch, tipY, 4);
        if (woody(root, length)) {
            forkedSpray(path, axis, length, width, tint);
            return path;
        }
        Point previous = root, left = root, right = root;
        double lastT = 0, lastWidth = 0;
        double roll = .22 * Math.sin(root.x() * .83 + root.y() * 1.7 + root.z() * .53);
        for (int j = 1; j <= 4; j++) {
            double t = j * .25, span = j == 4 ? 0 : Math.pow(Math.sin(Math.PI * t), .58);
            Point spine = path[j];
            double w = length * width * span;
            Point l = spine.add(side.times(w)).add(p(0, w * (-.41 + roll * t), 0));
            Point r = spine.minus(side.times(w)).add(p(0, w * (-.53 - roll * t), 0));
            Point normal = p(axis.x() * (2 * t - 1) * arch, 1, axis.z() * (2 * t - 1) * arch).unit();
            for (int half = -1; half <= 1; half += 2) {
                Point oldEdge = half < 0 ? left : right, edge = half < 0 ? l : r;
                Point edgeNormal = normal.minus(side.times(half * .54)).unit();
                if (lastWidth > 0) {
                    if (half < 0) mesh.vertex(oldEdge, edgeNormal, lastT, .5 - .5 * lastWidth, PINE, tint);
                    mesh.vertex(previous, normal, lastT, .5, PINE, tint);
                    if (half > 0) mesh.vertex(oldEdge, edgeNormal, lastT, .5 + .5 * lastWidth, PINE, tint);
                    mesh.vertex(spine, normal, t, .5, PINE, tint);
                }
                if (span > 0) {
                    if (half < 0) mesh.vertex(edge, edgeNormal, t, .5 - .5 * span, PINE, tint);
                    mesh.vertex(lastWidth > 0 ? oldEdge : previous, edgeNormal, lastT, .5 + half * .5 * lastWidth, PINE, tint);
                    if (half > 0) mesh.vertex(edge, edgeNormal, t, .5 + .5 * span, PINE, tint);
                    mesh.vertex(spine, normal, t, .5, PINE, tint);
                }
            }
            previous = spine; left = l; right = r; lastT = t; lastWidth = span;
        }
        return path;
    }

    // Large foreground sprays break into smaller, independently tilted shoots.
    // Their woody spine also carries the silhouette when seen edge on.
    private void forkedSpray(Point[] nodes, Point axis, double length, double width, int tint) {
        int spans = nodes.length - 1;
        Point root = nodes[0];
        double[] radius = new double[nodes.length];
        double seed = root.x() * 3.47 + root.z() * 1.72 + root.y() * 5.19;
        for (int i = 0; i <= spans; i++) {
            double t = i / (double) spans;
            radius[i] = (.0018 + .0048 * (1 - t)) * length;
        }
        mesh.limb(nodes, radius, 3, 0x938d7a);
        int shoots = 2 + 2 * spans;
        Point side = p(-axis.z(), 0, axis.x());
        for (int i = 0; i < shoots; i++) {
            double angle = seed + 2.40 * i;
            double t = .035 + (.71 * i + .21 * Math.sin(angle)) / shoots;
            double step = t * spans;
            int j = (int) step;
            Point along = nodes[j + 1].minus(nodes[j]);
            Point start = onLimb(nodes, step);
            double sign = (i & 1) == 0 ? 1 : -1;
            double reach = length * (.43 + .054 * Math.cos(angle)) * (1 - .46 * t);
            double splay = .52 + .25 * Math.sin(t * Math.PI) + .18 * Math.cos(angle);
            Point dir = axis.times(.75 + .22 * t).add(side.times(sign * splay * width / .35));
            double fall = along.y() * spans / length * .56 - .27 + .36 * Math.sin(angle);
            if (i % 3 == 1 && reach < .65) {
                double roll = -.91 * Math.sin(angle * 2);
                Point bud = freshShoot(start, dir, reach * .55, roll, fall, tint);
                Point tipDir = dir.add(side.times(.23 * Math.cos(angle)));
                freshShoot(bud, tipDir, reach * .51, roll - .63, fall + .19, tint + 0x090805);
                freshShoot(bud, dir.add(side.times(-.83 * sign)), reach * .37, roll + .84, fall - .13, tint);
            } else tuft(start, dir, reach, .39, .035 + .13 * Math.cos(angle + .71), fall, tint);
        }
        Point tip = nodes[spans];
        Point collar = nodes[spans - 1];
        Point join = collar.add(tip.minus(collar).times(.17));
        tuft(join, axis, length * .29, .46, .04, .81 * (tip.y() - collar.y()) * spans / length, tint);
    }

    // The chart's central twig meets the parent about 3% into the photograph.
    // Vary the roll so young shoots grow in distinct planes.
    private Point freshShoot(Point joint, Point forward, double size, double roll, double fall, int tint) {
        Point axis = p(forward.x(), fall, forward.z()).unit();
        Point across = p(-axis.z(), 0, axis.x()).unit();
        Point up = across.cross(axis).unit();
        Point side = across.times(Math.cos(roll)).add(up.times(Math.sin(roll)));
        Point normal = side.cross(axis).unit();
        Point base = joint.minus(axis.times(.029 * size));
        Point tip = base.add(axis.times(size));
        double u0 = 8. / 1024, u1 = 184. / 1024;
        double v0 = 8. / 768, v1 = 117. / 768;
        Point left = side.times(size * .258), right = side.times(size * .208);
        Point heel = base.add(right), toe = tip.minus(left);
        mesh.vertex(base.minus(left), normal, u0, v0, PINE, tint);
        mesh.vertex(toe, normal, u1, v0, PINE, tint);
        mesh.vertex(heel, normal, u0, v1, PINE, tint);
        mesh.vertex(heel, normal, u0, v1, PINE, tint);
        mesh.vertex(toe, normal, u1, v0, PINE, tint);
        mesh.vertex(tip.add(right), normal, u1, v1, PINE, tint);
        return joint.add(axis.times(.88 * size));
    }

    private void spray(
            Point root, Point axis, double len, double width, double arch, double tipY, int tint) {
        spray(true, root, axis, len, width, arch, tipY, tint);
    }

    private void spray(boolean stem,
            Point root, Point axis, double len, double width, double arch, double tipY, int tint) {
        if (stem && len >= 1.17 && root.y() < surfaceHeight(root.x(), root.z()) + 7.7) {
            Point[] path = shootPath(root, axis, len, arch, tipY, len >= 1.45 ? 4 : 3);
            forkedSpray(path, axis, len, width, tint);
            return;
        }
        tuft(root, axis, len, width, arch, tipY, tint);
    }

    private void tuft(
            Point root, Point axis, double len, double width, double arch, double tipY, int tint) {
        if (len < .54 || width * len < .18 || root.y() >= surfaceHeight(root.x(), root.z()) + 7.7) {
            smallTuft(root, axis, len, width, arch, tipY, tint);
            return;
        }
        // A narrow spine carries a staggered pair of younger shoots. The
        // starting points follow its actual first segment, including the bow.
        double yaw = Math.sin(root.x() * 11.7 + root.z() * 6.2);
        smallTuft(root, axis, len, .56 * width, arch, tipY, tint);
        Point side = p(-axis.z(), 0, axis.x()).unit();
        double bend = middleHeight(arch, tipY);
        Point ridge = axis.times(.46).add(p(0, bend, 0)).times(len);
        for (int sign = -1; sign <= 1; sign += 2) {
            Point start = root.add(ridge.times(.71 + .19 * sign * yaw));
            Point dir = axis.times(.68).add(side.times(sign * (width + .17)));
            double fall = tipY * .70 - .16 + sign * yaw * .23;
            double roll = sign * (.55 + .66 * yaw);
            freshShoot(start, dir, (.28 + .53 * width) * len, roll, fall, tint);
        }
    }

    private static double middleHeight(double arch, double tipY) {
        return .46 * tipY + Math.clamp(arch - .46 * tipY, -.085, .095);
    }

    private void smallTuft(
            Point root, Point axis, double len, double width, double arch, double tipY, int tint) {
        Point side = p(-axis.z(), 0, axis.x());
        // Limit the height of the ridge relative to the root-to-tip line.
        // Gravity bends the entire twig.
        double midY = middleHeight(arch, tipY);
        double bow = midY - .46 * tipY;
        Point mid = root.add(axis.times(len * .46)).add(p(0, len * midY, 0));
        Point tip = root.add(axis.times(len)).add(p(0, len * tipY, 0));
        double spread = len * width;
        double roll = .19 * Math.sin(7.13 * root.x() - 3.67 * root.z() + 1.5 * root.y());
        Point left = mid.add(side.times(spread)).add(p(0, -spread * (.56 + roll), 0));
        Point right = mid.minus(side.times(spread)).add(p(0, -spread * (.56 - roll), 0));
        Point ridge = p(-axis.x() * tipY, 1, -axis.z() * tipY).unit();
        Point ln = ridge.add(side.times(.56 + roll)).unit();
        Point rn = ridge.minus(side.times(.56 - roll)).unit();
        Point leader = ridge.minus(axis.times(2 * bow)).unit();
        Point terminal = ridge.add(axis.times(2 * bow)).unit();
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
