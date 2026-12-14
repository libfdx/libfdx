package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.samples.cedarinlet.world.CedarModels;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.VegetationWind;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Three silhouette-preserving meshes per species, instanced with the same articulated pose in every pass. */
final class BirdRenderer implements Disposable {
    private static final int LEVELS = 3, STRIDE = 24;
    private static final BirdSpecies[] SPECIES = BirdSpecies.values();
    private final SceneryMesh.Indexed[] meshes = new SceneryMesh.Indexed[SPECIES.length * LEVELS];
    private final Buffer[] instances = new Buffer[meshes.length];
    private final ByteBuffer[] poses = new ByteBuffer[meshes.length];
    private final int[] counts = new int[meshes.length];

    private int prepared;
    private boolean disposed;

    boolean prepareNext(GraphicsDevice device, SceneryMesh mesh, CedarModels library, int population) {
        int k = prepared, level = k % LEVELS, first = mesh.count();
        var species = SPECIES[k / LEVELS];
        library.append(mesh, species.model, level);
        mesh.compactModel(first);
        meshes[k] = mesh.extractLevel(device, first, level);
        instances[k] = device.createBuffer(BufferDescriptor.vertex(species.name(), population * STRIDE));
        poses[k] = ByteBuffer.allocateDirect(population * STRIDE).order(ByteOrder.nativeOrder());
        return ++prepared == meshes.length;
    }

    static int level(double pixels, int previous) {
        if (pixels >= (previous == 0 ? 80 : 102)) return 0;
        return pixels >= (previous <= 1 ? 13 : 17) ? 1 : 2;
    }

    void put(Camera camera, float focal, int index, Wildlife.Animal a, double opacity, double time) {
        BirdSpecies species = BirdSpecies.member(index);
        var eye = camera.position();
        double dx = a.x - eye.x(), dz = a.z - eye.z(),
               dy = Math.min(Math.abs(a.y - eye.y()), Math.abs(a.y + eye.y()));
        double pixels =
                species.wingspan() * a.size * focal / Math.sqrt(Math.max(.001, dx * dx + dy * dy + dz * dz));
        a.birdLevel = level(pixels, a.birdLevel);
        ByteBuffer data = poses[species.ordinal() * LEVELS + a.birdLevel];
        double tau = 2 * Math.PI;
        int heading = (int) Math.round((a.bearing / tau - Math.floor(a.bearing / tau)) * 4096) & 4095;
        int pitch = quantize(.5 + a.pitch / 2.6, 1023), bank = quantize(.5 + a.bank / 2.4, 255);
        int phase = (int) Math.round(a.phase / tau * 1024) & 1023;
        int motion = phase | quantize(a.fold, 127) << 10 | quantize(a.beat, 63) << 17;
        int fade = quantize(1 - opacity, 63);
        double sway = 0;
        if (a.windBend > 0) {
            double range = Math.clamp((Math.hypot(dx, dz) - 70) / 85, 0., 1.);
            sway = a.windBend * (1 - range * range * (3 - 2 * range)) * VegetationWind.pressure(a.x, a.z, time);
        }
        data.putFloat((float) (a.x + VegetationWind.EAST * sway))
                .putFloat((float) a.y)
                .putFloat((float) (a.z + VegetationWind.NORTH * sway))
                .putFloat((float) (8 * species.scale * a.size + 2 * (fade + 64 * bank)))
                .putFloat(heading | pitch << 12)
                .putFloat(motion);
    }

    private static int quantize(double value, int steps) {
        return (int) Math.round(Math.clamp(value, 0., 1.) * steps);
    }

    void upload(GraphicsDevice device) {
        for (int k = 0; k < poses.length; k++) {
            ByteBuffer b = poses[k];
            b.flip();
            counts[k] = b.remaining() / STRIDE;
            if (counts[k] > 0) device.writeBuffer(instances[k], b);
            b.clear();
        }
    }

    void draw(RenderPass pass) {
        for (int k = 0; k < meshes.length; k++)
            if (counts[k] > 0) meshes[k].draw(pass, instances[k], counts[k]);
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        for (var mesh : meshes) if (mesh != null) mesh.dispose();
        for (var buffer : instances) if (buffer != null) buffer.dispose();
        disposed = true;
    }

}
