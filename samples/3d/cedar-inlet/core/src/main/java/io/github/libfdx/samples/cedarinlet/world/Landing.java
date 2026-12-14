package io.github.libfdx.samples.cedarinlet.world;

/** Shared metre-scale layout of the approach, gangway and pile-supported mooring. */
public final class Landing {
    public static final double PIER_X = 4.85, PIER_WIDTH = 1.86, PIER_Z = -2.15, PIER_LENGTH = 8.0;
    public static final double DECK = .56,
            BANK_X = -.50,
            SILL_X = .14,
            SILL_Y = 1.03,
            WALK_Z = 4.94,
            WALK_WIDTH = 1.28;
    static final double PORCH_Z = -2.43, STAIR_RUN = .32, STAIR_RISE = .16, PORCH_Y = 1.64;
    static final int TREADS = 4;
    static final double FOOT = PORCH_Y - (TREADS + 1) * STAIR_RISE;

    private Landing() {}

    static double gangwayY(double x) {
        double t = Math.clamp((x - SILL_X) / (PIER_X - SILL_X), 0., 1.);
        return SILL_Y + (DECK - SILL_Y) * t;
    }

    public static double timberTop(double x, double z, double radius) {
        double top = Double.NEGATIVE_INFINITY;
        if (x >= PIER_X - radius && x <= PIER_X + PIER_WIDTH + radius
                && z >= PIER_Z - radius && z <= PIER_Z + PIER_LENGTH + radius) {
            top = DECK;
            double postX = Math.min(Math.abs(x - PIER_X - .15), Math.abs(x - PIER_X - PIER_WIDTH + .15));
            double spacing = (PIER_LENGTH - .36) / 3;
            int post = Math.clamp((int)Math.round((z - PIER_Z - .18) / spacing), 0, 3);
            if (Math.hypot(postX, z - PIER_Z - .18 - post * spacing) <= radius + .113)
                top += post % 3 == 0 ? .36 : .18;
        }
        if (x >= BANK_X - radius && x <= PIER_X + radius
                && Math.abs(z - WALK_Z) <= WALK_WIDTH * .5 + radius + .12)
            top = Math.max(top, gangwayY(x - radius));
        return top;
    }

    // Separating axes of a boat-local rectangle and each world-aligned timber footprint.
    public static boolean hitsTimber(double x, double z, double sn, double cs, double across,
            double along, double halfBeam, double halfLength) {
        double cx = x + cs * across + sn * along, cz = z - sn * across + cs * along;
        return overlaps(cx - PIER_X - PIER_WIDTH * .5, cz - PIER_Z - PIER_LENGTH * .5,
                        PIER_WIDTH * .5, PIER_LENGTH * .5, sn, cs, halfBeam, halfLength)
                || overlaps(cx - (BANK_X + PIER_X) * .5, cz - WALK_Z,
                        (PIER_X - BANK_X) * .5, WALK_WIDTH * .5 + .12, sn, cs, halfBeam, halfLength);
    }

    private static boolean overlaps(double dx, double dz, double w, double h,
            double sn, double cs, double beam, double length) {
        double s = Math.abs(sn), c = Math.abs(cs);
        return Math.abs(dx) <= w + beam * c + length * s
                && Math.abs(dz) <= h + beam * s + length * c
                && Math.abs(dx * cs - dz * sn) <= beam + w * c + h * s
                && Math.abs(dx * sn + dz * cs) <= length + w * s + h * c;
    }

    private static double fade(double d, double inner, double outer) {
        double t = Math.clamp((outer - d) / (outer - inner), 0., 1.);
        return t * t * (3 - 2 * t);
    }

    static double trailX(double z) {
        double t = Math.clamp((z + 5.68) / (WALK_Z + 5.68), 0., 1.);
        return -3.22 + 2.02 * t - .42 * Math.sin(Math.PI * t);
    }

    static double trail(double x, double z) {
        return fade(
                Math.hypot(x - trailX(z), Math.max(0, Math.max(-5.68 - z, z - WALK_Z))), .51, 1.21);
    }

    static double grade(double x, double z, double cabinX, double cabinZ, double natural) {
        double track = trail(x, z), t = Math.clamp((z + 5.68) / (WALK_Z + 5.68), 0., 1.);
        double y = natural + track * (FOOT + (SILL_Y - FOOT) * t - natural);
        // Gravel meets the foot of the stairs. The open space beneath the treads follows the run.
        double run = cabinZ - PORCH_Z;
        double stair =
                fade(Math.abs(cabinX + 7.11), .85, 1.37)
                        * fade(Math.max(-run - .18, run - TREADS * STAIR_RUN - .72), 0, .62);
        double line = FOOT + .32 * Math.clamp(1 - run / (TREADS * STAIR_RUN), 0., 1.);
        y += stair * (line - y);
        double across = Math.abs(z - WALK_Z);
        double sill = fade(across, .78, 1.28) * fade(Math.max(BANK_X - x, x - SILL_X), .02, .55);
        y += sill * (SILL_Y - .035 - y);
        // Bank falls away from the stone sill before the timber stringers begin.
        double ramp =
                fade(across, .92, 1.54)
                        * Math.clamp((x - BANK_X) / .60, 0., 1.)
                        * fade(Math.max(0, x - PIER_X), .9, 1.6);
        return y + ramp * (Math.min(y, gangwayY(x) - .39) - y);
    }

    public static boolean reserved(double x, double z, double radius) {
        return Warehouse.reserved(x, z, radius) || Warehouse.approach(x, z) > .06
                || (x >= BANK_X - .34 - radius
                        && x <= PIER_X + PIER_WIDTH + radius
                        && Math.abs(z - WALK_Z) <= WALK_WIDTH * .5 + .20 + radius)
                || (x >= PIER_X - .22 - radius
                        && x <= PIER_X + PIER_WIDTH + .22 + radius
                        && z >= PIER_Z - .22 - radius
                        && z <= PIER_Z + PIER_LENGTH + .22 + radius)
                || trail(x, z) > .12;
    }

}
