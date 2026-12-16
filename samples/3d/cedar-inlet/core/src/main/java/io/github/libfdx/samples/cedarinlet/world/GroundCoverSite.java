package io.github.libfdx.samples.cedarinlet.world;

/** Fits both detail levels of instanced ground cover to the same clear patch of surveyed soil. */
final class GroundCoverSite {
    static final double WIND = .030;

    private GroundCoverSite() {}

    static double reach(int kind, double scale) {
        // Encloses the offset crowns or the brush and its two ferns and maximum shader wind.
        return (kind == BasinFloor.MEADOW ? .76 : kind == BasinFloor.SEDGE ? .94 : 1.90) * scale + WIND;
    }

    // The root vertices of both detail levels span less than the foliage.
    // Fit that smaller disc on the surveyed point, keeping the full canopy clearance.
    static double roots(int kind, double scale) {
        return (kind == BasinFloor.SEDGE ? .70 : .91) * scale;
    }

    private static double seat(int kind, double x, double z, double scale) {
        return kind != BasinFloor.MEADOW && NorthShore.contains(x, z) ? .061 * scale : 0;
    }

    static boolean suitable(LakeTerrain lake, int kind, double x, double z, double scale) {
        double r = reach(kind, scale);
        if (Landing.reserved(x, z, r) || AlpineShore.inBuilding(x, z)) return false;
        double y = lake.plantingHeight(x, z);
        double depth = seat(kind, x, z, scale);
        double support = depth > 0 ? roots(kind, scale) : r;
        double dx = slopeX(lake, x, z, support), dz = slopeZ(lake, x, z, support);
        double grade = Math.hypot(dx, dz);
        if (y < .08 || grade > 1.14 || lake.blocksPlant(x, z, r, y - depth - grade * r - .025)) return false;
        if (kind == BasinFloor.MEADOW)
            return lake.clearsCrown(x, z, y, Math.round(dx * 512) / 512., Math.round(dz * 512) / 512., r);
        if (depth > 0) {
            double gx = Math.round(dx * 512) / 512., gz = Math.round(dz * 512) / 512.;
            return lake.buriedOnPoint(x, z, y - depth + .001, gx, gz, support)
                    && lake.clearsCrown(x, z, y + .68 * depth, gx, gz, r);
        }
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
        double x = pose[at], z = pose[at + 2], scale = pose[at + 3];
        double depth = seat(kind, x, z, scale);
        double r = depth > 0 ? roots(kind, scale) : reach(kind, scale);
        double angle = Math.atan2(pose[at + 5], pose[at + 4]);
        // Ground cover uses the existing two instance rotation floats for yaw and two signed slopes.
        // Disjoint yaw ranges identify static cover, rolling scatter, and the longer meadow fade.
        pose[at + 1] = (float) (lake.plantingHeight(x, z) - depth);
        pose[at + 4] = (float) (angle + (kind == BasinFloor.MEADOW ? 16 : streamed ? 8 : 0));
        int gx = (int) Math.round(slopeX(lake, x, z, r) * 512) + 1024;
        int gz = (int) Math.round(slopeZ(lake, x, z, r) * 512) + 1024;
        pose[at + 5] = gx + 2048 * gz;
    }

}
