package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;

/** Wave vectors, amplitudes and deep-water angular frequencies, shared with the lake shader. */
public final class LakeWaves {
    private static final float[][] spectrum = {
        // Keep the total transport along the inlet but spread the three long
        // swells across the fetch. These are the last waves resolved in flight.
        band(36.5, .133, .69), band(25.6, .145, 1.43), band(19.8, .109, .24),
        band(12.8, .088, 1.27), band(8.4, .070, 1.10), band(5.15, .052, 1.54),
        band(14.3, .064, -1.86), band(3.55, .036, -.34), band(2.35, .025, .88)
    };
    public static final int COUNT = spectrum.length;
    private static final float ALONG = .17f, ACROSS = .34f;
    private static final float[][] groups = waveGroups();
    private static final float LEE_SWELL = .40f, COVE_ACROSS = 85f, COVE_ALONG = 185f;
    static final float GROUP_MEAN = .94f, GROUP_CONTRAST = .47f, CREST_BEND = 1.4f, CREST_SHAPE = .34f;
    /** Conservative vertical extent of the wind surface plus the signed, one-metre wake field. */
    public static final float SURFACE_BOUND = surfaceBound();
    /** Square bathymetry tiles, with world-space radii in metres. */
    public static final int BED_SIZE = 1024, LOCAL_BED_RADIUS = 54, BASIN_BED_RADIUS = 640;
    /** The second local tile has four times the linear resolution, fading out six metres from the eye. */
    public static final int BED_DETAIL_SCALE = 4, BED_DETAIL_RANGE = 6;
    /** Leave room within the basin bed chart for recentring and refracted ray travel. */
    public static final int BED_RANGE = 448;

    private static float surfaceBound() {
        float bound = 1.01f;
        for (float[] band : spectrum) bound += band[2] * (GROUP_MEAN + GROUP_CONTRAST) * (1 + CREST_SHAPE * .5f);
        return bound;
    }

    // The envelope crosses the crest obliquely and travels downwind at half the phase speed.
    private static float[][] waveGroups() {
        float[][] result = new float[COUNT][];
        for (int i = 0; i < COUNT; i++) {
            float[] w = spectrum[i];
            float across = (i & 1) == 0 ? ACROSS : -ACROSS;
            result[i] = new float[] {ALONG * w[0] - across * w[1], ALONG * w[1] + across * w[0],
                    .5f * ALONG * w[3], 1.73f * i};
        }
        return result;
    }

    public static float[] parameters(int i) {
        return spectrum[i];
    }

    // Emit the simulation spectrum to six decimal places. Fixed-point literals give
    // the offline compiler and the browser the same source despite intermediate float rounding.
    public static String shaderConstants() {
        var source = new StringBuilder("const WAVE_COUNT = ").append(COUNT).append(";\n");
        appendBands(source, "WAVE_BANDS", spectrum);
        appendBands(source, "WAVE_GROUPS", groups);
        appendGroupFilter(source);
        RiverCurrent.shaderConstants(source);
        return source.append("const PIER = vec4f(").append(Landing.PIER_X).append(", ")
                .append(Landing.PIER_Z).append(", ").append(Landing.PIER_WIDTH).append(", ")
                .append(Landing.PIER_LENGTH).append(");\n")
                .append("const RAMP_Z = ").append(Landing.WALK_Z).append(";\n")
                .append("const SURF_FREQUENCY = ").append(BeachSurf.FREQUENCY)
                .append(";\nconst SAND_DRY_SECONDS = ").append(BeachSurf.DRY_SECONDS)
                .append(";\nconst SHEET_RANGE = ").append(BeachSurf.SHEET_RANGE)
                .append(";\nconst LEE_SWELL = ").append(LEE_SWELL)
                .append(";\nconst COVE_EXTENT = vec2f(").append(COVE_ACROSS).append(", ")
                .append(COVE_ALONG).append(");\nconst GROUP_MEAN = ").append(GROUP_MEAN)
                .append(";\nconst GROUP_CONTRAST = ").append(GROUP_CONTRAST)
                .append(";\nconst CREST_BEND = ").append(CREST_BEND)
                .append(";\nconst CREST_SHAPE = ").append(CREST_SHAPE)
                .append(";\nconst LOCAL_BED_RADIUS = ").append(LOCAL_BED_RADIUS).append(".0")
                .append(";\nconst BED_DETAIL_SCALE = ").append(BED_DETAIL_SCALE).append(".0")
                .append(";\nconst BED_DETAIL_RANGE = ").append(BED_DETAIL_RANGE).append(".0")
                .append(";\nconst BASIN_BED_RADIUS = ").append(BASIN_BED_RADIUS).append(".0")
                .append(";\nconst BED_RANGE = ").append(BED_RANGE).append(".0")
                .append(";\nconst WATER_HEIGHT_BOUND = ").append((int) Math.ceil(SURFACE_BOUND * 10000.)).append("e-4;\n").toString();
    }

