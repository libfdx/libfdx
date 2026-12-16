package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.render.Backdrop;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.graphics.g3d.lod.InstanceLodView;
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
import java.util.function.Consumer;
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

    record Placement(SceneryMesh.Point root, float scale, float rotationX, float rotationY, int form) {}

    private static final class Cell {
        final Cover cover;
        final int count;
        final BoundingBox bounds;
        final float[] transforms;
        // Dense IDs for logs and cobbles persist across all camera selections.
        int firstProp = -1;
        private Buffer instances;
        private Cell[] stands;
        private float maxTreeHeight;
        private int[] crownEnds;

        Cell(Cover cover, Buffer instances, int count, BoundingBox bounds, float[] transforms) {
            this.cover = cover;
            this.instances = instances;
            this.count = count;
            this.bounds = bounds;
            this.transforms = transforms;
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
            MIDDLE_BRUSH = DISTANT_BRUSH + 1,
            DISTANT_MEADOW = MIDDLE_BRUSH + 1,
            DISTANT_COBBLES = DISTANT_MEADOW + 1,
            DISTANT_SNAG = DISTANT_COBBLES + 1,
            OTHER_FIRS = DISTANT_SNAG + 1,
            FAR_STONES = OTHER_FIRS + FirCrown.FORMS.length - 1,
            FIELD_GRASS = FAR_STONES + BasinTalus.SHAPES,
            BUNCHGRASS = FIELD_GRASS + GrassBlades.LEVELS, PANICLE = BUNCHGRASS + 1;

    private static int firType(int form) {
        return form == 0 ? Cover.FIR.ordinal() : OTHER_FIRS + form - 1;
    }

    private static boolean firTypeId(int type) {
        return type == Cover.FIR.ordinal() || type >= OTHER_FIRS && type < FAR_STONES;
    }

    private final SceneryMesh.Indexed[] prototypes = new SceneryMesh.Indexed[PANICLE + 1];
    private final SceneryMesh.DistanceModel[] props = new SceneryMesh.DistanceModel[prototypes.length];
    private final SceneryMesh.Packed[] models = new SceneryMesh.Packed[prototypes.length + firNeedles.length];
    private StandCanopy preparedCanopy;
    private int nextModel, nextBlock;
    private final Batches[] views = {new Batches(), new Batches()};
    private final InstanceBatch nearbySedges = new InstanceBatch(Cover.SEDGE.ordinal());
    private final InstanceBatch nearbyFerns = new InstanceBatch(Cover.BRUSH.ordinal());
    private final InstanceBatch nearbyMeadow = new InstanceBatch(Cover.MEADOW.ordinal());
    private final BasinFloor floor = new BasinFloor(this::checkFloorSurvey);
    private final FloorSurveys floorSurveys = new FloorSurveys();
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
    private FirLayout layout;

    ForestStands(LakeTerrain terrain, FirLayout layout) {
        this.terrain = terrain;
        this.layout = layout;
    }

    public ForestStands(LakeTerrain terrain) {
        this(terrain, null);
    }

    public ForestStands() {
        this(new LakeTerrain());
    }

    void matureTrunk(SceneryMesh.Point root, double height) {
        matureTrunks.add(new Placement(root, (float) height, 1, 0, 0));
        terrain.trunk(root, height);
    }

    public Texture uploadCanopy(GraphicsDevice device) {
        var texture = (preparedCanopy != null ? preparedCanopy : inletCanopy()).upload(device);
        preparedCanopy = null;
        return texture;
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
        visitFirSites(t -> visitor.accept(t.root, 16. * t.scale));
    }

    void visitFirSites(Consumer<Placement> visitor) {
        for (var plot : planting.entrySet()) {
            if (plot.getKey().cover == Cover.FIR) {
                for (var tree : plot.getValue()) visitor.accept(tree);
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

    // Seat a fallen trunk on its root collar and broken tip. The surveyed fork extends
    // below the collar and sinks into the sand. Pack the same slope used by the renderer.
    void windfall(double x, double z, float size, double angle) {
        double cs = Math.cos(angle), sn = Math.sin(angle);
        double dx = cs * size * 1.74, dz = sn * size * 1.74;
        double root = terrain.plantingHeight(x - dx, z - dz);
        double tip = terrain.plantingHeight(x + dx, z + dz);
        double slope = (tip - root) / (3.48 * size);
        if (Math.abs(slope) > .5) return;
        groundPlane[0] = Math.rint(cs * slope * 512) / 512;
        groundPlane[1] = Math.rint(sn * slope * 512) / 512;
        var base = SceneryMesh.p(x, .5 * (root + tip) - .052 * size, z);
        placeSolid(Cover.SNAG, base, size, angle, groundPlane);
    }

    void placeStone(int shape, SceneryMesh.Point root, double scale, double yaw) {
        place(COVERS[STONES + shape], root, scale, yaw);
    }

    double stoneRadius(int shape) {
        return terrain.propRadius(COVERS[STONES + shape]);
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
        int form = 0;
        if (cover == Cover.FIR) {
            double soil = terrain.grassPlane(root.x(), root.z(), groundPlane);
            if (soil > -1000 && (float) soil != root.y()) root = SceneryMesh.p(root.x(), soil, root.z());
            int choice = layout == null ? -1 : layout.lookup(root);
            if (choice >= FirLayout.MOVED) {
                root = layout.root(choice);
                choice = layout.choice(choice);
            }
            if (choice < 0) form = FirCrown.at(root).ordinal();
            else {
                form = choice & 3;
                if ((choice & 4) != 0) cs = -cs;
                if ((choice & 8) != 0) sn = -sn;
            }
            double stand = FirCrown.stand(root);
            double width = FirCrown.spread(stand, cs);
            terrain.trunk(root, 16 * scale * width);
            if (root.y() < 16 && cs > .85 && sn > 0) {
                terrain.perches.branch(FirCrown.leader(root, scale, cs, sn, stand, width),
                        cs, sn, VegetationWind.bend(16, 16, 0) * scale);
            }
        }
        add(cover, new Placement(root, size, cs, sn, form));
    }

    private void placeSolid(Cover cover, SceneryMesh.Point root, float size, double yaw, double[] plane) {
        // Negative yaw marks shoreline props whose horizontal footprint also serves collision queries.
        float rotation = (float) (yaw - 2 * Math.PI * Math.floor(yaw / (2 * Math.PI)) - 8);
        add(cover, new Placement(root, size, rotation, LakeTerrain.packedGrade(plane), 0));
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
        stones.windfall(mesh);
        mesh.surveyObstacle(terrain, Cover.SNAG, begin);
    }

    public void prepare(
            GraphicsDevice device,
            SceneryMesh mesh,
            CedarModels library,
            ShoreStones stones,
            LakeTerrain lake) {
        pack(mesh, library, stones, lake);
        while (!uploadNext(device)) {
            // Build all prototypes for a synchronous caller.
        }
    }

    void pack(SceneryMesh mesh, CedarModels library, ShoreStones stones, LakeTerrain lake) {
        preparedCanopy = inletCanopy();
        for (int i = 0; i < prototypes.length; i++) {
            mesh.budget.checkpoint();
            if (i == DISTANT_COBBLES || i == DISTANT_SNAG) continue;
            int first = mesh.count();
            int level = 0;
            if (i == PANICLE) {
                library.append(mesh, "panicle");
            } else if (i == BUNCHGRASS) {
                library.append(mesh, "bunchgrass");
            } else if (i >= FIELD_GRASS) {
                level = i - FIELD_GRASS;
                library.append(mesh, "grass", level);
            } else if (i >= FAR_STONES) {
                level = 2;
                stones.distantPrototype(mesh, i - FAR_STONES);
            } else if (i == DISTANT_MEADOW || i == BasinFloor.MEADOW) {
                level = i == DISTANT_MEADOW ? 1 : 0;
                library.append(mesh, "meadow", level);
            } else if (i == DISTANT_SEDGE || i == MIDDLE_BRUSH || i == DISTANT_BRUSH) {
                level = i == DISTANT_BRUSH ? 2 : 1;
                library.append(mesh, i == DISTANT_SEDGE ? "sedge" : "brush", level);
            } else if (i == FAR_FIR) {
                level = 1;
                // The vertex shader fits this shared five-vertex outline to the instance's crown.
                FirCrown.SLENDER.billboard(mesh);
            } else if (firTypeId(i)) {
                int form = i == Cover.FIR.ordinal() ? 0 : i - OTHER_FIRS + 1;
                FirCrown.FORMS[form].appendTo(mesh, library);
                firBounds[form] = mesh.firBounds(first);
                mesh.rigTree(first, SceneryMesh.p(0, 0, 0), 16);
                mesh.tagInstancedFir(first);
                models[prototypes.length + form] = mesh.pack(mesh.partitionNeedles(first), null, 0);
            } else {
                if (i >= CLOSE_STONES || i >= STONES && i < FAR_FIR) {
                    boolean close = i >= CLOSE_STONES;
                    int shape = i - (close ? CLOSE_STONES : STONES);
                    stones.prototype(mesh, shape, close);
                    mesh.compactModel(first);
                    models[i] = mesh.pack(first, null, close ? 0 : 1);
                    continue;
                }
                Cover cover = COVERS[i];
                switch (cover) {
                    case BOULDER -> {}
                    case COBBLES -> cobbles(mesh, stones);
                    case BRUSH -> nearbyFerns.firstIndex = library.brush(mesh);
                    case SEDGE -> library.append(mesh, "sedge");
                    case SNAG -> stones.windfall(mesh);
                    default -> throw new IllegalStateException();
                }
            }
            if (i == BasinFloor.SEDGE || i == BasinFloor.BRUSH || i == BasinFloor.MEADOW) mesh.tagCover(first);
            int low = distantProp(i);
            models[i] = low >= 0 ? mesh.packModel(first, low == DISTANT_COBBLES ? .16f : .14f)
                    : mesh.pack(first, null, level);
        }
        matureTrunks.clear();
        int propCount = 0;
        int[] largestGroup = new int[prototypes.length];
        for (var entry : planting.entrySet()) {
            mesh.budget.checkpoint();
            Cover cover = entry.getKey().cover;
            var trees = entry.getValue();
            boolean understory = cover == Cover.SEDGE || cover == Cover.BRUSH;
            if (understory) trees.removeIf(t -> !GroundCoverSite.suitable(lake, cover.ordinal(), t.root.x(), t.root.z(), t.scale));
            if (trees.isEmpty()) continue;
            int[] crownEnds = cover == Cover.FIR ? new int[FirCrown.FORMS.length] : null;
            if (crownEnds != null) trees.sort(Comparator.comparingInt(Placement::form));
            int offset = 0;
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            float[] records = new float[6 * trees.size()];
            for (Placement t : trees) {

                var p = t.root;
                records[offset++] = p.x();
                records[offset++] = p.y();
                records[offset++] = p.z();
                records[offset++] = t.scale;
                int form = t.form;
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
                y0 = Math.min(y0, base - (cover == Cover.FIR ? .75f : understory ? 2.25f : .5f + slopeReach) * t.scale);
                y1 = Math.max(y1, base + (cover == Cover.FIR ? 16.5f : understory ? 4.5f : 2.5f + slopeReach) * t.scale);
            }
            BoundingBox bounds = BoundingBox.of(Vector3.of(x0, y0, z0), Vector3.of(x1, y1, z1));
            var cell = new Cell(cover, null, trees.size(), bounds, records);
            if (distantProp(cover.ordinal()) >= 0) {
                cell.firstProp = propCount;
                propCount += cell.count;
                largestGroup[cover.ordinal()] = Math.max(largestGroup[cover.ordinal()], cell.count);
            }
            if (crownEnds != null) {
                for (int form = 1; form < crownEnds.length; form++) crownEnds[form] += crownEnds[form - 1];
                cell.crownEnds = crownEnds;
            }
            cells.add(cell);
        }
        for (Batches view : views) {
            view.propLods = new InstanceLodView(propCount, prototypes.length);
            for (int type = 0; type < largestGroup.length; type++) {
                if (largestGroup[type] == 0) continue;
                view.propLods.reserve(type, 0, largestGroup[type]);
                view.propLods.reserve(type, 1, largestGroup[type]);
            }
        }
        groupCanopy(mesh.budget);
        planting.clear();
        layout = null;
        if (meadows != null) meadows.plantIslands(mesh.budget);
        floor.plantTussocks(lake, mesh.budget);
    }

    /** Publishes one prototype or block. Never group thousands of placements in the frame loop. */
    public boolean uploadNext(GraphicsDevice device) {
        this.device = device;
        while (nextModel < models.length) {
            int i = nextModel++;
            var model = models[i];
            if (model == null) continue;
            if (i >= prototypes.length) firNeedles[i - prototypes.length] = model.upload(device);
            else if (distantProp(i) >= 0) props[i] = props[distantProp(i)] = model.uploadModel(device, 1);
            else prototypes[i] = model.upload(device);
            models[i] = null;
            return false;
        }
        if (nextBlock < canopyBlocks.size()) {
            var block = canopyBlocks.get(nextBlock++);
            var bytes = ByteBuffer.allocateDirect(block.count * 24).order(ByteOrder.nativeOrder());
            var floats = bytes.asFloatBuffer();
            for (Cell cell : block.stands) floats.put(cell.transforms);
            block.instances = upload(device, bytes.position(bytes.capacity()));
        }
        return nextBlock == canopyBlocks.size();
    }

    private void groupCanopy(OpeningBudget budget) {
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
            budget.checkpoint();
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
            var block = new Cell(Cover.FIR, null, total,
                    BoundingBox.of(Vector3.of(x0, y0, z0), Vector3.of(x1, y1, z1)), null);
            block.stands = group.toArray(new Cell[0]);
            for (Cell stand : block.stands) {
                for (int i = 3; i < stand.transforms.length; i += 6)
                    block.maxTreeHeight = Math.max(block.maxTreeHeight, 16 * stand.transforms[i]);
            }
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
                        BufferDescriptor.vertex("Shoreline transforms", data.remaining()));
        try {
            device.writeBuffer(buffer, data);
            return buffer;
        } catch (RuntimeException | Error failure) {
            buffer.dispose();
            throw failure;
        }
    }

    // Move the last six-float transform to the front section of this buffer.
    // The color pass uses the entire batch. The relief pass draws only the prefix.
    static void includeTrunk(FloatBuffer values, int index) {
        int first = index * 6, last = values.position() - 6;
        if (first == last) return;
        for (int i = 0; i < 6; i++) {
            float prior = values.get(first + i);
            values.put(first + i, values.get(last + i));
            values.put(last + i, prior);
        }
    }

    public static float barkRange(float focal) {
        return focal * (.048f / .65f);
    }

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

    // Each view owns its buffers so uploading the mirror list cannot overwrite a
    // submitted main-view list. Rebuild only when the padded visibility list changes.
    private final class Batches {
        float ex = Float.NaN, ey, ez, fx, fy, fz, focal, aspect, branchScale;
        private double tanX, tanY, padX, padY, rx, ry, rz, ux, uy, uz;

        float orderX = Float.NaN, orderZ;
        boolean deferred, submerged;
        int floorRevision, floorFrames;
        int mappedSedges, mappedFerns, mappedMeadow;
        float canopyX, canopyZ, liveCanopyRadius;
        final InstanceBatch[] visible = new InstanceBatch[3 * prototypes.length];
        final int[] reliefCount = new int[visible.length];
        InstanceLodView propLods;
        float nearestTrunk;
        final ArrayList<Cell> orderedCanopy = new ArrayList<>();
        final ArrayList<Cell> nearbyCells = new ArrayList<>();
        float cellX = Float.NaN, cellZ, treeReach, coverReach;
        final InstanceBatch liveCards = new InstanceBatch(FAR_FIR), outerCards = new InstanceBatch(FAR_FIR);
        final InstanceBatch tussocks = new InstanceBatch(BUNCHGRASS);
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

        void setPlacementPlanes(Camera camera, float paddedFov) {
            tanY = Math.tan(Math.toRadians(paddedFov) * .5);
            tanX = tanY * aspect;
            padX = Math.hypot(1, tanX);
            padY = Math.hypot(1, tanY);
            var up = camera.up();
            rx = fy * up.z() - fz * up.y();
            ry = fz * up.x() - fx * up.z();
            rz = fx * up.y() - fy * up.x();
            double invRight = 1 / Math.sqrt(rx * rx + ry * ry + rz * rz);
            rx *= invRight;
            ry *= invRight;
            rz *= invRight;
            ux = ry * fz - rz * fy;
            uy = rz * fx - rx * fz;
            uz = rx * fy - ry * fx;
        }

        boolean outside(double x, double y, double z, double radius) {
            double depth = x * fx + y * fy + z * fz;
            return depth < -radius || Math.abs(x * rx + y * ry + z * rz) > depth * tanX + radius * padX
                    || Math.abs(x * ux + y * uy + z * uz) > depth * tanY + radius * padY;
        }

        // The broad sphere also has to enclose a tilted impostor. Test just the
        // expensive upright branch mesh against its own measured cylinder.
        boolean outsideFir(double x, double y, double z, double scale, SceneryMesh.FirBounds bounds) {
            double depth = x * fx + y * fy + z * fz;
            double side = x * rx + y * ry + z * rz;
            double rise = x * ux + y * uy + z * uz;
            double horizontal = (Math.abs(side) - depth * tanX) / padX;
            double vertical = (Math.abs(rise) - depth * tanY) / padY;
            if (horizontal <= 0 && vertical <= 0) return false;
            return (horizontal > 0 && beyondFir(horizontal, ((side >= 0 ? ry : -ry) - fy * tanX) / padX, scale, bounds))
                    || (vertical > 0 && beyondFir(vertical, ((rise >= 0 ? uy : -uy) - fy * tanY) / padY, scale, bounds));
        }

        void collectTalus(boolean reflected) {
            if (terrain.talus == null) return;
            for (var batch : rocks) batch.values.clear();
            double minimum = reflected ? 1.12 : .75;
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
                        double squared = dx*dx + dy*dy + dz*dz, projected = focal * poses[i+3];
                        double area = projected * projected;
                        if (area < minimum * minimum * squared) continue;
                        int band = group + shape;
                        if (area < 49 * squared) {
                            rocks[band + 2 * BasinTalus.SHAPES].add(poses, i, 6);
                        } else {
                            double distance = Math.sqrt(squared);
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
            // The last fans fade to their soil plane in grassVertex. Leave headroom
            // for movement and zoom while these instance lists are reused.
            double visibleRange = reflected ? 1.65 : 2.15;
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
                // Close 96 m plots can wrap around the viewer. Test their expensive
                // tufts individually and keep contiguous copies for distant fans.
                boolean testTufts = near < 3;
                if (!testTufts && (near == far || near == GrassBlades.LEVELS - 1)) {
                    grass[group + near].add(poses, 0, poses.length);
                    continue;
                }
                // Six metres for a bent tuft, eight for travel and extra angular
                // room while both the view and the grass list are being reused.
                double margin = 6 + 8 + .06 * (range + radius);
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
                    if (testTufts && outside(x, reflected ? -poses[i + 1] - ey : y, z, margin)) {
                        level = GrassBlades.LEVELS;
                    } else if (near == far) {
                        level = near;
                    } else if (boundary > 0) {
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
            if (type < prototypes.length && staticInstance(type)) {
                // Both stone LODs must follow the terrain as the boat moves. Ownership
                // can change only on a capture, even if culling rebuilds the batch first.
                float dx = records[off] - (liveCanopyRadius > 0 ? canopyX : ex);
                float dz = records[off + 2] - (liveCanopyRadius > 0 ? canopyZ : ez);
                float radius = liveCanopyRadius > 0 ? liveCanopyRadius : 14;
                if (firTypeId(type))
                    radius = Math.max(radius, 4 * records[off + 3] + Math.max(14, focal * .0105f));
                if (dx * dx + dz * dz > radius * radius) type += prototypes.length;
            }
            put(type, records, off);
        }

        void put(int type, float[] records, int off) {
            if (visible[type] == null) visible[type] = new InstanceBatch(type % prototypes.length);
            visible[type].add(records, off, 6);
            int prototype = type % prototypes.length;
            if (firTypeId(prototype) || prototype == Cover.SNAG.ordinal() || prototype == DISTANT_SNAG) {
                float scale = records[off + 3], dx = records[off] - ex, dz = records[off + 2] - ez;
                float centerY = records[off + 1] + 8 * scale;
                float dy = (this == views[1] ? -centerY : centerY) - ey;
                // Include the crown, wind and the 2.5 m of travel allowed between batch rebuilds.
                float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) - 12 * scale - 3;
                // Guard the .8% zoom tolerance and the short reflected-view deferral.
                if (distance <= barkRange(focal) * 1.013f)
                    includeTrunk(visible[type].values, reliefCount[type]++);
                nearestTrunk = Math.min(nearestTrunk, distance);
            }
        }

        void selectProp(Cell cell, int off, double distanceSquared) {
            int type = cell.cover.ordinal();
            double projectedScale = cell.transforms[off + 3] * (double) focal;
            if (projectedScale * projectedScale <= .48 * .48 * distanceSquared) return;
            propLods.addByError(cell.firstProp + off / 6, type, SceneryMesh.DistanceModel.DETAIL,
                    distanceSquared, props[type].errorAtUnitDistance(projectedScale));
        }

        void appendProps(Cell cell, int type) {
            for (int level = 0; level < 2; level++) {
                int count = propLods.count(type, level);
                int[] ids = propLods.ids(type, level);
                int prototype = level == 0 ? type : distantProp(type);
                for (int i = 0; i < count; i++) add(prototype, cell.transforms, 6 * (ids[i] - cell.firstProp));
            }
        }

        void addCover(int type, float[] records, int off, double distance, boolean streamed) {
            int group = streamed ? 2 * prototypes.length : 0;
            double projected = records[off + 3] * (double) focal;
            if (projected < .45 * distance) return;
            if (type >= STONES) {
                if (projected < 7 * distance) {
                    add(group + FAR_STONES + type - STONES, records, off);
                    return;
                }
                if ((distance - 2.5) * 26 < projected) add(group + CLOSE_STONES + type - STONES, records, off);
                if ((distance + 2.5) * 57 > projected) add(group + type, records, off);
            } else if (type == BasinFloor.BRUSH || type == BasinFloor.SEDGE || type == BasinFloor.MEADOW) {
                // Cover the full 2.5 m of travel between reflected batch rebuilds.
                // Keep both meshes while either contributes to the shader blend.
                boolean meadow = type == BasinFloor.MEADOW, brush = type == BasinFloor.BRUSH;
                double near = distance - 2.5, far = distance + 2.5;
                if (brush && near * 11 < projected && far * 86 > projected)
                    add(group + MIDDLE_BRUSH, records, off);
                if (near * (meadow ? 35 : brush ? 45 : 11) < projected) {
                    add(group + type, records, off);
                    // Include the wind envelope and camera travel until this list is rebuilt.
                    if (this == views[0] && distance < 8 + GroundCoverSite.reach(type, records[off + 3]))
                        (meadow ? nearbyMeadow : type == BasinFloor.SEDGE ? nearbySedges : nearbyFerns).add(records, off, 6);
                }
                if (projected > .48 * distance && far * (meadow ? 68 : 26) > projected)
                    add(group + distantCover(type), records, off);
            } else if (projected > .48 * distance) add(group + type, records, off);
        }

        void dispose() {
            liveCards.dispose();
            outerCards.dispose();
            tussocks.dispose();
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

    public void drawGrass(RenderPass pass, boolean reflected, int layer, boolean wire) {
        var view = views[reflected ? 1 : 0];
        if (layer <= 0) {
            view.tussocks.draw(pass);
            // The main view blends stalk edges in drawLeafEdges after the opaque pass.
            if (reflected || wire) drawFlowers(pass, view);
        }
        var grass = view.grass;
        for (int i = 0; i < grass.length; i++) {
            boolean captured = i >= GrassBlades.LEVELS;
            if (layer == 0 || captured == (layer > 0)) grass[i].draw(pass);
        }
    }

    private static boolean staticInstance(int type) {
        return type != BasinFloor.BRUSH && type != BasinFloor.SEDGE && type != BasinFloor.MEADOW
                && type != DISTANT_SEDGE && type != DISTANT_BRUSH && type != MIDDLE_BRUSH && type != DISTANT_MEADOW;
    }

    private void drawFlowers(RenderPass pass, Batches view) {
        var stems = view.tussocks;
        if (stems.count > 0) prototypes[PANICLE].draw(pass, stems.instances, stems.count);
    }

    public void drawLeafEdges(RenderPass pass) {
        drawFlowers(pass, views[0]);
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
        if (type == BasinFloor.SEDGE || type == BasinFloor.BRUSH || type == DISTANT_SEDGE || type == MIDDLE_BRUSH || type == DISTANT_BRUSH
                || (type >= STONES && type < FAR_FIR) || (type >= CLOSE_STONES && type < DISTANT_SEDGE)
                || (type >= FAR_STONES && type < FIELD_GRASS))
            return BasinFloor.SCATTER_CAPACITY;
        return 0;
    }

    public void drawSolids(RenderPass pass, boolean reflected, int layer, boolean local) {
        var batch = views[reflected ? 1 : 0];
        for (int i = 0; i < batch.rocks.length; i++) {
            boolean captured = local || i >= batch.rocks.length / 2;
            if (layer == 0 || captured == (layer > 0)) batch.rocks[i].draw(pass);
        }
        for (int i = 0; i < batch.visible.length; i++) {
            if (batch.visible[i] == null || batch.visible[i].count == 0) continue;
            int type = i % prototypes.length;
            if (firTypeId(type) || !staticInstance(type)) continue;
            boolean captured = i < 2 * prototypes.length && (local || i >= prototypes.length);
            if (layer == 0 || captured == (layer > 0))
                drawPrototype(pass, type, batch.visible[i].instances, batch.visible[i].count);
        }
    }

    public void drawUnderstory(RenderPass pass, boolean reflected, int layer) {
        if (layer > 0) return;
        var visible = views[reflected ? 1 : 0].visible;
        for (int i = 0; i < visible.length; i++) {
            if (visible[i] == null || visible[i].count == 0) continue;
            int type = i % prototypes.length;
            if (!staticInstance(type)) drawPrototype(pass, type, visible[i].instances, visible[i].count);
        }
    }

    /** Solid bark uses the same split and transforms as the two-sided needle sprays. */
    public void drawTrunks(RenderPass pass, boolean reflected, int layer) {
        var view = views[reflected ? 1 : 0];
        for (int i = 0; i < view.visible.length; i++) {
            int type = i % prototypes.length;
            if (!firTypeId(type) || view.visible[i] == null || view.visible[i].count == 0) continue;
            boolean captured = i >= prototypes.length && i < 2 * prototypes.length;
            if (layer == 0 || captured == (layer > 0))
                drawPrototype(pass, type, view.visible[i].instances, view.visible[i].count);
        }
    }

    public boolean hasTrunkWithin(boolean reflected, float range) {
        return views[reflected ? 1 : 0].nearestTrunk <= range;
    }

    public void drawReliefTrunks(RenderPass pass, boolean reflected, float range) {
        var batch = views[reflected ? 1 : 0];
        if (batch.nearestTrunk > range) return;
        for (int i = 0; i < batch.visible.length; i++) {
            if (batch.reliefCount[i] > 0)
                drawPrototype(pass, i % prototypes.length, batch.visible[i].instances, batch.reliefCount[i]);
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

    public boolean prepareView(GraphicsDevice device, Camera camera, boolean reflected, float focal, float branchScale,
            boolean mainViewRebuilt, float liveRadius, Backdrop backdrop, boolean submerged) {
        var view = views[reflected ? 1 : 0];
        // A centimetre of travel can cross the interface. Discard the old selection even
        // when the camera would normally be inside the reuse margin of the previous batch.
        if (view.submerged != submerged) {
            view.submerged = submerged;
            view.aspect = view.grassAspect = -1;
        }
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
        float zoom = branchScale == view.branchScale ? Math.abs(focal - view.focal) / focal : 1;
        float treeFocal = focal * branchScale;
        boolean newFloor = view.floorRevision != floorRevision && (++view.floorFrames >= 6 || floor.settled());
        if (!moveCanopy && travel < 2f && facing > .9986f && zoom < .008f && view.aspect == aspect) {
            if (newFloor) refreshFloor(view, reflected);
            view.deferred = false;
            return false;
        }
        // Batches cover nine extra degrees. On a small move the previous reflected batch
        // still covers the frustum for one frame; only its instance list is reused.
        if (!moveCanopy && reflected && mainViewRebuilt && !view.deferred && travel < 2.5f && facing > .9982f
                && zoom < .012f && view.aspect == aspect) {
            if (newFloor) refreshFloor(view, true);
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
        view.branchScale = branchScale;
        view.aspect = aspect;
        if (trees && !submerged) view.orderCanopy();
        view.liveCards.values.clear();
        view.outerCards.values.clear();
        if (!reflected) {
            nearbySedges.values.clear();
            nearbyFerns.values.clear();
            nearbyMeadow.values.clear();
        }
        int placed = 2 * prototypes.length;
        for (int i = 0; i < placed; i++) if (view.visible[i] != null) view.visible[i].values.clear();
        float fov = camera.fieldOfView();
        float paddedFov = Math.min(163, fov + 9);
        view.setPlacementPlanes(camera, paddedFov);
        camera.fieldOfView(paddedFov).update();
        updateFrustum(camera, reflected);
        camera.fieldOfView(fov).update();
        if (submerged) view.collectTalus(false);
        else view.collectGround(reflected, moveCanopy);
        Arrays.fill(view.reliefCount, 0);
        view.nearestTrunk = Float.POSITIVE_INFINITY;
        double ex = camera.position().x(), ey = camera.position().y(), ez = camera.position().z();
        // A 64 m stand may straddle the near plane. Cull individual trees and rocks as well,
        // retaining the rebuild travel margin and their complete wind/rotation envelopes.
        double overhead = FirCrown.overheadGain(reflected, branchScale);
        double treeRange = Math.max(view.liveCanopyRadius + 16, FirCrown.meshRange(30, treeFocal, overhead));
        view.selectNearbyCells(submerged ? 0 : (float) treeRange, submerged ? camera.far() : 3 * focal);
        for (Cell cell : view.nearbyCells) {
            if (!visibleCover(cell.cover)) continue;
            if (submerged && (!solid(cell.cover) || cell.bounds.min().y() > LakeWaves.SURFACE_BOUND)) continue;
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
                    ? type + prototypes.length : type;
            float[] records = cell.transforms;
            if (cell.firstProp >= 0) view.propLods.begin();
            for (int i = 0; i < records.length; i += 6) {
                double dx = records[i] - ex,
                        dy = records[i + 1] - ey,
                        dz = records[i + 2] - ez,
                        scale = records[i + 3];
                boolean fir = type == Cover.FIR.ordinal();
                double centre = records[i + 1] + (fir ? 8 : 1) * scale;
                double vy = (reflected ? -centre : centre) - ey;
                double radius = (fir ? 11 : 5) * scale + 2.6;
                if (view.outside(dx, vy, dz, radius)) continue;
                if (cell.firstProp >= 0) {
                    double y = reflected ? -records[i + 1] - ey : dy;
                    view.selectProp(cell, i, dx * dx + y * y + dz * dz);
                    continue;
                }
                if (fir) dy = vy;
                double distance = Math.max(.05, Math.sqrt(dx * dx + dy * dy + dz * dz));
                if (type == Cover.FIR.ordinal()) {
                    double size = 16 * scale * treeFocal;
                    boolean card = FirCrown.needsCard(size, distance);
                    if (splitFir && firBatch == type && card) view.liveCards.add(records, i, 6);
                    if (FirCrown.needsMesh(size, distance, -dy, overhead)) {
                        int form = (int) ((records[i + 4] + 1.5f) * .25f);
                        var bounds = firBounds[form];
                        double center = records[i + 1] + bounds.center() * scale;
                        if (view.outsideFir(dx, (reflected ? -center : center) - ey, dz, scale, bounds)) continue;
                        int detailType = firType(form);
                        if (splitFir) view.put(detailType + firBatch - type, records, i);
                        else if (card) view.put(detailType + prototypes.length, records, i);
                        else view.add(detailType, records, i);
                    }
                } else view.addCover(type, records, i, distance, false);
            }
            if (cell.firstProp >= 0) view.appendProps(cell, type);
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
        for (int i = 0; i < placed; i++) if (view.visible[i] != null) view.visible[i].upload();
        if (!reflected) {
            view.mappedSedges = nearbySedges.values.position();
            view.mappedFerns = nearbyFerns.values.position();
            view.mappedMeadow = nearbyMeadow.values.position();
        }
        refreshFloor(view, reflected);
        return true;
    }

    // A tile can finish on any frame. Append only the streamed instances to the
    // same padded view so a worker deadline cannot change a distant fir's LOD.
    private void refreshFloor(Batches view, boolean reflected) {
        view.floorRevision = floorRevision;
        view.floorFrames = 0;
        int first = 2 * prototypes.length;
        for (int i = first; i < view.visible.length; i++) if (view.visible[i] != null) view.visible[i].values.clear();
        if (!reflected) {
            // The leaf-edge batches share a draw with the fixed plants.
            nearbySedges.values.position(view.mappedSedges);
            nearbyFerns.values.position(view.mappedFerns);
            nearbyMeadow.values.position(view.mappedMeadow);
        }
        view.tussocks.values.clear();
        if (floorVisible) collectFloor(view, reflected);
        view.tussocks.upload();
        for (int i = first; i < view.visible.length; i++) if (view.visible[i] != null) view.visible[i].upload();
        if (!reflected) {
            nearbySedges.upload();
            nearbyFerns.upload();
            nearbyMeadow.upload();
        }
    }

    public enum FloorUpdate {
        NONE, SUN, SKY, BOTH;

        public boolean shadows() {
            return this == SUN || this == BOTH;
        }

        public boolean overhead() {
            return this == SKY || this == BOTH;
        }

    }

    /** Identifies which retained light maps the newly visible ground cover can affect. */
    public FloorUpdate updateFloor(LakeTerrain lake, Camera camera) {
        var eye = camera.position();
        boolean wasVisible = floorVisible;
        floorVisible = shoreline && lake.nearbyFloor(eye.x(), eye.y(), eye.z());
        boolean changed = floorVisible && floor.stream(lake, eye.x(), eye.z(), System.nanoTime() + 850_000L);
        if (changed || wasVisible != floorVisible) {
            castersDirty = true;
            floorRevision++;
        }
        return floorSurveys.publish(wasVisible != floorVisible, floorVisible && floor.settled());
    }

    private void checkFloorSurvey(BasinFloor.Tile tile) {
        floorSurveys.include(tile, basin.enabled, projection);
    }

    // Both the departing and arriving tile can change a light map. Accumulate
    // changes until settlement, independently of deadlines and camera batches.
    static final class FloorSurveys {
        private float sunX, sunZ, skyX, skyZ;
        private boolean sun, sky;

        // A camera move can redraw a map before the tile window settles.
        // Its pending changes have already been consumed at that point.
        void captured(float range, float x, float z) {
            if (range == LOCAL_SHADOW_RANGE) {
                sunX = x;
                sunZ = z;
                sun = false;
            } else if (range == OVERHEAD_RANGE) {
                skyX = x;
                skyZ = z;
                sky = false;
            }
        }

        void include(BasinFloor.Tile tile, boolean mountains, LocalProjection projection) {
            for (int i = 0; i < tile.count && !(sun && sky); i++) {
                if (!mountains && !tile.island[i]) continue;
                int off = 6 * i;
                float x = tile.instances[off], y = tile.instances[off + 1], z = tile.instances[off + 2];
                // Include wind, the fitted ground plane and the mesh silhouette.
                float radius = 4 + 3 * tile.instances[off + 3];
                if (!sky) sky = projection.intersects(x - skyX, y, z - skyZ, radius, radius, true);
                if (!sun) sun = projection.intersects(x - sunX, y, z - sunZ, radius, radius, false);
            }
        }

        FloorUpdate publish(boolean visibilityChanged, boolean settled) {
            if (!visibilityChanged && !settled) return FloorUpdate.NONE;
            var change = visibilityChanged || sun && sky ? FloorUpdate.BOTH
                    : sun ? FloorUpdate.SUN : sky ? FloorUpdate.SKY : FloorUpdate.NONE;
            sun = sky = false;
            return change;
        }

    }

    private float shadowX = Float.NaN, shadowZ;
    private boolean includeBasin;
    private final InstanceBatch tussockShadows = new InstanceBatch(DISTANT_MEADOW);

    // The opaque tips are too fine for shadow texels. Fit the low meadow
    // silhouette to the same ground plane in the local sun map only.
    private void drawTussockShadows(RenderPass pass, float cx, float cz) {
        if (cx != shadowX || cz != shadowZ || includeBasin != basin.enabled) {
            shadowX = cx;
            shadowZ = cz;
            includeBasin = basin.enabled;
            tussockShadows.values.clear();
            for (int t = 0; t < terrain.tussocks.size(); t++) {
                var tile = terrain.tussocks.get(t);
                if (!basin.enabled && !tile.island() || !tile.near(cx, cz, 39)) continue;
                float[] roots = tile.roots();
                for (int i = 0; i < roots.length; i += 6) {
                    float x = roots[i] - cx, z = roots[i + 2] - cz;
                    if (x * x + z * z > 39 * 39) continue;
                    tussockShadows.add(roots, i, 6);
                    var dst = tussockShadows.values;
                    dst.put(dst.position() - 3, roots[i + 3] * .296f);
                    // Convert the negative yaw to the fitted meadow range.
                    dst.put(dst.position() - 2, roots[i + 4] + (float) (16 + 2 * Math.PI));
                }
            }
            tussockShadows.upload();
        }
        tussockShadows.draw(pass);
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

    private void collectTussocks(Batches view, boolean reflected) {
        for (int t = 0; t < terrain.tussocks.size(); t++) {
            var tile = terrain.tussocks.get(t);
            if (!basin.enabled && !tile.island() || !tile.near(view.ex, view.ez, 31)) continue;
            float[] blades = tile.roots();
            for (int at = 0; at < blades.length; at += 6) {
                float x = blades[at] - view.ex, y = blades[at + 1], z = blades[at + 2] - view.ez;
                float dy = (reflected ? -y : y) - view.ey;
                // grassSurface fades smaller tufts sooner. Allow 2.5 m for view reuse.
                float range = 16 + 3.54f * blades[at + 3];
                if (x * x + dy * dy + z * z > range * range) continue;
                if (!view.outside(x, dy, z, 4.5)) view.tussocks.add(blades, at, 6);
            }
        }
    }

    private void collectFloor(Batches view, boolean reflected) {
        if (!view.submerged) collectTussocks(view, reflected);
        for (BasinFloor.Tile tile : floor.tiles) {
            float[] records = tile.instances;
            for (int i = 0; i < tile.count; i++) {
                if (!basin.enabled && !tile.island[i]) continue;
                if (view.submerged && tile.kind[i] < STONES) continue;
                int off = i * 6;
                double x = records[off] - view.ex, y = records[off + 1], z = records[off + 2] - view.ez;
                double dy = y - view.ey;
                double range2 = x * x + dy * dy + z * z;
                // Include camera travel between rebuilds, beyond the end of each shader fade.
                double reach = tile.kind[i] == BasinFloor.MEADOW ? 65 : 46;
                if (range2 > reach * reach) continue;
                double vy = (reflected ? -y : y) - view.ey;
                if (view.outside(x, vy, z, 4 + 3 * records[off + 3])) continue;
                view.addCover(tile.kind[i], records, off, Math.max(.05, Math.sqrt(range2)), true);
            }
        }
    }

    // Project the cylinder onto a unit frustum plane. Include the 2.5 m batch
    // reuse margin and the full unscaled wind bend and flutter from vegetationPose.
    static boolean beyondFir(double distance, double normalY, double scale, SceneryMesh.FirBounds bounds) {
        double horizontal = Math.sqrt(Math.max(0, 1 - normalY * normalY));
        double extent = bounds.radius() * horizontal + bounds.halfHeight() * Math.abs(normalY);
        double wind = .8 + .073 * bounds.radius();
        return distance > 2.6 + wind + scale * extent;
    }

    public float liveCanopyRadius(boolean reflected) {
        return views[reflected ? 1 : 0].liveCanopyRadius;
    }

    // The shader measures distance to the crown centre. Even the tallest fir at the
    // closest point of the box must have nonzero coverage to justify submitting it.
    static boolean visibleCardSize(BoundingBox bounds, float x, float y, float z, float maxHeight, float treeFocal) {
        var lo = bounds.min();
        var hi = bounds.max();
        double dx = Math.max(0, Math.max(lo.x() - x, x - hi.x()));
        double dy = Math.max(0, Math.max(lo.y() - y, y - hi.y()));
        double dz = Math.max(0, Math.max(lo.z() - z, z - hi.z()));
        double reach = maxHeight * (double) treeFocal / FirCrown.CARD_FADE_START;
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    /** Opaque, instanced branches only. The depth and shaded draws use the same visible batch. */
    public void drawNeedles(RenderPass pass, boolean reflected, int layer) {
        var v = views[reflected ? 1 : 0];
        for (int form = 0; form < firNeedles.length; form++) {
            int fir = firType(form), outer = fir + prototypes.length;
            if (layer <= 0 && v.visible[fir] != null && v.visible[fir].count > 0) firNeedles[form].draw(pass, v.visible[fir].instances, v.visible[fir].count);
            if (layer >= 0 && v.visible[outer] != null && v.visible[outer].count > 0) firNeedles[form].draw(pass, v.visible[outer].instances, v.visible[outer].count);
        }
    }

    public void drawCards(RenderPass pass, Camera camera, boolean reflected, int layer) {
        updateFrustum(camera, reflected);
        var v = views[reflected ? 1 : 0];
        if (layer < 0) {
            v.liveCards.draw(pass);
            return;
        }
        if (layer > 0) v.outerCards.draw(pass);
        var crown = prototypes[FAR_FIR];
        pass.setVertexBuffer(crown.vertices());
        pass.setIndexBuffer(crown.indices());
        var eye = camera.position();
        float eyeY = reflected ? -eye.y() : eye.y();
        // Keep the focal change allowed while a reflected batch is deferred.
        // Extra branch detail only affects the near blend. Preserve the same horizon.
        float treeFocal = v.focal * Math.min(1, v.branchScale) * 1.013f;
        for (Cell block : v.orderedCanopy) {
            if (!visibleCardSize(block.bounds, eye.x(), eyeY, eye.z(), block.maxTreeHeight, treeFocal)) continue;
            if (layer > 0 && v.liveCanopyRadius > 0
                    && !Backdrop.distant(block.bounds, v.canopyX, v.canopyZ, v.liveCanopyRadius)) continue;
            if (frustum.isVisible(block.bounds, null) && !basin.hidden(block.bounds, reflected)) {
                pass.setVertexBuffer(1, block.instances);
                pass.drawIndexed(crown.count(), block.count, 0, 0, 0);
            }
        }
    }

    // A tree at the far end of the sunward half of the tile can still shade
    // the foreground. Include its projected corners plus the culling margin.
    public static final int LOCAL_SHADOW_RANGE = 108, OVERHEAD_RANGE = 58;
    // Match the overhead projection in shore.wgsl, with an integral shift per eight metres.
    public static final int OVERHEAD_SIZE = 1024;
    private static final float SKY_TEXELS_PER_METRE = 117f / 8;
    private static final float SKY_HALF_WIDTH = .5f * OVERHEAD_SIZE / SKY_TEXELS_PER_METRE;
    private static final int LOCAL_SHADOW_SLOT = 3, SKY_SLOT = 5;
    private final SceneryMesh.FirBounds[] firBounds = new SceneryMesh.FirBounds[FirCrown.FORMS.length];
    private final LocalProjection projection = new LocalProjection();
    private final LocalProjection basinProjection = new LocalProjection(380, 650, 0);

    /** Configure the orthographic volume before selecting any caster for this tile. */
    public LocalProjection sunVolume(boolean wide, float sunX, float sunY, float sunZ, float groundY) {
        var volume = wide ? basinProjection : projection;
        int slot = wide ? 2 : LOCAL_SHADOW_SLOT;
        if (volume.update(sunX, sunY, sunZ, groundY) && surveys[slot] != null)
            surveys[slot].lastX = Float.NaN;
        return volume;
    }

    /** Same light basis and depth range as lightPosition and distantPosition in shore.wgsl. */
    public static final class LocalProjection {
        private final float halfWidth, halfDepth, sunwardOffset;

        LocalProjection() {
            // 33 metres behind the centre and 99 towards the low sun.
            this(23, 66, 33);
        }

        private LocalProjection(float halfWidth, float halfDepth, float sunwardOffset) {
            this.halfWidth = halfWidth;
            this.halfDepth = halfDepth;
            this.sunwardOffset = sunwardOffset;
        }

        private float horizontal, vertical, rightX, rightZ, centerY;

        boolean update(float sunX, float sunY, float sunZ, float groundY) {
            float length = (float) Math.hypot(sunX, sunZ);
            float x = length > .0001f ? sunZ / length : 0;
            float z = length > .0001f ? -sunX / length : 0;
            float height = groundY + (halfWidth == 23 ? 2 : 14);
            if (rightX == x && rightZ == z && vertical == sunY && centerY == height) return false;
            rightX = x;
            rightZ = z;
            horizontal = length;
            vertical = sunY;
            centerY = height;
            return true;
        }

        boolean withinHalfTexel(float error) {
            return error <= halfWidth / 2048;
        }

        // Project a cell's extents onto all three light axes. Retain padding for
        // the snapped shadow origin, wind deformation and the hinged cabin door.
        boolean intersects(BoundingBox bounds, float cx, float cz) {
            if (horizontal <= .0001f) return true;
            var lo = bounds.min();
            var hi = bounds.max();
            float x = (hi.x() + lo.x()) * .5f - cx, z = (hi.z() + lo.z()) * .5f - cz;
            float y = (hi.y() + lo.y()) * .5f - centerY;
            float dx = (hi.x() - lo.x()) * .5f, dz = (hi.z() - lo.z()) * .5f, dy = (hi.y() - lo.y()) * .5f;
            float right = Math.abs(rightX) * dx + Math.abs(rightZ) * dz;
            if (Math.abs(rightX * x + rightZ * z) > halfWidth + right + 2) return false;
            float along = rightX * z - rightZ * x;
            float span = Math.abs(rightX) * dz + Math.abs(rightZ) * dx;
            return Math.abs(horizontal * y - vertical * along) <= halfWidth + horizontal * dy + Math.abs(vertical) * span + 2
                    && Math.abs(horizontal * along + vertical * y - sunwardOffset)
                    <= halfDepth + horizontal * span + Math.abs(vertical) * dy + 2;
        }

        // Project a vertical bounding cylinder onto the light's right, up and depth axes.
        boolean intersects(float x, float y, float z, float radius, float halfHeight, boolean sky) {
            if (sky) return Math.max(Math.abs(x), Math.abs(z)) <= SKY_HALF_WIDTH + radius;
            if (horizontal <= .0001f) return true;
            if (Math.abs(rightX * x + rightZ * z) > halfWidth + .05f + radius) return false;
            float along = rightX * z - rightZ * x;
            float dy = y - centerY;
            return Math.abs(horizontal * dy - vertical * along)
                    <= halfWidth + .05f + horizontal * halfHeight + Math.abs(vertical) * radius
                    && Math.abs(vertical * dy + horizontal * along - sunwardOffset)
                    <= halfDepth + Math.abs(vertical) * halfHeight + horizontal * radius;
        }

    }

    // The fitted meshes share the same base plane. Keep the scan for large
    // silhouettes, a medium mesh below 12 texels of radius and the coarse
    // mesh below four. The camera's continuous LOD blend is independent.
    static int stoneLevel(float texels) {
        return texels < 4 ? 2 : texels < 12 ? 1 : 0;
    }

    public void drawSurvey(RenderPass pass, boolean bed, boolean overhead, float range, float x, float z) {
        boolean wide = range > LOCAL_SHADOW_RANGE;
        if (!bed && !wide) {
            drawFloorSurvey(pass);
            floorSurveys.captured(range, x, z);
        }
        if (floorVisible && !bed && overhead && range == LOCAL_SHADOW_RANGE) drawTussockShadows(pass, x, z);
        if (range > 2000) {
            if (trees) for (Cell c : canopyBlocks) prototypes[FAR_FIR].draw(pass, c.instances, c.count);
            return;
        }
        if (!bed && shoreline && basin.enabled && terrain.talus != null)
            (wide ? basinTalus : nearTalus).draw(pass, range, x, z);
        // Local shadows and the sky projection need distinct, independently reusable lists.
        int slot;
        if (bed) slot = wide ? 0 : 1;
        else if (wide) slot = 2;
        else if (!overhead || range == LOCAL_SHADOW_RANGE) slot = LOCAL_SHADOW_SLOT;
        else slot = range == OVERHEAD_RANGE ? SKY_SLOT : 4;
        if (surveys[slot] == null) surveys[slot] = new Survey();
        surveys[slot].draw(pass, bed, overhead, range, x, z);
    }

    // One reusable set per capture (basin and local beds, basin and local shadows, hall, overhead).
    // Group by prototype so the first shadow doesn't allocate and upload a buffer per stand.
    private final Survey[] surveys = new Survey[6];

    private final class Survey {
        private final InstanceBatch[] batches = new InstanceBatch[prototypes.length];
        private float lastX = Float.NaN, lastZ, lastRange;
        private boolean withTrees, withShore;

        void draw(RenderPass pass, boolean bed, boolean overhead, float range, float x, float z) {
            if (lastX != x || lastZ != z || lastRange != range || withTrees != trees || withShore != shoreline) {
                for (var batch : batches) if (batch != null) batch.values.clear();
                for (Cell c : cells) {
                    if (!visibleCover(c.cover)) continue;
                    if (bed && c.cover != Cover.COBBLES && c.cover.ordinal() < STONES) continue;
                    var lo = c.bounds.min();
                    var hi = c.bounds.max();
                    if (lo.x() > x + range || hi.x() < x - range || lo.z() > z + range || hi.z() < z - range) continue;
                    if (!bed && range == LOCAL_SHADOW_RANGE && !projection.intersects(c.bounds, x, z)) continue;
                    if (!bed && range > LOCAL_SHADOW_RANGE && !basinProjection.intersects(c.bounds, x, z)) continue;
                    int type = c.cover.ordinal();
                    if (type >= STONES) {
                        addStones(type - STONES, c.transforms, c.count, range, x, z, bed);
                    } else if (c.cover == Cover.FIR && overhead) {
                        int start = 0;
                        for (int form = 0; form < c.crownEnds.length; form++) {
                            int end = c.crownEnds[form];
                            if (end > start) addFirs(firType(form), c.transforms, start, end, range, x, z);
                            start = end;
                        }
                    } else {
                        if (!overhead && c.cover == Cover.BRUSH) type = DISTANT_BRUSH;
                        if (!overhead && c.cover == Cover.SEDGE) type = DISTANT_SEDGE;
                        if (c.cover == Cover.FIR) type = FAR_FIR;
                        add(type, c.transforms, 0, c.count);
                    }
                }
                for (var batch : batches) if (batch != null) batch.upload();
                lastX = x;
                lastZ = z;
                lastRange = range;
                withTrees = trees;
                withShore = shoreline;
            }
            for (var batch : batches) {
                if (batch == null || batch.count == 0) continue;
                int type = batch.prototype;
                drawPrototype(pass, type, batch.instances, batch.count);
                if (firTypeId(type)) {
                    int form = type == Cover.FIR.ordinal() ? 0 : type - OTHER_FIRS + 1;
                    firNeedles[form].draw(pass, batch.instances, batch.count);
                }
            }
        }

        private void addStones(int shape, float[] poses, int count, float range, float x, float z, boolean bed) {
            boolean wide = range > LOCAL_SHADOW_RANGE;
            boolean sky = !bed && range == OVERHEAD_RANGE;
            int bedRadius = wide ? LakeWaves.BASIN_BED_RADIUS : LakeWaves.LOCAL_BED_RADIUS;
            float resolution = bed ? LakeWaves.BED_SIZE / (2f * bedRadius) : sky ? SKY_TEXELS_PER_METRE
                    : 2048f / (wide ? 760 : range == LOCAL_SHADOW_RANGE ? 46 : 72);
            for (int i = 0; i < count; i++) {
                int off = 6 * i;
                float dx = poses[off] - x, dz = poses[off + 2] - z, size = poses[off + 3];
                if (bed) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) > bedRadius + 1.3f * size) continue;
                } else if ((wide || sky || range == LOCAL_SHADOW_RANGE) && !(wide ? basinProjection : projection)
                        .intersects(dx, poses[off + 1], dz, 4 * size, 6 * size, sky)) continue;
                // The largest horizontal radius of the six unit scans is 1.27.
                int level = stoneLevel(size * 1.3f * resolution);
                int base = level == 2 ? FAR_STONES : level == 1 ? STONES : CLOSE_STONES;
                add(base + shape, poses, i, 1);
            }
        }

        private void addFirs(int type, float[] poses, int start, int end, float range, float x, float z) {
            // Freight shadows and the lake bed use independent projections.
            if (range != LOCAL_SHADOW_RANGE && range != OVERHEAD_RANGE) {
                add(type, poses, start, end - start);
                return;
            }
            var bounds = firBounds[type == Cover.FIR.ordinal() ? 0 : type - OTHER_FIRS + 1];
            for (int i = start; i < end; i++) {
                int off = i * 6;
                float scale = poses[off + 3];
                if (projection.intersects(poses[off] - x, poses[off + 1] + bounds.center() * scale, poses[off + 2] - z,
                        bounds.radius() * scale, bounds.halfHeight() * scale, range == OVERHEAD_RANGE))
                    add(type, poses, i, 1);
            }
        }

        private void add(int type, float[] source, int first, int amount) {
            if (batches[type] == null) batches[type] = new InstanceBatch(type);
            batches[type].add(source, 6 * first, 6 * amount);
        }

        void dispose() {
            for (var batch : batches) if (batch != null) batch.dispose();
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
                double reach = Math.max(LOCAL_SHADOW_RANGE, range) + 9;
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
        tussockShadows.dispose();
        nearbySedges.dispose();
        nearbyFerns.dispose();
        nearbyMeadow.dispose();
        for (Buffer b : floorCasters) if (b != null) b.dispose();
        for (var survey : surveys) if (survey != null) survey.dispose();
        cells.clear();
        nearTalus.dispose();
        basinTalus.dispose();
        for (Cell c : canopyBlocks) if (c.instances != null) c.instances.dispose();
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
