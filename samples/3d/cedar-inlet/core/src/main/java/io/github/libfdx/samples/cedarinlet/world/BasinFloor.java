package io.github.libfdx.samples.cedarinlet.world;

import java.util.Arrays;
import java.util.Random;
import java.util.function.Consumer;

/** World-seeded undergrowth. Fixed tussocks and rolling tiles share the same loose stone survey. */
final class BasinFloor {
    static final int METRES = 16, SIDE = 9;
    private static final int SCATTER = 48, GRASS_SIDE = 22, SITES = SCATTER + GRASS_SIDE * GRASS_SIDE;
    static final int GRASS_CAPACITY = SIDE * SIDE * GRASS_SIDE * GRASS_SIDE, SCATTER_CAPACITY = SIDE * SIDE * SCATTER;
    static final int SEDGE = ForestStands.Cover.SEDGE.ordinal(), BRUSH = ForestStands.Cover.BRUSH.ordinal();
    static final int MEADOW = ForestStands.Cover.MEADOW.ordinal();
    static final int FIRST_STONE = ForestStands.Cover.STONE_0.ordinal();
    static final int STONE_COUNT = ForestStands.Cover.STONE_5.ordinal() - FIRST_STONE + 1;

    static final class Tile {
        int x = Integer.MIN_VALUE, z, count, scatterCount;
        final int[] kind;
        final boolean[] island;
        final float[] instances;

        Tile(int capacity) {
            kind = new int[capacity];
            island = new boolean[capacity];
            instances = new float[capacity * 6];
        }

    }

    private final Consumer<Tile> changed;
    final Tile[] tiles = new Tile[SIDE * SIDE];
    // Include the next tile's rocks before accepting leaves at the edge of a visible tile.
    private static final int BORDER_SIDE = SIDE + 2;
    private final Tile[] candidates = new Tile[BORDER_SIDE * BORDER_SIDE];
    private static final int[] NEAREST = nearestFirst();
    private final Tile grass = new Tile(GRASS_SIDE);
    private final Tile pending = new Tile(SITES);
    private final Random scatter = new Random(0);
    private final double[] plane = new double[3];
    private int centreX = Integer.MIN_VALUE, centreZ;
    private int cursor = SIDE * SIDE, neighbour, row;

    private static int[] nearestFirst() {
        int[] order = new int[SIDE * SIDE];
        int at = 0;
        for (int distance = 0; distance <= 2 * (SIDE / 2) * (SIDE / 2); distance++) {
            for (int i = 0; i < order.length; i++) {
                int x = i % SIDE - SIDE / 2, z = i / SIDE - SIDE / 2;
                if (x * x + z * z == distance) order[at++] = i;
            }
        }
        return order;
    }

    BasinFloor() {
        this(null);
    }

    // Invokes changed for the outgoing and incoming tiles immediately before publishing.
    // Both refer to reused storage and are only valid during the callback.
    BasinFloor(Consumer<Tile> changed) {
        this.changed = changed;
        for (int i = 0; i < tiles.length; i++) tiles[i] = new Tile(SITES);
        for (int i = 0; i < candidates.length; i++) candidates[i] = new Tile(SCATTER);
    }

    boolean update(LakeTerrain lake, float eyeX, float eyeZ) {
        return stream(lake, eyeX, eyeZ, Long.MAX_VALUE);
    }

    boolean settled() {
        return cursor == NEAREST.length && pending.x == Integer.MIN_VALUE;
    }

