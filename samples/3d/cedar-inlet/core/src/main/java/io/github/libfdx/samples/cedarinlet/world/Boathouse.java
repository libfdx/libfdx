package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.boating.PaddlePose;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** Hewn logs, individual shakes and planks, a stone chimney and a ribbed open canoe. */
public final class Boathouse {
    private static final int WOOD = 0xc7966a, TRIM = 0xd7aa7c, DARK = 0x8c725e;
    static final double X = -9.0, Z = -7.30, YAW = 1.32;
    private static final double FLUE_X = -8.65, FLUE_Z = -6.225, CAP_BASE = 7.30, CAP_HEIGHT = .18;
    private static final double HULL_THICKNESS = .035;
    public static final Point FLUE_MOUTH = world(FLUE_X, CAP_BASE + CAP_HEIGHT, FLUE_Z);
    private final SceneryMesh mesh;
    private final BirdPerches perches;

    public Boathouse(SceneryMesh mesh) {
        this(mesh, null);
    }

    public Boathouse(SceneryMesh mesh, BirdPerches perches) {
        this.mesh = mesh;
        this.perches = perches;
    }

    public void cabin() {
        int start = mesh.count();
        double left = -10, right = -4, front = -4, back = -10.4, base = 1.63;
        mesh.box(left - .09, base - .83, back - .08, 6.18, .82, 6.56, GRANITE, 0x968e80);
        for (int row = 0; row < 15; row++) {
            double y = base + .105 + row * .194;
            double lap = (row % 2 == 0 ? .18 : .055);
            int color = row % 3 == 0 ? 0xb68b69 : WOOD;
            boolean window = row >= 5 && row <= 10;
            log(left - lap, y, back, right + lap, y, back, color);
            if (window) {
                log(left, y, back - lap, left, y, -8.95, color);
                log(left, y, -7.70, left, y, -5.54, color);
                log(left, y, -4.59, left, y, front + lap, color);
            } else log(left, y, back - lap, left, y, front + lap, color);
            if (window) {
                log(right, y, back - lap, right, y, -8.65, color);
                log(right, y, -7.35, right, y, -6.35, color);
                log(right, y, -5.05, right, y, front + lap, color);
            } else log(right, y, back - lap, right, y, front + lap, color);
            if (row >= 11) log(left - lap, y, front, right + lap, y, front, color);
            else {
                log(left - lap, y, front, -7.45, y, front, color);
                if (window) {
                    log(-6.50, y, front, -6.13, y, front, color);
                    log(-4.88, y, front, right + lap, y, front, color);
                } else log(-6.50, y, front, right + lap, y, front, color);
            }
        }
        double eave = base + 2.90, peak = eave + 2.12;
        for (int row = 0; row < 11; row++) {
            double inset = .12 + row * .263, y = eave + .07 + row * .187;
            log(left + inset, y, front, right - inset, y, front, DARK);
            log(left + inset, y, back, right - inset, y, back, DARK);
        }
        for (double edge : new double[] {left - .45, right + .45}) {
            Point ridgeA = p(-7, peak + .10, back - .48), ridgeB = p(-7, peak + .10, front + .48);
            Point eaveA = p(edge, eave - .16, back - .48), eaveB = p(edge, eave - .16, front + .48);
            mesh.quad(ridgeA, ridgeB, eaveB, eaveA, SHAKES, 0xd0c1b2, 3.2, 1.65);
            shakeRoof(ridgeA, ridgeB, eaveA);
            if (edge < ridgeA.x()) chimney(eaveA, ridgeA);
            beam(ridgeB, eaveB, .102, TRIM);
            beam(ridgeA, eaveA, .102, DARK);
            beam(eaveA, eaveB, .09, DARK);
        }
        beam(p(-7, peak + .12, back - .55), p(-7, peak + .12, front + .56), .10, DARK);
        if (perches != null) {
            for (double z : new double[] {back + .25, back + 2.1, front - 1.75, front + .12})
                perches.add(BirdPerches.Kind.ROOF, world(-7, peak + .22, z), Math.sin(YAW), Math.cos(YAW));
        }
        mesh.box(-7.44, base, front - .08, .94, 2.18, .15, CEDAR, 0x785e48);
        for (int i = 0; i < 6; i++)
            mesh.box(-7.425 + i * .15, base + .05, front + .075, .142, 2.02, .045, CEDAR, WOOD);
        mesh.box(-7.43, base + .11, front + .119, .91, .092, .04, CEDAR, DARK);
        mesh.box(-7.43, base + 1.06, front + .119, .91, .082, .04, CEDAR, DARK);
        mesh.box(-6.68, base + 1.02, front + .16, .065, .045, .05, METAL, 0xe8b26a);
        Point lamp = p(-7.68, base + 1.71, front + .215);
        mesh.timber(lamp.add(p(0, -.15, 0)), lamp.add(p(0, .15, 0)), .092, 8, 14, 0xffca78);
        mesh.taperedTimber(
                lamp.add(p(0, .15, 0)), lamp.add(p(0, .235, 0)), .135, .045, 8, METAL, 0x69533e);
        mesh.timber(lamp.add(p(0, -.18, 0)), lamp.add(p(0, -.145, 0)), .108, 8, METAL, 0x69533e);
        for (int i = 0; i < 5; i++) {
            double a = i * 2 * Math.PI / 5;
            Point post = lamp.add(p(.093 * Math.cos(a), 0, .093 * Math.sin(a)));
            mesh.timber(post.add(p(0, -.15, 0)), post.add(p(0, .15, 0)), .008, 4, METAL, 0x574939);
        }
        window(-5.505, base + 1.50, front + .115, false, 1.25, 1.14);
        window(right + .12, base + 1.5, -8, true, 1.30, 1.14);
        window(right + .12, base + 1.5, -5.70, true, 1.30, 1.14);
        window(left - .18, base + 1.5, -8.325, true, 1.25, 1.14);
        window(left - .18, base + 1.5, -5.065, true, .95, 1.14);
        window(-7, eave + .73, front + .14, false, .69, .75);
        double porchZ = Landing.PORCH_Z;
        for (int i = 0; i < 10; i++)
            mesh.box(left + .02, base - .09, front + i * .158, 5.95, .10, .15, CEDAR_PLANK, TRIM);
        for (double x : new double[] {left + .13, -7.95, right - .12}) {
            beam(p(x, base, porchZ), p(x, base + 2.26, porchZ), .085, TRIM);
            beam(p(x, base + 1.83, porchZ), p(x + .35, base + 2.24, porchZ), .05, TRIM);
        }
        for (double[] span : new double[][] {{left + .13, -7.95}, {-6.27, right - .12}}) {
            beam(p(span[0], base + .86, porchZ), p(span[1], base + .86, porchZ), .06, TRIM);
            for (double x = span[0] + .18; x < span[1]; x += .29)
                mesh.box(x, base, porchZ - .025, .046, .82, .05, CEDAR, WOOD);
        }
        mesh.quad(
                p(left - .25, base + 2.80, front - .1),
                p(right + .25, base + 2.80, front - .1),
                p(right + .25, base + 2.25, porchZ + .24),
                p(left - .25, base + 2.25, porchZ + .24),
                SHAKES,
                0xb8a690,
                2.9,
                .85);
        shakeRoof(
                p(left - .25, base + 2.80, front - .1),
                p(right + .25, base + 2.80, front - .1),
                p(left - .25, base + 2.25, porchZ + .24));
        beam(
                p(left - .27, base + 2.23, porchZ + .25),
                p(right + .27, base + 2.23, porchZ + .25),
                .087,
                DARK);
        for (int i = 0; i < 9; i++) {
            double x = left + .04 + i * .735;
            beam(p(x, base + 2.69, front), p(x, base + 2.11, porchZ + .27), .053, DARK);
        }
        for (int i = 0; i < Landing.TREADS; i++) {
            double top = Landing.PORCH_Y - (i + 1) * Landing.STAIR_RISE;
            mesh.box(
                    -7.90,
                    top - .054,
                    porchZ + i * Landing.STAIR_RUN,
                    1.58,
                    .054,
                    Landing.STAIR_RUN - .008,
                    CEDAR_PLANK,
                    TRIM);
        }
        for (double sx : new double[] {-7.82, -6.53}) {
            mesh.prism(
                    p(sx, 1.477, porchZ - .05),
                    p(sx, Landing.FOOT + .060, porchZ + 1.25),
                    .10,
                    .15,
                    CEDAR,
                    DARK);
            mesh.box(sx - .11, Landing.FOOT - .12, porchZ + 1.03, .22, .22, .36, GRANITE, 0xb4ac9f);
        }
        mesh.place(start, -7, -7.2, X, Z, YAW);
    }

