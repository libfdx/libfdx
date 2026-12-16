package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.DiffuseProbeGrid;
import java.nio.ByteBuffer;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** The freight house uses the same Blender coordinates for rendering and collision. */
public final class Warehouse {
    public static final float X = -13, FRONT = 14, BACK = FRONT + 30.8f, FLOOR = 1.90f;
    private static final double WEST = X - 20.7, EAST = X + 8.875;
    private static final double VAULT = X - 28.66, VAULT_END = FRONT + 10.286;
    public static final String LIGHT = "structures/warehouse-light.png";
    public static final String MORNING = "structures/warehouse-morning.png";
    public static final String FINISH = "structures/finish.png";
    public static final String SURFACES = "structures/warehouse-surfaces.jpg";
    public static final String NORMALS = "structures/warehouse-normals.jpg";
    public static final String FITTING_LIGHT = "structures/fitting-light.bin";
    public static final String PRINT = "structures/print.png";
    public static final String CONTACT = "structures/warehouse-contact.png";
    public static final String PROBES = "structures/warehouse-probes.png";
    public static final String VOLUME = "structures/warehouse-volume.png";
    public static final String TRANSFER = "structures/sun-transfer.png";
    public static final DiffuseProbeGrid HALL_GRID = new DiffuseProbeGrid(40, 32, 12);
    public static final DiffuseProbeGrid CABIN_GRID = new DiffuseProbeGrid(16, 16, 8);
    public static final DiffuseProbeGrid.PathAtlas SUN_PATHS =
            new DiffuseProbeGrid.PathAtlas(HALL_GRID.count() + CABIN_GRID.count(), 12, 48);
    public static final String GLASS = "structures/window-glass.png";
    public static final String WINDOW_VIEWS = "structures/window-views.png";
    public static final String PLASTER = "structures/warehouse-plaster.jpg";
    private static final int DRUM_PAINT = 73, DRUM_HOOP = 74, RECEIVER_STEEL = 89;
    private static final int FIRST_FITTING = 78, LAST_FITTING = 88;
    private static final int TOOLING = 108, LABEL = 109;
    private final float[] bounds;
    private final int fittings;

    /** Load geometry for inspection or collision with unoccluded fittings. */
    public Warehouse(byte[] model, SceneryMesh mesh) {
        this(model, null, mesh);
    }