    // Publish only complete tiles. A deadline can interrupt between a neighbour's scatter
    // and any of the individually seeded grass rows, including on the single-threaded web runtime.
    boolean stream(LakeTerrain lake, float eyeX, float eyeZ, long deadline) {
        int cx = (int) Math.floor(eyeX / METRES), cz = (int) Math.floor(eyeZ / METRES);
        if (cx != centreX || cz != centreZ) {
            centreX = cx;
            centreZ = cz;
            cursor = 0;
            if (pending.x != Integer.MIN_VALUE && (Math.abs(cx - pending.x) > SIDE / 2
                    || Math.abs(cz - pending.z) > SIDE / 2)) pending.x = Integer.MIN_VALUE;
        }
        boolean published = false;
        do {
            if (pending.x == Integer.MIN_VALUE) {
                while (cursor < NEAREST.length) {
                    int offset = NEAREST[cursor++];
                    int x = cx + offset % SIDE - SIDE / 2, z = cz + offset / SIDE - SIDE / 2;
                    Tile tile = tiles[slot(x, z)];
                    if (tile.x == x && tile.z == z) continue;
                    pending.x = x;
                    pending.z = z;
                    pending.count = neighbour = row = 0;
                    break;
                }
                if (pending.x == Integer.MIN_VALUE) break;
            }
            if (neighbour < 9) {
                int x = pending.x + neighbour % 3 - 1, z = pending.z + neighbour / 3 - 1;
                Tile tile = candidatesAt(x, z);
                if (tile.x != x || tile.z != z) populate(lake, tile, x, z);
                if (++neighbour == 9) fitPlants(lake, candidatesAt(pending.x, pending.z), pending);
            } else {
                if (row == 0 && !lake.canGrowGrass((pending.x + .5) * METRES, (pending.z + .5) * METRES, METRES * .5)) {
                    row = GRASS_SIDE;
                } else {
                    grass.count = 0;
                    grass(lake, grass, pending.x, pending.z, row++);
                    fitPlants(lake, grass, pending);
                }
                if (row == GRASS_SIDE) {
                    Tile tile = tiles[slot(pending.x, pending.z)];
                    if (changed != null) {
                        changed.accept(tile);
                        changed.accept(pending);
                    }
                    tile.x = pending.x;
                    tile.z = pending.z;
                    tile.count = pending.count;
                    System.arraycopy(pending.kind, 0, tile.kind, 0, tile.count);
                    System.arraycopy(pending.island, 0, tile.island, 0, tile.count);
                    System.arraycopy(pending.instances, 0, tile.instances, 0, tile.count * 6);
                    pending.x = Integer.MIN_VALUE;
                    published = true;
                }
            }
        } while (deadline == Long.MAX_VALUE || System.nanoTime() < deadline);
        return published;
    }

    private int slot(int x, int z) {
        return Math.floorMod(z, SIDE) * SIDE + Math.floorMod(x, SIDE);
    }

    private Tile candidatesAt(int x, int z) {
        return candidates[Math.floorMod(z, BORDER_SIDE) * BORDER_SIDE + Math.floorMod(x, BORDER_SIDE)];
    }

    private void fitPlants(LakeTerrain lake, Tile source, Tile tile) {
        for (int i = 0; i < source.count; i++) {
            int at = i * 6, kind = source.kind[i];
            boolean plant = kind < FIRST_STONE;
            if (plant && touchesLooseStone(lake, source.instances[at], source.instances[at + 2],
                    GroundCoverSite.reach(kind, source.instances[at + 3]))) continue;
            int dest = tile.count++;
            tile.kind[dest] = kind;
            tile.island[dest] = source.island[i];
            System.arraycopy(source.instances, at, tile.instances, dest * 6, 6);
            if (plant) GroundCoverSite.fit(lake, kind, tile.instances, dest * 6, true);
        }
    }

    private boolean touchesLooseStone(LakeTerrain lake, double x, double z, double r) {
        // Loose stones have scale below one. Include every tile within reach of the largest scan.
        double reach = r + lake.floorStoneRadius();
        for (int tz = (int) Math.floor((z - reach) / METRES); tz <= Math.floor((z + reach) / METRES); tz++) {
            for (int tx = (int) Math.floor((x - reach) / METRES); tx <= Math.floor((x + reach) / METRES); tx++) {
                Tile neighbour = candidatesAt(tx, tz);
                for (int j = 0; j < neighbour.scatterCount; j++) {
                    if (neighbour.kind[j] >= FIRST_STONE
                            && lake.touchesFloorStone(neighbour.kind[j], neighbour.instances, 6 * j, x, z, r)) return true;
                }
            }
        }
        return false;
    }