    private void chimney(Point eave, Point ridge) {
        double pitch = (ridge.y() - eave.y()) / (ridge.x() - eave.x());
        double left = FLUE_X - .52, back = FLUE_Z - .415;
        double roofAtLeft = eave.y() + (left - eave.x()) * pitch;
        for (int row = 0; ; row++) {
            double top = CAP_BASE - row * .257;
            if (top <= roofAtLeft) break;
            double split = row % 2 == 0 ? .37 : .69;
            double offset = .018 * (row % 3);
            int stone = row % 3 == 0 ? 0xcebb9e : 0xb1aaa0;
            chimneyStone(left + offset, back, split - offset - .009, .83, top, roofAtLeft + offset * pitch, pitch, stone);
            chimneyStone(left + split, back + .012, 1.04 - split, .82, top, roofAtLeft + split * pitch, pitch, stone - 0x070504);
        }
        double x = FLUE_X - .58, z = FLUE_Z - .475;
        int cap = 0x938e85;
        mesh.box(x, CAP_BASE, z, 1.16, CAP_HEIGHT, .245, GRANITE, cap);
        mesh.box(x, CAP_BASE, z + .705, 1.16, CAP_HEIGHT, .245, GRANITE, cap);
        mesh.box(x, CAP_BASE, z + .245, .30, CAP_HEIGHT, .46, GRANITE, cap);
        mesh.box(x + .86, CAP_BASE, z + .245, .30, CAP_HEIGHT, .46, GRANITE, cap);
        double floor = CAP_BASE + .012;
        mesh.quad(p(x + .30, floor, z + .245), p(x + .30, floor, z + .705),
                p(x + .86, floor, z + .705), p(x + .86, floor, z + .245), GRANITE, 0x262321, 1, 1);
    }

