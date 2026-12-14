package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import io.github.libfdx.samples.cedarinlet.boating.BeachSurf;
import java.util.Random;

/** The wooded point across from the landing. All distances, including the planting margins, are metres. */
public final class NorthShore {
    static final int WEST = -130, EAST = 422, SOUTH = -150;
    static final int NORTH = -410;
    static final int STEP = 2;

    private NorthShore() {}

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

    static void surface(SceneryMesh mesh) {
        GroundVertex[] near = new GroundVertex[1 + (EAST - WEST) / STEP], far = new GroundVertex[near.length];
        for (int z = NORTH; z <= SOUTH; z += STEP) {
            mesh.budget.checkpoint();
            for (int i = 0; i < far.length; i++) {
                int x = WEST + i * STEP;
                double y = height(x, z);
                double left = height(x - STEP, z), right = height(x + STEP, z);
                double up = height(x, z - STEP), down = height(x, z + STEP);
                Point normal = p(left - right, 2 * STEP, up - down).unit();
                double hollow = Math.clamp((left + right + up + down - 4 * y) * .11, 0., .44);
                int tint = (int) Math.round(cove(x, z) * 255) << 16
                        | (int) Math.round((1 - hollow) * 255);
                far[i] = new GroundVertex(p(x, y, z), normal, tint);
                if (z > NORTH && i > 0) mesh.groundQuad(near[i - 1], far[i - 1], far[i], near[i], FOREST_SOIL);
            }
            GroundVertex[] swap = near;
            near = far;
            far = swap;
        }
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
                if (y > .46 + 1.17 * cove(tx, tz) && firs.nextDouble() < .78 - glade * .55
                        && (!steep(tx, tz) || upland < .12) && !path(tx, tz)) {
                    forest.plant(p(tx, y, tz), height, firs);
                }
                // Separate seed streams keep the stand fixed when the debris density changes.
                for (int j = 0; j < 5; j++) {
                    double px = x + scatter.nextDouble() * 5, pz = z + scatter.nextDouble() * 5;
                    double h = terrain.plantingHeight(px, pz);
                    if (h < -2.5 || h > 35) continue;
                    double r = scatter.nextDouble();
                    if (cove(px, pz) > .42 && h < 1.6) {
                        double shoal = Math.sin(.18 * px + .52 * pz + glade) * Math.sin(.39 * px - .17 * pz);
                        if (h < -.24 && shoal > .28 && r < .81)
                            rock(stones, scatter, px, pz, h, .32 + 1.74 * r);
                        if (h > .68 && h < 1.55 && r < .07 && shoal < -.24)
                            forest.place(ForestStands.Cover.SNAG, p(px, h, pz), .51 + r * 6, scatter);
                    } else if (highland(px, pz) > .33 && !path(px, pz)) {
                        if (r < (h < 2 ? .49 : .085) && Math.abs(px - channel(pz)) > 3.5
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
            if (h <= .68 || h > 31 || path(x, z) || steep(x, z) || terrain.blocksPlant(x, z, 1.16)) continue;
            if (Math.sin(.21 * x - .18 * z) + Math.sin(.29 * z) < -.4) continue;
            forest.plant(p(x, h, z), 2.4 + 8.6 * saplings.nextDouble(), saplings);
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
        forest.windfall(253.3, -229.1, .89f, 1.27);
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
