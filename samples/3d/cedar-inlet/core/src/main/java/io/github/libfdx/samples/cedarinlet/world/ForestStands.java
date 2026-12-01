package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.render.Backdrop;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Random;

/**
 * Spatial batches of conifers, littoral vegetation and scanned shore rocks shared by every view.
 */
public final class ForestStands implements Disposable {
    public enum Cover {
        FIR,
        BOULDER,
        COBBLES,
        SEDGE,
        BRUSH,
        SNAG,
        STONE_0,
        STONE_1,
        STONE_2,
        STONE_3,
        STONE_4,
        STONE_5
    }

    private record Plot(int x, int z, Cover cover) {}

    private record Placement(SceneryMesh.Point root, float scale, float cosine, float sine) {}

    private static final class Cell {
        final Cover cover;
        final int count;
        final BoundingBox bounds;
        final float[] transforms;
        private Buffer instances;
        private Cell[] stands;

        Cell(Cover cover, Buffer instances, int count, BoundingBox bounds, float[] transforms) {
            this.cover = cover;
            this.instances = instances;
            this.count = count;
            this.bounds = bounds;
            this.transforms = transforms;
        }

        Buffer instances(GraphicsDevice device) {
            if (instances == null) {
                var bytes = ByteBuffer.allocateDirect(count * 24).order(ByteOrder.nativeOrder());
                bytes.asFloatBuffer().put(transforms);
                bytes.position(bytes.capacity());
                instances = upload(device, bytes);
            }
            return instances;
        }

    }

    public final BasinVisibility basin = new BasinVisibility();
    private GraphicsDevice device;
    private SceneryMesh.Indexed firNeedles;

    private boolean disposed;
    private final ArrayList<Cell> canopyBlocks = new ArrayList<>();
    private final LinkedHashMap<Plot, ArrayList<Placement>> planting = new LinkedHashMap<>();
    private final ArrayList<Cell> cells = new ArrayList<>();
    private final FrustumCuller3D frustum = new FrustumCuller3D();
    private final Matrix4 mirror = new Matrix4().setToScale(1, -1, 1);
    private static final Cover[] COVERS = Cover.values();
    private static final int STONES = Cover.STONE_0.ordinal(),
            FAR_FIR = COVERS.length,
            CLOSE_STONES = FAR_FIR + 1,
            DISTANT_SEDGE = CLOSE_STONES + 6,
            DISTANT_BRUSH = DISTANT_SEDGE + 1;
    private final int[] first = new int[DISTANT_BRUSH + 1], count = new int[first.length];
    private final SceneryMesh.Indexed[] prototypes = new SceneryMesh.Indexed[first.length];
    private final Batches[] views = {new Batches(), new Batches()};
    private final BasinFloor floor = new BasinFloor();
    private final Buffer[] floorCasters = new Buffer[COVERS.length];
    private final int[] casterCount = new int[COVERS.length];
    private final ByteBuffer casterData = ByteBuffer.allocateDirect(BasinFloor.CAPACITY * 24).order(ByteOrder.nativeOrder());
    private boolean castersDirty;

    private final ArrayList<Placement> matureTrunks = new ArrayList<>();

    void matureTrunk(SceneryMesh.Point root, double height) {
        matureTrunks.add(new Placement(root, (float) height, 1, 0));
    }

    public Texture uploadCanopy(GraphicsDevice device) {
        return inletCanopy().upload(device);
    }

    StandCanopy inletCanopy() {
        var canopy = new StandCanopy();
        // Fir plots span 64 m. Include one outside ring for crowns overhanging the chart.
        for (var entry : planting.entrySet()) {
            var plot = entry.getKey();
            if (plot.cover != Cover.FIR || plot.x < -9 || plot.x > 8 || plot.z < -9 || plot.z > 8) continue;
            for (var tree : entry.getValue()) canopy.add(tree.root, 16 * tree.scale);
        }
        for (var tree : matureTrunks) canopy.add(tree.root, tree.scale);
        return canopy;
    }

    public void plant(SceneryMesh.Point root, double height, Random seed) {
        place(Cover.FIR, root, height / 16, seed);
    }

