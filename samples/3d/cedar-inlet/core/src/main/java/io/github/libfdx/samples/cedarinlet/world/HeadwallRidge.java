package io.github.libfdx.samples.cedarinlet.world;

/** One broken arête above the western lake. Dimensions and offsets are in survey metres. */
final class HeadwallRidge {
    private static final int LEFT = 172 * 8, TOP = 174 * 8, WIDTH = 20 * 8 + 1, HEIGHT = 22 * 8 + 1;
    private static final double STEP = MountainBasin.SPACING / 8;
    static final int FLAT = 0x808000;
    private final float[] offsets = new float[WIDTH * HEIGHT];
    private final int[] slopes = new int[offsets.length];

    // The spine turns behind the west buttress, then runs along the receding shoulder.
    private static final double[] SPINE = {-310,-225, -205,-164, -157,-49, -125,0, -64,18,
            -39,28, 12,-19, 87,-22, 168,-33, 253,-58, 330,-46, 414,-36};
    // Unequal lengths and dips describe the broken slabs on the skyline.
    private static final double[] CREST = {-310,0, -221,4, -191,14, -171,25, -153,24,
            -132,41, -110,39, -94,56, -78,62, -59,67, -47,56, -34,23, -17,10,
            4,-23, 21,-16, 41,21, 71,45, 87,36, 104,40, 130,12, 159,-17, 181,-10,
            209,17, 228,25, 252,17, 281,8, 310,-6, 363,0, 414,0};
    private static final int[] HORIZON_STEPS = {2, 5, 11};

    HeadwallRidge() {
        int origin = (MountainBasin.SAMPLES - 1) * 4;
        for (int z = 0; z < HEIGHT; z++) {
            for (int x = 0; x < WIDTH; x++) {
                offsets[z * WIDTH + x] = (float) displacement((LEFT + x - origin) * STEP, (TOP + z - origin) * STEP);
            }
        }
        for (int z = 1; z < HEIGHT - 1; z++) {
            for (int x = 1; x < WIDTH - 1; x++) {
                int i = z * WIDTH + x;
                double de = (offsets[i + 1] - offsets[i - 1]) / (2 * STEP);
                double ds = (offsets[i + WIDTH] - offsets[i - WIDTH]) / (2 * STEP);
                slopes[i] = channel(de * MountainBasin.COS + ds * MountainBasin.SIN) << 16
                        | channel(-de * MountainBasin.SIN + ds * MountainBasin.COS) << 8
                        | skyObstruction(x, z, de, ds);
            }
        }
    }

    private static double displacement(double east, double south) {
        double e = east - 1250, s = south - 1400;
        double along = -.669 * e + .743 * s;
        if (along <= -310 || along >= 414) return 0;
        double front = -.743 * e - .669 * s - profile(SPINE, along);
        if (front < -173 || front > 387) return 0;
        double edge = smooth((along + 310) / 80) * smooth((414 - along) / 84);
        double flank = Math.max(0, front);
        double crown = profile(CREST, along + .11 * flank - .055 * Math.min(0, front));
        double peak = crown * Math.max(0, 1 - flank / 184 + Math.min(0, front) / 126);
        // Three buttresses fan down the face. Each has a broad bedding plane and a steep joint.
        double bed = front + .25 * along + 17 * Math.sin(.013 * along + .007 * front);
        double rake = 4 * Math.sin(.051 * bed) + 6 * Math.sin(.022 * bed + .015 * along);
        double joint = along + rake;
        double ribs = ledge(joint + 138 + .29 * flank, 36, 77, 51)
                + ledge(joint + 64 - .12 * flank, 86, 42, 68)
                + ledge(joint - 75 - .31 * flank, 59, 66, 61);
        double gullies = fin(joint + 12 - .15 * flank, 22, 35, 25)
                + fin(joint - 128 - .38 * flank, 17, 25, 18);
        double face = smooth(flank / 58) * smooth((387 - flank) / 198);
        double joints = fin(along + 110 - .19 * flank, 13, 20, 19)
                + fin(along + 49 - .33 * flank, 11, 17, 24);
        double bedding = front + .18 * along + 14 * Math.sin(.019 * along);
        double shelves = fin(bedding - 70, 30, 9, 11) + fin(bedding - 151, 41, 12, 16);
        // Broken ledges across the face and narrower channels descending off the arête.
        double x = along + .12 * front + 3 * Math.sin(.039 * bed);
        double cuts = fin(bed - 79, 15, 29, 25) + fin(bed - 134, 18, 30, 15)
                + fin(bed - 185 - .29 * x, 18, 47, 23) + fin(bed + 42 + .063 * x, 11, 14, 13);
        double channels = 15 * Math.abs(Math.sin(.043 * x + .017 * bed + .8 * Math.sin(.016 * x)))
                + 7 * Math.abs(Math.sin(.106 * x - .011 * front - 2 * Math.sin(.026 * bed)))
                + 4 * Math.sin(.093 * bed + .034 * x);
        double crag = smooth((front + 114) / 145) * smooth((354 - flank) / 126);
        return edge * (peak + (ribs - gullies + shelves) * face + (channels - 11 - cuts) * crag
                - joints * smooth((front + 66) / 63) * smooth((342 - flank) / 133));
    }

