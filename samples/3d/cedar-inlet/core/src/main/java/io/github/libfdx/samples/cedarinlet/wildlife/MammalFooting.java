package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.ModelGeometry;
import java.nio.ByteBuffer;

import static io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals.HABITAT_COUNT;

/** Four pad centres per pose, extracted once from the same atlas used by the skinning pass. */
final class MammalFooting {
    static final int CLIP = 24;
    static final int FEET = 4;
    private static final int FULL_DISTANCE = 32, FADE_DISTANCE = 48;
    private static final int ROW_BYTES = 6 * 1024 * 4;
    private final float[][] pads = new float[2][2 * CLIP * FEET * 3];
    private final ShaderParameterHandle[] bodies = new ShaderParameterHandle[HABITAT_COUNT];
    private final ShaderParameterHandle[] paws = new ShaderParameterHandle[FEET * HABITAT_COUNT];
    private final ShaderParameterHandle[] motion = new ShaderParameterHandle[HABITAT_COUNT];
    private final ShaderParameterHandle[] slopes = new ShaderParameterHandle[(HABITAT_COUNT + 1) / 2];
    private final boolean[] active = new boolean[HABITAT_COUNT];
    private ShaderParameterHandle bounds;

    void bind(ShaderParameterLayout layout) {
        bounds = layout.requireHandle("mammalBounds");
        // Clear all unoccupied slots on the first write to a new block.
        java.util.Arrays.fill(active, true);
        for (int i = 0; i < slopes.length; i++) slopes[i] = layout.requireHandle("mammalSlopes").element(i);
        for (int i = 0; i < motion.length; i++) motion[i] = layout.requireHandle("mammalMotion").element(i);
        for (int i = 0; i < bodies.length; i++) bodies[i] = layout.requireHandle("mammalBodies").element(i);
        for (int i = 0; i < paws.length; i++) paws[i] = layout.requireHandle("mammalPads").element(i);
    }

    private static float coordinate(ByteBuffer pixels, int frame, int vertex, int channel) {
        int i = frame * ROW_BYTES + vertex * 8 + channel;
        return (((pixels.get(i) & 255) << 8) | (pixels.get(i + 4) & 255)) / 16384f - 2;
    }

    int[] prepare(int species, ModelGeometry model, ByteBuffer atlas) {
        var gait = model.triangles.attribute("_GAIT", 1);
        // Split in the standing pose. A forepaw can swing behind the chest while walking.
        // Restrict the 48-pose reduction to vertices on the four soles.
        var sole = new byte[ROW_BYTES / 8];
        var weights = new int[sole.length];
        for (int i = 0; i < model.triangles.cornerCount(); i++) {
            int id = (int) gait.get(model.triangles.index(i), 0);
            if (weights[id] != 0) continue;
            float y = coordinate(atlas, CLIP, id, 1);
            float z = coordinate(atlas, CLIP, id, 2);
            int foot = (coordinate(atlas, CLIP, id, 0) < 0 ? 0 : 1) + (z < 0 ? 2 : 0);
            if (y < .116f) sole[id] = (byte) (foot + 1);
            // The upper two bits select a leg. Fade to the original pose below the shoulder.
            float blend = Math.clamp((y - .116f) / (species == 0 ? .276f : .204f), 0, 1);
            float influence = species != 0 && z < -.506f ? 0 : 1 - blend * blend * (3 - 2 * blend);
            weights[id] = ((foot << 6 | Math.round(63 * influence)) << 16) | id;
        }
        var ids = new int[sole.length];
        float[] track = pads[species];
        for (int foot = 0; foot < FEET; foot++) {
            int size = 0;
            for (int id = 0; id < sole.length; id++) {
                if (sole[id] == foot + 1) ids[size++] = id;
            }
            if (size == 0) throw new IllegalArgumentException("Missing mammal paw in gait atlas");
            for (int f = 0; f < 2 * CLIP; f++) {
                int start = (f * FEET + foot) * 3;
                float bottom = 2;
                for (int i = 0; i < size; i++) {
                    int id = ids[i];
                    bottom = Math.min(bottom, coordinate(atlas, f, id, 1));
                }
                float x = 0, z = 0, count = 0;
                for (int i = 0; i < size; i++) {
                    int id = ids[i];
                    if (coordinate(atlas, f, id, 1) > bottom + .025f) continue;
                    x += coordinate(atlas, f, id, 0);
                    z += coordinate(atlas, f, id, 2);
                    count++;
                }
                track[start] = x / count;
                track[start + 1] = bottom;
                track[start + 2] = z / count;
            }
        }
        return weights;
    }

    private static float sample(float[] track, int offset, float walk, float rest, float gait) {
        int a = (int) walk % CLIP, b = (a + 1) % CLIP;
        int c = (int) rest % CLIP, d = (c + 1) % CLIP;
        float p = track[offset + a * 12], q = track[offset + b * 12];
        float r = track[offset + (CLIP + c) * 12], s = track[offset + (CLIP + d) * 12];
        float moving = p + (q - p) * (walk - (int) walk);
        float resting = r + (s - r) * (rest - (int) rest);
        return resting + (moving - resting) * gait;
    }