    private void chimneyStone(double x, double z, double width, double depth, double top,
            double roof, double pitch, int color) {
        double bottom = top - .25, right = x + width, roofAtRight = roof + width * pitch;
        if (top <= roof) return;
        if (bottom >= roofAtRight) {
            mesh.box(x, bottom, z, width, top - bottom, depth, GRANITE, color);
            return;
        }
        // Cross section of this course above the roof. The cut edge is concealed by the shakes.
        Point[] face = new Point[5];
        int count = 0;
        face[count++] = p(x, Math.max(bottom, roof), z + depth);
        if (bottom > roof) face[count++] = p(x + (bottom - roof) / pitch, bottom, z + depth);
        int cutEdge = count - 1;
        face[count++] = p(Math.min(right, x + (top - roof) / pitch), Math.min(top, roofAtRight), z + depth);
        if (top > roofAtRight) face[count++] = p(right, top, z + depth);
        face[count++] = p(x, top, z + depth);
        Point back = p(0, 0, -depth), frontNormal = p(0, 0, 1), backNormal = p(0, 0, -1);
        for (int i = 1; i + 1 < count; i++) {
            Point a = face[0], b = face[i], c = face[i + 1];
            mesh.vertex(a, frontNormal, a.x(), a.y(), GRANITE, color);
            mesh.vertex(b, frontNormal, b.x(), b.y(), GRANITE, color);
            mesh.vertex(c, frontNormal, c.x(), c.y(), GRANITE, color);
            mesh.vertex(a.add(back), backNormal, a.x(), a.y(), GRANITE, color);
            mesh.vertex(c.add(back), backNormal, c.x(), c.y(), GRANITE, color);
            mesh.vertex(b.add(back), backNormal, b.x(), b.y(), GRANITE, color);
        }
        for (int i = 0; i < count; i++) {
            if (i == cutEdge) continue;
            Point a = face[i], b = face[(i + 1) % count];
            mesh.quad(a, a.add(back), b.add(back), b, GRANITE, color, depth, b.minus(a).length());
        }
    }

