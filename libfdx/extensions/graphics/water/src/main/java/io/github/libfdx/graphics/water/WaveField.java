package io.github.libfdx.graphics.water;

import java.util.Objects;

/**
 * Immutable travelling wave spectrum for XZ coordinates in metres and time in seconds. A
 * positive frequency travels along the wave vector. CPU queries share the same band order,
 * moving envelopes and crest shape as the generated WGSL. The host chooses the local frame,
 * fetch, currents and any shoreline blend. Share the field across threads with separate samples.
 */
public final class WaveField {
    /** Wave vector in radians per metre, nonnegative amplitude in metres and signed radians per second. */
    public record Band(float kx, float kz, float amplitude, float frequency) {
        public Band {
            if (!Float.isFinite(kx) || !Float.isFinite(kz) || !Float.isFinite(amplitude)
                    || amplitude < 0 || !Float.isFinite(frequency)) {
                throw new IllegalArgumentException("Invalid wave band");
            }
        }

        /** Deep water dispersion at Earth gravity. Angle in radians from +X toward +Z. */
        public static Band deepWater(double wavelength, double amplitude, double angle) {
            if (!(wavelength > 0) || !Double.isFinite(wavelength)) throw new IllegalArgumentException("Invalid wavelength");
            double k = 2 * Math.PI / wavelength;
            return new Band((float) (k * Math.cos(angle)), (float) (k * Math.sin(angle)),
                    (float) amplitude, (float) Math.sqrt(9.81 * k));
        }

    }

    /**
     * The envelope vector is a multiple of the band's along and cross components, alternating
     * cross direction. Speed is relative to phase speed, phaseStep is radians per band.
     * Mean and contrast scale amplitude, bend modulates phase, shape scales the second harmonic.
     */
    public record Groups(float along, float across, float speed, float phaseStep, float mean, float contrast,
            float bend, float shape) {
        public static final Groups NONE = new Groups(0, 0, 0, 0, 1, 0, 0, 0);

        public Groups {
            if (!Float.isFinite(along) || !Float.isFinite(across) || !Float.isFinite(speed)
                    || !Float.isFinite(phaseStep) || !Float.isFinite(mean) || !Float.isFinite(contrast)
                    || !Float.isFinite(bend) || !Float.isFinite(shape)) {
                throw new IllegalArgumentException("Invalid wave groups");
            }
        }

    }

    /** Caller-owned output. Slopes are dh/dx and dh/dz. Velocity is vertical dh/dt in m/s. */
    public static final class Sample {
        public double height, slopeX, slopeZ, velocity;
    }

    private final Band[] bands;
    private final Groups groups;
    private final double phaseStep, phaseSpread;
    private final float[] vectors;

    /** Band i starts at phase i * (phaseStep + i * phaseSpread) in radians. */
    public WaveField(Groups groups, double phaseStep, double phaseSpread, Band... bands) {
        if (bands.length == 0 || !Float.isFinite((float) phaseStep) || !Float.isFinite((float) phaseSpread)) {
            throw new IllegalArgumentException("Expected a nonempty spectrum with finite phase increments");
        }
        this.groups = Objects.requireNonNull(groups);
        this.phaseStep = phaseStep;
        this.phaseSpread = phaseSpread;
        this.bands = bands.clone();
        vectors = new float[4 * bands.length];
        for (int i = 0; i < bands.length; i++) {
            Band w = this.bands[i];
            float across = (i & 1) == 0 ? groups.across : -groups.across;
            vectors[4 * i] = groups.along * w.kx - across * w.kz;
            vectors[4 * i + 1] = groups.along * w.kz + across * w.kx;
            vectors[4 * i + 2] = groups.speed * groups.along * w.frequency;
            vectors[4 * i + 3] = groups.phaseStep * i;
        }
    }

    public int size() {
        return bands.length;
    }

    public Band band(int index) {
        return bands[index];
    }

    /** Absolute height bound before any caller-supplied exposure, offset or disturbance. */
    public double heightBound() {
        double bound = 0;
        for (Band w : bands) {
            bound += w.amplitude * (Math.abs((double) groups.mean) + Math.abs(groups.contrast))
                    * (1 + Math.abs(groups.shape) * .5);
        }
        return bound;
    }

    /** Height alone avoids evaluating the derivative of the crest. */
    public double height(double x, double z, double seconds) {
        return evaluate(x, z, seconds, null);
    }

    public void sample(double x, double z, double seconds, Sample out) {
        evaluate(x, z, seconds, Objects.requireNonNull(out));
    }

