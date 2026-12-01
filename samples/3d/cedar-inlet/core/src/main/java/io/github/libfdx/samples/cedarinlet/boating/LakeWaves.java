package io.github.libfdx.samples.cedarinlet.boating;

/** Wave vectors, amplitudes and deep-water angular frequencies, shared with the lake shader. */
public final class LakeWaves {
    private static final float[][] spectrum = {
        // Close wavelengths travelling at slightly different speeds form moving groups.
        // Long fetch along the inlet, shorter oblique wind sea and a weak returning swell.
        band(22.8, .068, .74), band(18.3, .083, .91), band(15.6, .052, .60),
        band(11.9, .047, 1.29), band(9.4, .032, 1.07), band(7.1, .019, 1.55),
        band(12.7, .030, -1.81), band(5.8, .014, -.36), band(3.85, .009, .96)
    };
    public static final int COUNT = spectrum.length;
    private static final float LEE_SWELL = .16f, COVE_ACROSS = 125f, COVE_ALONG = 310f;

    public static float[] parameters(int i) {
        return spectrum[i];
    }

    // The spectrum is constant for the life of the lake. Keep it out of the full shoreline
    // shader's per-draw uniform block and use the exact same float values as hull buoyancy.
    public static String shaderConstants() {
        var source = new StringBuilder("const WAVE_COUNT = ").append(COUNT).append(";\n")
                .append("const WAVE_BANDS = array<vec4f, WAVE_COUNT>(\n");
        for (float[] band : spectrum) {
            source.append("    vec4f(").append(band[0]).append(", ").append(band[1])
                    .append(", ").append(band[2]).append(", ").append(band[3]).append("),\n");
        }
        return source.append(");\nconst LEE_SWELL = ").append(LEE_SWELL)
                .append(";\nconst COVE_EXTENT = vec2f(").append(COVE_ACROSS).append(", ")
                .append(COVE_ALONG).append(");\n").toString();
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
            float[] w = spectrum[i];
            y += w[2] * Math.sin(w[0] * x + w[1] * z - w[3] * time + i * (2.40 + .47 * i));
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
