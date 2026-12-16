package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Random;
import org.junit.jupiter.api.Test;

final class StandCanopyTest {
    @Test
    void fallenBranchCrossesCellsAndCastsOneContactAtOverlappingForks() {
        var lake = new LakeTerrain();
        var a = SceneryMesh.p(31.58, 1, -200.5);
        var b = SceneryMesh.p(32.62, 1, -200.5);
        lake.fallenLimb(a, b, .044);
        assertTrue(lake.blocksPlant(31.98, -200.5, .02));
        assertTrue(lake.blocksPlant(32.45, -200.56, .025));
        assertFalse(lake.blocksPlant(32.45, -200.61, .025));
        assertTrue(lake.stoneTouchesGrass(BasinFloor.FIRST_STONE, 32.52, -200.5, .02));
        assertFalse(lake.stoneTouchesGrass(BasinFloor.FIRST_STONE, 32.83, -200.5, .02));

        int size = 576;
        var scan = ByteBuffer.allocate(size * size * 4);
        for (int i = 0; i < size * size; i++) scan.putInt(0xabcdefff);
        var repeated = ByteBuffer.wrap(scan.array().clone());
        assertEquals(-1, lake.shadeRoots(scan, size, size, 0, Long.MAX_VALUE));
        int centre = 4 * (519 * size + 176);
        assertEquals(0xabcdef, scan.getInt(centre) >>> 8);
        assertTrue((scan.get(centre + 3) & 255) < 255);
        assertEquals(0xabcdefff, scan.getInt(centre + 12));
        lake.fallenLimb(a, b, .044);
        assertEquals(-1, lake.shadeRoots(repeated, size, size, 0, Long.MAX_VALUE));
        assertArrayEquals(scan.array(), repeated.array());
    }

    @Test
    void trunkOcclusionResumesInPlaceAndOnlyUsesTheOpaqueScansAlpha() {
        var terrain = new LakeTerrain();
        terrain.trunk(SceneryMesh.p(86.5, 7, -202.5), 20);
        terrain.trunk(SceneryMesh.p(-145.5, 3, -96.5), 20);
        terrain.trunk(SceneryMesh.p(320.5, 8, -301.5), 15);
        terrain.trunk(SceneryMesh.p(-7.5, 3, 3.5), 20);
        terrain.exposedRoot(-5.5, 3.5, .43);
        int size = 576;
        var scan = ByteBuffer.allocate(size * size * 4);
        for (int i = 0; i < size * size; ++i) scan.putInt(0xabcdefff);
        scan.position(36);
        var single = ByteBuffer.wrap(scan.array().clone());
        assertEquals(-1, terrain.shadeRoots(single, size, size, 0, Long.MAX_VALUE));
        int next = terrain.shadeRoots(scan, size, size, 0, Long.MIN_VALUE);
        assertTrue(next > 0);
        while (next > 0) next = terrain.shadeRoots(scan, size, size, next, Long.MIN_VALUE);
        assertEquals(-1, next);
        assertEquals(36, scan.position());
        assertArrayEquals(single.array(), scan.array());

        int centre = 4 * (517 * size + 230);
        // At the very centre the root collar admits 4% of the sky left by the trunk.
        assertEquals(0xabcdef02, scan.getInt(centre));
        assertEquals(0xabcdef02, scan.getInt(4 * (111 * size + 496)));
        assertEquals(0xabcdef5e, scan.getInt(4 * (111 * size + 498)));
        // Packing the two stands must leave all relief channels untouched.
        for (int y = 0; y < 216; y++)
            for (int x = 0; x < 432; x++)
                assertEquals(0xabcdefff, scan.getInt(4 * (y * size + x)));
        int side = scan.get(centre + 7) & 255;
        assertTrue(side > 61 && side < 255);
        assertEquals(0xabcdefff, scan.getInt(centre + 8));
        assertEquals(0xabcdefff, scan.getInt(4 * (335 * size + 574)));
        assertEquals(0xabcdefff, scan.getInt(4 * (335 * size)));
    }

    @Test
    void groundContactsFollowTheActualWindfallOutlineAndThePlantedRoots() throws IOException {
        var lake = new LakeTerrain();
        ShoreAssets.stones(new ForestStands(lake));
        var log = ForestStands.Cover.SNAG;
        lake.obstacle(log, SceneryMesh.p(40.25, 1, -200.25), 1, 1, 0);
        lake.obstacle(log, SceneryMesh.p(52.25, 1, -200.25), 1, 0, 1);
        lake.reserveGrass(64.25, -200.25, .90);
        int size = 1152;
        var scan = ByteBuffer.allocate(size * size * 4);
        for (int i = 0; i < size * size; ++i) scan.putInt(0x876543ff);
        int bucket = 0;
        while (bucket >= 0) bucket = lake.shadeRoots(scan, size, size, bucket, Long.MIN_VALUE);

        // Centres at half-metre texel centres. The second log has a quarter turn.
        int x = 368, z = 1039;
        int length = 0, width = 0;
        for (int j = -6; j <= 6; ++j) {
            for (int i = -6; i <= 6; ++i) {
                int straight = scan.getInt(4 * ((z + j) * size + x + i));
                int turned = scan.getInt(4 * ((z + i) * size + x + 24 - j));
                assertEquals(straight, turned);
                assertEquals(0x876543, straight >>> 8);
                int shade = 255 - (straight & 255);
                length += i * i * shade;
                width += j * j * shade;
            }
        }
        assertTrue(length > 3 * width && width > 0);
        int plant = 4 * (z * size + x + 48);
        assertTrue((scan.get(plant + 3) & 255) < (scan.get(plant + 7) & 255));
        assertEquals(0x876543ff, scan.getInt(plant + 8));
    }

