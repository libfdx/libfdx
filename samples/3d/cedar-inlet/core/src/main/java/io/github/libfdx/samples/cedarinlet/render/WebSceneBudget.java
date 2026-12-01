package io.github.libfdx.samples.cedarinlet.render;

/** Tracks browser frame pressure for foliage detail in Balanced quality. */
public final class WebSceneBudget {
    private int width, height, tier, frames, late, fast, spare;

    public float scale(int w, int h, float elapsed) {
        if (w != width || h != height) {
            width = w;
            height = h;
            tier = Math.clamp((int) Math.floor(12 * Math.sqrt(1_300_000. / ((double) w * h))), 6, 12);
            frames = late = fast = spare = 0;
        }
        if (elapsed > 0 && elapsed < .5f) {
            frames++;
            if (elapsed > .0173f) late++;
            if (elapsed < .0128f) fast++;
            if (frames == 60) {
                if (late >= 5) {
                    tier = Math.max(6, tier - 1);
                    spare = 0;
                } else if (fast > 55 && late == 0) {
                    if (++spare >= 18) {
                        tier = Math.min(12, tier + 1);
                        spare = 0;
                    }
                } else {
                    spare = 0;
                }
                frames = fast = late = 0;
            }
        }
        return tier / 12f;
    }

}