    /** Append the Blender geometry and optional companion visibility data to the mesh. */
    public Warehouse(byte[] model, byte[] lights, SceneryMesh mesh) {
        int start = mesh.count();
        WarehouseCharts data = new WarehouseCharts(model);
        int patches = data.count();
        if (lights != null && (lights.length < 4 || ByteBuffer.wrap(lights).getInt() != patches))
            throw new IllegalArgumentException("Fitting lights do not match the building mesh");
        mesh.reserveCorners(data.corners());
        int lightIndex = 4;
        bounds = data.bounds();
        // Millimetres, with lightmap corners in 1/16 texels on a 2048-square page.
        // Blender +Y is the aisle. Map its +X to -X to keep the Y-up scene right handed.
        for (int patch = 0; patch < patches; patch++) {
            if ((patch & 2047) == 0) mesh.budget.checkpoint();
            data.next();
            int paint = data.paint();
            Point a = readPoint(data, 0), b = readPoint(data, 1), c = readPoint(data, 2);
            float au = data.texel(0, 0) / 32768f, av = data.texel(0, 1) / 32768f;
            float bu = data.texel(1, 0) / 32768f, bv = data.texel(1, 1) / 32768f;
            float cu = data.texel(2, 0) / 32768f, cv = data.texel(2, 1) / 32768f;
            float du = bu, dv = cv;
            int material = 50 + ((paint >>> 24) & 127);
            if (isFitting(material)) {
                // Share ambient and lamp visibility at smooth corners in the
                // UV or tint pair. Read all corners before skipping slivers.
                int next = lightIndex + (paint < 0 ? 8 : 6);
                if (lights != null && next > lights.length)
                    throw new IllegalArgumentException("Incomplete fitting lights");
                au = visibility(lights, lightIndex++);
                av = visibility(lights, lightIndex++);
                bu = visibility(lights, lightIndex++);
                bv = visibility(lights, lightIndex++);
                cu = visibility(lights, lightIndex++);
                cv = visibility(lights, lightIndex++);
                if (paint < 0) {
                    du = visibility(lights, lightIndex++);
                    dv = visibility(lights, lightIndex++);
                }
            }
            Point n = b.minus(a).cross(c.minus(a));
            // The exporter snaps to millimetres. A valid tiny triangle can
            // have a cross product below the general-purpose unit() cutoff.
            float area = n.length();
            if (area < .0000005f) continue;
            n = n.times(1. / area);
            if (hasPrint(material)) {
                printVertex(mesh, data, 0, a, n, au, av, material);
                printVertex(mesh, data, 1, b, n, bu, bv, material);
                printVertex(mesh, data, 2, c, n, cu, cv, material);
                if (paint < 0) {
                    printVertex(mesh, data, 1, b, n, bu, bv, material);
                    printVertex(mesh, data, 4, readPoint(data, 4), n, du, dv, material);
                    printVertex(mesh, data, 2, c, n, cu, cv, material);
                }
                continue;
            }
            if (material == DRUM_PAINT || material == DRUM_HOOP || material == RECEIVER_STEEL) {
                // The lathed body and rims share one axis, even where a seam
                // changes material. Retain the hard profile at each ring.
                int i = circularFootprint(a, b, c);
                float x = X - .5f * (bounds[i] + bounds[i + 2]);
                float z = FRONT + .5f * (bounds[i + 1] + bounds[i + 3]);
                drumVertex(mesh, a, n, x, z, material, paint);
                drumVertex(mesh, b, n, x, z, material, paint);
                drumVertex(mesh, c, n, x, z, material, paint);
                if (paint < 0) {
                    Point d = readPoint(data, 4);
                    drumVertex(mesh, b, n, x, z, material, paint);
                    drumVertex(mesh, d, n, x, z, material, paint);
                    drumVertex(mesh, c, n, x, z, material, paint);
                }
                continue;
            }
            mesh.vertex(a, n, au, av, material, paint);
            mesh.vertex(b, n, bu, bv, material, paint);
            mesh.vertex(c, n, cu, cv, material, paint);
            if (paint < 0) {
                Point d = readPoint(data, 4);
                mesh.vertex(b, n, bu, bv, material, paint);
                mesh.vertex(d, n, du, dv, material, paint);
                mesh.vertex(c, n, cu, cv, material, paint);
            }
        }
        if (lights != null && lightIndex != lights.length)
            throw new IllegalArgumentException("Unexpected trailing fitting lights");
        mesh.smoothNormals(start, m -> m >= 75 && m < FIRST_FITTING || isFitting(m), .80f);
        // Keep the receivers with their dials in the fine cells.
        fittings = mesh.partition(start, m -> isFitting(m) || m == RECEIVER_STEEL);
    }

    private static float visibility(byte[] values, int i) {
        return values == null ? 1 : (values[i] & 255) / 255f;
    }

    /** Materials whose smooth corners share ambient and local lamp visibility. */
    public static boolean isFitting(int material) {
        return material >= FIRST_FITTING && material <= LAST_FITTING || hasPrint(material);
    }

    static boolean hasPrint(int material) {
        return material == TOOLING || material == LABEL;
    }

    private static void printVertex(SceneryMesh mesh, WarehouseCharts data, int corner, Point p,
            Point normal, float sky, float key, int material) {
        // The atlas supplies the colour. Reuse its two spare tint bytes for the
        // original 8-bit sky and lamp visibility and keep full precision for UVs.
        int visibility = Math.round(sky * 255) << 16 | Math.round(key * 255) << 8;
        mesh.vertex(p, normal, data.printCoordinate(corner, 0), data.printCoordinate(corner, 1), material, visibility);
    }