    // Extra sky blocked by the new fins, relative to the local tangent plane.
    private int skyObstruction(int x, int z, double eastGrade, double southGrade) {
        float centre = offsets[z * WIDTH + x];
        if (centre == 0 && eastGrade == 0 && southGrade == 0) return 0;
        double blocked = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                double horizon = 0, unit = Math.hypot(dx, dz);
                for (int step : HORIZON_STEPS) {
                    int ix = Math.clamp(x + dx * step, 0, WIDTH - 1), iz = Math.clamp(z + dz * step, 0, HEIGHT - 1);
                    double rise = (offsets[iz * WIDTH + ix] - centre) / (step * STEP);
                    horizon = Math.max(horizon, (rise - dx * eastGrade - dz * southGrade) / unit);
                }
                blocked += horizon / Math.sqrt(1 + horizon * horizon);
            }
        }
        return (int) Math.min(7, Math.round(7 * blocked / 3.5));
    }

    private static double profile(double[] knots, double position) {
        for (int i = 2; i < knots.length; i += 2) {
            if (position <= knots[i]) {
                double t = Math.clamp((position - knots[i - 2]) / (knots[i] - knots[i - 2]), 0., 1.);
                return knots[i - 1] + t * (knots[i + 1] - knots[i - 1]);
            }
        }
        return knots[knots.length - 1];
    }

    private static double ledge(double dx, double left, double right, double height) {
        double t = Math.abs(dx) / (dx < 0 ? left : right);
        return height * (Math.max(0, 1 - t) + .68 * Math.min(Math.max(0, 1 - t), t));
    }

    private static double fin(double fromJoint, double left, double right, double height) {
        return height * Math.max(0, 1 - Math.abs(fromJoint) / (fromJoint < 0 ? left : right));
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0., 1.);
        return t * t * (3 - 2 * t);
    }

    private static int channel(double slope) {
        return (int) Math.clamp(Math.round(128 + 32 * slope), 0, 255);
    }

    private static int index(int col, int row) {
        int x = col - LEFT, z = row - TOP;
        return x > 0 && z > 0 && x < WIDTH - 1 && z < HEIGHT - 1 ? z * WIDTH + x : -1;
    }

    float height(int col, int row) {
        int i = index(col, row);
        return i < 0 ? 0 : offsets[i];
    }

    // A survey triangle can carry a displaced edge past the nearest refined grid sample.
    boolean affectsCell(int col, int row) {
        int x = col * 8 - LEFT, z = row * 8 - TOP;
        if (x < 0 || z < 0 || x + 8 >= WIDTH || z + 8 >= HEIGHT) return false;
        for (int j = z; j <= z + 8; j++) {
            int start = j * WIDTH + x;
            for (int i = start; i <= start + 8; i++) {
                if (offsets[i] != 0) return true;
            }
        }
        return false;
    }

    int reliefColor(int col, int row) {
        int i = index(col, row);
        return i < 0 ? FLAT : slopes[i];
    }

}