    private void shakeRoof(Point ridge, Point ridgeEnd, Point eave) {
        Point along = ridgeEnd.minus(ridge).unit(), down = eave.minus(ridge).unit();
        Point normal = down.cross(along).unit();
        if (normal.y() < 0) normal = normal.times(-1);
        double span = ridgeEnd.minus(ridge).length(), fall = eave.minus(ridge).length();
        int rows = (int) Math.ceil(fall / .29);
        double course = fall / rows;
        java.util.Random split = new java.util.Random(541 + Math.round(10 * span));
        for (int row = 0; row < rows; row++) {
            double x = 0;
            while (x < span - .005) {
                double width = Math.min(span - x, .16 + .19 * split.nextDouble());
                int gray = 95 + split.nextInt(23);
                int tint = (gray + 5) << 16 | gray << 8 | (gray - 7);
                Point top =
                        ridge.add(down.times(row * course))
                                .add(along.times(x))
                                .add(normal.times(.012));
                Point toe =
                        top.add(down.times(course + .018 * split.nextDouble()))
                                .add(normal.times(.024));
                Point w = along.times(Math.max(.004, width - .004));
                mesh.quad(
                        top, toe, toe.add(w), top.add(w), WEATHERED_SHAKE, tint, .64, width * 1.8);
                Point lip = normal.times(-.024);
                mesh.quad(
                        toe,
                        toe.add(lip),
                        toe.add(w).add(lip),
                        toe.add(w),
                        WEATHERED_SHAKE,
                        0x796f65,
                        .03,
                        width * 1.8);
                x += width;
            }
        }
    }

    public static Point world(double x, double y, double z) {
        double dx = x + 7, dz = z + 7.2;
        return p(
                X + Math.cos(YAW) * dx + Math.sin(YAW) * dz,
                y,
                Z - Math.sin(YAW) * dx + Math.cos(YAW) * dz);
    }

    private void window(double x, double y, double z, boolean side, double w, double h) {
        double sill = y - h * .5;
        boolean west = side && x < -7;
        if (side) mesh.box(x - .02, sill, z - w * .5, .05, h, w, GLASS, WHITE);
        else mesh.box(x - w * .5, sill, z - .02, w, h, .05, GLASS, WHITE);
        for (int i = -1; i <= 1; i++) {
            double offset = i * w * .5, width = i == 0 ? .023 : .065;
            if (side)
                mesh.box(
                        west ? x - .033 - width * 1.3 : x + .033,
                        sill - .04,
                        z + offset - width,
                        width * 1.3,
                        h + .08,
                        width * 2,
                        CEDAR,
                        TRIM);
            else
                mesh.box(
                        x + offset - width,
                        sill - .04,
                        z + .033,
                        width * 2,
                        h + .08,
                        width * 1.3,
                        CEDAR,
                        TRIM);
        }
        for (int i = -1; i <= 1; i++) {
            double offset = y + i * h * .5, width = i == 0 ? .025 : .065;
            if (side)
                mesh.box(
                        west ? x - .117 : x + .032,
                        offset - width,
                        z - w * .5 - .07,
                        .085,
                        width * 2,
                        w + .14,
                        CEDAR,
                        TRIM);
            else
                mesh.box(
                        x - w * .5 - .07,
                        offset - width,
                        z + .032,
                        w + .14,
                        width * 2,
                        .085,
                        CEDAR,
                        TRIM);
        }
    }

