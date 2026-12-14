package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;

/** Keep the line of sight to the canoe clear while turning alongside the bank. */
public final class ChaseCamera {
    private float arm = Float.POSITIVE_INFINITY;

    public void reset() {
        arm = Float.POSITIVE_INFINITY;
    }

    public void follow(Camera camera, LakeTerrain lake, float dt, float x, float y, float z,
            float forwardX, float forwardZ, float pitch, float range) {
        float horizontal = (float) Math.cos(pitch), rise = (float) Math.sin(pitch);
        // Sweep a near-plane-sized footprint along the requested camera arm.
        // Lifting the distant end over a close post used to amplify its height by
        // the ratio of the arm length to the distance from the canoe to that post.
        int samples = Math.max(1, (int) Math.ceil(range * horizontal / .22f));
        float clear = range;
        for (int i = 1; i <= samples; i++) {
            float distance = range * i / samples;
            float behind = distance * horizontal;
            if (lake.paddleSurface(x - forwardX * behind, z - forwardZ * behind, .16) + .32
                    > y + rise * distance) {
                clear = Math.max(1.5f, range * (i - 1) / samples);
                break;
            }
        }
        // Retract before clipping. Ease out so narrow obstacles do not chatter.
        if (arm >= clear) arm = clear;
        else arm += (clear - arm) * (float) (1 - Math.exp(-7 * dt));
        float camX = x - forwardX * horizontal * arm;
        float camZ = z - forwardZ * horizontal * arm;
        float camY = Math.max(y + rise * arm, (float) lake.paddleSurface(camX, camZ, .16) + .32f);
        camera.position(camX, camY, camZ)
                .up(0, 1, 0)
                .lookAt(x + forwardX * 1.55f, y, z + forwardZ * 1.55f)
                .update();
    }

}
