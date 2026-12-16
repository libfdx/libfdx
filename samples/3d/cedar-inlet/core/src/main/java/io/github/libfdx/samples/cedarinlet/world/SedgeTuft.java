package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.GRASS;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.Point;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;

import java.util.Random;

/** Curved, rooted sedge fans fitted individually to the local shoreline. */
final class SedgeTuft {
    static final double X = -1.41008, Z = 10.08542;
    private static final int FANS = 11;
    // Horizontal root position inside each of the four individual spray cutouts.
    private static final double[] ROOT_U = {.50, .05, .46, .46};
    private final SceneryMesh mesh;
    private final LakeTerrain terrain;
    private final double[] variation = new double[FANS * 8];


    SedgeTuft(SceneryMesh mesh, LakeTerrain terrain) {
        this.mesh = mesh;
        this.terrain = terrain;
    }

    static boolean atBoulder(double x, double z) {
        double dx = x - X, dz = z - Z;
        return dx * dx + dz * dz < .20 * .20;
    }

    private record Root(double x, double z, boolean verge) {}

    boolean fill() {
        if (terrain.blocksPlant(X, Z, .07, AlpineShore.surfaceHeight(X, Z))) return false;
        int start = mesh.count();
        var bed = new Root(X, Z, false);
        Random variation = new Random(41261);
        for (int i = 0; i < 62; i++) {
            double angle = i * 2.39996 + .6 * variation.nextDouble();
            double radius = Math.sqrt((i + .5) / 62);
            boolean dry = i > 30 && variation.nextDouble() < .18;
            int chart = dry ? 3 : variation.nextInt(3);
            double height = (.30 + .18 * variation.nextDouble()) * (1 - .50 * radius * radius);
            double width = (.13 + .10 * variation.nextDouble()) * (1 + .35 * radius);
            double lean = .026 + .17 * radius * radius + .04 * variation.nextDouble();
            double bearing = angle + (chart == 1 ? 0 : Math.PI * .46) + .75 * (variation.nextDouble() - .5);
            sprig(bed, angle, .16 * radius, bearing, height, width, lean, chart, 135 + variation.nextInt(25), GRASS);
        }
        for (int i = 0; i < 11; i++) {
            double angle = i * 2.39996 + .6 * variation.nextDouble();
            sprig(bed, angle, .16 * (1.05 + .24 * variation.nextDouble()), angle + .7 * variation.nextDouble(),
                    .055 + .045 * variation.nextDouble(), .13 + .085 * variation.nextDouble(),
                    .085 + .06 * variation.nextDouble(), i % 3 == 0 ? 3 : 2, 134 + variation.nextInt(21), GRASS);
        }
        return mesh.count() > start;
    }

    record Site(double x, double z, double size) {}

    Site plant(double x, double z, Random placement, boolean boulder) {
        double yaw = placement.nextDouble() * Math.PI * 2;
        double size = .21 + .26 * placement.nextDouble();
        boolean dry = placement.nextDouble() < .28;
        readVariation(placement);
        if (boulder) return fill() ? new Site(X, Z, size) : null;
        for (int attempt = 0; attempt < 6; attempt++) {
            double angle = yaw + attempt * 2.39996, offset = attempt == 0 ? 0 : .27 + .095 * attempt;
            double px = x + Math.cos(angle) * offset, pz = z + Math.sin(angle) * offset;
            double scale = attempt == 0 ? size : size * .82;
            if (!AlpineShore.canPlant(px, pz)
                    || terrain.blocksPlant(px, pz, .15 * scale + GroundCoverSite.WIND, AlpineShore.surfaceHeight(px, pz))
                    || attempt > 0 && terrain.nearGrassRoot(px, pz, .20)) continue;
            int first = mesh.count();
            int shoots = compact(new Root(px, pz, false), scale, yaw, dry);
            if (shoots >= 4) return new Site(px, pz, scale);
            mesh.truncate(first);
        }
        return null;
    }

    boolean verge(double x, double z, double size, Random seed) {
        int first = mesh.count();
        readVariation(seed);
        if (compact(new Root(x, z, true), size, seed.nextDouble() * Math.PI * 2, seed.nextDouble() < .53) >= 4)
            return true;
        mesh.truncate(first);
        return false;
    }

    private void readVariation(Random seed) {
        for (int i = 0; i < variation.length; i++) variation[i] = seed.nextDouble();
    }

    private int compact(Root bed, double size, double yaw, boolean dry) {
        int shoots = 0;
        double growth = .5 + .5 * Math.sin(.41 * bed.x + .35 * bed.z + .9 * Math.sin(.47 * bed.z) + .65 * Math.cos(yaw));
        double lee = 1.03 + .65 * Math.sin(.38 * bed.z - .21 * bed.x) + .48 * Math.sin(yaw);
        for (int i = 0; i < FANS; i++) {
            int v = i * 8;
            double angle = yaw + i * 2.39996 + .52 * variation[v];
            double facing = Math.cos(angle - lee);
            double radius = Math.sqrt((i + .5) / FANS) * (.80 + .31 * variation[v + 1]);
            double height = size * (.86 + .32 * variation[v + 2]) * (1 - .61 * radius * radius)
                    * (.71 + .45 * growth - .13 * facing);
            double width = size * (.75 + .49 * variation[v + 3]) * (1.18 - .18 * growth + .20 * radius);
            double lean = size * (.05 + .48 * radius * radius + .12 * variation[v + 4])
                    * (1.35 - .30 * growth + .55 * facing);
            double bearing = angle + Math.PI * .47 + .75 * (variation[v + 5] - .5);
            double pigment = variation[v + 6];
            int chart = dry && pigment < .47 ? 3 : (int) (pigment * 3);
            int shade = (dry ? 150 : 141) + (int) (26 * variation[v + 7]);
            if (sprig(bed, angle, size * .34 * radius, bearing, height, width, lean, 4 + chart,
                    shade, GRASS)) shoots++;
        }
        return shoots;
    }

