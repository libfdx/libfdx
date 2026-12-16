package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.VertexAttribute;
import io.github.libfdx.graphics.VertexFormat;
import io.github.libfdx.graphics.VertexLayout;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.GlbGeometry;
import io.github.libfdx.graphics.g3d.lod.InstanceLodView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;

/** Builds the static shoreline once. Surface coordinates are in repeats of the material. */
public final class SceneryMesh {
    /** Receives immutable 16-bit indices at upload. Level zero is the most detailed mesh. */
    public interface IndexSink {
        void register(Buffer buffer, ByteBuffer triangles, int level);

    }

    private final IndexSink inspection;
    final OpeningBudget budget;

    public SceneryMesh() {
        this(null);
    }

    public SceneryMesh(IndexSink inspection) {
        this(inspection, OpeningBudget.UNLIMITED);
    }

    public SceneryMesh(IndexSink inspection, OpeningBudget budget) {
        this.inspection = inspection;
        this.budget = budget;
    }

    public static final int CEDAR = 0,
            SHAKES = 1,
            EARTH = 2,
            GRANITE = 3,
            PINE = 4,
            HORIZON = 5,
            WATER = 6,
            HULL = 7,
            GRASS = 9,
            END_GRAIN = 10,
            CANOE_WOOD = 11,
            BARK = 13,
            DOCK_WOOD = 15,
            MOSS_STONE = 16,
            FOREST_SOIL = 17,
            WEATHERED_SHAKE = 18,
            MOORING_LINE = 19,
            METAL = 22,
            PADDLE = 23;
    // Four material-byte values per board or shake carry the existing quad's two corner bits.
    // Both vertex shaders recover the wood material before any interpolation or lighting.
    static final int CEDAR_PLANK = 64, DOCK_PLANK = 68, PILE_END = 72, SHAKE_TOP = 96;
    public static final int FLOATS = 12;
    public static final int VERTEX_BYTES = 28;
    public static final VertexLayout VERTICES = VertexLayout.of(VERTEX_BYTES,
            VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0),
            VertexAttribute.of(1, VertexFormat.UNORM8X4, 12),
            VertexAttribute.of(2, VertexFormat.FLOAT32X2, 16),
            VertexAttribute.of(3, VertexFormat.UNORM8X4, 24));
    public static final VertexLayout INSTANCES = VertexLayout.instance(24,
            VertexAttribute.of(4, VertexFormat.FLOAT32X4, 0),
            VertexAttribute.of(5, VertexFormat.FLOAT32X2, 16));
    public static final int WHITE = 0xffffff;
    private float[] data = new float[32768];
    private int used;

    static int timberMaterial(int code) {
        if (code >= CEDAR_PLANK && code < DOCK_PLANK) return CEDAR;
        if (code >= DOCK_PLANK && code <= PILE_END) return DOCK_WOOD;
        if (code >= SHAKE_TOP && code < SHAKE_TOP + 4) return WEATHERED_SHAKE;
        return code;
    }

    public record Point(float x, float y, float z) {
        public Point add(Point v) {
            return p(x + v.x, y + v.y, z + v.z);
        }

        public Point minus(Point v) {
            return p(x - v.x, y - v.y, z - v.z);
        }

        public Point times(double k) {
            return p(x * k, y * k, z * k);
        }

        public Point cross(Point v) {
            return p(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x);
        }

        float length() {
            return (float) Math.sqrt(x * x + y * y + z * z);
        }

        public Point unit() {
            return times(1.0 / Math.max(.00001f, length()));
        }
    }

    public static Point p(double x, double y, double z) {
        return new Point((float) x, (float) y, (float) z);
    }

    public void survey(LakeTerrain terrain, int first, boolean local) {
        terrain.bake(data, first, count(), local, budget);
    }

    void extendBasin(LakeTerrain terrain, ForestStands forest) {
        BasinHorizon.build(this, data, terrain, forest);
    }

    public void surveyObstacle(LakeTerrain terrain, ForestStands.Cover cover, int first) {
        terrain.prototype(cover, data, first, count());
    }

    void includeFootprint(LakeTerrain terrain, ForestStands.Cover cover, int first) {
        terrain.includeFootprint(cover, data, first, count());
    }

    void truncate(int count) {
        used = count * FLOATS;
    }

    // Smooth the narrow facets of turned parts, lapped planks and draped
    // fabric. Group by position before considering material and hard edges,
    // so lightmap seams don't become creases. Only runs during import.
    void smoothNormals(int first, IntPredicate materials, float cosine) {
        int count = 0;
        for (int i = first * FLOATS; i < used; i += FLOATS)
            if (materials.test((int) data[i + 8])) count++;
        if (count == 0) return;
        int[] heads = new int[Integer.highestOneBit(count) * 2], next = new int[count], vertex = new int[count];
        float[] normals = new float[count * 3];
        int size = 0;
        for (int i = first * FLOATS; i < used; i += FLOATS) {
            if (!materials.test((int) data[i + 8])) continue;
            int hash = Math.round(data[i] * 1000) * 73856093 ^ Math.round(data[i + 1] * 1000) * 19349663
                    ^ Math.round(data[i + 2] * 1000) * 83492791;
            int key = hash & (heads.length - 1);
            vertex[size] = i;
            next[size] = heads[key];
            heads[key] = ++size;
        }
        for (int head : heads) {
            for (int a = head; a != 0; a = next[a - 1]) {
                int i = vertex[a - 1];
                float x = 0, y = 0, z = 0;
                for (int b = head; b != 0; b = next[b - 1]) {
                    int j = vertex[b - 1];
                    if (data[i + 8] != data[j + 8] || Math.abs(data[i] - data[j]) > .00005f
                            || Math.abs(data[i + 1] - data[j + 1]) > .00005f
                            || Math.abs(data[i + 2] - data[j + 2]) > .00005f) continue;
                    float dot = data[i + 3] * data[j + 3] + data[i + 4] * data[j + 4] + data[i + 5] * data[j + 5];
                    if (dot < cosine) continue;
                    x += data[j + 3];
                    y += data[j + 4];
                    z += data[j + 5];
                }
                float inverse = 1 / (float) Math.sqrt(x * x + y * y + z * z);
                normals[3 * a - 3] = x * inverse;
                normals[3 * a - 2] = y * inverse;
                normals[3 * a - 1] = z * inverse;
            }
        }
        for (int i = 0; i < count; i++) System.arraycopy(normals, 3 * i, data, vertex[i] + 3, 3);
    }

    void shadeGround(int first, AlpineShore shore) {
        for (int i = first * FLOATS; i < used; i += FLOATS) {
            if ((i & 8191) == 0) budget.checkpoint();
            data[i + 10] = shore.groundVisibility(data[i], data[i + 2]) / 255f;
        }
    }

    void tagCover(int first) {
        for (int i = first * FLOATS + 8; i < used; i += FLOATS)
            data[i] = data[i] == GRASS ? 38 : 39;
    }

    /** Partition opaque wood from alpha-tested needles without splitting triangles. */
    public int partitionNeedles(int first) {
        return partition(first, material -> material == PINE || material == 31);
    }

    /** Move whole triangles whose material matches the predicate to the suffix. Return its first vertex. */
    int partition(int first, IntPredicate suffix) {
        int boundary = first;
        for (int i = first; i < count(); i += 3) {
            if ((i & 16383) == 0) budget.checkpoint();
            if (suffix.test((int) data[i * FLOATS + 8])) continue;
            if (boundary != i) {
                for (int j = 0; j < 3 * FLOATS; j++) {
                    float old = data[boundary * FLOATS + j];
                    data[boundary * FLOATS + j] = data[i * FLOATS + j];
                    data[i * FLOATS + j] = old;
                }
            }
            boundary += 3;
        }
        return boundary;
    }

    void tagInstancedFir(int start) {
        for (int p = start * FLOATS + 8; p < used; p += FLOATS) data[p] = data[p] == PINE ? 31 : 32;
    }

    // The root point is on the soil, but its downhill rim can be above it.
    // Extend only the lowest ring using the authored 2.4 m bark repeat.
    // A wider lower ring maintains the flare at the original ground level.
    void extendFirBase(int first, Point root, double height) {
        double depth = .046 * height;
        for (int i = first * FLOATS; i < used; i += FLOATS) {
            if (data[i + 8] != BARK || data[i + 1] != root.y) continue;
            double dx = data[i] - root.x, dz = data[i + 2] - root.z;
            if (dx * dx + dz * dz > .0004 * height * height) continue;
            data[i] += (float) (.16 * dx);
            data[i + 1] -= (float) depth;
            data[i + 2] += (float) (.16 * dz);
            data[i + 6] -= (float) (depth / 2.4);
        }
    }

    // Preserve bark repeats and branchlet UVs while storing the bend distance in metres.
    // Survey meshes and distant captures are made with the original surface coordinates.
    void rigTree(int first, Point root, double height) {
        for (int i = first * FLOATS; i < used; i += FLOATS) {
            double reach = Math.hypot(data[i] - root.x, data[i + 2] - root.z);
            double bend = VegetationWind.bend(height, data[i + 1] - root.y, reach);
            data[i + 6] += (float) (16 * (1 + 128 * bend));
        }
    }

    // Each spray represents a volume of needles. Its exposed ends face out of the crown,
    // while the trunk and the shoots behind them receive less light. The atlas bakes the same vertices.
    void shadeFirCrown(int start, Point root, double height) {
        for (int i = start * FLOATS; i < used; i += FLOATS) {
            double x = data[i] - root.x, z = data[i + 2] - root.z, radius = Math.hypot(x, z);
            double level = Math.clamp((data[i + 1] - root.y) / height, 0., 1.);
            double width = height * .24 * Math.pow(1. - level, .68) + .12;
            double outside = Math.min(1., radius / width);
            boolean needles = data[i + 8] == PINE;
            float light = (float) (needles ? .68 + .28 * outside + .15 * level : .65 + .17 * level);
            // Lit tips can exceed one. Keep their pigment in the same range
            // for the byte-packed live mesh and the floating-point atlas bake.
            for (int channel = 9; channel < 12; channel++)
                data[i + channel] = Math.min(1, data[i + channel] * light);
            if (needles) {
                double radial = .93 / Math.max(.12, radius);
                double nx = data[i + 3] + x * radial, ny = data[i + 4] * .59 + .15 * level;
                double nz = data[i + 5] + z * radial, inv = 1. / Math.sqrt(nx * nx + ny * ny + nz * nz);
                data[i + 3] = (float) (nx * inv);
                data[i + 4] = (float) (ny * inv);
                data[i + 5] = (float) (nz * inv);
            }
        }
    }

    record FirBounds(float radius, float center, float halfHeight) {}

    // Measure the assembled trunk and needles before packing splits them. In shore.wgsl
    // crownWidth <= 1.22 and the horizontal lean per metre is at most .048 + |(.018, -.015)|.
    // The survey shader uses the resting pose, so these bounds hold for every rotation.
    FirBounds firBounds(int first) {
        double radius = 0;
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (int i = first * FLOATS; i < used; i += FLOATS) {
            float x = data[i], y = data[i + 1], z = data[i + 2];
            min = Math.min(min, y);
            max = Math.max(max, y);
            radius = Math.max(radius, 1.22 * Math.sqrt(x * x + z * z) + .072 * Math.abs(y));
        }
        return new FirBounds((float) radius + .02f, (max + min) * .5f, (max - min) * .5f + .02f);
    }

    public float[] copyVertices() {
        return Arrays.copyOf(data, used);
    }

    public int count() {
        return used / FLOATS;
    }

    // Group static triangles once using an in-place counting sort. Separate ranges keep their
    // material bindings.
    public SceneryCells cells(int begin, int end, int metres) {
        return new SceneryCells(data, begin, end, metres, budget);
    }

    SceneryCells treeCells(int begin, int end, int metres) {
        return new SceneryCells(data, begin, end, metres, budget, true);
    }

    PebbleRidge pebbleRidge(int begin) {
        return new PebbleRidge(data, begin, count());
    }

    /** A shared prototype is indexed once, independently of its placements and camera. */
    public record Indexed(Buffer vertices, Buffer indices, int count)
            implements io.github.libfdx.core.Disposable {
        public void draw(io.github.libfdx.graphics.RenderPass pass, Buffer placement, int instances) {
            draw(pass, placement, instances, 0);
        }

        void draw(io.github.libfdx.graphics.RenderPass pass, Buffer placement, int instances, int firstIndex) {
            pass.setVertexBuffer(vertices);
            pass.setVertexBuffer(1, placement);
            pass.setIndexBuffer(indices);
            pass.drawIndexed(count - firstIndex, instances, firstIndex, 0, 0);
        }

        @Override
        public boolean isDisposed() {
            return vertices.isDisposed();
        }

        @Override
        public void dispose() {
            indices.dispose();
            vertices.dispose();
        }
    }

    /**
     * Compact one stand-alone, double-sided prototype before building its LOD.
     * The scanned models contain coincident back faces with inverted normals,
     * and the procedural models can collapse an entire ring at a pole.
     * Never compact a range after computing cell or tile offsets.
     */
    public void compactModel(int first) {
        int triangles = (count() - first) / 3;
        if (triangles == 0) return;
        int[] table = new int[Integer.highestOneBit(triangles) * 4];
        int out = first * FLOATS;
        for (int a = out; a < used; a += 3 * FLOATS) {
            int b = a + FLOATS, c = b + FLOATS;
            float x = data[b] - data[a], y = data[b + 1] - data[a + 1], z = data[b + 2] - data[a + 2];
            float u = data[c] - data[a], v = data[c + 1] - data[a + 1], w = data[c + 2] - data[a + 2];
            if (y * w == z * v && z * u == x * w && x * v == y * u) continue;
            int hash = (positionHash(a) + positionHash(b) + positionHash(c)) * 0x9e3779b1;
            int slot = (hash ^ (hash >>> 16)) & (table.length - 1);
            while (table[slot] != 0) {
                int base = table[slot] - 1;
                if (containsCorner(base, a) && containsCorner(base, b) && containsCorner(base, c)) break;
                slot = (slot + 1) & (table.length - 1);
            }
            if (table[slot] != 0) continue;
            table[slot] = out + 1;
            if (out != a) System.arraycopy(data, a, data, out, 3 * FLOATS);
            out += 3 * FLOATS;
        }
        used = out;
    }

    private int positionHash(int i) {
        // Treat negative and positive zero identically, as in the position comparison.
        return Float.floatToIntBits(data[i] + 0f) ^ Integer.rotateLeft(Float.floatToIntBits(data[i + 1] + 0f), 11)
                ^ Integer.rotateLeft(Float.floatToIntBits(data[i + 2] + 0f), 21);
    }

    private boolean containsCorner(int base, int p) {
        for (int i = base; i < base + 3 * FLOATS; i += FLOATS) {
            if (data[i] == data[p] && data[i + 1] == data[p + 1] && data[i + 2] == data[p + 2]
                    && data[i + 8] == data[p + 8]) {
                // The paddler stores joint weights in the colour channels.
                if (data[p + 8] < 24 || data[p + 8] > 26 || Arrays.equals(data, i + 9, i + 12, data, p + 9, p + 12))
                    return true;
            }
        }
        return false;
    }

    public Indexed extract(GraphicsDevice device, int first) {
        return extract(device, first, null);
    }

    /** An independently authored detail level, with its own vertices and triangles. */
    public Indexed extractLevel(GraphicsDevice device, int first, int level) {
        return extract(device, first, null, level);
    }

    public DistanceModel distanceModel(GraphicsDevice device, int first, float spacing, float animationMargin) {
        return packModel(first, spacing).uploadModel(device, animationMargin);
    }

    Packed packModel(int first, float spacing) {
        compactModel(first);
        return pack(first, new SceneryLod(spacing, new int[] {count()}, new float[1]), 0);
    }

    /** Both index buffers refer to the same textured vertices and, for wildlife, the same animation poses. */
    public record DistanceModel(Indexed full, Buffer reduced, int reducedCount, float error)
            implements io.github.libfdx.core.Disposable {
        static final InstanceLodView.ScreenError DETAIL = new InstanceLodView.ScreenError(1.15, 1.45);

        double errorAtUnitDistance(double projectedScale) {
            return reducedCount == 0 || reducedCount >= full.count() ? Double.POSITIVE_INFINITY : error * projectedScale;
        }

        public boolean distant(Camera camera, float focal, double x, double y, double z, double scale, boolean previous) {
            var eye = camera.position();
            double dx = x - eye.x(), dy = y - eye.y(), dz = z - eye.z();
            return distant(dx * dx + dy * dy + dz * dz, scale * focal, previous);
        }

        boolean distant(double distanceSquared, double projectedScale, boolean previous) {
            return DETAIL.reduced(distanceSquared, errorAtUnitDistance(projectedScale), previous);
        }

        public void draw(RenderPass pass, Buffer placement, int instances, boolean distant) {
            if (instances == 0) return;
            pass.setVertexBuffer(full.vertices());
            pass.setVertexBuffer(1, placement);
            pass.setIndexBuffer(distant ? reduced : full.indices());
            pass.drawIndexed(distant ? reducedCount : full.count(), instances, 0, 0, 0);
        }

        @Override
        public boolean isDisposed() {
            return full.isDisposed();
        }

        @Override
        public void dispose() {
            if (reduced != null) reduced.dispose();
            full.dispose();
        }

    }

    Indexed extract(GraphicsDevice device, int first, SceneryLod lod) {
        return extract(device, first, lod, 0);
    }

    private Indexed extract(GraphicsDevice device, int first, SceneryLod lod, int level) {
        var packed = pack(first, lod, level);
        return packed == null ? null : packed.upload(device);
    }

    Packed pack(int first, SceneryLod lod, int level) {
        int length = count() - first;
        if (length == 0) return null;
        int[] table = new int[Integer.highestOneBit(length) * 4], ids = new int[length];
        int next = 0;
        for (int i = 0; i < length; i++) {
            if ((i & 8191) == 0) budget.checkpoint();
            int at = (first + i) * FLOATS;
            // Position and UV distribute candidates. The full attribute comparison
            // below still keeps hard normals, material seams and wind weights distinct.
            int hash = Float.floatToIntBits(data[at]);
            hash = Integer.rotateLeft(hash, 11) ^ Float.floatToIntBits(data[at + 1]);
            hash = Integer.rotateLeft(hash, 13) ^ Float.floatToIntBits(data[at + 2]);
            hash = (hash ^ Float.floatToIntBits(data[at + 6])) * 0x9e3779b1;
            int slot = (hash ^ (hash >>> 16)) & (table.length - 1);
            while (table[slot] != 0) {
                int other = (first + table[slot] - 1) * FLOATS;
                if (Arrays.equals(data, at, at + FLOATS, data, other, other + FLOATS)) break;
                slot = (slot + 1) & (table.length - 1);
            }
            if (table[slot] == 0) {
                if (next >= 65536)
                    throw new IllegalStateException("Prototype exceeds 16-bit indices");
                table[slot] = i + 1;
                ids[i] = next++;
            }
            ids[i] = ids[table[slot] - 1];
        }
        // First occurrences have strictly increasing IDs. Allocate exactly
        // the staging bytes that survive indexing, preserving the draw order.
        var unique = ByteBuffer.allocateDirect(next * VERTEX_BYTES).order(ByteOrder.nativeOrder());
        var indices = ByteBuffer.allocateDirect(length * 2).order(ByteOrder.nativeOrder());
        int written = 0;
        for (int i = 0; i < length; i++) {
            if ((i & 8191) == 0) budget.checkpoint();
            if (ids[i] == written) {
                packVertex(unique, (first + i) * FLOATS);
                written++;
            }
            indices.putShort((short) ids[i]);
        }
        budget.checkpoint();
        ByteBuffer distant = lod == null ? null : lod.reduce(data, first, ids, next, budget);
        used = first * FLOATS;
        return new Packed(unique.flip(), indices.flip(), lod, distant, inspection, level);
    }

    /** The boundary between CPU packing and device access, including wireframe registration. */
    record Packed(ByteBuffer vertices, ByteBuffer triangles, SceneryLod lod, ByteBuffer distant,
                  IndexSink inspection, int level) {
        DistanceModel uploadModel(GraphicsDevice device, float animationMargin) {
            var full = upload(device);
            return new DistanceModel(full, lod.indices, lod.offsets[lod.offsets.length - 1], animationMargin * lod.errors[0]);
        }

        Indexed upload(GraphicsDevice device) {
            return upload(device, inspection);
        }

        Indexed upload(GraphicsDevice device, IndexSink sink) {
            int length = triangles.remaining() / 2;
            Buffer v = device.createBuffer(BufferDescriptor.staticVertex("Shore prototype", vertices.remaining()));
            Buffer index = null;
            try {
                index = device.createBuffer(BufferDescriptor.staticIndex("Shore triangles", triangles.remaining()));
                device.writeBuffer(v, vertices);
                device.writeBuffer(index, triangles);
                if (sink != null) sink.register(index, triangles, level);
                if (lod != null) lod.upload(device, distant, sink);
                return new Indexed(v, index, length);
            } catch (RuntimeException | Error e) {
                v.dispose();
                if (index != null) index.dispose();
                throw e;
            }
        }

    }

    // Positions and UVs remain floats. Octahedral 16+16 normals preserve fine specular detail.
    private void packVertex(ByteBuffer dst, int at) {
        dst.putFloat(data[at]).putFloat(data[at + 1]).putFloat(data[at + 2]);
        float x = data[at + 3], y = data[at + 4], z = data[at + 5];
        float scale = Math.abs(x) + Math.abs(y) + Math.abs(z);
        if (scale > 0) {
            x /= scale;
            y /= scale;
        }
        if (z < 0) {
            float oldX = x;
            x = Math.copySign(1 - Math.abs(y), x);
            y = Math.copySign(1 - Math.abs(oldX), y);
        }
        int u = Math.round((x * .5f + .5f) * 65535), v = Math.round((y * .5f + .5f) * 65535);
        dst.put((byte) (u >>> 8)).put((byte) u).put((byte) (v >>> 8)).put((byte) v);
        dst.putFloat(data[at + 6]).putFloat(data[at + 7]);
        dst.put((byte) Math.round(data[at + 9] * 255))
                .put((byte) Math.round(data[at + 10] * 255))
                .put((byte) Math.round(data[at + 11] * 255))
                .put((byte) data[at + 8]);
    }

    public Buffer upload(GraphicsDevice device) {
        var bytes =
                ByteBuffer.allocateDirect(count() * VERTEX_BYTES).order(ByteOrder.nativeOrder());
        for (int i = 0; i < used; i += FLOATS) packVertex(bytes, i);
        bytes.flip();
        Buffer result =
                device.createBuffer(
                        BufferDescriptor.staticVertex("Cedar Inlet geometry", bytes.capacity()));
        try {
            device.writeBuffer(result, bytes);
            return result;
        } catch (RuntimeException | Error failure) {
            result.dispose();
            throw failure;
        }
    }

    void reserveCorners(int count) {
        int end = Math.addExact(used, Math.multiplyExact(count, FLOATS));
        if (end > data.length) data = used == 0 ? new float[end] : Arrays.copyOf(data, end);
    }

    void appendIndexed(GlbGeometry.Primitive model) {
        var position = model.attribute("POSITION", 3);
        var normal = model.attribute(model.has("_SHADING") ? "_SHADING" : "NORMAL", 3);
        var uv = model.attribute(model.has("_PERCHED") ? "_PERCHED" : "TEXCOORD_0", 2);
        var surface = model.attribute("_SURFACE", 1);
        var color = model.attribute("COLOR_0", 3);
        var packed = position.interleavedFloats(normal, uv, surface, color);
        int end = Math.addExact(used, Math.multiplyExact(model.cornerCount(), FLOATS));
        if (end > data.length) data = Arrays.copyOf(data, Math.max(end, data.length * 2));
        for (int i = 0, at = used; i < model.cornerCount(); i++, at += FLOATS) {
            if ((i & 2047) == 0) budget.checkpoint();
            int id = model.index(i);
            if (packed != null) {
                int offset = id * position.byteStride();
                for (int j = 0; j < FLOATS; j++) {
                    float value = packed.getFloat(offset + j * Float.BYTES);
                    if (!Float.isFinite(value)) throw new IllegalArgumentException("Invalid prototype vertex");
                    data[at + j] = value;
                }
                continue;
            }
            position.copy(id, data, at);
            normal.copy(id, data, at + 3);
            uv.copy(id, data, at + 6);
            data[at + 8] = surface.get(id, 0);
            color.copy(id, data, at + 9);
        }
        used = end;
    }

    // Share a complete vertex between patches before spatial sorting and indexing.
    void repeatVertex(int index) {
        if (used + FLOATS > data.length) data = Arrays.copyOf(data, data.length * 2);
        System.arraycopy(data, index * FLOATS, data, used, FLOATS);
        used += FLOATS;
    }

    public void vertex(Point point, Point normal, double u, double v, int material, int tint) {
        if (used + FLOATS > data.length) data = Arrays.copyOf(data, data.length * 2);
        data[used++] = point.x;
        data[used++] = point.y;
        data[used++] = point.z;
        data[used++] = normal.x;
        data[used++] = normal.y;
        data[used++] = normal.z;
        data[used++] = (float) u;
        data[used++] = (float) v;
        data[used++] = material;
        data[used++] = (tint >> 16 & 255) / 255f;
        data[used++] = (tint >> 8 & 255) / 255f;
        data[used++] = (tint & 255) / 255f;
    }

    record GroundVertex(Point position, Point normal, int tint, int offset) {
        GroundVertex(Point position, Point normal, int tint) {
            this(position, normal, tint, 0);
        }

    }

    // Read one pair per surveyed point, before emitting the adjoining triangles.
    ToIntFunction<Point> shingle;

    GroundVertex bankPoint(Point point, Point normal, int tint) {
        return new GroundVertex(point, normal, tint, shingle == null ? 0 : shingle.applyAsInt(point));
    }

    // The island and headland share both endpoints and their chart offsets along each edge.
    void groundQuad(GroundVertex a, GroundVertex b, GroundVertex c, GroundVertex d, int material) {
        groundTriangle(a, b, c, material);
        groundTriangle(a, c, d, material);
    }

    void groundTriangle(GroundVertex a, GroundVertex b, GroundVertex c, int material) {
        groundVertex(a, material);
        groundVertex(b, material);
        groundVertex(c, material);
    }

    private void groundVertex(GroundVertex v, int material) {
        Point p = v.position;
        vertex(p, v.normal, (v.offset >> 16) / ShoreChart.UNITS, (short) v.offset / ShoreChart.UNITS, material, v.tint);
    }

    public void quad(Point a, Point b, Point c, Point d, int mat, int color, double u, double v) {
        Point n = b.minus(a).cross(d.minus(a)).unit();
        double offset = mat == SHAKES ? a.z * .217 + a.x * .671 : 0;
        double row = 0;
        boolean plank = mat == CEDAR_PLANK || mat == DOCK_PLANK;
        if (mat == CEDAR || mat == DOCK_WOOD || plank) {
            // Each scanned strip represents four metres along the fibre and 25 cm across it.
            if (d.minus(a).length() > b.minus(a).length()) {
                Point first = a;
                a = b;
                b = c;
                c = d;
                d = first;
            }
            u = b.minus(a).length() / 4.;
            v = Math.min(.985, d.minus(a).length() / .25);
            int grain =
                    Math.round(a.z * 100) * 19349663
                            ^ Math.round(a.x * 100) * 73856093
                            ^ Math.round(a.y * 100) * 83492791;
            row = (grain >>> 16) & 3;
            offset = (grain & 65535) / 65536.;
        }
        vertex(a, n, offset, row, mat, color);
        vertex(b, n, offset + u, row, plank ? mat + 1 : mat, color);
        vertex(c, n, offset + u, row + v, plank ? mat + 3 : mat, color);
        vertex(a, n, offset, row, mat, color);
        vertex(c, n, offset + u, row + v, plank ? mat + 3 : mat, color);
        vertex(d, n, offset, row + v, plank ? mat + 2 : mat, color);
    }

    public void box(double x, double y, double z, double w, double h, double d, int mat, int tint) {
        int top = mat;
        mat = timberMaterial(mat);
        Point a = p(x, y, z), b = p(x + w, y, z), c = p(x + w, y + h, z), e = p(x, y + h, z);
        Point shift = p(0, 0, d),
                f = a.add(shift),
                g = b.add(shift),
                j = c.add(shift),
                k = e.add(shift);
        quad(f, g, j, k, mat, tint, w / 2, h / 1.4);
        quad(b, a, e, c, mat, tint, w / 2, h / 1.4);
        quad(g, b, c, j, mat, tint, d / 2, h / 1.4);
        quad(a, f, k, e, mat, tint, d / 2, h / 1.4);
        quad(k, j, c, e, top, tint, w / 2, d / 1.4);
        quad(a, b, g, f, mat, tint, w / 2, d / 1.4);
    }

    private static int timberRow(Point a) {
        return Math.floorMod((int) Math.floor(a.x * 19 + a.y * 57 + a.z * 17), 4);
    }

    // Continuous bark coordinates and normals across bends. Only the exposed tip needs an end cap.
    void limb(Point[] centres, double[] radii, int sides, int tint) {
        limb(centres, radii, sides, tint, false);
    }

    void limb(Point[] centres, double[] radii, int sides, int tint, boolean broken) {
        Point root = centres[0], tip = centres[centres.length - 1], axis = tip.minus(root).unit();
        Point side = axis.cross(Math.abs(axis.y) < .85 ? p(0, 1, 0) : p(1, 0, 0)).unit();
        double[] us = new double[centres.length];
        us[0] = .38 * Math.sin(1.73 * root.y + 1.1 * root.z);
        double v = .5 * Math.cos(root.x * .7 + root.y * 2.1);
        int last = centres.length - 1;
        // Scale the bark along the branch to its circumference, and leave
        // space in U for the wind band encoded by rigTree.
        double pitch = Math.max(.27, Math.max(8.1 * radii[0], tip.minus(root).length() * .11));
        Point[][] ring = new Point[centres.length][sides], normals = new Point[centres.length][sides];
        for (int j = 0; j <= last; j++) {
            if (j > 0) us[j] = us[j - 1] + centres[j].minus(centres[j - 1]).length() / pitch;
            Point tangent = centres[Math.min(last, j + 1)].minus(centres[Math.max(0, j - 1)]).unit();
            Point up = tangent.cross(side).unit(), right = up.cross(tangent);
            double taper = (radii[Math.max(0, j - 1)] - radii[Math.min(last, j + 1)])
                    / Math.max(.001, centres[Math.min(last, j + 1)].minus(centres[Math.max(0, j - 1)]).length());
            for (int i = 0; i < sides; i++) {
                double angle = 2 * Math.PI * i / sides;
                Point radial = right.times(Math.cos(angle)).add(up.times(Math.sin(angle)));
                normals[j][i] = radial.add(tangent.times(taper)).unit();
                Point rim = centres[j].add(radial.times(radii[j]));
                if (broken && (j == 0 || j == last)) {
                    double split = .37 * Math.sin(2.3 * i + root.x) + .24 * Math.cos(1.37 * i + root.z);
                    rim = rim.add(tangent.times(split * radii[j]));
                }
                ring[j][i] = rim;
            }
        }
        for (int i = 0; i < sides; i++) {
            int next = (i + 1) % sides;
            double va = v + (double) i / sides, vb = v + (double) (i + 1) / sides;
            for (int j = 0; j < last; j++) {
                vertex(ring[j][i], normals[j][i], us[j], va, BARK, tint);
                vertex(ring[j][next], normals[j][next], us[j], vb, BARK, tint);
                vertex(ring[j + 1][next], normals[j + 1][next], us[j + 1], vb, BARK, tint);
                vertex(ring[j][i], normals[j][i], us[j], va, BARK, tint);
                vertex(ring[j + 1][next], normals[j + 1][next], us[j + 1], vb, BARK, tint);
                vertex(ring[j + 1][i], normals[j + 1][i], us[j + 1], va, BARK, tint);
            }
            if (broken) {
                splitEnd(root, ring[0], next, i, tint);
                splitEnd(tip, ring[last], i, next, tint);
                continue;
            }
            Point end = tip.minus(centres[last - 1]).unit();
            vertex(tip, end, us[last], v, BARK, tint);
            vertex(ring[last][i], end, us[last], va, BARK, tint);
            vertex(ring[last][next], end, us[last], vb, BARK, tint);
        }
    }

    private void splitEnd(Point p, Point[] rim, int i, int j, int tint) {
        Point face = rim[i].minus(p).cross(rim[j].minus(p)).unit();
        double a = 2 * Math.PI * i / rim.length, b = 2 * Math.PI * j / rim.length;
        vertex(p, face, .5, .5, END_GRAIN, tint);
        vertex(rim[i], face, .5 + .23 * Math.cos(a), .5 + .23 * Math.sin(a), END_GRAIN, tint);
        vertex(rim[j], face, .5 + .23 * Math.cos(b), .5 + .23 * Math.sin(b), END_GRAIN, tint);
    }

    public void taperedTimber(Point a, Point b, double r, double endRadius, int sides, int mat, int tint) {
        Point axis = b.minus(a).unit();
        Point side = axis.cross(Math.abs(axis.y) < .85 ? p(0, 1, 0) : p(1, 0, 0)).unit();
        Point up = axis.cross(side);
        double length = b.minus(a).length();
        double u = .38 * Math.sin(1.73 * a.y + 1.1 * a.z),
                offset =
                        mat == CEDAR || mat == DOCK_WOOD
                                ? timberRow(a)
                                : .50 * Math.cos(a.x * .7 + a.y * 2.1);
        for (int i = 0; i < sides; i++) {
            double t = 2 * Math.PI * i / sides, s = 2 * Math.PI * (i + 1) / sides;
            Point n = side.times(Math.cos(t)).add(up.times(Math.sin(t)));
            Point m = side.times(Math.cos(s)).add(up.times(Math.sin(s)));
            Point a0 = a.add(n.times(r)),
                    a1 = a.add(m.times(r)),
                    b0 = b.add(n.times(endRadius)),
                    b1 = b.add(m.times(endRadius));
            double v0 = offset + .986 * i / sides, v1 = offset + .986 * (i + 1) / sides;
            vertex(a0, n, u, v0, mat, tint);
            vertex(a1, m, u, v1, mat, tint);
            vertex(b1, m, u + length / 2.4, v1, mat, tint);
            vertex(a0, n, u, v0, mat, tint);
            vertex(b1, m, u + length / 2.4, v1, mat, tint);
            vertex(b0, n, u + length / 2.4, v0, mat, tint);
            int end = mat == CEDAR ? END_GRAIN : mat == DOCK_WOOD ? PILE_END : mat;
            vertex(a, axis.times(-1), .5, .5, end, tint);
            vertex(a1, axis.times(-1), .5 + .5 * Math.cos(s), .5 + .5 * Math.sin(s), end, tint);
            vertex(a0, axis.times(-1), .5 + .5 * Math.cos(t), .5 + .5 * Math.sin(t), end, tint);
            vertex(b, axis, .5, .5, end, tint);
            vertex(b0, axis, .5 + .5 * Math.cos(t), .5 + .5 * Math.sin(t), end, tint);
            vertex(b1, axis, .5 + .5 * Math.cos(s), .5 + .5 * Math.sin(s), end, tint);
        }
    }

}
