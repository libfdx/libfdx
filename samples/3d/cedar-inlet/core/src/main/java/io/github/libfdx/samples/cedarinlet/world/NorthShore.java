package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import io.github.libfdx.samples.cedarinlet.boating.BeachSurf;
import java.util.Random;

/** The wooded point across from the landing. All distances, including the planting margins, are metres. */
public final class NorthShore {
    static final int WEST = -130, EAST = 422, SOUTH = -150;
    static final int NORTH = -410;
    static final int STEP = 2;
    static final int RIVER_WEST = 212, RIVER_EAST = 282;

    private NorthShore() {
    }

    static boolean contains(double x, double z) {
        return x >= WEST && x <= EAST && z >= NORTH && z <= SOUTH;
    }

    private static double smooth(double low, double high, double p) {
        double t = Math.clamp((p - low) / (high - low), 0., 1.);
        return t * t * (3 - 2 * t);
    }

    private static double square(double v) {
        return v * v;
    }

    /** World X of the river centreline at world Z, in metres. */
    public static double channel(double z) {
        return 246 + 13 * Math.sin(.067 * (z + 244)) + 4.3 * Math.sin(.133 * z) + 1.2 * Math.sin(.32 * z);
    }

    static double tideLine(double x) {
        return BeachSurf.tideLine(x);
    }

    private static double cove(double x, double z) {
        return smooth(-30, 4, x) * (1 - smooth(86, 120, x)) * smooth(-228, -202, z);
    }

    private static double highland(double x, double z) {
        return smooth(142, 209, x + 8 * Math.sin(.11 * z) + 5 * Math.sin(.137 * x + .19 * z));
    }

    static double growth(double x, double z, double h) {
        // Shelves along the channel are rocky even after the thaw.
        double turf = 1 - smooth(.18, .75, highland(x, z));
        return turf * (1 - cove(x, z) * (1 - smooth(1.05, 1.68, h)));
    }

    static double height(double x, double z) {
        double across = (x - 140 + .35 * (z + 240)) / 230.;
        double edge = 1 - square(across) - square((z + 240) / 79.) + .09 * Math.sin(.054 * x + .023 * z);
        double bed = -5 + 17 * Math.max(0, edge)
                + 1.4 * Math.sin(.043 * x + .031 * z) + .7 * Math.sin(.078 * z - .061 * x);
        double beach = cove(x, z);
        if (beach > 0) {
            // A low beach face, raised strand line, shoals, and two headlands framing the bay.
            double d = tideLine(x) - z;
            double bar = Math.sin(.19 * x + .34 * z + Math.sin(.31 * x));
            double sand = .104 * d + .19 * smooth(4, 8, d) + .32 * Math.max(0, d - 13)
                    + .065 * bar + .038 * Math.cos(.46 * x - 1.52 * z)
                    + .26 * smooth(2, 10, -d) * Math.sin(.51 * d + bar);
            sand -= .28 * Math.max(0, -d - 17);
            double bluff = Math.exp(-square((x - 5) / 8)) + Math.exp(-square((x - 86) / 9));
            sand += bluff * smooth(-9, 7, d) * (3.8 + 1.3 * bar);
            bed += beach * (sand - bed);
        }
        if (x > 130) {
            // Two offset, folded ridges follow the valley north. Vary the
            // watershed independently of the river so each bend has a
            // floodplain on one bank and a steeper cut on the other.
            double divide = x - 258 - 18 * Math.sin(z * .051);
            double spur = .58 * Math.sin(.083 * x + .101 * z) + .39 * Math.sin(.156 * x - .087 * z);
            double basin = 1 - square(divide / 132) - square((z + 277 - 9 * spur) / 119);
            double rise = smooth(-.18, .78, basin);
            bed = Math.max(bed, -7.5 + 15 * rise + (3.3 * spur + 1.37 * Math.sin(.31 * z)) * rise);
            double offset = Math.abs(x - channel(z));
            double bank = offset - (9.6 + 1.9 * Math.cos(z * .185) + 1.3 * Math.sin(.39 * z));
            double fold = Math.sin(.29 * x + .23 * z + 1.4 * Math.sin(.18 * z));
            double crags = 1.4 * Math.sin(.08 * z - .13 * x) + .81 * fold + .37 * Math.cos(.53 * x - .48 * z);
            double shoulder = 1 - smooth(42, 112, bank);
            double ridge = 12 + 4 * Math.sin(.062 * z + .075 * x) + 1.18 * crags
                    + 9 * smooth(-.32, 1.05, spur) * smooth(7, 34, bank);
            double upland = bed + smooth(-1, 14, bed) * (shoulder * ridge + crags);
            double slope = smooth(7., 24., bank) * (.11 + .12 * spur);
            double cut = .75 + .32 * bank + (.107 + slope) * Math.max(0, bank - 9) + .57 * crags
                    + .23 * Math.sin(.81 * x + .68 * z);
            // A scoured thalweg remains continuous even when opposite ridges cross the bend.
            // Allow for the two metre triangles cutting across the channel centre line.
            double bedLimit = -1.65 + .071 * square(offset) + .19 * fold;
            bed += smooth(130, 205, x) * (Math.min(bedLimit, Math.min(cut, upland)) - bed);
        }
        // The edge of the grid joins the deep basin beneath the waves.
        double margin = Math.min(Math.min(x - WEST, EAST - x), Math.min(z - NORTH, SOUTH - z));
        // Feather into the flat part of MountainBasin before its surveyed
        // slope starts at 540 m, including the NE corner of the longer valley.
        double edgeBlend = 1 - smooth(square(495), square(535), x * x + z * z);
        return -InletBed.DEPTH + (bed + InletBed.DEPTH) * smooth(0, 12, margin) * edgeBlend;
    }