    private void log(double x, double y, double z, double x1, double y1, double z1, int color) {
        Point start = p(x, y, z), end = p(x1, y1, z1);
        Point axis = end.minus(start).unit(), across = p(axis.z(), 0, -axis.x());
        double length = end.minus(start).length();
        double grain = y * 17.3 + (axis.x() == 0 ? x : z) * 1.41;
        double along = x * axis.x() + z * axis.z();
        int lane = Math.floorMod((int) Math.floor(grain), 4), sides = 12;
        int sections = Math.max(1, (int) Math.ceil(length / 1.1));
        Point[] ring = new Point[sides], previous = new Point[sides], normal = new Point[sides];
        for (int station = 0; station <= sections; station++) {
            double travel = length * station / sections, s = along + travel;
            Point centre = start.add(axis.times(travel)).add(across.times(.018 * Math.sin(.91 * s + grain)));
            for (int side = 0; side < sides; side++) {
                double a = side * (2 * Math.PI / sides);
                normal[side] = across.times(Math.cos(a)).add(p(0, Math.sin(a), 0));
                double radius = .122 + .009 * Math.sin(.77 * s + grain)
                        + .006 * Math.cos(3 * a + grain + .29 * s) + .003 * Math.sin(5 * a - grain);
                ring[side] = centre.add(normal[side].times(radius));
            }
            double u = s / 2.4 + .43 * Math.sin(grain);
            for (int i = 0; i < sides; i++) {
                int j = (i + 1) % sides;
                double v0 = lane + .986 * i / sides, v1 = lane + .986 * (i + 1) / sides;
                if (station > 0) {
                    double u0 = u - length / (sections * 2.4);
                    mesh.vertex(previous[i], normal[i], u0, v0, CEDAR, color);
                    mesh.vertex(previous[j], normal[j], u0, v1, CEDAR, color);
                    mesh.vertex(ring[j], normal[j], u, v1, CEDAR, color);
                    mesh.vertex(previous[i], normal[i], u0, v0, CEDAR, color);
                    mesh.vertex(ring[j], normal[j], u, v1, CEDAR, color);
                    mesh.vertex(ring[i], normal[i], u, v0, CEDAR, color);
                }
                if (station == 0 || station == sections) {
                    int first = station == 0 ? j : i, second = station == 0 ? i : j;
                    Point face = axis.times(station == 0 ? -1 : 1);
                    mesh.vertex(centre, face, .5, .5, END_GRAIN, color);
                    for (int k = 0; k < 2; k++) {
                        int edge = k == 0 ? first : second;
                        double a = edge * (2 * Math.PI / sides);
                        mesh.vertex(ring[edge], face, .5 + .5 * Math.cos(a), .5 + .5 * Math.sin(a),
                                END_GRAIN, color);
                    }
                }
            }
            Point[] swap = previous;
            previous = ring;
            ring = swap;
        }
    }

    private void beam(Point a, Point b, double radius, int tint) {
        mesh.timber(a, b, radius, 8, CEDAR, tint);
    }