    // Integrate one period when generating the shader. The crest direction
    // and amplitude change together. Averaging them separately would give
    // the wrong roughness when a pixel spans an entire wave group.
    private static void appendGroupFilter(StringBuilder source) {
        final int samples = 32;
        double coherence = 0, power = 0;
        for (int i = 0; i < samples; i++) {
            double phase = 2 * Math.PI * i / samples;
            double amplitude = GROUP_MEAN + GROUP_CONTRAST * Math.sin(phase);
            double bend = CREST_BEND * Math.sin(phase);
            double along = 1 - ALONG * bend, across = ACROSS * bend;
            power += amplitude * amplitude * (along * along + across * across);
            coherence += Math.cos(CREST_BEND * Math.cos(phase));
        }
        source.append("const GROUP_POWER = ").append((int) Math.round(power * 1e6 / samples)).append("e-6;\n")
                .append("const GROUP_COHERENCE = ").append((int) Math.round(coherence * 1e6 / samples)).append("e-6;\n");
    }

    static void appendBands(StringBuilder source, String name, float[][] bands) {
        source.append("const ").append(name).append(" = array<vec4f, ").append(bands.length).append(">(\n");
        for (float[] band : bands) {
            source.append("    vec4f(");
            for (int i = 0; i < band.length; i++) {
                if (i > 0) source.append(", ");
                source.append((int) Math.round(band[i] * 1_000_000.)).append("e-6");
            }
            source.append("),\n");
        }
        source.append(");\n");
    }

    private static float[] band(double length, double amplitude, double angle) {
        double k = 2 * Math.PI / length;
        return new float[] {
            (float) (k * Math.cos(angle)),
            (float) (k * Math.sin(angle)),
            (float) amplitude,
            (float) Math.sqrt(9.81 * k)
        };
    }

    /** Undisturbed surface in metres at the given world position and time in seconds, excluding the canoe wake. */
    public static double height(double x, double z, double time) {
        return height(x, z, time, null);
    }

    /**
     * Blend across the moving waterline over the eye's near plane. Exclude dry land,
     * the inside of the terrain and positions beyond the bathymetric survey.
     * Pass a null wake when the canoe simulation is disabled.
     */
    public static float immersion(double x, double y, double z, double time, LakeTerrain lake, CanoeWake wake) {
        return immersion(clearance(x, y, z, time, lake, wake));
    }

    /** Signed eye height over the moving surface or positive infinity outside the wave envelope. */
    public static double clearance(double x, double y, double z, double time, LakeTerrain lake, CanoeWake wake) {
        if (y > SURFACE_BOUND + .5) return Double.POSITIVE_INFINITY;
        double floor = lake.plantingHeight(x, z);
        if (floor <= -1000 || y < floor) return Double.POSITIVE_INFINITY;
        double level = height(x, z, time, lake) + (wake == null ? 0 : wake.height(x, z));
        return floor < level ? y - level : Double.POSITIVE_INFINITY;
    }

    /** Underwater fraction for a signed clearance in metres. */
    public static float immersion(double clearance) {
        return (float) BeachSurf.ramp(-.14, .14, -clearance);
    }

    /** Includes waves refracted towards the loaded island contours. */
    public static double height(double x, double z, double time, LakeTerrain lake) {
        double current = RiverCurrent.weight(x, z);
        if (current >= 1) return RiverCurrent.height(x, z, time);
        double coast = BeachSurf.weight(x, z);
        if (coast >= 1) return BeachSurf.height(x, z, time);
        double y = 0;
        for (int i = 0; i < COUNT; i++) {
            float[] w = spectrum[i], g = groups[i];
            double group = g[0] * x + g[1] * z - g[2] * time + g[3];
            double amplitude = w[2] * (GROUP_MEAN + GROUP_CONTRAST * Math.sin(group));
            double phase = w[0] * x + w[1] * z - w[3] * time + i * (2.40 + .47 * i) + CREST_BEND * Math.cos(group);
            double s = Math.sin(phase);
            y += amplitude * (s + CREST_SHAPE * (s*s - .5));
        }
        y *= exposure(x, z);
        if (current > 0) y += current * (RiverCurrent.height(x, z, time) - y);
        if (coast > 0) y += coast * (BeachSurf.height(x, z, time) - y);
        if (lake == null) return y;
        double d = lake.distanceToBank(x, z);
        if (d >= 8 || d <= -2) return y;
        // Match bankSurface in shore.wgsl. The shallows shorten the wavelength.
        // The lee of the pier and the shallow sand beach have their own wave climates.
        double shelter = .32 + .68 * BeachSurf.ramp(9, 625, x * x + z * z);
        double shoal = 1 - BeachSurf.ramp(1.72, 3.70, lake.waveDepth(x, z));
        if (shoal <= 0) return y;
        double weight = (1 - current) * (1 - coast) * shelter * shoal
                * BeachSurf.ramp(-2, -.45, d) * (1 - BeachSurf.ramp(3.3, 8, d));
        // Project the incident wind onto the same metre-scale gradient as
        // the bank chart. The downwind side of a point receives less energy.
        double dx = lake.distanceToBank(x + 1, z) - lake.distanceToBank(x - 1, z);
        double dz = lake.distanceToBank(x, z + 1) - lake.distanceToBank(x, z - 1);
        double exposure = .52 + .48 * BeachSurf.ramp(-.86, .72, -.5 * (.62 * dx + .78 * dz));
        double set = .213 * time - .041 * x - .052 * z;
        double cross = .137 * time + .065 * x - .039 * z;
        double incoming = 1.93 * time - .184 * x - .232 * z + 1.19 * packet(set, 0) + .78 * packet(cross, 16);
        double phase = incoming + .91 * d + .42 * Math.atan(.92 * d)
                + .58 * Math.sin(.36 * x + .42 * z - .69 * time)
                + .22 * Math.sin(.87 * x - .58 * z + .73 * time);
        double c = Math.cos(phase);
        double lip = .5 + .5 * Math.cos(phase + .42 * Math.sin(phase) - .24 * (1 - c));
        double group = .716 + .197 * Math.cos(.26 * x - .38 * z + .91 * time) + .152 * packet(set, 16);
        double chop = .053 * Math.sin(2.81 * x + 3.73 * z + 2.46 * time);
        double crest = group * (.287 + .113 * BeachSurf.ramp(.05, 1.7, d) + chop) * lip * lip * lip * lip;
        double backwash = .03 * Math.sin(1.7 * d - incoming - .23 * time);
        return y + weight * (exposure * (.106 * c - .069 + crest + backwash) - .45 * y);
    }

