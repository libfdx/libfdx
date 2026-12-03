package io.github.libfdx.samples.cedarinlet.boating;

/** Wave vectors, amplitudes and deep-water angular frequencies, shared with the lake shader. */
public final class LakeWaves {
    private static final float[][] spectrum = {
        // Close wavelengths travelling at slightly different speeds form moving groups.
        // Long fetch along the inlet, shorter oblique wind sea and a weak returning swell.
        band(36.5, .138, .78), band(24.6, .148, .99), band(17.1, .112, .61),
        band(12.8, .088, 1.27), band(8.4, .070, 1.10), band(5.15, .052, 1.54),
        band(14.3, .064, -1.86), band(3.55, .036, -.34), band(2.35, .025, .88)
    };
    public static final int COUNT = spectrum.length;
    private static final float[][] groups = waveGroups();
    private static final float LEE_SWELL = .40f, COVE_ACROSS = 85f, COVE_ALONG = 185f;
    static final float GROUP_MEAN = .94f, GROUP_CONTRAST = .47f, CREST_BEND = 1.4f, CREST_SHAPE = .34f;
    /** Conservative vertical extent of the wind surface plus the signed, one-metre wake field. */
    public static final float SURFACE_BOUND = surfaceBound();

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
            float across = (i & 1) == 0 ? .34f : -.34f;
            result[i] = new float[] {.17f * w[0] - across * w[1], .17f * w[1] + across * w[0],
                    .085f * w[3], 1.73f * i};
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
        return source.append("const LEE_SWELL = ").append(LEE_SWELL)
                .append(";\nconst COVE_EXTENT = vec2f(").append(COVE_ACROSS).append(", ")
                .append(COVE_ALONG).append(");\nconst GROUP_MEAN = ").append(GROUP_MEAN)
                .append(";\nconst GROUP_CONTRAST = ").append(GROUP_CONTRAST)
                .append(";\nconst CREST_BEND = ").append(CREST_BEND)
                .append(";\nconst CREST_SHAPE = ").append(CREST_SHAPE)
                .append(";\nconst WATER_HEIGHT_BOUND = ").append((int) Math.ceil(SURFACE_BOUND * 10000.)).append("e-4;\n").toString();
    }

    private static void appendBands(StringBuilder source, String name, float[][] bands) {
        source.append("const ").append(name).append(" = array<vec4f, WAVE_COUNT>(\n");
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

    static double height(double x, double z, double time) {
        double y = 0;
        for (int i = 0; i < COUNT; i++) {
            float[] w = spectrum[i], g = groups[i];
            double group = g[0] * x + g[1] * z - g[2] * time + g[3];
            double amplitude = w[2] * (GROUP_MEAN + GROUP_CONTRAST * Math.sin(group));
            double phase = w[0] * x + w[1] * z - w[3] * time + i * (2.40 + .47 * i) + CREST_BEND * Math.cos(group);
            double s = Math.sin(phase);
            y += amplitude * (s + CREST_SHAPE * (s*s - .5));
        }
        return y * exposure(x, z);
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

        public void reset() {
            initialized = false;
        }

        public void update(double end, double dt, Canoe boat) {
            double sn = Math.sin(boat.yaw), cs = Math.cos(boat.yaw), length = 1.82, beam = .45;
            int n = Math.max(1, (int) Math.ceil(dt * 90));
            double step = dt / n;
            for (int i = 1; i <= n; i++) {
                double t = end - (n - i) * step;
                double bow = height(boat.x + sn * length, boat.z + cs * length, t),
                        stern = height(boat.x - sn * length, boat.z - cs * length, t);
                double port = height(boat.x - cs * beam, boat.z + sn * beam, t),
                        starboard = height(boat.x + cs * beam, boat.z - sn * beam, t);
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
