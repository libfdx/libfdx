package io.github.libfdx.samples.cedarinlet.render;

/** Adjusts only reflected radiance. The visible surface and the scene retain their full resolution. */
public final class ReflectionBudget {
    private int samples, late, spare, spareWindows;
    private float target = 1, scale = 1;

    /** Performance mode can refresh early when the next frame also needs a new distant view. */
    public static double lakeLifetime(float frameSeconds, double untilRefresh) {
        // Allow for frame jitter when forecasting the next frame. Never advance
        // the deadline by more than half an interval, even after a long stall.
        double interval = .066;
        double lead = Math.min(interval * .5, frameSeconds * 1.17);
        return untilRefresh > 0 && untilRefresh <= lead ? interval - lead : interval;
    }

    /** Weight of the planar capture for a Performance view, given metres above water and unit view direction Y. */
    public static float lakeWeight(float altitude, float forwardY) {
        // At near-normal incidence water only reflects about two percent. A high
        // overhead view sees mostly the sky in that lobe. Cross-fade both axes
        // so banking down or climbing through the treetops never switches abruptly.
        float height = Math.clamp((altitude - 15) / 23, 0f, 1f);
        float tilt = Math.clamp((-forwardY - .42f) / .32f, 0f, 1f);
        return 1 - height * height * (3 - 2 * height) * (tilt * tilt * (3 - 2 * tilt));
    }

    public float update(float seconds, SceneBudget budget) {
        if (seconds <= 0 || seconds > .1f) return scale;
        samples++;
        if (budget.late(seconds)) late++;
        if (budget.spare(seconds)) spare++;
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
