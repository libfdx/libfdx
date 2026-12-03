package io.github.libfdx.samples.cedarinlet.world;

/** Fits both detail levels of instanced ground cover to the same clear patch of surveyed soil. */
final class GroundCoverSite {
    static final double WIND = .030;

    private GroundCoverSite() {}

    static double reach(int kind, double scale) {
        // Encloses the offset crowns or the brush and its two ferns and maximum shader wind.
        return (kind == BasinFloor.MEADOW ? .76 : kind == BasinFloor.SEDGE ? .94 : 1.90) * scale + WIND;
    }

    static boolean suitable(LakeTerrain lake, int kind, double x, double z, double scale) {
        double r = reach(kind, scale);
        if (Landing.reserved(x, z, r) || AlpineShore.inBuilding(x, z)) return false;
        double y = lake.plantingHeight(x, z);
        double dx = slopeX(lake, x, z, r), dz = slopeZ(lake, x, z, r);
        double grade = Math.hypot(dx, dz);
        if (y < .08 || grade > 1.14 || lake.blocksPlant(x, z, r, y - grade * r - .025)) return false;
        if (kind == BasinFloor.MEADOW)
            return lake.clearsCrown(x, z, y, Math.round(dx * 512) / 512., Math.round(dz * 512) / 512., r);
        // One shared sloping plane must support every crown. Leave ledges and sharp creases bare.
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI * (i < 8 ? .25 : .5), span = i < 8 ? r : .42 * r;
            double px = span * Math.cos(a), pz = span * Math.sin(a);
            double residual = lake.plantingHeight(x + px, z + pz) - y - dx * px - dz * pz;
            if (Math.abs(residual) > .003 * scale + .0004) return false;
        }
        return true;
    }

    private static double slopeX(LakeTerrain lake, double x, double z, double r) {
        return (lake.plantingHeight(x + r, z) - lake.plantingHeight(x - r, z)) / (2 * r);
    }

    private static double slopeZ(LakeTerrain lake, double x, double z, double r) {
        return (lake.plantingHeight(x, z + r) - lake.plantingHeight(x, z - r)) / (2 * r);
    }

    static void fit(LakeTerrain lake, int kind, float[] pose, int at, boolean streamed) {
        double x = pose[at], z = pose[at + 2], r = reach(kind, pose[at + 3]);
        double angle = Math.atan2(pose[at + 5], pose[at + 4]);
        // Ground cover uses the existing two instance rotation floats for yaw and two signed slopes.
        // Disjoint yaw ranges identify static cover, rolling scatter, and the longer meadow fade.
        pose[at + 1] = (float) lake.plantingHeight(x, z);
        pose[at + 4] = (float) (angle + (kind == BasinFloor.MEADOW ? 16 : streamed ? 8 : 0));
        int gx = (int) Math.round(slopeX(lake, x, z, r) * 512) + 1024;
        int gz = (int) Math.round(slopeZ(lake, x, z, r) * 512) + 1024;
        pose[at + 5] = gx + 2048 * gz;
    }

}