    static int columnWidth(int x) {
        return x >= RIVER_WEST && x < RIVER_EAST ? 1 : STEP;
    }

    static boolean riverBank(double x, double z) {
        return x >= RIVER_WEST && x <= RIVER_EAST && z > -383 && z < -173;
    }

    private static double shelter(double x, double z) {
        return .5 + .29 * Math.sin(.27 * z + .31 * x) + .21 * Math.sin(.38 * x - .46 * z);
    }

    // Pockets of short grass can colonize the cut banks between established
    // shrubs. Keep the permanent meadow stands off the rocky floodplain.
    static double bankGrass(double x, double z, double h, double meadow) {
        if (!riverBank(x, z)) return duneGrass(x, z, h, meadow);
        if (path(x, z)) return 0;
        double edge = Math.min(Math.min(x - RIVER_WEST, RIVER_EAST - x), Math.min(z + 383, -173 - z));
        double loam = smooth(.34, 1.21, h) * (1 - smooth(6., 12., h));
        double shade = .66 * shelter(x, z) + .34 * meadow;
        return smooth(0, 5, edge) * loam * smooth(.145, .486, shade);
    }

    // Loose sand will only hold grass where the upper beach has consolidated.
    // Strands behind the last ridge alternate between exposed and sheltered pockets.
    private static double duneGrass(double x, double z, double y, double meadow) {
        if (x < -30 || x > 120 || z < -228 || z > -160 || y < .65 || y > 6 || path(x, z)) return 0;
        double edge = tideLine(x) - z;
        double shelter = .56 * meadow + .23 * Math.sin(.88 * x + .43 * edge) + .19 * Math.cos(1.74 * edge - .39 * x);
        double raised = smooth(.65, 1.28, y) * (1 - smooth(3.1, 6., y));
        return cove(x, z) * raised * smooth(3.5, 7, edge) * smooth(.05, .52, shelter);
    }

    static double forestGrass(double x, double z, double h, double meadow) {
        if (!contains(x, z) || x > RIVER_WEST || h < .59 || path(x, z)) return 0;
        double light = .5 + .23 * Math.sin(.73 * x - .49 * z + Math.cos(.31 * z))
                + .27 * Math.cos(.21 * x + .34 * z);
        double thicket = .48 * light + .52 * meadow;
        double stand = growth(x, z, h) * smooth(.59, 1.67, h) * (.23 + .77 * smooth(.19, .69, thicket));
        return Math.max(stand, duneGrass(x, z, h, meadow));
    }

