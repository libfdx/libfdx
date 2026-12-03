package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh.Point;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;
import static java.lang.Math.*;

/** The open and folded shapes share feather roots, UVs and markings at all three resolutions. */
final class BirdModel {
    static final int MATERIAL = 41;
    private static final int BODY = 0, WING = 1, TAIL = 2, EYE = 3, BILL = 4, FOOT = 5, CREST = 6, COVERT = 7;
    private static final Point UP = p(0, 1, 0);
    // Longitudinal body profile: from the rump through the breast, nape and forehead.
    private static final double[] Z = {-.52, -.46, -.31, -.11, .09, .22, .29, .38, .47, .55, .59};
    private static final double[] Y = {.24, .24, .245, .255, .28, .32, .385, .432, .442, .42, .397};
    private static final double[] RX = {.016, .087, .154, .183, .18, .153, .134, .145, .134, .087, .021};
    private static final double[] RY = {.023, .088, .136, .164, .176, .151, .132, .139, .13, .083, .022};
    private final SceneryMesh mesh;
    private final BirdSpecies bird;
    private final int lod;

    BirdModel(SceneryMesh mesh, BirdSpecies bird, int lod) {
        this.mesh = mesh;
        this.bird = bird;
        this.lod = lod;
    }

    private record Vertex(Point open, Point folded, Point normal, double u, double v, int part, int color) {
    }

    void build() {
        int length = detail(37, 17, 8), girth = detail(48, 24, 8);
        for (int i = 0; i < length; i++)
            for (int j = 0; j < girth; j++) {
                double a = i / (double) length, b = (i + 1.) / length, u = j / (double) girth, v = (j + 1.) / girth;
                quad(body(a, u), body(a, v), body(b, v), body(b, u));
            }
        for (int side : new int[] {-1, 1}) {
            wing(side);
            tail(side);
            if (lod < 2) eye(side);
            if (lod < 2) foot(side);
        }
        bill();
        if (bird == BirdSpecies.BELTED_KINGFISHER) crest();
    }

    private int detail(int close, int middle, int far) {
        return lod == 0 ? close : lod == 1 ? middle : far;
    }

    private static double curve(double[] values, double t) {
        double a = clamp(t, 0., 1.) * (values.length - 1);
        int i = min((int) a, values.length - 2);
        double f = a - i, p0 = values[max(0, i - 1)], p1 = values[i], p2 = values[i + 1],
               p3 = values[min(values.length - 1, i + 2)];
        return p1 + .5 * f * ((p2 - p0) + f * (2 * p0 - 5 * p1 + 4 * p2 - p3 + f * (3 * (p1 - p2) + p3 - p0)));
    }

    private Point bodyPoint(double t, double u) {
        double a = 2 * PI * u, full = bird == BirdSpecies.BARN_SWALLOW ? .94 : 1.15;
        double skull = smooth(.44, .66, t) * (1 - smooth(.84, 1, t));
        double breast = sin(PI * clamp((t - .10) / .54, 0., 1.));
        double cheek = bird == BirdSpecies.BARN_SWALLOW ? .03 : bird == BirdSpecies.BELTED_KINGFISHER ? .27 : .37;
        double crown = bird == BirdSpecies.BELTED_KINGFISHER ? .068
                : bird == BirdSpecies.BLACK_CAPPED_CHICKADEE ? .041
                                                             : 0;
        return p(full * curve(RX, t) * (1 + cheek * skull) * cos(a),
                curve(Y, t) + crown * skull + full * curve(RY, t) * (1 + .22 * breast + cheek * skull) * sin(a),
                curve(Z, t) * bird.head / .59);
    }

    private Vertex body(double t, double u) {
        Point q = bodyPoint(t, u);
        Point n = bodyPoint(t, u + .001)
                          .minus(bodyPoint(t, u - .001))
                          .cross(bodyPoint(t + .001, u).minus(bodyPoint(t - .001, u)))
                          .unit();
        double up = sin(2 * PI * u);
        int color = mix(bird.belly, bird.mantle, smooth(-.33, .26, up));
        if (bird == BirdSpecies.BARN_SWALLOW) {
            if (t > .47) color = mix(color, 0x283b49, smooth(-.75, -.36, up));
            double throat = smooth(.47, .60, t) * (1 - smooth(-.13, .14, up));
            color = mix(color, 0xb46f45, throat);
            color = mix(color, 0x9e6543, smooth(.79, .91, t) * smooth(.12, .55, up));
        } else if (bird == BirdSpecies.BLACK_CAPPED_CHICKADEE) {
            double face = smooth(.42, .55, t);
            color = mix(color, 0xf5f0df, face);
            color = mix(color, 0x252825, face * smooth(.04, .15, up));
            color = mix(color, 0x302f2c, smooth(.48, .58, t) * (1 - smooth(-.58, -.38, up)));
        } else {
            color = mix(
                    color, 0xf3eee0, smooth(.35, .41, t) * (1 - smooth(.54, .60, t)) * (1 - smooth(.60, .86, up)));
            color = mix(
                    color, 0x586f80, smooth(.20, .26, t) * (1 - smooth(.36, .40, t)) * (1 - smooth(-.30, .05, up)));
            color = mix(color, 0xf6f1e6, smooth(.55, .68, t) * (1 - smooth(-.65, -.41, up)));
        }
        return new Vertex(q, q, n, u, 1 - t, BODY, color);
    }

