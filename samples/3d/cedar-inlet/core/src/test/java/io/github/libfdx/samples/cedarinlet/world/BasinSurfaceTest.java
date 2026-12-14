package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BasinSurfaceTest {
    @Test
    void shippedBasinIsWatertightAndMatchesGroundSampling() throws IOException {
        var mesh = new SceneryMesh();
        var terrain = new LakeTerrain();
        var forest = new ForestStands(terrain);
        MountainBasin.build(mesh, asset("terrain/elevation.bin"), asset("terrain/basin-ridges.bin"), asset("terrain/basin-cover.bin"),
                forest, ShoreAssets.stones(forest), terrain);

        int island = mesh.count();
        new AlpineShore(mesh, null).groundSurface();
        mesh.survey(terrain, island, true);
        float[] vertices = mesh.copyVertices();
        assertSharedGroundVertices(vertices, MountainBasin.MATERIAL);
        assertSharedGroundVertices(vertices, SceneryMesh.FOREST_SOIL);
        Set<Edge> open = new HashSet<>();
        int triangles = 0;
        double area = 0;
        int stride = SceneryMesh.FLOATS;
        for (int i = 0; i < vertices.length; i += 3 * stride) {
            int material = (int) vertices[i + 8];
            if (material != MountainBasin.MATERIAL && material != SceneryMesh.FOREST_SOIL && material != SceneryMesh.EARTH) continue;
            triangles++;
            Vertex a = Vertex.at(vertices, i);
            Vertex b = Vertex.at(vertices, i + stride);
            Vertex c = Vertex.at(vertices, i + 2 * stride);
            double x = (a.x + (double) b.x + c.x) / 3;
            double z = (a.z + (double) b.z + c.z) / 3;
            double twice = (b.z - (double) a.z) * (c.x - (double) a.x) - (b.x - (double) a.x) * (c.z - (double) a.z);
            assertTrue(twice > 0, () -> "Folded ground " + a + " " + b + " " + c);
            area += twice * .5;
            assertEquals((a.y + (double) b.y + c.y) / 3, terrain.floorHeight(x, z), .01,
                    () -> "Soil height at " + x + ", " + z);
            match(open, a, b);
            match(open, b, c);
            match(open, c, a);
        }
        checkDive(terrain);
        assertEquals(0, LakeWaves.immersion(9200, -1, 9300, 0, terrain, null));
        assertEquals(0, LakeWaves.immersion(-38, -.4, 19, 0, terrain, null));
        assertEquals(0, LakeWaves.immersion(46, -16, 30, 0, terrain, null));
        assertEquals(1, LakeWaves.immersion(46, -10, 30, 0, terrain, null));
        // With a consistent winding there is exactly one sheet over the survey.
        assertEquals(Math.pow(MountainBasin.SPACING * (MountainBasin.SAMPLES - 1), 2), area, 10.);
        assertTrue(triangles >= 2 * (MountainBasin.SAMPLES - 1) * (MountainBasin.SAMPLES - 1));
        assertTrue(open.isEmpty(), () -> open.size() + " unmatched interior edges, including " + open.iterator().next());
    }

    @Test
    void islandRingsCornersAndLandingShareTheirShadingAcrossTriangleEdges() {
        var mesh = new SceneryMesh();
        new AlpineShore(mesh, null).groundSurface();
        assertSharedGroundVertices(mesh.copyVertices(), SceneryMesh.EARTH);
    }

    @Test
    void visibleOuterBankTracksTheAuthoredProfileBetweenItsVertices() {
        var mesh = new SceneryMesh();
        new AlpineShore(mesh, null).groundSurface();
        var lake = new LakeTerrain();
        mesh.survey(lake, 0, true);
        int sampled = 0, withinTolerance = 0;
        for (double z = -74.875; z < 72; z += .5) {
            for (double x = -89.875; x < 70; x += .5) {
                double ring = AlpineShore.rimDistance(x, z);
                if (ring <= 0 || ring > 8) continue;
                double authored = AlpineShore.rimHeight(x, z, ring);
                if (authored < .10) continue;
                sampled++;
                if (Math.abs(lake.plantingHeight(x, z) - authored) < .15) withinTolerance++;
            }
        }
        assertTrue(sampled > 5000);
        assertTrue(withinTolerance >= .95 * sampled, "Dry shoreline deviates from its height profile");
    }

    @Test
    void warehouseSlabAndServiceWingStandOnDrySoil() {
        var mesh = new SceneryMesh();
        var lake = new LakeTerrain();
        new AlpineShore(mesh, null).groundSurface();
        mesh.survey(lake, 0, true);
        for (double z = Warehouse.FRONT; z <= Warehouse.BACK + .1; z += .1) {
            for (double x = -42; x <= -4; x += .1) {
                if (!Warehouse.onSlab(x, z)) continue;
                double ground = lake.plantingHeight(x, z);
                assertTrue(ground > Warehouse.FLOOR - .15 && ground < Warehouse.FLOOR);
            }
        }
        // Check across the changing row widths as well as the flat pad.
        for (double z = 1.127; z < 46; z += .43) {
            for (double x = -37.867; x < -12; x += .59) {
                if (AlpineShore.rimDistance(x, z) > 0) continue;
                assertEquals(lake.plantingHeight(x, z), AlpineShore.surfaceHeight(x, z), .001);
            }
        }
        assertTrue(lake.plantingHeight(-46, 19) > 1.);
        assertTrue(lake.plantingHeight(-35, 48) > 1.);
    }

    private static void checkDive(LakeTerrain lake) {
        double x = 13, z = 12;
        boolean wet = false, dry = false;
        for (double t = 0; t < 10; t += .1) {
            double level = LakeWaves.height(x, z, t, lake);
            assertEquals(1, LakeWaves.immersion(x, level - .18, z, t, lake, null));
            assertEquals(.5, LakeWaves.immersion(x, level, z, t, lake, null), 1e-5);
            assertEquals(0, LakeWaves.immersion(x, level + .18, z, t, lake, null));
            float atSeaLevel = LakeWaves.immersion(x, 0, z, t, lake, null);
            wet |= atSeaLevel > .7f;
            dry |= atSeaLevel < .3f;
        }
        assertTrue(wet && dry);
    }

    private static void assertSharedGroundVertices(float[] data, int material) {
        var first = new HashMap<SceneryMesh.Point, Integer>();
        int shared = 0;
        for (int i = 0; i < data.length; i += SceneryMesh.FLOATS) {
            if (data[i + 8] != material) continue;
            var point = SceneryMesh.p(data[i], data[i + 1], data[i + 2]);
            Integer other = first.putIfAbsent(point, i);
            if (other == null) {
                double nx = data[i + 3], ny = data[i + 4], nz = data[i + 5];
                assertTrue(ny > 0 && Math.abs(nx * nx + ny * ny + nz * nz - 1) < .00001,
                        () -> "Invalid ground normal at " + point);
            } else {
                shared++;
                for (int attribute = 3; attribute < SceneryMesh.FLOATS; attribute++)
                    assertEquals(data[other + attribute], data[i + attribute], .00001,
                            () -> "Discontinuous ground shading at " + point);
            }
        }
        assertTrue(shared > 1000);
    }

    private static void match(Set<Edge> open, Vertex a, Vertex b) {
        if (a.u == b.u && (a.u == 0 || a.u == 1) || a.v == b.v && (a.v == 0 || a.v == 1)) return;
        // The two sides can use different textures. Match exact positions across material boundaries.
        var p = SceneryMesh.p(a.x, a.y, a.z);
        var q = SceneryMesh.p(b.x, b.y, b.z);
        if (!open.remove(new Edge(q, p))) assertTrue(open.add(new Edge(p, q)), "Repeated triangle edge");
    }

    @Test
    void shippedTalusFollowsTheSurveyAndKeepsMeadowPatchesClear() throws IOException {
        var mesh = new SceneryMesh();
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake);
        MountainBasin.build(mesh, asset("terrain/elevation.bin"), asset("terrain/basin-ridges.bin"), asset("terrain/basin-cover.bin"),
                forest, ShoreAssets.stones(forest), lake);
        forest.prepareTalus(asset("terrain/basin-talus.bin"));
        var meadow = lake.grassStands(asset("terrain/meadow-grass.bin"));
        boolean[] shapes = new boolean[BasinTalus.SHAPES];
        int quadrants = 0, sampled = 0;
        double[] plane = new double[3];
        for (int b = 0; b < lake.talus.blocks.size(); b += 31) {
            var block = lake.talus.blocks.get(b);
            for (int shape = 0; shape < shapes.length; shape++) {
                var poses = block.poses[shape];
                if (poses == null) continue;
                shapes[shape] = true;
                for (int i = 0; i < poses.length; i += 6) {
                    double x = poses[i], y = poses[i+1], z = poses[i+2], size = poses[i+3];
                    assertSame(block, lake.talus.at((int) Math.floor(x / BasinTalus.METRES), (int) Math.floor(z / BasinTalus.METRES)));
                    assertEquals(lake.rockBase(x, z, BasinTalus.RADIUS * size + .01, plane), y, .0001);
                    assertTrue(y >= lake.plantingHeight(x, z) - .0001);
                    int packed = (int) poses[i+5];
                    assertEquals(plane[0], ((packed & 2047) - 1024) / 512., .001);
                    assertEquals(plane[1], ((packed >> 11) - 1024) / 512., .001);
                    assertTrue(lake.blocksPlant(x, z, .02));
                    assertFalse(lake.nearTrunk(x, z, size));
                    if (size > 3) quadrants |= 1 << ((x > 0 ? 1 : 0) + (z > 0 ? 2 : 0));
                    sampled++;
                }
            }
        }
        assertEquals(15, quadrants);
        for (boolean present : shapes) assertTrue(present);
        assertTrue(sampled > 1000);
        for (int b = 0; b < meadow.blocks.size(); b += 83) {
            var poses = meadow.poses(meadow.blocks.get(b));
            for (int i = 0; i < poses.length; i += 6) {
                double y = lake.grassPlane(poses[i], poses[i + 2], plane);
                assertEquals(y, poses[i + 1], .00012);
                assertEquals(Math.round(plane[0] * 512) + 1024 + 2048 * (Math.round(plane[1] * 512) + 1024), (int) poses[i + 5]);
                assertFalse(lake.talus.overlaps(poses[i], poses[i+2], GrassBlades.RADIUS*poses[i+3] + .04));
            }
        }
    }

    @Test
    void everyRockMeshEndsAtTheSameContactPlaneAndFitsItsBakedRadius() throws IOException {
        var stones = ShoreAssets.stones(new ForestStands(new LakeTerrain()));
        for (int shape = 0; shape < stones.count(); shape++) for (int level = 0; level < 3; level++) {
            var mesh = new SceneryMesh();
            if (level == 2) stones.distantPrototype(mesh, shape);
            else stones.prototype(mesh, shape, level == 0);
            float[] v = mesh.copyVertices();
            var faces = new HashSet<Set<SceneryMesh.Point>>();
            int stride = SceneryMesh.FLOATS;
            for (int i = 0; i < v.length; i += 3 * stride) {
                int j = i + stride, k = j + stride;
                assertTrue(faces.add(Set.of(SceneryMesh.p(v[i], v[i+1], v[i+2]),
                        SceneryMesh.p(v[j], v[j+1], v[j+2]), SceneryMesh.p(v[k], v[k+1], v[k+2]))),
                        "Repeated rock triangle in shape " + shape + " level " + level);
            }
            double top = 0, contactRadius = 0;
            for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
                assertTrue(v[i+1] >= 0);
                double r = Math.hypot(v[i], v[i+2]);
                assertTrue(Math.hypot(r, v[i+1]) <= BasinTalus.RADIUS);
                if (v[i+1] == 0) contactRadius = Math.max(contactRadius, r);
                top = Math.max(top, v[i+1]);
            }
            assertTrue(top > .3 && contactRadius > .35);
        }
    }

    @Test
    void fixedRockContactIncludesTerrainEdgesCrossingBetweenScanVertices() {
        var mesh = new SceneryMesh();
        var up = SceneryMesh.p(0, 1, 0);
        mesh.vertex(SceneryMesh.p(-2, 0, 0), up, 0, 0, SceneryMesh.EARTH, SceneryMesh.WHITE);
        mesh.vertex(SceneryMesh.p(2, 4, 0), up, 0, 0, SceneryMesh.EARTH, SceneryMesh.WHITE);
        mesh.vertex(SceneryMesh.p(0, 2, 2), up, 0, 0, SceneryMesh.EARTH, SceneryMesh.WHITE);
        var lake = new LakeTerrain();
        mesh.survey(lake, 0, true);
        // The highest point of contact is (0.5, 2.5, 0), interior to an edge of each triangle.
        double height = lake.contactHeight(SceneryMesh.p(-1,0,-.5), SceneryMesh.p(1,0,-.5),
                SceneryMesh.p(0,0,.5), Double.NEGATIVE_INFINITY, new double[18], new double[18]);
        assertEquals(2.5, height, .000001);
    }

    @Test
    void aHigherTriangleCrossingTheFootprintMakesAnOtherwiseFlatRockSiteUnusable() {
        var mesh = new SceneryMesh();
        var lake = new LakeTerrain();
        mesh.quad(SceneryMesh.p(-10,2,-10), SceneryMesh.p(-10,2,10),
                SceneryMesh.p(10,2,10), SceneryMesh.p(10,2,-10), MountainBasin.MATERIAL, SceneryMesh.WHITE, 1, 1);
        mesh.survey(lake, 0, false);
        var shelf = new SceneryMesh();
        shelf.quad(SceneryMesh.p(.35,5,-.5), SceneryMesh.p(.35,5,.5),
                SceneryMesh.p(.55,5,.5), SceneryMesh.p(.55,5,-.5), SceneryMesh.EARTH, SceneryMesh.WHITE, 1, 1);
        shelf.survey(lake, 0, true);
        var plane = new double[3];
        assertTrue(Double.isNaN(lake.rockBase(0, 0, 1, plane)));
        assertEquals(2, lake.rockBase(-3, 0, .3, plane), .0001);
        assertEquals(5, lake.rockBase(.45, 0, .08, plane), .0001);
    }

    private static byte[] asset(String name) throws IOException {
        try (var stream = BasinSurfaceTest.class.getResourceAsStream("/" + name)) {
            assertNotNull(stream, name);
            return stream.readAllBytes();
        }
    }

    private record Vertex(float x, float y, float z, float u, float v) {
        static Vertex at(float[] vertices, int i) {
            return new Vertex(vertices[i], vertices[i + 1], vertices[i + 2], vertices[i + 6], vertices[i + 7]);
        }

    }

    private record Edge(SceneryMesh.Point from, SceneryMesh.Point to) {}

}
