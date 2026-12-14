package io.github.libfdx.samples.cedarinlet.render;

/** Adapts foliage in Balanced mode. Browser frame intervals may include a display refresh wait. */
public final class SceneBudget {
    private static final float DESKTOP_FRAME = 1f / 120;
    private final boolean browser;
    private int width, height, tier, frames, late, fast, spare;

    public SceneBudget(boolean browser) {
        this.browser = browser;
    }

    boolean late(float seconds) {
        return seconds > (browser ? .0174f : DESKTOP_FRAME * 1.08f);
    }

    boolean spare(float seconds) {
        return seconds < (browser ? .017f : DESKTOP_FRAME * .88f);
    }

    public float scale(int w, int h, float elapsed) {
        if (w != width || h != height) {
            width = w;
            height = h;
            tier = Math.clamp((int) Math.floor(12 * Math.sqrt(1_300_000. / ((double) w * h))), 6, 12);
            frames = late = fast = spare = 0;
        }
        if (elapsed > 0 && elapsed < .5f) {
            frames++;
            if (late(elapsed)) late++;
            if (spare(elapsed)) fast++;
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
