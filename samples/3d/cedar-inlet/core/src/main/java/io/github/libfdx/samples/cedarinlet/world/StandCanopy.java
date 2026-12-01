package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.TextureDescriptor;
import io.github.libfdx.graphics.TextureFilter;
import java.nio.ByteBuffer;

/** World-space sky visibility beneath the inlet's planted crowns, sampled every four metres. */
final class StandCanopy {
    static final int SIDE = 256, METRES = 4;
    private final float[] depth = new float[SIDE * SIDE];
    private final float[] roots = new float[depth.length], heights = new float[depth.length];

    void add(SceneryMesh.Point root, float height) {
        float x = root.x() / METRES + SIDE * .5f - .5f;
        float z = root.z() / METRES + SIDE * .5f - .5f;
        // Oblique skylight also passes through crowns beside the receiving point.
        float reach = .8f * height / METRES;
        int left = Math.max(0, (int) Math.ceil(x - reach));
        int right = Math.min(SIDE - 1, (int) Math.floor(x + reach));
        int bottom = Math.min(SIDE - 1, (int) Math.floor(z + reach));
        for (int row = Math.max(0, (int) Math.ceil(z - reach)); row <= bottom; row++) {
            for (int col = left; col <= right; col++) {
                float dx = col - x, dz = row - z;
                float weight = Math.max(0, 1 - (dx * dx + dz * dz) / (reach * reach));
                float opacity = .64f * weight * weight * weight;
                int i = row * SIDE + col;
                depth[i] += opacity;
                roots[i] += opacity * root.y();
                heights[i] += opacity * height;
            }
        }
    }

    ByteBuffer pixels() {
        ByteBuffer data = ByteBuffer.allocateDirect(depth.length * 4);
        for (int i = 0; i < depth.length; i++) {
            float weight = depth[i];
            data.put((byte) Math.round(255 * Math.exp(-weight)));
            data.put(weight == 0 ? 0 : unorm((roots[i] / weight + 16) / 128));
            data.put(weight == 0 ? 0 : unorm(heights[i] / weight / 48));
            data.put((byte) 255);
        }
        return data.flip();
    }

    private static byte unorm(float value) {
        return (byte) Math.round(255 * Math.clamp(value, 0f, 1f));
    }

    Texture upload(GraphicsDevice device) {
        Texture texture = device.createTexture(TextureDescriptor.rgba8("Inlet canopy sky visibility", SIDE, SIDE)
                .filter(TextureFilter.LINEAR));
        try {
            device.writeTexture(texture, pixels());
            return texture;
        } catch (RuntimeException | Error failure) {
            texture.dispose();
            throw failure;
        }
    }

}
