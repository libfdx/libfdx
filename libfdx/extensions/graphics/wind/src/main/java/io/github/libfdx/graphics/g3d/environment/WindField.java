package io.github.libfdx.graphics.g3d.environment;

import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import java.util.Objects;

/**
 * Immutable superposition of travelling gusts shared by CPU simulation and WGSL. Coordinates are
 * world XZ and time is in seconds. Pressure is signed and dimensionless. Multiply by the supplied
 * axis (preserved as given) and an object's own response to obtain a displacement or velocity.
 * The axis describes the response direction. Each wave vector separately controls propagation.
 *
 * <p>For a shader, declare a uniform member {@code wind: array<vec4f,N>} using
 * {@link #vectorCount()} for N. Append {@code field.wgsl("gust", "params.wind")} to the source
 * and call {@code params.wind[0].xy * gust(position.xz, seconds)}. Upload on initialization or
 * change using {@link #write} and a cached {@link Parameters} binding. Fields with the same band count share a shader, including calm
 * intervals (zero strength). Use a nearby origin for long runs or large worlds.</p>
 */
public final class WindField {
    /** Wave vector in radians per world unit, frequency in radians per second, phase in radians. */
    public record Band(double kx, double kz, double frequency, double amplitude, double phase) {
        public Band {
            finite(kx);
            finite(kz);
            finite(frequency);
            finite(amplitude);
            finite(phase);
        }

        public Band(double kx, double kz, double frequency, double amplitude) {
            this(kx, kz, frequency, amplitude, 0);
        }

        private double angle(double x, double z, double seconds) {
            return kx * x + kz * z - frequency * seconds + phase;
        }

    }

    private final double axisX, axisZ, baseline, strength;
    private final Band[] bands;

    public WindField(double axisX, double axisZ, double baseline, double strength, Band... bands) {
        this.axisX = finite(axisX);
        this.axisZ = finite(axisZ);
        this.baseline = finite(baseline);
        this.strength = finite(strength);
        this.bands = bands.clone();
        for (Band band : this.bands) Objects.requireNonNull(band, "band");
    }

    public double axisX() {
        return axisX;
    }

    public double axisZ() {
        return axisZ;
    }

    public double pressure(double x, double z, double seconds) {
        double load = baseline;
        for (Band band : bands) load += band.amplitude * Math.sin(band.angle(x, z, seconds));
        return strength * load;
    }

    public int vectorCount() {
        return 1 + bands.length + (bands.length + 3) / 4;
    }

    /** Resolve once for each shader layout. The binding owns no resources and may be shared. */
    public static final class Parameters {
        private final ShaderParameterHandle[] vectors;

        public Parameters(ShaderParameterHandle array) {
            int count = Math.toIntExact(array.valueType().arrayCount());
            if (count < 1) throw new IllegalArgumentException("Expected a fixed wind array");
            vectors = new ShaderParameterHandle[count];
            for (int i = 0; i < count; i++) vectors[i] = array.element(i);
        }

    }

    /**
     * Writes into a borrowed block using a binding from its layout. The first vector holds
     * axis XZ, baseline and strength. Next come (kx, kz, frequency, amplitude) per band, then
     * rebased phases packed four per vector. Supply shader coordinates and time relative to this
     * origin. CPU queries continue to take absolute coordinates. Use zeroes for absolute GPU inputs.
     */
    public void write(ShaderParameterBlock block, Parameters parameters,
            double originX, double originZ, double originSeconds) {
        var array = parameters.vectors;
        if (array.length != vectorCount()) {
            throw new IllegalArgumentException("Expected " + vectorCount() + " wind vectors");
        }
        if (!Double.isFinite(originX) || !Double.isFinite(originZ) || !Double.isFinite(originSeconds)) {
            throw new IllegalArgumentException("Invalid wind origin");
        }
        block.setFloat4(array[0], (float) axisX, (float) axisZ, (float) baseline, (float) strength);
        for (int i = 0; i < bands.length; i++) {
            Band b = bands[i];
            block.setFloat4(array[1 + i], (float) b.kx, (float) b.kz, (float) b.frequency, (float) b.amplitude);
        }
        for (int i = 0; i < bands.length; i += 4) {
            block.setFloat4(array[1 + bands.length + i / 4],
                    phase(i, originX, originZ, originSeconds), phase(i + 1, originX, originZ, originSeconds),
                    phase(i + 2, originX, originZ, originSeconds), phase(i + 3, originX, originZ, originSeconds));
        }
    }

    private float phase(int i, double x, double z, double t) {
        return i < bands.length ? (float) (bands[i].angle(x, z, t) % (2 * Math.PI)) : 0;
    }

    /** Generates a pressure function at shader assembly time. Use a WGSL identifier and a dotted member path. */
    public String wgsl(String function, String uniform) {
        if (!function.matches("[A-Za-z_][A-Za-z_0-9]*")
                || !uniform.matches("[A-Za-z_][A-Za-z_0-9]*(\\.[A-Za-z_][A-Za-z_0-9]*)*")) {
            throw new IllegalArgumentException("Invalid WGSL identifier or uniform path");
        }
        var code = new StringBuilder("fn ").append(function).append("(p:vec2f,t:f32)->f32 {\n")
                .append("    var load = ").append(uniform).append("[0].z;\n");
        for (int i = 0; i < bands.length; i++) {
            code.append("    let b").append(i).append(" = ").append(uniform).append('[').append(i + 1).append("];\n")
                    .append("    load += b").append(i).append(".w*sin(dot(p,b").append(i).append(".xy)-t*b")
                    .append(i).append(".z+").append(uniform).append('[').append(1 + bands.length + i / 4)
                    .append("].").append("xyzw".charAt(i % 4)).append(");\n");
        }
        return code.append("    return load*").append(uniform).append("[0].w;\n}\n").toString();
    }

    private static double finite(double value) {
        if (!Float.isFinite((float) value)) throw new IllegalArgumentException("Expected finite wind parameter");
        return value;
    }

}
