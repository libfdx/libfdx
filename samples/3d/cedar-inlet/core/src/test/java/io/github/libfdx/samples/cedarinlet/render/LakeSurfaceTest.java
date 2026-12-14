package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.samples.cedarinlet.world.LakeFootprint;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LakeSurfaceTest {
    @Test
    void lakeReusesResidentPatchesUntilViewOrSplitChanges() {
        var loader = getClass().getClassLoader();
        int[] uploads = {0};
        var device = (GraphicsDevice) Proxy.newProxyInstance(loader, new Class<?>[]{GraphicsDevice.class},
                (p, m, a) -> switch (m.getName()) {
                    case "createBuffer" -> Proxy.newProxyInstance(loader, new Class<?>[]{Buffer.class}, (b, f, v) -> null);
                    case "createTexture" -> Proxy.newProxyInstance(loader, new Class<?>[]{Texture.class}, (b, f, v) -> null);
                    case "writeBuffer" -> {
                        uploads[0]++;
                        yield null;
                    }
                    case "writeTexture" -> null;
                    default -> throw new AssertionError(m.getName());
                });
        var survey = ByteBuffer.allocate(4 * LakeFootprint.SIZE * LakeFootprint.SIZE);
        var lake = new LakeSurface(device, new SceneryMesh(), new LakeFootprint(new LakeTerrain(), survey), survey);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(800, 600)
                .nearFar(.1f, 1000).fieldOfView(65).position(5, 10, 16).lookAt(44, 0, -12).update();
        try {
            uploads[0] = 0;
            assertTrue(lake.prepare(device, camera, false));
            assertTrue(lake.prepare(device, camera, false));
            assertEquals(1, uploads[0]);
            assertTrue(lake.prepare(device, camera, true));
            assertTrue(lake.prepare(device, camera.fieldOfView(45).update(), true));
            assertTrue(lake.prepare(device, camera.position(6, 10, 16).update(), true));
            assertEquals(4, uploads[0]);
            camera.lookAt(10, 80, 16).update();
            assertFalse(lake.prepare(device, camera, true));
            assertFalse(lake.prepare(device, camera, true));
            assertEquals(4, uploads[0]);
            assertTrue(lake.prepare(device, camera.lookAt(44, 0, -12).update(), true));
            assertEquals(5, uploads[0]);
        } finally {
            lake.dispose();
        }
    }

    @Test
    void bedClippingProtectsWaveTroughsUntilTheLastFinePatchIsGone() {
        for (boolean economical : new boolean[]{false, true}) {
            double split = economical ? 2.08 : 2.75;
            double parent = 8 * 32;
            double range = split * parent;
            for (int y = 0; y < 1500; y += 5) {
                double altitude = y * .53;
                float bound = LakeSurface.displacedRadiusSquared(y, economical);
                if (altitude >= range) {
                    assertEquals(0, bound);
                } else {
                    // A parent just inside the split radius, seen corner-on.
                    double far = Math.sqrt(range * range - altitude * altitude) + Math.sqrt(2) * parent;
                    assertTrue(Math.sqrt(bound) >= far);
                }
            }
        }
    }

}