    private void populate(LakeTerrain lake, Tile tile, int tx, int tz) {
        tile.x = tx;
        tile.z = tz;
        tile.count = 0;
        scatter.setSeed((tx * 73856093L) ^ (tz * 19349663L) ^ 0x6acd7539L);
        for (int j = 0; j < SCATTER; j++) {
            double x = (float) ((tx + scatter.nextDouble()) * METRES);
            double z = (float) ((tz + scatter.nextDouble()) * METRES);
            double y = lake.basinFloorHeight(x, z);
            if (y < .36) continue;
            double ground = y;
            double dx = lake.basinFloorHeight(x + .5, z) - lake.basinFloorHeight(x - .5, z);
            double dz = lake.basinFloorHeight(x, z + .5) - lake.basinFloorHeight(x, z - .5);
            double slope = Math.hypot(dx, dz);
            if (slope > 1.45) continue;
            double canopy = lake.canopy(x, z);
            double glade = .5 + .26 * Math.sin(.19 * x + .13 * z + Math.sin(.08 * z))
                    + .24 * Math.cos(.11 * z - .24 * x);
            double growth = Math.clamp((815 - y) / 185, 0., 1.) * Math.clamp((1.12 - slope) * 1.9, 0., 1.);
            double roll = scatter.nextDouble();
            int kind;
            double scale;
            if (roll < .065 + .12 * Math.min(1., slope) + .09 * (1 - growth)) {
                kind = FIRST_STONE + scatter.nextInt(STONE_COUNT);
                // Pebbles supply the last few centimetres of detail underfoot.
                // Larger rock fragments belong to persistent basin and shoreline placements.
                scale = (float) (.035 + .105 * Math.pow(scatter.nextDouble(), 2));
            } else if (scatter.nextDouble() < growth * (.25 + .75 * glade)) {
                kind = scatter.nextDouble() < .12 + .51 * canopy ? BRUSH : SEDGE;
                scale = (.39 + .69 * scatter.nextDouble()) * (.78 + .30 * glade);
            } else continue;
            if (lake.nearTrunk(x, z, .35 * scale)) continue;
            double angle = scatter.nextDouble() * 2 * Math.PI;
            if (lake.coveredByLanding(x, z, ground)) continue;
            if ((kind == SEDGE || kind == BRUSH) && (lake.meadowSoil(x, z, ground) == 0
                    || !GroundCoverSite.suitable(lake, kind, x, z, scale))) continue;
            if (kind >= FIRST_STONE) {
                if (lake.stoneTouchesGrass(kind, x, z, scale)) continue;
                y = lake.rockBase(x, z, lake.floorStoneRadius() * scale, plane);
                if (!Double.isFinite(y)) continue;
            }
            int index = tile.count++;
            tile.kind[index] = kind;
            tile.island[index] = false;
            int off = index * 6;
            tile.instances[off] = (float) x;
            tile.instances[off + 1] = (float) y;
            tile.instances[off + 2] = (float) z;
            tile.instances[off + 3] = (float) scale;
            tile.instances[off + 4] = kind >= FIRST_STONE ? (float) (angle + 8) : (float) Math.cos(angle);
            tile.instances[off + 5] = kind >= FIRST_STONE ? LakeTerrain.packedGrade(plane) : (float) Math.sin(angle);
        }
        tile.scatterCount = tile.count;
    }

    // Stratified roots avoid random empty tiles around the camera.
    static double meadow(double x, double z) {
        return .50 + .23 * Math.sin(.16 * x + .11 * z + .85 * Math.sin(.077 * z))
                + .17 * Math.cos(.105 * z - .18 * x) + .10 * Math.sin(1.18 * x + .72 * z + 1.4 * Math.sin(.88 * z));
    }

    // The four bytes select the root's jitter, density draw and size on a return visit.
    private static int meadowSeed(int x, int z) {
        int bits = x * 0x9e3779b9 ^ z * 0x27d4eb2d;
        bits = (bits ^ bits >>> 16) * 0x7feb352d;
        bits = (bits ^ bits >>> 15) * 0x846ca68b;
        return bits ^ bits >>> 16;
    }

    // Fine grass is planted once alongside the tree roots. Reuse the same stone
    // candidates as the rolling undergrowth, including on the edges of a tile.
    record Tussocks(float x, float z, boolean island, float[] roots) {
        boolean near(float eyeX, float eyeZ, float distance) {
            float dx = Math.max(0, Math.abs(x - eyeX) - METRES / 2);
            float dz = Math.max(0, Math.abs(z - eyeZ) - METRES / 2);
            return dx * dx + dz * dz <= distance * distance;
        }

    }

    private static final int SHOOTS = 54;

