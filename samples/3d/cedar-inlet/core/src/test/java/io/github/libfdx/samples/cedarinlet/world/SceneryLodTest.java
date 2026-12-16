package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SceneryLodTest {

    @Test
    void compactionPreservesThePrefixAndDistinctSkinWeights() {
        var mesh = new SceneryMesh();
        var a = SceneryMesh.p(0, 0, 0);
        var b = SceneryMesh.p(1, 0, 0);
        var c = SceneryMesh.p(0, 1, 0);
        var normal = SceneryMesh.p(0, 0, 1);
        var reverse = SceneryMesh.p(0, 0, -1);
        for (var p : List.of(a, b, c, a, b, c, a, a, c)) mesh.vertex(p, normal, 0, 0, 26, 0);
        for (var p : List.of(c, a, b)) mesh.vertex(p, reverse, .5, .5, 26, 0);
        for (var p : List.of(a, b, c)) mesh.vertex(p, normal, 0, 0, 26, 0x00ff00);
        mesh.compactModel(3);
        assertEquals(9, mesh.count());
        assertEquals(1, mesh.copyVertices()[6 * SceneryMesh.FLOATS + 10]);
    }

    @Test
    void plankReliefUsesTheSameNearAndDistantGeometryAsPlainTimber() {
        for (int tagged : new int[] {SceneryMesh.CEDAR_PLANK, SceneryMesh.DOCK_PLANK}) {
            var plain = new SceneryMesh();
            var boards = new SceneryMesh();
            int wood = tagged == SceneryMesh.CEDAR_PLANK ? SceneryMesh.CEDAR : SceneryMesh.DOCK_WOOD;
            // Flat landing followed by the climb. With the smaller timber bins
            // every edge at a single elevation can straddle a bin boundary.
            for (int i = 0; i < 20; i++) {
                double z = .01 + .20 * i;
                double y = .51 + Math.max(0, i - 9) * .02;
                plain.box(.01, y, z, 1.64, .05, .19, wood, SceneryMesh.WHITE);
                boards.box(.01, y, z, 1.64, .05, .19, tagged, SceneryMesh.WHITE);
            }
            float[] a = plain.copyVertices(), b = boards.copyVertices();
            assertEquals(a.length, b.length);
            int[] corners = {0, 1, 3, 0, 3, 2};
            int tops = 0;
            for (int i = 0; i < b.length; i += SceneryMesh.FLOATS) {
                int expected = b[i + 4] == 1 ? tagged + corners[tops++ % 6] : wood;
                assertEquals(expected, b[i + 8]);
                b[i + 8] = wood;
            }
            assertEquals(120, tops);
            assertArrayEquals(a, b);
            var device = recordingDevice(new ArrayList<>());
            var original = plain.distanceModel(device, 0, .21f, 1);
            var marked = boards.distanceModel(device, 0, .21f, 1);
            try {
                assertTrue(original.reducedCount() < original.full().count());
                assertEquals(original.reducedCount(), marked.reducedCount());
                assertEquals(original.error(), marked.error());
            } finally {
                marked.dispose();
                original.dispose();
            }
        }
    }

    @Test
    void indexedSuffixUsesOnlyTheUniqueCornersAndSurvivesBuilderReuse() {
        var mesh = new SceneryMesh();
        var a = SceneryMesh.p(1, 2, 3);
        var b = SceneryMesh.p(1, 2, 5);
        var c = SceneryMesh.p(3, 2, 5);
        var d = SceneryMesh.p(3, 2, 3);
        mesh.quad(a, b, c, d, SceneryMesh.FOREST_SOIL, SceneryMesh.WHITE, 2, 2);
        int prefix = mesh.count();
        mesh.reserveCorners(12);
        for (int i = 0; i < 2; i++)
            mesh.quad(a, b, c, d, SceneryMesh.EARTH, SceneryMesh.WHITE, 1, 1);
        var packed = mesh.pack(prefix, null, 0);
        assertEquals(prefix, mesh.count());
        assertEquals(4 * SceneryMesh.VERTEX_BYTES, packed.vertices().capacity());
        var ids = new short[12];
        packed.triangles().asShortBuffer().get(ids);
        assertArrayEquals(new short[]{0, 1, 2, 0, 2, 3, 0, 1, 2, 0, 2, 3}, ids);
        var vertices = ByteBuffer.allocate(packed.vertices().remaining());
        vertices.put(packed.vertices().duplicate()).flip();
        mesh.pack(0, null, 0);
        mesh.box(-3, 7, 4, 1, 2, 3, SceneryMesh.CEDAR, SceneryMesh.WHITE);
        assertEquals(vertices, packed.vertices());
    }

    @Test
    void distantPierGangwayAndRoofKeepTheExposedFaces() {
        checkTopFaces("dock", SceneryMesh.DOCK_PLANK);
        checkTopFaces("cabin", SceneryMesh.SHAKE_TOP);
    }

    private static void checkTopFaces(String name, int base) {
        var mesh = new SceneryMesh();
        MODELS.append(mesh, name);
        float[] v = mesh.copyVertices();
        var lod = new SceneryLod(.21f, new int[]{mesh.count()}, new float[1]);
        var packed = mesh.pack(0, lod, 0);
        var full = packed.triangles().asShortBuffer();
        var distant = packed.distant().asShortBuffer();
        int tops = 0;
        for (int i = 0; i < full.remaining(); i += 3) {
            int material = (int) v[i * SceneryMesh.FLOATS + 8];
            if (material < base || material >= base + 4) continue;
            int offset = lod.offsets[i / 3];
            assertEquals(3, lod.offsets[i / 3 + 1] - offset);
            for (int j = 0; j < 3; j++) assertEquals(full.get(i + j), distant.get(offset + j));
            tops++;
        }
        assertTrue(tops > 0);
        assertTrue(distant.remaining() < full.remaining() / 2);
    }

    @Test
    void distantIndicesPreserveBothDisconnectedOutlinesAndReuseTheCorrectTexturedVertices() {
        var mesh = new SceneryMesh();
        var up = SceneryMesh.p(0, 1, 0);
        int[][] corners = {{0, 0}, {0, 1}, {1, 1}, {0, 0}, {1, 1}, {1, 0}};
        for (int origin : new int[] {0, 40}) {
            for (int z = 0; z < 8; z++) for (int x = 0; x < 8; x++) {
                for (var corner : corners) {
                    int px = origin + x + corner[0], pz = z + corner[1];
                    mesh.vertex(SceneryMesh.p(px, 3, pz), up, px, pz, SceneryMesh.EARTH, SceneryMesh.WHITE);
                }
            }
        }
        var writes = new ArrayList<ByteBuffer>();
        var device = recordingDevice(writes);
        var model = mesh.distanceModel(device, 0, 3, 1);
        try {
            assertTrue(model.reducedCount() < .70 * model.full().count());
            assertEquals(0, model.error(), 1e-7);
            var points = writes.get(0);
            var indices = writes.get(2).asShortBuffer();
            var boundary = new HashSet<Integer>();
            for (int i = 0; i < indices.remaining(); i += 3) {
                int tile = -1;
                for (int corner = 0; corner < 3; corner++) {
                    int at = Short.toUnsignedInt(indices.get(i + corner)) * SceneryMesh.VERTEX_BYTES;
                    int x = Math.round(points.getFloat(at)), z = Math.round(points.getFloat(at + 8));
                    if (corner == 0) tile = x / 40;
                    assertEquals(tile, x / 40, "An index crossed the gap between the soil patches");
                    if (x % 40 == 0 || x % 40 == 8 || z == 0 || z == 8) boundary.add(16 * x + z);
                }
            }
            assertEquals(64, boundary.size());
        } finally {
            model.dispose();
        }
    }

    @Test
    void reducingAMountainsideKeepsTheTriangleSupportingARockAtACrease() {
        var terrain = new LakeTerrain();
        // One small rock at (4.25, 4.63), inside the face on the lower side of the crease.
        var asset = ByteBuffer.allocate(35);
        asset.putInt(BasinTalus.MAGIC).putShort((short) 0).putShort((short) 0).putShort((short) 1);
        asset.putShort((short) 1451).putShort((short) 1580).putFloat(100).putShort((short) 32);
        asset.put((byte) 0).putShort((short) 0).putShort((short) 0);
        for (int i = 1; i < BasinTalus.SHAPES; i++) asset.putShort((short) 0);
        terrain.talus = new BasinTalus(asset.array());
        var mesh = new SceneryMesh();
        var up = SceneryMesh.p(0, 1, 0);
        int[][] corners = {{0,0}, {0,1}, {1,1}, {0,0}, {1,1}, {1,0}};
        for (int z = 0; z < 12; z++) for (int x = 0; x < 12; x++) {
            for (int[] corner : corners) {
                int px = x + corner[0], pz = z + corner[1];
                double y = 100 + .7 * Math.max(0, px - pz);
                mesh.vertex(SceneryMesh.p(px, y, pz), up, px, pz, MountainBasin.MATERIAL, 0);
            }
        }
        var writes = new ArrayList<ByteBuffer>();
        int full = mesh.count();
        var lod = new SceneryLod(6, new int[] {full}, new float[1]);
        lod.terrain = terrain;
        var model = mesh.extract(recordingDevice(writes), 0, lod);
        try {
            var vertices = writes.get(0);
            var indices = writes.get(2).asShortBuffer();
            boolean found = false;
            for (int i = 0; i < indices.limit(); i += 3) {
                int mask = 0;
                for (int j = 0; j < 3; j++) {
                    int v = Short.toUnsignedInt(indices.get(i+j)) * SceneryMesh.VERTEX_BYTES;
                    int x = Math.round(vertices.getFloat(v)), z = Math.round(vertices.getFloat(v+8));
                    if (x == 4 && z == 4) mask |= 1;
                    if (x == 4 && z == 5) mask |= 2;
                    if (x == 5 && z == 5) mask |= 4;
                }
                if (mask == 7) found = true;
            }
            assertTrue(found);
            assertTrue(indices.limit() < full);
        } finally {
            model.dispose();
            lod.indices.dispose();
        }
    }

    @Test
    void reliefUsesOnlyNearbyTrunksWithoutLosingAnyColorInstances() {
        var transforms = FloatBuffer.allocate(6 * 6);
        int included = 0;
        for (int tree = 0; tree < 6; tree++) {
            for (int i = 0; i < 6; i++) transforms.put(10 * tree + i);
            if (tree == 0 || tree == 2 || tree == 5) ForestStands.includeTrunk(transforms, included++);
        }
        assertEquals(36, transforms.position());
        var all = new HashSet<Integer>();
        for (int i = 0; i < 6; i++) {
            int tree = (int) transforms.get(6 * i) / 10;
            assertTrue(all.add(tree));
            assertEquals(i < included, tree == 0 || tree == 2 || tree == 5);
            for (int k = 0; k < 6; k++) assertEquals(10 * tree + k, transforms.get(6 * i + k));
        }
    }

    @Test
    void retryPreservesPackedAttributesAndLodOrderWithoutPublishingRejectedBuffers() {
        var published = new ArrayList<Integer>();
        var mesh = new SceneryMesh((buffer, data, level) -> published.add(level));
        for (int i = 0; i < 10; i++)
            mesh.box(.01, .51, .01 + .20 * i, 1.64, .05, .19, SceneryMesh.CEDAR, SceneryMesh.WHITE);
        var cells = mesh.cells(0, mesh.count(), 5);
        cells.pack(mesh, 0, .21f, 1, null);
        var writes = new ArrayList<ByteBuffer>();
        var device = recordingDevice(writes);
        try {
            assertTrue(cells.uploadPage(device, true, null));
            assertTrue(published.isEmpty());
            cells.finishTrial(false);
            assertTrue(cells.uploadPage(device, false, SceneryCells.expansionScratch()));
            assertEquals(5, writes.size());
            assertTrue(published.isEmpty());
            assertTrue(writes.get(3).remaining() > writes.get(4).remaining());
            for (int level = 0; level <= 1; level++) {
                var indices = writes.get(1 + level).asShortBuffer();
                var direct = writes.get(3 + level);
                assertEquals(indices.remaining() * SceneryMesh.VERTEX_BYTES, direct.remaining());
                while (indices.hasRemaining()) {
                    int start = Short.toUnsignedInt(indices.get()) * SceneryMesh.VERTEX_BYTES;
                    for (int j = 0; j < SceneryMesh.VERTEX_BYTES; j++)
                        assertEquals(writes.get(0).get(start + j), direct.get());
                }
            }
            var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1280, 960)
                    .nearFar(.1f, 100).fieldOfView(50).position(0, 0, 30).lookAt(0, 0, 0).update();
            var draws = new ArrayList<Integer>();
            var pass = (RenderPass) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{RenderPass.class}, (p, method, args) -> {
                        if (method.getName().equals("draw")) draws.add((int) args[0]);
                        else assertEquals("setVertexBuffer", method.getName());
                        return null;
                    });
            cells.drawLayer(pass, camera, false, 0, 0, 0, 0);
            cells.drawLayer(pass, camera, true, 0, 0, 0, 0, 80);
            assertEquals(List.of(writes.get(1).remaining() / 2, writes.get(2).remaining() / 2), draws);
            assertEquals(draws.get(1), cells.lastElements());
        } finally {
            cells.dispose();
        }
    }

    @Test
    void sceneryCheckRequiresActualCoverageInBothViews() {
        var pixels = ByteBuffer.allocate(64 * 32 * 4);
        assertFalse(SceneryCheck.result(pixels, 3, 3).visible());
        for (int i = 0; i < 32; i++) pixels.put(i * 4, (byte) 255);
        assertFalse(SceneryCheck.result(pixels, 3, 3).visible());
        for (int i = 32; i < 64; i++) pixels.put(i * 4, (byte) 255);
        assertTrue(SceneryCheck.result(pixels, 3, 3).visible());
        pixels.limit(pixels.limit() - 1);
        assertThrows(IllegalStateException.class, () -> SceneryCheck.result(pixels, 3, 3));
    }

    @Test
    void reducedReflectionChoosesSimplerGeometryWithoutChangingTheMainCamera() {
        var mesh = new SceneryMesh();
        for (int i = 0; i < 10; i++)
            mesh.box(.01, .51, .01 + .20 * i, 1.64, .05, .19, SceneryMesh.CEDAR, SceneryMesh.WHITE);
        var cells = mesh.cells(0, mesh.count(), 5);
        cells.extract(recordingDevice(new ArrayList<>()), mesh, 0, .21f, 1);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1280, 960)
                .nearFar(.1f, 100).fieldOfView(50).position(0, 0, 30).lookAt(0, 0, 0).update();
        var draws = new ArrayList<Integer>();
        var pass = (RenderPass) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{RenderPass.class}, (p, method, args) -> {
                    if (method.getName().equals("drawIndexed")) draws.add((int) args[0]);
                    return null;
                });
        try {
            cells.drawLayer(pass, camera, false, 0, 0, 0, 0);
            cells.drawLayer(pass, camera, true, 0, 0, 0, 0, 80);
            cells.drawLayer(pass, camera, false, 0, 0, 0, 0);
            assertEquals(3, draws.size());
            assertTrue(draws.get(1) > 0 && draws.get(1) < draws.get(0));
            assertEquals(draws.get(0), draws.get(2));
        } finally {
            cells.dispose();
        }
    }

    @Test
    void tallTreeCullsItsCrownIndependentlyAndRestoresItAtADistance() {
        var mesh = new SceneryMesh();
        var normal = SceneryMesh.p(0, 0, 1);
        for (int y : new int[]{1, 15}) {
            for (var point : List.of(SceneryMesh.p(-1, y, -8), SceneryMesh.p(1, y, -8), SceneryMesh.p(0, y + 1, -8)))
                mesh.vertex(point, normal, 0, 0, SceneryMesh.PINE, SceneryMesh.WHITE);
        }
        var trees = mesh.treeCells(0, mesh.count(), 5);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(800, 600)
                .nearFar(.1f, 100).fieldOfView(50).position(0, 1, 0).lookAt(0, 1, -8).update();
        var draws = new ArrayList<Integer>();
        var pass = (RenderPass) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{RenderPass.class}, (p, method, args) -> {
                    if (method.getName().equals("draw")) draws.add((int) args[0]);
                    return null;
                });
        trees.drawLayer(pass, camera, false, 0, 0, 0, 0, 650);
        assertEquals(List.of(3), draws);
        draws.clear();
        camera.position(0, 1, 45).lookAt(0, 1, -8).update();
        trees.drawLayer(pass, camera, false, 0, 0, 0, 0, 650);
        assertEquals(List.of(6), draws, "Visible consecutive bands should use one draw");
        draws.clear();
        trees.drawLayer(pass, camera, true, 0, 0, 0, 0, 250);
        assertEquals(List.of(6), draws);
    }

    @Test
    void logsAndCobbleClustersSwitchMeshesIndependentlyInTheMainViewAndReflection() throws IOException {
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake);
        var mesh = new SceneryMesh();
        var device = recordingDevice(new ArrayList<>());
        try {
            var stones = ShoreAssets.stones(forest);
            var seed = new Random(27);
            forest.place(ForestStands.Cover.COBBLES, SceneryMesh.p(-1, .3, -20), 1, seed);
            forest.place(ForestStands.Cover.SNAG, SceneryMesh.p(1, .3, -20), 1, seed);
            forest.prepare(device, mesh, MODELS, stones, lake);
            var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1000, 800)
                    .nearFar(.1f, 2000).position(0, 1, 0).lookAt(0, 0, -20).update();
            forest.prepareView(device, camera, false, 650, 1, false, 0, null, false);
            var close = submittedTriangles(forest, false);
            forest.prepareView(device, camera, true, 50, 1, false, 0, null, false);
            var reflected = submittedTriangles(forest, true);
            assertEquals(2, close.size());
            assertEquals(2, reflected.size());
            for (int i = 0; i < 2; i++) assertTrue(reflected.get(i) > 0 && reflected.get(i) < close.get(i));
            assertEquals(close, submittedTriangles(forest, false));
            camera.position(0, 1, 250).lookAt(0, 0, -20).update();
            forest.prepareView(device, camera, false, 650, 1, false, 0, null, false);
            assertEquals(reflected, submittedTriangles(forest, false));
        } finally {
            forest.dispose();
        }
    }

    @Test
    void crossingTheWaterlineKeepsWetRocksAndRebuildsDryBatchesEvenWithoutMoving() throws IOException {
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake);
        var device = recordingDevice(new ArrayList<>());
        try {
            var stones = ShoreAssets.stones(forest);
            forest.placeFittedStone(2, SceneryMesh.p(1, -.25, -17), 1, .1, new double[2]);
            forest.placeFittedStone(4, SceneryMesh.p(-1, 9, -21), .7f, .33, new double[2]);
            forest.prepare(device, new SceneryMesh(), MODELS, stones, lake);
            var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1000, 800)
                    .nearFar(.1f, 2000).position(0, 0, 0).lookAt(0, 0, -20).update();
            assertTrue(forest.prepareView(device, camera, false, 650, 1, false, 0, null, false));
            var shore = submittedTriangles(forest, false);
            forest.prepareView(device, camera, true, 650, 1, false, 0, null, false);
            var reflection = submittedTriangles(forest, true);
            assertTrue(forest.prepareView(device, camera, false, 650, 1, false, 0, null, true));
            var submerged = submittedTriangles(forest, false);
            assertFalse(submerged.isEmpty());
            assertTrue(shore.size() > submerged.size() && shore.containsAll(submerged));
            assertFalse(forest.prepareView(device, camera, false, 650, 1, false, 0, null, true));
            assertEquals(reflection, submittedTriangles(forest, true));
            assertTrue(forest.prepareView(device, camera, false, 650, 1, false, 0, null, false));
            assertEquals(shore, submittedTriangles(forest, false));
        } finally {
            forest.dispose();
        }
    }

    private static List<Integer> submittedTriangles(ForestStands forest, boolean reflected) {
        var draws = new ArrayList<Integer>();
        var pass = (RenderPass) Proxy.newProxyInstance(SceneryLodTest.class.getClassLoader(),
                new Class<?>[] {RenderPass.class}, (p, method, args) -> {
                    if (method.getName().equals("drawIndexed")) draws.add((int) args[0] * (int) args[1] / 3);
                    return null;
                });
        forest.drawSolids(pass, reflected, 0, false);
        forest.drawUnderstory(pass, reflected, 0);
        Collections.sort(draws);
        return draws;
    }

    private static GraphicsDevice recordingDevice(List<ByteBuffer> writes) {
        ClassLoader loader = SceneryLodTest.class.getClassLoader();
        return (GraphicsDevice) Proxy.newProxyInstance(loader, new Class<?>[] {GraphicsDevice.class}, (p, method, args) -> {
            if (method.getName().equals("createBuffer")) {
                int size = ((BufferDescriptor) args[0]).size();
                return Proxy.newProxyInstance(loader, new Class<?>[] {Buffer.class},
                        (buffer, m, a) -> m.getName().equals("size") ? size : null);
            }
            if (method.getName().equals("writeBuffer")) {
                var data = ((ByteBuffer) args[1]).duplicate();
                writes.add(ByteBuffer.allocate(data.remaining()).order(ByteOrder.nativeOrder()).put(data).flip());
                return null;
            }
            throw new AssertionError(method.getName());
        });
    }

}
