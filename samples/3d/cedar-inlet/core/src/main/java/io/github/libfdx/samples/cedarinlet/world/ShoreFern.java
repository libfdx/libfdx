package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.GRASS;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.Point;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;

import java.util.Random;

/** Sword fern crowns built around curved, folded midribs and two scanned fronds in the understory atlas. */
final class ShoreFern {
    static final double X = 3.663520, Z = 15.684443;
    private final SceneryMesh mesh;
    private final LakeTerrain terrain;
    private final Frond[] crown;
    private final int rows, columns;
    private final double stemV;

    private record Frond(double angle, double length, double reach, double rise, double drop,
                         double bend, double roll, double width, int scan, int pigment) {
        Frond turn(double radians) {
            return new Frond(angle + radians, length, reach, rise, drop, bend, roll, width, scan, pigment);
        }

    }

    ShoreFern(SceneryMesh mesh, LakeTerrain terrain) {
        this(mesh, terrain, 16, 28, 4, .988);
        var seed = new Random(34861);
        for (int i = 0; i < crown.length; i++) {
            double outer = i / (double) (crown.length - 1);
            boolean young = i == 3 || i == 8 || i == 11;
            crown[i] = new Frond(.41 + 2.39996 * i + .41 * seed.nextDouble(),
                    (.295 + .065 * outer + .075 * seed.nextDouble()) * (young ? .60 : 1), .48 + .48 * outer,
                    1.15 + .22 * seed.nextDouble(), .49 + .62 * outer,
                    (seed.nextDouble() - .5) * 1.02, (seed.nextDouble() - .5) * .71,
                    .123 + .047 * seed.nextDouble(), i % 2, (int) (seed.nextDouble() * 22));
        }
    }

    private ShoreFern(SceneryMesh mesh, LakeTerrain terrain, int fronds, int rows, int columns, double stemV) {
        this.mesh = mesh;
        this.terrain = terrain;
        this.crown = new Frond[fronds];
        this.rows = rows;
        this.columns = columns;
        this.stemV = stemV;
    }

    static ShoreFern varied(SceneryMesh mesh, LakeTerrain terrain, double size, Random layout, boolean distant) {
        // Keep the bank's original yaw and eight pairs of direction/length draws. Extra growth
        // varies independently, so changing the number of young fronds cannot move the next plant.
        double yaw = layout.nextDouble() * Math.PI * 2;
        var growth = new Random((long) (yaw * 67108864));
        // Both scans contain an opaque stem here. It stays visible down to the soil on the narrower strips.
        var fern = new ShoreFern(mesh, terrain, 10 + growth.nextInt(4), distant ? 3 : 14, distant ? 1 : 2, .958);
        double reach = .76 + .27 * growth.nextDouble(), rise = 1.10 + .26 * growth.nextDouble();
        double bend = (growth.nextDouble() - .5) * .56;
        for (int i = 0; i < fern.crown.length; i++) {
            boolean young = i >= 8;
            var traits = young ? growth : layout;
            double angle = yaw + 2.39996 * i + .50 * traits.nextDouble();
            double length = size * (.76 + .43 * traits.nextDouble()) * (young ? .45 + .20 * growth.nextDouble() : 1);
            double spread = young ? .44 : .82 + .20 * growth.nextDouble();
            double drop = young ? .44 + .23 * growth.nextDouble() : rise - (.12 + .30 * growth.nextDouble());
            fern.crown[i] = new Frond(angle, length, reach * spread, rise, drop,
                    bend + (growth.nextDouble() - .5) * .86, (growth.nextDouble() - .5) * .72,
                    .120 + .050 * growth.nextDouble(), growth.nextInt(2), growth.nextInt(23));
        }
        return fern;
    }

    /** Keep the reviewed crown on the gravel below the landing. */
    boolean plant() {
        for (int i = 0; i < 240; i++) {
            double distance = .065 * Math.sqrt(i), angle = i * 2.39996;
            double x = X + distance * Math.cos(angle), z = Z + distance * Math.sin(angle);
            if (plantAt(x, z, 9)) return true;
        }
        return false;
    }

    boolean plantAt(double x, double z, int minimumFronds) {
        double ground = AlpineShore.surfaceHeight(x, z);
        if (ground < .16 || terrain.blocksPlant(x, z, .045, ground)) return false;
        double[] lengths = new double[crown.length];
        Frond[] fitted = new Frond[crown.length];
        int count = 0;
        double radius = 0;
        for (int j = 0; j < crown.length; j++) {
            var f = crown[j];
            for (double length = f.length; length >= .64 * f.length && lengths[j] == 0; length *= .82) {
                for (int turn = 0; turn < 3; turn++) {
                    var candidate = turn == 0 ? f : f.turn((turn == 1 ? .32 : -.32) * (j % 2 == 0 ? 1 : -1));
                    if (!clear(x, z, candidate, length)) continue;
                    fitted[j] = candidate;
                    lengths[j] = length;
                    radius = Math.max(radius, Math.hypot(.014 + length * f.reach, length * f.width));
                    count++;
                    break;
                }
            }
        }
        if (count < minimumFronds) return false;
        for (int j = 0; j < crown.length; j++)
            if (lengths[j] > 0) frond(x, z, fitted[j], lengths[j], GRASS);
        terrain.reserveGrass(x, z, radius + GroundCoverSite.WIND);
        return true;
    }

