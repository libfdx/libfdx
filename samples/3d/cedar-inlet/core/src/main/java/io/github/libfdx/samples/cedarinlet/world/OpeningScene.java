package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.assets.AssetDescriptor;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.core.FdxFuture;
import io.github.libfdx.samples.cedarinlet.sky.MistHabitat;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;

/**
 * One CPU producer builds the survey, collision data and static pages in dependency order.
 * The renderer can take a published layer while the producer reuses its scratch mesh.
 * The lake, forest and remaining results are handed over only when finished() returns true.
 */
public final class OpeningScene {
    public static final List<String> BUILDING_FILES = List.of("structures/warehouse.glb", Warehouse.FITTING_LIGHT, CedarModels.FILE);
    public static final List<String> TERRAIN_FILES = List.of("terrain/shore-stones.glb", "terrain/driftwood.glb",
            "terrain/elevation.bin", "terrain/basin-ridges.bin", ShoreChart.FILE, FirLayout.FILE,
            "terrain/basin-cover.bin", "terrain/basin-talus.bin", "terrain/meadow-grass.bin");

    public enum Layer { DOCK, FITTINGS, BUILDINGS, MOUNTAINS, NEEDLES, TRUNKS, SEDGES, COVER, GROUND }

    private enum Stage { BUILDINGS, TERRAIN, RUNNING, DONE }

    private final HashMap<String, FdxFuture<byte[]>> requests = new HashMap<>();
    private final HashMap<String, byte[]> data = new HashMap<>();
    private final OpeningBudget budget;
    private final OpeningBudget.Scheduler scheduler;
    private final SceneryMesh.IndexSink inspection;
    private final LakeTerrain lake;
    private final SceneryCells[] layers = new SceneryCells[Layer.values().length];
    private volatile int published;
    private volatile Stage stage = Stage.BUILDINGS;
    private Throwable failure;

    public CedarModels models;
    public ForestStands forest;
    private ShoreStones stones;
    // Only the scene worker touches this builder. Each packed group consumes
    // all its vertices, leaving its storage available to the next group.
    private SceneryMesh assembly;
    public Warehouse freight;
    public PebbleRidge ridge;
    public LakeFootprint footprint;
    public ByteBuffer survey, mist;

    public OpeningScene(AssetManager assets, LakeTerrain lake, SceneryMesh.IndexSink inspection, OpeningBudget.Scheduler scheduler) {
        this.scheduler = scheduler;
        this.budget = new OpeningBudget(scheduler);
        this.lake = lake;
        this.inspection = inspection;
        for (String name : BUILDING_FILES) requests.put(name, assets.loadAsync(AssetDescriptor.of(name, byte[].class)));
        for (String name : TERRAIN_FILES) requests.put(name, assets.loadAsync(AssetDescriptor.of(name, byte[].class)));
    }

    /** Called by the application thread. A slow terrain download need not delay the cabin. */
    public void startWhenReady(AssetExecutor executor) {
        Stage next = stage;
        if (next == Stage.RUNNING || next == Stage.DONE) return;
        var files = next == Stage.BUILDINGS ? BUILDING_FILES : TERRAIN_FILES;
        if (data.isEmpty()) {
            for (String name : files) if (!requests.get(name).isDone()) return;
            for (String name : files) data.put(name, requests.remove(name).get());
        }
        // Claim the stage before scheduling. A fast worker can publish its successor before submit returns.
        stage = Stage.RUNNING;
        Runnable task = () -> prepare(next);
        if (executor != null) {
            if (!executor.submit(task)) stage = next;
        } else if (scheduler != null) scheduler.start(task);
        else new Thread(task).start();
    }

    public SceneryCells layer(Layer layer) {
        return layer.ordinal() < published ? layers[layer.ordinal()] : null;
    }

    public boolean finished() {
        if (stage != Stage.DONE) return false;
        if (failure != null) throw new IllegalStateException("Could not prepare the inlet", failure);
        return true;
    }

    public void cancel() {
        budget.cancel();
    }

    private void prepare(Stage next) {
        try {
            budget.checkpoint();
            if (next == Stage.BUILDINGS) {
                assembly = new SceneryMesh(inspection, budget);
                buildings(assembly);
                stage = Stage.TERRAIN;
                return;
            }
            forest = new ForestStands(lake, new FirLayout(data.remove(FirLayout.FILE)));
            stones = new ShoreStones(data.remove("terrain/shore-stones.glb"), data.remove("terrain/driftwood.glb"), forest);
            terrain(assembly);
            mist = MistHabitat.columns(lake);
            survey = ByteBuffer.allocateDirect(LakeFootprint.SIZE * LakeFootprint.SIZE * 4);
            footprint = new LakeFootprint(lake, survey, budget);
            forest.pack(assembly, models, stones, lake);
        } catch (Throwable error) {
            failure = error;
        }
        assembly = null;
        stage = Stage.DONE;
    }