    void place(Cover cover, SceneryMesh.Point root, double scale, Random seed) {
        double yaw = seed.nextDouble() * 2 * Math.PI;
        if (cover == Cover.BOULDER) {
            placeStone(
                    2,
                    SceneryMesh.p(root.x(), root.y() - .12 * scale, root.z()),
                    scale,
                    yaw - 1.36);
            return;
        }
        place(cover, root, scale, yaw);
    }

    void placeStone(int shape, SceneryMesh.Point root, double scale, double yaw) {
        place(COVERS[STONES + shape], root, scale, yaw);
    }

    private void place(Cover cover, SceneryMesh.Point root, double scale, double yaw) {
        int metres = cover == Cover.FIR ? 64 : 28;
        var key =
                new Plot(
                        (int) Math.floor(root.x() / metres),
                        (int) Math.floor(root.z() / metres),
                        cover);
        planting.computeIfAbsent(key, unused -> new ArrayList<>())
                .add(
                        new Placement(
                                root, (float) scale, (float) Math.cos(yaw), (float) Math.sin(yaw)));
    }

    public void prepare(
            GraphicsDevice device,
            SceneryMesh mesh,
            AlpineShore shore,
            ShoreStones stones,
            LakeTerrain lake) {
        this.device = device;
        for (int i = 0; i < first.length; i++) {
            first[i] = mesh.count();
            if (i == DISTANT_SEDGE || i == DISTANT_BRUSH) {
                shore.distantCover(i == DISTANT_BRUSH);
            } else if (i == FAR_FIR) {
                // The envelope includes every baked azimuth and elevation plus a filtering gutter.
                double[] u = {.43, .57, .91, .91, .55, .45, .09, .09},
                        v = {0, 0, .27, .55, 1, 1, .55, .27};
                var normal = SceneryMesh.p(0, 0, 1);
                for (int k = 1; k + 1 < u.length; k++) {
                    for (int corner = 0; corner < 3; corner++) {
                        int point = corner == 0 ? 0 : corner == 1 ? k : k + 1;
                        mesh.vertex(
                                SceneryMesh.p(12 * (u[point] - .5), 18 * v[point] - 1, 0),
                                normal,
                                u[point],
                                v[point],
                                30,
                                SceneryMesh.WHITE);
                    }
                }
            } else if (i == Cover.FIR.ordinal()) {
                shore.coniferPrototype(15, true);
                mesh.tagInstancedFir(first[i]);
                firNeedles = mesh.extract(device, mesh.partitionNeedles(first[i]));
            } else {
                if (i >= CLOSE_STONES || i >= STONES && i < FAR_FIR) {
                    boolean close = i >= CLOSE_STONES;
                    int shape = i - (close ? CLOSE_STONES : STONES);
                    stones.prototype(mesh, shape, close);
                    if (close) mesh.surveyObstacle(lake, COVERS[STONES + shape], first[i]);
                    count[i] = mesh.count() - first[i];
                    prototypes[i] = mesh.extract(device, first[i]);
                    continue;
                }
                Cover cover = COVERS[i];
                switch (cover) {
                    case BOULDER -> {}
                    case COBBLES -> {
                        Random gravel = new Random(732);
                        for (int k = 0; k < 9; k++) {
                            double a = gravel.nextDouble() * Math.PI * 2,
                                    r = gravel.nextDouble() * 1.45;
                            stones.pebble(
                                    mesh,
                                    k % stones.count(),
                                    SceneryMesh.p(r * Math.sin(a), -.06, r * Math.cos(a)),
                                    .12 + .36 * gravel.nextDouble(),
                                    a);
                        }
                    }
                    case BRUSH, SEDGE, SNAG -> shore.bankPrototype(cover);
                    default -> throw new IllegalStateException();
                }
                if (solid(cover) && cover != Cover.BOULDER)
                    mesh.surveyObstacle(lake, cover, first[i]);
            }
            if (i == Cover.SEDGE.ordinal() || i == Cover.BRUSH.ordinal()) mesh.tagCover(first[i]);
            count[i] = mesh.count() - first[i];
            prototypes[i] = mesh.extract(device, first[i]);
        }
        for (var tree : matureTrunks) lake.trunk(tree.root, tree.scale);
        matureTrunks.clear();
        for (var entry : planting.entrySet()) {
            Cover cover = entry.getKey().cover;
            var trees = entry.getValue();
            int offset = 0;
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            float[] records = new float[6 * trees.size()];
            for (Placement t : trees) {

                var p = t.root;
                records[offset++] = p.x();
                records[offset++] = p.y();
                records[offset++] = p.z();
                records[offset++] = t.scale;
                records[offset++] = t.cosine;
                records[offset++] = t.sine;
                if (cover == Cover.FIR) lake.trunk(p, 16 * t.scale);
                if (solid(cover)
                        && (p.y() < 1.6f || cover.ordinal() >= STONES)
                        && p.y() + 2 * t.scale > -.23)
                    lake.obstacle(cover, p, t.scale, t.cosine, t.sine);
                float radius = (cover == Cover.FIR ? 5 : 3) * t.scale;
                x0 = Math.min(x0, p.x() - radius);
                x1 = Math.max(x1, p.x() + radius);
                z0 = Math.min(z0, p.z() - radius);
                z1 = Math.max(z1, p.z() + radius);
                y0 = Math.min(y0, p.y() - .5f * t.scale);
                y1 = Math.max(y1, p.y() + (cover == Cover.FIR ? 16.5f : 2.5f) * t.scale);
            }
            BoundingBox bounds = BoundingBox.of(Vector3.of(x0, y0, z0), Vector3.of(x1, y1, z1));
            cells.add(new Cell(cover, null, trees.size(), bounds, records));
        }
        groupCanopy(device);
        planting.clear();
        int[] capacity = new int[first.length];
        for (Cell c : cells) {
            int t = c.cover.ordinal();
            capacity[t] += c.count;
            if (t == Cover.SEDGE.ordinal()) capacity[DISTANT_SEDGE] += c.count;
            if (t == Cover.BRUSH.ordinal()) capacity[DISTANT_BRUSH] += c.count;
            if (t >= STONES) capacity[CLOSE_STONES + t - STONES] += c.count;
        }
        for (Batches b : views) b.create(device, capacity);
    }