    private static double bed(int x, int z) {
        if (x <= RIVER_WEST || x >= RIVER_EAST) {
            // Keep the midpoints on the two metre grade at both joins. The metre
            // chart in LakeFootprint must still describe these split triangles.
            if ((x == RIVER_WEST || x == RIVER_EAST) && (z & 1) != 0)
                return .5 * (height(x, z - 1) + height(x, z + 1));
            return height(x, z);
        }
        double y = height(x, z);
        if (y < -1.15 || y > 2.2) return y;
        double u = x - channel(z);
        double gravel = smooth(3.2, 5.6, Math.abs(u)) * smooth(-1.15, -.35, y) * (1 - smooth(.63, 2.2, y));
        double bar = Math.sin(.78 * u - .63 * z + Math.sin(.44 * z + .35 * x));
        double broken = Math.sin(1.31 * x + .93 * z) * Math.cos(.77 * x - 1.42 * z);
        return y + gravel * (.155 * bar + .135 * broken);
    }

    private static GroundVertex point(SceneryMesh mesh, int x, int z) {
        int step = x >= RIVER_WEST && x <= RIVER_EAST ? 1 : STEP;
        double y = bed(x, z);
        double left = bed(x - step, z), right = bed(x + step, z);
        double up = bed(x, z - step), down = bed(x, z + step);
        Point normal = p(left - right, 2 * step, up - down).unit();
        double hollow = Math.clamp((left + right + up + down - 4 * y) * .22 / step, 0., .44);
        // Sand, highland gravel and local sky exposure share the ground vertex.
        int tint = (int) Math.round(cove(x, z) * 255) << 16
                | (int) Math.round(highland(x, z) * 255) << 8
                | (int) Math.round((1 - hollow) * 255);
        return mesh.bankPoint(p(x, y, z), normal, tint);
    }

    static void surface(SceneryMesh mesh) {
        GroundVertex[] near = new GroundVertex[1 + EAST - WEST], far = new GroundVertex[near.length];
        GroundVertex[] middle = new GroundVertex[near.length];
        for (int z = NORTH; z <= SOUTH; z += STEP) {
            mesh.budget.checkpoint();
            for (int x = WEST; x <= EAST; x += columnWidth(x)) {
                int i = x - WEST;
                far[i] = point(mesh, x, z);
                if (z == NORTH || x == WEST) continue;
                if (x >= RIVER_WEST && x <= RIVER_EAST) middle[i] = point(mesh, x, z - 1);
                // Continue the NW-SE diagonals through the river. Split only the
                // triangle facing the fine grid on each edge of the coarse strip.
                if (x == RIVER_WEST) {
                    mesh.groundTriangle(near[i - STEP], far[i - STEP], far[i], FOREST_SOIL);
                    mesh.groundTriangle(near[i - STEP], far[i], middle[i], FOREST_SOIL);
                    mesh.groundTriangle(near[i - STEP], middle[i], near[i], FOREST_SOIL);
                } else if (x > RIVER_WEST && x <= RIVER_EAST) {
                    mesh.groundQuad(near[i - 1], middle[i - 1], middle[i], near[i], FOREST_SOIL);
                    mesh.groundQuad(middle[i - 1], far[i - 1], far[i], middle[i], FOREST_SOIL);
                } else if (x == RIVER_EAST + STEP) {
                    mesh.groundTriangle(near[i - STEP], middle[i - STEP], far[i], FOREST_SOIL);
                    mesh.groundTriangle(middle[i - STEP], far[i - STEP], far[i], FOREST_SOIL);
                    mesh.groundTriangle(near[i - STEP], far[i], near[i], FOREST_SOIL);
                } else {
                    mesh.groundQuad(near[i - STEP], far[i - STEP], far[i], near[i], FOREST_SOIL);
                }
            }
            GroundVertex[] swap = near;
            near = far;
            far = swap;
        }
    }