    private double evaluate(double x, double z, double seconds, Sample out) {
        double height = 0, sx = 0, sz = 0, velocity = 0;
        for (int i = 0; i < bands.length; i++) {
            Band w = bands[i];
            int j = 4 * i;
            double phase = w.kx * x + w.kz * z - w.frequency * seconds + i * (phaseStep + phaseSpread * i);
            if (groups == Groups.NONE) {
                height += w.amplitude * Math.sin(phase);
                if (out != null) {
                    double derivative = w.amplitude * Math.cos(phase);
                    sx += derivative * w.kx;
                    sz += derivative * w.kz;
                    velocity -= derivative * w.frequency;
                }
                continue;
            }
            double group = vectors[j] * x + vectors[j + 1] * z - vectors[j + 2] * seconds + vectors[j + 3];
            double sg = Math.sin(group), cg = Math.cos(group);
            double amplitude = w.amplitude * (groups.mean + groups.contrast * sg);
            phase += groups.bend * cg;
            double s = Math.sin(phase);
            double shape = s + groups.shape * (s * s - .5);
            height += amplitude * shape;
            if (out != null) {
                double derivative = amplitude * Math.cos(phase) * (1 + 2 * groups.shape * s);
                double modulation = w.amplitude * (double) groups.contrast * cg * shape - derivative * groups.bend * sg;
                sx += derivative * w.kx + modulation * vectors[j];
                sz += derivative * w.kz + modulation * vectors[j + 1];
                velocity -= derivative * w.frequency + modulation * vectors[j + 2];
            }
        }
        if (out != null) {
            out.height = height;
            out.slopeX = sx;
            out.slopeZ = sz;
            out.velocity = velocity;
        }
        return height;
    }

    /** A constant table for custom shader consumers that use their own coordinate transforms. */
    public String wgslBands(String name) {
        if (!name.matches("[A-Za-z_][A-Za-z_0-9]*")) throw new IllegalArgumentException("Invalid WGSL array name");
        var code = table(name);
        for (Band w : bands) append(code, w.kx, w.kz, w.amplitude, w.frequency);
        return code.append(");\n").toString();
    }

    private StringBuilder table(String name) {
        return new StringBuilder("const ").append(name).append(" = array<vec4f, ").append(size()).append(">(\n");
    }

    // Fixed-point literals keep the same compiled asset identity on the JVM and web.
    private static void append(StringBuilder code, float x, float z, float a, float b) {
        code.append("    vec4f(");
        literal(code, x);
        literal(code.append(", "), z);
        literal(code.append(", "), a);
        literal(code.append(", "), b);
        code.append("),\n");
    }

    private static void literal(StringBuilder code, float value) {
        // A JavaScript target can keep float expressions in double precision.
        // Round to the same binary32 value as the JVM before decimal rounding,
        // or a one-digit change invalidates the entire offline shader package.
        value = Float.intBitsToFloat(Float.floatToRawIntBits(value));
        double scaled = value * 1_000_000.;
        if (Math.abs(scaled) <= Integer.MAX_VALUE && (value == 0 || Math.abs(scaled) >= 1)) {
            code.append((int) Math.round(scaled)).append("e-6");
        } else {
            code.append(value);
        }
    }

    /**
     * WGSL for one spectrum, with band coefficients rounded to six decimal places. Call
     * sampleWaveField(position, seconds, fetch, spacing, dx, dy). Fetch is exposure followed
     * by its XZ derivatives. Mesh spacing and pixel footprint vectors in metres filter
     * unresolved waves into slope variance (xx, xz, zz). Use zero spacing and vectors for
     * point samples. Pass relative coordinates and a local clock to limit float phase drift.
     */
    public String wgsl() {
        return shaderHeader().append(SAMPLE_START)
                .append("    for(var i=0;i<WAVE_COUNT;i++){\n")
                .append(BAND).append("    }\n").append(SAMPLE_END).toString();
    }

    /**
     * Same sampleWaveField interface and filtering as {@link #wgsl()}, with a constant index
     * per band in accumulation order. This lets GPU compilers specialize the projections of
     * short spectra even when they leave a loop intact. Prefer the loop for large spectra
     * where inlining each call can increase compilation time and shader size.
     */
    public String wgslUnrolled() {
        var code = shaderHeader().append("""
                fn addWaveBand(sum:WaveSurface,p:vec2f,t:f32,spacing:f32,dx:vec2f,dy:vec2f,i:i32)->WaveSurface {
                        var wave=sum;
                """).append(BAND).append("        return wave;\n}\n").append(SAMPLE_START);
        for (int i = 0; i < size(); i++) {
            code.append("    wave=addWaveBand(wave,p,t,spacing,dx,dy,").append(i).append(");\n");
        }
        return code.append(SAMPLE_END).toString();
    }