    private boolean sprig(Root bed, double angle, double radius, double bearing, double height, double width,
                       double lean, int chart, int shade, int material) {
        boolean grouped = chart >= 4;
        int columns = grouped ? 2 : 4;
        int rows = grouped ? 2 : 5;
        double dx = Math.cos(angle), dz = Math.sin(angle);
        double acrossX = Math.cos(bearing), acrossZ = Math.sin(bearing);
        double rootU = grouped ? .5 : ROOT_U[chart];
        var vertices = new Leaf[(columns + 1) * (rows + 1)];
        for (int row = 0; row <= rows; row++) {
            double t = (double) row / rows;
            double rootX = bed.x + radius * dx, rootZ = bed.z + .8125 * radius * dz;
            for (int col = 0; col <= columns; col++) {
                double u = (double) col / columns;
                double side = (u - rootU) * width;
                double arc = lean * t * t;
                double twist = .14 * side * Math.sin(t * Math.PI);
                double x = rootX + acrossX * side + dx * arc - acrossZ * twist;
                double z = rootZ + acrossZ * side + dz * arc + acrossX * twist;
                double y = AlpineShore.surfaceHeight(x, z) + height * t;
                Point normal = p(.38 * dx + (u - .5) * acrossX, .86,
                        .38 * dz + (u - .5) * acrossZ).unit();
                double atlasU = grouped ? -5 - ((chart - 4) + u) * .25
                        : -3 - ((chart & 1) + .012 + .976 * u) * .25;
                double atlasV = grouped ? 1 - t : ((chart >> 1) + .012 + .976 * (1 - t)) * .5;
                int light = (int) Math.round(shade * (.47 + .57 * t) + 9 * t * t);
                int amber = grouped ? (int) Math.round(6 * t * t) : 0;
                int tint = (light + amber) << 16 | (light + amber / 2) << 8 | (light + 4 - 2 * amber);
                vertices[row * (columns + 1) + col] = new Leaf(p(x, y, z), normal, atlasU, atlasV, tint);
            }
        }
        for (int row = 0; row < rows; row++) {
            double x0 = Double.POSITIVE_INFINITY, z0 = x0, low = x0, x1 = -x0, z1 = -x0;
            for (int i = row * (columns + 1); i < (row + 2) * (columns + 1); i++) {
                Point p = vertices[i].position;
                x0 = Math.min(x0, p.x()); x1 = Math.max(x1, p.x());
                z0 = Math.min(z0, p.z()); z1 = Math.max(z1, p.z());
                low = Math.min(low, p.y());
            }
            double cx = (x0 + x1) * .5, cz = (z0 + z1) * .5;
            double span = .5 * Math.hypot(x1 - x0, z1 - z0) + GroundCoverSite.WIND;
            if (bed.verge && !Landing.onVerge(cx, cz, span)) return false;
            if (terrain.blocksPlant(cx, cz, span, low)) return false;
        }
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < columns; col++) {
                int a = row * (columns + 1) + col, c = a + columns + 1;
                if (row == 0) rootedTriangle(vertices[a], vertices[a + 1], vertices[c + 1], material);
                else {
                    vertex(vertices[a], material);
                    vertex(vertices[a + 1], material);
                    vertex(vertices[c + 1], material);
                }
                vertex(vertices[a], material);
                vertex(vertices[c + 1], material);
                vertex(vertices[c], material);
            }
        }
        return true;
    }

    // A broad fan can straddle the diagonal between two soil triangles. Subdivide its
    // ground edge only where the soil arches above the chord, keeping its actual root in contact.
    private void rootedTriangle(Leaf left, Leaf right, Leaf tip, int material) {
        Point a = left.position, b = right.position;
        Leaf last = left;
        for (double t = AlpineShore.nextGroundEdge(a, b, 0); t < .999999; t = AlpineShore.nextGroundEdge(a, b, t)) {
            double x = a.x() + t * (b.x() - a.x()), z = a.z() + t * (b.z() - a.z());
            double y = AlpineShore.surfaceHeight(x, z);
            if (y <= a.y() + t * (b.y() - a.y()) + .00015) continue;
            Point normal = left.normal.times(1 - t).add(right.normal.times(t)).unit();
            var mid = new Leaf(p(x, y, z), normal, left.u + t * (right.u - left.u), left.v, left.tint);
            vertex(last, material);
            vertex(mid, material);
            vertex(tip, material);
            last = mid;
        }
        vertex(last, material);
        vertex(right, material);
        vertex(tip, material);
    }

    private record Leaf(Point position, Point normal, double u, double v, int tint) {}

    private void vertex(Leaf leaf, int material) {
        mesh.vertex(leaf.position, leaf.normal, leaf.u, leaf.v, material, leaf.tint);
    }

}