    private void groupCanopy(GraphicsDevice device) {
        var blocks = new LinkedHashMap<Plot, ArrayList<Cell>>();
        for (Cell cell : cells)
            if (cell.cover == Cover.FIR) {
                var lo = cell.bounds.min();
                var key =
                        new Plot(
                                (int) Math.floor(lo.x() / 640),
                                (int) Math.floor(lo.z() / 640),
                                Cover.FIR);
                blocks.computeIfAbsent(key, unused -> new ArrayList<>()).add(cell);
            }
        for (var group : blocks.values()) {
            // Views from the inlet see the lake-facing stands first. Their opaque
            // needles can reject fragments of uphill stands in the same draw.
            group.sort(Comparator.comparingDouble(c -> {
                var lo = c.bounds.min();
                var hi = c.bounds.max();
                double x = (lo.x() + hi.x()) * .5, z = (lo.z() + hi.z()) * .5;
                return x * x + z * z;
            }));
            int total = 0;
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            for (Cell c : group) {
                total += c.count;
                var lo = c.bounds.min();
                var hi = c.bounds.max();
                x0 = Math.min(x0, lo.x());
                y0 = Math.min(y0, lo.y());
                z0 = Math.min(z0, lo.z());
                x1 = Math.max(x1, hi.x());
                y1 = Math.max(y1, hi.y());
                z1 = Math.max(z1, hi.z());
            }
            var bytes = ByteBuffer.allocateDirect(total * 24).order(ByteOrder.nativeOrder());
            var floats = bytes.asFloatBuffer();
            for (Cell c : group) floats.put(c.transforms);
            bytes.position(bytes.capacity());
            var block = new Cell(Cover.FIR, upload(device, bytes), total,
                    BoundingBox.of(Vector3.of(x0, y0, z0), Vector3.of(x1, y1, z1)), null);
            block.stands = group.toArray(new Cell[0]);
            canopyBlocks.add(block);
        }
    }

