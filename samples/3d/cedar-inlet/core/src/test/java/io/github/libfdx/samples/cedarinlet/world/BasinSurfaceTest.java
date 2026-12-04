package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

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
                forest, new ShoreStones(asset("terrain/shore-stones.bin"), forest), terrain);

        float[] vertices = mesh.copyVertices();
        assertSharedGroundVertices(vertices, MountainBasin.MATERIAL);
        assertSharedGroundVertices(vertices, SceneryMesh.FOREST_SOIL);
        Set<Edge> open = new HashSet<>();
        int triangles = 0;
        int stride = SceneryMesh.FLOATS;
        for (int i = 0; i < vertices.length; i += 3 * stride) {
            if (vertices[i + 8] != MountainBasin.MATERIAL) continue;
            triangles++;
            Vertex a = Vertex.at(vertices, i);
            Vertex b = Vertex.at(vertices, i + stride);
            Vertex c = Vertex.at(vertices, i + 2 * stride);
            double x = (a.x + (double) b.x + c.x) / 3;
            double z = (a.z + (double) b.z + c.z) / 3;
            // Inside the landing, the authored shoreline also contributes to floorHeight.
            if (x * x + z * z > 540 * 540)
                assertEquals((a.y + (double) b.y + c.y) / 3, terrain.floorHeight(x, z), .01);
            match(open, a, b);
            match(open, b, c);
            match(open, c, a);
        }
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
                double bank = AlpineShore.coast(z) - x;
                double ring = Math.max(Math.max((-26.1 - bank) / 3, (bank - 34.4) / 5),
                        Math.max((-49 - z) / 5, (z - 46.5) / 5));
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
        if (!open.remove(new Edge(b, a))) assertTrue(open.add(new Edge(a, b)), "Repeated triangle edge");
    }

    @Test
    void shippedTalusFollowsTheSurveyAndKeepsMeadowPatchesClear() throws IOException {
        var mesh = new SceneryMesh();
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake);
        MountainBasin.build(mesh, asset("terrain/elevation.bin"), asset("terrain/basin-ridges.bin"), asset("terrain/basin-cover.bin"),
                forest, new ShoreStones(asset("terrain/shore-stones.bin"), forest), lake);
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
        var stones = new ShoreStones(asset("terrain/shore-stones.bin"), new ForestStands(new LakeTerrain()));
        for (int shape = 0; shape < stones.count(); shape++) for (int level = 0; level < 3; level++) {
            var mesh = new SceneryMesh();
            if (level == 2) stones.distantPrototype(mesh, shape);
            else stones.prototype(mesh, shape, level == 0);
            float[] v = mesh.copyVertices();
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

    private record Edge(Vertex from, Vertex to) {}

}