    /** First vertex of the furnishings and machinery in the construction mesh, before extraction. */
    public int fittingsStart() {
        return fittings;
    }

    private int circularFootprint(Point a, Point b, Point c) {
        float x = X - (a.x() + b.x() + c.x()) / 3, z = (a.z() + b.z() + c.z()) / 3 - FRONT;
        // Adjacent square bounds can overlap at the corners. Only the circle
        // inside the bounds defines the axis. Projecting valves have separate bounds.
        for (int i = 0; i < bounds.length; i += 4) {
            if (x < bounds[i] - .001f || x > bounds[i + 2] + .001f
                    || z < bounds[i + 1] - .001f || z > bounds[i + 3] + .001f) continue;
            float diameter = bounds[i + 2] - bounds[i];
            if (Math.abs(diameter - (bounds[i + 3] - bounds[i + 1])) >= .002f) continue;
            float dx = 2 * x - bounds[i] - bounds[i + 2], dz = 2 * z - bounds[i + 1] - bounds[i + 3];
            float limit = diameter + .002f;
            if (dx * dx + dz * dz <= limit * limit) return i;
        }
        throw new IllegalArgumentException("Missing circular footprint for rolled metal");
    }

    private static void drumVertex(SceneryMesh mesh, Point p, Point n, float x, float z, int material, int paint) {
        float u = p.x() - x, v = p.z() - z;
        double r = Math.hypot(u, v);
        if (r > .001 && Math.abs(n.y()) < .9999) {
            double slope = Math.copySign(Math.hypot(n.x(), n.z()) / r, u * n.x() + v * n.z());
            n = p(u * slope, n.y(), v * slope);
        }
        mesh.vertex(p, n, u, v, material, paint);
    }

    private static final int INDUSTRIAL_GLASS = 93, CABIN_GLASS = 94;

    // The green byte selects the fracture tile (0 for intact, 255 for fanlights).
    // Assign the pattern once per pane so camera movement and GPU precision cannot change it.
    static void sash(SceneryMesh mesh, int material, int id, Point lower, Point upper, int columns, int rows) {
        var patterns = new java.util.Random(516L + id);
        Point across = p(upper.x() - lower.x(), 0, upper.z() - lower.z()).times(1. / columns);
        Point up = p(0, (upper.y() - lower.y()) / rows, 0);
        // In the Blender hall, three bays lack two horizontal bars and two
        // also lack a vertical bar. Span each opening with a single sheet.
        boolean hall = material == INDUSTRIAL_GLASS && id <= 7;
        boolean wide = hall && (id == 2 || id == 5);
        boolean tall = wide || (hall && id == 4);
        for (int row = 0; row < rows;) {
            int nextRow = row + (row == 1 && tall ? 3 : 1);
            for (int col = 0; col < columns;) {
                int nextCol = col + (col == 1 && wide ? 2 : 1);
                int bits = patterns.nextInt();
                boolean broken = material == INDUSTRIAL_GLASS && (bits & 255) < 45;
                int tile = broken ? 1 + ((bits >>> 8) & 15) : 0;
                int paint = id << 16 | tile << 8 | bits >>> 24;
                Point left = lower.add(across.times(col)), right = lower.add(across.times(nextCol));
                mesh.quad(left.add(up.times(row)), right.add(up.times(row)),
                        right.add(up.times(nextRow)), left.add(up.times(nextRow)), material, paint, 1, 1);
                col = nextCol;
            }
            row = nextRow;
        }
    }