    private static boolean solid(Cover cover) {
        return cover.ordinal() >= STONES || cover == Cover.COBBLES || cover == Cover.SNAG;
    }

    public static Buffer upload(GraphicsDevice device, ByteBuffer data) {
        data.flip();
        Buffer buffer =
                device.createBuffer(
                        BufferDescriptor.staticVertex("Shoreline transforms", data.remaining()));
        try {
            device.writeBuffer(buffer, data);
            return buffer;
        } catch (RuntimeException | Error failure) {
            buffer.dispose();
            throw failure;
        }
    }

    // Rebuild only when the padded visibility list changes. Each view owns its buffers
    // so uploading the mirror list cannot overwrite a submitted main-view list.
    private final class CardBatch {
        private ByteBuffer data = ByteBuffer.allocateDirect(256 * 24).order(ByteOrder.nativeOrder());
        private FloatBuffer values = data.asFloatBuffer();
        private Buffer instances;
        private int count;

        void add(float[] source, int offset, int length) {
            if (values.remaining() < length) {
                int capacity = Math.max(values.position() + length, values.capacity() * 2);
                var storage = ByteBuffer.allocateDirect(4 * capacity).order(ByteOrder.nativeOrder());
                var larger = storage.asFloatBuffer();
                values.flip();
                larger.put(values);
                data = storage;
                values = larger;
            }
            values.put(source, offset, length);
        }

        void upload() {
            count = values.position() / 6;
            if (count == 0) return;
            data.clear().limit(count * 24);
            if (instances == null || instances.size() < data.remaining()) {
                if (instances != null) instances.dispose();
                instances = device.createBuffer(BufferDescriptor.vertex("Visible canopy silhouettes", data.capacity()));
            }
            device.writeBuffer(instances, data);
        }

        void draw(RenderPass pass) {
            if (count > 0) prototypes[FAR_FIR].draw(pass, instances, count);
        }

        void dispose() {
            if (instances != null) instances.dispose();
        }

    }

    private final class Batches {
        float ex = Float.NaN, ey, ez, fx, fy, fz, focal, aspect;
        boolean deferred;
        float canopyX, canopyZ, liveCanopyRadius;
        final ByteBuffer[] data = new ByteBuffer[3 * first.length];
        final Buffer[] gpu = new Buffer[data.length];
        final int[] size = new int[data.length];
        final ArrayList<Cell> orderedCanopy = new ArrayList<>();
        final CardBatch liveCards = new CardBatch(), outerCards = new CardBatch();

        private double distance(Cell c) {
            var lo = c.bounds.min();
            var hi = c.bounds.max();
            double x = (lo.x() + hi.x()) * .5 - ex, z = (lo.z() + hi.z()) * .5 - ez;
            return x * x + z * z;
        }

        void orderCanopy() {
            if (orderedCanopy.isEmpty()) orderedCanopy.addAll(canopyBlocks);
            for (int i = 1; i < orderedCanopy.size(); i++) {
                Cell next = orderedCanopy.get(i);
                double target = distance(next);
                int k = i;
                while (k > 0 && distance(orderedCanopy.get(k - 1)) > target) {
                    orderedCanopy.set(k, orderedCanopy.get(k - 1));
                    k--;
                }
                orderedCanopy.set(k, next);
            }
        }

        void create(GraphicsDevice device, int[] capacity) {
            for (int i = 0; i < data.length; i++) {
                int type = i % first.length;
                int slots = capacity[type];
                if (i >= 2 * first.length) slots = floorType(type) ? BasinFloor.CAPACITY : 0;
                else if (i >= first.length && !staticInstance(type)) slots = 0;
                if (slots > 0) {
                    data[i] =
                            ByteBuffer.allocateDirect(slots * 24)
                                    .order(ByteOrder.nativeOrder());
                    gpu[i] =
                            device.createBuffer(
                                    BufferDescriptor.vertex(
                                            "Visible shoreline instances", slots * 24));
                }
            }
        }

