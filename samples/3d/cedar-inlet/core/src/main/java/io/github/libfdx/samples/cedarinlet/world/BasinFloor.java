package io.github.libfdx.samples.cedarinlet.world;

import java.util.Random;

/** A rolling window of world-seeded undergrowth. Each tile is regenerated identically on a return visit. */
final class BasinFloor {
    static final int METRES = 16, SIDE = 7, SITES = 48;
    static final int CAPACITY = SIDE * SIDE * SITES;
    static final int SEDGE = ForestStands.Cover.SEDGE.ordinal(), BRUSH = ForestStands.Cover.BRUSH.ordinal();
    static final int FIRST_STONE = ForestStands.Cover.STONE_0.ordinal();
    static final int STONE_COUNT = ForestStands.Cover.STONE_5.ordinal() - FIRST_STONE + 1;

    static final class Tile {
        int x = Integer.MIN_VALUE, z, count;
        final int[] kind = new int[SITES];
        final float[] instances = new float[SITES * 6];
    }

    final Tile[] tiles = new Tile[SIDE * SIDE];
    private final Random scatter = new Random(0);
    private int centreX = Integer.MIN_VALUE, centreZ;

    BasinFloor() {
        for (int i = 0; i < tiles.length; i++) tiles[i] = new Tile();
    }

    boolean update(LakeTerrain lake, float eyeX, float eyeZ) {
        int cx = (int) Math.floor(eyeX / METRES), cz = (int) Math.floor(eyeZ / METRES);
        if (cx == centreX && cz == centreZ) return false;
        centreX = cx;
        centreZ = cz;
        for (int z = cz - SIDE / 2; z <= cz + SIDE / 2; z++) {
            for (int x = cx - SIDE / 2; x <= cx + SIDE / 2; x++) {
                Tile tile = tiles[Math.floorMod(z, SIDE) * SIDE + Math.floorMod(x, SIDE)];
                if (tile.x != x || tile.z != z) populate(lake, tile, x, z);
            }
        }
        return true;
    }

    private void populate(LakeTerrain lake, Tile tile, int tx, int tz) {
        tile.x = tx;
        tile.z = tz;
        tile.count = 0;
        scatter.setSeed((tx * 73856093L) ^ (tz * 19349663L) ^ 0x6acd7539L);
        for (int j = 0; j < SITES; j++) {
            double x = (tx + scatter.nextDouble()) * METRES;
            double z = (tz + scatter.nextDouble()) * METRES;
            double y = lake.floorHeight(x, z);
            if (y < .36) continue;
            double dx = lake.floorHeight(x + .5, z) - lake.floorHeight(x - .5, z);
            double dz = lake.floorHeight(x, z + .5) - lake.floorHeight(x, z - .5);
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
                scale = .13 + .81 * Math.pow(scatter.nextDouble(), 2);
                y -= scale * (.10 + .44 * slope);
            } else if (scatter.nextDouble() < growth * (.25 + .75 * glade)) {
                kind = scatter.nextDouble() < .12 + .51 * canopy ? BRUSH : SEDGE;
                scale = (.39 + .69 * scatter.nextDouble()) * (.78 + .30 * glade);
                y -= scale * (.025 + .38 * slope);
            } else continue;
            if (lake.nearTrunk(x, z, .35 * scale)) continue;
            int index = tile.count++;
            tile.kind[index] = kind;
            int off = index * 6;
            double angle = scatter.nextDouble() * 2 * Math.PI;
            tile.instances[off] = (float) x;
            tile.instances[off + 1] = (float) y;
            tile.instances[off + 2] = (float) z;
            tile.instances[off + 3] = (float) scale;
            // A double-length rotation marks the distance-faded floor instances in shore.wgsl.
            tile.instances[off + 4] = (float) (2 * Math.cos(angle));
            tile.instances[off + 5] = (float) (2 * Math.sin(angle));
        }
    }

}
