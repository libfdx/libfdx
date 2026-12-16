package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** Placement, glazing and motion constraints shared with the authored landing and canoe. */
public final class Boathouse {
    static final double X = -9.0, Z = -7.30, YAW = 1.32;
    public static final String PORCH_DEPTH = "structures/porch-depth.png";
    public static final Point LANTERN = world(-7.821, 3.168, -3.716);
    public static final Point FLUE_MOUTH = world(-8.65, 7.48, -6.225);

    private Boathouse() {}

    static void perches(BirdPerches perches) {
        for (double z : new double[] {-10.15, -8.3, -5.75, -3.88}) {
            perches.add(BirdPerches.Kind.ROOF, world(-7, 6.87, z), Math.sin(YAW), Math.cos(YAW));
        }
        for (double x : new double[] {Landing.PIER_X + .15, Landing.PIER_X + Landing.PIER_WIDTH - .15}) {
            for (int k = 0; k < 4; k++) {
                double z = Landing.PIER_Z + .18 + k * (Landing.PIER_LENGTH - .36) / 3;
                perches.add(BirdPerches.Kind.POST, p(x, Landing.DECK + (k % 3 == 0 ? .36 : .18), z),
                        .82, k < 2 ? -.57 : .57);
            }
        }
    }

    record Opening(double x, double z, double x1, double z1) {}

    // Sash centres in the cabin's local frame, just inside the milk-painted stops.
    static final Opening[] WINDOWS = {
        new Opening(-6.13, -4, -4.88, -4),
        new Opening(-10, -5.54, -10, -4.59),
        new Opening(-10, -8.95, -10, -7.70),
        new Opening(-4, -5.05, -4, -6.35),
        new Opening(-4, -7.35, -4, -8.65)
    };
    static final double SILL = Landing.PORCH_Y + .97, LINTEL = Landing.PORCH_Y + 2.13;

    static void glazing(SceneryMesh mesh, int material) {
        for (int i = 0; i < WINDOWS.length; i++) {
            Opening w = WINDOWS[i];
            Warehouse.sash(mesh, material, i + 1, world(w.x, SILL, w.z), world(w.x1, LINTEL, w.z1), 3, 2);
        }
    }

    public static Point world(double x, double y, double z) {
        double dx = x + 7, dz = z + 7.2;
        return p(
                X + Math.cos(YAW) * dx + Math.sin(YAW) * dz,
                y,
                Z - Math.sin(YAW) * dx + Math.cos(YAW) * dz);
    }

    public static double breadth(double t) {
        return t <= 0 || t >= 1 ? 0 : Math.pow(Math.sin(Math.PI * t), .77);
    }

    public static double sheer(double t) {
        return .47 + .25 * Math.pow(Math.abs(2 * t - 1), 3);
    }

}
