package io.github.libfdx.samples.cedarinlet.world;

/** Travelling gusts in lake coordinates. Branch perches and the vertex shaders sample the same field. */
public final class VegetationWind {
    public static final double EAST = .94, NORTH = .34;
    private static final double[][] WAVES = {
        {.104, .046, 1.18, .34}, {.031, -.061, .52, .23}, {.221, .093, 2.07, .11}
    };

    private VegetationWind() {}

    public static double pressure(double x, double z, double seconds) {
        double load = .32;
        for (double[] wave : WAVES)
            load += wave[3] * Math.sin(wave[0] * x + wave[1] * z - wave[2] * seconds);
        return load;
    }

    static double bend(double height, double level, double reach) {
        double h = Math.clamp(level / height, 0., 1.);
        double metres = .044 * height * h * h + .073 * Math.max(0., reach - .018 * height) * h;
        return Math.round(metres * 128) / 128.;
    }

    public static String shaderSource() {
        var code = new StringBuilder("const WIND_AXIS=vec2f(" + EAST + "," + NORTH + ");\n"
                + "fn windPressure(p:vec2f,t:f32)->f32 {return .32");
        for (double[] wave : WAVES)
            code.append('+').append(wave[3]).append("*sin(dot(p,vec2f(").append(wave[0]).append(',')
                    .append(wave[1]).append("))-t*").append(wave[2]).append(')');
        return code.append(";}\n").toString();
    }

}