    public void dock() {
        double left = Landing.PIER_X, right = left + Landing.PIER_WIDTH;
        double back = Landing.PIER_Z, end = back + Landing.PIER_LENGTH, top = Landing.DECK;
        for (double x : new double[] {left + .15, right - .15}) {
            mesh.box(x - .062, top - .223, back, .124, .165, end - back, DOCK_WOOD, DARK);
            for (int k = 0; k < 4; k++) {
                double z = back + .18 + k * (Landing.PIER_LENGTH - .36) / 3;
                double bottom = AlpineShore.height(x, z) - .35;
                if (perches != null)
                    perches.add(BirdPerches.Kind.POST, p(x, top + (k % 3 == 0 ? .36 : .18), z), .82,
                            k < 2 ? -.57 : .57);
                mesh.taperedTimber(
                        p(x, bottom, z),
                        p(x, top + (k % 3 == 0 ? .36 : .18), z),
                        .113,
                        .099,
                        18,
                        DOCK_WOOD,
                        0xc1ab94);
            }
        }
        for (int i = 0; i < 40; i++) {
            double z = back + i * .2;
            mesh.box(left, top - .053, z, right - left, .053, .194, DOCK_PLANK, 0xe3dbcd);
        }
        double z0 = Landing.WALK_Z - Landing.WALK_WIDTH * .5, z1 = z0 + Landing.WALK_WIDTH;
        double land = Landing.SILL_X;
        mesh.box(
                Landing.BANK_X,
                Landing.SILL_Y - .57,
                z0 - .12,
                land - Landing.BANK_X,
                .57,
                z1 - z0 + .24,
                GRANITE,
                0xb9b6a5);
        for (double z : new double[] {z0 + .12, z1 - .12}) {
            mesh.prism(
                    p(land - .075, Landing.SILL_Y - .14, z),
                    p(left + .11, top - .14, z),
                    .115,
                    .164,
                    DOCK_WOOD,
                    DARK);
        }
        int planks = 25;
        double run = (left - land) / planks, slope = (top - Landing.SILL_Y) / (left - land);
        for (int i = 0; i < planks; i++) {
            double x = land + (i + .5) * run, y = Landing.gangwayY(x);
            // Grain spans the board. Offset both edges to meet the pitched stringers.
            Point a = p(x - run * .48, y - slope * run * .48, z0),
                    b = p(x - run * .48, y - slope * run * .48, z1);
            Point c = p(x + run * .48, y + slope * run * .48, z1),
                    e = p(x + run * .48, y + slope * run * .48, z0);
            mesh.board(a, b, c, e, .054, 0xe4d8c8);
        }
    }

    public static double breadth(double t) {
        return t <= 0 || t >= 1 ? 0 : Math.pow(Math.sin(Math.PI * t), .77);
    }

    public static double sheer(double t) {
        return .47 + .25 * Math.pow(Math.abs(2 * t - 1), 3);
    }

    private static Point hull(double t, double a, int side, double inset) {
        // Cut the lining short for the stem face, then inset its entire profile.
        t += (1 - 2 * t) * inset / 5.05;
        double breadth = breadth(t), sheer = sheer(t);
        double width = (.54 - inset) * breadth * Math.sin(a * Math.PI * .50);
        return p(
                3.63 + side * width + .11 * (t - .5),
                -.17 + (sheer + .17) * Math.pow(a, 1.68) + inset,
                1.1 + inset + (5.05 - 2 * inset) * t);
    }

    private void hullPanel(double t, double next, double a, double b, int side, double inset) {
        hullVertex(t, a, side, inset);
        hullVertex(next, a, side, inset);
        hullVertex(next, b, side, inset);
        hullVertex(t, a, side, inset);
        hullVertex(next, b, side, inset);
        hullVertex(t, b, side, inset);
    }

    private void hullVertex(double t, double a, int side, double inset) {
        Point longitudinal =
                hull(Math.min(1, t + .002), a, side, inset)
                        .minus(hull(Math.max(0, t - .002), a, side, inset));
        Point transverse =
                hull(t, Math.min(1, a + .002), side, inset)
                        .minus(hull(t, Math.max(0, a - .002), side, inset));
        Point n = transverse.cross(longitudinal).unit().times(inset == 0 ? side : -side);
        mesh.vertex(
                hull(t, a, side, inset),
                n,
                2.5 * t,
                a,
                inset == 0 ? HULL : CANOE_WOOD,
                inset == 0 ? 0x71332d : 0xae8a67);
    }

    private void stem(double t, int side) {
        // The lining stops against a solid timber face before the outside planks meet.
        Point normal = p(0, 0, -side);
        for (int j = 6; j > 0; j--) {
            double top = j / 6., bottom = (j - 1) / 6.;
            Point a = hull(t, top, -side, HULL_THICKNESS), b = hull(t, top, side, HULL_THICKNESS);
            Point c = hull(t, bottom, side, HULL_THICKNESS), d = hull(t, bottom, -side, HULL_THICKNESS);
            stemVertex(a, normal);
            stemVertex(b, normal);
            stemVertex(c, normal);
            if (j > 1) {
                stemVertex(a, normal);
                stemVertex(c, normal);
                stemVertex(d, normal);
            }
        }
        Point left = hull(t, 1, -side, HULL_THICKNESS), right = hull(t, 1, side, HULL_THICKNESS);
        Point tip = hull(t, 1, side, 0), n = tip.minus(left).cross(right.minus(left)).unit();
        mesh.vertex(left, n, 0, 0, CANOE_WOOD, 0xe4be82);
        mesh.vertex(tip, n, .025, .035, CANOE_WOOD, 0xe4be82);
        mesh.vertex(right, n, .05, 0, CANOE_WOOD, 0xe4be82);
    }