    /** Match the openings in warehouse.blend, including the roof lantern and the keeper's cottage. */
    public static void glazing(SceneryMesh mesh) {
        double bottom = FLOOR + 1.309, spring = FLOOR + 5.347, x = X + 8.75;
        for (int bay = 0; bay < 7; bay++) {
            double center = FRONT + 4.4 * bay + 2.2;
            double a = center + 1.624, b = center - 1.624;
            int id = (bay + 1) << 16;
            sash(mesh, INDUSTRIAL_GLASS, bay + 1, p(x, bottom, a), p(x, spring, b), 6, 6);
            // The oak arch is a twelve-segment ellipse. Local coordinates
            // allow the shader to follow the radial bars without a grid seam.
            Point normal = p(1, 0, 0);
            for (int i = 0; i < 12; i++) {
                mesh.vertex(p(x, spring, center), normal, 0, 0, INDUSTRIAL_GLASS, id | 0xff00);
                for (int j = i; j <= i + 1; j++) {
                    double u = Math.cos(j * Math.PI / 12), v = Math.sin(j * Math.PI / 12);
                    mesh.vertex(p(x, spring + 1.82 * v, center - 1.624 * u), normal, u, v,
                            INDUSTRIAL_GLASS, id | 0xff00);
                }
            }
        }
        for (int end = 0; end < 2; end++) {
            double z = end == 0 ? FRONT : BACK;
            for (int bay = 0; bay < 3; bay++) {
                double start = X - switch (bay) {
                    case 0 -> 10.2125;
                    case 1 -> 13.75;
                    default -> 17.3;
                };
                double a = start - end * 2.6375, b = start - (1 - end) * 2.6375;
                double top = FLOOR + 4.603;
                sash(mesh, INDUSTRIAL_GLASS, 8 + end * 3 + bay, p(a, bottom, z), p(b, top, z), 4, 4);
            }
            double side = end == 0 ? 1 : -1;
            double ridge = X + side * 1.4125;
            double a = FRONT + 15.238 + side * 15.708, b = FRONT + 15.238 - side * 15.708;
            sash(mesh, INDUSTRIAL_GLASS, 14 + end,
                    p(ridge, FLOOR + 10.817, a), p(ridge, FLOOR + 11.907, b), 35, 1);
        }
        Boathouse.glazing(mesh, CABIN_GLASS);
    }

    private static Point readPoint(WarehouseCharts data, int corner) {
        int x = data.coordinate(corner, 0), y = data.coordinate(corner, 1), z = data.coordinate(corner, 2);
        // The cabin is laid out ahead of the hall in its own local axes so
        // millimetre snapping preserves the rectangular lightmap charts.
        if (y < -10000) return Boathouse.world(-7 + x * .001, Landing.PORCH_Y + z * .001, -24 - y * .001);
        return p(X - x * .001, FLOOR + z * .001, FRONT + y * .001);
    }

    static boolean onSlab(double x, double z) {
        if (x < WEST) return x >= VAULT && z >= FRONT && z <= VAULT_END;
        if (x > EAST) return false;
        double apron = x >= X - 8.875 ? .594 : 0;
        return z >= FRONT - apron && z <= BACK + apron;
    }

    /** True on the covered floor, with a margin for the loading aprons. */
    public static boolean inside(float x, float z) {
        return z > FRONT + 1 && z < BACK - 1 && x > VAULT && x < EAST && (x >= WEST || z < VAULT_END);
    }

    /** Middle bay of the west wing, bounded by the pump room walls and ceiling. */
    public static boolean inPumpRoom(float x, float y, float z) {
        return x > WEST && x < X - 8.75 && z > VAULT_END && z < BACK - 10.29
                && y > FLOOR && y < FLOOR + 5.04;
    }

    /** The nearest doorway jamb is the limiting sight line past the return wall.
     * Keep a margin at the corner so the exterior is ready before it comes into view. */
    public static boolean behindBaffle(float x, float y, float z) {
        // Only the space below the 5.885 m vault soffit is sealed.
        if (y <= FLOOR + .08f || y >= 5.8f) return false;
        if (x >= -36.07f || x <= -41.32f || z <= 14.26f || z >= 24.02f) return false;
        float fraction = (-35.89f - x) / (-33.34f - x);
        return z + fraction * (19.59f - z) > 18.12f;
    }