        void add(int type, float[] records, int off) {
            if (type < first.length && staticInstance(type)) {
                // Both stone LODs must follow the terrain as the boat moves. Ownership
                // can change only on a capture, even if culling rebuilds the batch first.
                float dx = records[off] - (liveCanopyRadius > 0 ? canopyX : ex);
                float dz = records[off + 2] - (liveCanopyRadius > 0 ? canopyZ : ez);
                float radius = liveCanopyRadius > 0 ? liveCanopyRadius : 14;
                if (type == Cover.FIR.ordinal())
                    radius = Math.max(radius, 4 * records[off + 3] + Math.max(14, focal * .0105f));
                if (dx * dx + dz * dz > radius * radius) type += first.length;
            }
            put(type, records, off);
        }

        void put(int type, float[] records, int off) {
            ByteBuffer dst = data[type];
            for (int k = 0; k < 6; k++) dst.putFloat(records[off + k]);
        }

        void addCover(int type, float[] records, int off, double distance, boolean streamed) {
            int group = streamed ? 2 * first.length : 0;
            double projected = records[off + 3] * (double) focal;
            if (projected < .45 * distance) return;
            if (type >= STONES) {
                if ((distance - 1.8) * 45 < projected) add(group + CLOSE_STONES + type - STONES, records, off);
                if ((distance + 1.8) * 98 > projected) add(group + type, records, off);
            } else if (type == BasinFloor.BRUSH || type == BasinFloor.SEDGE) {
                if ((distance - 1.8) * 11 < projected) add(group + type, records, off);
                if (projected > .48 * distance && (distance + 1.8) * 26 > projected)
                    add(group + (type == BasinFloor.BRUSH ? DISTANT_BRUSH : DISTANT_SEDGE), records, off);
            } else if (projected > .48 * distance) add(group + type, records, off);
        }

        void dispose() {
            liveCards.dispose();
            outerCards.dispose();
            for (Buffer b : gpu) if (b != null) b.dispose();
        }
    }

    private static boolean staticInstance(int type) {
        return type != Cover.BRUSH.ordinal() && type != Cover.SEDGE.ordinal()
                && type != DISTANT_SEDGE && type != DISTANT_BRUSH;
    }

    private static boolean floorType(int type) {
        return type == BasinFloor.SEDGE || type == BasinFloor.BRUSH || type == DISTANT_SEDGE || type == DISTANT_BRUSH
                || (type >= STONES && type < FAR_FIR) || (type >= CLOSE_STONES && type < DISTANT_SEDGE);
    }

    public void drawVisible(RenderPass pass, boolean reflected, int layer, boolean local) {
        var batch = views[reflected ? 1 : 0];
        for (int i = 0; i < batch.size.length; i++) {
            if (batch.size[i] == 0) continue;
            int type = i % first.length;
            boolean captured = i < 2 * first.length && staticInstance(type) && (local || i >= first.length);
            if (layer == 0 || captured == (layer > 0))
                prototypes[type].draw(pass, batch.gpu[i], batch.size[i]);
        }
    }

    private boolean trees = true, shoreline = true;

    public void selectLayers(boolean trees, boolean shoreline) {
        if (this.trees == trees && this.shoreline == shoreline) return;
        this.trees = trees;
        this.shoreline = shoreline;
        for (Batches view : views) view.aspect = -1;
    }

    private boolean visibleCover(Cover cover) {
        return cover == Cover.FIR || cover == Cover.SNAG ? trees : shoreline;
    }