    void plantTussocks(LakeTerrain lake, OpeningBudget budget) {
        lake.tussocks.clear();
        float[] roots = new float[SHOOTS * SHOOTS * 6];
        plantTussocks(lake, budget, roots, true);
        plantTussocks(lake, budget, roots, false);
    }

    private void plantTussocks(LakeTerrain lake, OpeningBudget budget, float[] roots, boolean island) {
        var region = island ? LakeTerrain.LANDING_ROOTS : LakeTerrain.NORTHERN_ROOTS;
        int limit = island ? region.x() + region.width() : NorthShore.RIVER_WEST;
        for (int tz = Math.floorDiv(region.z(), METRES); tz * METRES < region.z() + region.depth(); tz++) {
            for (int tx = Math.floorDiv(region.x(), METRES); tx * METRES < limit; tx++) {
                budget.checkpoint();
                float cx = (tx + .5f) * METRES, cz = (tz + .5f) * METRES;
                if (!lake.grassPlot(cx, cz, METRES * .5, island)) continue;
                for (int z = tz - 1; z <= tz + 1; z++) {
                    for (int x = tx - 1; x <= tx + 1; x++) {
                        Tile tile = candidatesAt(x, z);
                        if (tile.x != x || tile.z != z) populate(lake, tile, x, z);
                    }
                }
                int count = 0;
                for (int strip = 0; strip < SHOOTS; strip++) {
                    budget.checkpoint();
                    count = tussocks(lake, tx, tz, island, strip, roots, count);
                }
                if (count > 0) lake.tussocks.add(new Tussocks(cx, cz, island, Arrays.copyOf(roots, count)));
            }
        }
    }

    private int tussocks(LakeTerrain lake, int tx, int tz, boolean island, int strip, float[] roots, int count) {
        for (int j = 0; j < SHOOTS; j++) {
            int ix = tx * SHOOTS + j, iz = tz * SHOOTS + strip;
            int seed = meadowSeed(ix + 1571, iz - 2017);
            double x = (float) ((ix + .01 + .98 * ((seed & 255) + .5) / 256) * METRES / SHOOTS);
            double z = (float) ((iz + .01 + .98 * (((seed >>> 8) & 255) + .5) / 256) * METRES / SHOOTS);
            double roll = (((seed >>> 16) & 255) + .5) / 256, size = ((seed >>> 24) + .5) / 256;
            double y = lake.grassPlane(x, z, plane);
            if (y < .45 || y > 21) continue;
            if (island && (!lake.onStartingIsland(x, z) || !AlpineShore.canPlant(x, z)
                    || lake.nearGrassRoot(x, z, .26))) continue;
            double grade = Math.hypot(plane[0], plane[1]);
            if (grade >= 1.12) continue;
            double patch = island ? (.34 + .66 * meadow(x, z)) * AlpineShore.meadowWeight(x, z)
                    : NorthShore.forestGrass(x, z, y, meadow(x, z));
            if (patch < .052) continue;
            // Wide sunlit patches contain small, uneven mats of taller grass.
            double clutch = .50 + .24 * Math.sin(1.23 * x + .87 * z + Math.sin(z))
                    + .26 * Math.cos(1.73 * z - .93 * x);
            double mat = .31 + .16 * Math.cos(4.31 * x + 2.79 * z + Math.sin(1.87 * z))
                    + .15 * Math.sin(3.84 * z - 4.73 * x);
            double density = Math.clamp(.97 * clutch + .74 * patch + mat - .55, 0., 1.);
            double growth = density * Math.clamp((1.15 - grade) * 3., 0., 1.);
            if (roll >= growth) continue;
            float scale = (float) ((.91 + 1.27 * size) * (.49 + .47 * patch + .53 * clutch + .52 * mat));
            double radius = .236 * scale + .04;
            if (lake.blocksPlant(x, z, radius, y - grade * radius - .033)) {
                scale *= .52f;
                radius = .236 * scale + .04;
                if (lake.blocksPlant(x, z, radius, y - grade * radius - .033)) continue;
            }
            if (touchesLooseStone(lake, x, z, radius)) continue;
            if (island && (Landing.reserved(x, z, radius) || AlpineShore.inCabin(x + radius, z)
                    || AlpineShore.inCabin(x - radius, z) || AlpineShore.inCabin(x, z + radius)
                    || AlpineShore.inCabin(x, z - radius))) continue;
            int slope = LakeTerrain.packedGrade(plane);
            double gx = (slope % 2048 - 1024) / 512., gz = (slope / 2048 - 1024) / 512.;
            if (plane[2] < radius && !lake.clearsCrown(x, z, y, gx, gz, radius)) continue;
            // Cover the off-centre fans on the downhill side of a crease.
            // Their feet are 12.5 mm below the model origin at full scale.
            double foot = .079 * scale;
            // The clearance query also includes the four corners of the box.
            if (plane[2] < Math.sqrt(2) * foot && !(island
                    ? lake.buriedOnIsland(x, z, y - .011 * scale, gx, gz, foot)
                    : lake.buriedOnPoint(x, z, y - .011 * scale, gx, gz, foot))) continue;
            roots[count++] = (float) x;
            roots[count++] = (float) y;
            roots[count++] = (float) z;
            roots[count++] = scale;
            // Negative angles distinguish these tufts from the long meadow grass in grassSurface.
            roots[count++] = (float) (-1. - ((seed * 0x9e3779b9) >>> 16) * (2 * Math.PI / 65536));
            roots[count++] = slope;
        }
        return count;
    }

