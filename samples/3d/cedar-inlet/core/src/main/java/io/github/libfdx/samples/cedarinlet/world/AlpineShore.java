package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Random;
import java.util.function.DoubleToIntFunction;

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
        return .28 * z
                - .7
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
                if (i > 0 && row[i] != null) mesh.quad(left, row[i - 1], next, row[i], EARTH, 0x40ff80, 1, 1);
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
            stones.placeLandmark(
                    random.nextInt(stones.count()),
                    p(x, surfaceHeight(x, z), z),
                    site[2],
                    random.nextDouble() * TAU);
        }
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
        for (int i = 0; i < 520; i++) {
            mesh.budget.checkpoint();
            double z = -28 + random.nextDouble() * 54;
            double x = coast(z) - .55 - 18 * Math.pow(random.nextDouble(), 1.6);
            if (inBuilding(x, z) || inDock(x, z) || height(x, z) < .14) continue;
            double patch = .5 + .5 * Math.sin(.95 * x - .71 * z) * Math.cos(.33 * z + .7 * x);
            if (patch < .46) continue;
            shrub(p(x, surfaceHeight(x, z), z), .21 + .52 * patch * random.nextDouble());
        }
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
        if (Warehouse.reserved(x, z, .4)) return true;
        return inCabin(x, z);
    }

    static boolean inCabin(double x, double z) {
        double cx = cabinX(x, z), cz = cabinZ(x, z);
        return cx > -10.65 && cx < -3.53 && cz > -10.95 && cz < -1.40
                || Math.abs(cx + 7.11) < 1.19
                        && cz > Landing.PORCH_Z - .2
                        && cz < Landing.PORCH_Z + 2.2;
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
        return Math.clamp(Math.max(Math.abs(z) - 25, coast(z) - x - 11.8) / 3., 0., 1.);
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
                outer[i] = new GroundVertex(ring[i], outward.cross(around).unit(), 0x00ffff);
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

    private void shadeRoot(double x, double z, double width, double depth) {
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
        int track = (int) Math.round(255 * Math.max(Landing.trail(x, z), Warehouse.approach(x, z)));
        int meadow = (int) Math.round(255 * meadowWeight(x, z));
        int visibility = grassRoots.isEmpty() ? 255 : groundVisibility(x, z);
        return new GroundVertex(position, n, (track << 16) | (visibility << 8) | meadow);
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

    public void forest(ForestStands forest) {
        random.setSeed(41379);
        tree(forest, -7.2, 3.2, 15.6, true);
        tree(forest, -16.8, 4.9, 18, true);
        // Allow the full swept boughs to clear the cabin's rear corners.
        tree(forest, -15.6, -2.5, 13, true);
        tree(forest, -13.7, -14, 14, true);
        tree(forest, -4.1, -12.7, 9.2, true);
        tree(forest, -20, 10, 17, true);
        for (int i = 0; i < 20; i++) {
            double z = -14 - i * 1.52 + .65 * Math.sin(i * 4.);
            double x = coast(z) - 1.2 - 3.4 * random.nextDouble();
            tree(forest, x, z, 8.5 + 6.6 * random.nextDouble(), false);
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
            tree(forest, x, z, 10.4 + 9.8 * random.nextDouble(), Math.hypot(x + 4, z + 6) < 18);
        }
    }

    private void tree(ForestStands forest, double x, double z, double h, boolean near) {
        if (Warehouse.reserved(x, z, 2.2) || Warehouse.approach(x, z) > 0) return;
        Point root = p(x, surfaceHeight(x, z), z);
        if (near) {
            forest.matureTrunk(root, h);
            int first = mesh.count();
            shoreTree(root, h, forest.terrain.perches, FirCrown.at(root));
            mesh.shadeFirCrown(first, root, h);
            mesh.rigTree(first, root, h);
        } else forest.plant(root, h, random);
    }

    private static Point stemAt(Point base, double height, double t, FirCrown form) {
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

    private void shoreTree(Point base, double h, BirdPerches perches, FirCrown form) {
        int tiers = 20;
        double x = base.x(), y = base.y(), z = base.z();
        Point crown = p(x + .12, y + h, z - .11);
        boolean mature = h > 12;
        double[] levels = {0, .025, .07, .15, .32, .51, .70, .86, 1};
        Point[] centres = new Point[levels.length];
        double[] radii = new double[levels.length];
        for (int i = 0; i < levels.length; i++) {
            double t = levels[i];
            centres[i] = stemAt(base, h, t, form);
            radii[i] = Math.max(.006, h * (mature ? .017 : .010) * Math.pow(1 - t, .80)
                    * (.72 + .28 * Math.exp(-t * h * 1.8)));
        }
        mesh.limb(centres, radii, 18, 0xb2b6b3, true);
        if (mature) {
            for (int k = 0; k < 8; k++) {
                double a = random.nextDouble() * TAU, level = .18 + .25 * random.nextDouble();
                Point root = stemAt(base, h, level, form);
                double reach = .58 + .49 * Math.sin(2.3 * a + k);
                Point elbow = root.add(p(Math.cos(a) * reach, .08 + .21 * Math.sin(a + k), Math.sin(a) * reach));
                Point tip = elbow.add(p(Math.cos(a + .26) * reach * .49, .12 + .23 * reach, Math.sin(a + .26) * reach * .49));
                Point[] snag = {root, elbow, tip};
                double heel = .036 + .042 * reach, fork = .013 + .023 * reach;
                Point perch = root.add(elbow.minus(root).times(.90));
                double perchRadius = .10 * heel + .90 * fork;
                mesh.limb(new Point[]{root, perch, elbow, limbAt(snag, 1, .45), tip},
                        new double[]{heel, perchRadius, fork, .55 * fork, .005}, 7, 0xb3b2a8, false);
                if (Math.cos(a) > .1 && reach > .47) {
                    // The feet straddle the upward-facing side of this exposed piece of branch.
                    Point seat = perch.add(p(0, perchRadius, 0));
                    perches.branch(seat, Math.cos(a), Math.sin(a),
                            VegetationWind.bend(h, seat.y() - y, Math.hypot(seat.x() - x, seat.z() - z)));
                }
            }
        }
        // Long bare limbs on mature shoreline pines carry irregular clusters of younger shoots.
        double seed = random.nextDouble() * TAU;
        // In older pines the shaded lower crown self-prunes. Exposed shoots persist on
        // branch tips, with a different live crown length and windward side on each tree.
        double crownBase = form.crownBase + (mature ? .075 + .055 * Math.sin(seed) : 0);
        for (int i = 0; i < tiers; i++) {
            double level = (i + .5) / tiers;
            double start = crownBase + (.99 - crownBase) * (level + .28 / tiers * Math.sin(2.13 * i + seed));
            int limbs = 5;
            for (int j = 0; j < limbs; j++) {
                double a = seed + 2.40 * i + TAU * j / limbs + .88 * random.nextDouble();
                // Broken lower whorls leave gaps between the live boughs of older trees.
                if (mature && level < .67 && Math.sin(a * 2 + seed + .7 * i) > .60) continue;
                double light = .5 + .5 * Math.cos(a - seed + level);
                double windward = Math.cos(a - seed);
                double len = h * form.width * (.15 + .09 * random.nextDouble()) * (.92 + form.asymmetry * windward)
                        * Math.pow(1 - level, form.taper);
                Point dir = p(Math.cos(a), 0, Math.sin(a)), side = p(-dir.z(), 0, dir.x());
                Point root = stemAt(base, h, start + .020 * Math.sin(a + i), form);
                double droop = form.droop + .186 * Math.cos(2 * a + seed) - .083 * Math.sin(1.9 * i);
                double twist = Math.sin(a * 1.7 + .8 * i);
                Point elbow = root.add(dir.times(len * .52)).add(side.times(len * .13 * twist))
                        .add(p(0, len * (droop + .39 * level), 0));
                Point end = elbow.add(dir.times(len * .48)).add(side.times(.11 * len * Math.sin(a + i)))
                        .add(p(0, len * (.13 + .24 * level), 0));
                Point collar = root.add(dir.times(len * .17)).add(p(0, len * (.27 * droop + .13 * level), 0));
                Point[] limb = {root, collar, elbow, end};
                double heel = Math.max(.014, len * .034), neck = Math.max(.012, len * .022);
                mesh.limb(new Point[]{root, limbAt(limb, 0, .5), collar, limbAt(limb, 1, .5), elbow, limbAt(limb, 2, .5), end},
                        new double[]{heel, .5 * (heel + neck), neck, .5 * (neck + .016), .016, .009, .004},
                        6, 0x9aa296, false);
                int tint = random.nextBoolean() ? form.pigment : form.pigment - 0x0c0d09;
                double exposure = .5 + .5 * Math.cos(a - seed + .9 * i);
                double liveFrom = mature ? .14 + (1 - level) * (.18 + .32 * exposure) : .09;
                Point joint = liveFrom < .17 ? limbAt(limb, 0, liveFrom / .17) : limbAt(limb, 1, (liveFrom - .17) / .35);
                curvedSpray(joint, dir, (.97 - liveFrom) * len,
                        mature ? .29 : .37, .03 + .10 * level, droop + .24 * level, tint);
                int forks = 6;
                for (int k = 0; k < forks; k++) {
                    double t = (.4 + k) / forks, sign = (k % 2 == 0 ? 1 : -1);
                    Point fork = limbAt(limb, 2, t);
                    Point axis = dir.times(.47 + .35 * t).add(side.times(sign * (.91 - .33 * t)));
                    double size = len * (.42 + .24 * random.nextDouble()) * (1 - .43 * t);
                    double fall = droop - .12 + .38 * level + .17 * Math.sin(a + k);
                    double arch = .03 + .17 * level;
                    // Pendant secondary shoots give shade-grown firs foliage below the limb.
                    // In open pines most new growth sits in upturned tufts at the ends.
                    double curtain = form == FirCrown.SLENDER ? -.82 : form == FirCrown.BROAD ? -.59
                            : form == FirCrown.OPEN_PINE ? .27 : -.39;
                    if ((k & 1) == 0) {
                        Point young = shootSpine(fork, axis, size, arch, fall, .68);
                        Point onward = axis.times(.75).add(side.times(sign * .22));
                        spray(young, onward, size * (.58 + .18 * light), .29, .05, curtain + .13 * twist, tint + 0x090c07);
                        if (k == 4 && ((i + j) & 1) == 0 && size > .48)
                            needleShoot(young, onward, Math.min(.29, size * .31), curtain, tint);
                    }
                    curvedSpray(fork, axis, size, .38, arch, fall, tint);
                    if (size > .78) {
                        Point split = shootSpine(fork, axis, size, arch, fall, .41);
                        Point shoot = axis.times(.46).add(dir.times(.67)).add(side.times(-sign * .23));
                        spray(split, shoot, .59 * size, .33, .17, fall + .18, tint + 0x080905);
                    }
                    if (!mature || t + .45 * level > .22 + .35 * exposure)
                        spray(
                                shootSpine(fork, axis, size, arch, fall, .33),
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

    // Radial needles on the terminal shoots of the close mesh break up the silhouette edge-on.
    private void needleShoot(Point root, Point along, double length, double fall, int tint) {
        Point axis = p(along.x(), fall, along.z()).unit();
        Point side = p(-axis.z(), 0, axis.x()).unit(), up = side.cross(axis).unit();
        Point tip = root.add(axis.times(length));
        mesh.limb(new Point[]{root, tip}, new double[]{.0029, .0011}, 3, 0x92977c, false);
        for (int i = 0; i < 30; i++) {
            double t = (i + .4) / 30., angle = 2.4 * i;
            Point radial = side.times(Math.cos(angle)).add(up.times(Math.sin(angle)));
            Point ridge = root.add(axis.times(length * t));
            Point point = ridge.add(axis.times(.031 + .013 * t)).add(radial.times(.045 * (1 - .57 * t)));
            Point edge = axis.cross(radial).times(.0017);
            Point n = radial.add(p(0, .6, 0)).unit();
            // Opaque needle pigment from the bough chart, sampled by both sides of the modeled needle.
            mesh.vertex(ridge.minus(edge), n, .6089, .4499, PINE, tint);
            mesh.vertex(ridge.add(edge), n, .6089, .4499, PINE, tint);
            mesh.vertex(point, n, .6089, .4499, PINE, tint + 0x11140b);
        }
    }

    private static Point shootSpine(Point root, Point axis, double length, double arch, double tipY, double t) {
        double twist = .0946 * Math.sin(root.x() * .83 + root.y() * 1.7 + root.z() * .53);
        return root.add(axis.times(length * t)).add(p(-axis.z() * length * twist * t * t,
                length * (4 * arch * t * (1 - t) + tipY * t * t), axis.x() * length * twist * t * t));
    }

    // A twisted, cambered run of shoots. The thin outer sprays expose the twig and the sky between tiers.
    private void curvedSpray(Point root, Point axis, double length, double width, double arch, double tipY, int tint) {
        Point side = p(-axis.z(), 0, axis.x());
        Point previous = root, left = root, right = root;
        double lastT = 0, lastWidth = 0;
        double roll = .22 * Math.sin(root.x() * .83 + root.y() * 1.7 + root.z() * .53);
        for (int j = 1; j <= 4; j++) {
            double t = j * .25, span = j == 4 ? 0 : Math.pow(Math.sin(Math.PI * t), .58);
            Point spine = shootSpine(root, axis, length, arch, tipY, t);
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