    public boolean prepareView(GraphicsDevice device, Camera camera, boolean reflected, float focal,
            boolean mainViewRebuilt, float liveRadius, Backdrop backdrop) {
        var view = views[reflected ? 1 : 0];
        var at = camera.position();
        // Keep ownership stable between captures. Turning the camera can rebuild the
        // visible instance list without moving a stand between the live and cached passes.
        boolean moveCanopy = Math.abs(liveRadius - view.liveCanopyRadius) > 1 || liveRadius > 0
                && Math.max(Math.abs(at.x() - view.canopyX), Math.abs(at.z() - view.canopyZ)) > 8;
        if (moveCanopy) {
            view.canopyX = at.x();
            view.canopyZ = at.z();
            view.liveCanopyRadius = liveRadius;
            backdrop.invalidate();
        }
        var dir = camera.direction();
        float aspect = camera.viewportWidth() / camera.viewportHeight();
        float travel = Math.abs(at.x() - view.ex) + Math.abs(at.y() - view.ey) + Math.abs(at.z() - view.ez);
        float facing = dir.x() * view.fx + dir.y() * view.fy + dir.z() * view.fz;
        float zoom = Math.abs(focal - view.focal) / focal;
        if (!moveCanopy && travel < 1.75f && facing > .999f && zoom < .008f && view.aspect == aspect) {
            view.deferred = false;
            return false;
        }
        // Batches cover nine extra degrees. On a small move the previous reflected batch
        // still covers the frustum for one frame; only its instance list is reused.
        if (!moveCanopy && reflected && mainViewRebuilt && !view.deferred && travel < 2.5f && facing > .9985f
                && zoom < .012f && view.aspect == aspect) {
            view.deferred = true;
            return false;
        }
        view.deferred = false;
        view.ex = at.x();
        view.ey = at.y();
        view.ez = at.z();
        view.fx = dir.x();
        view.fy = dir.y();
        view.fz = dir.z();
        view.focal = focal;
        view.aspect = aspect;
        if (trees) view.orderCanopy();
        view.liveCards.values.clear();
        view.outerCards.values.clear();
        for (ByteBuffer b : view.data) if (b != null) b.clear();
        float fov = camera.fieldOfView();
        camera.fieldOfView(Math.min(163, fov + 9)).update();
        frustum.update(camera);
        camera.fieldOfView(fov).update();
        double ex = camera.position().x(), ey = camera.position().y(), ez = camera.position().z();
        // A 64 m stand may straddle the near plane. Cull individual trees and rocks as well,
        // retaining the rebuild travel margin and their complete wind/rotation envelopes.
        double tanY = Math.tan(Math.toRadians(Math.min(163, fov + 9)) * .5);
        double tanX = tanY * aspect, padX = Math.hypot(1, tanX), padY = Math.hypot(1, tanY);
        var up = camera.up();
        double rx = dir.y()*up.z()-dir.z()*up.y(), ry = dir.z()*up.x()-dir.x()*up.z(),
                rz = dir.x()*up.y()-dir.y()*up.x();
        double invRight = 1 / Math.sqrt(rx*rx + ry*ry + rz*rz);
        rx *= invRight; ry *= invRight; rz *= invRight;
        double ux = ry*dir.z()-rz*dir.y(), uy = rz*dir.x()-rx*dir.z(), uz = rx*dir.y()-ry*dir.x();
        if (shoreline && basin.enabled) {
            collectFloor(view, reflected, Math.hypot(tanX, tanY));
        }
        for (Cell cell : cells) {
            if (!visibleCover(cell.cover)) continue;
            var lo = cell.bounds.min();
            var hi = cell.bounds.max();
            double range = cell.cover == Cover.FIR ? Math.max(view.liveCanopyRadius + 16, 30 * focal * 1.012 / 110 + 3) : 3 * focal;
            if (ex + range < lo.x()
                    || ex - range > hi.x()
                    || ez + range < lo.z()
                    || ez - range > hi.z()) continue;
            if (!frustum.isVisible(cell.bounds, reflected ? mirror : null)) continue;
            int type = cell.cover.ordinal();
            // The mesh and its impostor must use the same camera capture throughout a blend.
            boolean splitFir = cell.cover == Cover.FIR && view.liveCanopyRadius > 0;
            int firBatch = splitFir && Backdrop.distant(cell.bounds, view.canopyX, view.canopyZ, view.liveCanopyRadius)
                    ? type + first.length : type;
            float[] records = cell.transforms;
            for (int i = 0; i < records.length; i += 6) {
                double dx = records[i] - ex,
                        dy = records[i + 1] - ey,
                        dz = records[i + 2] - ez,
                        scale = records[i + 3];
                boolean fir = type == Cover.FIR.ordinal();
                double centre = records[i + 1] + (fir ? 8 : 1) * scale;
                double vy = (reflected ? -centre : centre) - ey;
                double depth = dx*dir.x() + vy*dir.y() + dz*dir.z();
                double radius = (fir ? 11 : 5) * scale + 2.6;
                if (depth < -radius || Math.abs(dx*rx + vy*ry + dz*rz) > depth*tanX + radius*padX
                        || Math.abs(dx*ux + vy*uy + dz*uz) > depth*tanY + radius*padY) continue;
                if (fir) dy += 8 * scale;
                double distance = Math.max(.05, Math.sqrt(dx * dx + dy * dy + dz * dz));
                if (type == Cover.FIR.ordinal()) {
                    // The shader gives fully resolved trees zero impostor coverage. Keep
                    // the same travel and projection guard as the detailed mesh during a blend.
                    if (splitFir && firBatch == type && 16 * scale * focal < 245 * 1.012 * (distance + 2.5)) {
                        view.liveCards.add(records, i, 6);
                    }
                    if (16 * scale * focal * 1.012 > 110 * (distance - 2.5)) {
                        if (splitFir) view.put(firBatch, records, i);
                        else if (16 * scale * focal < 245 * 1.012 * (distance + 2.5))
                            view.put(type + first.length, records, i);
                        else view.add(type, records, i);
                    }
                } else view.addCover(type, records, i, distance, false);
            }
        }
        if (trees && view.liveCanopyRadius > 0) {
            // In a block that straddles the capture boundary, gather the distant
            // stands once. Entirely distant blocks keep their immutable GPU buffer.
            for (Cell block : view.orderedCanopy) {
                if (Backdrop.distant(block.bounds, view.canopyX, view.canopyZ, view.liveCanopyRadius)
                        || !frustum.isVisible(block.bounds, reflected ? mirror : null)) continue;
                for (Cell stand : block.stands) {
                    if (Backdrop.distant(stand.bounds, view.canopyX, view.canopyZ, view.liveCanopyRadius)
                            && frustum.isVisible(stand.bounds, reflected ? mirror : null)) {
                        view.outerCards.add(stand.transforms, 0, stand.transforms.length);
                    }
                }
            }
        }
        view.liveCards.upload();
        view.outerCards.upload();
        for (int i = 0; i < view.data.length; i++) {
            var b = view.data[i];
            if (b == null) continue;
            b.flip();
            view.size[i] = b.remaining() / 24;
            if (b.hasRemaining()) device.writeBuffer(view.gpu[i], b);
        }
        return true;
    }