    // Slide the exposure volume across the steps between the lantern, hall,
    // workshop and vault. The projecting metal roof sheets stay outdoors.
    private static double ceiling(float x) {
        double span = Math.abs(x - X);
        double pitch = 13.32 - .425 * span;
        double lantern = Math.min(14.32 - .31 * span, 12.64 + (1.4 - span) * 2);
        double hall = Math.min(Math.max(lantern, pitch), 7.55 + (x - (X - 9.12)) * 2.5);
        double wing = Math.min(7.55, 6.1 + (x - WEST) * 1.55);
        return Math.max(hall, Math.max(wing, 6.1));
    }

    /** Spatial exposure compensation in the shade. Fade across each threshold
     * and over the roof so a moving camera never jumps between two exposures. */
    public static float exposure(float x, float y, float z) {
        if (z < 0) {
            double wall = Math.min(3 - Math.abs(AlpineShore.cabinX(x, z) + 7),
                    3.2 - Math.abs(AlpineShore.cabinZ(x, z) + 7.2));
            double blend = Math.clamp(Math.min(wall + 1, Math.min(4.79 - y, y - 1.34)) / 1.42, 0., 1.);
            return (float) (.94 + 2.04 * blend * blend * (3 - 2 * blend));
        }
        double ceiling = ceiling(x);
        double edge = Math.min(Math.min(x - WEST, EAST - x), Math.min(z - FRONT, BACK - z));
        edge = Math.max(edge, Math.min(Math.min(x - VAULT, WEST + 4 - x), Math.min(z - FRONT, VAULT_END - z)));
        // In the low vault shorten only the fade above standing eye level.
        double roof = (ceiling - y) / Math.min(3.3, ceiling - (FLOOR + 1.65));
        double wall = Math.min(edge + 1.1, y - FLOOR + 2) / 3.3;
        double t = Math.clamp(Math.min(wall, roof), 0., 1.);
        return (float) (.94 + 1.66 * t * t * (3 - 2 * t));
    }

    boolean blocked(double x, double z, double radius) {
        if (!reserved(x, z, radius)) return false;
        return obstacle(X - x, z - FRONT, radius);
    }

    boolean cabinFurniture(double localX, double localZ, double radius) {
        return obstacle(localX + 7, -24 - localZ, radius);
    }

    private boolean obstacle(double x, double z, double radius) {
        for (int i = 0; i < bounds.length; i += 4) {
            if (x > bounds[i] - radius && z > bounds[i + 1] - radius
                    && x < bounds[i + 2] + radius && z < bounds[i + 3] + radius) return true;
        }
        return false;
    }

    static boolean reserved(double x, double z, double margin) {
        return x > WEST - 1 - margin && x < EAST + 1 + margin && z > FRONT - 3 - margin && z < BACK + 1 + margin
                || x > VAULT - 1 - margin && x <= WEST && z > FRONT - 1 - margin && z < VAULT_END + 1 + margin;
    }

    static double grade(double x, double z, double natural) {
        double edge = Math.max(Math.max(WEST - x, x - EAST) - .8, Math.max(FRONT - 3 - z, z - BACK - 1));
        edge = Math.min(edge, Math.max(Math.max(VAULT - x, x - WEST), Math.max(FRONT - z, z - VAULT_END)) - 1);
        if (edge >= 2.5) return natural;
        double t = Math.max(0, edge / 2.5);
        double pad = FLOOR - (onSlab(x, z) ? .075 : .035);
        return pad + (natural - pad) * (t * t * (3 - 2 * t));
    }

    static double approach(double x, double z) {
        if (z < 3.5 || z > FRONT || x < X - 2 || x > 0) return 0;
        double t = Math.clamp((1.32 - approachDistance(x, z)) / .84, 0., 1.);
        return t * t * (3 - 2 * t);
    }

    static double approachDistance(double x, double z) {
        double dx = X + 1.55, dz = FRONT - 1.5 - Landing.WALK_Z;
        double u = Math.clamp(((x + 1.55) * dx + (z - Landing.WALK_Z) * dz) / (dx * dx + dz * dz), 0., 1.);
        return Math.hypot(x + 1.55 - u * dx, z - Landing.WALK_Z - u * dz);
    }

}