    private static double smooth(double lo, double hi, double value) {
        double f = clamp((value - lo) / (hi - lo), 0., 1.);
        return f * f * (3 - 2 * f);
    }

    private static int mix(int a, int b, double t) {
        int rgb = 0;
        for (int shift = 0; shift < 24; shift += 8)
            rgb |= (int) round(((a >> shift) & 255) * (1 - t) + ((b >> shift) & 255) * t) << shift;
        return rgb;
    }

    private Point panel(int side, double span, double chord, boolean folded) {
        if (folded) {
            double taper = pow(1 - span, .68);
            return p(side * (.054 + .162 * taper + .071 * sin(PI * span) + .026 * sin(PI * chord) * taper),
                    .345 + .078 * sin(PI * span) + (.115 - .256 * chord) * taper,
                    .24 - (.87 + .20 * bird.sweep) * span - .41 * chord * taper);
        }
        double lead = .22 + .17 * sin(PI * span) - bird.sweep * span * span;
        double width = .52 * pow(max(0, 1 - span), bird == BirdSpecies.BARN_SWALLOW ? .68 : .48) + .025;
        return p(side * (.11 + bird.wing * span),
                .32 + .065 * sin(PI * span) + .045 * sin(PI * chord) - .036 * chord, lead - width * chord);
    }

    private Point wingSurface(int side, double span, double chord, boolean folded, boolean underside) {
        double coverage = lod == 2 ? .83 : .69 - .17 * span;
        Point surface = panel(side, span, coverage * chord, folded);
        if (!underside) return surface;
        // The muscular leading edge rounds into the thin vanes toward the tip and trailing edge.
        double thickness = .090 * pow(1 - span, .72) * sqrt(max(0, sin(PI * clamp(chord, 0., 1.))));
        return folded ? surface.add(p(-side * thickness * .78, -thickness * .38, 0))
                      : surface.add(p(0, -thickness, 0));
    }

    private Vertex covert(int side, double s, double c, boolean underside) {
        Point q = wingSurface(side, s, c, false, underside), f = wingSurface(side, s, c, true, underside);
        Point n = wingSurface(side, min(1, s + .001), c, false, underside)
                          .minus(wingSurface(side, max(0, s - .001), c, false, underside))
                          .cross(wingSurface(side, s, c + .001, false, underside)
                                          .minus(wingSurface(side, s, c - .001, false, underside)))
                          .times(underside ? -side : side)
                          .unit();
        int tone = underside ? mix(bird.quill, bird.belly, .33 - .14 * s)
                             : mix(bird.mantle, bird.quill, .18 + .35 * c);
        return new Vertex(q, f, n, s, c, COVERT, tone);
    }

    private void wing(int side) {
        int span = detail(13, 7, 4), chords = detail(4, 2, 1);
        for (int j = 0; j < span; j++)
            for (int i = 0; i < chords; i++) {
                double a = j / (double) span, b = (j + 1.) / span;
                double c = .5 * (1 - cos(PI * i / chords)), d = .5 * (1 - cos(PI * (i + 1) / chords));
                quad(covert(side, a, c, false), covert(side, b, c, false), covert(side, b, d, false),
                        covert(side, a, d, false));
                if (lod < 2)
                    quad(covert(side, a, d, true), covert(side, b, d, true), covert(side, b, c, true),
                            covert(side, a, c, true));
            }
        int rows = lod == 0 ? 2 : 1;
        for (int row = 0; row < rows; row++) {
            int count = row == 0 ? detail(17, 10, 4) : 13;
            for (int j = 0; j < count; j++) {
                double to = (j + 1.) / count, from = to * (.66 - .21 * to), chord = row == 0 ? 1. : .73;
                if (row == 1) {
                    from = .68 * to;
                    to *= .93;
                }
                double lift = row == 0 ? .004 : .020;
                Point off = p(0, lift + (count - j) * .00065, 0);
                Point a = panel(side, from, .17, false).add(off), b = panel(side, to, chord, false).add(off);
                Point af = panel(side, from, .17, true).add(off), bf = panel(side, to, chord, true).add(off);
                Point line = b.minus(a);
                Point across = p(-line.z() * side, 0, line.x() * side).unit();
                int color = mix(bird.quill, bird.mantle, row == 0 ? .04 + .23 * (1 - to) : .72);
                feather(a, b, af, bf, across, p(side * .22, -.97, .04), bird.wing * (row == 0 ? .94 : .68) / count,
                        row == 0 ? .049 : .041, color, WING, row == 0 ? .11 : .19);
            }
        }
    }

