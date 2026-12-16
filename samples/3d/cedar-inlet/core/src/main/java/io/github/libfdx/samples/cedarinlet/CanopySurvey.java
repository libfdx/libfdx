package io.github.libfdx.samples.cedarinlet;

/** World coordinates of the two surveys sharing the irradiance and woodland air atlas. */
final class CanopySurvey {
    static final int WIDTH = 8 * 96, HEIGHT = 6 * 96;
    private static final float FADE_SECONDS = .4f;
    int page;
    float x, y, z;
    float previousX, previousY, previousZ, previousWeight;
    boolean ready, dirty;
    private float fade;

    void invalidate() {
        ready = false;
        previousWeight = 0;
    }

    boolean pending(float nextX, float nextZ) {
        return dirty || x != nextX || z != nextZ;
    }

    void capture(float nextX, float ground, float nextZ) {
        // A new sky or a jump across the inlet cannot use the previous lighting.
        // Floor streaming at the same centre can update the active page in place.
        if (!ready) {
            fade = 1;
            previousWeight = 0;
        } else if (nextX != x || nextZ != z) {
            previousX = x;
            previousY = y;
            previousZ = z;
            page = 1 - page;
            boolean adjacent = Math.abs(nextX - x) <= 16 && Math.abs(nextZ - z) <= 16;
            fade = adjacent ? 0 : 1;
            previousWeight = 1 - fade;
        }
        x = nextX;
        z = nextZ;
        // The 16 slices span 30 metres. Keep common slices at the same elevations.
        y = 2 * Math.round(ground * .5f);
        ready = true;
        dirty = false;
    }

    void advance(float seconds) {
        if (fade >= 1 || !ready || seconds <= 0) return;
        fade = Math.min(1, fade + seconds / FADE_SECONDS);
        previousWeight = 1 - fade * fade * (3 - 2 * fade);
    }

}
