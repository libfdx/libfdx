package io.github.libfdx.graphics.water;

/**
 * Camera-dependent selection of world-aligned water patches. Instanced meshes are
 * reused at power-of-two spacings. A vertex shader merges odd vertices into the parent grid
 * near each split. Coverage, frustum tests, vertex formats and GPU buffers belong to the caller.
 * Immutable and allocation-free. All callbacks are synchronous and never retained.
 */
public final class WaterPatchGrid {
    public static final int OPEN = 1, DRY = 2, BANK = OPEN | DRY;

    @FunctionalInterface
    public interface Vertex {
        /** Local grid coordinates. The two flags select axes to merge into the parent grid. */
        void emit(int x, int z, int oddX, int oddZ);

    }

    public interface Visitor {
        /** OPEN, DRY or BANK for this square. Level zero spans one base unit. */
        int coverage(float x, float z, int level);

        /** Include all possible wave displacement in the caller's visibility bounds. */
        boolean visible(float x, float z, float size);

        /** One instance. Spacing is the distance between vertices, distanceSquared is horizontal. */
        void patch(float x, float z, float spacing, float height, float split, int coverage, float distanceSquared);

    }

    private final int divisions, root, fineLevels;
    private final float left, top, extent;

    /**
     * @param divisions even number of segments on each edge of the shared mesh
     * @param root nonnegative highest level, with extent unit * 2^root
     * @param fineLevels additional sub-unit levels inheriting coverage from level zero
     * @param unit level zero patch width in world units
     * @param left minimum X
     * @param top minimum Z
     */
    public WaterPatchGrid(int divisions, int root, int fineLevels, float unit, float left, float top) {
        if (divisions < 2 || (divisions & 1) != 0 || (long) divisions * divisions > Integer.MAX_VALUE / 6
                || root < 0 || fineLevels < 0 || root > 30 - fineLevels
                || !(unit > 0) || !Float.isFinite(unit) || !Float.isFinite(left) || !Float.isFinite(top)) {
            throw new IllegalArgumentException("Invalid water patch grid");
        }
        this.divisions = divisions;
        this.root = root;
        this.fineLevels = fineLevels;
        this.left = left;
        this.top = top;
        extent = unit * (1 << root);
        if (!Float.isFinite(left + extent) || !Float.isFinite(top + extent) || unit / (1 << fineLevels) / divisions == 0) {
            throw new IllegalArgumentException("Unrepresentable patch extent or spacing");
        }
    }

    /** Number of vertices emitted by {@link #triangles}. */
    public int vertexCount() {
        return 6 * divisions * divisions;
    }

    /** Emit an unindexed, upward-facing triangle list with the same diagonal at every level. */
    public void triangles(Vertex vertex) {
        for (int z = 0; z < divisions; z++) {
            for (int x = 0; x < divisions; x++) {
                int u = x & 1, v = z & 1;
                vertex.emit(x, z, u, v);
                vertex.emit(x + 1, z + 1, 1 - u, 1 - v);
                vertex.emit(x + 1, z, 1 - u, v);
                vertex.emit(x, z, u, v);
                vertex.emit(x, z + 1, u, 1 - v);
                vertex.emit(x + 1, z + 1, 1 - u, 1 - v);
            }
        }
    }

    /** Number of vertices emitted by {@link #flatTriangles}. */
    public int flatVertexCount() {
        return 12 * divisions;
    }

    /**
     * Emit an upward-facing triangle fan as a triangle list for patches with no height displacement.
     * All boundary coordinates and merge flags match {@link #triangles}, including at a split. The
     * single interior vertex stays fixed even when half the division count is odd. Use only when
     * adjoining displaced meshes reach the same plane at the shared edge.
     */
    public void flatTriangles(Vertex vertex) {
        for (int i = 0; i < divisions; i++) {
            edge(vertex, i + 1, 0, i, 0);
            edge(vertex, divisions, i + 1, divisions, i);
            edge(vertex, i, divisions, i + 1, divisions);
            edge(vertex, 0, i, 0, i + 1);
        }
    }

    private void edge(Vertex vertex, int x, int z, int endX, int endZ) {
        vertex.emit(divisions / 2, divisions / 2, 0, 0);
        vertex.emit(x, z, x & 1, z & 1);
        vertex.emit(endX, endZ, endX & 1, endZ & 1);
    }

    /** Conservative instance buffer capacity for a maximum split factor. */
    public int capacity(float maximumSplit) {
        if (!(maximumSplit > 1.415f) || maximumSplit > 8191) throw new IllegalArgumentException("Invalid split");
        int side = (int) Math.ceil(4 * maximumSplit + 4);
        return Math.multiplyExact(side * side, root + 1 + fineLevels);
    }

    /**
     * Supply nonnegative effective distance above or below the surface. Increase fineHeight to
     * limit sub-unit refinement. Split factor must exceed a patch diagonal to prevent cracks.
     */
    public void select(float eyeX, float eyeZ, float height, float fineHeight, float split, Visitor visitor) {
        if (!(split > 1.415f && split <= 8191 && height >= 0 && fineHeight >= height)
                || !Float.isFinite(eyeX) || !Float.isFinite(eyeZ) || !Float.isFinite(fineHeight)) {
            throw new IllegalArgumentException("Invalid split or water view");
        }
        collect(visitor, left, top, extent, root, 0, eyeX, eyeZ, height, fineHeight, split);
    }

    private void collect(Visitor visitor, float x, float z, float size, int level, int parent,
            float eyeX, float eyeZ, float height, float fineHeight, float split) {
        int coverage = level < 0 ? parent : visitor.coverage(x, z, level);
        if (coverage == DRY || !visitor.visible(x, z, size)) return;
        float dx = Math.max(0, Math.max(x - eyeX, eyeX - (x + size)));
        float dz = Math.max(0, Math.max(z - eyeZ, eyeZ - (z + size)));
        float distance = split * size;
        float altitude = level > 0 ? height : fineHeight;
        if (level > -fineLevels && dx * dx + dz * dz + altitude * altitude < distance * distance) {
            float half = size * .5f;
            collect(visitor, x, z, half, level - 1, coverage, eyeX, eyeZ, height, fineHeight, split);
            collect(visitor, x + half, z, half, level - 1, coverage, eyeX, eyeZ, height, fineHeight, split);
            collect(visitor, x, z + half, half, level - 1, coverage, eyeX, eyeZ, height, fineHeight, split);
            collect(visitor, x + half, z + half, half, level - 1, coverage, eyeX, eyeZ, height, fineHeight, split);
        } else {
            visitor.patch(x, z, size / divisions, level < 0 ? fineHeight : height, split, coverage, dx * dx + dz * dz);
        }
    }

    /**
     * WGSL for stitching. Instance data contains (minimum X, vertex spacing, minimum Z,
     * effective height). Returns world XZ and the merged sampling pitch for displacement.
     */
    public String wgsl() {
        return "const WATER_DIVISIONS=" + divisions + ".;\n" + MERGE;
    }

    private static final String MERGE = """
            fn waterPatchVertex(local:vec2f,odd:vec2f,instance:vec4f,split:f32,eye:vec2f)->vec3f {
                let pos=instance.xz+instance.y*local;
                let d=length(vec3f(pos-eye,instance.w))/(WATER_DIVISIONS*instance.y);
                let merge=smoothstep(split+1.415,2.*split,d);
                return vec3f(pos-instance.y*odd*merge,instance.y*(1.+merge));
            }
            """;
}
