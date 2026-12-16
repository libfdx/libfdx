package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NorthShoreTest {
    private static final LakeTerrain lake = new LakeTerrain();
    private static final ForestStands forest = new ForestStands(lake);
    private static Warehouse warehouse;

    @BeforeAll
    static void survey() throws IOException {
        MountainBasin.build(new SceneryMesh(), ShoreAssets.read("terrain/elevation.bin"),
                ShoreAssets.read("terrain/basin-ridges.bin"), ShoreAssets.read("terrain/basin-cover.bin"),
                forest, ShoreAssets.stones(forest), lake);
        forest.prepareTalus(ShoreAssets.read("terrain/basin-talus.bin"));
        warehouse = new Warehouse(ShoreAssets.read("structures/warehouse.glb"), new SceneryMesh());
    }

    @Test
    void lakeTilesCutThroughBothTerrainSurveysAndKeepNarrowPassages() {
        int size = LakeFootprint.SIZE;
        var charts = java.nio.ByteBuffer.allocate(size * size * 4);
        var footprint = new LakeFootprint(lake, charts);
        assertEquals(LakeFootprint.DRY, footprint.coverage(2700, -1500, 0));
        assertEquals(LakeFootprint.DRY, footprint.coverage(39, -222, 0));
        assertEquals(LakeFootprint.OPEN, footprint.coverage(0, -124, 0));
        for (int z = -390; z <= -178; z++) {
            int x = (int) NorthShore.channel(z);
            for (int level = 0; level <= LakeFootprint.ROOT; level++) {
                int mask = -(1 << level);
                int half = 1 << (LakeFootprint.ROOT - 1);
                int left = ((x + half) & mask) - half;
                int top = ((z + half) & mask) - half;
                assertNotEquals(LakeFootprint.DRY, footprint.coverage(left, top, level));
            }
        }
        for (int x = 18; x <= 70; ++x) {
            int z = (int) Math.floor(NorthShore.tideLine(x));
            assertEquals(LakeFootprint.BANK, footprint.coverage(x, z, 0));
            int offset = 4 * ((z + size / 2) * size + x + size / 2) + 2;
            double bed = Short.toUnsignedInt(charts.getShort(offset)) / 1024. - 32;
            assertEquals(lake.plantingHeight(x, z), bed, .0005);
        }
    }

    @Test
    void basinBankChartMatchesBothTrianglesOfTheRenderedShore() {
        int n = MountainBasin.SAMPLES, size = LakeFootprint.SIZE;
        var charts = java.nio.ByteBuffer.allocate(size * size * 4);
        new LakeFootprint(lake, charts);
        int changed = 0;
        for (int row = 0; row < n - 1; row++) {
            for (int col = 0; col < n - 1; col++) {
                int offset = 4 * ((row + BasinHorizon.BANK) * size + col + BasinHorizon.BANK);
                boolean alternate = charts.get(offset + 2) != 0;
                assertEquals(lake.alternateBankDiagonal(row * n + col), alternate);
                if (!alternate) continue;
                changed++;
                double a = lake.basinSample(col, row), b = lake.basinSample(col + 1, row);
                double c = lake.basinSample(col + 1, row + 1), d = lake.basinSample(col, row + 1);
                if (a > 0 && c > 0) {
                    assertTrue(b <= 0 && d <= 0);
                } else {
                    assertNotEquals(a > 0, c > 0);
                    assertTrue((b > 0) == (d > 0) || Math.abs(b - d) < Math.abs(a - c));
                }
                // Sample either side of NE-SW using the packed GPU heights.
                double middle = (bankHeight(charts, offset + 4) + bankHeight(charts, offset + 4 * size)) * .25;
                for (double t = .25; t < 1; t += .5) {
                    double east = (col + t - n / 2) * MountainBasin.SPACING;
                    double south = (row + t - n / 2) * MountainBasin.SPACING;
                    double x = east * MountainBasin.COS + south * MountainBasin.SIN;
                    double z = south * MountainBasin.COS - east * MountainBasin.SIN;
                    double chart = middle + .5 * bankHeight(charts, t < .5 ? offset : offset + 4 * (size + 1));
                    assertEquals(chart, lake.basinHeight(x, z), .016);
                    assertEquals(chart, lake.plantingHeight(x, z), .017);
                }
            }
        }
        assertTrue(changed > 0);
    }

    @Test
    void narrowBasinChannelStaysOpenAcrossBothSaddles() {
        for (int row = 178; row <= 179; row++) {
            int col = 156 - (row - 178);
            double east = (col + .5 - MountainBasin.SAMPLES / 2) * MountainBasin.SPACING;
            double south = (row + .5 - MountainBasin.SAMPLES / 2) * MountainBasin.SPACING;
            double x = east * MountainBasin.COS + south * MountainBasin.SIN;
            double z = south * MountainBasin.COS - east * MountainBasin.SIN;
            assertTrue(lake.basinHeight(x, z) < -1);
            assertTrue(lake.plantingHeight(x, z) < -1);
        }
    }

    private static double bankHeight(java.nio.ByteBuffer charts, int offset) {
        return Short.toUnsignedInt(charts.getShort(offset)) / 32. - 128;
    }

    @Test
    void swashStaysConnectedToTheLakeOnTheActualSandTriangles() {
        // Cover a full breaker and retreat at 30 Hz. A detached puddle
        // introduces a dry sample after the first wet one on the transect.
        double[] sand = new double[81];
        for (int x = 20; x <= 70; x += 2) {
            double start = NorthShore.tideLine(x) - 4;
            for (int i = 0; i < sand.length; i++) sand[i] = lake.plantingHeight(x, start + .10 * i);
            int previous = -1;
            for (int frame = 0; frame < 180; frame++) {
                int front = -1;
                for (int i = 0; i < sand.length; i++) {
                    double surface = LakeWaves.height(x, start + .10 * i, frame / 30.);
                    if (surface >= sand[i]) {
                        if (front < 0) front = i;
                    } else if (front >= 0) {
                        fail("Detached wash at x=" + x + " frame=" + frame);
                    }
                }
                assertTrue(front > 0, "Both wet and dry sand should be present");
                if (previous >= 0) assertTrue(Math.abs(previous - front) <= 4, "Waterline jumped over 40 cm");
                previous = front;
            }
        }
    }

    @Test
    void bothMenuRoutesLandOnWalkableGround() {
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).nearFar(.18f, 22000).viewport(1280, 800);
        for (var place : ShoreWalk.Destination.values()) {
            int x = place == ShoreWalk.Destination.BEACH ? 30 : 247;
            int z = place == ShoreWalk.Destination.BEACH ? -201 : -227;
            for (int rate : new int[]{15, 120}) {
                var walk = new ShoreWalk(lake, warehouse);
                walk.visit(camera, place);
                assertEquals(x, camera.position().x(), .01);
                assertEquals(z, camera.position().z(), .01);
                assertEquals(lake.plantingHeight(x, z) + 1.65, camera.position().y(), .03);
                for (int i = 0; i < rate; i++) walk.update(camera, 1f / rate, 1, 0, false);
                double travel = Math.hypot(camera.position().x() - x, camera.position().z() - z);
                assertTrue(travel > 1.8, place + " travelled " + travel);
                for (int i = 0; i < rate; i++) walk.update(camera, 1f / rate, -1, 0, false);
                assertEquals(x, camera.position().x(), .18);
                assertEquals(z, camera.position().z(), .18);
            }
        }
    }

    @Test
    void navigableChannelAndGentlyShelvingBeachUseTheRenderedTriangles() {
        for (int z = -390; z <= -178; z++) {
            double x = NorthShore.channel(z);
            assertTrue(lake.paddleSurface(x, z, .7) < -.12, "shallow at " + z);
            for (int dx = -1; dx <= 1; dx++)
                assertTrue(lake.plantingHeight(x + dx, z) < -.18, "blocked at " + z);
        }
        for (int x = 20; x <= 68; x++) {
            double z = NorthShore.tideLine(x);
            double sand = lake.plantingHeight(x, z - 5);
            assertTrue(sand > .24 && sand < 1.05);
            assertTrue(lake.plantingHeight(x, z + 4) < -.1);
            assertEquals(0., lake.meadowSoil(x, z - 5, sand));
        }
        assertEquals(0., lake.meadowSoil(247, -227, lake.plantingHeight(247, -227)));
        assertEquals(1., lake.meadowSoil(74, -235, lake.plantingHeight(74, -235)));
    }

    @Test
    void rockBarsReachBothShallowsAndLeaveTheCurvedPaddleRouteClear() {
        for (int side = -1; side <= 1; side += 2) {
            int breaks = 0;
            for (double z = -375; z <= -182; z += .25) {
                double center = NorthShore.channel(z);
                assertTrue(lake.paddleSurface(center + side, z, .7) < -.12, "shoal in channel at " + z);
                for (double dx = 3; dx <= 14; dx += .5) {
                    double x = center + side * dx;
                    if (lake.plantingHeight(x, z) > -.15) break;
                    if (lake.paddleSurface(x, z, .04) > .07 && lake.blocksPlant(x, z, .04)) {
                        ++breaks;
                        break;
                    }
                }
            }
            assertTrue(breaks > 35, "too few emergent stones on side " + side);
        }
    }

    @Test
    void packedGroundCoverPlaneLeavesBothSetsOfRootsBelowUnevenBanks() {
        float[] pose = new float[6];
        for (int kind : new int[]{BasinFloor.SEDGE, BasinFloor.BRUSH}) {
            for (int side = -1; side <= 1; side += 2) {
                int sites = 0;
                for (float z = -336.2f; z < -197; z += 1.2f) {
                    for (float d = 5.5f; d < 19; d += .85f) {
                        float x = (float) (NorthShore.channel(z) + side * d);
                        float scale = .41f;
                        if (!NorthShore.riverBank(x, z) || !GroundCoverSite.suitable(lake, kind, x, z, scale)) continue;
                        pose[0] = x;
                        pose[2] = z;
                        pose[3] = scale;
                        pose[4] = 1;
                        pose[5] = 0;
                        GroundCoverSite.fit(lake, kind, pose, 0, false);
                        int plane = (int) pose[5];
                        double dx = ((plane & 2047) - 1024) / 512., dz = ((plane >> 11) - 1024) / 512.;
                        assertTrue(lake.buriedOnPoint(x, z, pose[1], dx, dz, GroundCoverSite.roots(kind, scale)));
                        assertTrue(lake.plantingHeight(x, z) - pose[1] < scale * .08);
                        sites++;
                    }
                }
                assertTrue(sites > 40, "no supported cover sites on side " + side);
            }
        }
    }

    @Test
    void unevenWoodedBeachSupportsBrushAndSedgeWithoutPlantingThroughTrunks() {
        float[] pose = new float[6];
        for (int kind : new int[]{BasinFloor.SEDGE, BasinFloor.BRUSH}) {
            int sites = 0;
            for (float x = 9; x < 98; x += .91f) {
                for (int inland = 8; inland < 29; inland++) {
                    float z = (float) (NorthShore.tideLine(x) - inland);
                    float scale = kind == BasinFloor.SEDGE ? .42f : .63f;
                    if (lake.plantingHeight(x, z) < .94 || !GroundCoverSite.suitable(lake, kind, x, z, scale)) continue;
                    pose[0] = x;
                    pose[2] = z;
                    pose[3] = scale;
                    pose[4] = 1;
                    pose[5] = 0;
                    GroundCoverSite.fit(lake, kind, pose, 0, (sites & 1) != 0);
                    int plane = (int) pose[5];
                    double gx = ((plane & 2047) - 1024) / 512., gz = ((plane >> 11) - 1024) / 512.;
                    if (Math.hypot(gx, gz) < .12) continue;
                    double depth = lake.plantingHeight(x, z) - pose[1];
                    assertTrue(depth > 0 && depth < .08 * scale);
                    assertTrue(lake.buriedOnPoint(x, z, pose[1], gx, gz, GroundCoverSite.roots(kind, scale)));
                    assertFalse(lake.nearTrunk(x, z, GroundCoverSite.reach(kind, scale)));
                    sites++;
                }
            }
            assertTrue(sites > 30, "Too few roots fitted to sloping beach soil for cover " + kind);
        }
    }

    @Test
    void upperBeachGrassGrowsInPocketsAboveTheWashAndClearOfTheTrail() {
        var floor = new BasinFloor();
        floor.update(lake, 46, -195);
        int patches = 0;
        for (var tile : floor.tiles) {
            for (int i = 0; i < tile.count; i++) {
                if (tile.kind[i] != BasinFloor.MEADOW) continue;
                int at = 6 * i;
                float x = tile.instances[at], y = tile.instances[at + 1], z = tile.instances[at + 2];
                if (x < 12 || x > 74 || NorthShore.tideLine(x) - z > 20) continue;
                assertEquals(lake.plantingHeight(x, z), y, .001);
                assertTrue(y >= .65 && Math.hypot(x - 31, z + 200) > 3);
                if (y < 1.05) {
                    assertTrue(NorthShore.tideLine(x) - z > 3.5);
                    patches |= 1 << (int) (x / 8);
                }
            }
        }
        assertTrue(Integer.bitCount(patches) >= 3, "Short grass should reach the sheltered strip below the forest");
        assertEquals(0, NorthShore.bankGrass(31, -200, .98, 1));
        assertEquals(0, NorthShore.forestGrass(31, -200, .98, 1));
    }

    @Test
    void streamedGrassFollowsBothRiverBenchesAndAvoidsTheWalkingStart() {
        var floor = new BasinFloor();
        floor.update(lake, 246, -248);
        int west = 0, east = 0;
        for (var tile : floor.tiles) {
            for (int i = 0; i < tile.count; i++) {
                if (tile.kind[i] != BasinFloor.MEADOW) continue;
                int at = 6 * i;
                float x = tile.instances[at], y = tile.instances[at + 1], z = tile.instances[at + 2];
                if (!NorthShore.riverBank(x, z)) continue;
                assertEquals(lake.plantingHeight(x, z), y, .001);
                assertTrue(y > .33 && Math.hypot(x - 246, z + 228) > 3);
                if (x < NorthShore.channel(z)) west++;
                else east++;
            }
        }
        assertTrue(west > 100 && east > 100);
    }

    @Test
    void snowForestIncludesYoungAndMatureFirsRootedOnTheGround() {
        int[] count = new int[2];
        forest.visitPlantedFirs((root, height) -> {
            if (!NorthShore.contains(root.x(), root.z()) || root.x() < 210) return;
            assertEquals(lake.plantingHeight(root.x(), root.z()), root.y(), .003);
            assertTrue(root.y() > .4);
            count[height < 7 ? 0 : 1]++;
        });
        assertTrue(count[0] > 20 && count[1] > 100);
    }

}
