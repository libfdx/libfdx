package io.github.libfdx.samples.cedarinlet.world;

/** A stand of tussocks. All levels share the same roots, outward growth and tip heights. */
final class GrassBlades {
    static final int MATERIAL = 46, LEVELS = 5;
    static final double RADIUS = 3.15;
    // Interleaved metres on the supporting triangle. The first crowns are scattered across the stand.
    static final double[] ROOTS = {-.62,.46, 1.28,.77, -1.33,-.87, .51,-1.49, -.20,1.77,
            2.04,-.24, .24,.19, -1.86,.60, .73,1.59, -.49,-1.69, 1.63,-.97, -.90,1.20,
            -.14,-.65, -.99,-.09, .66,-.67};

    private GrassBlades() {}

}
