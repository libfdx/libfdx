package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.TextureDescriptor;
import io.github.libfdx.graphics.TextureFilter;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.world.LakeFootprint;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** One instanced draw of world-aligned patches. Only patches that can hold water are submitted. */
public final class LakeSurface implements Disposable {
    private static final int GRID = 8;
    private static final float ALTITUDE_SCALE = .53f;
    // At a 32 m pitch even the longest swell is filtered out by openWater.
    private static final int FLAT_PATCH = 32 * GRID;
    // At most (4 * split distance + 4)^2 children at any level, even without frustum rejection.
    private static final int MAX_PATCHES = 16 * 16 * (LakeFootprint.ROOT + 1);
    private final ByteBuffer data = ByteBuffer.allocateDirect(MAX_PATCHES * 24).order(ByteOrder.nativeOrder());
    private final FrustumCuller3D frustum = new FrustumCuller3D();
    private final BoundingBox bounds = BoundingBox.of(Vector3.of(0, 0, 0), Vector3.of(0, 0, 0));
    private final LakeFootprint footprint;
    private final SceneryMesh.Indexed patch;
    private final Buffer instances;
    private final Texture heights;
    private float eyeX, eyeZ, altitude, split;
    private int count;
    private final float[] view = new float[16], preparedView = new float[16];
    private boolean prepared;

    public LakeSurface(GraphicsDevice device, SceneryMesh builder, LakeFootprint footprint, ByteBuffer survey) {
        int size = LakeFootprint.SIZE;
        this.footprint = footprint;
        int start = builder.count();
        Point up = p(0, 1, 0);
        for (int z = 0; z < GRID; ++z) {
            for (int x = 0; x < GRID; ++x) {
                Point a = p(x, 0, z), b = p(x + 1, 0, z), c = p(x + 1, 0, z + 1), d = p(x, 0, z + 1);
                builder.vertex(a, up, x % 2, z % 2, WATER, WHITE);
                builder.vertex(c, up, 1 - x % 2, 1 - z % 2, WATER, WHITE);
                builder.vertex(b, up, 1 - x % 2, z % 2, WATER, WHITE);
                builder.vertex(a, up, x % 2, z % 2, WATER, WHITE);
                builder.vertex(d, up, x % 2, 1 - z % 2, WATER, WHITE);
                builder.vertex(c, up, 1 - x % 2, 1 - z % 2, WATER, WHITE);
            }
        }
        patch = builder.extract(device, start);
        try {
            instances = device.createBuffer(BufferDescriptor.vertex("Lake patches", data.capacity()));
            try {
                heights = device.createTexture(TextureDescriptor.rgba8("Lake shoreline heights", size, size)
                        .filter(TextureFilter.LINEAR));
                try {
                    device.writeTexture(heights, survey);
                } catch (RuntimeException error) {
                    heights.dispose();
                    throw error;
                }
            } catch (RuntimeException error) {
                instances.dispose();
                throw error;
            }
        } catch (RuntimeException error) {
            patch.dispose();
            throw error;
        }
    }

    private static float splitFactor(boolean economical) {
        return economical ? 2.08f : 2.75f;
    }

    /** Squared horizontal range containing every patch that can displace the waterline. */
    public static float displacedRadiusSquared(float eyeY, boolean economical) {
        // Every finer patch descends from a split FLAT_PATCH. Bound its farthest
        // corner using the same nearest-point test as collect, before frustum culling.
        float altitude = Math.abs(eyeY) * ALTITUDE_SCALE;
        float splitRange = splitFactor(economical) * FLAT_PATCH;
        if (altitude >= splitRange) return 0;
        float radius = (float) Math.sqrt(splitRange * splitRange - altitude * altitude) + 1.415f * FLAT_PATCH;
        return radius * radius;
    }

    /** Select before requesting the reflection, fish and water passes. */
    public boolean prepare(GraphicsDevice device, Camera camera, boolean economical) {
        // The wave clock only displaces vertices in the shader. The resident patch list
        // depends on the frustum, eye and split threshold, including an empty selection.
        camera.combined().copyValues(view, 0);
        var eye = camera.position();
        float height = Math.abs(eye.y()) * ALTITUDE_SCALE;
        if (prepared && split == splitFactor(economical) && eyeX == eye.x() && eyeZ == eye.z()
                && altitude == height && Arrays.equals(view, preparedView)) return count != 0;
        prepared = false;
        frustum.update(camera);
        eyeX = eye.x();
        eyeZ = eye.z();
        altitude = height;
        split = splitFactor(economical);
        int start = -(1 << (LakeFootprint.ROOT - 1));
        count = 0;
        data.clear();
        collect(start, start, LakeFootprint.ROOT);
        if (count != 0) device.writeBuffer(instances, data.flip());
        System.arraycopy(view, 0, preparedView, 0, view.length);
        prepared = true;
        return count != 0;
    }

    private void collect(int x, int z, int level) {
        int coverage = footprint.coverage(x, z, level);
        if (coverage == LakeFootprint.DRY) return;
        int size = 1 << level;
        bounds.min().set(x, -LakeWaves.SURFACE_BOUND, z);
        bounds.max().set(x + size, LakeWaves.SURFACE_BOUND, z + size);
        if (!frustum.isVisible(bounds, null)) return;
        float dx = Math.max(0, Math.max(x - eyeX, eyeX - (x + size)));
        float dz = Math.max(0, Math.max(z - eyeZ, eyeZ - (z + size)));
        float distance = split * size;
        if (level > 0 && dx * dx + dz * dz + altitude * altitude < distance * distance) {
            int half = size / 2;
            collect(x, z, level - 1);
            collect(x + half, z, level - 1);
            collect(x, z + half, level - 1);
            collect(x + half, z + half, level - 1);
            return;
        }
        data.putFloat(x).putFloat((float) size / GRID).putFloat(z).putFloat(altitude);
        data.putFloat(split).putFloat(coverage == LakeFootprint.OPEN ? 0 : 1);
        count++;
    }

    /** Shared by the water, refracted fish and wireframe vertex paths. Borrowed until disposal. */
    public Texture survey() {
        return heights;
    }

    public void draw(RenderPass pass) {
        pass.setTextureBinding(1, 20, heights);
        patch.draw(pass, instances, count);
    }

    @Override
    public boolean isDisposed() {
        return patch.isDisposed();
    }

    @Override
    public void dispose() {
        patch.dispose();
        instances.dispose();
        heights.dispose();
    }

}
