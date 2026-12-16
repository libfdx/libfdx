package io.github.libfdx.samples.cedarinlet.boating;

/** Metres from the gently curved strand, positive out to sea. Also evaluated by wind-waves.wgsl. */
public final class BeachSurf {
    static final double FREQUENCY = 1.38;
    /** Maximum viewing distance for the thin transparent film over the rendered ground. */
    public static final double SHEET_RANGE = 48.;
    /** Seconds to drain a fully saturated patch of exposed sand. */
    public static final double DRY_SECONDS = 6.5;

    private BeachSurf() {}

    public static double tideLine(double x) {
        return -184 - 10 * Math.cos((x - 38) * .054) + 2.1 * Math.sin(.152 * x) + .64 * Math.sin(.39 * x);
    }

    static double ramp(double a, double b, double x) {
        double u = Math.clamp((x - a) / (b - a), 0., 1.);
        return u * u * (3 - 2 * u);
    }

    /** True when the camera could see the transparent wash within its draw range. */
    public static boolean nearSand(double x, double y, double z) {
        return Math.abs(y) < SHEET_RANGE + LakeWaves.SURFACE_BOUND && inCove(x, z, SHEET_RANGE);
    }

    private static boolean inCove(double x, double z, double margin) {
        return x > -6 - margin && x < 100 + margin && z > -219 - margin && z < -128 + margin;
    }

    static double weight(double x, double z) {
        if (!inCove(x, z, 0)) return 0;
        double d = z - tideLine(x);
        return ramp(-6, 14, x) * (1 - ramp(76, 100, x)) * ramp(-18, -6, d) * (1 - ramp(21, 40, d));
    }

    static double arrival(double x, double t) {
        // The incident wave crosses the strand obliquely. Wave groups trail
        // the faster crests, so even the quiet intervals move along the beach.
        return FREQUENCY * t - .117 * (x - 38) + 1.24 * LakeWaves.packet(.161 * t - .041 * x + 1.90, 0)
                + .49 * Math.sin(.178 * x - .31 * t) + .26 * Math.sin(.39 * x + .43 * t)
                + .11 * Math.sin(.81 * x - .54 * t) + .065 * Math.sin(1.69 * x + 1.22 * t);
    }

    // Increasing wave number in shallow water compresses the wave train and slows the front.
    static double travel(double d) {
        return .417 * d + 1.04 * Math.atan(.28 * d);
    }

    private static double travelSlope(double d) {
        return .417 + .2912 / (1 + .0784 * d * d);
    }

    // Differentiate the continuous phase at the lip. Sampling breaker() across
    // the wrap between successive waves would turn the spray along the beach.
    static double frontSlope(double x, double d, double time) {
        double along = (arrival(x + .2, time) - arrival(x - .2, time)) / .4;
        return (tideLine(x + .2) - tideLine(x - .2)) / .4 - along / travelSlope(d);
    }

    static double frontSpeed(double x, double d, double time, double slope) {
        double rate = (arrival(x, time + .04) - arrival(x, time - .04)) / .08;
        return rate / (travelSlope(d) * Math.sqrt(1 + slope * slope));
    }

    /** Distance to the rising lip. Invert the monotone travel time, one front per alongshore sample. */
    static double breaker(double x, double t) {
        double low = travel(3.0);
        double a = arrival(x, t) + .18;
        double target = 2 * Math.PI * Math.ceil((low + a) / (2 * Math.PI)) - a;
        double d = (target - 1.13) / .417;
        for (int i = 0; i < 2; ++i) {
            d -= (travel(d) - target) / travelSlope(d);
        }
        return d;
    }

    static double strength(double x, double t) {
        return .80 + .19 * LakeWaves.packet(.161 * t - .041 * x + 1.90, 16)
                + .16 * Math.sin(.23 * x - .46 * t) + .09 * Math.cos(.56 * x + .37 * t);
    }

    static double height(double x, double z, double t) {
        double d = z - tideLine(x);
        double a = arrival(x, t);
        double strength = strength(x, t);
        // Behind the collapse the thin film advances up the face, then drains back
        // down it. Keep its slope shallower than the sand so it stays connected.
        double wash = .038 + (.104 + .116 * strength) * Math.cos(a + .105 * d)
                + .026 * Math.sin(.93 * x + .94 * t);
        if (d <= 1.2) return wash;
        double phase = a + travel(d);
        double breaker = 1 - ramp(13, 25, d);
        double front = phase + breaker * (.57 * Math.sin(phase) - .31 * (1 - Math.cos(phase)));
        double lip = .5 + .5 * Math.cos(front);
        lip *= lip;
        double chop = .085 * Math.sin(3.42 * x + .71 * d + 2.47 * t)
                + .051 * Math.sin(7.35 * x - 1.18 * d - 3.57 * t);
        double swell = strength * (.155 * Math.cos(phase) - .111 + (.33 + (.39 + chop) * breaker) * lip * lip);
        return wash + ramp(1.2, 8.6, d) * (swell - wash);
    }

}
