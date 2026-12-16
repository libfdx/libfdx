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
import io.github.libfdx.graphics.water.WaterPatchGrid;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.samples.cedarinlet.boating.BeachSurf;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.world.LakeFootprint;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** One instanced draw of world-aligned patches. Only patches that can hold water are submitted. */
public final class LakeSurface implements Disposable, WaterPatchGrid.Visitor {
    private static final int GRID = 8;
    private static final float ALTITUDE_SCALE = .53f;
    // At a 32 m pitch even the longest swell is filtered out by openWater.
    private static final int FLAT_PATCH = 32 * GRID;
    private static final int START = -(1 << (LakeFootprint.ROOT - 1));
    static final WaterPatchGrid PATCHES = new WaterPatchGrid(GRID, LakeFootprint.ROOT, 4, 1, START, START);
    private static final int MAX_PATCHES = PATCHES.capacity(splitFactor(false));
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
    private boolean prepared, nearBank;
    private float washRadiusSquared;

    public LakeSurface(GraphicsDevice device, SceneryMesh builder, LakeFootprint footprint, ByteBuffer survey) {
        int size = LakeFootprint.SIZE;
        this.footprint = footprint;
        int start = builder.count();
        Point up = p(0, 1, 0);
        PATCHES.triangles((x, z, u, v) -> builder.vertex(p(x, 0, z), up, u, v, WATER, WHITE));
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
        // Extend the same continuous grid merge to the last few centimetres
        // as the near plane contracts. A normal .18 m plane leaves it closed.
        float filmAltitude = Math.max(altitude, 32 * (camera.near() - .09f));
        split = splitFactor(economical);
        count = 0;
        nearBank = false;
        float clearance = Math.max(0, Math.abs(eye.y()) - LakeWaves.SURFACE_BOUND);
        washRadiusSquared = (float) (BeachSurf.SHEET_RANGE * BeachSurf.SHEET_RANGE) - clearance * clearance;
        data.clear();
        PATCHES.select(eyeX, eyeZ, altitude, filmAltitude, split, this);
        if (count != 0) device.writeBuffer(instances, data.flip());
        System.arraycopy(view, 0, preparedView, 0, view.length);
        prepared = true;
        return count != 0;
    }

    @Override
    public int coverage(float x, float z, int level) {
        return footprint.coverage((int) x, (int) z, level);
    }

    @Override
    public boolean visible(float x, float z, float size) {
        bounds.min().set(x, -LakeWaves.SURFACE_BOUND, z);
        bounds.max().set(x + size, LakeWaves.SURFACE_BOUND, z + size);
        return frustum.isVisible(bounds, null);
    }

    @Override
    public void patch(float x, float z, float spacing, float height, float split, int coverage, float distanceSquared) {
        if (coverage == LakeFootprint.BANK && distanceSquared < washRadiusSquared) nearBank = true;
        data.putFloat(x).putFloat(spacing).putFloat(z).putFloat(height);
        data.putFloat(split).putFloat(coverage == LakeFootprint.OPEN ? 0 : 1);
        count++;
    }

    /** Whether a visible bank patch can blend with the live terrain in the last prepared view. */
    public boolean nearBank() {
        return nearBank;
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
