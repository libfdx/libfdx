package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.assets.AssetDescriptor;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.core.FdxFuture;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.samples.cedarinlet.CedarInletApplication;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class OpeningSceneTest {
    @Test
    void startupManifestDefersEverySceneInputOnce() {
        var deferred = Arrays.asList(CedarInletApplication.streamedWebAssets());
        assertEquals(deferred.size(), new HashSet<>(deferred).size());
        assertTrue(deferred.containsAll(OpeningScene.BUILDING_FILES));
        assertTrue(deferred.containsAll(OpeningScene.TERRAIN_FILES));
        assertTrue(deferred.contains("wildlife/shore-mammals.glb"));
        assertTrue(deferred.contains("terrain/shore-materials.jpg"));
        assertFalse(deferred.contains("sky/evening-sky.jpg"));
    }

    @Test
    void pendingInputAndBackpressureNeverRunPreparationInlineOrTwice() {
        var input = FdxFuture.<byte[]>pending();
        var tasks = new ArrayList<Runnable>();
        var scene = new OpeningScene(assets(input), new LakeTerrain(), null, null);
        var submissions = new AtomicInteger();
        var executor = new AssetExecutor() {
            @Override
            public boolean submit(Runnable task) {
                return submissions.incrementAndGet() > 1 && tasks.add(task);
            }

            @Override
            public void dispose() {
            }

            @Override
            public boolean isDisposed() {
                return false;
            }

        };
        scene.startWhenReady(executor);
        assertEquals(0, submissions.get());
        input.complete(new byte[0]);
        scene.startWhenReady(executor);
        assertFalse(scene.finished());
        scene.startWhenReady(executor);
        scene.startWhenReady(executor);
        assertEquals(2, submissions.get());
        assertEquals(1, tasks.size());
        assertNull(scene.layer(OpeningScene.Layer.DOCK));
        scene.cancel();
        tasks.getFirst().run();
        assertNull(scene.forest);
        assertTrue(assertThrows(IllegalStateException.class, scene::finished).getCause().getMessage().contains("cancelled"));
    }

    @Test
    void cooperativePreparationPropagatesFailureWithoutPublishingAnIncompleteMesh() {
        var tasks = new ArrayList<Runnable>();
        var scheduler = new OpeningBudget.Scheduler() {
            @Override
            public void start(Runnable task) {
                tasks.add(task);
            }

            @Override
            public void yieldControl() {
                throw new IllegalArgumentException("unavailable input");
            }

        };
        var scene = new OpeningScene(assets(FdxFuture.completed(new byte[0]), FdxFuture.pending()), new LakeTerrain(), null, scheduler);
        scene.startWhenReady(null);
        assertFalse(scene.finished());
        tasks.getFirst().run();
        assertEquals("unavailable input", assertThrows(IllegalStateException.class, scene::finished).getCause().getMessage());
        assertNull(scene.layer(OpeningScene.Layer.BUILDINGS));
    }

    private static AssetManager assets(FdxFuture<byte[]> input) {
        return assets(input, input);
    }

    private static AssetManager assets(FdxFuture<byte[]> buildings, FdxFuture<byte[]> terrain) {
        return (AssetManager) Proxy.newProxyInstance(OpeningSceneTest.class.getClassLoader(),
                new Class<?>[] {AssetManager.class}, (proxy, method, args) -> {
                    if (method.getName().equals("loadAsync")) {
                        String path = ((AssetDescriptor<?>) args[0]).path();
                        return OpeningScene.BUILDING_FILES.contains(path) ? buildings : terrain;
                    }
                    throw new AssertionError(method);
                });
    }

    @Test
    void packingIsCpuOnlyAndPartialPagesAreReleasedOnClose() {
        for (boolean finish : new boolean[] {false, true}) {
            var indices = new ArrayList<Integer>();
            var mesh = new SceneryMesh((buffer, triangles, level) -> indices.add(triangles.remaining() / 2));
            var up = SceneryMesh.p(0, 1, 0);
            for (int i = 0; i < 21846; i++) {
                int x = (i * 19) % 43;
                mesh.vertex(SceneryMesh.p(x, 0, 0), up, 0, 0, 1, 0);
                mesh.vertex(SceneryMesh.p(x, 0, 1), up, 0, 1, 1, 0);
                mesh.vertex(SceneryMesh.p(x + 1, 0, 0), up, 1, 0, 1, 0);
            }
            var cells = mesh.cells(0, mesh.count(), 2);
            cells.pack(mesh, 0, 0, 0, null);
            assertEquals(0, mesh.count());
            assertTrue(indices.isEmpty());
            var live = new AtomicInteger();
            var loader = getClass().getClassLoader();
            var device = (GraphicsDevice) Proxy.newProxyInstance(loader, new Class<?>[] {GraphicsDevice.class},
                    (p, method, args) -> {
                        if (method.getName().equals("writeBuffer")) return null;
                        if (!method.getName().equals("createBuffer")) throw new AssertionError(method);
                        live.incrementAndGet();
                        return Proxy.newProxyInstance(loader, new Class<?>[] {Buffer.class}, (b, op, values) -> {
                            if (op.getName().equals("dispose")) live.decrementAndGet();
                            return null;
                        });
                    });
            assertFalse(cells.uploadPage(device));
            assertEquals(java.util.List.of(65535), indices);
            if (finish) {
                assertTrue(cells.uploadPage(device));
                assertEquals(java.util.List.of(65535, 3), indices);
            }
            cells.dispose();
            assertEquals(0, live.get());
        }
    }

}