    // The large-scale planting mask uses two metre stations across the whole
    // headland. Changing a river triangle must not reseed every stand beyond it.
    // Supports and clearances still use the actual, finer ground.
    private static double standGrade(double x, double z, double soil) {
        if (x <= RIVER_WEST || x >= RIVER_EAST) return soil;
        double left = Math.floor(x / STEP) * STEP, top = Math.floor(z / STEP) * STEP;
        double u = (x - left) / STEP, v = (z - top) / STEP;
        double a = height(left, top), c = height(left + STEP, top + STEP);
        double b = u > v ? height(left + STEP, top) : height(left, top + STEP);
        return a * (1 - Math.max(u, v)) + b * Math.abs(u - v) + c * Math.min(u, v);
    }

    static void plant(ForestStands forest, ShoreStones stones, LakeTerrain terrain, OpeningBudget budget) {
        Random firs = new Random(701), scatter = new Random(48379);
        for (int z = NORTH; z < SOUTH; z += 5) {
            budget.checkpoint();
            for (int x = WEST; x < EAST; x += 5) {
                double tx = x + .4 + 4.2 * firs.nextDouble(), tz = z + .4 + 4.2 * firs.nextDouble();
                double y = terrain.plantingHeight(tx, tz);
                double upland = highland(tx, tz);
                double glade = Math.sin(.157 * tx + .082 * tz) * Math.cos(.113 * tz + .6 * Math.sin(.23 * tx));
                double height = (9.8 + 10.6 * firs.nextDouble()) * (1 - .29 * upland - .17 * glade);
                if (standGrade(tx, tz, y) > .46 + 1.17 * cove(tx, tz) && firs.nextDouble() < .78 - glade * .55
                        && (!steep(tx, tz) || upland < .12) && !path(tx, tz)) {
                    double yaw = firs.nextDouble() * 2 * Math.PI;
                    if (y > .42) forest.plant(p(tx, y, tz), height, yaw);
                }
                // Separate seed streams keep the stand fixed when the debris density changes.
                for (int j = 0; j < 5; j++) {
                    double px = x + scatter.nextDouble() * 5, pz = z + scatter.nextDouble() * 5;
                    double h = terrain.plantingHeight(px, pz);
                    double grade = standGrade(px, pz, h);
                    if (grade < -2.5 || grade > 35) continue;
                    double r = scatter.nextDouble();
                    if (cove(px, pz) > .42 && h < 1.6) {
                        double shoal = Math.sin(.18 * px + .52 * pz + glade) * Math.sin(.39 * px - .17 * pz);
                        if (h < -.24 && shoal > .28 && r < .81)
                            rock(stones, scatter, px, pz, h, .32 + 1.74 * r);
                        if (h > .68 && h < 1.55 && r < .07 && shoal < -.24)
                            forest.place(ForestStands.Cover.SNAG, p(px, h, pz), .51 + r * 6, scatter);
                    } else if (highland(px, pz) > .33 && !path(px, pz)) {
                        if (r < (grade < 2 ? .49 : .085) && Math.abs(px - channel(pz)) > 3.5
                                && !terrain.nearTrunk(px, pz, .72))
                            rock(stones, scatter, px, pz, h, .32 + 1.52 * square(scatter.nextDouble()));
                    } else if (h > -.85 && h < 8) {
                        MountainBasin.dressBank(forest, scatter, px, h, pz, .5 + .5 * Math.sin(.14 * px + .27 * pz));
                    }
                }
            }
        }
        // Young firs follow sheltered benches between older trees and the snow margin.
        Random saplings = new Random(82179);
        for (int i = 0; i < 2340; i++) {
            double x = 169 + saplings.nextDouble() * 166, z = -381 + saplings.nextDouble() * 204;
            double h = terrain.plantingHeight(x, z);
            double grade = standGrade(x, z, h);
            if (grade <= .68 || grade > 31 || path(x, z) || steep(x, z) || terrain.blocksPlant(x, z, 1.16)) continue;
            if (Math.sin(.21 * x - .18 * z) + Math.sin(.29 * z) < -.4) continue;
            double tree = 2.4 + 8.6 * saplings.nextDouble(), yaw = saplings.nextDouble() * 2 * Math.PI;
            if (h > .42) forest.plant(p(x, h, z), tree, yaw);
        }
        // Layer sunlit shore pines, immature trees, fern fans and shrubs at the
        // forest edge. Give each stand its own age rather than a regular tree line.
        Random scrub = new Random(246813);
        for (int k = 0; k < 65; k++) {
            double cx = -9 + scrub.nextDouble() * 106;
            double edge = tideLine(cx) - 11 - 23 * square(scrub.nextDouble());
            double age = scrub.nextDouble();
            for (int i = 0; i < 10; i++) {
                double x = cx + scrub.nextGaussian() * 3.6, z = edge + scrub.nextGaussian() * 2.9;
                double y = terrain.plantingHeight(x, z);
                if (y < 1.08 || path(x, z) || terrain.blocksPlant(x, z, .51)) continue;
                var root = p(x, y, z);
                if (i < 5 && y > 1.43 && !terrain.nearTrunk(x, z, 1.61)) {
                    forest.plant(root, 3.6 + 9 * age + 3 * scrub.nextDouble(), scrub);
                } else {
                    forest.place(ForestStands.Cover.BRUSH, root, .58 + .81 * scrub.nextDouble(), scrub);
                }
            }
        }
        // Pockets of shelter behind the strand line support regeneration. The tide
        // leaves the lower beach bare even where the slope would allow vegetation.
        Random dunes = new Random(95731);
        for (int i = 0; i < 90; i++) {
            double x = 8 + dunes.nextDouble() * 78;
            double z = tideLine(x) - 9 - dunes.nextDouble() * 12;
            if (Math.sin(.32 * x + .19 * z) < -.53) continue;
            for (int j = 0; j < 10; j++) {
                double px = x + 1.7 * dunes.nextGaussian(), pz = z + 1.1 * dunes.nextGaussian();
                double h = terrain.plantingHeight(px, pz);
                if (h < .94 || h > 6 || path(px, pz) || terrain.blocksPlant(px, pz, .37)) continue;
                var root = p(px, h, pz);
                if (j == 0 && h > 1.48 && !terrain.nearTrunk(px, pz, 1.25)) {
                    forest.plant(root, 2.1 + 3.7 * dunes.nextDouble(), dunes);
                } else {
                    var cover = j % 4 == 0 ? ForestStands.Cover.BRUSH : ForestStands.Cover.SEDGE;
                    forest.place(cover, root, .22 + .34 * dunes.nextDouble(), dunes);
                }
            }
        }
        // Outcrops on both sides of the bay and among the shallow bars.
        for (int i = 0; i < 210; i++) {
            double x = (i % 2 == 0 ? 7 : 84) + scatter.nextGaussian() * 6;
            double z = tideLine(x) + scatter.nextGaussian() * 5;
            double h = terrain.plantingHeight(x, z);
            if (h > -2.8 && h < 3 && !terrain.blocksPlant(x, z, .52))
                rock(stones, scatter, x, z, h, .53 + 1.93 * scatter.nextDouble());
        }
        forest.windfall(35.6, -203.8, 1.07f, .26);
        forest.windfall(63.5, -191.9, .86f, 3.55);
        forest.windfall(17.1, -196.3, .62f, -.75);
        forest.windfall(251.9, -228.8, .89f, 1.27);
        // Concentrate loose material in short strand lines. Leave bare stretches between them.
        for (int i = 0; i < 155; i++) {
            double x = -7 + scatter.nextDouble() * 107;
            double z = tideLine(x) - (.8 + 7 * square(scatter.nextDouble()));
            int count = 3 + scatter.nextInt(9);
            for (int j = 0; j < count; j++) {
                double px = x + scatter.nextGaussian() * 1.05, pz = z + scatter.nextGaussian() * .38;
                double y = terrain.plantingHeight(px, pz);
                if (y < -.2 || y > 1.25) continue;
                rock(stones, scatter, px, pz, y, .022 + .119 * square(scatter.nextDouble()));
            }
        }
        riverBars(stones, terrain, budget);
        strandedLogs(forest, terrain);
        bankCover(forest, terrain, budget);
        strandLine(forest, stones, terrain, budget);
    }

