package io.github.libfdx.samples.cedarinlet.world;

import java.io.IOException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HeadwallRidgeTest {
    @Test
    void twoRockShouldersAndTheirNotchAreConfinedToOneCrest() {
        var ridge = new HeadwallRidge();
        assertTrue(ridge.height(grid(1281), grid(1344)) > 50);
        assertTrue(ridge.height(grid(1256), grid(1411)) < -10);
        assertTrue(ridge.height(grid(1216), grid(1471)) > 30);
        assertTrue(ridge.affectsCell(177, 183));
        for (int[] neighbour : new int[][]{{796, 1973}, {552, 2382}, {0, 0}, {817, 557}}) {
            int x = grid(neighbour[0]), z = grid(neighbour[1]);
            assertEquals(0, ridge.height(x, z));
            assertEquals(HeadwallRidge.FLAT, ridge.reliefColor(x, z));
            assertFalse(ridge.affectsCell(x / 8, z / 8));
        }
    }

    @Test
    void refinedTrianglesCarryTheCrestAndGulliesToWithinTheSurveyPrecision() throws IOException {
        var ridge = new HeadwallRidge();
        byte[] data = asset("basin-ridges.bin");
        var measured = new BasinRidges(data, 0);
        var shaped = new BasinRidges(data, 0, asset("basin-cover.bin"));
        int cells = MountainBasin.SAMPLES - 1;
        int samples = 0;
        for (int r = 0; r < cells; r++) {
            for (int c = 0; c < cells; c++) {
                if (!ridge.affectsCell(c, r)) continue;
                int cell = r * cells + c;
                for (int z = r * 8; z < (r + 1) * 8; z++) {
                    for (int x = c * 8; x < (c + 1) * 8; x++) {
                        double rise = ridge.height(x, z);
                        if (Math.abs(rise) < 1) continue;
                        double original = measured.height(cell, x, z, Double.NaN);
                        double surface = shaped.height(cell, x, z, Double.NaN);
                        assertEquals(rise, surface - original, .5, "Survey point " + x + ", " + z);
                        samples++;
                    }
                }
            }
        }
        assertTrue(samples > 0);
    }

    @Test
    void distantGrassUsesThePlantingSoilIndependentlyOfRockShading() throws IOException {
        byte[] habitat = asset("basin-cover.bin");
        var ridges = new BasinRidges(asset("basin-ridges.bin"), 0, habitat);
        var lake = new LakeTerrain();
        lake.basinSurface(ridges, habitat);
        for (int[] site : new int[][]{{817, 557, 86}, {701, 982, 215}, {1037, 972, 302},
                {1195, 1421, 604}, {1256, 1411, 740}}) {
            int col = grid(site[0]), row = grid(site[1]), height = site[2];
            double east = (col - 1280) * MountainBasin.SPACING / 8;
            double south = (row - 1280) * MountainBasin.SPACING / 8;
            double x = east * MountainBasin.COS + south * MountainBasin.SIN;
            double z = -east * MountainBasin.SIN + south * MountainBasin.COS;
            assertEquals(lake.meadowSoil(x, z, height), (ridges.groundColor(col, row, height) >> 3 & 31) / 31.,
                    .5 / 31 + .0001);
        }
        assertEquals(31, ridges.groundColor(grid(817), grid(557), 86) >> 3 & 31);
        assertEquals(0, ridges.groundColor(grid(1281), grid(1344), 851) >> 3 & 31);
    }

    private static int grid(double metres) {
        return (int) Math.round(metres * 8 / MountainBasin.SPACING) + 4 * (MountainBasin.SAMPLES - 1);
    }

    private static byte[] asset(String file) throws IOException {
        try (var input = HeadwallRidgeTest.class.getResourceAsStream("/terrain/" + file)) {
            assertNotNull(input);
            return input.readAllBytes();
        }
    }

}
