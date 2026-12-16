package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.MountainBasin.*;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.ArrayList;
import java.util.List;

/** Replaces the middle of the rotated survey with a single surface around both detailed shores. */
final class InletBed {
    static final int DEPTH = 15;
    // The survey's columns run nearly south, its rows nearly west. The four
    // enclosing grid lines lie in deep water, beyond both shoreline surveys.
    private static final int NORTH = 152, SOUTH = 163, EAST = 151, WEST = 163;
    private static final Point UP = p(0, 1, 0);
    private final SceneryMesh mesh;

    static boolean replaces(int row, int col) {
        return row >= EAST && row < WEST && col >= NORTH && col < SOUTH;
    }

    InletBed(SceneryMesh mesh) {
        this.mesh = mesh;
    }

    void join(Point[] ground, Point[] normals, BasinRidges ridges) {
        var north = new ArrayList<GroundVertex>();
        var channel = new ArrayList<GroundVertex>();
        var west = new ArrayList<GroundVertex>();
        var east = new ArrayList<GroundVertex>();
        for (int x = NorthShore.WEST; x <= NorthShore.EAST; x += NorthShore.columnWidth(x)) {
            north.add(bottom(x, NorthShore.NORTH));
            channel.add(bottom(x, NorthShore.SOUTH));
        }
        for (int z = NorthShore.NORTH; z <= NorthShore.SOUTH; z += NorthShore.STEP) {
            west.add(bottom(NorthShore.WEST, z));
            east.add(bottom(NorthShore.EAST, z));
        }
        // Follow the curved sides at identical z stations. The long stretch
        // east of the island needs only a sparse grid of bed triangles.
        Point[] left = AlpineShore.bedEdge(false, false), right = AlpineShore.bedEdge(false, true);
        var innerEast = new ArrayList<GroundVertex>();
        var outerEast = new ArrayList<GroundVertex>();
        for (int i = 0; i < left.length; i++) {
            float z = left[i].z();
            west.add(bottom(NorthShore.WEST, z));
            innerEast.add(bottom(96, z));
            if (i % 24 == 0 || i == left.length - 1) {
                var edge = bottom(NorthShore.EAST, z);
                east.add(edge);
                outerEast.add(edge);
            }
            if (i > 0) {
                int j = west.size() - 1;
                quad(west.get(j - 1), west.get(j), bed(left[i]), bed(left[i - 1]));
                quad(bed(right[i - 1]), bed(right[i]), innerEast.get(i), innerEast.get(i - 1));
            }
        }
        strip(innerEast, outerEast);
        strip(channel, across(false));
        // Match every original vertex on the coarse survey cut. No coarse
        // triangle survives underneath the two islands or the intervening bed.
        strip(border(ground, normals, ridges, NORTH, WEST, 0, -1, WEST - EAST), north);
        strip(border(ground, normals, ridges, SOUTH, WEST, 0, -1, WEST - EAST), across(true));
        strip(border(ground, normals, ridges, NORTH, WEST, 1, 0, SOUTH - NORTH), west);
        strip(border(ground, normals, ridges, NORTH, EAST, 1, 0, SOUTH - NORTH), east);
    }

    private static List<GroundVertex> across(boolean south) {
        Point[] edge = AlpineShore.bedEdge(true, south);
        var row = new ArrayList<GroundVertex>();
        float z = edge[0].z();
        row.add(bottom(NorthShore.WEST, z));
        for (Point point : edge) row.add(bed(point));
        row.add(bottom(96, z));
        row.add(bottom(NorthShore.EAST, z));
        return row;
    }

    private static List<GroundVertex> border(Point[] ground, Point[] normals, BasinRidges ridges,
            int col, int row, int dc, int dr, int steps) {
        var edge = new ArrayList<GroundVertex>(steps + 1);
        for (int i = 0; i <= steps; i++, col += dc, row += dr) {
            int k = row * SAMPLES + col;
            edge.add(new GroundVertex(ground[k], normals[k], ridges.groundColor(col * 8, row * 8, ground[k].y())));
        }
        return edge;
    }

    private static GroundVertex bottom(double x, double z) {
        return bed(p(x, -DEPTH, z));
    }

    private static GroundVertex bed(Point point) {
        return new GroundVertex(point, UP, HeadwallRidge.FLAT | (31 << 3));
    }

    // Advance along two straight polylines by projected distance. This uses
    // each segment once even where the two meshes have different resolutions.
    private void strip(List<GroundVertex> a, List<GroundVertex> b) {
        int i = 0, j = 0, lastA = a.size() - 1, lastB = b.size() - 1;
        while (i < lastA || j < lastB) {
            GroundVertex u = a.get(i), v = b.get(j);
            boolean advance = j == lastB || i < lastA && fraction(a, i + 1) < fraction(b, j + 1);
            triangle(u, v, advance ? a.get(++i) : b.get(++j));
        }
    }

    private static double fraction(List<GroundVertex> edge, int i) {
        Point from = edge.get(0).position(), p = edge.get(i).position(), end = edge.get(edge.size() - 1).position();
        return Math.abs(end.x() - from.x()) > Math.abs(end.z() - from.z())
                ? (p.x() - from.x()) / (end.x() - from.x()) : (p.z() - from.z()) / (end.z() - from.z());
    }

    private void quad(GroundVertex a, GroundVertex b, GroundVertex c, GroundVertex d) {
        triangle(a, b, c);
        triangle(a, c, d);
    }

    private void triangle(GroundVertex a, GroundVertex b, GroundVertex c) {
        Point p = a.position(), q = b.position(), r = c.position();
        boolean up = (q.z() - p.z()) * (r.x() - p.x()) > (q.x() - p.x()) * (r.z() - p.z());
        emit(a);
        emit(up ? b : c);
        emit(up ? c : b);
    }

    private void emit(GroundVertex v) {
        Point p = v.position();
        double extent = SPACING * (SAMPLES - 1);
        mesh.vertex(p, v.normal(), .5 + (p.x() * COS - p.z() * SIN) / extent,
                .5 + (p.x() * SIN + p.z() * COS) / extent, MATERIAL, v.tint());
    }

}