    private void tail(int side) {
        int count = detail(6, 4, 2);
        for (int i = 0; i < count; i++) {
            double k = (i + .45) / count;
            double length =
                    bird.tail * (bird == BirdSpecies.BARN_SWALLOW ? .72 + .48 * pow(k, 2.6) : 1. - .12 * k * k);
            Point a = p(side * .040 * k, .242, -.32);
            Point b = p(side * (.018 + .20 * k), .22 + .027 * k, -length);
            Point bf = p(side * (.007 + .119 * k), .34 + .072 * k, -length);
            feather(a, b, a, bf, p(side, 0, 0), p(side, 0, 0), .18 / count, .13 / count,
                    mix(bird.quill, bird.mantle, .10 + .22 * k), TAIL, .15);
        }
    }

    // Each vane has a raised shaft, asymmetric barbs and a rounded or pointed free tip.
    private void feather(Point root, Point tip, Point foldedRoot, Point foldedTip, Point across, Point foldedAcross,
            double width, double foldedWidth, int color, int part, double edge) {
        int rows = detail(9, 5, 2), cols = detail(4, 2, 2);
        Vertex[] previous = new Vertex[cols + 1], current = new Vertex[cols + 1];
        for (int j = 0; j <= rows; j++) {
            double t = j / (double) rows;
            if (j == rows - 1 && rows >= 5) t = .965;
            double profile = .025 + .975 * pow(max(0, sin(PI * pow(t, .85))), .42);
            for (int i = 0; i <= cols; i++) {
                double u = i / (double) cols, offset = 2 * u - 1, asym = offset < 0 ? .82 : 1.04;
                double ridge = profile * (1 - abs(offset)) * .012;
                Point a = root.add(tip.minus(root).times(t))
                                  .add(across.times(width * profile * offset * asym))
                                  .add(p(0, ridge, 0));
                Point f = foldedRoot.add(foldedTip.minus(foldedRoot).times(t))
                                  .add(foldedAcross.times(foldedWidth * profile * offset * asym))
                                  .add(p(0, ridge, 0));
                Point n = UP.add(across.times(offset * .18)).unit();
                int tone = mix(color, 0xc2bbb0, edge * (.7 * pow(abs(offset), 4) + .3 * t));
                if (bird == BirdSpecies.BELTED_KINGFISHER && part == WING)
                    tone = mix(tone, 0xc5c6bb, .58 * smooth(.81, .92, t) * (1 - smooth(.96, 1, t)));
                if (bird == BirdSpecies.BLACK_CAPPED_CHICKADEE && (part == WING || part == TAIL))
                    tone = mix(tone, 0xd3cfc2, .68 * pow(abs(offset), 4) * smooth(.23, .70, t));
                current[i] = new Vertex(a, f, n, u, 1 - t, part, tone);
                if (j > 0 && i > 0) quad(previous[i - 1], previous[i], current[i], current[i - 1]);
            }
            Vertex[] swap = previous;
            previous = current;
            current = swap;
        }
    }

    private void eye(int side) {
        Point center = bodyPoint(.78, .040);
        double radius = bird == BirdSpecies.BELTED_KINGFISHER ? .031 : .035;
        Point axis = p(side * .94, .21, .27).unit(), right = p(-side * .27, 0, .94).unit(),
              up = axis.cross(right).unit();
        Point seat = p(side * center.x(), center.y(), center.z());
        int slices = detail(24, 12, 6);
        for (int j = 0; j < 4; j++)
            for (int i = 0; i < slices; i++)
                quad(eyePoint(seat, axis, right, up, radius, j, i, slices),
                        eyePoint(seat, axis, right, up, radius, j, i + 1, slices),
                        eyePoint(seat, axis, right, up, radius, j + 1, i + 1, slices),
                        eyePoint(seat, axis, right, up, radius, j + 1, i, slices));
    }

