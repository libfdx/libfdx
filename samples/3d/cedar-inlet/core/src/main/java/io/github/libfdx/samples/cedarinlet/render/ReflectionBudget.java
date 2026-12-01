package io.github.libfdx.samples.cedarinlet.render;

/** Adjusts only reflected radiance. The visible surface and the scene retain their full resolution. */
public final class ReflectionBudget {
    private int samples, late, spare, spareWindows;
    private float target = 1, scale = 1;

    public float update(float seconds) {
        if (seconds <= 0 || seconds > .1f) return scale;
        samples++;
        if (seconds > .0174f) late++;
        // A display locked to 60 Hz can report a full interval even with ample GPU headroom.
        if (seconds < .017f) spare++;
        if (samples == 30) {
            if (late >= 2) {
                target = Math.max(.55f, target - .12f);
                spareWindows = 0;
            } else if (spare >= 27 && late == 0) {
                if (++spareWindows >= 4) {
                    target = Math.min(1, target + .06f);
                    spareWindows = 0;
                }
            } else {
                spareWindows = 0;
            }
            samples = late = spare = 0;
        }
        float step = seconds * .45f;
        scale += Math.clamp(target - scale, -step, step);
        return scale;
    }

}