    private void stemVertex(Point point, Point normal) {
        mesh.vertex(point, normal, .4 * point.y(), .5 + 2 * (point.x() - 3.63),
                CANOE_WOOD, 0xd2ac79);
    }

    private void seat(double station) {
        // Ash frame and woven cane: openings expose the ribs and water-side lighting below.
        Point l = hull(station, .86, -1, .028), r = hull(station, .86, 1, .028);
        double depth = .255, edge = .035, inner = .068, w = r.x() - l.x();
        int ash = 0xba916c, cane = 0xb99c70;
        for (int side = 0; side < 2; side++) {
            mesh.box(
                    l.x(),
                    l.y() - .03,
                    l.z() + (side == 0 ? -depth * .5 : depth * .5 - edge),
                    w,
                    .036,
                    edge,
                    CANOE_WOOD,
                    ash);
            mesh.box(
                    l.x() + (side == 0 ? inner : w - inner - edge),
                    l.y() - .03,
                    l.z() - depth * .5,
                    edge,
                    .036,
                    depth,
                    CANOE_WOOD,
                    ash);
        }
        double x0 = l.x() + inner + edge,
                x1 = r.x() - inner,
                z0 = l.z() - depth * .5 + edge,
                z1 = l.z() + depth * .5 - edge;
        double stride = .024;
        int cols = (int) ((x1 - x0) / stride), rows = (int) ((z1 - z0) / stride);
        for (int axis = 0; axis < 2; axis++) {
            int lines = axis == 0 ? cols : rows, segments = axis == 0 ? rows : cols;
            for (int i = 1; i < lines; i++)
                for (int k = 0; k < segments; k++) {
                    double x = axis == 0 ? x0 + (x1 - x0) * i / cols : x0 + (x1 - x0) * k / cols;
                    double z = axis == 0 ? z0 + (z1 - z0) * k / rows : z0 + (z1 - z0) * i / rows;
                    double sag =
                            .015
                                    * Math.sin(Math.PI * (x - x0) / (x1 - x0))
                                    * Math.sin(Math.PI * (z - z0) / (z1 - z0));
                    double weave = ((i + k + axis) % 2 == 0 ? .002 : -.002);
                    Point begin = p(x, l.y() - sag + weave, z);
                    Point end =
                            p(
                                    x + (axis == 0 ? 0 : (x1 - x0) / cols),
                                    l.y() - sag - weave,
                                    z + (axis == 0 ? (z1 - z0) / rows : 0));
                    Point across = axis == 0 ? p(.005, 0, 0) : p(0, 0, -.005);
                    mesh.quad(
                            begin.minus(across),
                            end.minus(across),
                            end.add(across),
                            begin.add(across),
                            CANOE_WOOD,
                            cane,
                            .08,
                            .02);
                }
        }
    }

    public void hullShell() {
        for (int side : new int[] {-1, 1}) {
            for (int i = 0; i < 28; i++) {
                double t = i / 28., t1 = (i + 1) / 28.;
                double from = side > 0 ? t1 : t, to = side > 0 ? t : t1;
                for (int j = 0; j < 6; j++) {
                    double a = j / 6., b = (j + 1) / 6.;
                    hullPanel(from, to, a, b, side, 0);
                    hullPanel(to, from, a, b, side, HULL_THICKNESS);
                }
                mesh.quad(hull(from, 1, side, 0), hull(to, 1, side, 0),
                        hull(to, 1, side, HULL_THICKNESS), hull(from, 1, side, HULL_THICKNESS),
                        CANOE_WOOD, 0xe4be82, t1 - t, .04);
            }
        }
        stem(0, -1);
        stem(1, 1);
    }

