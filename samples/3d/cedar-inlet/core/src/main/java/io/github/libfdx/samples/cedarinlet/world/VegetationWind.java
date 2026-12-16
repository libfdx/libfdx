package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.environment.WindField;

/** Travelling gusts in lake coordinates. Branch perches and the vertex shaders sample the same field. */
public final class VegetationWind {
    public static final double EAST = .94, NORTH = .34;
    public static final WindField FIELD = new WindField(EAST, NORTH, .32, 1,
            new WindField.Band(.104, .046, 1.18, .34),
            new WindField.Band(.031, -.061, .52, .23),
            new WindField.Band(.221, .093, 2.07, .11));

    private VegetationWind() {
    }

    public static double pressure(double x, double z, double seconds) {
        return FIELD.pressure(x, z, seconds);
    }

    static double bend(double height, double level, double reach) {
        double h = Math.clamp(level / height, 0., 1.);
        double metres = .044 * height * h * h + .073 * Math.max(0., reach - .018 * height) * h;
        return Math.round(metres * 128) / 128.;
    }

    public static String shaderSource() {
        return FIELD.wgsl("windPressure", "scene.wind");
    }

}
