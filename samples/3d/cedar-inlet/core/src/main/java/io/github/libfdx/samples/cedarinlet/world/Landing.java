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

    static double stairTop(double u, double v) {
        double run = v - PORCH_Z;
        if (run < 0 || run >= TREADS * STAIR_RUN || u < -7.9 || u > -6.32) return Double.NEGATIVE_INFINITY;
        return PORCH_Y - ((int) (run / STAIR_RUN) + 1) * STAIR_RISE;
    }

    static double gangwayY(double x) {
        double t = Math.clamp((x - SILL_X) / (PIER_X - SILL_X), 0., 1.);
        return SILL_Y + (DECK - SILL_Y) * t;
    }

    public static double timberTop(double x, double z, double radius) {
        double top = Double.NEGATIVE_INFINITY;
        if (x >= PIER_X - radius && x <= PIER_X + PIER_WIDTH + radius
                && z >= PIER_Z - radius && z <= PIER_Z + PIER_LENGTH + radius) {
            top = DECK;
            int post = postAt(x, z, radius);
            if (post >= 0) top += post % 3 == 0 ? .36 : .18;
        }
        if (x >= BANK_X - radius && x <= PIER_X + radius
                && Math.abs(z - WALK_Z) <= WALK_WIDTH * .5 + radius + .12)
            top = Math.max(top, gangwayY(x - radius));
        return top;
    }

    /** The open water under the deck is navigable except for the two rows of submerged piles. */
    public static boolean hitsPile(double x, double z, double radius) {
        return postAt(x, z, radius) >= 0;
    }

    private static int postAt(double x, double z, double radius) {
        double r = radius + .113;
        if (x < PIER_X - r || x > PIER_X + PIER_WIDTH + r || z < PIER_Z - r || z > PIER_Z + PIER_LENGTH + r)
            return -1;
        double dx = Math.min(Math.abs(x - PIER_X - .15), Math.abs(x - PIER_X - PIER_WIDTH + .15));
        double spacing = (PIER_LENGTH - .36) / 3;
        int post = Math.clamp((int) Math.round((z - PIER_Z - .18) / spacing), 0, 3);
        double dz = z - PIER_Z - .18 - post * spacing;
        return dx * dx + dz * dz <= r * r ? post : -1;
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

    // Check the actual footprint of small stones and plants inside the wider
    // foundation setback. Account for the maximum cross slope of the curved path.
    static boolean onVerge(double x, double z, double radius) {
        if (Math.abs(x - trailX(z)) < .57 + 1.05 * radius || Warehouse.approach(x, z) > .08
                || x > BANK_X - radius && Math.abs(z - WALK_Z) < .98 + radius) return false;
        double cx = AlpineShore.cabinX(x, z), cz = AlpineShore.cabinZ(x, z);
        if (cz < PORCH_Z + radius + .09) return false;
        double dx = Math.max(0, Math.abs(cx + 7.11) - .85);
        double dz = Math.max(0, cz - PORCH_Z - TREADS * STAIR_RUN - .13);
        return Math.hypot(dx, dz) > radius;
    }

    // Sky obscured by the low ledgers, stair run and its two foundation pads.
    // This lives on the soil so that even diffuse light meets the supports.
    static double visibility(double x, double z) {
        double light = 1;
        if (x > -15 && x < -1.5 && z > -14 && z < 0) {
            double cx = AlpineShore.cabinX(x, z), cz = AlpineShore.cabinZ(x, z);
            double dx = Math.abs(cx + 7.11), run = cz - PORCH_Z;
            // The granite is centered on the cabin, the steps on the door.
            // The narrow joint and the broader wall occlusion have different extents.
            double wall = Math.max(Math.abs(cx + 7) - 3.127, Math.abs(cz + 7.2) - 3.31);
            double deck = Math.max(Math.abs(cx + 7) - 2.97, Math.abs(cz + 3.24) - .81);
            double halfRun = TREADS * STAIR_RUN * .5;
            double steps = Math.max(dx - .80, Math.abs(run - halfRun) - halfRun);
            double tip = Math.abs(cz + 1.22) - .18;
            double footing = Math.max(tip, Math.min(Math.abs(cx + 7.82), Math.abs(cx + 6.53)) - .11);
            light *= 1 - .49 * fade(wall, .04, .88);
            light *= 1 - .77 * fade(wall, -.068, .13);
            light *= 1 - .88 * fade(deck, -.24, .51);
            light *= 1 - .72 * fade(steps, -.21, .43);
            light *= 1 - .94 * fade(footing, 0, .22);
        }
        if (x > BANK_X - 1 && x < PIER_X + .6) {
            double bank = Math.max(BANK_X - x, Math.abs(z - WALK_Z) - WALK_WIDTH * .5);
            light *= 1 - .67 * fade(bank, -.16, .34) * fade(x, SILL_X, SILL_X + 1.74);
        }
        return light;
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
