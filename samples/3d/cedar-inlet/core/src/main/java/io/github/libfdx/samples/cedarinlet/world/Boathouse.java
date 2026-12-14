package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** Placement, glazing and motion constraints shared with the authored landing and canoe. */
public final class Boathouse {
    static final double X = -9.0, Z = -7.30, YAW = 1.32;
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

    static void glazing(SceneryMesh mesh, int material) {
        // Sash centres in the cabin's local frame, just inside the milk-painted stops.
        sash(mesh, material, 1, -6.13, -4, -4.88, -4);
        sash(mesh, material, 2, -10, -5.54, -10, -4.59);
        sash(mesh, material, 3, -10, -8.95, -10, -7.70);
        sash(mesh, material, 4, -4, -5.05, -4, -6.35);
        sash(mesh, material, 5, -4, -7.35, -4, -8.65);
    }

    private static void sash(SceneryMesh mesh, int material, int id, double x, double z, double x1, double z1) {
        double low = Landing.PORCH_Y + .97, high = Landing.PORCH_Y + 2.13;
        Warehouse.sash(mesh, material, id, world(x, low, z), world(x1, high, z1), 3, 2);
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
