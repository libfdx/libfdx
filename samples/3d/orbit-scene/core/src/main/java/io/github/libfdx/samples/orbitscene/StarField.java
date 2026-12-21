package io.github.libfdx.samples.orbitscene;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.effect.BillboardRenderer3D;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Compact light sources extracted from the same photographic sky as the diffuse Milky Way. */
final class StarField {
    private static final int STRIDE = 7;
    private final float[] stars;

    StarField(byte[] catalog, Matrix4 skyRotation) {
        ByteBuffer input = ByteBuffer.wrap(catalog).order(ByteOrder.BIG_ENDIAN);
        // Each entry stores longitude and colatitude as unsigned shorts, then contrast and RGB as bytes.
        stars = new float[catalog.length / 8 * STRIDE];
        for (int i = 0; i < stars.length; i += STRIDE) {
            double longitude = ((input.getShort() & 65535) / 65536.0 - .5) * 2 * Math.PI;
            double colatitude = (input.getShort() & 65535) / 65536.0 * Math.PI;
            float x = (float) (Math.cos(longitude) * Math.sin(colatitude));
            float y = (float) Math.cos(colatitude);
            float z = (float) (-Math.sin(longitude) * Math.sin(colatitude));
            for (int row = 0; row < 3; row++) {
                stars[i + row] = skyRotation.get(row, 0) * x + skyRotation.get(row, 1) * y + skyRotation.get(row, 2) * z;
            }
            stars[i + 3] = (float) Math.sqrt((input.get() & 255) / 255f);
            float red = input.get() & 255, green = input.get() & 255, blue = input.get() & 255;
            float peak = Math.max(1, Math.max(red, Math.max(green, blue)));
            stars[i + 4] = .38f + .62f * red / peak;
            stars[i + 5] = .38f + .62f * green / peak;
            stars[i + 6] = .38f + .62f * blue / peak;
        }
    }

    void draw(Camera camera, BillboardRenderer3D batch, Texture glow) {
        float distance = 36;
        float tangent = (float) Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        float aspect = camera.viewportWidth() / camera.viewportHeight();
        float minDot = 1f / (float) Math.sqrt(1 + tangent * tangent * (1 + aspect * aspect)) - .002f;
        float pixel = distance * tangent * 2 / camera.viewportHeight();
        Vector3 eye = camera.position(), forward = camera.direction();
        for (int i = 0; i < stars.length; i += STRIDE) {
            float x = stars[i], y = stars[i + 1], z = stars[i + 2];
            float depth = x * forward.x() + y * forward.y() + z * forward.z();
            if (depth < minDot) continue;
            float strength = stars[i + 3];
            float width = (1.65f + 4.25f * strength) * depth * pixel;
            batch.color(stars[i + 4], stars[i + 5], stars[i + 6], strength);
            batch.draw(glow, camera, eye.x() + distance * x, eye.y() + distance * y, eye.z() + distance * z, width, width);
        }
    }

}