    public void canoe() {
        int start = mesh.count();
        hullShell();
        for (int side : new int[] {-1, 1}) {
            for (int i = 0; i < 28; i++) {
                double t = i / 28., t1 = (i + 1) / 28.;
                mesh.timber(
                        hull(t, 1, side, 0), hull(t1, 1, side, 0), .036, 7, CANOE_WOOD, 0xe4be82);
            }
            for (int rib = 2; rib < 17; rib++)
                for (int j = 0; j < 4; j++) {
                    double t = rib / 18.;
                    mesh.timber(
                            hull(t, j / 4., side, .055),
                            hull(t, (j + 1) / 4., side, .055),
                            .022,
                            5,
                            CANOE_WOOD,
                            0xe3af7b);
                }
        }
        seat(.245);
        seat(.755);
        Point left = hull(.50, .91, -1, .032), right = hull(.50, .91, 1, .032);
        mesh.timber(left, right, .028, 10, CANOE_WOOD, 0xb7895c);
        mesh.place(start, 3.63, 3.625, 0, 0, 0);
        // The paddle is articulated about the upper hand, in canoe space.
        mesh.taperedTimber(p(0, .015, 0), p(0, -.075, 0), .0115, PaddlePose.GRIP_RADIUS, 16, PADDLE, 0xcba47b);
        mesh.taperedTimber(p(0, -.075, 0), p(0, -1.25, 0), PaddlePose.GRIP_RADIUS, .018, 16, PADDLE, 0xcba47b);
        // A rounded palm grip seats across the curled fingers and leaves room for the thumb.
        for (int band = 0; band < 12; band++) {
            double u = Math.PI * band / 12, v = Math.PI * (band + 1) / 12;
            for (int side = 0; side < 16; side++) {
                double a = Math.PI * side / 8, b = Math.PI * (side + 1) / 8;
                gripVertex(u, a);
                gripVertex(v, a);
                gripVertex(v, b);
                gripVertex(u, a);
                gripVertex(v, b);
                gripVertex(u, b);
            }
        }
        for (int k = 0; k < 14; k++)
            for (int i = 0; i < 12; i++) {
                double u = k / 14.,
                        v = (k + 1) / 14.,
                        a = 2 * Math.PI * i / 12,
                        b = 2 * Math.PI * (i + 1) / 12;
                bladeVertex(u, a);
                bladeVertex(u, b);
                bladeVertex(v, b);
                bladeVertex(u, a);
                bladeVertex(v, b);
                bladeVertex(v, a);
            }
    }

    private void gripVertex(double u, double a) {
        double x = (.040 + PaddlePose.GRIP_RADIUS) * Math.cos(u);
        double cap = x - Math.clamp(x, -.040, .040);
        double radius = Math.sqrt(Math.max(0, PaddlePose.GRIP_RADIUS * PaddlePose.GRIP_RADIUS - cap * cap));
        double y = radius * Math.cos(a), z = radius * Math.sin(a);
        mesh.vertex(p(x, .015 + y, z), p(cap, y, z).unit(), 2.4 * x, 3.4 * z, PADDLE, 0xbb8e61);
    }

    private static Point bladeSection(double t, double a) {
        double width = .018 * (1 - t) + .112 * Math.pow(Math.max(0, Math.sin(Math.PI * t)), .68);
        double thickness = (.019 - .011 * t) * Math.min(1, (1 - t) * 12);
        return p(width * Math.cos(a), -PaddlePose.BLADE_START - PaddlePose.BLADE_LENGTH * t, thickness * Math.sin(a));
    }

    private void bladeVertex(double t, double angle) {
        double at = Math.min(.999, t);
        Point rim = bladeSection(at, angle + .01).minus(bladeSection(at, angle - .01));
        Point length =
                bladeSection(Math.min(1, at + .001), angle)
                        .minus(bladeSection(Math.max(0, at - .001), angle));
        mesh.vertex(
                bladeSection(t, angle),
                rim.cross(length).unit(),
                t * .62,
                .2 * Math.cos(angle),
                PADDLE,
                0xb1794e);
    }

}
