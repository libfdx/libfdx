package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.NorthShore;

/** Advect downstream along the surveyed bends. The lake joins both ends at the same level. */
final class RiverCurrent {
    // Cross-stream and longitudinal wave numbers, amplitude, angular frequency.
    // Oblique crests slip past one another, all with positive downstream travel.
    private static final float[][] BANDS = {
        {.37f, 1.17f, .044f, 1.58f},
        {-.58f, 1.79f, .026f, 2.12f},
        {.83f, 2.88f, .015f, 4.44f},
        {-1.28f, 4.60f, .011f, 6.02f},
        {2.22f, 6.9f, .006f, 10.71f}
    };

    private RiverCurrent() {
    }

    static void shaderConstants(StringBuilder source) {
        source.append("const RIVER_COUNT = ").append(BANDS.length).append(";\n");
        LakeWaves.appendBands(source, "RIVER_BANDS", BANDS);
    }

    // Feather the mouths in open water. The side transition lies under the
    // uplands, beyond the exposed banks on even the widest of the bends.
    static double weight(double x, double z) {
        if (x <= 202 || x >= 290 || z <= -407 || z >= -151) return 0;
        double u = x - NorthShore.channel(z);
        return BeachSurf.ramp(-407, -374, z) * (1 - BeachSurf.ramp(-182, -151, z))
                * (1 - BeachSurf.ramp(13, 24, Math.abs(u)));
    }

    // Match riverFlow and riverSurface in wind-waves.wgsl. Vary the distance
    // travelled per metre of Z, delay the banks and shear the short waves.
    static double height(double x, double z, double t) {
        double u = x - NorthShore.channel(z);
        double distance = z + .72 * Math.sin(.131 * z) + .36 * Math.sin(.29 * z) + .017 * u * u;
        double s = distance + .21 * Math.sin(.87 * u + .53 * distance - .64 * t)
                + .14 * Math.cos(1.21 * u - .79 * distance + .89 * t);
        double y = 0;
        for (int i = 0; i < BANDS.length; i++) {
            float[] w = BANDS[i];
            y += w[2] * Math.sin(w[0] * u + w[1] * s - w[3] * t + 2.39 * i);
        }
        return y;
    }

}
