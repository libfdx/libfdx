package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/**
 * Error-refined triangles from the 3DEP elevation survey. Only dry mountain cells carry details.
 */
public final class BasinRidges {
    private static final int CELLS = MountainBasin.SAMPLES - 1;
    static final int GRID = CELLS * 8;
    private final byte[] bytes;
    private final int[] offsets = new int[CELLS * CELLS + 1];
    private final double datum;
    private final byte[] habitat;
    private final HeadwallRidge formation;

    public BasinRidges(byte[] bytes, double lakeLevel) {
        this(bytes, lakeLevel, null);
    }

    BasinRidges(byte[] bytes, double lakeLevel, byte[] habitat) {
        this.bytes = bytes;
        this.habitat = habitat;
        formation = habitat == null ? null : new HeadwallRidge();
        datum = lakeLevel + 1.5;
        if (bytes.length < CELLS * CELLS)
            throw new IllegalArgumentException("Missing ridge cell table");
        offsets[0] = CELLS * CELLS;
        for (int i = 0; i < CELLS * CELLS; i++) offsets[i + 1] = offsets[i] + 18 * (bytes[i] & 255);
        if (offsets[offsets.length - 1] != bytes.length)
            throw new IllegalArgumentException("Invalid ridge triangles");
    }

    private int read(int i) {
        return (bytes[i] & 255) * 256 + (bytes[i + 1] & 255);
    }

    private static double metres(int coordinate) {
        return (coordinate - GRID / 2) * (MountainBasin.SPACING / 8);
    }

    private double vertexHeight(int i) {
        int col = read(i), row = read(i + 2);
        return MountainBasin.surfaceHeight(metres(col), metres(row), read(i + 4) - datum) + offset(col, row);
    }

    float offset(int col, int row) {
        return formation == null ? 0 : formation.height(col, row);
    }

    int groundColor(int col, int row, double height) {
        int relief = formation == null ? HeadwallRidge.FLAT : formation.reliefColor(col, row);
        double soil = 1;
        if (height >= 815) soil = 0;
        else if (height > 120 && habitat != null)
            soil = MountainBasin.meadowSoil(MountainBasin.canopyCover(habitat, col / 8., row / 8.), height);
        // RG stores the change in surface grade. B packs planting soil above the three sky-obstruction bits.
        return relief | ((int) Math.round(31 * soil) << 3);
    }

    boolean alteredCell(int col, int row) {
        return formation != null && formation.affectsCell(col, row);
    }

    double minimum(int cell, double corners) {
        double minimum = corners;
        for (int i = offsets[cell]; i < offsets[cell + 1]; i += 6)
            minimum = Math.min(minimum, vertexHeight(i));
        return minimum;
    }

    public boolean emit(SceneryMesh mesh, int cell, Point nw, Point ne, Point sw, Point se) {
        int begin = offsets[cell], end = offsets[cell + 1];
        for (int i = begin; i < end; i += 6) {
            int col = read(i), row = read(i + 2);
            double u = (double) col / GRID, v = (double) row / GRID;
            double east = metres(col), south = metres(row);
            Point p =
                    p(
                            east * MountainBasin.COS + south * MountainBasin.SIN,
                            MountainBasin.surfaceHeight(east, south, read(i + 4) - datum) + offset(col, row),
                            -east * MountainBasin.SIN + south * MountainBasin.COS);
            double x = u * CELLS - cell % CELLS, z = v * CELLS - cell / CELLS;
            Point north = nw.times(1 - x).add(ne.times(x));
            Point southNormal = sw.times(1 - x).add(se.times(x));
            mesh.vertex(p, north.times(1 - z).add(southNormal.times(z)).unit(), u, v, MountainBasin.MATERIAL,
                    groundColor(col, row, p.y()));
        }
        return begin != end;
    }

    public Point root(int cell, Point candidate) {
        if (offsets[cell] == offsets[cell + 1]) return candidate;
        double x =
                (candidate.x() * MountainBasin.COS - candidate.z() * MountainBasin.SIN)
                                / MountainBasin.SPACING
                                * 8
                        + GRID * .5;
        double z =
                (candidate.x() * MountainBasin.SIN + candidate.z() * MountainBasin.COS)
                                / MountainBasin.SPACING
                                * 8
                        + GRID * .5;
        return p(candidate.x(), height(cell, x, z, candidate.y()), candidate.z());
    }

    double height(int cell, double x, double z, double fallback) {
        for (int i = offsets[cell]; i < offsets[cell + 1]; i += 18) {
            int ax = read(i),
                    az = read(i + 2),
                    ux = read(i + 6) - ax,
                    uz = read(i + 8) - az,
                    vx = read(i + 12) - ax,
                    vz = read(i + 14) - az;
            int det = ux * vz - vx * uz;
            double u = ((x - ax) * vz - (z - az) * vx) / det,
                    v = ((z - az) * ux - (x - ax) * uz) / det;
            if (u >= -.00001 && v >= -.00001 && u + v <= 1.00001)
                return (1 - u - v) * vertexHeight(i) + u * vertexHeight(i + 6) + v * vertexHeight(i + 12);
        }
        return fallback;
    }

}