    private StringBuilder shaderHeader() {
        var code = new StringBuilder("const WAVE_COUNT = ").append(size()).append(";\n")
                .append(wgslBands("WAVE_BANDS")).append(table("WAVE_GROUPS"));
        for (int i = 0; i < vectors.length; i += 4) {
            append(code, vectors[i], vectors[i + 1], vectors[i + 2], vectors[i + 3]);
        }
        code.append(");\nconst WAVE_PHASE_STEP = ").append((float) phaseStep)
                .append(";\nconst WAVE_PHASE_SPREAD = ").append((float) phaseSpread)
                .append(";\nconst GROUP_MEAN = ").append(groups.mean)
                .append(";\nconst GROUP_CONTRAST = ").append(groups.contrast)
                .append(";\nconst CREST_BEND = ").append(groups.bend)
                .append(";\nconst CREST_SHAPE = ").append(groups.shape).append(";\n");
        // Average the joint change in amplitude and direction over an unresolved group.
        final int samples = 32;
        double coherence = 0, power = 0;
        for (int i = 0; i < samples; i++) {
            double phase = 2 * Math.PI * i / samples;
            double amplitude = groups.mean + groups.contrast * Math.sin(phase);
            double bend = groups.bend * Math.sin(phase);
            double along = 1 - groups.along * bend, across = groups.across * bend;
            power += amplitude * amplitude * (along * along + across * across);
            coherence += Math.cos(groups.bend * Math.cos(phase));
        }
        code.append("const GROUP_POWER = ");
        literal(code, (float) (power / samples));
        code.append(";\nconst GROUP_COHERENCE = ");
        literal(code, (float) (coherence / samples));
        return code.append(";\n").append(SURFACE);
    }

    private static final String SURFACE = """
            // Symmetric matrix of the unresolved slopes, ordered xx, xz, zz.
            fn waveMoment(k:vec2f)->vec3f {return k.xxy*k.xyy;}
            struct WaveSurface { height:f32, slope:vec2f, velocity:f32, variance:vec3f };

            """;

    private static final String SAMPLE_START = """
            // The mesh supplies its pitch; the fragment stage supplies the projected pixel axes.
            // Filter the crest's second harmonic independently so its sharper edge cannot alias at a distance.
            fn sampleWaveField(p:vec2f,t:f32,fetch:vec3f,spacing:f32,dx:vec2f,dy:vec2f)->WaveSurface {
                var wave:WaveSurface;
            """;

    private static final String BAND = """
                    let band=WAVE_BANDS[i];
                    let g=WAVE_GROUPS[i];
                    let group=dot(g.xy,p)-g.z*t+g.w;
                    // The group can cross the long axis of a grazing pixel even
                    // when the crest itself still runs along that axis.
                    let groupSpan=length(vec2f(dot(g.xy,dx),dot(g.xy,dy)));
                    let resolve=1.-smoothstep(0.54,2.56,groupSpan);
                    let sg=sin(group)*resolve;let cg=cos(group)*resolve;
                    let amplitude=band.z*(GROUP_MEAN+GROUP_CONTRAST*sg);
                    let bend=CREST_BEND*sg;
                    let k=band.xy-bend*g.xy;
                    let span=max(spacing*length(k),length(vec2f(dot(k,dx),dot(k,dy))));
                    let retained=(1.-smoothstep(.70,3.0,span))*mix(GROUP_COHERENCE,1.,resolve);
                    let harmonic=(1.-smoothstep(.70,3.0,2.*span))*resolve;
                    if(retained>0.){
                        let phase=dot(band.xy,p)-band.w*t+f32(i)*(WAVE_PHASE_STEP+WAVE_PHASE_SPREAD*f32(i))+CREST_BEND*cg;
                        let s=sin(phase);
                        let shape=retained*s+CREST_SHAPE*harmonic*(s*s-.5);
                        let derivative=amplitude*cos(phase)*(retained+2.*CREST_SHAPE*harmonic*s);
                        let envelopeSlope=band.z*GROUP_CONTRAST*cg*shape;
                        wave.height+=amplitude*shape;
                        wave.slope+=derivative*k+envelopeSlope*g.xy;
                        wave.velocity-=derivative*(band.w-bend*g.z)+envelopeSlope*g.z;
                    }
                    // A subpixel envelope still carries energy, but unresolved
                    // amplitude and crest direction must average out together.
                    let mean=GROUP_POWER*band.z*band.z*waveMoment(band.xy);
                    let power=mix(mean,amplitude*amplitude*waveMoment(k),resolve);
                    wave.variance+=.5*power*((1.-retained*retained)+CREST_SHAPE*CREST_SHAPE*(1.-harmonic*harmonic));
            """;

    private static final String SAMPLE_END = """
                wave.slope=wave.slope*fetch.x+wave.height*fetch.yz;
                wave.height*=fetch.x;
                wave.velocity*=fetch.x;
                wave.variance*=fetch.x*fetch.x;
                return wave;
            }
            """;
}