    // A retreating wave leaves a few coarse stones in the lee of each low
    // berm. Follow the local high-water contour and taper the ends of each bed.
    private static void strandLine(ForestStands forest, ShoreStones stones, LakeTerrain terrain, OpeningBudget budget) {
        var drift = new Random(902417);
        for (int bed = 0; bed < 86; bed++) {
            budget.checkpoint();
            double middle = 1 + 92 * drift.nextDouble();
            double runUp = 3.5 + 4.9 * drift.nextDouble() + 1.35 * Math.sin(.39 * middle);
            double length = .42 + 1.27 * drift.nextDouble();
            double width = .082 + .23 * drift.nextDouble();
            double slope = .18 * drift.nextGaussian();
            int count = 5 + drift.nextInt(18);
            for (int i = 0; i < count; i++) {
                double offset = drift.nextGaussian() * .69;
                double x = middle + length * offset;
                double z = tideLine(x) - runUp + slope * offset + width * drift.nextGaussian();
                double y = terrain.plantingHeight(x, z);
                double size = (.014 + .055 * square(drift.nextDouble())) / (1 + .33 * square(offset));
                if (size < .012 || y < .32 || y > 1.31 || terrain.blocksPlant(x, z, size)) continue;
                rock(stones, drift, x, z, y, size);
            }
        }

        var shoots = new Random(1048316);
        for (int bed = 0; bed < 174; bed++) {
            budget.checkpoint();
            double middle = -4 + 101 * shoots.nextDouble();
            double line = tideLine(middle) - 7.4 - 10.6 * shoots.nextDouble();
            double unit = .15 + .18 * shoots.nextDouble();
            int count = 5 + shoots.nextInt(11);
            for (int i = 0; i < count; i++) {
                double x = middle + .98 * shoots.nextGaussian(), z = line + .72 * shoots.nextGaussian();
                double y = terrain.plantingHeight(x, z);
                if (y < .84 || y > 5.6 || path(x, z)) continue;
                boolean bush = y > 1.16 && i < count / 3;
                double size = (.47 + .91 * shoots.nextDouble()) * unit * (bush ? 1.49 : 1.);
                var kind = bush ? ForestStands.Cover.BRUSH : ForestStands.Cover.SEDGE;
                forest.place(kind, p(x, y, z), size, shoots);
            }
        }
    }