    private void grass(LakeTerrain lake, Tile tile, int tx, int tz, int row) {
        for (int j = row * GRASS_SIDE; j < (row + 1) * GRASS_SIDE; j++) {
            int ix = tx * GRASS_SIDE + j % GRASS_SIDE, iz = tz * GRASS_SIDE + j / GRASS_SIDE;
            int seed = meadowSeed(ix, iz);
            double x = (float) ((ix + .16 + .68 * ((seed & 255) + .5) / 256) * METRES / GRASS_SIDE);
            double z = (float) ((iz + .16 + .68 * (((seed >>> 8) & 255) + .5) / 256) * METRES / GRASS_SIDE);
            double roll = (((seed >>> 16) & 255) + .5) / 256, size = ((seed >>> 24) + .5) / 256;
            double yaw = ((seed * 0x9e3779b9) >>> 16) * (2 * Math.PI / 65536);
            double h = lake.plantingHeight(x, z);
            if (h < .16 || h >= 815) continue;
            // A steeper grade can only reduce growth. Test the upper bound before
            // querying the four neighbouring faces of the soil mesh.
            double patch = meadow(x, z);
            double bank = NorthShore.bankGrass(x, z, h, patch);
            double fertility = Math.max(lake.meadowSoil(x, z, h) * (.12 + .88 * patch), bank);
            if (roll >= fertility) continue;
            double grade = Math.hypot(lake.plantingHeight(x + .5, z) - lake.plantingHeight(x - .5, z),
                    lake.plantingHeight(x, z + .5) - lake.plantingHeight(x, z - .5));
            double growth = Math.clamp((h - .16) * 2.8, 0., 1.) * Math.clamp((815 - h) / 185, 0., 1.)
                    * Math.clamp((1.04 - grade) * 2.5, 0., 1.);
            double density = growth * fertility;
            if (roll >= density) continue;
            if (bank > 0 && lake.nearGrassRoot(x, z, .24)) continue;
            boolean island = lake.onStartingIsland(x, z);
            if (island) {
                // The planted shoreline already has photographed tufts and their contact litter.
                if (roll >= density * AlpineShore.meadowWeight(x, z)
                        || lake.nearGrassRoot(x, z, .34)) continue;
            }
            double scale = (.42 + .76 * size) * (.78 + .57 * patch) * (.72 + .28 * growth);
            if (bank > 0) scale *= .78 + .46 * bank;
            for (int attempt = 0; attempt < 3; attempt++, scale *= .66) {
                scale = (float) scale;
                if (!GroundCoverSite.suitable(lake, MEADOW, x, z, scale)) continue;
                int i = tile.count++, at = i * 6;
                tile.kind[i] = MEADOW;
                tile.island[i] = island;
                tile.instances[at] = (float) x;
                tile.instances[at + 1] = (float) h;
                tile.instances[at + 2] = (float) z;
                tile.instances[at + 3] = (float) scale;
                tile.instances[at + 4] = (float) (2 * Math.cos(yaw));
                tile.instances[at + 5] = (float) (2 * Math.sin(yaw));
                break;
            }
        }
    }

}