    // Two independent lanes for arrival and energy. The bounded derivative
    // keeps crests advancing even through the longest lull. Match wavePacket
    // in wind-waves.wgsl, including the wrapping 32-bit product.
    static double packet(double u, int shift) {
        int i = (int) Math.floor(u);
        double f = u - i;
        int a = knot(i, shift), b = knot(i + 1, shift);
        return (a + (b - a) * f * f * (3 - 2 * f)) * (2. / 65535) - 1;
    }

    private static int knot(int i, int shift) {
        int h = i * 0x9e3779b9 + 0x6d2b79f5;
        h = (h ^ (h >>> 16)) * 0x7feb352d;
        return ((h ^ (h >>> 15)) >>> shift) & 65535;
    }

    // The headland shelters the landing. The full fetch of the open basin
    // gradually restores the incident swell as a boat leaves the cove.
    static double exposure(double x, double z) {
        double u = x / COVE_ACROSS, v = z / COVE_ALONG;
        double t = Math.min(1., u*u + v*v);
        return LEE_SWELL + (1 - LEE_SWELL) * t*t*(3 - 2*t);
    }

    public static final class Hull {
        public float heave, heel, trim;
        private double vy, vHeel, vTrim;
        private boolean initialized;

        /** Vertical velocity in metres per second at the centre of the hull. */
        public float heaveRate() {
            return (float) vy;
        }

        /** Change in crosswise waterline slope per second. */
        public float heelRate() {
            return (float) vHeel;
        }

        /** Change in lengthwise waterline slope per second. */
        public float trimRate() {
            return (float) vTrim;
        }

        public void reset() {
            initialized = false;
        }

        public void update(double end, double dt, Canoe boat) {
            update(end, dt, boat, null);
        }

        public void update(double end, double dt, Canoe boat, LakeTerrain lake) {
            double sn = Math.sin(boat.yaw), cs = Math.cos(boat.yaw), length = 1.82, beam = .45;
            int n = Math.max(1, (int) Math.ceil(dt * 90));
            double step = dt / n;
            for (int i = 1; i <= n; i++) {
                double t = end - (n - i) * step;
                double bow = height(boat.x + sn * length, boat.z + cs * length, t, lake),
                        stern = height(boat.x - sn * length, boat.z - cs * length, t, lake);
                double port = height(boat.x - cs * beam, boat.z + sn * beam, t, lake),
                        starboard = height(boat.x + cs * beam, boat.z - sn * beam, t, lake);
                double level = (bow + stern + port + starboard) * .25,
                        roll = (starboard - port) / (2 * beam) - boat.turn * .035,
                        pitch = (bow - stern) / (2 * length);
                if (!initialized) {
                    heave = (float) level;
                    heel = (float) roll;
                    trim = (float) pitch;
                    vy = vHeel = vTrim = 0;
                    initialized = true;
                }
                vy += (58 * (level - heave) - 10 * vy) * step;
                vHeel += (43 * (roll - heel) - 8.5 * vHeel) * step;
                vTrim += (39 * (pitch - trim) - 8 * vTrim) * step;
                heave += vy * step;
                heel += vHeel * step;
                trim += vTrim * step;
            }
        }

    }

}
