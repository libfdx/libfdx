package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.water.WaterPatchGrid;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Static coverage of the wave envelope. The hierarchy also works when lakebed shading is disabled. */
public final class LakeFootprint {
    public static final int SIZE = 1024;
    public static final int ROOT = 15;
    public static final int OPEN = WaterPatchGrid.OPEN, DRY = WaterPatchGrid.DRY, BANK = WaterPatchGrid.BANK;
    static final int ORIGIN = MountainBasin.SAMPLES / 2 + BasinHorizon.BANK;
    public static final String SHADER_GRID = "const BASIN_ORIGIN=" + ORIGIN + ".;\n"
            + "const BASIN_STEP=" + MountainBasin.SPACING + ";\n";
    private static final int WIDE = 5;
    private static final int HALF = 1 << (ROOT - 1);
    private final byte[][] basin = levels(ROOT - WIDE);
    private final byte[][] islands = levels(WIDE);

    private static byte[][] levels(int count) {
        byte[][] pyramid = new byte[count + 1][];
        for (int i = 0; i <= count; ++i) {
            pyramid[i] = new byte[(SIZE >> i) * (SIZE >> i)];
            Arrays.fill(pyramid[i], (byte) DRY);
        }
        return pyramid;
    }

    /**
     * Writes the height charts for the bank shader to a caller-owned RGBA buffer.
     * RG follows the rotated survey and the outer bank, B holds the diagonal flag. The disjoint
     * island chart starts at column 352 and uses BA for one-metre heights.
     * Near the landing, RG from column 512 refines bank cells to a quarter metre.
     * Rows from 656 hold shoreline distance and direction, also cached on the lake for buoyancy.
     */
    public LakeFootprint(LakeTerrain lake, ByteBuffer heights) {
        this(lake, heights, OpeningBudget.UNLIMITED);
    }

    LakeFootprint(LakeTerrain lake, ByteBuffer heights, OpeningBudget budget) {
        int n = MountainBasin.SAMPLES, pad = BasinHorizon.BANK;
        // Keep one previous row to compute a bank height only once, including the
        // irregular shallows beyond the survey. The farthest row is entirely dry.
        float[] previous = new float[SIZE];
        for (int row = -pad; row < n + pad; row++) {
            budget.checkpoint();
            float left = 0, diagonal = 0;
            for (int col = -pad; col < n + pad; col++) {
                int i = col + pad;
                int at = (row + pad) * SIZE + i;
                float h = BasinHorizon.bankHeight(lake, col, row);
                pack(heights, 4 * at, h * 32 + 4096);
                boolean alternate = col >= 0 && row >= 0 && col < n - 1 && row < n - 1
                        && lake.alternateBankDiagonal(row * n + col);
                heights.put(4 * at + 2, (byte) (alternate ? 255 : 0));
                float low = Math.min(Math.min(diagonal, previous[i]), Math.min(left, h));
                diagonal = previous[i];
                previous[i] = left = h;
                if (row == -pad || col == -pad || low > LakeWaves.SURFACE_BOUND) continue;
                // Project the full rotated cell, including narrow channels and the outside rim.
                double east = (col - .5 - n / 2) * MountainBasin.SPACING;
                double south = (row - .5 - n / 2) * MountainBasin.SPACING;
                double x = east * MountainBasin.COS + south * MountainBasin.SIN;
                double z = south * MountainBasin.COS - east * MountainBasin.SIN;
                double radius = .5 * MountainBasin.SPACING * (Math.abs(MountainBasin.COS) + Math.abs(MountainBasin.SIN));
                for (int j = cell(z - radius); j <= cell(z + radius); j++) {
                    for (int k = cell(x - radius); k <= cell(x + radius); k++) {
                        basin[0][j * SIZE + k] = BANK;
                    }
                }
            }
        }

        // The shore charts sit within the deep, level centre of the basin. Include
        // the northern and eastern endpoints for bilinear samples on shared edges.
        for (int z = -448; z <= 128; z++) {
            budget.checkpoint();
            float left = 0, diagonal = 0;
            for (int x = -160; x <= 448; x++) {
                int i = x + SIZE / 2;
                int at = (z + SIZE / 2) * SIZE + i;
                float h = (float) lake.plantingHeight(x, z);
                pack(heights, 4 * at + 2, h * 1024 + 32768);
                if (x > -160 && z > -448) {
                    float low = Math.min(Math.min(diagonal, previous[i]), Math.min(left, h));
                    float high = Math.max(Math.max(diagonal, previous[i]), Math.max(left, h));
                    islands[0][at - SIZE - 1] = (byte) (low > LakeWaves.SURFACE_BOUND ? DRY :
                            high < -LakeWaves.SURFACE_BOUND ? OPEN : BANK);
                }
                diagonal = previous[i];
                previous[i] = left = h;
            }
        }
        landingHeights(lake, heights, budget);
        lake.banks(new ShoreDistance(heights));
        reduce(islands);
        for (int z = -448; z < 128; z += 32) {
            for (int x = -160; x < 448; x += 32) {
                basin[0][cell(z) * SIZE + cell(x)] = islands[WIDE][islandIndex(x, z, WIDE)];
            }
        }
        reduce(basin);
    }

    // The landing has curved rows and a very steep outer rim. Reuse spare RG
    // texels beside the basin chart. The one-metre survey selects exactly the
    // cells that can need refinement in shoreline(), including their borders.
    private void landingHeights(LakeTerrain lake, ByteBuffer heights, OpeningBudget budget) {
        for (int z = -68; z < 72; z++) {
            budget.checkpoint();
            for (int x = -72; x < 24; x++) {
                if (islands[0][islandIndex(x, z, 0)] != BANK) continue;
                int cell = (z + 68) * 4 * SIZE + (x + 72) * 4 + 512;
                for (int j = 0; j <= 4; j++) {
                    for (int i = 0; i <= 4; i++) {
                        float level = (float) lake.plantingHeight(x + .25 * i, z + .25 * j);
                        pack(heights, 4 * (cell + j * SIZE + i), level * 1024 + 32768);
                    }
                }
            }
        }
    }

    private static void pack(ByteBuffer dst, int offset, float scaled) {
        int value = Math.clamp(Math.round(scaled), 0, 65535);
        dst.put(offset, (byte) (value >> 8));
        dst.put(offset + 1, (byte) value);
    }

    private static int cell(double position) {
        return (int) (position + HALF) >> WIDE;
    }

    private static int islandIndex(int x, int z, int level) {
        return ((z + SIZE / 2) >> level) * (SIZE >> level) + ((x + SIZE / 2) >> level);
    }

    private static void reduce(byte[][] pyramid) {
        for (int l = 1; l < pyramid.length; ++l) {
            int width = SIZE >> l;
            byte[] input = pyramid[l - 1];
            for (int z = 0; z < width; ++z) {
                for (int x = 0; x < width; ++x) {
                    int i = 4 * z * width + 2 * x;
                    pyramid[l][z * width + x] = (byte) (input[i] | input[i + 1]
                            | input[i + 2 * width] | input[i + 2 * width + 1]);
                }
            }
        }
    }

    /** Lower corner and log2 side length of an aligned patch within the root. */
    public int coverage(int x, int z, int level) {
        if (level < WIDE && x >= -160 && x < 448 && z >= -448 && z < 128) {
            return islands[level][islandIndex(x, z, level)];
        }
        int l = Math.max(0, level - WIDE);
        return basin[l][(cell(z) >> l) * (SIZE >> l) + (cell(x) >> l)];
    }

}