    // The original windfalls are full-size trunks. Smaller broken limbs have
    // their own bends and forks. Build them once alongside other ground cover.
    static void fallenBranches(SceneryMesh mesh, LakeTerrain terrain) {
        var knots = new Random(520745);
        // Small branches caught in the sedge beds follow the high-water contour.
        // Back in the trees the fall direction is independent of the shore.
        var branches = new Random(851614);
        for (int i = 0; i < 306; i++) {
            mesh.budget.checkpoint();
            double x = -6 + 108 * branches.nextDouble();
            double z = tideLine(x) - 4.8 - 18 * branches.nextDouble();
            double y = terrain.plantingHeight(x, z);
            if (y < .53 || y > 7.8 || path(x, z)) continue;
            double yaw = y > 1.38 ? 2 * Math.PI * branches.nextDouble()
                    : Math.atan(.5 * (tideLine(x + 1) - tideLine(x - 1))) + .41 * branches.nextGaussian();
            if (branches.nextBoolean()) yaw += Math.PI;
            float size = (float) (.084 + .235 * square(branches.nextDouble()));
            if (!clearFall(terrain, x, z, size, yaw)) continue;
            double dx = Math.cos(yaw), dz = Math.sin(yaw);
            double bend = (knots.nextDouble() - .5) * size;
            double r = size * (.084 + .056 * knots.nextDouble());
            int tint = switch (knots.nextInt(4)) {
                case 0 -> 0xc0ae99;
                case 1 -> 0xa89b8e;
                case 2 -> 0xe4d7be;
                default -> 0xd0b598;
            };
            var spine = new Point[8];
            double[] radii = {1.14 * r, r, .91 * r, .97 * r, .73 * r, .64 * r, .51 * r, r * (.19 + .21 * knots.nextDouble())};
            double twist = knots.nextDouble() * Math.PI;
            for (int j = 0; j < spine.length; j++) {
                double t = j / 7.;
                double station = (t - .5) * 3.48 * size;
                double sideways = bend * 4 * t * (1 - t) + size * (.087 * Math.sin(8 * t + twist) + .041 * knots.nextGaussian());
                double px = x + station * dx - sideways * dz;
                double pz = z + station * dz + sideways * dx;
                double h = terrain.plantingHeight(px, pz);
                double lift = .72 + .26 * Math.sin(twist + t * 8);
                spine[j] = p(px, h + lift * radii[j], pz);
            }
            mesh.limb(spine, radii, 7, tint, true);
            for (int j = 1; j < spine.length; j++) terrain.fallenLimb(spine[j - 1], spine[j], radii[j - 1]);
            int side = knots.nextBoolean() ? -1 : 1;
            for (int j = 1; j < 7; j++) {
                if (knots.nextDouble() < .53 && j != 3) continue;
                double length = size * (.33 + 1.16 * knots.nextDouble()) * (1.16 - .10 * j);
                double angle = yaw + side * (.35 + 1.06 * knots.nextDouble());
                side = -side;
                Point joint = spine[j];
                double tx = joint.x() + length * Math.cos(angle), tz = joint.z() + length * Math.sin(angle);
                double h = Math.max(terrain.plantingHeight(tx, tz), joint.y() + length * (.62 * knots.nextDouble() - .11));
                Point fork = p(tx, h, tz);
                Point elbow = joint.times(.49).add(fork.times(.51)).add(p(.081 * dz * length, .049 * length, -.081 * dx * length));
                terrain.fallenLimb(joint, elbow, .67 * radii[j]);
                terrain.fallenLimb(elbow, fork, .37 * radii[j]);
                mesh.limb(new Point[]{joint, elbow, fork}, new double[]{.67 * radii[j], .37 * radii[j], .15 * radii[j]}, 5, tint);
            }
        }
    }