    private void pack(Layer layer, SceneryMesh mesh, int start, int cell, float spacing, float range) {
        budget.checkpoint();
        if (mesh.count() <= start || (mesh.count() - start) % 3 != 0)
            throw new IllegalStateException("Incomplete Cedar geometry for " + layer + " (" + (mesh.count() - start) + " vertices)");
        var result = layer == Layer.NEEDLES || layer == Layer.TRUNKS
                ? mesh.treeCells(start, mesh.count(), cell) : mesh.cells(start, mesh.count(), cell);
        boolean soil = layer == Layer.MOUNTAINS || layer == Layer.GROUND;
        result.pack(mesh, start, spacing, range, soil ? lake : null);
        if (layer == Layer.MOUNTAINS) result.basin = forest.basin;
        if (layer.ordinal() != published) throw new IllegalStateException("Unexpected opening layer " + layer);
        layers[layer.ordinal()] = result;
        published++;
    }

    private void buildings(SceneryMesh mesh) {
        models = new CedarModels(data.remove(CedarModels.FILE));
        models.append(mesh, "cabin");
        models.append(mesh, "dock");
        Boathouse.perches(lake.perches);
        mesh.survey(lake, 0, true);
        pack(Layer.DOCK, mesh, 0, 9, .21f, 18);
        freight = new Warehouse(data.remove("structures/warehouse.glb"), data.remove(Warehouse.FITTING_LIGHT), mesh);
        mesh.survey(lake, 0, true);
        // Keep nearby shelves independent from the much coarser exterior cells.
        pack(Layer.FITTINGS, mesh, freight.fittingsStart(), 2, .018f, 16);
        pack(Layer.BUILDINGS, mesh, 0, 7, .10f, 80);
    }

    private void terrain(SceneryMesh mesh) {
        var chart = new ShoreChart(data.remove(ShoreChart.FILE));
        mesh.shingle = chart;
        MountainBasin.build(mesh, data.remove("terrain/elevation.bin"), data.remove("terrain/basin-ridges.bin"),
                data.remove("terrain/basin-cover.bin"), forest, stones, lake);
        // Keep the scenic extension out of the navigation survey and the registered habitat bakes.
        mesh.extendBasin(lake, forest);
        forest.prepareTalus(data.remove("terrain/basin-talus.bin"));
        forest.prepareMeadows(data.remove("terrain/meadow-grass.bin"));
        pack(Layer.MOUNTAINS, mesh, 0, 352, 132, 160);
        var shore = new AlpineShore(mesh, stones);
        shore.groundSurface();
        chart.finish();
        mesh.shingle = null;
        mesh.survey(lake, 0, true);
        int firstProps = mesh.count();
        var plants = new SceneryMesh(inspection, budget);
        new AlpineShore(plants, stones).forest(forest);
        pack(Layer.NEEDLES, plants, plants.partitionNeedles(0), 5, .28f, 18);
        pack(Layer.TRUNKS, plants, 0, 5, .32f, 18);
        plantOuterBank(lake, forest, budget);
        shore.plantGround(plants);
        pack(Layer.SEDGES, plants, 0, 4, .12f, 18);
        mesh.survey(lake, firstProps, true);
        NorthShore.fallenBranches(mesh, lake);
        pack(Layer.COVER, mesh, firstProps, 4, .15f, 18);
        shore.shadeGround(0);
        ridge = mesh.pebbleRidge(0);
        pack(Layer.GROUND, mesh, 0, 12, 1.18f, 66);
    }

    static void plantOuterBank(LakeTerrain lake, ForestStands forest, OpeningBudget budget) {
        // Continue vegetation and rocks around the outer rim of the cabin peninsula.
        Random planting = new Random(4713);
        for (int i = 0; i < 11500; i++) {
            if ((i & 127) == 0) budget.checkpoint();
            double x = -129 + planting.nextDouble() * 208,
                    z = -85 + planting.nextDouble() * 170;
            if (z > -42
                    && z < 39
                    && x > AlpineShore.coast(z) - 33
                    && x < AlpineShore.coast(z) + 5) continue;
            if (Landing.reserved(x, z, .8) || AlpineShore.inBuilding(x, z)) continue;
            double y = lake.plantingHeight(x, z);
            // Leave a clear service yard behind the freight hall and around the annex.
            boolean yard = x > Warehouse.X - 34 && z > Warehouse.FRONT - 6 && z < Warehouse.BACK + 8.2;
            if (y > 1.1 && planting.nextDouble() < .033 && !yard)
                forest.plant(p(x, y, z), 10 + 12 * planting.nextDouble(), planting);
            else
                MountainBasin.dressBank(
                        forest, planting, x, y, z, .5 + .5 * Math.sin(.16 * x + .21 * z));
        }
    }

}
