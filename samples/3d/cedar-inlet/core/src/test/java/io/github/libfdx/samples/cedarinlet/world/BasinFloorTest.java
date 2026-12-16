package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class BasinFloorTest {
    @Test
    void aTileReportsBothFootprintsOnlyAfterAllRowsAreReady() {
        var lake = new LakeTerrain();
        var reported = new ArrayList<Integer>();
        var floor = new BasinFloor(tile -> reported.add(tile.x));
        for (int i = 0; i < 9; i++) assertFalse(floor.stream(lake, 1, 1, 0));
        assertTrue(reported.isEmpty());
        floor.update(lake, 1, 1);
        assertEquals(2 * floor.tiles.length, reported.size());
        assertEquals(Integer.MIN_VALUE, reported.get(0));
        assertEquals(0, reported.get(1));
        reported.clear();
        floor.update(lake, 1, 1);
        assertTrue(reported.isEmpty());
        // One column wraps. The previous contents must still be available to light selection.
        floor.update(lake, BasinFloor.METRES + 1, 1);
        assertEquals(2 * BasinFloor.SIDE, reported.size());
        for (int i = 0; i < reported.size(); i += 2) {
            assertEquals(-BasinFloor.SIDE / 2, reported.get(i));
            assertEquals(BasinFloor.SIDE / 2 + 1, reported.get(i + 1));
        }
    }

    @Test
    void floorLightingFollowsTheRetainedSunAndSkyIndependently() {
        var lighting = new ForestStands.FloorSurveys();
        var sun = new ForestStands.LocalProjection();
        sun.update(.8f, .6f, 0, 0);
        lighting.captured(ForestStands.LOCAL_SHADOW_RANGE, 0, 0);
        lighting.captured(ForestStands.OVERHEAD_RANGE, 180, 0);
        lighting.captured(48, -21, 16); // The freight light has its own origin.
        var tile = new BasinFloor.Tile(1);
        tile.count = 1;
        tile.instances[3] = 1;
        lighting.include(tile, true, sun);
        assertEquals(ForestStands.FloorUpdate.NONE, lighting.publish(false, false));
        assertEquals(ForestStands.FloorUpdate.SUN, lighting.publish(false, true));

        lighting.include(tile, true, sun);
        lighting.captured(ForestStands.LOCAL_SHADOW_RANGE, 0, 0);
        assertEquals(ForestStands.FloorUpdate.NONE, lighting.publish(false, true));

        tile.instances[0] = 180;
        lighting.include(tile, true, sun);
        assertEquals(ForestStands.FloorUpdate.SKY, lighting.publish(false, true));
        lighting.include(tile, false, sun);
        assertEquals(ForestStands.FloorUpdate.NONE, lighting.publish(false, true));
        tile.island[0] = true;
        lighting.include(tile, false, sun);
        tile.instances[0] = 0;
        lighting.include(tile, true, sun);
        assertEquals(ForestStands.FloorUpdate.BOTH, lighting.publish(false, true));
        assertEquals(ForestStands.FloorUpdate.NONE, lighting.publish(false, true));
        assertEquals(ForestStands.FloorUpdate.BOTH, lighting.publish(true, false));
    }

    @Test
    void streamedTilesMatchACompleteSurveyAfterTravelInterruptsAJob() {
        var lake = new LakeTerrain();
        var shore = new SceneryMesh();
        new AlpineShore(shore, null).groundSurface();
        shore.survey(lake, 0, true);
        var streamed = new BasinFloor();
        for (int i = 0; i < 12; i++) assertFalse(streamed.stream(lake, 32, 64, 0));
        for (var tile : streamed.tiles) assertEquals(0, tile.count);
        // Cross the ring while a grass row is unfinished, then revisit the landing.
        for (int i = 0; i < 37; i++) streamed.stream(lake, -3800, 1400, 0);
        var full = new BasinFloor();
        full.update(lake, -24, 12);
        int steps = 0;
        do {
            streamed.stream(lake, -24, 12, 0);
            assertTrue(++steps < 3000);
        } while (!streamed.settled());
        for (int i = 0; i < full.tiles.length; i++) {
            var a = full.tiles[i];
            var b = streamed.tiles[i];
            assertEquals(a.x, b.x);
            assertEquals(a.z, b.z);
            assertEquals(a.count, b.count);
            assertArrayEquals(Arrays.copyOf(a.kind, a.count), Arrays.copyOf(b.kind, b.count));
            assertArrayEquals(Arrays.copyOf(a.instances, a.count * 6), Arrays.copyOf(b.instances, b.count * 6));
        }
    }

    @Test
    void nearFloorCullingIncludesALedgeBesideTheCamera() {
        var lake = new LakeTerrain();
        var ground = new SceneryMesh();
        ground.quad(SceneryMesh.p(29, 160, -5), SceneryMesh.p(29, 160, 5),
                SceneryMesh.p(36, 160, 5), SceneryMesh.p(36, 160, -5),
                SceneryMesh.FOREST_SOIL, SceneryMesh.WHITE, 1, 1);
        ground.survey(lake, 0, false);
        assertTrue(lake.nearbyFloor(0, 177, 0));
        assertFalse(lake.nearbyFloor(0, 240, 0));
        assertFalse(lake.nearbyFloor(-100, 177, 0));
    }

    @Test
    void grassTileBoundsIncludeDryCornersAndKeepTheFallbackDuringSurvey() {
        var lake = new LakeTerrain();
        assertTrue(lake.canGrowGrass(8, 8, 8));
        var bed = new SceneryMesh();
        bed.quad(SceneryMesh.p(0, -3, 0), SceneryMesh.p(0, -3, 60),
                SceneryMesh.p(60, -3, 60), SceneryMesh.p(60, -3, 0),
                MountainBasin.MATERIAL, SceneryMesh.WHITE, 1, 1);
        bed.survey(lake, 0, false);
        assertTrue(lake.canGrowGrass(8, 8, 8));
        bed.quad(SceneryMesh.p(48, 1, 0), SceneryMesh.p(48, 1, 16),
                SceneryMesh.p(60, 1, 16), SceneryMesh.p(60, 1, 0),
                SceneryMesh.FOREST_SOIL, SceneryMesh.WHITE, 1, 1);
        bed.survey(lake, 0, false);
        assertFalse(lake.canGrowGrass(8, 8, 8));
        assertTrue(lake.canGrowGrass(56, 8, 8));

        var island = new SceneryMesh();
        island.quad(SceneryMesh.p(15, .2, 15), SceneryMesh.p(15, .2, 19),
                SceneryMesh.p(19, .2, 19), SceneryMesh.p(19, .2, 15),
                SceneryMesh.EARTH, SceneryMesh.WHITE, 1, 1);
        island.survey(lake, 0, true);
        assertTrue(lake.canGrowGrass(8, 8, 8));
        assertFalse(lake.canGrowGrass(8, 40, 8));
    }

    @Test
    void rollingMeadowsReachTheRearIslandAndRootOnTheVisibleSoil() {
        var lake = new LakeTerrain();
        var shore = new SceneryMesh();
        new AlpineShore(shore, null).groundSurface();
        shore.survey(lake, 0, true);
        lake.trunk(SceneryMesh.p(-24, 2, 12), 18);
        var floor = new BasinFloor();
        floor.update(lake, -24, 12);
        // Sample the grass behind the back door and keep the whole slab free of shoots.
        for (int[] site : new int[][] {{-24, 12}, {-30, -23}, {-18, 52}}) {
            int crowns = 0;
            for (var tile : floor.tiles) for (int i = 0; i < tile.count; i++) {
                int at = 6 * i;
                float[] pose = tile.instances;
                double x = pose[at], z = pose[at + 2];
                if (tile.kind[i] == BasinFloor.MEADOW) assertFalse(Warehouse.onSlab(x, z));
                if (tile.kind[i] != BasinFloor.MEADOW || Math.hypot(x - site[0], z - site[1]) > 8) continue;
                assertTrue(tile.island[i]);
                assertEquals(lake.plantingHeight(x, z), pose[at + 1], .00001);
                assertFalse(lake.nearTrunk(x, z, GroundCoverSite.reach(BasinFloor.MEADOW, pose[at + 3])));
                crowns++;
            }
            assertTrue(crowns >= 45, "Suitable rear ground needs rooted crowns at " + Arrays.toString(site));
        }
    }

    @Test
    void lowGrassFitsTheSameSoilBeforeAndAfterTheFloorWindowMoves() {
        var lake = new LakeTerrain();
        var terrain = new SceneryMesh();
        new AlpineShore(terrain, null).groundSurface();
        terrain.survey(lake, 0, true);
        lake.trunk(SceneryMesh.p(-24, 2, 12), 18);
        var floor = new BasinFloor();
        floor.plantTussocks(lake, OpeningBudget.UNLIMITED);
        var before = lake.tussocks.toArray(BasinFloor.Tussocks[]::new);
        assertTrue(before.length > 1);
        floor.update(lake, -1300, 2600);
        floor.plantTussocks(lake, OpeningBudget.UNLIMITED);
        assertEquals(before.length, lake.tussocks.size());
        for (int i = 0; i < before.length; i++) {
            var tile = lake.tussocks.get(i);
            assertTrue(tile.island());
            float[] roots = tile.roots();
            assertArrayEquals(before[i].roots(), roots);
            for (int at = 0; at < roots.length; at += 6) {
                float x = roots[at], y = roots[at + 1], z = roots[at + 2], scale = roots[at + 3];
                assertTrue(tile.near(x, z, 0));
                assertEquals(lake.plantingHeight(x, z), y, .00001);
                assertTrue(roots[at + 4] < 0);
                double radius = .236 * scale + .04;
                assertFalse(lake.nearTrunk(x, z, radius));
                assertFalse(Landing.reserved(x, z, radius));
                int plane = (int) roots[at + 5];
                double gx = (plane % 2048 - 1024) / 512., gz = (plane / 2048 - 1024) / 512.;
                assertTrue(lake.buriedOnIsland(x, z, y - .0125 * scale, gx, gz, .079 * scale));
            }
        }
    }

    @Test
    void lowGrassModelRespectsThePlantedFootAndCrownAtFullGust() {
        for (String name : new String[]{"bunchgrass", "panicle"}) {
            var mesh = new SceneryMesh();
            MODELS.append(mesh, name);
            float[] v = mesh.copyVertices();
            boolean flower = name.equals("panicle");
            for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
                assertEquals(GrassBlades.MATERIAL, v[i + 8]);
                assertEquals(flower, v[i + 6] > .5);
                if (flower) {
                    // The coverage filter needs a horizontal unit cross section.
                    assertEquals(0, v[i + 4], .0001);
                    assertEquals(1, Math.hypot(v[i + 3], v[i + 5]), .0001);
                }
                double h = v[i + 1], radius = Math.hypot(v[i], v[i + 2]);
                assertTrue(radius * (flower ? 1.12 : 1.) <= .236);
                double wind = .24 * h * h;
                if (h < 0) {
                    assertTrue(h <= -.011 && radius + wind * 1.18 <= .079);
                } else {
                    // Flowers shorten about their roots. Leaves keep their span
                    // even on the shortest blade and the most exposed slope.
                    double stem = flower ? 1 : .875 * .85;
                    assertTrue(h * stem >= .105 * (radius + wind * stem));
                }
            }
        }
    }

    @Test
    void gatheredLeavesRemainAboveThePlacementEnvelopeAtBothDetailsAndWindExtremes() {
        for (boolean distant : new boolean[] {false, true}) {
            var mesh = new SceneryMesh();
            MODELS.append(mesh, "meadow", distant ? 1 : 0);
            float[] vertices = mesh.copyVertices();
            for (int at = 0; at < vertices.length; at += SceneryMesh.FLOATS) {
                double scale = .10, wind = .028 * (1 - vertices[at + 7]);
                double radius = Math.hypot(vertices[at], vertices[at + 2]) * scale + wind;
                assertTrue(vertices[at + 1] * scale >= .105 * radius - 1e-7);
                if (vertices[at + 7] == 1) assertEquals(0, radius, 1e-7);
                assertTrue(radius <= GroundCoverSite.reach(BasinFloor.MEADOW, scale));
            }
        }
    }

    @Test
    void submergedSurveyStillRequestsTheFullWaterlineFootprintCheck() {
        var mesh = new SceneryMesh();
        var up = SceneryMesh.p(0, 1, 0);
        for (var vertex : new SceneryMesh.Point[]{SceneryMesh.p(0, -2, 0), SceneryMesh.p(1, -2, 0), SceneryMesh.p(0, -2, 1),
                SceneryMesh.p(4, 1, 4), SceneryMesh.p(5, 1, 4), SceneryMesh.p(4, 1, 5)})
            mesh.vertex(vertex, up, 0, 0, SceneryMesh.EARTH, SceneryMesh.WHITE);
        var soil = SoilSurface.from(mesh.copyVertices(), 0, mesh.count(), SceneryMesh.EARTH, .25);
        assertEquals(-2, soil.height(.25, .25));
        assertTrue(soil.reaches(.25, .25, .1, 0));
        assertTrue(soil.reaches(2, 2, .1, -.1));
        assertFalse(soil.reaches(.25, .25, .1, .1));
        assertFalse(soil.reaches(7, 7, .1, 0));
    }

    @Test
    void soilChecksCatchASharpRiseBetweenGroundSampleRays() {
        var mesh = new SceneryMesh();
        var top = SceneryMesh.p(0, 1, 0);
        for (var vertex : new SceneryMesh.Point[]{SceneryMesh.p(-2, 1, -2), SceneryMesh.p(2, 1, -2), SceneryMesh.p(0, 1, 3),
                SceneryMesh.p(.18, 1, .09), SceneryMesh.p(.22, 1.2, .12), SceneryMesh.p(.24, 1, .10)})
            mesh.vertex(vertex, top, 0, 0, SceneryMesh.EARTH, SceneryMesh.WHITE);
        var soil = SoilSurface.from(mesh.copyVertices(), 0, mesh.count(), SceneryMesh.EARTH, .20);
        assertFalse(soil.clearsCrown(0, 0, 1, 0, 0, .5, .105));
        assertTrue(soil.clearsCrown(-.75, -.5, 1, 0, 0, .5, .105));
    }

    @Test
    void slopingCrownsKeepClearOfRocksAcrossFloorTileEdges() throws IOException {
        var terrain = new LakeTerrain();
        var forest = new ForestStands(terrain);
        ShoreAssets.stones(forest);
        int n = MountainBasin.SAMPLES;
        for (int i = 0; i < n * n; i++) terrain.surveyPoint(i, 320 + 8f * (i % n - n / 2));
        byte[] green = new byte[MountainBasin.COVER_SIDE * MountainBasin.COVER_SIDE];
        Arrays.fill(green, (byte) 255);
        terrain.basinSurface(null, green);
        BasinFloor floor = new BasinFloor();
        floor.update(terrain, -3730, 1400);
        int sedges = 0, fernGroups = 0, neighbouringStones = 0;
        double[][] fernRoots = {{.56, .31}, {-.39, .43}}, sedgeRoots = {{.46, -.26}};
        for (var tile : floor.tiles) {
            for (int i = 0; i < tile.count; i++) {
                int kind = tile.kind[i];
                if (kind != BasinFloor.SEDGE && kind != BasinFloor.BRUSH) continue;
                int a = 6 * i;
                float[] p = tile.instances;
                double radius = GroundCoverSite.reach(kind, p[a + 3]);
                assertTrue(p[a + 4] > 4);
                int slope = (int) p[a + 5];
                double dx = ((slope % 2048) - 1024) / 512., dz = ((slope / 2048) - 1024) / 512.;
                double yaw = p[a + 4] - 8, cs = Math.cos(yaw), sn = Math.sin(yaw);
                for (double[] crown : kind == BasinFloor.BRUSH ? fernRoots : sedgeRoots) {
                    double px = p[a + 3] * (cs * crown[0] - sn * crown[1]);
                    double pz = p[a + 3] * (sn * crown[0] + cs * crown[1]);
                    assertEquals(terrain.floorHeight(p[a] + px, p[a + 2] + pz), p[a + 1] + dx * px + dz * pz, .002);
                }
                if (kind == BasinFloor.BRUSH) fernGroups++;
                else sedges++;
                for (var neighbour : floor.tiles) {
                    if (Math.abs(tile.x - neighbour.x) > 1 || Math.abs(tile.z - neighbour.z) > 1) continue;
                    for (int j = 0; j < neighbour.count; j++) {
                        if (neighbour.kind[j] < BasinFloor.FIRST_STONE) continue;
                        if (Math.hypot(neighbour.instances[6 * j] - p[a], neighbour.instances[6 * j + 2] - p[a + 2]) > radius + 2) continue;
                        assertFalse(terrain.touchesFloorStone(neighbour.kind[j], neighbour.instances, 6 * j, p[a], p[a + 2], radius));
                        if (neighbour != tile) neighbouringStones++;
                    }
                }
            }
        }
        assertTrue(sedges > 100 && fernGroups > 0 && neighbouringStones > 0);
    }

    @Test
    void remoteFloorIsGroundedAndRevisitsRestoreTheSameInstances() {
        LakeTerrain terrain = new LakeTerrain();
        int n = MountainBasin.SAMPLES;
        for (int i = 0; i < n*n; i++) terrain.surveyPoint(i, 250 + .2f * (i % n));
        byte[] canopy = new byte[MountainBasin.COVER_SIDE * MountainBasin.COVER_SIDE];
        Arrays.fill(canopy, (byte) 255);
        terrain.basinSurface(null, canopy);
        BasinFloor floor = new BasinFloor();
        floor.update(terrain, -3730, 1400);
        int plants = 0, stones = 0;
        for (var tile : floor.tiles) {
            for (int j = 0; j < tile.count; j++) {
                var t = tile.instances;
                int at = j * 6;
                double ground = terrain.floorHeight(t[at], t[at + 2]);
                assertEquals(ground, t[at + 1], .001);
                if (tile.kind[j] >= BasinFloor.FIRST_STONE) {
                    int packed = (int) t[at + 5];
                    double gx = ((packed & 2047) - 1024) / 512., gz = ((packed >> 11) - 1024) / 512.;
                    double r = terrain.floorStoneRadius() * t[at + 3];
                    for (int k = 0; k < 8; k++) {
                        double dx = r * Math.cos(k * Math.PI / 4), dz = r * Math.sin(k * Math.PI / 4);
                        assertTrue(t[at + 1] + gx * dx + gz * dz >= terrain.floorHeight(t[at] + dx, t[at+2] + dz) - .0001);
                    }
                    stones++;
                }
                else plants++;
            }
        }
        assertTrue(plants > 0 && stones > 0);
        var first = floor.tiles[0];
        var poses = Arrays.copyOf(first.instances, first.count * 6);
        var types = Arrays.copyOf(first.kind, first.count);
        floor.update(terrain, 15000, 0);
        for (var tile : floor.tiles) assertEquals(0, tile.count);
        floor.update(terrain, -3730, 1400);
        assertSame(first, floor.tiles[0]);
        assertArrayEquals(poses, Arrays.copyOf(first.instances, first.count * 6));
        assertArrayEquals(types, Arrays.copyOf(first.kind, first.count));
    }

    @Test
    void waterStaysClearAndAlpineScreeContainsOnlyRock() {
        LakeTerrain terrain = new LakeTerrain();
        byte[] canopy = new byte[MountainBasin.COVER_SIDE * MountainBasin.COVER_SIDE];
        terrain.basinSurface(null, canopy);
        int n = MountainBasin.SAMPLES;
        for (int i = 0; i < n * n; i++) terrain.surveyPoint(i, i % n < n / 2 ? -8 : 980);
        BasinFloor floor = new BasinFloor();
        floor.update(terrain, (float)(-5000 * MountainBasin.COS), (float)(5000 * MountainBasin.SIN));
        for (var tile : floor.tiles) assertEquals(0, tile.count);
        floor.update(terrain, (float)(5000 * MountainBasin.COS), (float)(-5000 * MountainBasin.SIN));
        int count = 0;
        for (var tile : floor.tiles) {
            count += tile.count;
            for (int j = 0; j < tile.count; j++) assertTrue(tile.kind[j] >= BasinFloor.FIRST_STONE);
        }
        assertTrue(count > 0);
    }

    @Test
    void gentleUplandBenchesUseTheSurveyToDistinguishMeadowFromBareRock() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, 540);
        byte[] cover = new byte[MountainBasin.COVER_SIDE * MountainBasin.COVER_SIDE];
        lake.basinSurface(null, cover);
        var floor = new BasinFloor();
        floor.update(lake, 2500, -1050);
        for (var tile : floor.tiles) for (int i = 0; i < tile.count; i++) assertTrue(tile.kind[i] >= BasinFloor.FIRST_STONE);
        Arrays.fill(cover, (byte) 255);
        floor.update(lake, -2500, 1050);
        int plants = 0;
        for (var tile : floor.tiles) for (int i = 0; i < tile.count; i++) if (tile.kind[i] == BasinFloor.MEADOW) plants++;
        assertTrue(plants > 100);
    }

    @Test
    void coverUsesTheRefinedTriangleInsteadOfTheCoarseElevation() {
        int cells = MountainBasin.SAMPLES - 1, col = 190, row = 179;
        byte[] data = new byte[cells * cells + 18];
        data[row * cells + col] = 1;
        ByteBuffer triangle = ByteBuffer.wrap(data);
        triangle.position(cells * cells);
        triangle.putShort((short)(col*8)).putShort((short)(row*8)).putShort((short)102);
        triangle.putShort((short)(col*8+8)).putShort((short)(row*8)).putShort((short)182);
        triangle.putShort((short)(col*8+8)).putShort((short)(row*8+8)).putShort((short)222);
        LakeTerrain terrain = new LakeTerrain();
        terrain.basinSurface(new BasinRidges(data, .5), new byte[0]);
        double east = (col + .75 - cells*.5) * MountainBasin.SPACING;
        double south = (row + .25 - cells*.5) * MountainBasin.SPACING;
        double x = east * MountainBasin.COS + south * MountainBasin.SIN;
        double z = -east * MountainBasin.SIN + south * MountainBasin.COS;
        assertEquals(0, terrain.basinHeight(x, z));
        assertEquals(170, terrain.floorHeight(x, z), .001);
    }

}