    public void updateFloor(LakeTerrain lake, Camera camera) {
        if (shoreline && basin.enabled && floor.update(lake, camera.position().x(), camera.position().z()))
            castersDirty = true;
    }

    private void drawFloorSurvey(RenderPass pass) {
        if (!shoreline || !basin.enabled) return;
        for (int type = 0; type < COVERS.length; type++) {
            if (type != BasinFloor.BRUSH && type != BasinFloor.SEDGE && type < STONES) continue;
            if (castersDirty) {
                casterData.clear();
                for (BasinFloor.Tile tile : floor.tiles) {
                    for (int j = 0; j < tile.count; j++) {
                        if (tile.kind[j] != type) continue;
                        for (int k = 0; k < 6; k++) casterData.putFloat(tile.instances[j * 6 + k]);
                    }
                }
                casterData.flip();
                casterCount[type] = casterData.remaining() / 24;
                if (casterCount[type] > 0) {
                    if (floorCasters[type] == null) floorCasters[type] = device.createBuffer(
                            BufferDescriptor.vertex("Forest floor shadow instances", casterData.capacity()));
                    device.writeBuffer(floorCasters[type], casterData);
                }
            }
            if (casterCount[type] > 0) {
                int mesh = type == BasinFloor.SEDGE ? DISTANT_SEDGE : type == BasinFloor.BRUSH ? DISTANT_BRUSH : type;
                prototypes[mesh].draw(pass, floorCasters[type], casterCount[type]);
            }
        }
        castersDirty = false;
    }