    static float idle(ShoreMammals.Animal a, float time) {
        // The bear breathes throughout its idle loop. The wolf's first pose stands,
        // the next four settle onto the ground and the later poses rise and stretch.
        return a.bear ? (time * (.21f + .05f * (float) a.size) + (float) a.size) % 1
                : (float) (a.rest * 4 / CLIP);
    }

    void update(ShaderParameterBlock block, ShoreMammals herd, Camera camera, LakeTerrain lake, float time) {
        float x0 = 1e6f, z0 = 1e6f, x1 = -1e6f, z1 = -1e6f;
        if (herd != null) {
            for (int i = 0; i < slopes.length; i++) {
                var first = herd.animals[2 * i];
                var second = herd.animals[Math.min(2 * i + 1, herd.animals.length - 1)];
                block.setFloat4(slopes[i], (float) first.slopeX, (float) first.slopeZ,
                        (float) second.slopeX, (float) second.slopeZ);
            }

            for (int i = 0; i < herd.animals.length; i++) {
                var a = herd.animals[i];
                block.setFloat4(motion[i], (float) a.phase, (float) a.gait, idle(a, time), (float) a.pivot);
                double dx = a.x - camera.position().x(), dz = a.z - camera.position().z();
                double dy = a.footY - camera.position().y();
                double range = dx * dx + dy * dy + dz * dz;
                if (!a.placed || range > FADE_DISTANCE * FADE_DISTANCE) {
                    if (!active[i]) continue;
                    active[i] = false;
                    block.setFloat4(bodies[i], 0, 0, 0, 0);
                    for (int j = 0; j < FEET; j++) block.setFloat4(paws[i * FEET + j], 0, 0, 0, 0);
                    continue;
                }
                active[i] = true;
                // The shadow fades at 23 m. Keep the actual pad height precise
                // farther out, while several centimetres still span a pixel.
                if (range < 26 * 26) {
                    float x = (float) a.x, z = (float) a.z;
                    x0 = Math.min(x0, x - 2);
                    x1 = Math.max(x1, x + 2);
                    z0 = Math.min(z0, z - 2);
                    z1 = Math.max(z1, z + 2);
                }
                solve(block, i, a, lake, time, supportWeight(Math.sqrt(range)));
            }
        }
        block.setFloat4(bounds, x0, z0, x1, z1);
    }

    static float supportWeight(double range) {
        double t = Math.clamp((FADE_DISTANCE - range) / (FADE_DISTANCE - FULL_DISTANCE), 0, 1);
        return (float) (t * t * (3 - 2 * t));
    }

    private void solve(ShaderParameterBlock block, int id, ShoreMammals.Animal a, LakeTerrain lake, float time, float factor) {
        float[] track = pads[a.bear ? 0 : 1];
        float gait = (float) a.gait;
        float walk = (float) a.phase * CLIP;
        float rest = idle(a, time) * CLIP;
        double s = Math.sin(a.heading), c = Math.cos(a.heading), sx = a.slopeX, sz = a.slopeZ;
        // Match the terrain-aligned orthonormal basis in shore.wgsl, including side slope.
        double pitch = s * sx + c * sz;
        double f = a.size / Math.sqrt(1 + pitch * pitch);
        double up = a.size / Math.sqrt(1 + sx * sx + sz * sz);
        double right = up * f / a.size;
        double radius = (a.bear ? 1.58 : 1) * a.size;
        block.setFloat4(bodies[id], (float) a.x, (float) a.z, (float) (s / radius), (float) (c / radius));
        for (int leg = 0; leg < FEET; leg++) {
            float x = sample(track, leg * 3, walk, rest, gait);
            float y = sample(track, leg * 3 + 1, walk, rest, gait);
            float z = sample(track, leg * 3 + 2, walk, rest, gait);
            double step = (a.phase + (leg % 2 == 0 ? 0 : .5) + (leg < 2 ? 0 : .25)) % 1;
            double u = Math.clamp((step - .58) / .42, 0, 1);
            double arc = a.pivot * (.29 - step + u * u * (3 - 2 * u));
            double shift = Math.clamp(z, -.4, .4) * arc;
            x += shift;
            double wx = a.x + (c + sz * pitch) * right * x - sx * up * y + s * f * z;
            double wy = a.footY + (sx * c - sz * s) * right * x + up * y + pitch * f * z;
            double wz = a.z - (sx * pitch + s) * right * x - sz * up * y + c * f * z;
            float gap = (float) (wy - lake.plantingHeight(wx, wz));
            // Keep the authored swing. Let the pad compress a few mm into soft soil.
            float swing = (float) (Math.abs(a.pivot) * u * u * (1 - u) * (1 - u) * .94 * a.size);
            float target = Math.max(0, (float) ((y - .005) * a.size)) - .008f + swing;
            float lift = factor * Math.clamp(target - gap, -.08f, .08f);
            block.setFloat4(paws[id * FEET + leg], (float) wx, (float) wz, gap + lift, lift);
        }
    }

}