    static void basin(SceneryMesh mesh, boolean distant) {
        var growth = new Random(9124);
        for (int plant = 0; plant < 2; plant++) {
            double x = plant == 0 ? .56 : -.39, z = plant == 0 ? .31 : .43;
            var fern = varied(mesh, null, plant == 0 ? .91 : .64, growth, distant);
            // The same four outer fronds carry the silhouette through the distance transition.
            for (int i = 0; i < (distant ? 8 : fern.crown.length); i += distant ? 2 : 1) {
                var f = fern.crown[i];
                fern.frond(x, z, f, f.length, distant ? 37 : GRASS);
            }
        }
    }

    private static Point spine(double x, double z, Frond f, double length, double t) {
        double a = f.angle + f.bend * t;
        double run = .014 + length * f.reach * (.28 * t + .72 * t * t);
        return p(x + Math.cos(a) * run, length * (f.rise * t - f.drop * t * t), z + Math.sin(a) * run);
    }

    private static double spread(double t) {
        double u = Math.clamp((t - .09) / .34, 0., 1.);
        return .015 + .985 * u * u * (3 - 2 * u);
    }

    private boolean clear(double x, double z, Frond f, double length) {
        Point a = spine(x, z, f, length, 0);
        double root = AlpineShore.surfaceHeight(a.x(), a.z()) - .003;
        for (int i = 1; i <= 8; i++) {
            double t = i / 8.;
            Point b = spine(x, z, f, length, t);
            double r = length * f.width * spread(t) + .5 * Math.hypot(a.x() - b.x(), a.z() - b.z()) + GroundCoverSite.WIND;
            double low = root + Math.min(a.y(), b.y()) - length * f.width * spread(t) * .99;
            if (terrain.blocksPlant((a.x() + b.x()) * .5, (a.z() + b.z()) * .5, r, low)) return false;
            a = b;
        }
        return true;
    }

    private record Sample(Point position, Point normal, double u, double v, int tint) {}

    private void frond(double x, double z, Frond f, double length, int material) {
        Point origin = spine(x, z, f, length, 0);
        double[] roots = new double[columns + 1];
        for (int j = 0; j <= columns; j++) {
            double side = 2. * j / columns - 1, across = length * f.width * spread(0) * side;
            double soil = terrain == null ? 0 : AlpineShore.windwardGround(
                    origin.x() - Math.sin(f.angle) * across, origin.z() + Math.cos(f.angle) * across, 1 - stemV);
            roots[j] = soil - across * (f.roll + .34 * Math.sin(f.angle) - .185 * side);
        }
        Sample[][] leaf = new Sample[rows + 1][columns + 1];
        double rise = 0;
        for (int i = 0; i <= rows; i++) {
            double t = i / (double) rows, open = spread(t), angle = f.angle + f.bend * t;
            double v = stemV - (stemV - .020) * t;
            Point axis = spine(x, z, f, length, t);
            double reach = f.reach * (.28 + 1.44 * t), lift = f.rise - 2 * f.drop * t;
            double roll = f.roll + .34 * Math.sin(Math.PI * t + f.angle);
            double centerU = f.scan == 0 ? .633 + .028 * t : .885 - .024 * t;
            for (int j = 0; j <= columns; j++) {
                double side = 2. * j / columns - 1, width = length * f.width * open;
                double across = width * side, sx = -Math.sin(angle), sz = Math.cos(angle);
                double px = axis.x() + sx * across, pz = axis.z() + sz * across;
                double fold = roll - .37 * side;
                double y = roots[j] + axis.y() + across * (roll - .185 * side);
                // Lift the whole arch toward open air on an uphill bank. Each point keeps the
                // curvature of its midrib, even where the terrain changes inclination abruptly.
                if (i > 0 && terrain != null) {
                    double support = AlpineShore.windwardGround(px, pz, 1 - v) + length * .035 * t;
                    rise = Math.max(rise, (support - y) / t);
                }
                Point n = p(-lift * Math.cos(angle) - reach * fold * sx, reach,
                        -lift * Math.sin(angle) - reach * fold * sz);
                int light = (int) (31 * t + 12 * open - 6 * Math.abs(side)) + f.pigment;
                int tint = (163 + light) << 16 | (139 + light) << 8 | (135 + light);
                leaf[i][j] = new Sample(p(px, y, pz), n, -1 - centerU - .103 * open * side, v, tint);
            }
        }
        for (int i = 0; i <= rows; i++) {
            double t = i / (double) rows, angle = f.angle + f.bend * t;
            Point lift = p(0, rise * t, 0), tilt = p(-rise / length * Math.cos(angle), 0, -rise / length * Math.sin(angle));
            Sample[] row = leaf[i];
            for (int j = 0; j <= columns; j++) {
                var v = row[j];
                row[j] = new Sample(v.position.add(lift), v.normal.add(tilt).unit(), v.u, v.v, v.tint);
            }
            if (i > 0) for (int j = 0; j < columns; j++) {
                var previous = leaf[i - 1];
                vertex(previous[j], material); vertex(row[j], material); vertex(row[j + 1], material);
                vertex(previous[j], material); vertex(row[j + 1], material); vertex(previous[j + 1], material);
            }
        }
    }

    private void vertex(Sample v, int material) {
        mesh.vertex(v.position, v.normal, v.u, v.v, material, v.tint);
    }

}