    @Test
    void fineBeachChartTracksLooseStonesAlongTheNorthSouthAxis() throws IOException {
        var lake = new LakeTerrain();
        ShoreAssets.stones(new ForestStands(lake));
        var stone = ForestStands.Cover.STONE_1;
        lake.obstacle(stone, SceneryMesh.p(4.0625, .13, 9.5625), .18f, 1, 0);
        lake.obstacle(stone, SceneryMesh.p(4.0625, .13, 16.5625), .55f, 1, 0);
        int size = 1152;
        var scan = ByteBuffer.allocate(size * size * 4);
        for (int i = 0; i < size * size; ++i) scan.putInt(0xabcdefff);
        assertEquals(-1, lake.shadeRoots(scan, size, size, 0, Long.MAX_VALUE));

        // 8 texels per metre here. Z runs along a row, and X down a column.
        int centre = 4 * (528 * size + 652);
        assertEquals(0xabcdef, scan.getInt(centre) >>> 8);
        assertTrue((scan.get(centre + 3) & 255) < 96);
        assertEquals(0xabcdefff, scan.getInt(centre + 4 * 5));
        assertEquals(0xabcdefff, scan.getInt(centre + 4 * 56));
        assertEquals(0xabcdefff, scan.getInt(centre - 4 * 5 * size));
    }

    @Test
    void aRockBlocksOnlyTheSkyAboveTheBank() throws IOException {
        var lake = new LakeTerrain();
        ShoreAssets.stones(new ForestStands(lake));
        var bank = new SceneryMesh();
        bank.quad(SceneryMesh.p(-3, 2, -3), SceneryMesh.p(-3, 2, 3),
                SceneryMesh.p(16, 2, 3), SceneryMesh.p(16, 2, -3), SceneryMesh.EARTH, SceneryMesh.WHITE, 1, 1);
        bank.survey(lake, 0, true);
        var rock = ForestStands.Cover.STONE_1;
        lake.obstacle(rock, SceneryMesh.p(.25, 2, .25), 1, 1, 0);
        lake.obstacle(rock, SceneryMesh.p(6.25, 1.80, .25), 1, 1, 0);
        lake.obstacle(rock, SceneryMesh.p(12.25, .1, .25), 1, 1, 0);
        int size = 1152;
        var scan = ByteBuffer.allocate(size * size * 4);
        for (int i = 0; i < size * size; ++i) scan.putInt(-1);
        assertEquals(-1, lake.shadeRoots(scan, size, size, 0, Long.MAX_VALUE));
        int centre = 4 * (216 * size + 1008) + 3;
        int exposed = scan.get(centre) & 255;
        int partial = scan.get(centre + 4 * 12) & 255;
        int buried = scan.get(centre + 4 * 24) & 255;
        assertTrue(exposed < 80 && exposed < partial && partial < buried);
        assertEquals(255, buried);
    }

    @Test
    void onlyPlantedCrownsReduceSkyVisibilityAtTheirWorldCoordinates() {
        var forest = new ForestStands();
        var root = SceneryMesh.p(86, 7, -202);
        var random = new Random(42);
        forest.plant(root, 16, random);
        int trunk = texel(86, -202);
        var single = forest.inletCanopy().pixels();
        int below = single.get(trunk) & 255;
        int beside = single.get(texel(94, -202)) & 255;
        assertTrue(below < beside && beside < 255);
        assertEquals(255, single.get(texel(102, -202)) & 255);
        assertEquals(255, single.get(texel(86, 202)) & 255);
        assertEquals(7, (single.get(trunk + 1) & 255) * 128. / 255 - 16, .26);
        assertEquals(16, (single.get(trunk + 2) & 255) * 48. / 255, .10);

        forest.matureTrunk(SceneryMesh.p(90, 7, -202), 20);
        forest.place(ForestStands.Cover.SEDGE, SceneryMesh.p(86, 7, 202), 1, random);
        var grove = forest.inletCanopy().pixels();
        assertTrue((grove.get(trunk) & 255) < below);
        assertEquals(255, grove.get(texel(86, 202)) & 255);
    }

    private static int texel(int x, int z) {
        int col = Math.floorDiv(x, StandCanopy.METRES) + StandCanopy.SIDE / 2;
        int row = Math.floorDiv(z, StandCanopy.METRES) + StandCanopy.SIDE / 2;
        return 4 * (row * StandCanopy.SIDE + col);
    }

}
