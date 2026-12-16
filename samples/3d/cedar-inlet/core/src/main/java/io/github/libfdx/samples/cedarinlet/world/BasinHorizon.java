package io.github.libfdx.samples.cedarinlet.world;

import java.util.Arrays;
import java.util.Random;

import static io.github.libfdx.samples.cedarinlet.world.MountainBasin.*;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** Scenic foothills beyond the survey. Only the inner, measured square is navigable. */
final class BasinHorizon {
    // Resolve the outer bank at survey pitch. Beyond it there is no water and the rows spread out.
    static final int BANK = 10;
    private static final int HALF = SAMPLES / 2, BORDER = BANK + 18;
    private static final int SIDE = SAMPLES + 2 * BORDER, CENTRE = SIDE / 2;
    private static final int GRID = BasinRidges.GRID;
    private static final double EDGE = HALF * SPACING, GROWTH = 17.6;

    private static final class Site {
        final Point p;
        final double u, v;
        Point normal;
        int rim = -1;

        Site(Point p, double u, double v) {
            this.p = p;
            this.u = u;
            this.v = v;
        }

        void emit(SceneryMesh mesh, int[] boundary) {
            if (rim >= 0) mesh.repeatVertex(boundary[rim]);
            else {
                int soil = (int) Math.round(31 * (1 - smooth((p.y() - 150) / 450)));
                mesh.vertex(p, normal, u, v, MATERIAL, HeadwallRidge.FLAT | (soil << 3));
            }
        }

    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0., 1.);
        return t * t * (3 - 2 * t);
    }

    private static double metres(int cell) {
        int extra = Math.max(0, Math.abs(cell) - HALF - BANK);
        return cell * SPACING + Math.copySign(GROWTH * extra * extra, cell);
    }

    private static Site site(LakeTerrain lake, int col, int row) {
        double east = metres(col), south = metres(row);
        Site summit = field(lake, east, south);
        int extra = Math.max(Math.abs(col), Math.abs(row)) - HALF - BANK;
        if (extra <= 0) return summit;

        // Keep the crest between coarse rows. Each sample stays within 43% of the smaller
        // adjacent interval, so neighbouring rows cannot pass through each other.
        double step = .215 * (SPACING + GROWTH * (2 * extra - 1));
        boolean alongEast = Math.abs(row) < Math.abs(col);
        for (int k = -2; k <= 2; k++) {
            if (k == 0) continue;
            Site candidate = field(lake, east + (alongEast ? k * step : 0), south + (alongEast ? 0 : k * step));
            if (candidate.p.y() > summit.p.y()) summit = candidate;
        }
        return summit;
    }

    private static double height(LakeTerrain lake, double u, double v, boolean surveyDiagonal) {
        int x = Math.min(SAMPLES - 2, (int) u), z = Math.min(SAMPLES - 2, (int) v);
        return LakeTerrain.triangleHeight(lake.basinSample(x, z), lake.basinSample(x + 1, z),
                lake.basinSample(x + 1, z + 1), lake.basinSample(x, z + 1),
                u - x, v - z, surveyDiagonal && lake.alternateBankDiagonal(z * SAMPLES + x));
    }

    private static double fold(double metres) {
        double span = SAMPLES - 1;
        return span - Math.abs(span - Math.abs(HALF + metres / SPACING));
    }

    private static Site field(LakeTerrain lake, double east, double south) {
        // Round the outer corners under the sky dome without moving any surveyed point.
        double r = Math.hypot(east, south);
        if (r > 14300) {
            double scale = (14300 + 2820 * (1 - Math.exp((14300 - r) / 2820))) / r;
            east *= scale;
            south *= scale;
            r *= scale;
        }

        // Continue the local contours, soil and forest in the same chart. The shear turns
        // valleys as they cross the edge. Raise negative elevations gradually to a dry shore.
        double x = east - Math.clamp(east, -EDGE, EDGE), z = south - Math.clamp(south, -EDGE, EDGE);
        double depth = Math.max(Math.abs(x), Math.abs(z));
        double u = fold(east - 2.31 * x - .48 * z), v = fold(south - 2.19 * z + .79 * x);
        double h = height(lake, u, v, false);
        double run = Math.sin(.008 * south + .006 * east + .72 * Math.sin(.019 * south));
        double rise = smooth(depth / ((.79 + .21 * run) * BANK * SPACING));
        double valley = h + (.5 * (Math.sqrt(h * h + 4200) - h) + 16) * rise;

        // A second, curved cut through the measured relief supplies the distant skyline.
        // Let the range descend again before the last row, especially west of the high divide.
        double a = Math.atan2(south, east);
        double phase = 2 * a + Math.toRadians(151) + .2 * Math.sin(3 * a + 1.6) + .000072 * (r - 12400);
        double radius = (8070 - .57 * (r - 10000) + 212 * Math.sin(7 * a + .00027 * r)) / SPACING;
        double ridge = height(lake, HALF + radius * Math.cos(phase), HALF + radius * Math.sin(phase), true);
        double descent = smooth((r - 12700) / 4040), west = smooth(-1.66 * east / r);
        double crest = 95 + (.483 - .193 * west) * (1 - .77 * descent)
                * (ridge + Math.sqrt(ridge * ridge + 34000));
        double y = valley + (crest - valley) * smooth(depth / 2594);
        return new Site(p(east * COS + south * SIN, y, south * COS - east * SIN), u / (SAMPLES - 1), v / (SAMPLES - 1));
    }

    static float bankHeight(LakeTerrain lake, int col, int row) {
        if (col >= 0 && col < SAMPLES && row >= 0 && row < SAMPLES) return lake.basinSample(col, row);
        return field(lake, (col - HALF) * SPACING, (row - HALF) * SPACING).p.y();
    }

    // Clockwise on the fine grid, starting at the north-west corner.
    private static int rim(double u, double v) {
        if (v == 0) return (int) Math.round(u * GRID);
        if (u == 1) return GRID + (int) Math.round(v * GRID);
        if (v == 1) return 3 * GRID - (int) Math.round(u * GRID);
        return 4 * GRID - (int) Math.round(v * GRID);
    }

    private static int[] boundary(SceneryMesh mesh, float[] data) {
        int[] indices = new int[4 * GRID];
        Arrays.fill(indices, -1);
        for (int i = 0; i < mesh.count(); i++) {
            if ((i & 32767) == 0) mesh.budget.checkpoint();
            int at = i * FLOATS;
            if (data[at + 8] != MATERIAL) continue;
            float u = data[at + 6], v = data[at + 7];
            if (u == 0 || v == 0 || u == 1 || v == 1) indices[rim(u, v)] = i;
        }
        return indices;
    }

    // Each joining triangle fans across every measured vertex of its edge. Refined ridges
    // have intermediate heights, so joining only the regular grid leaves narrow cracks.
    private static void triangle(SceneryMesh mesh, int[] boundary, Site a, Site b, Site c) {
        int joined = (a.rim >= 0 ? 1 : 0) + (b.rim >= 0 ? 1 : 0) + (c.rim >= 0 ? 1 : 0);
        if (joined == 2) {
            Site outside = a.rim < 0 ? a : b.rim < 0 ? b : c;
            int first = a.rim < 0 ? b.rim : b.rim < 0 ? c.rim : a.rim;
            int previous = boundary[first];
            for (int k = 1; k <= GRID / (SAMPLES - 1); k++) {
                int next = boundary[(first + k) % boundary.length];
                if (next < 0) continue;
                mesh.repeatVertex(previous);
                mesh.repeatVertex(next);
                outside.emit(mesh, boundary);
                previous = next;
            }
        } else {
            a.emit(mesh, boundary);
            b.emit(mesh, boundary);
            c.emit(mesh, boundary);
        }
    }

    static void build(SceneryMesh mesh, float[] data, LakeTerrain terrain, ForestStands forest) {
        int[] boundary = boundary(mesh, data);
        Site[] sites = new Site[SIDE * SIDE];
        for (int row = -CENTRE; row <= CENTRE; row++) {
            mesh.budget.checkpoint();
            for (int col = -CENTRE; col <= CENTRE; col++) {
                int reach = Math.max(Math.abs(col), Math.abs(row));
                if (reach < HALF) continue;
                Site s = site(terrain, col, row);
                if (reach == HALF) {
                    s.rim = rim(s.u, s.v);
                    int index = boundary[s.rim];
                    if (index < 0) throw new IllegalStateException("Missing survey edge at " + col + ", " + row);
                    int start = index * FLOATS;
                    s.normal = p(data[start + 3], data[start + 4], data[start + 5]);
                }
                sites[(row + CENTRE) * SIDE + col + CENTRE] = s;
            }
        }
        for (int i = 0; i < sites.length; i++) {
            if ((i & 4095) == 0) mesh.budget.checkpoint();
            Site s = sites[i];
            if (s == null || s.rim >= 0) continue;
            Point west = i % SIDE == 0 ? s.p : sites[i - 1].p;
            Point east = i % SIDE == SIDE - 1 ? s.p : sites[i + 1].p;
            Point north = i < SIDE ? s.p : sites[i - SIDE].p;
            Point south = i >= sites.length - SIDE ? s.p : sites[i + SIDE].p;
            s.normal = south.minus(north).cross(east.minus(west)).unit();
        }
        Random seed = new Random(51293);
        for (int row = 0; row < SIDE - 1; row++) {
            mesh.budget.checkpoint();
            for (int col = 0; col < SIDE - 1; col++) {
                double depth = Math.max(Math.abs(row + .5 - CENTRE), Math.abs(col + .5 - CENTRE)) - HALF;
                if (depth < 0) continue;
                int i = row * SIDE + col;
                Site a = sites[i], b = sites[i + 1], c = sites[i + SIDE + 1], d = sites[i + SIDE];
                triangle(mesh, boundary, a, d, c);
                triangle(mesh, boundary, a, c, b);
                if (depth < BANK) plant(terrain, forest, seed, depth, a, b, c, d);
            }
        }
    }

    private static void plant(LakeTerrain lake, ForestStands forest, Random seed,
            double depth, Site a, Site b, Site c, Site d) {
        if (Math.min(Math.min(a.p.y(), b.p.y()), Math.min(c.p.y(), d.p.y())) > 470) return;
        double weight = 1 - smooth(depth / BANK);
        for (int k = 0; k < 8 * weight; k++) {
            double u = seed.nextDouble(), v = seed.nextDouble();
            Site edge = u > v ? b : d;
            double w = Math.min(u, v), mid = Math.abs(u - v), start = 1 - w - mid;
            double h = start * a.p.y() + mid * edge.p.y() + w * c.p.y();
            if (h < 1.4 || h > 496 || a.normal.y() < .68) continue;
            double e = (start * a.u + mid * edge.u + w * c.u - .5) * (2 * EDGE);
            double s = (start * a.v + mid * edge.v + w * c.v - .5) * (2 * EDGE);
            double cover = lake.canopy(e * COS + s * SIN, s * COS - e * SIN);
            if (seed.nextDouble() > .09 + .85 * cover) continue;
            Point pos = p(start * a.p.x() + mid * edge.p.x() + w * c.p.x(), h,
                    start * a.p.z() + mid * edge.p.z() + w * c.p.z());
            forest.plant(pos, 8 + seed.nextDouble() * 9 + 6 * cover, seed);
        }
    }

}
