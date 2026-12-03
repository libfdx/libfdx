package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Keeps a close animal in full detail while distant members of the same species use the smaller mesh. */
final class AnimalInstances implements Disposable {
    final SceneryMesh.DistanceModel model;
    private final Buffer[] transforms = new Buffer[2];
    private final ByteBuffer[] records = new ByteBuffer[2];
    private final int[] counts = new int[2];

    AnimalInstances(GraphicsDevice device, SceneryMesh.DistanceModel model, String label, int capacity) {
        this.model = model;
        for (int i = 0; i < 2; i++) {
            records[i] = ByteBuffer.allocateDirect(capacity * 24).order(ByteOrder.nativeOrder());
            transforms[i] = device.createBuffer(BufferDescriptor.vertex(label, capacity * 24));
        }
    }

    void put(boolean distant, double x, double y, double z, double scale, double c, double s) {
        records[distant ? 1 : 0].putFloat((float) x).putFloat((float) y).putFloat((float) z)
                .putFloat((float) scale).putFloat((float) c).putFloat((float) s);
    }

    void upload(GraphicsDevice device) {
        for (int i = 0; i < 2; i++) {
            ByteBuffer data = records[i];
            data.flip();
            counts[i] = data.remaining() / 24;
            if (counts[i] > 0) device.writeBuffer(transforms[i], data);
            data.clear();
        }
    }

    void draw(RenderPass pass) {
        for (int i = 0; i < 2; i++) model.draw(pass, transforms[i], counts[i], i == 1);
    }

    @Override
    public boolean isDisposed() {
        return model.isDisposed();
    }

    @Override
    public void dispose() {
        model.dispose();
        for (Buffer buffer : transforms) buffer.dispose();
    }

}