    private static void strandedLogs(ForestStands forest, LakeTerrain terrain) {
        var debris = new Random(32945);
        for (int i = 0; i < 435; i++) {
            double z = -365 + 180 * debris.nextDouble();
            double x = channel(z) + (i % 2 == 0 ? -1 : 1) * (6.6 + 7.1 * debris.nextDouble());
            double y = terrain.plantingHeight(x, z);
            if (y < .18 || y > 1.85 || path(x, z)) continue;
            float size = .47f + .52f * debris.nextFloat();
            double yaw = Math.atan2(4, channel(z + 2) - channel(z - 2)) + .31 * debris.nextGaussian();
            if (debris.nextBoolean()) yaw += Math.PI;
            if (clearFall(terrain, x, z, size, yaw)) forest.windfall(x, z, size, yaw);
        }
    }

    private static boolean clearFall(LakeTerrain terrain, double x, double z, float size, double yaw) {
        if (terrain.blocksPlant(x, z, 1.18)) return false;
        double dx = 1.74 * size * Math.cos(yaw), dz = 1.74 * size * Math.sin(yaw);
        double a = terrain.plantingHeight(x - dx, z - dz);
        double b = terrain.plantingHeight(x + dx, z + dz);
        for (int j = -5; j <= 5; j++) {
            double t = j * .25;
            double px = x + t * dx, pz = z + t * dz;
            double soil = terrain.plantingHeight(px, pz);
            double relief = soil - (a + .5 * (1 + t) * (b - a));
            if (soil < -.14 || path(px, pz) || terrain.blocksPlant(px, pz, .53 * size)
                    || relief > .129 * size || relief < -.21 * size) return false;
        }
        return true;
    }

