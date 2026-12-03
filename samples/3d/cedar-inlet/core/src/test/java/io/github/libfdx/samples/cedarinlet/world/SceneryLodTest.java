package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SceneryLodTest {

    @Test
    void plankReliefUsesTheSameNearAndDistantGeometryAsPlainTimber() {
        for (int tagged : new int[] {SceneryMesh.CEDAR_PLANK, SceneryMesh.DOCK_PLANK}) {
            var plain = new SceneryMesh();
            var boards = new SceneryMesh();
            int wood = tagged == SceneryMesh.CEDAR_PLANK ? SceneryMesh.CEDAR : SceneryMesh.DOCK_WOOD;
            for (int i = 0; i < 10; i++) {
                double z = .01 + .20 * i;
                plain.box(.01, .51, z, 1.64, .05, .19, wood, SceneryMesh.WHITE);
                boards.box(.01, .51, z, 1.64, .05, .19, tagged, SceneryMesh.WHITE);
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
            assertEquals(60, tops);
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
    void logsAndCobbleClustersSwitchMeshesIndependentlyInTheMainViewAndReflection() throws IOException {
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake);
        var mesh = new SceneryMesh();
        var device = recordingDevice(new ArrayList<>());
        try (var asset = getClass().getResourceAsStream("/terrain/shore-stones.bin")) {
            assertNotNull(asset);
            var stones = new ShoreStones(asset.readAllBytes(), forest);
            var seed = new Random(27);
            forest.place(ForestStands.Cover.COBBLES, SceneryMesh.p(-1, .3, -20), 1, seed);
            forest.place(ForestStands.Cover.SNAG, SceneryMesh.p(1, .3, -20), 1, seed);
            forest.prepare(device, mesh, new AlpineShore(mesh, stones), stones, lake);
            var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1000, 800)
                    .nearFar(.1f, 2000).position(0, 1, 0).lookAt(0, 0, -20).update();
            forest.prepareView(device, camera, false, 650, false, 0, null);
            var close = submittedTriangles(forest, false);
            forest.prepareView(device, camera, true, 50, false, 0, null);
            var reflected = submittedTriangles(forest, true);
            assertEquals(2, close.size());
            assertEquals(2, reflected.size());
            for (int i = 0; i < 2; i++) assertTrue(reflected.get(i) > 0 && reflected.get(i) < close.get(i));
            assertEquals(close, submittedTriangles(forest, false));
            camera.position(0, 1, 250).lookAt(0, 0, -20).update();
            forest.prepareView(device, camera, false, 650, false, 0, null);
            assertEquals(reflected, submittedTriangles(forest, false));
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
        forest.drawVisible(pass, reflected, 0, false);
        Collections.sort(draws);
        return draws;
    }

    private static GraphicsDevice recordingDevice(List<ByteBuffer> writes) {
        ClassLoader loader = SceneryLodTest.class.getClassLoader();
        Buffer buffer = (Buffer) Proxy.newProxyInstance(loader, new Class<?>[] {Buffer.class}, (p, m, a) -> null);
        return (GraphicsDevice) Proxy.newProxyInstance(loader, new Class<?>[] {GraphicsDevice.class}, (p, method, args) -> {
            if (method.getName().equals("createBuffer")) return buffer;
            if (method.getName().equals("writeBuffer")) {
                writes.add(((ByteBuffer) args[1]).duplicate().order(ByteOrder.nativeOrder()));
                return null;
            }
            throw new AssertionError(method.getName());
        });
    }

}