    private void collectFloor(Batches view, boolean reflected, double frustumSlope) {
        for (BasinFloor.Tile tile : floor.tiles) {
            float[] records = tile.instances;
            for (int i = 0; i < tile.count; i++) {
                int off = i * 6;
                double x = records[off] - view.ex, y = records[off + 1], z = records[off + 2] - view.ez;
                double dy = y - view.ey;
                double range2 = x * x + dy * dy + z * z;
                // The shader finishes fading at 43 m. Leave room for camera travel between rebuilds.
                if (range2 > 46 * 46) continue;
                double vy = (reflected ? -y : y) - view.ey;
                double depth = x * view.fx + vy * view.fy + z * view.fz;
                double margin = 4 + 3 * records[off + 3];
                double width = Math.max(0., depth) * frustumSlope + margin;
                if (depth < -margin || x*x + vy*vy + z*z - depth*depth > width * width) continue;
                view.addCover(tile.kind[i], records, off, Math.max(.05, Math.sqrt(range2)), true);
            }
        }
    }

    public float liveCanopyRadius(boolean reflected) {
        return views[reflected ? 1 : 0].liveCanopyRadius;
    }

    public void drawCrowns(RenderPass pass, Camera camera, boolean reflected, int layer) {
        frustum.update(camera);
        var v = views[reflected ? 1 : 0];
        int fir = Cover.FIR.ordinal();
        if (layer <= 0 && v.size[fir] > 0) firNeedles.draw(pass, v.gpu[fir], v.size[fir]);
        int outer = fir + first.length;
        if (layer >= 0 && v.size[outer] > 0) firNeedles.draw(pass, v.gpu[outer], v.size[outer]);
        if (layer < 0) {
            v.liveCards.draw(pass);
            return;
        }
        if (layer > 0) v.outerCards.draw(pass);
        for (Cell block : v.orderedCanopy) {
            if (layer > 0 && v.liveCanopyRadius > 0
                    && !Backdrop.distant(block.bounds, v.canopyX, v.canopyZ, v.liveCanopyRadius)) continue;
            if (frustum.isVisible(block.bounds, reflected ? mirror : null) && !basin.hidden(block.bounds, reflected))
                prototypes[FAR_FIR].draw(pass, block.instances, block.count);
        }
    }

    public void drawSurvey(RenderPass pass, boolean bed, boolean overhead, float range, float x, float z) {
        if (!bed && range < 64) drawFloorSurvey(pass);
        if (range > 2000) {
            if (trees) for (Cell c : canopyBlocks) prototypes[FAR_FIR].draw(pass, c.instances, c.count);
            return;
        }
        for (Cell c : cells) {
            if (!visibleCover(c.cover)) continue;
            if (bed && c.cover != Cover.COBBLES && c.cover.ordinal() < STONES) continue;

            var lo = c.bounds.min();
            var hi = c.bounds.max();
            if (lo.x() > x + range
                    || hi.x() < x - range
                    || lo.z() > z + range
                    || hi.z() < z - range) continue;
            int type = c.cover.ordinal();
            if (!overhead && type == Cover.BRUSH.ordinal()) type = DISTANT_BRUSH;
            if (!overhead && type == Cover.SEDGE.ordinal()) type = DISTANT_SEDGE;
            if (c.cover == Cover.FIR && !overhead) type = FAR_FIR;
            if (c.cover.ordinal() >= STONES && range < 64)
                type = CLOSE_STONES + c.cover.ordinal() - STONES;
            var instances = c.instances(device);
            prototypes[type].draw(pass, instances, c.count);
            if (type == Cover.FIR.ordinal()) firNeedles.draw(pass, instances, c.count);
        }
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        for (Buffer b : floorCasters) if (b != null) b.dispose();
        for (Cell cell : cells) if (cell.instances != null) cell.instances.dispose();
        cells.clear();
        for (Cell c : canopyBlocks) c.instances.dispose();
        canopyBlocks.clear();
        for (Batches b : views) b.dispose();
        if (firNeedles != null) firNeedles.dispose();
        for (var p : prototypes) if (p != null) p.dispose();
        disposed = true;
    }

}