    // The floodplain supports sedges in runs of fine sediment, with larger
    // clumps of bracken and scrub on the older, drier benches above it.
    private static void bankCover(ForestStands forest, LakeTerrain terrain, OpeningBudget budget) {
        var growth = new Random(314679);
        for (int side = -1; side <= 1; side += 2) {
            for (int plot = 0; plot < 555; plot++) {
                budget.checkpoint();
                double z = -373 + 191 * growth.nextDouble();
                double d = 6.4 + 18.6 * square(growth.nextDouble());
                double x = channel(z) + side * d;
                double protection = shelter(x, z);
                if (protection < .23) continue;
                double unit = .39 + .55 * growth.nextDouble();
                int count = 9 + (int) (protection * 24);
                for (int i = 0; i < count; i++) {
                    double px = x + 1.35 * growth.nextGaussian(), pz = z + 1.94 * growth.nextGaussian();
                    double y = terrain.plantingHeight(px, pz);
                    if (y < .21 || y > 10.4 || !riverBank(px, pz) || path(px, pz)) continue;
                    boolean brush = y > .88 && growth.nextDouble() < .56;
                    double scale = (.34 + .66 * growth.nextDouble()) * unit * (brush ? 1.16 : .97);
                    if (y < .42 * scale) continue;
                    var kind = brush ? ForestStands.Cover.BRUSH : ForestStands.Cover.SEDGE;
                    forest.place(kind, p(px, y, pz), scale, growth);
                }
            }
        }
    }

    // The channel width changes independently of its centre. Follow the actual
    // submerged triangles and group smaller stones down-current of each outcrop.
    private static void riverBars(ShoreStones stones, LakeTerrain terrain, OpeningBudget budget) {
        var stream = new Random(739163);
        for (int side = -1; side <= 1; side += 2) {
            for (double z = -375 + stream.nextDouble() * 6; z < -181; z += .58 + 4.5 * square(stream.nextDouble())) {
                budget.checkpoint();
                double center = channel(z);
                double wet = 3, dry = 17;
                if (terrain.plantingHeight(center + side * dry, z) <= 0) continue;
                for (int j = 0; j < 8; j++) {
                    double mid = (wet + dry) * .5;
                    if (terrain.plantingHeight(center + side * mid, z) > 0) dry = mid;
                    else wet = mid;
                }
                double bank = wet - .81 + 1.48 * stream.nextDouble();
                double unit = .66 + 1.12 * square(stream.nextDouble());
                int pieces = 6 + stream.nextInt(13);
                for (int i = 0; i < pieces; i++) {
                    double size = i == 0 ? unit : unit * (.07 + .61 * square(stream.nextDouble()));
                    double along = i == 0 ? 0 : unit * (.52 + 1.30 * stream.nextGaussian());
                    double pz = z + along;
                    double cross = bank + (i == 0 ? 0 : unit * stream.nextGaussian());
                    double x = channel(pz) + side * cross;
                    double y = terrain.plantingHeight(x, pz);
                    if (y < -.17 - .52 * size || y > .53 + .8 * size || path(x, pz)) continue;
                    double slope = .25 * (channel(pz + 2) - channel(pz - 2));
                    if (cross < 2.9 * Math.sqrt(1 + slope * slope) + BasinTalus.RADIUS * size
                            || terrain.blocksPlant(x, pz, .49 * size)) continue;
                    rock(stones, stream, x, pz, y, size);
                }
            }
        }
    }

    // Keep the approaches from both walking starts clear as the stands evolve.
    private static boolean path(double x, double z) {
        return square(x - 31) + square(z + 200) < 10 || square(x - 246) + square(z + 228) < 10;
    }

    private static boolean steep(double x, double z) {
        return square(height(x + 1, z) - height(x - 1, z)) + square(height(x, z + 1) - height(x, z - 1)) > 4.4;
    }

    private static void rock(ShoreStones stones, Random seed, double x, double z, double y, double size) {
        int shape = seed.nextInt(stones.count());
        double angle = seed.nextDouble() * 2 * Math.PI;
        if (size > .26) stones.outcrop(shape, p(x, y, z), (float) size, angle);
        else stones.place(shape, p(x, y, z), size, angle);
    }

}
