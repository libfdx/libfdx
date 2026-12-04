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
import io.github.libfdx.math.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Random;
import java.util.function.ObjDoubleConsumer;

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
        MEADOW,
        STONE_0,
        STONE_1,
        STONE_2,
        STONE_3,
        STONE_4,
        STONE_5
    }

    private record Plot(int x, int z, Cover cover) {}

    private record Placement(SceneryMesh.Point root, float scale, float rotationX, float rotationY) {}

    private static final class Cell {
        final Cover cover;
        final int count;
        final BoundingBox bounds;
        final float[] transforms;
        // One LOD bit per view for each placed log or cobble cluster.
        final byte[] propLevels;
        private Buffer instances;
        private Cell[] stands;
        private int[] crownEnds;
        private Buffer[] crownInstances;

        Cell(Cover cover, Buffer instances, int count, BoundingBox bounds, float[] transforms) {
            this.cover = cover;
            this.instances = instances;
            this.count = count;
            this.bounds = bounds;
            this.transforms = transforms;
            propLevels = distantProp(cover.ordinal()) < 0 ? null : new byte[count];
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

        Buffer crownInstances(GraphicsDevice device, int form, int start, int amount) {
            if (crownInstances == null) crownInstances = new Buffer[crownEnds.length];
            if (crownInstances[form] == null) {
                var bytes = ByteBuffer.allocateDirect(amount * 24).order(ByteOrder.nativeOrder());
                bytes.asFloatBuffer().put(transforms, start * 6, amount * 6);
                bytes.position(bytes.capacity());
                crownInstances[form] = upload(device, bytes);
            }
            return crownInstances[form];
        }

    }

    public final BasinVisibility basin = new BasinVisibility();
    private GraphicsDevice device;
    private final SceneryMesh.Indexed[] firNeedles = new SceneryMesh.Indexed[FirCrown.FORMS.length];

    private boolean disposed;
    private final ArrayList<Cell> canopyBlocks = new ArrayList<>();
    private final LinkedHashMap<Plot, ArrayList<Placement>> planting = new LinkedHashMap<>();
    private final double[] groundPlane = new double[3];
    private final ArrayList<Cell> cells = new ArrayList<>();
    private final FrustumCuller3D frustum = new FrustumCuller3D();
    private final Camera mirroredCamera = new Camera();
    private static final Cover[] COVERS = Cover.values();
    private static final double[] GRASS_LOD_END = {.038, .14, .43, 1.45};
    private static final int STONES = Cover.STONE_0.ordinal(),
            FAR_FIR = COVERS.length,
            CLOSE_STONES = FAR_FIR + 1,
            DISTANT_SEDGE = CLOSE_STONES + 6,
            DISTANT_BRUSH = DISTANT_SEDGE + 1,
            DISTANT_MEADOW = DISTANT_BRUSH + 1,
            DISTANT_COBBLES = DISTANT_MEADOW + 1,
            DISTANT_SNAG = DISTANT_COBBLES + 1,
            OTHER_FIRS = DISTANT_SNAG + 1,
            FAR_STONES = OTHER_FIRS + FirCrown.FORMS.length - 1,
            FIELD_GRASS = FAR_STONES + BasinTalus.SHAPES;

    private static int firType(int form) {
        return form == 0 ? Cover.FIR.ordinal() : OTHER_FIRS + form - 1;
    }

    private static boolean firTypeId(int type) {
        return type == Cover.FIR.ordinal() || type >= OTHER_FIRS && type < FAR_STONES;
    }

    private final int[] first = new int[FIELD_GRASS + GrassBlades.LEVELS], count = new int[first.length];
    private final SceneryMesh.Indexed[] prototypes = new SceneryMesh.Indexed[first.length];
    private final SceneryMesh.DistanceModel[] props = new SceneryMesh.DistanceModel[first.length];
    private final Batches[] views = {new Batches(), new Batches()};
    private final InstanceBatch nearbySedges = new InstanceBatch(Cover.SEDGE.ordinal());
    private final InstanceBatch nearbyFerns = new InstanceBatch(Cover.BRUSH.ordinal());
    private final InstanceBatch nearbyMeadow = new InstanceBatch(Cover.MEADOW.ordinal());
    private final BasinFloor floor = new BasinFloor();
    private MeadowPatches meadows;
    private final TalusSurvey nearTalus = new TalusSurvey(STONES), basinTalus = new TalusSurvey(FAR_STONES);
    private final Buffer[] floorCasters = new Buffer[COVERS.length];
    private final int[] casterCount = new int[COVERS.length];
    private final ByteBuffer casterData = ByteBuffer.allocateDirect(BasinFloor.GRASS_CAPACITY * 24).order(ByteOrder.nativeOrder());
    private boolean castersDirty;
    private boolean floorVisible;
    private int floorRevision;

    private final ArrayList<Placement> matureTrunks = new ArrayList<>();
    final LakeTerrain terrain;

    public ForestStands(LakeTerrain terrain) {
        this.terrain = terrain;
    }

    public ForestStands() {
        this(new LakeTerrain());
    }

    void matureTrunk(SceneryMesh.Point root, double height) {
        matureTrunks.add(new Placement(root, (float) height, 1, 0));
        terrain.trunk(root, height);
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
        plant(root, height, seed.nextDouble() * 2 * Math.PI);
    }

    void plant(SceneryMesh.Point root, double height, double yaw) {
        place(Cover.FIR, root, height / 16, yaw);
    }

    /** Visits each instanced fir's root and height in metres before prepare uploads the planting records. */
    public void visitPlantedFirs(ObjDoubleConsumer<SceneryMesh.Point> visitor) {
        for (var plot : planting.entrySet()) {
            if (plot.getKey().cover == Cover.FIR) {
                for (var tree : plot.getValue()) visitor.accept(tree.root, 16. * tree.scale);
            }
        }
    }

    void place(Cover cover, SceneryMesh.Point root, double scale, Random seed) {
        double yaw = seed.nextDouble() * 2 * Math.PI;
        if (cover == Cover.BOULDER) {
            placeStone(2, root, scale, yaw - 1.36);
            return;
        }
        place(cover, root, scale, yaw);
    }

    void placeStone(int shape, SceneryMesh.Point root, double scale, double yaw) {
        place(COVERS[STONES + shape], root, scale, yaw);
    }

    void placeFittedStone(int shape, SceneryMesh.Point root, float size, double yaw, double[] plane) {
        placeSolid(COVERS[STONES + shape], root, size, yaw, plane);
    }

    private void place(Cover cover, SceneryMesh.Point root, double scale, double yaw) {
        float size = (float) scale;
        if (solid(cover)) {
            double y = terrain.propBase(cover, root.x(), root.z(), size, groundPlane);
            for (int retry = 0; !Double.isFinite(y) && retry < 2 && cover != Cover.SNAG; retry++) {
                size *= .65f;
                y = terrain.propBase(cover, root.x(), root.z(), size, groundPlane);
            }
            if (Double.isFinite(y)) placeSolid(cover, SceneryMesh.p(root.x(), y, root.z()), size, yaw, groundPlane);
            return;
        }
        float cs = (float) Math.cos(yaw), sn = (float) Math.sin(yaw);
        if (cover == Cover.FIR) {
            double soil = terrain.grassPlane(root.x(), root.z(), groundPlane);
            if (soil > -1000 && (float) soil != root.y()) root = SceneryMesh.p(root.x(), soil, root.z());
            double stand = .5 + .5 * Math.sin(.012 * root.x() + .016 * root.z() + .7 * Math.sin(.027 * root.z()));
            double width = .78 + .27 * stand + .17 * cs * cs;
            terrain.trunk(root, 16 * scale * width);
            if (root.y() < 16 && cs > .85 && sn > 0) {
                terrain.perches.branch(FirCrown.leader(root, scale, cs, sn, stand, width),
                        cs, sn, VegetationWind.bend(16, 16, 0) * scale);
            }
        }
        add(cover, new Placement(root, size, cs, sn));
    }

    private void placeSolid(Cover cover, SceneryMesh.Point root, float size, double yaw, double[] plane) {
        // Negative yaw marks shoreline props whose horizontal footprint also serves collision queries.
        float rotation = (float) (yaw - 2 * Math.PI * Math.floor(yaw / (2 * Math.PI)) - 8);
        add(cover, new Placement(root, size, rotation, LakeTerrain.packedGrade(plane)));
        boolean waterContact = (root.y() < 1.6 || cover.ordinal() >= STONES) && root.y() + 2 * size > -.23;
        terrain.obstacle(cover, root, size, (float) Math.cos(yaw), (float) Math.sin(yaw),
                (float) plane[0], (float) plane[1], waterContact);
    }

    private void add(Cover cover, Placement site) {
        int metres = cover == Cover.FIR ? 64 : 28;
        var key = new Plot((int) Math.floor(site.root.x() / metres), (int) Math.floor(site.root.z() / metres), cover);
        planting.computeIfAbsent(key, unused -> new ArrayList<>()).add(site);
    }

    private static void cobbles(SceneryMesh mesh, ShoreStones stones) {
        Random gravel = new Random(732);
        for (int k = 0; k < 9; k++) {
            double a = gravel.nextDouble() * Math.PI * 2, r = gravel.nextDouble() * 1.45;
            stones.pebble(mesh, k % stones.count(), SceneryMesh.p(r * Math.sin(a), 0, r * Math.cos(a)),
                    .12 + .36 * gravel.nextDouble(), a);
        }
    }

    void surveySolids(ShoreStones stones) {
        var mesh = new SceneryMesh();
        for (int i = 0; i < stones.count(); i++) {
            int begin = mesh.count();
            stones.prototype(mesh, i, true);
            mesh.surveyObstacle(terrain, COVERS[STONES + i], begin);
            begin = mesh.count();
            stones.prototype(mesh, i, false);
            mesh.includeFootprint(terrain, COVERS[STONES + i], begin);
            begin = mesh.count();
            stones.distantPrototype(mesh, i);
            mesh.includeFootprint(terrain, COVERS[STONES + i], begin);
        }
        int begin = mesh.count();
        cobbles(mesh, stones);
        mesh.surveyObstacle(terrain, Cover.COBBLES, begin);
        begin = mesh.count();
        new AlpineShore(mesh, stones).bankPrototype(Cover.SNAG);
        mesh.surveyObstacle(terrain, Cover.SNAG, begin);
    }

    public void prepare(
            GraphicsDevice device,
            SceneryMesh mesh,
            AlpineShore shore,
            ShoreStones stones,
            LakeTerrain lake) {
        this.device = device;
        for (int i = 0; i < first.length; i++) {
            if (i == DISTANT_COBBLES || i == DISTANT_SNAG) continue;
            first[i] = mesh.count();
            if (i >= FIELD_GRASS) {
                GrassBlades.model(mesh, i - FIELD_GRASS);
            } else if (i >= FAR_STONES) {
                stones.distantPrototype(mesh, i - FAR_STONES);
            } else if (i == DISTANT_MEADOW || i == BasinFloor.MEADOW) {
                new SedgeTuft(mesh).meadow(i == DISTANT_MEADOW);
            } else if (i == DISTANT_SEDGE || i == DISTANT_BRUSH) {
                shore.distantCover(i == DISTANT_BRUSH);
            } else if (i == FAR_FIR) {
                // The vertex shader fits this shared five-vertex outline to the instance's crown.
                FirCrown.SLENDER.billboard(mesh);
            } else if (firTypeId(i)) {
                int form = i == Cover.FIR.ordinal() ? 0 : i - OTHER_FIRS + 1;
                shore.coniferPrototype(FirCrown.FORMS[form]);
                mesh.rigTree(first[i], SceneryMesh.p(0, 0, 0), 16);
                mesh.tagInstancedFir(first[i]);
                firNeedles[form] = mesh.extract(device, mesh.partitionNeedles(first[i]));
            } else {
                if (i >= CLOSE_STONES || i >= STONES && i < FAR_FIR) {
                    boolean close = i >= CLOSE_STONES;
                    int shape = i - (close ? CLOSE_STONES : STONES);
                    stones.prototype(mesh, shape, close);
                    count[i] = mesh.count() - first[i];
                    prototypes[i] = mesh.extract(device, first[i]);
                    continue;
                }
                Cover cover = COVERS[i];
                switch (cover) {
                    case BOULDER -> {}
                    case COBBLES -> cobbles(mesh, stones);
                    case BRUSH -> nearbyFerns.firstIndex = shore.bankPrototype(cover);
                    case SEDGE, SNAG -> shore.bankPrototype(cover);
                    default -> throw new IllegalStateException();
                }
            }
            if (i == BasinFloor.SEDGE || i == BasinFloor.BRUSH || i == BasinFloor.MEADOW) mesh.tagCover(first[i]);
            count[i] = mesh.count() - first[i];
            int low = distantProp(i);
            if (low >= 0) {
                var model = mesh.distanceModel(device, first[i], low == DISTANT_COBBLES ? .16f : .14f, 1);
                props[i] = props[low] = model;
                count[low] = model.reducedCount();
            } else prototypes[i] = mesh.extract(device, first[i]);
        }
        matureTrunks.clear();
        for (var entry : planting.entrySet()) {
            Cover cover = entry.getKey().cover;
            var trees = entry.getValue();
            boolean understory = cover == Cover.SEDGE || cover == Cover.BRUSH;
            if (understory) trees.removeIf(t -> !GroundCoverSite.suitable(lake, cover.ordinal(), t.root.x(), t.root.z(), t.scale));
            if (trees.isEmpty()) continue;
            int[] crownEnds = cover == Cover.FIR ? new int[FirCrown.FORMS.length] : null;
            if (crownEnds != null) trees.sort(Comparator.comparingInt(t -> FirCrown.at(t.root).ordinal()));
            int offset = 0;
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            float[] records = new float[6 * trees.size()];
            for (Placement t : trees) {

                var p = t.root;
                records[offset++] = p.x();
                records[offset++] = p.y();
                records[offset++] = p.z();
                records[offset++] = t.scale;
                int form = crownEnds == null ? 0 : FirCrown.at(p).ordinal();
                if (crownEnds != null) crownEnds[form]++;
                records[offset++] = t.rotationX + 4 * form;
                records[offset++] = t.rotationY;
                if (understory) {
                    GroundCoverSite.fit(lake, cover.ordinal(), records, offset - 6, false);
                    lake.reserveGrass(p.x(), p.z(), GroundCoverSite.reach(cover.ordinal(), t.scale));
                }
                float radius = (cover == Cover.FIR ? 7.25f : 3) * t.scale;
                x0 = Math.min(x0, p.x() - radius);
                x1 = Math.max(x1, p.x() + radius);
                z0 = Math.min(z0, p.z() - radius);
                z1 = Math.max(z1, p.z() + radius);
                float base = records[offset - 5];
                float slopeReach = solid(cover) ? (float) (terrain.propRadius(cover) * Math.hypot(
                        (((int) t.rotationY & 2047) - 1024) / 512., (((int) t.rotationY >> 11) - 1024) / 512.)) : 0;
                y0 = Math.min(y0, base - (understory ? 2.25f : .5f + slopeReach) * t.scale);
                y1 = Math.max(y1, base + (cover == Cover.FIR ? 16.5f : understory ? 4.5f : 2.5f + slopeReach) * t.scale);
            }
            BoundingBox bounds = BoundingBox.of(Vector3.of(x0, y0, z0), Vector3.of(x1, y1, z1));
            var cell = new Cell(cover, null, trees.size(), bounds, records);
            if (crownEnds != null) {
                for (int form = 1; form < crownEnds.length; form++) crownEnds[form] += crownEnds[form - 1];
                cell.crownEnds = crownEnds;
            }
            cells.add(cell);
        }
        groupCanopy(device);
        planting.clear();
        if (meadows != null) meadows.plantIslands();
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
    private final class InstanceBatch {
        private final int prototype;
        private ByteBuffer data = ByteBuffer.allocateDirect(256 * 24).order(ByteOrder.nativeOrder());
        private FloatBuffer values = data.asFloatBuffer();
        private Buffer instances;
        private int count;
        private int firstIndex;

        InstanceBatch(int prototype) {
            this.prototype = prototype;
        }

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
                instances = device.createBuffer(BufferDescriptor.vertex("Visible shoreline instances", data.capacity()));
            }
            device.writeBuffer(instances, data);
        }

        void draw(RenderPass pass) {
            if (count > 0) prototypes[prototype].draw(pass, instances, count, firstIndex);
        }

        void dispose() {
            if (instances != null) instances.dispose();
        }

    }

    private final class Batches {
        float ex = Float.NaN, ey, ez, fx, fy, fz, focal, aspect;
        float orderX = Float.NaN, orderZ;
        boolean deferred;
        int floorRevision, floorFrames;
        float canopyX, canopyZ, liveCanopyRadius;
        final InstanceBatch[] visible = new InstanceBatch[3 * first.length];
        final float[] nearestBark = new float[visible.length];
        float nearestTrunk;
        final ArrayList<Cell> orderedCanopy = new ArrayList<>();
        final ArrayList<Cell> nearbyCells = new ArrayList<>();
        float cellX = Float.NaN, cellZ, treeReach, coverReach;
        final InstanceBatch liveCards = new InstanceBatch(FAR_FIR), outerCards = new InstanceBatch(FAR_FIR);
        final InstanceBatch[] grass = new InstanceBatch[2 * GrassBlades.LEVELS];
        final InstanceBatch[] rocks = new InstanceBatch[2 * 3 * BasinTalus.SHAPES];
        float grassX = Float.NaN, grassY, grassZ, grassFx, grassFy, grassFz, grassFocal, grassAspect;

        Batches() {
            for (int i = 0; i < grass.length; i++) grass[i] = new InstanceBatch(FIELD_GRASS + i % GrassBlades.LEVELS);
            for (int i = 0; i < rocks.length; i++) {
                int level = i / BasinTalus.SHAPES % 3;
                rocks[i] = new InstanceBatch((level == 0 ? CLOSE_STONES : level == 1 ? STONES : FAR_STONES) + i % BasinTalus.SHAPES);
            }
        }

        void collectTalus(boolean reflected) {
            if (terrain.talus == null) return;
            for (var batch : rocks) batch.values.clear();
            double minimum = reflected ? .86 : .48;
            var index = terrain.talus.visibility;
            int ends = shoreline && basin.enabled ? index.select(frustum, ex, ey, ez, focal / minimum) : 0;
            for (int span = 0; span < ends; span += 2) for (int j = index.ranges[span]; j < index.ranges[span + 1]; j++) {
                var block = terrain.talus.blocks.get(j);
                var bounds = block.bounds;
                var lo = bounds.min(); var hi = bounds.max();
                double x = Math.max(0., Math.max(lo.x()-ex,ex-hi.x()));
                double y = Math.max(0., Math.max(lo.y()-ey,ey-hi.y()));
                double z = Math.max(0., Math.max(lo.z()-ez,ez-hi.z()));
                double range = block.largest * focal / minimum + 3;
                if (x*x + y*y + z*z > range*range || !frustum.isVisible(bounds, null)
                        || index.hidden(basin, bounds, j, reflected)) continue;
                int group = Backdrop.distant(bounds, canopyX, canopyZ, Math.max(18, liveCanopyRadius)) ? rocks.length / 2 : 0;
                for (int shape = 0; shape < block.poses.length; shape++) {
                    float[] poses = block.poses[shape];
                    if (poses == null) continue;
                    for (int i = 0; i < poses.length; i += 6) {
                        double dx = poses[i]-ex, dy = poses[i+1]-ey, dz = poses[i+2]-ez;
                        double distance = Math.sqrt(dx*dx + dy*dy + dz*dz), projected = focal * poses[i+3];
                        if (projected < minimum * distance) continue;
                        int band = group + shape;
                        if (projected < 7 * distance) {
                            rocks[band + 2 * BasinTalus.SHAPES].add(poses, i, 6);
                        } else {
                            if (projected > 45 * (distance - 8)) rocks[band].add(poses, i, 6);
                            if (projected < 98 * (distance + 8)) rocks[band + BasinTalus.SHAPES].add(poses, i, 6);
                        }
                    }
                }
            }
            for (var batch : rocks) batch.upload();
        }

        void collectGround(boolean reflected, boolean recapture) {
            if (!recapture && Math.abs(ex - grassX) + Math.abs(ey - grassY) + Math.abs(ez - grassZ) < 8
                    && fx * grassFx + fy * grassFy + fz * grassFz > .999 && Math.abs(focal - grassFocal) < .01 * focal
                    && aspect == grassAspect) return;
            grassX = ex; grassY = ey; grassZ = ez;
            grassFx = fx; grassFy = fy; grassFz = fz; grassFocal = focal; grassAspect = aspect;
            collectTalus(reflected);
            if (meadows == null) return;
            for (var batch : grass) batch.values.clear();
            // The reflected image is filtered again by the moving water. A stand smaller
            // than two reflected texels has already lost its leaf silhouette.
            double visibleRange = reflected ? 3.0 : 6.5;
            float grassRadius = (float) Math.clamp(.045 * focal, 18., Math.max(18, liveCanopyRadius));
            int visibleStands = 0;
            var index = meadows.visibility;
            int ends = shoreline && basin.enabled ? index.select(frustum, ex, ey, ez, 1.12 * visibleRange * focal) : 0;
            for (int span = 0; span < ends; span += 2) for (int j = index.ranges[span]; j < index.ranges[span + 1]; j++) {
                var block = meadows.blocks.get(j);
                var bounds = block.bounds;
                var lo = bounds.min(); var hi = bounds.max();
                double dx = (hi.x() + lo.x()) * .5 - ex, dz = (hi.z() + lo.z()) * .5 - ez;
                double dy = (hi.y() + lo.y()) * .5 - ey;
                double radius = block.radius;
                double squared = dx * dx + dy * dy + dz * dz, limit = 1.12 * visibleRange * focal + radius;
                if (squared > limit * limit || !frustum.isVisible(bounds, null)
                        || index.hidden(basin, bounds, j, reflected)) continue;
                double range = Math.sqrt(squared);
                int near = grassLevel(Math.max(0., range - radius), focal * 1.12, visibleRange);
                if (near == GrassBlades.LEVELS) continue;
                int far = grassLevel(range + radius, focal * .88, visibleRange);
                int group = Backdrop.distant(bounds, canopyX, canopyZ, grassRadius)
                        ? GrassBlades.LEVELS : 0;
                var poses = meadows.poses(block);
                visibleStands += block.count;
                if (near == far) {
                    if (near < GrassBlades.LEVELS) grass[group + near].add(poses, 0, poses.length);
                    continue;
                }
                int firstPose = 0, previousLevel = GrassBlades.LEVELS;
                // Most mixed blocks straddle just one LOD boundary. The block's distance
                // bounds already exclude the others, even at the extremes of plant size.
                double boundary = far == near + 1
                        ? focal * (near < GRASS_LOD_END.length ? GRASS_LOD_END[near] : visibleRange) : 0;
                for (int i = 0; i < poses.length; i += 6) {
                    double x = poses[i] - ex, y = poses[i + 1] - ey, z = poses[i + 2] - ez;
                    double offset = .88 + .038 * poses[i + 4];
                    double distanceSquared = x * x + y * y + z * z;
                    int level;
                    if (boundary > 0) {
                        double reach = boundary * offset;
                        level = distanceSquared < reach * reach ? near : far;
                    } else {
                        level = grassLevel(Math.sqrt(distanceSquared), focal * offset, visibleRange);
                    }
                    if (level != previousLevel) {
                        if (previousLevel < GrassBlades.LEVELS) grass[group + previousLevel].add(poses, firstPose, i - firstPose);
                        firstPose = i;
                        previousLevel = level;
                    }
                }
                if (previousLevel < GrassBlades.LEVELS) grass[group + previousLevel].add(poses, firstPose, poses.length - firstPose);
            }
            meadows.finishView(reflected, visibleStands);
            for (var batch : grass) batch.upload();
        }

        private double distance(Cell c) {
            var lo = c.bounds.min();
            var hi = c.bounds.max();
            double x = (lo.x() + hi.x()) * .5 - ex, z = (lo.z() + hi.z()) * .5 - ez;
            return x * x + z * z;
        }

        void orderCanopy() {
            // Nearby camera positions can reuse the same front-to-back draw order.
            if (Math.abs(ex - orderX) < 24 && Math.abs(ez - orderZ) < 24) return;
            orderX = ex;
            orderZ = ez;
            if (orderedCanopy.isEmpty()) {
                orderedCanopy.addAll(canopyBlocks);
                orderedCanopy.sort((a, b) -> Double.compare(distance(a), distance(b)));
                return;
            }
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

        void selectNearbyCells(float treeRange, float coverRange) {
            float travel = Math.max(Math.abs(ex - cellX), Math.abs(ez - cellZ));
            if (travel + treeRange <= treeReach && travel + coverRange <= coverReach) return;
            cellX = ex;
            cellZ = ez;
            treeReach = treeRange + 64;
            coverReach = coverRange + 64;
            nearbyCells.clear();
            for (Cell cell : cells) {
                float reach = cell.cover == Cover.FIR ? treeReach : coverReach;
                var lo = cell.bounds.min();
                var hi = cell.bounds.max();
                if (ex + reach >= lo.x() && ex - reach <= hi.x() && ez + reach >= lo.z() && ez - reach <= hi.z())
                    nearbyCells.add(cell);
            }
        }

        void add(int type, float[] records, int off) {
            if (type < first.length && staticInstance(type)) {
                // Both stone LODs must follow the terrain as the boat moves. Ownership
                // can change only on a capture, even if culling rebuilds the batch first.
                float dx = records[off] - (liveCanopyRadius > 0 ? canopyX : ex);
                float dz = records[off + 2] - (liveCanopyRadius > 0 ? canopyZ : ez);
                float radius = liveCanopyRadius > 0 ? liveCanopyRadius : 14;
                if (firTypeId(type))
                    radius = Math.max(radius, 4 * records[off + 3] + Math.max(14, focal * .0105f));
                if (dx * dx + dz * dz > radius * radius) type += first.length;
            }
            put(type, records, off);
        }

        void put(int type, float[] records, int off) {
            if (visible[type] == null) visible[type] = new InstanceBatch(type % first.length);
            visible[type].add(records, off, 6);
            int prototype = type % first.length;
            if (firTypeId(prototype) || prototype == Cover.SNAG.ordinal() || prototype == DISTANT_SNAG) {
                float scale = records[off + 3], dx = records[off] - ex, dz = records[off + 2] - ez;
                float centerY = records[off + 1] + 8 * scale;
                float dy = (this == views[1] ? -centerY : centerY) - ey;
                // Include the crown, wind and the 2.5 m of travel allowed between batch rebuilds.
                float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) - 12 * scale - 3;
                nearestBark[type] = Math.min(nearestBark[type], distance);
                nearestTrunk = Math.min(nearestTrunk, distance);
            }
        }

        void addProp(Cell cell, int off, double distanceSquared, boolean reflected) {
            int type = cell.cover.ordinal();
            double projectedScale = cell.transforms[off + 3] * (double) focal;
            if (projectedScale * projectedScale <= .48 * .48 * distanceSquared) return;
            int index = off / 6, bit = reflected ? 2 : 1;
            boolean previous = (cell.propLevels[index] & bit) != 0;
            boolean low = props[type].distant(distanceSquared, projectedScale, previous);
            if (low) cell.propLevels[index] |= (byte) bit;
            else cell.propLevels[index] &= (byte) ~bit;
            add(low ? distantProp(type) : type, cell.transforms, off);
        }

        void addCover(int type, float[] records, int off, double distance, boolean streamed) {
            int group = streamed ? 2 * first.length : 0;
            double projected = records[off + 3] * (double) focal;
            if (projected < .45 * distance) return;
            if (type >= STONES) {
                if (projected < 7 * distance) {
                    add(group + FAR_STONES + type - STONES, records, off);
                    return;
                }
                if ((distance - 1.8) * 45 < projected) add(group + CLOSE_STONES + type - STONES, records, off);
                if ((distance + 1.8) * 98 > projected) add(group + type, records, off);
            } else if (type == BasinFloor.BRUSH || type == BasinFloor.SEDGE || type == BasinFloor.MEADOW) {
                boolean meadow = type == BasinFloor.MEADOW;
                if ((distance - 1.8) * (meadow ? 35 : 11) < projected) {
                    add(group + type, records, off);
                    // Include the wind envelope and camera travel until this list is rebuilt.
                    if (this == views[0] && distance < 8 + GroundCoverSite.reach(type, records[off + 3]))
                        (meadow ? nearbyMeadow : type == BasinFloor.SEDGE ? nearbySedges : nearbyFerns).add(records, off, 6);
                }
                if (projected > .48 * distance && (distance + 1.8) * (meadow ? 68 : 26) > projected)
                    add(group + distantCover(type), records, off);
            } else if (projected > .48 * distance) add(group + type, records, off);
        }

        void dispose() {
            liveCards.dispose();
            outerCards.dispose();
            for (var batch : grass) batch.dispose();
            for (var batch : rocks) batch.dispose();
            for (var batch : visible) if (batch != null) batch.dispose();
        }
    }

    private static int grassLevel(double distance, double focal, double visibleRange) {
        if (distance < focal * GRASS_LOD_END[0]) return 0;
        if (distance < focal * GRASS_LOD_END[1]) return 1;
        if (distance < focal * GRASS_LOD_END[2]) return 2;
        if (distance < focal * GRASS_LOD_END[3]) return 3;
        return distance < focal * visibleRange ? 4 : GrassBlades.LEVELS;
    }

    public void prepareTalus(byte[] catalog) {
        terrain.talus = new BasinTalus(catalog);
    }

    /** The regional mask protects terrain LODs during loading. Island roots also need the local obstacles. */
    public void prepareMeadows(byte[] catalog) {
        meadows = terrain.grassStands(catalog);
        if (device != null) meadows.plantIslands();
    }

    public void drawGrass(RenderPass pass, boolean reflected, int layer) {
        var grass = views[reflected ? 1 : 0].grass;
        for (int i = 0; i < grass.length; i++) {
            boolean captured = i >= GrassBlades.LEVELS;
            if (layer == 0 || captured == (layer > 0)) grass[i].draw(pass);
        }
    }

    private static boolean staticInstance(int type) {
        return type != BasinFloor.BRUSH && type != BasinFloor.SEDGE && type != BasinFloor.MEADOW
                && type != DISTANT_SEDGE && type != DISTANT_BRUSH && type != DISTANT_MEADOW;
    }

    public void drawLeafEdges(RenderPass pass) {
        nearbySedges.draw(pass);
        nearbyFerns.draw(pass);
        nearbyMeadow.draw(pass);
    }

    private static int distantCover(int type) {
        if (type == BasinFloor.MEADOW) return DISTANT_MEADOW;
        return type == BasinFloor.BRUSH ? DISTANT_BRUSH : DISTANT_SEDGE;
    }

    private static int distantProp(int type) {
        if (type == Cover.COBBLES.ordinal()) return DISTANT_COBBLES;
        if (type == Cover.SNAG.ordinal()) return DISTANT_SNAG;
        return -1;
    }

    private void drawPrototype(RenderPass pass, int type, Buffer placements, int instances) {
        var prop = props[type];
        if (prop == null) prototypes[type].draw(pass, placements, instances);
        else prop.draw(pass, placements, instances, type == DISTANT_COBBLES || type == DISTANT_SNAG);
    }

    private static int floorCapacity(int type) {
        if (type == BasinFloor.MEADOW || type == DISTANT_MEADOW) return BasinFloor.GRASS_CAPACITY;
        if (type == BasinFloor.SEDGE || type == BasinFloor.BRUSH || type == DISTANT_SEDGE || type == DISTANT_BRUSH
                || (type >= STONES && type < FAR_FIR) || (type >= CLOSE_STONES && type < DISTANT_SEDGE)
                || (type >= FAR_STONES && type < FIELD_GRASS))
            return BasinFloor.SCATTER_CAPACITY;
        return 0;
    }

    public void drawVisible(RenderPass pass, boolean reflected, int layer, boolean local) {
        var batch = views[reflected ? 1 : 0];
        for (int i = 0; i < batch.rocks.length; i++) {
            boolean captured = local || i >= batch.rocks.length / 2;
            if (layer == 0 || captured == (layer > 0)) batch.rocks[i].draw(pass);
        }
        for (int i = 0; i < batch.visible.length; i++) {
            if (batch.visible[i] == null || batch.visible[i].count == 0) continue;
            int type = i % first.length;
            boolean captured = i < 2 * first.length && staticInstance(type) && (local && !firTypeId(type) || i >= first.length);
            if (layer == 0 || captured == (layer > 0))
                drawPrototype(pass, type, batch.visible[i].instances, batch.visible[i].count);
        }
    }

    public boolean hasTrunkWithin(boolean reflected, float range) {
        return views[reflected ? 1 : 0].nearestTrunk <= range;
    }

    public void drawReliefTrunks(RenderPass pass, boolean reflected, float range) {
        var batch = views[reflected ? 1 : 0];
        for (int i = 0; i < batch.visible.length; i++) {
            int type = i % first.length;
            if (batch.visible[i] != null && batch.visible[i].count > 0 && batch.nearestBark[i] <= range)
                drawPrototype(pass, type, batch.visible[i].instances, batch.visible[i].count);
        }
    }

    private boolean trees = true, shoreline = true;

    public void selectLayers(boolean trees, boolean shoreline, boolean mountains) {
        if (this.trees == trees && this.shoreline == shoreline && basin.enabled == mountains) return;
        this.trees = trees;
        this.shoreline = shoreline;
        basin.enabled = mountains;
        castersDirty = true;
        for (Batches view : views) {
            view.aspect = -1;
            view.grassAspect = -1;
        }
    }

    private boolean visibleCover(Cover cover) {
        return cover == Cover.FIR || cover == Cover.SNAG ? trees : shoreline;
    }

    private void updateFrustum(Camera camera, boolean reflected) {
        if (!reflected) {
            frustum.update(camera);
            return;
        }
        // Reflect the eye and its axes once. Left and right exchange places in the
        // symmetric frustum, whose six half-spaces still enclose the same boxes.
        var eye = camera.position();
        var dir = camera.direction();
        var up = camera.up();
        mirroredCamera.projection(camera.projection()).nearFar(camera.near(), camera.far())
                .clipDepthRange(camera.clipDepthRange()).viewport(camera.viewportWidth(), camera.viewportHeight())
                .fieldOfView(camera.fieldOfView()).zoom(camera.zoom()).position(eye.x(), -eye.y(), eye.z())
                .direction(dir.x(), -dir.y(), dir.z()).up(up.x(), -up.y(), up.z()).update();
        frustum.update(mirroredCamera);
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
        boolean newFloor = view.floorRevision != floorRevision && (++view.floorFrames >= 6 || floor.settled());
        if (!newFloor && !moveCanopy && travel < 2f && facing > .9986f && zoom < .008f && view.aspect == aspect) {
            view.deferred = false;
            return false;
        }
        // Batches cover nine extra degrees. On a small move the previous reflected batch
        // still covers the frustum for one frame; only its instance list is reused.
        if (!newFloor && !moveCanopy && reflected && mainViewRebuilt && !view.deferred && travel < 2.5f && facing > .9982f
                && zoom < .012f && view.aspect == aspect) {
            view.deferred = true;
            return false;
        }
        view.deferred = false;
        view.floorRevision = floorRevision;
        view.floorFrames = 0;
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
        if (!reflected) {
            nearbySedges.values.clear();
            nearbyFerns.values.clear();
            nearbyMeadow.values.clear();
        }
        for (var batch : view.visible) if (batch != null) batch.values.clear();
        float fov = camera.fieldOfView();
        camera.fieldOfView(Math.min(163, fov + 9)).update();
        updateFrustum(camera, reflected);
        camera.fieldOfView(fov).update();
        view.collectGround(reflected, moveCanopy);
        Arrays.fill(view.nearestBark, Float.POSITIVE_INFINITY);
        view.nearestTrunk = Float.POSITIVE_INFINITY;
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
        if (floorVisible) {
            collectFloor(view, reflected, Math.hypot(tanX, tanY));
        }
        double treeRange = Math.max(view.liveCanopyRadius + 16, 30 * focal * 1.012 / 110 + 3);
        view.selectNearbyCells((float) treeRange, 3 * focal);
        for (Cell cell : view.nearbyCells) {
            if (!visibleCover(cell.cover)) continue;
            var lo = cell.bounds.min();
            var hi = cell.bounds.max();
            double range = cell.cover == Cover.FIR ? treeRange : 3 * focal;
            if (ex + range < lo.x()
                    || ex - range > hi.x()
                    || ez + range < lo.z()
                    || ez - range > hi.z()) continue;
            if (!frustum.isVisible(cell.bounds, null)) continue;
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
                if (cell.propLevels != null) {
                    double y = reflected ? -records[i + 1] - ey : dy;
                    view.addProp(cell, i, dx * dx + y * y + dz * dz, reflected);
                    continue;
                }
                if (fir) dy += 8 * scale;
                double distance = Math.max(.05, Math.sqrt(dx * dx + dy * dy + dz * dz));
                if (type == Cover.FIR.ordinal()) {
                    // The shader gives fully resolved trees zero impostor coverage. Keep
                    // the same travel and projection guard as the detailed mesh during a blend.
                    if (splitFir && firBatch == type && 16 * scale * focal < 245 * 1.012 * (distance + 2.5)) {
                        view.liveCards.add(records, i, 6);
                    }
                    if (16 * scale * focal * 1.012 > 110 * (distance - 2.5)) {
                        int detailType = firType((int) ((records[i + 4] + 1.5f) * .25f));
                        if (splitFir) view.put(detailType + firBatch - type, records, i);
                        else if (16 * scale * focal < 245 * 1.012 * (distance + 2.5))
                            view.put(detailType + first.length, records, i);
                        else view.add(detailType, records, i);
                    }
                } else view.addCover(type, records, i, distance, false);
            }
        }
        if (trees && view.liveCanopyRadius > 0) {
            // In a block that straddles the capture boundary, gather the distant
            // stands once. Entirely distant blocks keep their immutable GPU buffer.
            for (Cell block : view.orderedCanopy) {
                if (Backdrop.distant(block.bounds, view.canopyX, view.canopyZ, view.liveCanopyRadius)
                        || !frustum.isVisible(block.bounds, null)) continue;
                for (Cell stand : block.stands) {
                    if (Backdrop.distant(stand.bounds, view.canopyX, view.canopyZ, view.liveCanopyRadius)
                            && frustum.isVisible(stand.bounds, null)) {
                        view.outerCards.add(stand.transforms, 0, stand.transforms.length);
                    }
                }
            }
        }
        view.liveCards.upload();
        view.outerCards.upload();
        if (!reflected) {
            nearbySedges.upload();
            nearbyFerns.upload();
            nearbyMeadow.upload();
        }
        for (var batch : view.visible) if (batch != null) batch.upload();
        return true;
    }

    /** Returns true when a changed floor window is ready for the local shadow surveys. */
    public boolean updateFloor(LakeTerrain lake, Camera camera) {
        var eye = camera.position();
        boolean wasVisible = floorVisible;
        floorVisible = shoreline && lake.nearbyFloor(eye.x(), eye.y(), eye.z());
        boolean wasSettled = floor.settled();
        boolean changed = floorVisible && floor.stream(lake, eye.x(), eye.z(), System.nanoTime() + 850_000L);
        if (changed || wasVisible != floorVisible) {
            castersDirty = true;
            floorRevision++;
        }
        return wasVisible != floorVisible || floorVisible && floor.settled() && (!wasSettled || changed);
    }

    private void drawFloorSurvey(RenderPass pass) {
        if (!floorVisible) return;
        for (int type = 0; type < COVERS.length; type++) {
            if (floorCapacity(type) == 0) continue;
            if (castersDirty) {
                casterData.clear();
                for (BasinFloor.Tile tile : floor.tiles) {
                    for (int j = 0; j < tile.count; j++) {
                        if (tile.kind[j] != type || !basin.enabled && !tile.island[j]) continue;
                        for (int k = 0; k < 6; k++) casterData.putFloat(tile.instances[j * 6 + k]);
                    }
                }
                casterData.flip();
                casterCount[type] = casterData.remaining() / 24;
                if (casterCount[type] > 0) {
                    if (floorCasters[type] == null) floorCasters[type] = device.createBuffer(
                            BufferDescriptor.vertex("Forest floor shadow instances", floorCapacity(type) * 24));
                    device.writeBuffer(floorCasters[type], casterData);
                }
            }
            if (casterCount[type] > 0) {
                int mesh = type < STONES ? distantCover(type) : type;
                prototypes[mesh].draw(pass, floorCasters[type], casterCount[type]);
            }
        }
        castersDirty = false;
    }

    private void collectFloor(Batches view, boolean reflected, double frustumSlope) {
        for (BasinFloor.Tile tile : floor.tiles) {
            float[] records = tile.instances;
            for (int i = 0; i < tile.count; i++) {
                if (!basin.enabled && !tile.island[i]) continue;
                int off = i * 6;
                double x = records[off] - view.ex, y = records[off + 1], z = records[off + 2] - view.ez;
                double dy = y - view.ey;
                double range2 = x * x + dy * dy + z * z;
                // Include camera travel between rebuilds, beyond the end of each shader fade.
                double reach = tile.kind[i] == BasinFloor.MEADOW ? 65 : 46;
                if (range2 > reach * reach) continue;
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
        updateFrustum(camera, reflected);
        var v = views[reflected ? 1 : 0];
        for (int form = 0; form < firNeedles.length; form++) {
            int fir = firType(form), outer = fir + first.length;
            if (layer <= 0 && v.visible[fir] != null && v.visible[fir].count > 0) firNeedles[form].draw(pass, v.visible[fir].instances, v.visible[fir].count);
            if (layer >= 0 && v.visible[outer] != null && v.visible[outer].count > 0) firNeedles[form].draw(pass, v.visible[outer].instances, v.visible[outer].count);
        }
        if (layer < 0) {
            v.liveCards.draw(pass);
            return;
        }
        if (layer > 0) v.outerCards.draw(pass);
        var crown = prototypes[FAR_FIR];
        pass.setVertexBuffer(crown.vertices());
        pass.setIndexBuffer(crown.indices());
        for (Cell block : v.orderedCanopy) {
            if (layer > 0 && v.liveCanopyRadius > 0
                    && !Backdrop.distant(block.bounds, v.canopyX, v.canopyZ, v.liveCanopyRadius)) continue;
            if (frustum.isVisible(block.bounds, null) && !basin.hidden(block.bounds, reflected)) {
                pass.setVertexBuffer(1, block.instances);
                pass.drawIndexed(crown.count(), block.count, 0, 0, 0);
            }
        }
    }

    public void drawSurvey(RenderPass pass, boolean bed, boolean overhead, float range, float x, float z) {
        if (!bed && range < 64) drawFloorSurvey(pass);
        if (range > 2000) {
            if (trees) for (Cell c : canopyBlocks) prototypes[FAR_FIR].draw(pass, c.instances, c.count);
            return;
        }
        if (!bed && shoreline && basin.enabled && terrain.talus != null)
            (range < 64 ? nearTalus : basinTalus).draw(pass, range, x, z);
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
            if (type == Cover.FIR.ordinal()) {
                int start = 0;
                for (int form = 0; form < c.crownEnds.length; form++) {
                    int amount = c.crownEnds[form] - start;
                    if (amount > 0) {
                        var instances = c.crownInstances(device, form, start, amount);
                        drawPrototype(pass, firType(form), instances, amount);
                        firNeedles[form].draw(pass, instances, amount);
                    }
                    start = c.crownEnds[form];
                }
            } else drawPrototype(pass, type, c.instances(device), c.count);
        }
    }

    private final class TalusSurvey {
        final InstanceBatch[] shapes = new InstanceBatch[BasinTalus.SHAPES];
        float lastX = Float.POSITIVE_INFINITY, lastZ;

        TalusSurvey(int prototype) {
            for (int i = 0; i < shapes.length; i++) shapes[i] = new InstanceBatch(prototype + i);
        }

        void draw(RenderPass pass, float range, float x, float z) {
            if (Math.abs(x - lastX) > 8 || Math.abs(z - lastZ) > 8) {
                lastX = x; lastZ = z;
                // Local sunlight and overhead maps share these six batches. A separate
                // set holds the basin shadow so neither pass overwrites the other's poses.
                double reach = Math.max(64, range) + 9;
                for (var shape : shapes) shape.values.clear();
                int span = BasinTalus.METRES;
                for (int bz = (int) Math.floor((z - reach) / span); bz <= Math.floor((z + reach) / span); bz++) {
                    for (int bx = (int) Math.floor((x - reach) / span); bx <= Math.floor((x + reach) / span); bx++) {
                        var block = terrain.talus.at(bx, bz);
                        if (block == null) continue;
                        for (int shape = 0; shape < shapes.length; shape++) {
                            var poses = block.poses[shape];
                            if (poses == null) continue;
                            for (int i = 0; i < poses.length; i += 6) {
                                double edge = reach + BasinTalus.RADIUS * poses[i+3];
                                if (Math.abs(poses[i] - x) <= edge && Math.abs(poses[i+2] - z) <= edge)
                                    shapes[shape].add(poses, i, 6);
                            }
                        }
                    }
                }
                for (var shape : shapes) shape.upload();
            }
            for (var shape : shapes) shape.draw(pass);
        }

        void dispose() {
            for (var shape : shapes) shape.dispose();
        }

    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        nearbySedges.dispose();
        nearbyFerns.dispose();
        nearbyMeadow.dispose();
        for (Buffer b : floorCasters) if (b != null) b.dispose();
        for (Cell cell : cells) {
            if (cell.instances != null) cell.instances.dispose();
            if (cell.crownInstances != null)
                for (Buffer buffer : cell.crownInstances) if (buffer != null) buffer.dispose();
        }
        cells.clear();
        nearTalus.dispose();
        basinTalus.dispose();
        for (Cell c : canopyBlocks) c.instances.dispose();
        canopyBlocks.clear();
        for (Batches b : views) b.dispose();
        for (var mesh : firNeedles) if (mesh != null) mesh.dispose();
        for (var p : prototypes) if (p != null) p.dispose();
        for (var cover : COVERS) {
            var prop = props[cover.ordinal()];
            if (prop != null) prop.dispose();
        }
        disposed = true;
    }

}
