package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;

/** Keeps the lakebed sampling grid fixed in the world as the survey follows the camera. */
final class LakeBedSurvey {
    private final float texel;
    private float gridX, gridZ;
    float x, z;
    boolean ready;
    private boolean detailed;

    LakeBedSurvey(int radius) {
        texel = 2f * radius / LakeWaves.BED_SIZE;
    }

    boolean moved(float nextX, float nextZ, float margin) {
        return Math.abs(nextX - gridX) > margin || Math.abs(nextZ - gridZ) > margin;
    }

    // Delay a routine redraw during a shadow update. The close tile extends
    // 13.5 m from its snapped center. Keep the full 6 m footprint and the
    // linear filter inside that tile, even if the camera takes a large step.
    boolean captureLocal(float eyeX, float eyeY, float eyeZ, boolean busy) {
        boolean close = Math.abs(eyeY) < LakeWaves.BED_DETAIL_RANGE;
        if (ready && (!close || detailed) && !moved(eyeX, eyeZ, busy ? 7 : 6)) return false;
        capture(Math.round(eyeX / 8) * 8, Math.round(eyeZ / 8) * 8);
        detailed = close;
        return true;
    }

    boolean detailed() {
        return detailed;
    }

    void capture(float nextX, float nextZ) {
        // Keep the original 8 m and 64 m scheduling grids. Neither interval
        // spans a whole number of texels in the corresponding depth map.
        gridX = nextX;
        gridZ = nextZ;
        x = Math.round(nextX / texel) * texel;
        z = Math.round(nextZ / texel) * texel;
        ready = true;
    }

}