    private Vertex eyePoint(
            Point center, Point axis, Point right, Point up, double radius, int row, int i, int count) {
        double t = row * .25, a = i * 2 * PI / count;
        Point radial = right.times(cos(a)).add(up.times(sin(a)));
        Point q =
                center.add(radial.times(radius * (1 - t))).add(axis.times(radius * (.08 + .34 * sin(t * PI * .5))));
        return new Vertex(q, q, axis.add(radial.times((1 - t) * .65)).unit(), .5 + .5 * (1 - t) * cos(a),
                .5 + .5 * (1 - t) * sin(a), EYE,
                row == 0           ? 0x4b453a
                        : row == 1 ? 0x28241e
                                   : 0x101313);
    }

    private void bill() {
        int rows = detail(8, 4, 2), sides = detail(14, 8, 4);
        for (int j = 0; j < rows; j++)
            for (int i = 0; i < sides; i++)
                quad(billPoint(j / (double) rows, i / (double) sides),
                        billPoint(j / (double) rows, (i + 1.) / sides),
                        billPoint((j + 1.) / rows, (i + 1.) / sides),
                        billPoint((j + 1.) / rows, i / (double) sides));
    }

    private Vertex billPoint(double t, double u) {
        double a = 2 * PI * u, w = pow(1 - t, .80), h = sin(a);
        double depth = bird == BirdSpecies.BELTED_KINGFISHER ? .071 : .045;
        Point q = p(.079 * w * cos(a), .400 - .022 * t + w * h * (h > 0 ? depth : depth * .70),
                bird.head * (.88 + .12 * t) + bird.bill * t);
        return new Vertex(q, q, p(cos(a), 1.45 * h, .15).unit(), 0, 0, BILL,
                abs(h) < .15    ? 0x292727
                        : h > 0 ? 0x42474b
                                : 0x655d53);
    }

    private void crest() {
        int count = detail(11, 7, 3);
        for (int i = 0; i < count; i++) {
            double s = 2. * (i + .5) / count - 1;
            Point a = p(.105 * s, .611 - .047 * s * s, .46),
                  b = p(.135 * s, .623 - .052 * s * s + .020 * cos(i * 2.4), .19 + .066 * s * s);
            feather(a, b, a, b, p(1, 0, 0), p(1, 0, 0), .042, .042, mix(bird.mantle, 0x35464f, .34), CREST, .14);
        }
    }

    private void foot(int side) {
        double x = .073 * side;
        Point knee = p(x, .163, -.015), ankle = p(x, .042, .020), toe = p(x, .014, .042);
        limb(knee, ankle, .012, .009);
        limb(ankle, toe, .009, .008);
        for (int j = -1; j <= 2; j++) {
            boolean back = j == 2;
            double dir = back ? -1 : 1;
            Point joint = p(x + (back ? 0 : j * .024), .008, .042 + dir * (back ? .063 : .066));
            Point claw = p(joint.x() + (back ? 0 : j * .010), .001, joint.z() + dir * .023);
            limb(toe, joint, .0065, .0045);
            limb(joint, claw, .005, .001);
        }
    }

    private void limb(Point a, Point b, double ra, double rb) {
        Point axis = b.minus(a).unit(), u = axis.cross(p(1, 0, 0)).unit(), v = axis.cross(u);
        int sides = lod == 0 ? 6 : 3;
        for (int i = 0; i < sides; i++) {
            Point n = u.times(cos(i * 2 * PI / sides)).add(v.times(sin(i * 2 * PI / sides)));
            Point m = u.times(cos((i + 1) * 2 * PI / sides)).add(v.times(sin((i + 1) * 2 * PI / sides)));
            quad(leg(a.add(n.times(ra)), n), leg(a.add(m.times(ra)), m), leg(b.add(m.times(rb)), m),
                    leg(b.add(n.times(rb)), n));
        }
    }

    private Vertex leg(Point folded, Point n) {
        Point open = p(folded.x(), .144 + .15 * folded.y(), -.20 + .80 * folded.y() + .22 * folded.z());
        return new Vertex(open, folded, n, 0, 0, FOOT, 0x6b6057);
    }

    private void quad(Vertex a, Vertex b, Vertex c, Vertex d) {
        emit(a);
        emit(b);
        emit(c);
        emit(a);
        emit(c);
        emit(d);
    }

    // Two exactly representable 24-bit integers carry UVs, a folded rig position, and the part.
    private void emit(Vertex v) {
        Point f = v.folded;
        int x = (int) round(clamp((f.x() + 1.) * .5, 0., 1.) * 511),
            y = (int) round(clamp(f.y() + .18, 0., 1.) * 511);
        int z = (int) round(clamp((f.z() + 1.5) / 3., 0., 1.) * 1023);
        int u = (int) round(255 * v.u) | x << 8 | (y & 127) << 17;
        int w = (int) round(255 * v.v) | z << 8 | (y >> 7) << 18 | v.part << 20;
        mesh.vertex(v.open, v.normal, u, w, MATERIAL, v.color);
    }

}
