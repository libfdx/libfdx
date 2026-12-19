package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.samples.cedarinlet.boating.BeachSurf;
import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.boating.CanoeWake;
import io.github.libfdx.samples.cedarinlet.boating.ChaseCamera;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.boating.PaddlePose;
import io.github.libfdx.samples.cedarinlet.boating.Paddler;
import io.github.libfdx.samples.cedarinlet.boating.WaterContacts;
import io.github.libfdx.samples.cedarinlet.render.Backdrop;
import io.github.libfdx.samples.cedarinlet.render.LakeSurface;
import io.github.libfdx.samples.cedarinlet.render.ReflectionBudget;
import io.github.libfdx.samples.cedarinlet.render.ShoreShaders;
import io.github.libfdx.samples.cedarinlet.render.SceneBudget;
import io.github.libfdx.samples.cedarinlet.render.ScenePixelCheck;
import io.github.libfdx.samples.cedarinlet.render.ScenePixelMonitor;
import io.github.libfdx.samples.cedarinlet.render.Wireframe;
import io.github.libfdx.samples.cedarinlet.sky.CloudSky;
import io.github.libfdx.samples.cedarinlet.sky.MistHabitat;
import io.github.libfdx.samples.cedarinlet.ui.GraphicsSettings;
import io.github.libfdx.samples.cedarinlet.ui.TouchControls;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import io.github.libfdx.samples.cedarinlet.wildlife.Wildlife;
import io.github.libfdx.samples.cedarinlet.world.AlpineShore;
import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.CabinView;
import io.github.libfdx.samples.cedarinlet.world.ForestStands;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.OpeningBudget;
import io.github.libfdx.samples.cedarinlet.world.OpeningScene;
import io.github.libfdx.samples.cedarinlet.world.PebbleRidge;
import io.github.libfdx.samples.cedarinlet.world.SceneryCells;
import io.github.libfdx.samples.cedarinlet.world.SceneryCheck;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.ShoreWalk;
import io.github.libfdx.samples.cedarinlet.world.VegetationWind;
import io.github.libfdx.samples.cedarinlet.world.Warehouse;

import static io.github.libfdx.samples.cedarinlet.ui.GraphicsSettings.Feature.*;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.assets.AssetDescriptor;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.loaders.BinaryAssetLoader;
import io.github.libfdx.assets.DefaultAssetManager;
import io.github.libfdx.assets.loaders.ImageAssetLoader;
import io.github.libfdx.assets.loaders.ImageData;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxFuture;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.g3d.CaptureHistory3D;
import io.github.libfdx.graphics.g3d.PlanarReflection3D;
import io.github.libfdx.graphics.g3d.ShadowTileCache3D;
import io.github.libfdx.graphics.g3d.environment.WindField;
import io.github.libfdx.graphics.shader.ShaderBundleArchive;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.camera.ExtendViewport;
import io.github.libfdx.graphics.camera.ScreenViewport;
import io.github.libfdx.graphics.camera.Viewport;
import io.github.libfdx.graphics.camera.controller.CameraInputBindings3D;
import io.github.libfdx.graphics.camera.controller.FreeCameraController3D;
import io.github.libfdx.graphics.camera.controller.OrbitCameraController3D;
import io.github.libfdx.graphics.effects.ColorEncoding;
import io.github.libfdx.graphics.effects.EffectQuality;
import io.github.libfdx.graphics.effects.PostProcessor;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g3d.ImageBasedLighting3D;
import io.github.libfdx.graphics.g3d.ImageBasedLightingData;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.graphics.shader.runtime.ShaderPassId;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineException;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineRequest;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationCapabilities;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationOperation;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparedResult;
import io.github.libfdx.input.InputAdapter;
import io.github.libfdx.input.InputRouter;
import io.github.libfdx.input.Key;
import io.github.libfdx.input.KeyEvent;
import io.github.libfdx.input.MouseButton;
import io.github.libfdx.input.PointerEvent;
import io.github.libfdx.input.TouchEvent;
import io.github.libfdx.math.ClipDepthRange;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.ui.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class CedarInletApplication extends ApplicationAdapter {
    private static final float MIRROR_SCALE = .69f;
    private static final int SHADOW_SIZE = 2048;
    // Values match the pass selector in shore.wgsl. Survey passes share the RGBA8 depth pipeline.
    private static final int MAIN = 0,
            REFLECTION = 1,
            SUN_SHADOW = 2,
            OVERHEAD = 3,
            LOCAL_BED = 4,
            BASIN_SHADOW = 5,
            BASIN_BED = 6,
            WORLD_SHADOW = 8,
            STATIC_SHADOW = 9,
            AERIAL_PERSPECTIVE = 10,
            FLASHLIGHT_SHADOW = 11,
            FREIGHT_SHADOW = 12,
            FLOOR_REFLECTION = 13;
    private static final int SMOKE_PIPELINE = 4, WATER_PIPELINE = 5, FOLIAGE_PIPELINE = 6, AIR_PIPELINE = 7, SKY_PIPELINE = 8;
    private static final int IRRADIANCE_PIPELINE = 9;
    private static final int SCENERY_PIPELINE = 10, SEDGE_EDGE_PIPELINE = 11, SEDGE_PIPELINE = 12, GRASS_PIPELINE = 13;
    private static final int WORLD_SURVEY = 14, RELIEF_FIELD = 15, RELIEF_RESOLVE = 16, RIDGE_PIPELINE = 17, RIDGE_MAP = 18;
    private static final int WAREHOUSE_PIPELINE = 19, GLASS_PIPELINE = 20;
    private static final int WIRE_FILL = 21, WIRE_EDGES = 22;
    private static final int FLOOR_PIPELINE = 23, CONTACT_PIPELINE = 24, RELIGHT_PIPELINE = 25, FILTER_PROBES = 26;
    private static final int SWASH_PIPELINE = 27, CLOUD_SKY = 28, CLOUD_VIEW = 29, TRUNK_PIPELINE = 30, TERRAIN_PIPELINE = 31;
    private static final int WORLD_SCENERY = 32, WORLD_TRUNK = 33, WORLD_FOLIAGE = 34, WORLD_SEDGE_EDGE = 35, WORLD_RELIEF = 36;
    private static final int PARALLAX_PIPELINE = 37, WORLD_PARALLAX = 38;
    private static final int BUILDING_DEPTH = 39, WATER_DEPTH = 40, CROWN_DEPTH = 41, NEEDLE_COLOR = 42, BEAM_BOUNCE = 43;
    private static final int BASIN_PIPELINE = 44, CARD_PIPELINE = 45;
    private final ArrayList<Disposable> owned = new ArrayList<>();
    // The cabin and dock occupy a 6:5 composition. Reveal more sky and water on tall displays.
    private final Viewport sceneViewport = new Viewport(new ExtendViewport(6, 5));
    private static final int HUD_MIN_WIDTH = 320, HUD_MIN_HEIGHT = 240;
    private static final ScreenViewport HUD_PIXELS = new ScreenViewport();
    private static final ExtendViewport HUD_COMPACT = new ExtendViewport(HUD_MIN_WIDTH, HUD_MIN_HEIGHT);
    private final Viewport hudViewport = new Viewport(HUD_PIXELS);
    // Active view. Nested offscreen captures swap the reference and leave the source pose intact.
    private Camera camera =
            new Camera().projection(CameraProjection.PERSPECTIVE).nearFar(.18f, 22000);
    private final Camera floorCamera =
            new Camera().projection(CameraProjection.PERSPECTIVE).nearFar(.18f, 80);
    private final RenderPassDescriptor mainPass =
            new RenderPassDescriptor()
                    .label("Cedar Inlet")
                    .colorLoadOp(LoadOp.clear(.66f, .71f, .76f, 1))
                    .colorStoreOp(StoreOp.store());
    private final Texture[] materials = new Texture[8];
    private final RenderPipeline[] pipelines = new RenderPipeline[CARD_PIPELINE + 1];
    private final float[] matrix = new float[16];
    private final long exitAfterFrames;
    private Fdx fdx;
    private OrbitCameraController3D orbit;
    private FreeCameraController3D flight;
    private ShaderParameterLayout sceneLayout, cloudLayout;
    private String shoreSource, cloudSource;
    private ShoreShaders.Locations shoreLocations;
    private final ShaderPreparationOperation[] compiling =
            new ShaderPreparationOperation[pipelines.length];
    private final OptionalPipelines ridge = new OptionalPipelines(RIDGE_PIPELINE, GraphicsSettings.Relief.SILHOUETTE);
    private final OptionalPipelines parallax = new OptionalPipelines(PARALLAX_PIPELINE, GraphicsSettings.Relief.PARALLAX);
    private final OptionalPipelines wire = new OptionalPipelines(WIRE_FILL, null);
    private String shaderNotice, shaderReason, shaderEntries, shaderReport;
    private Supplier<String> shaderReportContext;
    private Consumer<String> checkpoint;
    private Runnable showReport;
    private boolean mobile;
    private boolean checkPixels, checkLatePlants, checkWaterDepth, checkNeedleDepth;
    private final ScenePixelMonitor pixelMonitor = new ScenePixelMonitor();
    private String pixelReport, pixelNotice, treeNotice;
    private final Wireframe wireframe = new Wireframe();
    private boolean wireActive;
    private float wireLabelTime;
    private String fullCount = "", reducedCount = "", lakeCount = "", terrainCount = "";
    private OffscreenTarget ridgeHeights;
    private PebbleRidge pebbleRidge;
    private boolean traceRidge;
    private ShaderParameterBlock parameters;
    private ShaderParameterHandle projection,
            eyeTime,
            passInfo,
            flue,
            illumination,
            sunDirection,
            sunRadiance;
    private final ImageBasedLighting3D[] probes = new ImageBasedLighting3D[2];
    private final Texture[] skies = new Texture[2];
    private final LakeTerrain lake = new LakeTerrain();
    private Canoe canoe = new Canoe();
    private Canoe parkedCanoe;
    private BenchmarkTour benchmark;
    private final BenchmarkOverlay timeline = new BenchmarkOverlay();
    private boolean benchmarkOnLoad, referenceRun, savedBoarded, savedFrozen, savedLamp;
    private boolean savedWinter, savedMorning, savedNight;
    private float snowCover, nightfall;
    private final Vector3 savedView = new Vector3(), savedDirection = new Vector3();
    private String benchmarkLabel, benchmarkHeader;
    private double savedElapsed, savedStrike;
    private float skyCoverage, skyClearing;
    private final LakeWaves.Hull hull = new LakeWaves.Hull();
    private Wildlife wildlife;
    private final ShoreMammals mammals = new ShoreMammals();
    private Texture gaitData, coats, plumage, cloudDensity, mistHabitat, standCanopy;
    private CloudSky clouds;
    private final PaddlePose paddle = new PaddlePose();
    private final WaterContacts contacts = new WaterContacts();
    private ShaderParameterHandle grip, paddleAngles, chest, shaftWrist, capWrist;
    private ShaderParameterHandle shaftElbow, capElbow, bladeTwist;
    private final ShaderParameterHandle[] ripples =
            new ShaderParameterHandle[WaterContacts.RIPPLES];
    private Backdrop mainBank, mirrorBank;
    private TextureMipGenerator materialMips;
    private boolean drawingBank;
    private boolean cacheBank;
    private float bankScale = 1;
    private boolean looking;
    private int lookX, lookY;
    private float lookYaw, lookPitch, chaseRange = 7.1f, bowZoom = 1f;
    private final ChaseCamera chase = new ChaseCamera();
    private float wheelUnits, orbitZoomFactor = 1f;
    private Texture crownAtlas, crownNormals, reliefMap, headwall, shoreDeposits;
    private OffscreenTarget fishView;
    private ShaderParameterHandle hullState, hullRates, debugLight, debugLake, atmosphere, cloudProjection;
    private ShaderParameterHandle captureX, captureY, captureW;
    private int cloudWidth, cloudHeight;
    private int appliedFeatures = -1;
    private GraphicsSettings.Relief activeRelief = GraphicsSettings.Relief.CURRENT;
    private static final int[] OPENING_PASSES = {
        MAIN, SCENERY_PIPELINE, TRUNK_PIPELINE, TERRAIN_PIPELINE, BASIN_PIPELINE, FOLIAGE_PIPELINE, CARD_PIPELINE, WATER_PIPELINE, WATER_DEPTH, CROWN_DEPTH, NEEDLE_COLOR,
        BEAM_BOUNCE, SUN_SHADOW, SMOKE_PIPELINE, AIR_PIPELINE, SKY_PIPELINE, IRRADIANCE_PIPELINE, SEDGE_PIPELINE, SEDGE_EDGE_PIPELINE, GRASS_PIPELINE,
        RELIEF_FIELD, RELIEF_RESOLVE, BUILDING_DEPTH, WAREHOUSE_PIPELINE, GLASS_PIPELINE, FLOOR_PIPELINE, CONTACT_PIPELINE,
        RELIGHT_PIPELINE, FILTER_PROBES, SWASH_PIPELINE, CLOUD_SKY, CLOUD_VIEW, WORLD_SCENERY, WORLD_TRUNK, WORLD_FOLIAGE,
        WORLD_SEDGE_EDGE, WORLD_SURVEY, WORLD_RELIEF, PARALLAX_PIPELINE, WORLD_PARALLAX, RIDGE_PIPELINE, RIDGE_MAP,
        WIRE_FILL, WIRE_EDGES
    };
    private int nextPass;
    private ShaderBundleArchive openingLibrary;
    private ShaderParameterHandle surfaceRelief;
    private float focalPixels;
    private final ReflectionBudget reflectionBudget = new ReflectionBudget();
    private float reflectionScale = 1;
    private final PlanarReflection3D lakePlane = new PlanarReflection3D(0, 1, 0, 0);
    private final CaptureHistory3D mirrorHistory = new CaptureHistory3D();
    private boolean lakeInView;
    private boolean blendShore;
    private boolean completePipelineState;
    private float immersion;
    private float groundClearance;
    private boolean underwater;
    private float lakeMirror;
    private double reflectedAt = Double.NEGATIVE_INFINITY;
    private boolean reflectedMorning;

    private enum View {
        ORBIT,
        CHASE,
        BOW
    }

    private View view = View.ORBIT;
    private UiRoot hud;
    private TextureRegion menuLandscape;
    private GraphicsSettings graphicsSettings;
    private boolean settingsOpen, mainMenu = true, hasPlayed, ready;
    // Schedule related channels together. Limit decoded pixels in flight on small devices.
    private static final String[] OPENING_IMAGES = {
        "structures/cedar.jpg", "terrain/alpine-meadow.jpg", "terrain/alpine-headwall.png",
        "forest/fir-needles.png", "forest/pine-bark.jpg", "terrain/basin.jpg",
        "water/wind-ripples.png", "structures/timber-surface.jpg", "terrain/moss-stones.jpg",
        "terrain/shore-materials.jpg", Warehouse.LIGHT, Warehouse.MORNING, Warehouse.CONTACT,
        Warehouse.VOLUME, Warehouse.TRANSFER, Warehouse.SURFACES, Warehouse.PROBES, Warehouse.FINISH, Warehouse.PRINT,
        Warehouse.GLASS,
        Warehouse.WINDOW_VIEWS, Warehouse.PLASTER, Warehouse.NORMALS, "forest/fir-crowns.png", "forest/fir-crown-normals.png",
        "sky/cloud-density.png", "wildlife/mammal-coats.jpg", "wildlife/bird-plumage.jpg", "wildlife/mammal-gaits.png",
        "terrain/basin-relief.jpg", "terrain/basin-canopy.png", "terrain/shore-deposits.png",
        "terrain/surface-heights.png", "terrain/shore-geology.jpg", Boathouse.PORCH_DEPTH
    };
    private static final OpeningScene.Layer[] LAYERS = OpeningScene.Layer.values();
    private final java.util.HashMap<String, FdxFuture<ImageData>> openingImages = new java.util.HashMap<>();
    private int loadingStep = -1, mapIndex, requestedImages, layerIndex;
    private int rootBucket;
    private int channelRow;
    private int previewStep = -2, previewMap = -1, previewLayer = -1;
    private double nextPreview;
    private int shadersQueued, shadersReady, previewShaders, previewQueued;
    private AssetExecutor assetExecutor;
    private OpeningBudget.Scheduler scheduleScene;
    private DefaultAssetManager imageManager;
    private OpeningScene openingScene;
    private SceneryCells uploading;
    private ByteBuffer expansionScratch;
    private boolean directScenery;
    private ByteBuffer gaitPixels;
    private FdxFuture<byte[]> mammalData, eveningData;
    private SceneryCells groundCover;
    private SceneryCells shoreSedges;
    private SceneryMesh openingMesh;
    private OffscreenTarget openingTarget;
    private Buffer openingSky, openingLand;
    private int openingLandCount;
    private ShaderModule openingShader;
    private RenderPipeline openingPipeline;
    private ShaderParameterBlock openingParameters;
    private ShaderParameterHandle openingProjection, openingEye, openingScans, openingLayers;

    /** Assets requested by the scene after the launch menu is available. */
    public static String[] streamedWebAssets() {
        var files = new ArrayList<>(Arrays.asList(OPENING_IMAGES));
        files.addAll(OpeningScene.BUILDING_FILES);
        files.addAll(OpeningScene.TERRAIN_FILES);
        files.addAll(java.util.List.of("wildlife/shore-mammals.glb", "sky/evening.fdxibl", "sky/morning-sky.jpg",
                "sky/morning.fdxibl", "canoe/paddler.glb", "canoe/paddler.jpg", "canoe/paddler-surface.png"));
        return files.toArray(new String[0]);
    }

    private FdxFuture<byte[]> morningProbe;
    private FdxFuture<ImageData> morningImage;
    private int outputWidth, outputHeight, displayWidth, displayHeight;
    private boolean boarded, touch, uiVisible = true;
    private Consumer<Boolean> uiVisibilityChanged;
    private ShoreWalk walker;
    private boolean walking, inspectionLamp;
    private boolean enclosed;
    private final CabinView cabinView = new CabinView();
    private boolean cabinScissor;
    private ShaderParameterHandle torch, exterior, weather, doorPose, vegetation;
    private boolean winter;
    private ShaderParameterHandle landscapeSun;
    private float previewBearing = Float.NaN, previewAltitude, previewAge;
    private float previewX, previewY, previewZ;
    private boolean previewSun;
    private boolean nearDoor;
    private int lookFinger = -1, fingerX, fingerY;
    private TouchControls touchControls;
    private final UiHoldState sprint = new UiHoldState();
    private final ShadowTileCache3D nearShadow = new ShadowTileCache3D(8);
    private final ShadowTileCache3D farShadow = new ShadowTileCache3D(64);
    private float nearY, farY;
    private final CanopySurvey canopy = new CanopySurvey();
    private final LakeBedSurvey localChart = new LakeBedSurvey(LakeWaves.LOCAL_BED_RADIUS);
    private final LakeBedSurvey basinChart = new LakeBedSurvey(LakeWaves.BASIN_BED_RADIUS);
    private ShaderParameterHandle localMaps, basinBedCenter, previousCanopy, canopyPage;
    private ShaderParameterHandle wakeDomain, swash;
    private OffscreenTarget swashField, swashNext;
    private float swashX, swashZ, swashSpan;
    private double swashTime = Double.NEGATIVE_INFINITY;
    private Texture wakeMap, windRipples;
    private LakeSurface waterMesh;
    private ShaderParameterHandle boatPose, boatMotion, surveyCenters, surveyHeights, crew;
    private enum TimeOfDay { AFTERNOON, MORNING, NIGHT }

    private TimeOfDay selectedTime = TimeOfDay.AFTERNOON;
    private boolean timeSelected;
    private boolean morning, night;
    private OffscreenTarget bed, basinBed, distantShadows, worldShadows;
    private boolean worldReady;
    private SceneryMesh.DistanceModel boatMesh;
    private boolean distantBoat, distantCrew;
    private SceneryCells mountains, shoreGround, buildingsAndDock, woodland, needles;
    private SceneryCells warehouse;
    private SceneryCells fittings;
    private Texture warehouseLight, warehouseMorning, warehouseSurfaces, warehouseNormals, warehouseContact;
    private Texture warehousePrint, warehouseFinish, warehouseProbes, warehousePlaster, warehouseGlass;
    private Texture windowViews, warehouseVolume, sunPaths, porchDepth;
    // Put the two diffuse fields in separate rows of one linear texture.
    // This keeps the warehouse shader within its 15 fragment samplers.
    private static final int SUN_ROWS = Warehouse.HALL_GRID.rows() + Warehouse.CABIN_GRID.rows();
    private static final int BEAM_WIDTH = 32 * 40, BEAM_ROWS = 20 * 6;
    private OffscreenTarget rawProbes, buildingLight;
    private OffscreenTarget freightShadow, floorMirror, contactOutput;
    private boolean freightReady, screenContacts;
    private float floorWeight;
    private RenderPassDescriptor shadowTilePass;
    private RenderPipeline clearShadowTile, seedMovingShadows;
    private int firstTerrain, lightningVertices;
    private OffscreenTarget mirror, shadows, overhead, radiance;
    private OffscreenTarget beamDepth;
    private boolean shadowedBeam, bouncedBeam;
    private float beamX, beamY, beamZ, beamDX, beamDY, beamDZ;
    private final ReliefView mainRelief = new ReliefView(), reflectedRelief = new ReliefView();
    private OffscreenTarget shoreIrradiance;
    private OffscreenTarget aerialPerspective;
    private float airX, airY, airZ;
    private boolean airMorning, airEconomical, updateAirColumns, updateRoomLighting;
    private float airNightfall;
    private double airColumnsAt;
    private double airTime = Double.NEGATIVE_INFINITY;
    private Texture stoneAlbedo, materialDetail, timberDetail, paddlerColor, paddlerSurface;
    private PostProcessor effects;
    private Buffer vertices, identity;
    private ForestStands forest;
    private int firstGlass, firstSmoke, total;
    private SceneryMesh.DistanceModel crewMesh;
    private FdxFuture<byte[]> crewData;
    private FdxFuture<ImageData> crewColorImage, crewSurfaceImage;
    private boolean crewFailed;
    private double lastStrike = -10;
    private long frames;
    private double elapsed;
    private boolean staggerMirror;
    private boolean frozen, suspended;

    // Global and transport shortcuts take precedence over a focused slider or button.
    private final InputAdapter overlayControls = new InputAdapter() {
        @Override
        public boolean keyDown(KeyEvent event) {
            if (event.key() == Key.H) {
                if (!event.repeat()) setUiVisible(!uiVisible);
                return true;
            }
            if (event.key() == Key.P && ready && !settingsOpen
                    && (benchmark == null ? !mainMenu : !benchmark.results())) {
                if (!event.repeat() && !checkPixels) {
                    // Readback stalls the GPU. Keep this sample out of benchmark timings.
                    if (benchmark != null && !benchmark.paused()) benchmark.togglePlayback();
                    setUiVisible(true);
                    checkPixels = true;
                    checkWaterDepth = checkNeedleDepth = false;
                }
                return true;
            }
            if (benchmark == null || benchmark.results()) return false;
            switch (event.key()) {
                case SPACE -> {
                    if (!event.repeat()) benchmark.togglePlayback();
                }
                case LEFT, RIGHT -> {
                    var input = fdx.input();
                    int step = 100;
                    if (input.isKeyPressed(Key.CONTROL_LEFT) || input.isKeyPressed(Key.CONTROL_RIGHT)) step = 1;
                    else if (input.isKeyPressed(Key.SHIFT_LEFT) || input.isKeyPressed(Key.SHIFT_RIGHT)) step = 10;
                    benchmark.step(event.key() == Key.LEFT ? -step : step);
                }
                case PAGE_UP -> benchmark.step(5000);
                case PAGE_DOWN -> benchmark.step(-5000);
                case HOME -> benchmark.seek(0);
                case END -> benchmark.seek(BenchmarkTour.DURATION * 1000L);
                default -> { return false; }
            }
            return true;
        }

        @Override
        public boolean scrolled(PointerEvent event) {
            if (benchmark == null || benchmark.results() || event.scrollY() == 0) return false;
            benchmark.step(Math.round(-1000 * event.scrollY() / wheelUnits));
            return true;
        }

    };

    private final InputRouter hudInput = new InputRouter(2).add(overlayControls);

    private final InputAdapter controls =
            new InputAdapter() {
                @Override
                public boolean keyDown(KeyEvent event) {
                    if (benchmark != null) {
                        if (event.key() == Key.ESCAPE && !event.repeat()) stopBenchmark();
                        return true;
                    }
                    if (event.key() == Key.G || (settingsOpen && event.key() == Key.ESCAPE)) {
                        if (!event.repeat()) toggleSettings();
                        return true;
                    }
                    if (event.key() == Key.ESCAPE) {
                        if (!event.repeat()) {
                            if (mainMenu && hasPlayed) play();
                            else openMenu();
                        }
                        return true;
                    }

                    if (settingsOpen || mainMenu) return false;
                    if (touch && !mobile) {
                        touch = false;
                        clearTouch();
                        hud.requestCompose();
                    }
                    if (event.key() == Key.SPACE) {
                        if (!event.repeat()) {
                            frozen = !frozen;
                            nearShadow.invalidateMerged();
                            farShadow.invalidate();
                        }
                        return true;
                    }
                    if (event.key() == Key.I) {
                        if (!event.repeat()) {
                            graphicsSettings.toggleWireframe();
                            hud.requestCompose();
                        }
                        return true;
                    }
                    if (event.key() == Key.V) {
                        if (!event.repeat()) {
                            graphicsSettings.cycleRelief();
                            hud.requestCompose();
                        }
                        return true;
                    }
                    if (walking && flight == null && event.key() == Key.Q) {
                        if (!event.repeat() && on(BUILDINGS)) walker.toggleDoor();
                        return true;
                    }
                    if (walking && event.key() == Key.B) {
                        if (!event.repeat()) toggleLamp();
                        return true;
                    }
                    if (event.key() == Key.L) {
                        if (!event.repeat() && on(LIGHTNING) && elapsed - lastStrike > 2.2 && !frozen)
                            lastStrike = elapsed;
                        return true;
                    }
                    if (event.key() == Key.T) {
                        if (!event.repeat()) {
                            selectTime(switch (selectedTime) {
                                case AFTERNOON -> TimeOfDay.MORNING;
                                case MORNING -> TimeOfDay.NIGHT;
                                case NIGHT -> TimeOfDay.AFTERNOON;
                            });
                        }
                        return true;
                    }
                    if (event.key() == (flight == null ? Key.E : Key.X)) {
                        if (!event.repeat()) toggleWalk();
                        return true;
                    }
                    if (event.key() == Key.F) {
                        if (!event.repeat()) toggleFlight();
                        return true;
                    }
                    if (event.key() == Key.C) {
                        if (!event.repeat()) cycleView();
                        return true;
                    }
                    if (event.key() == Key.R) {
                        resetView();
                        return true;
                    }
                    return false;
                }

                @Override
                public boolean pointerDown(PointerEvent e) {
                    if (mainMenu || settingsOpen || flight != null || !walking && view == View.ORBIT
                            || e.button() != MouseButton.LEFT || touchControls.movement().down() || hud.handlesPointerAt(e.x(), e.y()))
                        return false;
                    looking = true;
                    lookX = e.x();
                    lookY = e.y();
                    return true;
                }

                @Override
                public boolean pointerMoved(PointerEvent e) {
                    if (!looking) return false;
                    if (walking) {
                        walker.look((e.x() - lookX) * .004, (e.y() - lookY) * .004);
                        lookX = e.x();
                        lookY = e.y();
                        return true;
                    }
                    lookFromCanoe(e.x() - lookX, e.y() - lookY);
                    lookX = e.x();
                    lookY = e.y();
                    return true;
                }

                @Override
                public boolean pointerUp(PointerEvent e) {
                    if (e.button() != MouseButton.LEFT || !looking) return false;
                    pointerMoved(e);
                    looking = false;
                    return true;
                }

                @Override
                public boolean scrolled(PointerEvent e) {
                    if (mainMenu || settingsOpen || flight != null || walking) return false;
                    float steps = e.scrollY() / wheelUnits;
                    float factor = (float) Math.exp(.15f * Math.clamp(steps, -4, 4));
                    if (view == View.ORBIT) orbitZoomFactor *= factor;
                    else if (view == View.CHASE)
                        chaseRange = Math.clamp(chaseRange * factor, 2.7f, 30f);
                    else bowZoom = Math.clamp(bowZoom * factor, .42f, 1.27f);
                    return true;
                }

                @Override
                public boolean touchDown(TouchEvent e) {
                    if (!ready || mainMenu || settingsOpen || benchmark != null || flight != null
                            || hud.handlesPointerAt(e.point().x(), e.point().y())) return false;
                    if (!touch) {
                        touch = true;
                        hud.requestCompose();
                    }
                    if (lookFinger != -1 || !walking && view == View.ORBIT) return false;
                    lookFinger = e.point().id();
                    fingerX = e.point().x();
                    fingerY = e.point().y();
                    return true;
                }

                @Override
                public boolean touchMoved(TouchEvent e) {
                    if (e.point().id() != lookFinger) return false;
                    int dx = e.point().x() - fingerX, dy = e.point().y() - fingerY;
                    if (walking) walker.look(dx * .006, dy * .006);
                    else lookFromCanoe(dx, dy);
                    fingerX = e.point().x();
                    fingerY = e.point().y();
                    return true;
                }

                @Override
                public boolean touchUp(TouchEvent e) {
                    if (e.point().id() != lookFinger) return false;
                    lookFinger = -1;
                    return true;
                }
            };

    private void lookFromCanoe(int dx, int dy) {
        lookYaw -= dx * .005f;
        lookPitch = Math.clamp(lookPitch + dy * .005f, view == View.BOW ? -.96f : -.21f, 1.16f);
    }

    private final boolean webGpuRequested;
    private SceneBudget sceneBudget;
    private boolean browser;
    private float geometryScale = 1;
    private final Runnable switchRenderer;

    /** Borrows the platform's bounded CPU executor for this application's lifetime. */
    public CedarInletApplication(long exitAfterFrames, AssetExecutor assetExecutor) {
        this(exitAfterFrames);
        this.assetExecutor = assetExecutor;
    }

    /** A reference run opens directly on the timed route with factory settings and exits after logging. */
    public CedarInletApplication(long exitAfterFrames, AssetExecutor assetExecutor, boolean referenceRun) {
        this(exitAfterFrames, assetExecutor);
        this.referenceRun = referenceRun;
    }

    public CedarInletApplication(long exitAfterFrames) {
        this(exitAfterFrames, false, null);
    }

    public CedarInletApplication(long exitAfterFrames, boolean webGpuRequested, Runnable switchRenderer) {
        this(exitAfterFrames, webGpuRequested, switchRenderer, null);
    }

    public CedarInletApplication(long exitAfterFrames, boolean webGpuRequested, Runnable switchRenderer, Disposable shaderStorage) {
        this(exitAfterFrames, webGpuRequested, switchRenderer, shaderStorage, null);
    }

    public CedarInletApplication(long exitAfterFrames, boolean webGpuRequested, Runnable switchRenderer,
                                 Disposable shaderStorage, OpeningBudget.Scheduler scheduleScene) {
        this.scheduleScene = scheduleScene;
        if (shaderStorage != null) own(shaderStorage);
        this.exitAfterFrames = exitAfterFrames;
        this.webGpuRequested = webGpuRequested;
        this.switchRenderer = switchRenderer;
    }

    /** Call before startup to enter the interactive tour once, with the player's graphics settings. */
    public void benchmarkOnLoad(boolean enabled) {
        benchmarkOnLoad = enabled;
    }

    /** Select the reduced loading budget and touch controls before startup. */
    public void mobileProfile(boolean enabled) {
        mobile = enabled;
        touch = enabled;
    }

    /** Optional host-owned progress and report UI, invoked on the application thread. */
    public void diagnostics(Consumer<String> progress, Runnable openReport) {
        checkpoint = progress;
        showReport = openReport;
    }

    /** The host can mirror visibility changes for controls drawn outside the game canvas. */
    public void onUiVisibilityChanged(Consumer<Boolean> listener) {
        uiVisibilityChanged = listener;
    }

    /** Capture host diagnostics at pipeline failure or pixel inspection, even if the player copies the report later. */
    public void shaderReportContext(Supplier<String> context) {
        shaderReportContext = context;
    }

    private void setUiVisible(boolean visible) {
        if (uiVisible == visible) return;
        uiVisible = visible;
        hud.requestCompose();
        if (uiVisibilityChanged != null) uiVisibilityChanged.accept(visible);
    }

    @Override
    public void create(Fdx fdx) {
        this.fdx = fdx;
        // Browser wheel input is in CSS pixels. GLFW supplies wheel steps.
        wheelUnits =
                fdx.app().providerId().equals(io.github.libfdx.core.ProviderId.of("web"))
                        ? 100f
                        : 1f;
        try {
            GraphicsDevice device = fdx.graphics().main().device();
            graphicsSettings = new GraphicsSettings(fdx, !referenceRun,
                    mobile ? GraphicsSettings.Quality.PERFORMANCE : GraphicsSettings.Quality.FULL);
            touchControls = new TouchControls(fdx, !referenceRun && mobile);
            if (checkpoint != null) checkpoint.accept("Preparing scene on " + device.providerId()
                    + " with " + graphicsSettings.quality() + " quality");
            directScenery = graphicsSettings.forceDirectScenery();
            if (directScenery) expansionScratch = SceneryCells.expansionScratch();
            menuLandscape = new TextureRegion(load(device, "ui/inlet-menu.png", false, false, true));
            materials[5] = load(device, "sky/evening-sky.jpg", true, false, false);
            browser = fdx.app().providerId().value().equals("web");
            sceneBudget = new SceneBudget(browser);
            startOpening();
            orbit =
                    own(new OrbitCameraController3D(fdx.input(), camera))
                            .inputBindings(
                                    CameraInputBindings3D.defaults().lookButton(MouseButton.LEFT))
                            .radiusRange(2.5f, 42f)
                            .keyboardEnabled(false);
            hud =
                    own(
                            new UiToolkit(fdx.files())
                                    .root(fdx.displays().main(), fdx.graphics().main()));
            fdx.input().addProcessor(hudInput);
            hud.input(fdx.input(), hudInput);
            orbit.pointerRegion((x, y) -> !hud.handlesPointerAt(x, y));
            hud.theme(hud.theme()
                    .style("touchAction", TouchControls.button(0x102523bc, 0xfff4daff, 0x395e53ff))
                    .style("touchActive", TouchControls.button(0xe6c492e6, 0x142c2bff, 0xffefc9ff))
                    .style("brass", UiStyle.style().background(UiDrawable.color(UiColor.rgba8888(0xd9b884ff))))
                    .style("wireFull", wireText(0xd3eaffff))
                    .style("wireReduced", wireText(0xffad55ff))
                    .style("wireLake", wireText(0x58d8ffff))
                    .style("inletTitle", UiStyle.style().text(UiTextStyle.text().font(UiFonts.defaultFont(39))
                            .size(39).align(UiTextAlign.CENTER).shadow(UiColor.rgba8888(0x152a30ff), 1).color(UiColor.rgba8888(0xfff1d8ff))))
                    .style("loadingTitle", UiStyle.style().text(UiTextStyle.text().font(UiFonts.defaultFont(22))
                            .size(22).color(UiColor.rgba8888(0xfff1d8ff))))
                    .style("launchButton", menuButton(0xd4b581ff, 0x142c2bff, 0xebce9dff))
                    .style("inletSettings", menuButton(0x29433fff, 0xf4ecdcff, 0x3c5850ff))
                    .style("settingsPanel", UiStyle.style().padding(0)
                            .background(UiDrawable.color(UiColor.rgba8888(0x172927ff))))
                    .style("settingsTitle", UiStyle.style().text(UiTextStyle.text()
                            .font(UiFonts.defaultFont(24)).size(24).color(UiColor.rgba8888(0xf2e3caff))))
                    .style(
                            "canoeHint",
                            UiStyle.style()
                                    .padding(0)
                                    .background(UiDrawable.color(UiColor.rgba8888(0x12201ed8))))
                    .style(
                            "canoeText",
                            UiStyle.style()
                                    .text(
                                            UiTextStyle.text()
                                                    .font(UiFonts.defaultFont(14))
                                                    .size(14)
                                                    .color(UiColor.rgba8888(0xf1efdeff))
                                                    .wrap(false))));
            hud.setContent(
                    ui -> {
                        float uiWidth = hud.uiX(fdx.displays().main().width());
                        if (!ready) {
                            float height = hud.uiY(fdx.displays().main().height());
                            ui.stack(Ui.modifier().size(uiWidth, height), screen -> {
                                if (openingTarget != null && openingTarget.width() > 0)
                                    screen.image(TextureRegion.rendered(openingTarget), Ui.modifier().size(uiWidth, height));
                                if (uiVisible) composeLoading(screen, uiWidth, height);
                            });
                            return;
                        }
                        // Remove hidden widgets from hit testing as well as the rendered frame.
                        if (!uiVisible) return;
                        if (benchmark != null) {
                            timeline.compose(ui, benchmark, uiWidth, hud.uiY(fdx.displays().main().height()),
                                    graphicsSettings.fpsText(), benchmarkLabel, this::stopBenchmark, this::startBenchmark,
                                    this::copyBenchmark);
                            if (!benchmark.results() && pixelReport != null) composePixelReport(ui, uiWidth, 16);
                            return;
                        }
                        if (settingsOpen) {
                            graphicsSettings.compose(ui, uiWidth, hud.uiY(fdx.displays().main().height()), outputWidth,
                                    outputHeight, this::inspectPebbleBank, this::inspectDockWood, this::toggleSettings);
                            return;
                        }
                        if (mainMenu) {
                            composeMenu(ui, uiWidth, device);
                            return;
                        }
                        float toolbarHeight = wireActive ? 194 : 120;
                        float panelY = toolbarHeight + (shaderNotice == null ? 0 : 134);
                        float height = touch ? hud.uiY(fdx.displays().main().height())
                                : panelY + (pixelReport == null ? 0 : 112);
                        ui.stack(Ui.modifier().fillWidth().height(height), toolbar -> {
                            if (touch) composeTouchControls(toolbar, uiWidth, height);
                            else composeToolbar(toolbar, uiWidth, device);
                            if (shaderNotice != null) composeShaderNotice(toolbar, uiWidth);
                            if (pixelReport != null) composePixelReport(toolbar, uiWidth, panelY + 6);
                        });
                    });
            orbit.enabled(false);
            orbit.position(3.3f, 2.91f, 16.75f, -.85f, 2.16f, -6.0f);
            fdx.input().addProcessor(controls);
        } catch (RuntimeException | Error failure) {
            dispose();
            throw failure;
        }
    }

    private void prepareWater(GraphicsDevice device) {
        windRipples = load(device, "water/wind-ripples.png", true, false, false);
        wakeMap = own(device.createTexture(
                TextureDescriptor.rgba8("Canoe wake height, slope and foam", 3 * CanoeWake.SIZE, CanoeWake.SIZE)
                        .filters(TextureFilter.LINEAR, TextureFilter.LINEAR, TextureMipmapFilter.NONE)));
    }

    // These maps pack extra material channels into smaller scans. Resume on a row
    // boundary so remapping millions of pixels cannot monopolize a browser frame.
    private boolean prepareGeology(GraphicsDevice device, long deadline) {
        // Both banks sample the same relief charts. Stone albedo shares its
        // binding with the cove's contact field, so it cannot carry heights.
        var stone = openingImages.get("terrain/shore-geology.jpg").get();
        var heights = openingImages.get("terrain/surface-heights.png").get();
        var colors = stone.rgba();
        var source = heights.rgba();
        for (; channelRow < heights.height() * 3; channelRow++) {
            if ((channelRow & 15) == 0 && System.nanoTime() >= deadline) return false;
            int dest = 4 * channelRow * stone.width() + 3;
            int src = 4 * (channelRow % heights.height()) * heights.width() + channelRow / heights.height();
            for (int x = 0; x < heights.width(); x++) colors.put(dest + 4 * x, source.get(src + 4 * x));
        }
        if (!openingScene.finished()) return false;
        rootBucket = lake.shadeRoots(colors, stone.width(), stone.height(), rootBucket, deadline);
        if (rootBucket >= 0) return false;
        // Alpha contains independent data. Filter the colour mips without alpha weighting.
        materials[3] = upload(device, "Geology, relief and ground occlusion", stone, true, false, true);
        releaseImage("terrain/shore-geology.jpg");
        releaseImage("terrain/surface-heights.png");
        return true;
    }

    private void prepareClouds(GraphicsDevice device) {
        var volume = openingImage("sky/cloud-density.png");
        cloudDensity = own(device.createTexture(TextureDescriptor.rgba8("Cloud water content and transmittance",
                volume.width(), volume.height()).filter(TextureFilter.LINEAR)));
        device.writeTexture(cloudDensity, volume.rgba());
    }

    private void prepareGaits(GraphicsDevice device) {
        var gaits = openingImage("wildlife/mammal-gaits.png");
        gaitData =
                own(
                        device.createTexture(
                                TextureDescriptor.rgba8(
                                        "Mammal joint poses", gaits.width(), gaits.height())));
        gaitPixels = gaits.rgba();
        device.writeTexture(gaitData, gaitPixels);
    }

    private boolean prepareRelief(GraphicsDevice device, long deadline) {
        var relief = openingImages.get("terrain/basin-relief.jpg").get();
        var cover = openingImages.get("terrain/basin-canopy.png").get();
        if (relief.width() != cover.width() || relief.height() != cover.height())
            throw new IllegalArgumentException("The basin canopy and relief maps must cover the same survey grid");
        var rgba = relief.rgba();
        var mask = cover.rgba();
        int stride = relief.width() * 4;
        for (; channelRow < relief.height(); channelRow++) {
            if ((channelRow & 15) == 0 && System.nanoTime() >= deadline) return false;
            for (int i = channelRow * stride; i < (channelRow + 1) * stride; i += 4) rgba.put(i + 3, mask.get(i));
        }
        reliefMap = upload(device, "Basin relief and canopy", relief, false, false, false);
        releaseImage("terrain/basin-relief.jpg");
        releaseImage("terrain/basin-canopy.png");
        return true;
    }

    private void prepareParameters() {
        var layout = sceneLayout;
        parameters = ShaderParameterBlock.allocate(layout);
        VegetationWind.FIELD.write(parameters, new WindField.Parameters(layout.requireHandle("wind")), 0, 0, 0);
        projection = layout.requireHandle("viewProjection");
        eyeTime = layout.requireHandle("eyeTime");
        swash = layout.requireHandle("swash");
        passInfo = layout.requireHandle("passInfo");
        surfaceRelief = layout.requireHandle("surfaceRelief");
        flue = layout.requireHandle("flue");
        boatPose = layout.requireHandle("boatPose");
        boatMotion = layout.requireHandle("boatMotion");
        crew = layout.requireHandle("crew");
        atmosphere = layout.requireHandle("atmosphere");
        cloudProjection = layout.requireHandle("cloudProjection");
        debugLight = layout.requireHandle("debugLight");
        debugLake = layout.requireHandle("debugLake");
        hullState = layout.requireHandle("hullState");
        hullRates = layout.requireHandle("hullRates");
        grip = layout.requireHandle("paddleGrip");
        paddleAngles = layout.requireHandle("paddleAngles");
        chest = layout.requireHandle("paddlerChest");
        shaftWrist = layout.requireHandle("shaftWrist");
        capWrist = layout.requireHandle("capWrist");
        shaftElbow = layout.requireHandle("shaftElbow");
        capElbow = layout.requireHandle("capElbow");
        bladeTwist = layout.requireHandle("bladeTwist");
        for (int i = 0; i < ripples.length; i++)
            ripples[i] = layout.requireHandle("paddleRipples").element(i);
        surveyCenters = layout.requireHandle("surveyCenters");
        surveyHeights = layout.requireHandle("surveyHeights");
        localMaps = layout.requireHandle("localMaps");
        previousCanopy = layout.requireHandle("previousCanopy");
        canopyPage = layout.requireHandle("canopyPage");
        basinBedCenter = layout.requireHandle("basinBedCenter");
        wakeDomain = layout.requireHandle("wakeDomain");
        mammals.bind(layout);
        illumination = layout.requireHandle("illumination");
        torch = layout.requireHandle("torch");
        exterior = layout.requireHandle("exterior");
        weather = layout.requireHandle("weather");
        landscapeSun = layout.requireHandle("landscapeSun");
        doorPose = layout.requireHandle("doorPose");
        vegetation = layout.requireHandle("vegetation");
        captureX = layout.requireHandle("captureX");
        captureY = layout.requireHandle("captureY");
        captureW = layout.requireHandle("captureW");
        sunDirection = layout.requireHandle("sunDirection");
        sunRadiance = layout.requireHandle("sunRadiance");
    }

    private void prepareRenderer(GraphicsDevice device) {
        EffectQuality quality = EffectQuality.bestSupported(device.capabilities());
        effects =
                own(new PostProcessor(device, quality))
                        .toneMapping(PostProcessor.ToneMapping.PHOTOGRAPHIC)
                        .directionalEdges(true)
                        .exposure(.94f)
                        .bloom(.9f, .095f);
        radiance = target(device, quality.sceneFormat(), TextureFilter.LINEAR);
        aerialPerspective = own(new OffscreenTarget(device, quality.sceneFormat(), null, 1, TextureFilter.LINEAR));

        fishView =
                target(device, quality.sceneFormat(), TextureFilter.LINEAR)
                        .clearColor(0, 0, 0, 0);
        mirror = target(device, quality.sceneFormat(), TextureFilter.LINEAR);
        freightShadow = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        swashField = own(new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR));
        swashNext = own(new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR));
        buildingLight = own(new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR));
        rawProbes = own(new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR));
        floorMirror = target(device, quality.sceneFormat(), TextureFilter.LINEAR).clearColor(0, 0, 0, 0);
        contactOutput = own(new OffscreenTarget(device, quality.sceneFormat(), null, 1, TextureFilter.LINEAR));
        mainBank = own(new Backdrop(device, quality.sceneFormat()));
        mirrorBank = own(new Backdrop(device, quality.sceneFormat()));
        shadows = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        beamDepth = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        overhead = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        shoreIrradiance = own(new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR));
        // Sixteen 96x96 height slices, with a second bank for the lower hemisphere.
        // Four rows of diffuse lobes and two rows of shadowed woodland air.
        shoreIrradiance.resize(2 * CanopySurvey.WIDTH, CanopySurvey.HEIGHT);
        bed =
                target(device, TextureFormat.RGBA8_UNORM, TextureFilter.LINEAR)
                        .clearColor(.15f, .18f, .17f, 1);
        bed.resize(2 * LakeWaves.BED_SIZE, LakeWaves.BED_SIZE);
        basinBed =
                target(device, TextureFormat.RGBA8_UNORM, TextureFilter.LINEAR)
                        .clearColor(.15f, .18f, .17f, 1);
        basinBed.resize(LakeWaves.BED_SIZE, LakeWaves.BED_SIZE);
        distantShadows = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        distantShadows.resize(2 * SHADOW_SIZE, SHADOW_SIZE);
        worldShadows = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        // Angular resolution at basin scale; the middle and local maps carry individual
        // silhouettes.
        int valleySize =
                fdx.app().providerId().equals(io.github.libfdx.core.ProviderId.of("web"))
                        ? 2048
                        : 3072;
        worldShadows.resize(valleySize, valleySize);
        overhead.resize(ForestStands.OVERHEAD_SIZE, ForestStands.OVERHEAD_SIZE);
    }

    private void prepareLanding(GraphicsDevice device) {
        openingMesh = new SceneryMesh(wireframe);
        new AlpineShore(openingMesh, null).sky();
        firstTerrain = openingMesh.count();
        openingSky = own(openingMesh.upload(device));
        var land = new SceneryMesh();
        AlpineShore.previewGround(land);
        openingLand = own(land.upload(device));
        openingLandCount = land.count();
        openingTarget = own(new OffscreenTarget(device, true));
    }

    private void uploadGeometry(GraphicsDevice device, GraphicsFrame frame) {
        if (layerIndex >= LAYERS.length) return;
        var layer = LAYERS[layerIndex];
        if (uploading == null) {
            var next = openingScene.layer(layer);
            if (next == null) return;
            uploading = own(next);
        }
        boolean check = layer == OpeningScene.Layer.DOCK && frame.supportsOffscreenReadback();
        if (!uploading.uploadPage(device, check && !directScenery, expansionScratch)) return;
        if (check) {
            var result = SceneryCheck.checkDock(device, frame, uploading);
            String report = "Cedar scenery check on " + device.providerId().value()
                    + (directScenery ? " (direct) " : " (indexed) ") + result.describe();
            if (result.nearVertices() == 0 || result.farVertices() == 0)
                throw new IllegalStateException(report + ". Cabin geometry missing before rasterization.");
            if (!directScenery) uploading.finishTrial(result.visible());
            if (!result.visible()) {
                if (directScenery) throw new IllegalStateException(report + ". Direct scenery failed to render.");
                fdx.logger().warn(report + ". Retrying with direct triangles.");
                directScenery = true;
                expansionScratch = SceneryCells.expansionScratch();
                return;
            }
            fdx.logger().info(report);
        }
        switch (layer) {
            case DOCK -> buildingsAndDock = uploading;
            case FITTINGS -> fittings = uploading;
            case BUILDINGS -> warehouse = uploading;
            case MOUNTAINS -> mountains = uploading;
            case NEEDLES -> needles = uploading;
            case TRUNKS -> woodland = uploading;
            case SEDGES -> shoreSedges = uploading;
            case COVER -> groundCover = uploading;
            case GROUND -> shoreGround = uploading;
        }
        uploading = null;
        layerIndex++;
    }

    private void prepareDock(GraphicsDevice device) {
        forest = own(openingScene.forest);
        walker = new ShoreWalk(lake, openingScene.freight);
        var mesh = openingMesh;
        lightning(mesh);
        lightningVertices = mesh.count() - firstTerrain;
        ByteBuffer transform = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder());
        transform.putFloat(0).putFloat(0).putFloat(0).putFloat(1).putFloat(1).putFloat(0);
        identity = own(ForestStands.upload(device, transform));
        int boatFirst = mesh.count();
        openingScene.models.canoe(mesh);
        boatMesh = own(mesh.distanceModel(device, boatFirst, .13f, 1.25f));
        firstGlass = mesh.count();
        Warehouse.glazing(mesh);
        firstSmoke = mesh.count();
        var mouth = Boathouse.FLUE_MOUTH;
        mesh.box(mouth.x() - 1.1, mouth.y(), mouth.z() - 1.25, 4.5, 4.4, 2.5, 20, WHITE);
        total = mesh.count();
    }

    private void startOpening() {
        imageManager = own(new DefaultAssetManager(fdx.files(), assetExecutor));
        ImageAssetLoader.register(imageManager);
        BinaryAssetLoader.register(imageManager);
        openingScene = new OpeningScene(imageManager, lake, wireframe, scheduleScene);
        mammalData = imageManager.loadAsync(AssetDescriptor.of("wildlife/shore-mammals.glb", byte[].class));
        eveningData = imageManager.loadAsync(AssetDescriptor.of("sky/evening.fdxibl", byte[].class));
        requestCrew();
        queueImages();
    }

    private void queueImages() {
        int ahead = mobile ? 2 : 5;
        while (requestedImages < OPENING_IMAGES.length && requestedImages < mapIndex + ahead) {
            var name = OPENING_IMAGES[requestedImages++];
            openingImages.put(name, imageManager.loadAsync(AssetDescriptor.of(name, ImageData.class)));
        }
    }

    private void loadOpening(GraphicsDevice device, GraphicsFrame frame) {
        long deadline = System.nanoTime() + 4_000_000L;
        if (imageManager != null) {
            imageManager.update(32, 1_500_000L);
            openingScene.startWhenReady(assetExecutor);
        }
        boolean built = openingScene == null || openingScene.finished();

        if (loadingStep == -1) {
            prepareLanding(device);
            loadingStep = 0;
            return;
        }
        if (loadingStep == 0) {
            beginCompilation(device);
            if (TextureMipGenerator.supported(device.capabilities())) materialMips = own(new TextureMipGenerator(device));
            loadingStep = 1;
            return;
        }
        if (nextPass < OPENING_PASSES.length) {
            submitPasses(device, deadline);
            if (nextPass == OPENING_PASSES.length) {
                openingLibrary = null;
                shoreLocations = null;
            }
        }
        boolean compiled = advanceCompilation(deadline);
        if (crewMesh == null && !crewFailed) streamCrew(device);
        if (mapIndex < OPENING_IMAGES.length && System.nanoTime() < deadline) {
            uploadImage(device, deadline);
            queueImages();
        }
        while (layerIndex < LAYERS.length && openingScene.layer(LAYERS[layerIndex]) != null
                && System.nanoTime() < deadline) {
            boolean check = layerIndex == 0 && frame.supportsOffscreenReadback();
            uploadGeometry(device, frame);
            // A readback ends the current frame. Resume uploads on the next animation frame.
            if (check) return;
        }
        if (System.nanoTime() >= deadline) return;
        // Device work stays on the frame thread. Never expose partially uploaded pages.
        switch (loadingStep) {
            case 1 -> prepareRenderer(device);
            case 2 -> {
                if (!eveningData.isDone()) return;
                skies[0] = materials[5];
                if (ImageBasedLighting3D.isSupported(fdx.graphics().main())) {
                    probes[0] = own(ImageBasedLighting3D.create(fdx.graphics().main(),
                            ImageBasedLightingData.decode(eveningData.get())));
                }
                eveningData = null;
            }
            case 3 -> {
                if (!built || layerIndex < LAYERS.length) return;
                prepareDock(device);
            }
            case 4 -> {
                openingScene.ridge.upload(device);
                pebbleRidge = own(openingScene.ridge);
                mistHabitat = own(MistHabitat.upload(device, openingScene.mist));
            }
            case 5 -> waterMesh = own(new LakeSurface(device, openingMesh, openingScene.footprint, openingScene.survey));
            case 6 -> {
                if (wildlife == null) wildlife = own(new Wildlife());
                while (!wildlife.prepareNext(device, openingMesh, openingScene.models)) {
                    if (System.nanoTime() >= deadline) return;
                }
            }
            case 7 -> {
                if (!mammalData.isDone() || gaitPixels == null) return;
                own(mammals).prepare(device, openingMesh, mammalData.get(), gaitPixels);
                gaitPixels = null;
                mammalData = null;
                own(contacts).prepare(device, openingMesh);
            }
            case 8 -> standCanopy = own(forest.uploadCanopy(device));
            case 9 -> {
                while (!forest.uploadNext(device)) {
                    if (System.nanoTime() >= deadline) return;
                }
                vertices = own(openingMesh.upload(device));
            }
            default -> {
                if (mapIndex < OPENING_IMAGES.length || (crewMesh == null && !crewFailed)) return;
                // The compiler can still be busy long after the last upload. Release
                // decoded assets and CPU geometry before waiting for the driver.
                if (imageManager != null) {
                    release(imageManager);
                    imageManager = null;
                    openingScene = null;
                    openingMesh = null;
                    expansionScratch = null;
                }
                if (!compiled) return;
                clouds = own(new CloudSky(device, pipelines[CLOUD_SKY], pipelines[CLOUD_VIEW], cloudLayout));
                prepareParameters();
                shoreSource = cloudSource = null;
                if (preparingRelief(graphicsSettings.relief()))
                    activeRelief = GraphicsSettings.Relief.SCREEN;
                resetView();
                ready = true;
                if (checkpoint != null) checkpoint.accept("Scene loaded. Starting first frame on " + device.providerId());
                if (referenceRun || benchmarkOnLoad) startBenchmark();
                else hud.requestCompose();
            }
        }
        loadingStep++;
    }

    private void uploadImage(GraphicsDevice device, long deadline) {
        String name = OPENING_IMAGES[mapIndex];
        if (!openingImages.get(name).isDone()) return;
        switch (name) {
            case "structures/cedar.jpg" -> materials[0] = load(device, name, true, false, true);
            case "terrain/alpine-meadow.jpg" -> materials[2] = load(device, name, true, false, true);
            case "terrain/shore-geology.jpg" -> {
                if (!prepareGeology(device, deadline)) return;
            }
            case "forest/fir-needles.png" -> materials[4] = load(device, name, false, true, true);
            case "forest/pine-bark.jpg" -> materials[6] = load(device, name, true, false, true);
            case "terrain/basin.jpg" -> materials[7] = load(device, name, false, false, true);
            case "water/wind-ripples.png" -> prepareWater(device);
            case "structures/timber-surface.jpg" -> timberDetail = load(device, name, true, false, false);
            case "terrain/moss-stones.jpg" -> stoneAlbedo = load(device, name, false, false, true);
            case "terrain/surface-heights.png", "terrain/basin-relief.jpg" -> {
                // Consumed with the next image.
            }
            case "terrain/shore-materials.jpg" -> {
                if (!loadShoreMaterial(device, deadline)) return;
            }
            case Warehouse.LIGHT -> warehouseLight = lightmap(device, name);
            case Warehouse.MORNING -> warehouseMorning = lightmap(device, name);
            case Warehouse.CONTACT -> warehouseContact = lightmap(device, name);
            case Warehouse.VOLUME -> warehouseVolume = lightmap(device, name);
                case Boathouse.PORCH_DEPTH -> porchDepth = lightmap(device, name);
            case Warehouse.TRANSFER -> sunPaths = lightmap(device, name);
            case Warehouse.SURFACES -> warehouseSurfaces = load(device, name, false, false, true);
            case Warehouse.PROBES -> warehouseProbes = load(device, name, false, false, true);
            case Warehouse.PRINT -> warehousePrint = load(device, name, false, false, false);
            case Warehouse.FINISH -> warehouseFinish = load(device, name, true, false, false);
            // Rain wraps across the atlas. Fracture lookups stay within each pane's filtering gutter.
            case Warehouse.GLASS -> warehouseGlass = load(device, name, true, false, false);
            case Warehouse.WINDOW_VIEWS -> windowViews = load(device, name, false, false, false);
            case Warehouse.PLASTER -> warehousePlaster = load(device, name, true, false, true);
            case Warehouse.NORMALS -> warehouseNormals = load(device, name, false, false, false);
            // Colour and surface data are already weighted by the same leaf coverage.
            case "forest/fir-crowns.png" -> crownAtlas = load(device, name, false, false, false);
            case "forest/fir-crown-normals.png" -> crownNormals = load(device, name, false, false, false);
            case "sky/cloud-density.png" -> prepareClouds(device);
            case "wildlife/mammal-coats.jpg" -> coats = load(device, name, false, false, true);
            case "wildlife/bird-plumage.jpg" -> plumage = load(device, name, false, false, false);
            case "wildlife/mammal-gaits.png" -> prepareGaits(device);
            case "terrain/basin-canopy.png" -> {
                if (!prepareRelief(device, deadline)) return;
            }
            case "terrain/alpine-headwall.png" -> headwall = load(device, name, true, false, false);
            case "terrain/shore-deposits.png" -> shoreDeposits = load(device, name, true, false, false);
            default -> throw new IllegalArgumentException(name);
        }
        channelRow = 0;
        mapIndex++;
    }

    private void releaseImage(String name) {
        openingImages.remove(name);
        imageManager.unload(name);
    }

    private ImageData openingImage(String name) {
        if (imageManager == null) return ImageAssetLoader.decode(name, fdx.files().internal(name).readBytes().get());
        var image = openingImages.get(name).get();
        releaseImage(name);
        return image;
    }

    private FdxFuture<ImageData> requestImage(String name) {
        FdxFuture<ImageData> result = FdxFuture.pending();
        fdx.files().internal(name).readBytes().onSuccess(bytes ->
                ImageAssetLoader.decodeAsync(name, bytes)
                        .onSuccess(result::complete).onFailure(result::completeExceptionally))
                .onFailure(result::completeExceptionally);
        return result;
    }

    private void requestCrew() {
        crewData = imageManager != null ? imageManager.loadAsync(AssetDescriptor.of("canoe/paddler.glb", byte[].class))
                : fdx.files().internal("canoe/paddler.glb").readBytes();
        crewColorImage = imageManager != null ? imageManager.loadAsync(AssetDescriptor.of("canoe/paddler.jpg", ImageData.class))
                : requestImage("canoe/paddler.jpg");
        crewSurfaceImage = imageManager != null ? imageManager.loadAsync(AssetDescriptor.of("canoe/paddler-surface.png", ImageData.class))
                : requestImage("canoe/paddler-surface.png");
    }

    private void streamCrew(GraphicsDevice device) {
        if (crewData == null) requestCrew();
        if (crewData.isFailed() || (crewColorImage != null && crewColorImage.isFailed())
                || (crewSurfaceImage != null && crewSurfaceImage.isFailed())) {
            fdx.logger().warn("Could not load the paddler. Reopen the menu to retry.");
            crewFailed = true;
            return;
        }
        if (paddlerColor == null && crewColorImage.isDone()) {
            paddlerColor = upload(device, "canoe/paddler.jpg", crewColorImage.get(), false, false, true);
            if (imageManager != null) imageManager.unload("canoe/paddler.jpg");
            crewColorImage = null;
        } else if (paddlerSurface == null && crewSurfaceImage.isDone()) {
            paddlerSurface = upload(device, "canoe/paddler-surface.png", crewSurfaceImage.get(), false, false, false);
            if (imageManager != null) imageManager.unload("canoe/paddler-surface.png");
            crewSurfaceImage = null;
        } else if (paddlerColor != null && paddlerSurface != null && crewData.isDone()) {
            SceneryMesh builder = new SceneryMesh(wireframe);
            Paddler.build(builder, crewData.get());
            crewMesh = own(builder.distanceModel(device, 0, .052f, 2.5f));
            if (imageManager != null) imageManager.unload("canoe/paddler.glb");
            crewData = null;
            crewColorImage = crewSurfaceImage = null;
        }
    }

    private void selectTime(TimeOfDay time) {
        timeSelected = true;
        selectedTime = time;
        hud.requestCompose();
        if (time != TimeOfDay.MORNING || skies[1] != null) {
            changeLight();
            return;
        }
        if (morningImage != null) return;
        morningImage = requestImage("sky/morning-sky.jpg");
        if (probes[0] != null) morningProbe = fdx.files().internal("sky/morning.fdxibl").readBytes();
    }

    private void finishMorning(GraphicsDevice device) {
        if (morningImage == null || !morningImage.isDone() || (morningProbe != null && !morningProbe.isDone())) return;
        if (morningImage.isFailed() || (morningProbe != null && morningProbe.isFailed())) {
            fdx.logger().warn("Morning lighting could not be loaded. Press T to retry.");
            if (selectedTime == TimeOfDay.MORNING) {
                selectedTime = night ? TimeOfDay.NIGHT : TimeOfDay.AFTERNOON;
                hud.requestCompose();
            }
        } else {
            skies[1] = upload(device, "sky/morning-sky.jpg", morningImage.get(), true, false, false);
            if (morningProbe != null) probes[1] = own(ImageBasedLighting3D.create(
                    fdx.graphics().main(), ImageBasedLightingData.decode(morningProbe.get())));
            // A second selection can arrive while the sky and probe are in flight.
            if (selectedTime == TimeOfDay.MORNING) changeLight();
        }
        morningImage = null;
        morningProbe = null;
    }

    private void changeLight() {
        previewBearing = Float.NaN;
        morning = selectedTime == TimeOfDay.MORNING;
        night = selectedTime == TimeOfDay.NIGHT;
        graphicsSettings.resetSun(morning);
        invalidateLighting(true);
        hud.requestCompose();
    }

    private void invalidateLighting(boolean directionChanged) {
        mainBank.invalidate();
        mirrorBank.invalidate();
        reflectedAt = airTime = Double.NEGATIVE_INFINITY;
        if (!directionChanged) return;
        freightReady = worldReady = false;
        nearShadow.invalidate();
        farShadow.invalidate();
        canopy.invalidate();
    }

    // Keep direct light, building shadows and bounced sunlight live while a
    // slider moves. The landscape retains its matching shadow projection
    // until input settles, including when simulation time is paused.
    private void updateSun(float dt) {
        float bearing = benchmark == null ? graphicsSettings.azimuth() : BenchmarkTour.AZIMUTH;
        float altitude = benchmark == null ? graphicsSettings.elevation() : BenchmarkTour.ELEVATION;
        skyCoverage = benchmark == null ? graphicsSettings.cloudCover() : BenchmarkTour.CLOUD_COVER;
        skyClearing = benchmark == null ? graphicsSettings.sunClearing() : BenchmarkTour.CLEARING;
        if (bearing != previewBearing || altitude != previewAltitude) {
            previewSun = Float.isFinite(previewBearing);
            previewBearing = bearing;
            previewAltitude = altitude;
            previewAge = 0;
            if (previewSun) {
                double a = Math.toRadians(bearing), h = Math.toRadians(altitude);
                previewX = (float) (Math.sin(a) * Math.cos(h));
                previewY = (float) Math.sin(h);
                previewZ = (float) (-Math.cos(a) * Math.cos(h));
                freightReady = false;
            }
        } else if (previewSun && (previewAge += dt) >= .075f) {
            previewSun = false;
        }
        if (previewSun) return;
        boolean sameSun = clouds.matchesSun(morning, bearing, altitude);
        if (clouds.configure(morning, bearing, altitude, skyCoverage, skyClearing))
            invalidateLighting(!sameSun);
    }

    private void play() {
        if (!ready) return;
        hasPlayed = true;
        mainMenu = false;
        updateMenu();
    }

    private void openMenu() {
        setUiVisible(true);
        mainMenu = true;
        if (crewFailed) {
            crewData = null;
            crewFailed = false;
        }
        updateMenu();
    }

    private void updateMenu() {
        looking = false;
        clearTouch();
        boolean active = ready && !mainMenu && !settingsOpen;
        orbit.enabled(active && flight == null && !walking && view == View.ORBIT);
        if (flight != null) flight.enabled(active);
        hud.requestCompose();
    }

    private static UiStyle menuButton(int fill, int ink, int hover) {
        var text = UiTextStyle.text().font(UiFonts.defaultFont(18)).size(18)
                .color(UiColor.rgba8888(ink)).align(UiTextAlign.CENTER);
        return UiStyle.style().padding(9).text(text).background(UiDrawable.color(UiColor.rgba8888(fill)))
                .hover(UiStyle.style().text(text).background(UiDrawable.color(UiColor.rgba8888(hover))));
    }

    private void drawOpening(GraphicsFrame frame, float dt) {
        if (openingTarget == null) return;
        elapsed += dt;
        boolean resized = openingTarget.resize(frame.width(), frame.height());
        boolean changed = resized || loadingStep != previewStep || mapIndex != previewMap || previewLayer != layerIndex;
        if (!changed && elapsed < nextPreview) return;
        if (changed || previewShaders != shadersReady || previewQueued != shadersQueued) {
            hud.requestCompose();
            if (checkpoint != null) {
                StringBuilder progress = new StringBuilder(loadingStatus())
                        .append(", geometry ").append(layerIndex).append('/').append(LAYERS.length)
                        .append(", image ").append(mapIndex < OPENING_IMAGES.length ? OPENING_IMAGES[mapIndex] : "done")
                        .append(", shaders ").append(shadersReady).append('/').append(shadersQueued);
                if (shadersQueued > shadersReady) {
                    progress.append(", pending passes");
                    for (int pass = 0; pass < compiling.length; pass++)
                        if (compiling[pass] != null) progress.append(' ').append(pass);
                }
                checkpoint.accept(progress.toString());
            }
        }
        previewShaders = shadersReady;
        previewQueued = shadersQueued;
        previewStep = loadingStep;
        previewMap = mapIndex;
        previewLayer = layerIndex;
        nextPreview = elapsed + 1. / 30;
        camera.viewport(sceneViewport).fieldOfView(sceneViewport.verticalFieldOfView(44)).update();
        var pass = openingTarget.begin(frame, true);
        try {
            if (openingPipeline == null) {
                var device = fdx.graphics().main().device();
                String code = readShader("timber") + readShader("landing");
                openingShader = own(device.createShaderModule(ShaderModuleDescriptor.wgsl("Landing preview", code)));
                var layout = openingShader.reflection().requireBinding(0, 0).bufferLayout();
                openingParameters = ShaderParameterBlock.allocate(layout);
                openingProjection = layout.requireHandle("projection");
                openingEye = layout.requireHandle("eye");
                openingScans = layout.requireHandle("scans");
                openingLayers = layout.requireHandle("layers");
                openingPipeline = own(device.createRenderPipeline(RenderPipelineDescriptor.shader(openingShader, TextureFormat.RGBA8_UNORM)
                        .renderTargetLayout(pass.compatibility().targetLayout()).vertexLayouts(SceneryMesh.VERTICES)
                        .sampledTextureCount(6).depthTestEnabled(true).depthWriteEnabled(true)));
            }
            camera.combined().copyValues(matrix, 0);
            openingParameters.setFloatMatrix(openingProjection, matrix, 0);
            openingParameters.setFloat4(openingEye, camera.position().x(), camera.position().y(), camera.position().z(), (float) elapsed);
            openingParameters.setFloat4(openingLayers, on(SKY) ? 1 : 0, on(LAKE) ? 1 : 0, on(SUN) ? 1 : 0, 0);
            openingParameters.setFloat4(openingScans, materials[0] != null ? 1 : 0, materials[2] != null ? 1 : 0, headwall != null ? 1 : 0, 0);
            pass.setPipeline(openingPipeline);
            pass.setParameterBlock(0, 0, openingParameters);
            pass.setTexture(0, materials[5]);
            pass.setTexture(1, materials[0] != null ? materials[0] : materials[5]);
            pass.setTexture(2, materials[2] != null ? materials[2] : materials[5]);
            pass.setTexture(3, headwall != null ? headwall : materials[5]);
            pass.setTexture(4, materials[4] != null ? materials[4] : materials[5]);
            pass.setTexture(5, materials[6] != null ? materials[6] : materials[5]);
            pass.setVertexBuffer(openingSky);
            pass.draw(firstTerrain, 1, 0, 0);
            if (on(MOUNTAINS) && mountains != null) mountains.draw(pass, camera, false, false, 0, 0, 0);
            if (on(LAND)) {
                if (shoreGround != null) shoreGround.draw(pass, camera, false, false, 0, 0, 0);
                else {
                    pass.setVertexBuffer(openingLand);
                    pass.draw(openingLandCount, 1, 0, 0);
                }
            }
            // The cabin walls and door are part of the exported freight mesh.
            if (on(BUILDINGS) && warehouse != null) {
                buildingsAndDock.draw(pass, camera, false, false, 0, 0, 0);
                warehouse.draw(pass, camera, false, false, 0, 0, 0);
            }
            if (on(TREES) && woodland != null && needles != null && materials[4] != null && materials[6] != null) {
                woodland.draw(pass, camera, false, false, 0, 0, 0);
                needles.draw(pass, camera, false, false, 0, 0, 0);
            }
        } finally {
            pass.end();
        }
    }

    private String loadingStatus() {
        return layerIndex < 3 ? "Preparing the cabin and dock"
                : layerIndex < LAYERS.length ? "Building the shoreline"
                : loadingStep < 10 ? "Planting the forest"
                : mapIndex < OPENING_IMAGES.length ? "Loading materials"
                : shadersReady < shadersQueued || nextPass < OPENING_PASSES.length
                ? "Compiling shaders" : "Preparing the first frame";
    }

    private void composeLoading(UiScope ui, float available, float height) {
        float width = Math.max(1, Math.min(400, available - 32));
        float y = Math.max(0, height - 112);
        float progress = .34f * layerIndex / LAYERS.length + .36f * mapIndex / OPENING_IMAGES.length
                + .13f * (loadingStep + 1) / 11f + .16f * shadersReady / (OPENING_PASSES.length - ridge.requests.length - wire.requests.length - parallax.requests.length);
        String status = loadingStatus();
        ui.stack(Ui.modifier().offset((available - width) * .5f, y).size(width, 84), card -> {
            card.panel(Ui.modifier().size(width, 84).style("settingsPanel"), null);
            card.text("Cedar Inlet", Ui.modifier().offset(18, 10).size(width - 40, 29).style("loadingTitle"));
            if (showReport != null) card.button("Logs", Ui.modifier().offset(width - 86, 2)
                    .size(78, 38).style("inletSettings"), showReport);
            card.text(status, Ui.modifier().offset(18, 40).size(width - 76, 22).style("canoeText"));
            card.text(Math.round(progress * 100) + "%", Ui.modifier().offset(width - 52, 40).size(44, 22).style("canoeText"));
            card.progressBar(Ui.modifier().offset(18, 66).size(width - 36, 4), progress);
        });
    }

    private void startBenchmark() {
        if (benchmark == null) {
            parkedCanoe = canoe;
            savedBoarded = boarded;
            savedFrozen = frozen;
            savedLamp = inspectionLamp;
            savedWinter = winter;
            savedMorning = morning;
            savedNight = night;
            savedElapsed = elapsed;
            savedStrike = lastStrike;
            savedView.set(camera.position());
            savedDirection.set(camera.direction());
        }
        canoe = new Canoe();
        canoe.reset();
        canoe.simulateWake = parkedCanoe.simulateWake;
        boarded = frozen = inspectionLamp = false;
        hull.reset();
        contacts.reset();
        wildlife.reset();
        benchmark = new BenchmarkTour();
        timeline.reset();
        morning = night = winter = false;
        snowCover = nightfall = 0;
        lastStrike = -10;
        elapsed = benchmark.sceneTime();
        benchmarkLabel = "";
        resetBenchmarkView();
    }

    private void resetBenchmarkView() {
        checkPixels = false;
        pixelReport = null;
        nearShadow.reset();
        farShadow.reset();
        localChart.ready = basinChart.ready = false;
        previewBearing = Float.NaN;
        clouds.invalidate();
        invalidateLighting(true);
        updateMenu();
    }

    private void stopBenchmark() {
        if (benchmark == null) return;
        setUiVisible(true);
        benchmark = null;
        canoe = parkedCanoe;
        parkedCanoe = null;
        boarded = savedBoarded;
        frozen = savedFrozen;
        inspectionLamp = savedLamp;
        winter = savedWinter;
        morning = savedMorning;
        night = savedNight;
        elapsed = savedElapsed;
        lastStrike = savedStrike;
        camera.position(savedView.x(), savedView.y(), savedView.z()).up(0, 1, 0)
                .direction(savedDirection.x(), savedDirection.y(), savedDirection.z()).update();
        hull.reset();
        contacts.reset();
        wildlife.reset();
        resetBenchmarkView();
        if (referenceRun) fdx.app().requestExit();
    }

    private void advanceBenchmark(GraphicsFrame frame) {
        if (benchmark == null || benchmark.results() || suspended) return;
        timeline.readSlider(benchmark);
        int last = benchmark.second();
        benchmark.advance(System.nanoTime());
        frozen = benchmark.paused() || benchmark.finished();
        boolean jumped = benchmark.consumeSeek();
        if (jumped) {
            pixelMonitor.reset();
            // These histories describe the old pose and time. Static scenery,
            // terrain and sun projections can still use their normal spatial checks.
            hull.reset();
            contacts.reset();
            swashTime = Double.NEGATIVE_INFINITY;
            shadowedBeam = false;
            nearShadow.invalidateMerged();
            clouds.invalidate();
            invalidateLighting(false);
        }
        inspectionLamp = benchmark.flashlight();
        // Retire the summer ground cover only once the snow has settled. The
        // existing shadow projections remain valid as the light fades.
        snowCover = benchmark.snow();
        nightfall = benchmark.nightfall();
        boolean snow = snowCover == 1;
        boolean dark = nightfall == 1;
        if (winter != snow || night != dark) {
            winter = snow;
            night = dark;
            invalidateLighting(false);
        }
        if (timeline.refresh(benchmark) || jumped || last != benchmark.second()) hud.requestCompose();
        if (!benchmark.results()) return;
        var device = fdx.graphics().main().device();
        benchmarkLabel = device.providerId().value() + "   " + graphicsSettings.quality() + "   "
                + graphicsSettings.scenePixels(frame.width()) + " × " + graphicsSettings.scenePixels(frame.height())
                + "   Day / Snow / Night";
        benchmarkHeader = "Cedar Inlet benchmark " + BenchmarkTour.VERSION + "   " + benchmarkLabel
                + "   " + activeRelief + "   disabled=" + graphicsSettings.disabledFeatures()
                + "   scenery=" + (directScenery ? "direct" : "indexed")
                + "   sun=" + BenchmarkTour.AZIMUTH + "," + BenchmarkTour.ELEVATION
                + "   clouds=" + skyCoverage + "," + skyClearing;
        fdx.logger().info(benchmarkHeader);
        for (var section : benchmark.sections) fdx.logger().info(section.report());
        fdx.logger().info(benchmark.overall.report());
        hud.requestCompose();
        if (referenceRun) fdx.app().requestExit();
    }

    private void copyBenchmark() {
        fdx.input().clipboard().setText(benchmark.reportText(benchmarkHeader));
    }

    private void composeMenu(UiScope ui, float available, GraphicsDevice device) {
        float height = hud.uiY(fdx.displays().main().height());
        boolean wide = height < 408 && available >= 472;
        float w = Math.max(1, Math.min(wide ? 600 : 448, available - 24));
        float room = Math.max(1, height - 24);
        boolean compact = touch && wide && room < 254;
        float body = compact ? 216 : wide ? (touch ? 254 : 206) : (touch ? 336 : 284);
        float header = Math.max(0, Math.min(wide ? 50 : w * .33f, room - body));
        if (header < 36) header = 0;
        float h = Math.min(room, header + body);
        float top = header;
        ui.modal(Ui.modal("inlet").scrim(UiColor.rgba8888(0x0a171c32)).dismissOnEscape(false), modal ->
                modal.stack(Ui.modifier().size(w, h), card -> {
                    card.panel(Ui.modifier().size(w, h).style("settingsPanel"), null);
                    if (top >= 84) {
                        card.image(menuLandscape, Ui.modifier().size(w, top));
                        card.text("Cedar Inlet", Ui.modifier().offset(12, top - 62).size(w - 24, 54).style("inletTitle"));
                    } else if (top > 0) {
                        card.text("Cedar Inlet", Ui.modifier().offset(16, (top - 30) / 2).size(w - 32, 30).style("loadingTitle"));
                    }
                    card.panel(Ui.modifier().offset(0, top).size(w, 2).style("brass"), null);
                    if (h < body) {
                        card.scroll(Ui.modifier().size(w, h), scroll ->
                                scroll.stack(Ui.modifier().size(w, body), content ->
                                        menuActions(content, device, w, 0, wide, compact)));
                    } else menuActions(card, device, w, top, wide, compact);
                }));
    }

    private void menuActions(UiScope card, GraphicsDevice device, float width, float top, boolean wide, boolean compact) {
        float pad = wide || width < 380 ? 12 : 24;
        float gap = compact ? 4 : wide ? 6 : 8;
        float row = compact ? 38 : wide ? 42 : 44;
        float y = top + (compact ? 5 : wide ? 10 : 16);
        float inner = width - pad * 2;
        float half = (inner - gap) / 2, third = (inner - gap * 2) / 3;
        float playWidth = wide ? third : showReport == null ? inner : inner - gap - 78;
        card.button(hasPlayed ? "Resume" : "Play", Ui.modifier().offset(pad, y).size(playWidth, row)
                .style("launchButton"), this::play);
        if (!wide && showReport != null)
            card.button("Logs", Ui.modifier().offset(pad + playWidth + gap, y).size(78, row).style("inletSettings"), showReport);
        if (!wide) y += row + gap;
        float actionWidth = wide ? third : half;
        float x = wide ? pad + third + gap : pad;
        card.button(flight != null ? "Land" : walking ? "Canoe" : "Walk",
                Ui.modifier().offset(x, y).size(actionWidth, row).style("inletSettings"), this::toggleWalk);
        card.button("Settings", Ui.modifier().offset(x + actionWidth + gap, y).size(actionWidth, row)
                .style("inletSettings"), this::toggleSettings);
        y += row + gap;
        card.button(half < 155 ? "Beach" : "Sand beach", Ui.modifier().offset(pad, y).size(half, row)
                .style("inletSettings"), () -> visit(ShoreWalk.Destination.BEACH));
        card.button(half < 155 ? "Snow" : "Snowy inlet", Ui.modifier().offset(pad + half + gap, y)
                .size(half, row).style("inletSettings"), () -> visit(ShoreWalk.Destination.SNOW));
        y += row + gap;
        card.button(third < 108 ? "AM" : selectedTime == TimeOfDay.MORNING && !morning ? "Loading…" : "Morning",
                Ui.modifier().offset(pad, y).size(third, row).style(timeStyle(TimeOfDay.MORNING)),
                () -> selectTime(TimeOfDay.MORNING));
        card.button(third < 108 ? "PM" : "Afternoon", Ui.modifier().offset(pad + third + gap, y)
                .size(third, row).style(timeStyle(TimeOfDay.AFTERNOON)), () -> selectTime(TimeOfDay.AFTERNOON));
        card.button("Night", Ui.modifier().offset(pad + 2 * (third + gap), y).size(third, row)
                .style(timeStyle(TimeOfDay.NIGHT)), () -> selectTime(TimeOfDay.NIGHT));
        y += row + gap;
        float last = wide && showReport != null ? inner - 78 - gap : inner;
        float span = switchRenderer == null ? last : (last - gap) / 2;
        String label = span < 174 ? "Benchmark" : "Benchmark  ·  " + BenchmarkTour.DURATION / 60 + " min";
        card.button(label, Ui.modifier().offset(pad, y).size(span, row).style("inletSettings"), this::startBenchmark);
        if (switchRenderer != null) composeRendererSwitch(card, device, pad + span + gap, y, span, row);
        if (wide && showReport != null)
            card.button("Logs", Ui.modifier().offset(pad + last + gap, y).size(78, row).style("inletSettings"), showReport);
        if (touch) touchControls.options(card, hud, pad, y + row + gap, half, row, gap);
    }

    private String timeStyle(TimeOfDay time) {
        return time == selectedTime ? "launchButton" : "inletSettings";
    }

    private static UiStyle wireText(int color) {
        return UiStyle.style().text(UiTextStyle.text().font(UiFonts.defaultFont(14)).size(14)
                .color(UiColor.rgba8888(color)).wrap(false));
    }

    private void composeWireLegend(UiScope ui, float uiWidth) {
        float width = Math.min(312, uiWidth - 24);
        float height = wireActive ? 104 : 30;
        ui.stack(Ui.modifier().offset(12, 90).size(width, height), bar -> {
            bar.panel(Ui.modifier().size(width, height).style("settingsPanel"), null);
            bar.text(wireActive ? (directScenery ? "Wireframe (I)   /   Direct scenery" : "Wireframe (I)   /   Submitted triangles")
                    : "Preparing wireframe…",
                    Ui.modifier().offset(10, 5).size(width - 16, 20).style("canoeText"));
            if (wireActive) {
                float cell = (width - 12) / 3;
                wireColumn(bar, 10, cell, "LOD 0", fullCount, "wireFull");
                wireColumn(bar, 10 + cell, cell, "LOD 1+", reducedCount, "wireReduced");
                wireColumn(bar, 10 + 2 * cell, cell, "Lake", lakeCount, "wireLake");
                bar.text(terrainCount, Ui.modifier().offset(10, 77).size(width - 16, 20).style("canoeText"));
            }
        });
    }

    private static void wireColumn(UiScope bar, float x, float width, String name, String count, String style) {
        bar.text(name, Ui.modifier().offset(x, 30).size(width, 20).style(style));
        bar.text(count, Ui.modifier().offset(x, 50).size(width, 20).style(style));
    }

    private void composePixelReport(UiScope ui, float uiWidth, float y) {
        float width = Math.min(414, uiWidth - 24);
        float buttonsY = treeNotice == null ? 36 : 58;
        ui.stack(Ui.modifier().offset(12, y).size(width, buttonsY + 46), panel -> {
            panel.panel(Ui.modifier().size(width, buttonsY + 46).style("settingsPanel"), null);
            panel.text(pixelNotice, Ui.modifier().offset(10, 6).size(width - 20, 22).style("canoeText"));
            if (treeNotice != null)
                panel.text(treeNotice, Ui.modifier().offset(10, 28).size(width - 20, 22).style("canoeText"));
            panel.button("Copy pixel report", Ui.modifier().offset(10, buttonsY).size(174, 36).style("inletSettings"),
                    () -> fdx.input().clipboard().setText(pixelReport));
            panel.button("Dismiss", Ui.modifier().offset(width - 104, buttonsY).size(94, 36).style("inletSettings"), () -> {
                pixelReport = null;
                hud.requestCompose();
            });
        });
    }

    private void composeShaderNotice(UiScope ui, float uiWidth) {
        float width = Math.min(414, uiWidth - 24);
        ui.stack(Ui.modifier().offset(12, wireActive ? 200 : 126).size(width, 128), notice -> {
            notice.panel(Ui.modifier().size(width, 128).style("settingsPanel"), null);
            notice.text(shaderNotice, Ui.modifier().offset(10, 6).size(width - 20, 22).style("canoeText"));
            notice.text(shaderReason, Ui.modifier().offset(10, 30).size(width - 20, 22).style("canoeText"));
            notice.text(shaderEntries, Ui.modifier().offset(10, 54).size(width - 20, 22).style("canoeText"));
            notice.button("Copy shader report", Ui.modifier().offset(10, 82).size(174, 36).style("inletSettings"),
                    () -> fdx.input().clipboard().setText(shaderReport));
            notice.button("Dismiss", Ui.modifier().offset(width - 104, 82).size(94, 36).style("inletSettings"), () -> {
                shaderNotice = shaderReason = shaderEntries = shaderReport = null;
                hud.requestCompose();
            });
        });
    }

    private void composeToolbar(UiScope ui, float uiWidth, GraphicsDevice device) {
        var relief = graphicsSettings.relief();
        boolean silhouette = relief == GraphicsSettings.Relief.SILHOUETTE;
        boolean preparingRelief = ready && preparingRelief(relief);
        if (graphicsSettings.wireframe()) {
            composeWireLegend(ui, uiWidth);
        } else {
            float width = silhouette ? Math.min(312, uiWidth - 24) : 226;
            String message = preparingRelief ? (silhouette ? "Preparing Silhouette POM…" : "Preparing material parallax…")
                    : silhouette && width >= 295 ? "V   Silhouette POM   ·   G   Inspect pebble bank" : "V   " + relief.label;
            ui.stack(Ui.modifier().offset(12, 90).size(width, 30), notice -> {
                notice.panel(Ui.modifier().size(width, 30).style("canoeHint"), null);
                notice.text(message, Ui.modifier().offset(8, 5).size(width - 14, 22).style("canoeText"));
            });
        }
        composeMenuButton(ui, uiWidth, 12);
        boolean narrow = uiWidth < 842;
        String line = flight != null
                ? (narrow ? "WASD fly   X land   F return" : "WASD fly   Q/E height   Drag to look   Wheel speed   Shift faster   X land   F return")
                : walking
                ? (nearDoor ? "Q   Open / close door      B   Light" : narrow ? "WASD   B light   E canoe"
                        : "WASD walk   Drag to look   Shift run   B flashlight   E canoe   F fly   T sky   H hide")
                : narrow ? (uiWidth < 380 ? "W/S paddle   E walk" : "W/S paddle   A/D steer   E walk")
                        : "W/S paddle   A/D steer   Drag to look   Wheel zoom   C view   E walk   F fly   R dock   H hide";
        float width = Math.min(uiWidth - 152, narrow ? 259 : 690);
        ui.stack(Ui.modifier().offset(12, 12).size(Math.max(width, switchRenderer == null ? 0 : 150),
                switchRenderer == null ? 30 : 71), bar -> {
            bar.panel(Ui.modifier().size(width, 30).style("canoeHint"), null);
            bar.text(line, Ui.modifier().offset(10, 5).size(width - 14, 22).style("canoeText"));
            if (switchRenderer != null) composeRendererSwitch(bar, device, 0, 34, 150, 37);
        });
    }

    private void composeMenuButton(UiScope ui, float width, float top) {
        ui.stack(Ui.modifier().offset(width - 132, top + 5).size(66, 30), counter -> {
            counter.panel(Ui.modifier().size(66, 30).style("canoeHint"), null);
            counter.text(graphicsSettings.fpsText(), Ui.modifier().offset(7, 5).size(56, 22).style("canoeText"));
        });
        ui.button(Ui.modifier().offset(width - 58, top).size(44, touch ? 44 : 40).semanticLabel("Menu"),
                this::openMenu, button -> button.stack(Ui.modifier().size(24, 18), icon -> {
                    for (int i = 0; i < 3; i++)
                        icon.panel(Ui.modifier().offset(1, 2 + 6 * i).size(21, 2).style("brass"), null);
                }));
    }

    private void composeTouchControls(UiScope ui, float width, float height) {
        composeMenuButton(ui, width, 8);
        if (flight != null) return;
        float small = Math.min(width, height);
        float diameter = Math.clamp(small * .15f, 48, 56);
        float gap = 8;
        float bottom = height - 26;
        float right = width - 20 - diameter;
        float left = right - diameter - gap;
        float lower = bottom - diameter;
        float upper = lower - diameter - gap;
        touchControls.stick(ui, width, height, walking ? "Move" : "Paddle and steer");
        ui.virtualButton(nearDoor ? "Door" : "Dock", touchControls.action(width, left, upper, diameter, nearDoor),
                nearDoor ? walker::toggleDoor : this::resetView);
        ui.virtualButton(walking ? "Canoe" : "Walk", touchControls.action(width, right, upper, diameter, false),
                this::toggleWalk);
        ui.virtualButton(walking ? "Lamp" : "View", touchControls.action(width, left, lower, diameter, walking && inspectionLamp),
                walking ? this::toggleLamp : this::cycleView);
        ui.holdButton(walking ? "Run" : "Fast", touchControls.action(width, right, lower, diameter, true), sprint);
    }

    private void composeRendererSwitch(UiScope ui, GraphicsDevice device, float x, float y, float width, float height) {
        boolean compact = width < 144;
        if (webGpuRequested && !device.providerId().value().equals("wgpu")) {
            ui.text(compact ? "WebGL" : "WebGL fallback", Ui.modifier().offset(x, y + 4)
                    .size(width, height - 8).style("canoeText"));
            return;
        }
        String api = webGpuRequested ? "WebGL" : "WebGPU";
        ui.button(compact ? api : "Use " + api, Ui.modifier().offset(x, y).size(width, height)
                .style("inletSettings"), switchRenderer::run);
    }

    private void toggleSettings() {
        if (!ready) return;
        setUiVisible(true);
        graphicsSettings.showGraphics();
        settingsOpen = !settingsOpen;
        updateMenu();
    }

    private void inspectPebbleBank() {
        inspectSurface(2.73f, 1.144f, 13.95f, 2.57f, .853f, 12.72f);
    }

    private void inspectDockWood() {
        inspectSurface(6.28f, 1.85f, 4.37f, 5.65f, .54f, 2.93f);
    }

    private void inspectSurface(float x, float y, float z, float lookX, float lookY, float lookZ) {
        settingsOpen = false;
        walking = false;
        play();
        leaveFlight();
        camera.position(x, y, z).up(0, 1, 0).lookAt(lookX, lookY, lookZ).update();
        toggleFlight();
        flight.speed(1.4f);
    }

    private static void lightning(SceneryMesh mesh) {
        java.util.Random random = new java.util.Random(411);
        Point previous = p(2, 32, -86);
        for (int i = 0; i < 24; i++) {
            Point next =
                    previous.add(
                            p(
                                    .29 + random.nextGaussian() * .79,
                                    -1.46 + random.nextDouble() * .33,
                                    random.nextGaussian() * .47));
            mesh.taperedTimber(previous, next, .055, .046, 5, 21, WHITE);
            if (i == 5 || i == 10 || i == 13) {
                Point branch = next;
                for (int j = 0; j < 6; j++) {
                    Point tip =
                            branch.add(
                                    p(
                                            (i == 10 ? -1 : 1) * (.45 + random.nextDouble()),
                                            -.65 - random.nextDouble(),
                                            random.nextGaussian() * .36));
                    mesh.taperedTimber(branch, tip, .031 - j * .004, .027 - j * .004, 4, 21, WHITE);
                    branch = tip;
                }
            }
            previous = next;
        }
    }

    private void resetView() {
        leaveFlight();
        walking = false;
        canoe.reset();
        hull.reset();
        wildlife.reset();
        contacts.reset();
        chaseRange = 7.1f;
        bowZoom = 1f;
        boarded = false;
        reflectedAt = Double.NEGATIVE_INFINITY;
        clearTouch();
        changeView(View.ORBIT);
        nearShadow.reset();
        orbit.position(3.3f, 2.91f, 16.75f, -.85f, 2.16f, -6.0f);
    }

    private void clearTouch() {
        lookFinger = -1;
        if (hud != null) hud.releaseHolds();
    }

    private void toggleLamp() {
        inspectionLamp = !inspectionLamp;
        hud.requestCompose();
    }

    private void setWinter(boolean snow) {
        if (winter == snow) return;
        winter = snow;
        invalidateLighting(true);
        hud.requestCompose();
    }

    private void visit(ShoreWalk.Destination destination) {
        // Only a fresh start gets the clearer morning. Keep the same light between locations.
        if (!hasPlayed && !timeSelected && graphicsSettings.tryClearMorning()) selectTime(TimeOfDay.MORNING);
        leaveFlight();
        walking = true;
        setWinter(destination == ShoreWalk.Destination.SNOW);
        walker.visit(camera, destination);
        resumeTravel();
    }

    private void toggleWalk() {
        boolean landHere = flight != null;
        leaveFlight();
        walking = landHere || !walking;
        if (walking) walker.start(camera, landHere);
        else if (boarded && view == View.ORBIT) orbit.target(canoe.x, .55f + hull.heave * .35f, canoe.z);
        resumeTravel();
    }

    private void resumeTravel() {
        mainBank.invalidate();
        mirrorBank.invalidate();
        reflectedAt = airTime = Double.NEGATIVE_INFINITY;
        play();
    }

    private void cycleView() {
        if (flight != null) {
            toggleFlight();
            return;
        }
        if (walking) {
            toggleWalk();
            return;
        }
        changeView(view == View.ORBIT ? View.CHASE : view == View.CHASE ? View.BOW : View.ORBIT);
    }

    private void toggleFlight() {
        looking = false;
        clearTouch();
        if (flight == null) {
            flight = new FreeCameraController3D(fdx.input(), camera)
                    .inputBindings(CameraInputBindings3D.defaults().lookButton(MouseButton.LEFT))
                    .speedRange(.5f, 300f).speed(12f);
        } else {
            leaveFlight();
            if (boarded && view == View.ORBIT) orbit.target(canoe.x, .55f + hull.heave * .35f, canoe.z);
        }
        updateMenu();
    }

    private void leaveFlight() {
        if (flight != null) {
            flight.dispose();
            flight = null;
        }
    }

    private void changeView(View next) {
        if (next != View.ORBIT && crewMesh == null) return;
        if (next == View.ORBIT && view == View.BOW) {
            float sn = (float) Math.sin(canoe.yaw), cs = (float) Math.cos(canoe.yaw);
            orbit.position(
                    canoe.x + 3.6f * cs - 4.5f * sn,
                    3.1f + hull.heave * .35f,
                    canoe.z - 3.6f * sn - 4.5f * cs,
                    canoe.x,
                    .55f + hull.heave * .35f,
                    canoe.z);
        } else if (next == View.ORBIT && view != View.ORBIT) {
            orbit.position(
                    camera.position().x(),
                    camera.position().y(),
                    camera.position().z(),
                    canoe.x,
                    .55f + hull.heave * .35f,
                    canoe.z);
        }
        if (next != View.ORBIT && !boarded) {
            boarded = true;
            nearShadow.invalidateMerged();
        }
        looking = false;
        lookFinger = -1;
        orbitZoomFactor = 1f;
        lookYaw = lookPitch = 0;
        chase.reset();
        view = next;
        orbit.enabled(!mainMenu && !settingsOpen && next == View.ORBIT);
        hud.requestCompose();
    }

    private boolean pressed(Key a, Key b) {
        return !mainMenu && !settingsOpen && (fdx.input().isKeyPressed(a) || fdx.input().isKeyPressed(b));
    }

    private void navigate(float dt) {
        UiJoystickState movement = touchControls.movement();
        float drive =
                Math.clamp(
                        movement.y()
                                + (pressed(Key.W, Key.UP) ? 1 : 0)
                                - (pressed(Key.S, Key.DOWN) ? 1 : 0),
                        -1,
                        1);
        float steer =
                Math.clamp(
                        movement.x()
                                + (pressed(Key.D, Key.RIGHT) ? 1 : 0)
                                - (pressed(Key.A, Key.LEFT) ? 1 : 0),
                        -1,
                        1);
        float oldX = canoe.x, oldZ = canoe.z;
        boolean helm = benchmark == null && flight == null && !walking;
        boolean hurry = sprint.down() || pressed(Key.SHIFT_LEFT, Key.SHIFT_RIGHT);
        if (!frozen && !suspended) {
            if (helm && view == View.ORBIT && !boarded && (drive != 0 || steer != 0)) {
                changeView(View.CHASE);
                if (!boarded) drive = steer = 0;
            }
            canoe.update(dt, helm ? drive : 0, helm ? -steer : 0, helm && hurry, lake);
        }
        hull.update(elapsed, frozen || suspended ? 0 : dt, canoe, lake);
        paddle.update(canoe, hull, elapsed, boarded, lake);
        if (benchmark != null) {
            benchmark.position(camera);
            return;
        }
        if (flight != null) {
            flight.update(suspended ? 0 : dt);
            return;
        }
        if (walking) {
            walker.update(camera, frozen || suspended ? 0 : dt, drive, steer, hurry);
            return;
        }
        if (view == View.ORBIT) {
            if (boarded && (canoe.x != oldX || canoe.z != oldZ))
                orbit.target(canoe.x, .55f + hull.heave * .35f, canoe.z);
            float radius = 0;
            if (orbitZoomFactor != 1f) {
                double x = camera.position().x() - (boarded ? canoe.x : -.85f);
                double y = camera.position().y() - (boarded ? .55f + hull.heave * .35f : 2.16f);
                double z = camera.position().z() - (boarded ? canoe.z : -6f);
                radius = (float) Math.sqrt(x * x + y * y + z * z) * orbitZoomFactor;
                orbitZoomFactor = 1f;
            }
            orbit.update(dt);
            if (radius > 0) orbit.radius(radius);
            float y =
                    Math.max(
                            .36f, lake.height(camera.position().x(), camera.position().z()) + .32f);
            if (camera.position().y() < y)
                camera.position(camera.position().x(), y, camera.position().z()).update();
            return;
        }
        float sn = (float) Math.sin(canoe.yaw), cs = (float) Math.cos(canoe.yaw);
        boolean bow = view == View.BOW;
        float aimX = (float) Math.sin(canoe.yaw + lookYaw),
                aimZ = (float) Math.cos(canoe.yaw + lookYaw);
        if (bow) {
            // A passenger sits forward of the paddler. Looking aft keeps the face
            // and both hands on the far side of the camera's near plane.
            float x = canoe.x + sn * .32f,
                    z = canoe.z + cs * .32f,
                    y = 1.29f + hull.heave + .32f * hull.trim;
            camera.position(x, y, z)
                    .up(0, 1, 0)
                    .lookAt(
                            x + aimX * 9,
                            y - .25f + 3.73f * hull.trim + (float) Math.tan(-lookPitch) * 9,
                            z + aimZ * 9)
                    .update();
            return;
        }
        chase.follow(camera, lake, dt, canoe.x, .80f + hull.heave * .35f, canoe.z,
                aimX, aimZ, .3f + lookPitch, chaseRange);
    }

    private OffscreenTarget target(
            GraphicsDevice device, TextureFormat format, TextureFilter filter) {
        return own(new OffscreenTarget(device, format, TextureFormat.DEPTH32_FLOAT, 1, filter))
                .clearColor(1, 1, 1, 1);
    }

    // Start with cached static depth. Moving fragments merge their depths into this same map,
    // so the sun filter reads a single texture per tap even over moving silhouettes.
    private RenderPass beginMovingShadows(GraphicsFrame frame) {
        var pass = shadows.begin(frame, true);
        try {
            if (seedMovingShadows == null) {
                var device = fdx.graphics().main().device();
                String vertical =
                        shadows.origin() == TextureOrigin.BOTTOM_LEFT ? "corner.y" : "1.-corner.y";
                var program =
                        own(
                                device.createShaderModule(
                                        ShaderModuleDescriptor.wgsl(
                                                "Seed moving shadows",
                                                """
                                                @group(0) @binding(0) var fixedMap:texture_2d<f32>;
                                                @group(0) @binding(1) var fixedSampler:sampler;
                                                struct Pixel { @builtin(position) clip:vec4f, @location(0) uv:vec2f };
                                                @vertex fn vertexMain(@builtin(vertex_index) i:u32)->Pixel {
                                                    let corner=vec2f(f32((i<<1u)&2u),f32(i&2u));
                                                    var p:Pixel;p.clip=vec4f(corner*2.-1.,0.,1.);
                                                    p.uv=vec2f(.5+.5*corner.x,%s);return p;
                                                }
                                                @fragment fn fragmentMain(p:Pixel)->@location(0) vec4f {
                                                    return textureSampleLevel(fixedMap,fixedSampler,p.uv,0.);
                                                }
                                                """
                                                        .replace("%s", vertical))));
                seedMovingShadows =
                        own(
                                device.createRenderPipeline(
                                        RenderPipelineDescriptor.shader(
                                                        program, TextureFormat.RGBA8_UNORM)
                                                .renderTargetLayout(
                                                        pass.compatibility().targetLayout())
                                                .colorTargets(
                                                        ColorTargetState.opaque(
                                                                TextureFormat.RGBA8_UNORM))
                                                .sampledTextureCount(1)
                                                .depthTestEnabled(false)
                                                .depthWriteEnabled(false)));
            }
            pass.setPipeline(seedMovingShadows);
            pass.setTexture(0, distantShadows.color());
            pass.draw(3, 1, 0, 0);
            return pass;
        } catch (RuntimeException | Error error) {
            pass.end();
            throw error;
        }
    }

    // The two static cascades share a colour atlas. Clear only the tile being rebuilt.
    private RenderPass beginShadowTile(GraphicsFrame frame, boolean local) {
        if (shadowTilePass == null) {
            shadowTilePass =
                    new RenderPassDescriptor()
                            .label("Static shadow tile")
                            .colorAttachments(
                                    RenderPassColorAttachment.of(
                                            distantShadows.color().view(),
                                            LoadOp.load(),
                                            StoreOp.store()))
                            .depthStencilAttachment(
                                    RenderPassDepthStencilAttachment.of(
                                            distantShadows.depth().view(),
                                            LoadOp.clear(
                                                    ClipDepthRange.getDefault().depthClearValue(),
                                                    0,
                                                    0,
                                                    0),
                                            StoreOp.store(),
                                            LoadOp.load(),
                                            StoreOp.store()));
        }
        var pass = frame.commandEncoder().beginRenderPass(shadowTilePass);
        try {
            if (clearShadowTile == null) {
                var device = fdx.graphics().main().device();
                var clearShadowShader =
                        own(
                                device.createShaderModule(
                                        ShaderModuleDescriptor.wgsl(
                                                "Clear shadow tile",
                                                """
                                                @vertex fn vertexMain(@builtin(vertex_index) i:u32)->@builtin(position) vec4f {
                                                    return vec4f(f32((i<<1u)&2u)*2.-1.,f32(i&2u)*2.-1.,0.,1.);
                                                }
                                                @fragment fn fragmentMain()->@location(0) vec4f { return vec4f(1.); }
                                                """)));
                clearShadowTile =
                        own(
                                device.createRenderPipeline(
                                        RenderPipelineDescriptor.shader(
                                                        clearShadowShader,
                                                        TextureFormat.RGBA8_UNORM)
                                                .renderTargetLayout(
                                                        pass.compatibility().targetLayout())
                                                .colorTargets(
                                                        ColorTargetState.opaque(
                                                                TextureFormat.RGBA8_UNORM))
                                                .depthTestEnabled(false)
                                                .depthWriteEnabled(false)));
            }
            pass.setViewport(local ? SHADOW_SIZE : 0, 0, SHADOW_SIZE, SHADOW_SIZE);
            pass.setPipeline(clearShadowTile);
            pass.draw(3, 1, 0, 0);
            return pass;
        } catch (RuntimeException | Error error) {
            pass.end();
            throw error;
        }
    }

    // Full-resolution tangent normals and roughness, followed by two half-width AO panels.
    private boolean loadShoreMaterial(GraphicsDevice device, long deadline) {
        String name = "terrain/shore-materials.jpg";
        var packed = openingImages.get(name).get();
        int width = packed.width(), height = packed.height() * 4 / 5;
        ByteBuffer rgba = packed.rgba();
        for (; channelRow < height; channelRow++) {
            if ((channelRow & 15) == 0 && System.nanoTime() >= deadline) return false;
            int y = channelRow;
            int row = (height + (y / 2) % (height / 4)) * width + (y >= height / 2 ? width / 2 : 0);
            for (int x = 0; x < width; x++)
                rgba.put(4 * (y * width + x) + 3, rgba.get(4 * (row + x / 2)));
        }
        rgba.limit(4 * width * height);
        materialDetail = upload(device, name, new ImageData(width, height, rgba), false, false, false);
        releaseImage(name);
        return true;
    }

    private Texture lightmap(GraphicsDevice device, String name) {
        var image = openingImage(name);
        var light = own(device.createTexture(TextureDescriptor.rgba8(name, image.width(), image.height())
                .filters(TextureFilter.LINEAR, TextureFilter.LINEAR, TextureMipmapFilter.NEAREST)));
        device.writeTexture(light, image.rgba());
        return light;
    }

    private Texture load(
            GraphicsDevice device, String name, boolean tile, boolean alpha, boolean srgb) {
        var image = openingImage(name);
        return upload(device, name, image, tile, alpha, srgb);
    }

    private Texture upload(
            GraphicsDevice device,
            String name,
            ImageData image,
            boolean tile,
            boolean alpha,
            boolean srgb) {
        // Only large, UV-filtered material maps. Preserve exact texels in light,
        // animation, lookup and impostor atlases. Pack geology's alpha before filtering.
        if (mobile && (srgb || name.equals("terrain/shore-materials.jpg")) && image.width() >= 3072) {
            image = new ImageData(image.width() / 2, image.height() / 2,
                    TextureMipmaps.halfRgba8(image.rgba(), image.width(), image.height(), srgb, alpha));
        }
        var descriptor = TextureDescriptor.rgba8(name, image.width(), image.height())
                .wrap(tile ? TextureWrap.REPEAT : TextureWrap.CLAMP_TO_EDGE);
        int levels = TextureMipmaps.levelCount(image.width(), image.height());
        if (levels == 1 || !device.capabilities().supports(GraphicsFeature.TEXTURE_MIP_LEVELS)) {
            Texture result = own(device.createTexture(descriptor));
            device.writeTexture(result, image.rgba());
            return result;
        }
        descriptor.mipLevelCount(levels).filters(TextureFilter.LINEAR, TextureFilter.LINEAR, TextureMipmapFilter.LINEAR);
        if (materialMips != null) return own(materialMips.upload(fdx.graphics().main().currentFrame(),
                descriptor, image.rgba(), srgb, alpha));
        var chain = TextureMipmaps.rgba8(image.rgba(), image.width(), image.height(), srgb, alpha);
        Texture result = own(device.createTexture(descriptor));
        device.writeTextureMipLevels(result, chain);
        return result;
    }

    private <T extends Disposable> T own(T resource) {
        owned.add(resource);
        return resource;
    }

    private void release(Disposable resource) {
        if (resource != null && owned.remove(resource)) resource.dispose();
    }

    @Override
    public void render() {
        GraphicsFrame frame = fdx.graphics().main().currentFrame();
        if (materialMips != null) materialMips.releaseStaging();
        int width = frame.width(), height = frame.height();
        if (width <= 0 || height <= 0) return;
        float dt = Math.min(.15f, Math.max(0, fdx.app().deltaTime()));
        var display = fdx.displays().main();
        int logicalWidth = Math.max(1, display.width()), logicalHeight = Math.max(1, display.height());
        if (outputWidth != width || outputHeight != height || displayWidth != logicalWidth || displayHeight != logicalHeight) {
            outputWidth = width;
            outputHeight = height;
            displayWidth = logicalWidth;
            displayHeight = logicalHeight;
            sceneViewport.update(logicalWidth, logicalHeight, width, height);
            if (mobile) {
                // Fractional browser scaling can round a live viewport up and back by one CSS pixel.
                if (Math.abs(hudViewport.screenWidth() - logicalWidth) > 1
                        || Math.abs(hudViewport.screenHeight() - logicalHeight) > 1) clearTouch();
                boolean compact = logicalWidth < HUD_MIN_WIDTH || logicalHeight < HUD_MIN_HEIGHT;
                hudViewport.update(compact ? HUD_COMPACT : HUD_PIXELS, logicalWidth, logicalHeight);
                hud.uiScale(hudViewport.scaleX());
            }
            hud.requestCompose();
        }
        graphicsSettings.saveChanges();
        if (!ready) {
            boolean first = loadingStep == -1;
            if (first) loadOpening(fdx.graphics().main().device(), frame);
            drawOpening(frame, dt);
            var backdrop = frame.commandEncoder().beginRenderPass(mainPass.colorLoadOp(LoadOp.clear(.046f, .096f, .104f, 1))
                    .colorAttachment(frame.colorAttachment()));
            backdrop.end();
            hud.update(dt);
            hud.render();
            if (!first) loadOpening(fdx.graphics().main().device(), frame);
            return;
        }
        advanceBenchmark(frame);
        graphicsSettings.measureFrame();
        updateWireframe();
        parallax.advanceIfNeeded();
        ridge.advanceIfNeeded();
        var requested = graphicsSettings.relief();
        if (preparingRelief(requested)) requested = activeRelief;
        if (activeRelief != requested) {
            activeRelief = requested;
            mainBank.invalidate();
            mirrorBank.invalidate();
            reflectedAt = Double.NEGATIVE_INFINITY;
            if (!usesScreenRelief()) {
                mainRelief.dispose();
                reflectedRelief.dispose();
            }
            hud.requestCompose();
        }
        if (openingTarget != null) {
            // The last preview command buffer was submitted on the preceding frame.
            if (checkpoint != null) checkpoint.accept("Rendering scene at " + width + "x" + height
                    + " with " + graphicsSettings.relief() + " relief");
            release(openingPipeline);
            release(openingShader);
            release(openingTarget);
            release(openingSky);
            release(openingLand);
            openingPipeline = null;
            openingShader = null;
            openingParameters = null;
            openingTarget = null;
            openingSky = openingLand = null;
        }
        if (benchmark == null && morningImage != null) finishMorning(fdx.graphics().main().device());
        var quality = graphicsSettings.quality();
        boolean full = quality == GraphicsSettings.Quality.FULL;
        boolean economical = quality == GraphicsSettings.Quality.PERFORMANCE;
        bankScale = full ? 1 : economical ? .55f : .8f;
        int sceneWidth = graphicsSettings.scenePixels(width);
        int sceneHeight = graphicsSettings.scenePixels(height);
        float cloudDivisor = Math.max(full ? 2.65f : economical ? 5.5f : 3.8f,
                Math.max(sceneWidth, sceneHeight) / (full ? 784f : economical ? 320f : 512f));
        // Preserve the main chart's angular texel density across the wider guard band.
        cloudWidth = Math.max(1, (int) Math.ceil(sceneWidth * (CloudSky.OVERSCAN / 1.04f) / cloudDivisor));
        cloudHeight = Math.max(5, (int) Math.ceil(sceneHeight * (CloudSky.OVERSCAN / 1.04f) / cloudDivisor));
        // Keep real branches until a Full-quality crown fits the captured
        // image more closely. Other vegetation and terrain use their own LODs.
        float branchScale = full ? 1.4f : economical ? .64f : 1;
        parameters.setFloat4(atmosphere, on(FOG) ? 1 : 0, on(BOUNCE) ? 1 : 0, cloudWidth, cloudHeight);
        float detail = economical ? .5f : 1f;
        if (!full && !economical)
            detail = sceneBudget.scale(sceneWidth, sceneHeight, frozen || suspended || wireActive ? 0 : dt);
        float sceneStep = benchmark == null ? dt : benchmark.sceneStep();
        if (benchmark != null) elapsed = benchmark.sceneTime();
        else if (!frozen && !suspended) elapsed += dt;
        float designFov = benchmark != null || walking ? 68 : view == View.ORBIT ? 44 : 64;
        float fov = sceneViewport.verticalFieldOfView(designFov);
        double halfFov = Math.tan(Math.toRadians(fov) * .5);
        if (benchmark == null && !walking && view == View.BOW && bowZoom != 1) {
            halfFov *= bowZoom;
            fov = (float) Math.toDegrees(2 * Math.atan(halfFov));
        }
        camera.viewport(sceneViewport).fieldOfView(fov);
        // There is no previous LOD to blend on the first frame. Starting at full
        // detail would invalidate both scenery captures throughout the initial fade.
        if (focalPixels == 0) geometryScale = detail;
        else geometryScale += (detail - geometryScale) * Math.min(1, dt * 2);
        canopy.advance(dt);
        float targetFocal = (float) (.5 * sceneHeight / halfFov) * geometryScale;
        // Zoom and view changes may be instantaneous. Give the geometry time to cross-fade.
        float ratio = (float) Math.exp(1.8 * Math.min(dt, 1. / 30));
        focalPixels = focalPixels > 0 ? Math.clamp(targetFocal, focalPixels / ratio, focalPixels * ratio) : targetFocal;
        if (benchmark == null) {
            nightfall = night ? 1 : 0;
            snowCover = winter ? 1 : 0;
        }
        updateSun(dt);
        applySceneFeatures();
        navigate(sceneStep);
        boolean byDoor = benchmark == null && walking && flight == null && on(BUILDINGS) && walker.nearDoor();
        if (nearDoor != byDoor) {
            nearDoor = byDoor;
            hud.requestCompose();
        }
        if (benchmark == null && !frozen && !suspended && walker.swing(dt, walking && flight == null)) {
            shadowedBeam = false;
            // Keep the close shadow in sync during motion. Rebuild the large
            // terrain caches once, at the end of the swing.
            freightReady = false;
            if (walker.doorAngle() == 0 || walker.doorAngle() == Math.PI * .5) {
                mainBank.invalidate();
                mirrorBank.invalidate();
                reflectedAt = Double.NEGATIVE_INFINITY;
                nearShadow.invalidate();
            }
        }
        // From a stationary orbit, reuse the entire opaque shore at native
        // scene resolution. Rendering nearby trees live costs more than the
        // full capture even when the distant layer uses a smaller target.
        if (localOrbit()) bankScale = 1;
        enclosed = firstPerson() && on(BUILDINGS)
                && Warehouse.behindBaffle(camera.position().x(), camera.position().y(), camera.position().z());
        boolean nearbyRidge = !wireActive && activeRelief == GraphicsSettings.Relief.SILHOUETTE && on(LAND) && pebbleRidge.nearby(camera);
        if (nearbyRidge != traceRidge) {
            traceRidge = nearbyRidge;
            mainBank.invalidate();
            mirrorBank.invalidate();
            reflectedAt = Double.NEGATIVE_INFINITY;
        }
        var device = fdx.graphics().main().device();
        if (traceRidge && ridgeHeights == null) buildRidgeHeightMap(frame, device);
        if (canoe.simulateWake) {
            contacts.update(elapsed, frozen || suspended ? 0 : sceneStep, canoe, paddle, boarded, lake,
                    camera.position().x(), camera.position().y(), camera.position().z());
            canoe.wake.upload(device, wakeMap);
            contacts.upload(device);
        }
        if (wildlife.airborne || wildlife.fish) {
            wildlife.update(elapsed, frozen || suspended ? 0 : sceneStep, canoe, lake);
            wildlife.upload(device, camera, focalPixels);
        }
        if (on(ANIMALS)) {
            if (benchmark == null) mammals.update(frozen || suspended ? 0 : dt, canoe, lake);
            var herd = benchmark == null ? mammals : benchmark.herd(canoe, lake);
            mammals.upload(device, camera, focalPixels, herd);
            mammals.writePoses(parameters, herd, camera, lake, (float) elapsed);
        } else {
            mammals.writePoses(parameters, null, camera, lake, (float) elapsed);
        }
        boolean followCamera = benchmark != null || flight != null || walking || view == View.ORBIT;
        float cx = followCamera ? camera.position().x() : canoe.x;
        distantBoat = boatMesh.distant(camera, focalPixels, canoe.x, hull.heave, canoe.z, 1, distantBoat);
        if (crewMesh != null) distantCrew = crewMesh.distant(camera, focalPixels, canoe.x, hull.heave + .8, canoe.z, 1, distantCrew);
        float cz = followCamera ? camera.position().z() : canoe.z;
        var floorUpdate = forest.updateFloor(lake, camera);
        if (floorUpdate != ForestStands.FloorUpdate.NONE) {
            if (floorUpdate.shadows()) nearShadow.invalidate();
            // Keep the previous overhead projection for the shadow rebuild frame.
            // Opening and invalidated lighting still require an immediate first map.
            if (floorUpdate.overhead()) canopy.dirty = true;
            if (mainBank.local) mainBank.invalidate();
            if (mirrorBank.local) mirrorBank.invalidate();
        }
        if (nearShadow.follow(cx, cz, 12)) {
            nearY = (float) Math.max(0., lake.floorHeight(nearShadow.centerX(), nearShadow.centerY()));
        }
        // Leave a few metres to schedule a basin refresh between local tile updates.
        float farRange = nearShadow.staticReady() ? 104 : 112;
        if (farShadow.follow(cx, cz, farRange)) {
            farY = (float) Math.max(0., lake.floorHeight(farShadow.centerX(), farShadow.centerY()));
        }
        var observer = camera.position();
        double aboveLake = !wireActive && !enclosed && on(LAKE)
                ? LakeWaves.clearance(observer.x(), observer.y(), observer.z(), elapsed, lake,
                        canoe.simulateWake ? canoe.wake : null) : Double.POSITIVE_INFINITY;
        immersion = LakeWaves.immersion(aboveLake);
        float waveRangeSquared = on(LAKE) && observer.y() > LakeWaves.SURFACE_BOUND
                ? LakeSurface.displacedRadiusSquared(observer.y(), economical) : -1;
        parameters.setFloat4(vegetation, snowCover, branchScale, immersion, waveRangeSquared);
        // Trade empty foreground for depth precision, including over valleys
        // below the summits. Reserve 64 m above the terrain for trees and buildings.
        underwater = immersion == 1;
        final float headroom = 64, maxNear = 64, safetyFactor = 16;
        float limit = Math.min(observer.y(), headroom + safetyFactor * maxNear);
        groundClearance = limit > headroom ? Math.max(0, mountains.clearance(camera, limit) - headroom) : 0;
        // Approach the short near plane before a descending ray can clip
        // through the wave and expose the unlit bottom in front of it.
        float near = Math.max(Math.clamp((float) aboveLake * .42f, .076f, .18f), groundClearance / safetyFactor);
        float far = underwater ? 96 : 22000;
        if (underwater) near = .045f;
        else if (groundClearance == 0 && on(LAND)) {
            // At ground level the bank or a floor can reach the near plane
            // well before a low camera reaches the surface of the lake.
            double clearance = lake.cameraClearance(observer.x(), observer.y(), observer.z());
            near = (float) Math.min(near, Math.max(.036, clearance * .39));
        }
        if (on(BOAT)) {
            float clearance = canoe.cameraClearance(observer.x(), observer.y(), observer.z(), hull);
            near = Math.min(near, Math.max(.036f, clearance * .39f));
        }
        if (on(BUILDINGS) && groundClearance == 0) {
            // The ground clearance misses the tabletop and the narrow
            // aisles. The fitting cells bound small parts more tightly than the walls.
            float clearance = fittings.clearance(camera, .5f);
            near = Math.min(near, Math.max(.036f, clearance * .39f));
        }
        if (camera.near() != near || camera.far() != far) camera.nearFar(near, far).update();
        // Starting a flight below a wave or inside still needs the sky
        // texture for the first lighting pass and the refracted sky.
        if (on(SKY) && (!clouds.hasEnvironment() || !wireActive && !enclosed && !underwater)) clouds.update(
                frame,
                cloudDensity,
                morning,
                on(CLOUDS) && skyCoverage > 0,
                on(SUN),
                elapsed,
                camera.position().x(),
                camera.position().y(),
                camera.position().z());
        camera.combined().copyValues(matrix, 0);
        cabinScissor = !wireActive && firstPerson() && on(BUILDINGS)
                && cabinView.update(camera, matrix, sceneWidth, sceneHeight);
        boolean outsideVisible = !enclosed && !(cabinScissor && cabinView.empty());
        float exposure = on(BUILDINGS) ? Warehouse.exposure(observer.x(), observer.y(), observer.z()) : .94f;
        // Adapt to moonlight outside. The exposure of the lit rooms and the
        // geometric threshold used for floor reflections stay independent.
        float outdoors = Math.clamp((2.6f - exposure) / 1.66f, 0, 1);
        float adapted = exposure + 1.39f * nightfall * nightfall * nightfall * outdoors;
        effects.exposure(wireActive ? 1 : adapted).edgeSmoothing(!wireActive && !economical)
                .bloom(.9f, wireActive || economical || !on(BLOOM) ? 0 : .095f);
        effects.resize(sceneWidth, sceneHeight);
        radiance.resize(sceneWidth, sceneHeight);
        // Rough water filters reflected radiance. Keep the surface, normal and sun highlight
        // native.
        float mirrorScale = full ? .75f : economical
                ? Math.min(.45f, Math.min(800f / sceneWidth, 450f / sceneHeight))
                : Math.min(.65f, Math.min(1280f / sceneWidth, 720f / sceneHeight));
        lakeInView = outsideVisible && on(LAKE) && waterMesh.prepare(device, camera, economical);
        blendShore = lakeInView && on(MOUNTAINS) && on(BED) && !underwater && waterMesh.nearBank()
                && (on(LAND) || BeachSurf.nearSand(observer.x(), observer.y(), observer.z()));
        lakeMirror = underwater || !on(MIRROR) ? 0 : economical ? ReflectionBudget.lakeWeight(observer.y(), camera.direction().y()) : 1;
        parameters.setFloat4(debugLake, wildlife.fish ? 1 : 0, lakeMirror,
                canoe.simulateWake ? 1 : 0, blendShore ? 2 : lakebed() ? 1 : 0);
        boolean reflect = !wireActive && lakeInView && lakeMirror > 0;
        if (reflect) mirror.resize(
                Math.max(1, Math.round(radiance.width() * mirrorScale)),
                Math.max(1, Math.round(radiance.height() * mirrorScale)));
        updateSwash(frame, economical);
        if (!wireActive) drawLightingAndFish(frame, economical, sceneWidth, sceneHeight);
        if (outsideVisible && on(MOUNTAINS)) forest.basin.update(camera.position().x(), camera.position().y(), camera.position().z());
        boolean canCache = outsideVisible && Backdrop.canReuseShore(immersion, localOrbit())
                && radiance.color().format() == TextureFormat.RGBA16_FLOAT;
        // Keep the same foliage batches when crossing the travel limit, and draw
        // both layers together on frames that would immediately lose their cache.
        boolean cacheScenery = !wireActive && canCache && (bankScale < 1 || !mainBank.movingBeyondCapture(camera, radiance.height(), localOrbit()));
        boolean mainForestUpdated = outsideVisible && forest.prepareView(device, camera, false, focalPixels, branchScale, false,
                canCache ? Backdrop.liveCanopyRadius(focalPixels, Math.max(1, Math.round(radiance.height() * bankScale))) : 0, mainBank, underwater);
        boolean mainCapture = !wireActive && outsideVisible && !underwater && prepareBackdrop(frame, radiance, MAIN, cacheScenery);
        float nextMirrorScale = full ? 1 : reflectionBudget.update(frozen || suspended || wireActive ? 0 : dt, sceneBudget);
        // The lake is seen only through the openings. Shrink the reflected
        // viewport progressively, retaining the target to avoid reallocations.
        if (benchmark == null && walking && flight == null) nextMirrorScale *= 1 - .29f * (exposure - .94f);
        // March this frame's water rays through the last wide capture in its own coordinates.
        // Give the primary view its capture frame. A valid reflected depth image can
        // cover another display interval without moving the reflection on the waves.
        double mirrorAge = economical
                ? ReflectionBudget.lakeLifetime(dt, cacheScenery && !mainCapture ? mainBank.secondsToRefresh(elapsed) : 0)
                : mainCapture ? .052 : 1. / 30;
        // After simultaneous refreshes, bring the next reflection forward into a
        // free frame. Never extend its lifetime or weaken the coverage test.
        boolean reuseMirror = reflect && elapsed >= reflectedAt && elapsed - reflectedAt < mirrorAge
                && elapsed - lastStrike > 1 && reflectedMorning == morning
                && mirrorHistory.matchesRays(camera, mirror.width(), mirror.height(), mirror.origin(), mirror.revision())
                && mirrorCoversCamera(staggerMirror && !mainCapture);
        if (reflect && !reuseMirror) {
            Camera source = camera;
            float mainFocalPixels = focalPixels;
            mirrorHistory.invalidate();
            lakePlane.update(source, MIRROR_SCALE);
            // The shaders mirror geometry. Reprojection instead takes original world positions.
            var clip = lakePlane.worldToClip();
            var eye = lakePlane.eye();
            parameters.setFloat4(captureX, clip.get(0, 0), clip.get(0, 1), clip.get(0, 2), eye.x());
            parameters.setFloat4(captureY, clip.get(1, 0), clip.get(1, 1), clip.get(1, 2), eye.y());
            parameters.setFloat4(captureW, clip.get(3, 0), clip.get(3, 1), clip.get(3, 2), eye.z());
            camera = lakePlane.camera();
            try {
                reflectionScale = nextMirrorScale;
                camera.combined().copyValues(matrix, 0);
                focalPixels *= MIRROR_SCALE * mirror.height() / radiance.height();
                forest.prepareView(device, camera, true, focalPixels, branchScale, mainForestUpdated,
                        canCache ? Backdrop.liveCanopyRadius(focalPixels, Math.max(1, Math.round(mirror.height() * bankScale))) : 0,
                        mirrorBank, false);
                boolean cacheMirror = cacheScenery && (bankScale < 1
                        || !mirrorBank.movingBeyondCapture(camera, mirror.height(), localOrbit()));
                prepareBackdrop(frame, mirror, REFLECTION, cacheMirror);
                drawView(frame, mirror, REFLECTION, cacheMirror);
                mirrorHistory.publish(source, camera, mirror.width(), mirror.height(), mirror.origin(), mirror.revision());
                reflectedAt = elapsed;
                reflectedMorning = morning;
                staggerMirror = cacheScenery && mainCapture;
            } finally {
                focalPixels = mainFocalPixels;
                camera = source;
                camera.combined().copyValues(matrix, 0);
            }
        }
        boolean nearby = !wireActive && !economical && on(BUILDINGS) && warehouse.hasSurfaceWithin(camera, false, 24);
        // With standard alpha blending the wash would mix coverage into the
        // signed distances used by the screen-space contact pass.
        boolean shoreDetail = full && !wireActive && on(MOUNTAINS) && (!blendShore || completePipelineState)
                && lake.nearNorthShore(observer.x(), observer.y(), observer.z());
        screenContacts = (nearby || shoreDetail) && radiance.color().format() == TextureFormat.RGBA16_FLOAT;
        floorWeight = nearby && !enclosed && on(MIRROR) && Warehouse.inside(observer.x(), observer.z())
                ? Math.clamp((exposure - .94f) * .7f, 0, 1) : 0;
        if (floorWeight > 0) {
            // Cull against the reflected frustum. The shader reflects the
            // vertices about the slab so the original camera matrix stays live.
            var forward = camera.direction();
            var up = camera.up();
            floorCamera.viewport(camera.viewportWidth(), camera.viewportHeight()).fieldOfView(camera.fieldOfView())
                    .position(observer.x(), 2 * Warehouse.FLOOR - observer.y(), observer.z())
                    .direction(forward.x(), -forward.y(), forward.z()).up(up.x(), -up.y(), up.z()).update();
            int divisor = full ? 5 : 6;
            floorMirror.resize(Math.max(1, sceneWidth / divisor), Math.max(1, sceneHeight / divisor));
            draw(floorMirror.begin(frame, true), FLOOR_REFLECTION);
        }
        drawView(frame, radiance, MAIN, cacheScenery);
        if (wireActive && uiVisible && (wireLabelTime -= dt) <= 0) {
            wireLabelTime = .25f;
            fullCount = Integer.toString(wireframe.primaryTriangles());
            reducedCount = Integer.toString(wireframe.reducedTriangles());
            lakeCount = Integer.toString(wireframe.waterTriangles());
            int original = wireframe.originalTerrain(), selected = wireframe.submittedTerrain();
            terrainCount = original == 0 ? "Terrain out of view" : "Terrain   " + selected + " / " + original
                    + "   (" + Math.round(100f * (original - selected) / original) + "% saved)";
            hud.requestCompose();
        }
        if (cacheScenery && reflect && (benchmark != null || flight != null || walking || boarded && Math.abs(canoe.speed) > .5f))
            mirrorBank.staggerTravelAfter(mainBank);
        Texture resolved = screenContacts ? resolveContacts(frame) : mainRelief.color(radiance);
        effects.process(
                frame,
                resolved,
                radiance.origin(),
                radiance.color().format().isSrgb() ? ColorEncoding.SRGB : ColorEncoding.LINEAR);
        RenderPass presentation =
                frame.commandEncoder()
                        .beginRenderPass(mainPass.colorAttachment(frame.colorAttachment()));
        try {
            effects.present(presentation);
        } finally {
            presentation.end();
        }
        hud.update(dt);
        if (uiVisible) hud.render();
        if (checkPixels) {
            inspectPixels(frame, device, resolved, cacheScenery);
            return;
        }
        if (on(BOAT) && crewMesh == null && !crewFailed) streamCrew(device);
        if (exitAfterFrames > 0 && ++frames >= exitAfterFrames) fdx.app().requestExit();
        if (frame.supportsAsyncOffscreenReadback()) {
            boolean eligible = benchmark == null ? !mainMenu && !settingsOpen : benchmark.reviewing() && !benchmark.seekingHerd();
            if (!eligible || suspended || wireActive) pixelMonitor.reset();
            else if (pixelMonitor.due(dt, fdx.logger())) {
                boolean daylight = nightfall == 0 && !enclosed && !underwater && exposure <= 1 && on(SKY) && on(SUN);
                pixelMonitor.sample(frame, device, radiance.color(), effects.color(), daylight,
                        pixelContext(frame, device, cacheScenery), fdx.logger());
            }
        }
    }

    private String pixelContext(GraphicsFrame frame, GraphicsDevice device, boolean cacheScenery) {
        var eye = camera.position();
        var aim = camera.direction();
        String shot = benchmark != null ? benchmark.label() + " " + benchmark.timestamp()
                : flight != null ? "Fly" : walking ? "Walk" : "Canoe";
        return "Cedar Inlet pixel check / " + shot + " / " + device.providerId().value()
                + " / " + graphicsSettings.quality() + " / " + activeRelief
                + "\nFrame " + frame.width() + "x" + frame.height() + " scene " + radiance.width() + "x" + radiance.height()
                + " " + radiance.color().format() + " t=" + (float) elapsed
                + "\nEye " + eye.x() + "," + eye.y() + "," + eye.z() + " aim " + aim.x() + "," + aim.y() + "," + aim.z()
                + "\nBank cache=" + cacheScenery + " relief=" + mainRelief.applied + " contacts=" + screenContacts
                + " shoreBlend=" + blendShore + " disabled=" + graphicsSettings.disabledFeatures()
                + (shaderReportContext == null ? "" : "\n" + shaderReportContext.get());
    }

    private void inspectPixels(GraphicsFrame frame, GraphicsDevice device, Texture resolved, boolean cacheScenery) {
        checkPixels = false;
        String context = pixelContext(frame, device, cacheScenery)
                + "\nWater " + pixelPass(WATER_DEPTH) + " -> " + pixelPass(WATER_PIPELINE)
                + "\nMesh " + pixelPass(CROWN_DEPTH) + " -> " + pixelPass(checkNeedleDepth ? NEEDLE_COLOR : FOLIAGE_PIPELINE)
                + "\nCards " + pixelPass(CARD_PIPELINE);
        var input = fdx.input();
        var display = fdx.displays().main();
        int x = Math.clamp(Math.round(input.pointerX() * (float) radiance.width() / Math.max(1, display.width())),
                0, radiance.width() - 1);
        int y = Math.clamp(Math.round(input.pointerY() * (float) radiance.height() / Math.max(1, display.height())),
                0, radiance.height() - 1);
        cacheBank = cacheScenery;
        boolean diagnosticError;
        try {
            var result = wireActive ? ScenePixelCheck.Result.unavailable("Turn off wireframe and press P again.")
                    : ScenePixelCheck.inspect(device, frame, radiance.color(), resolved, effects.color(),
                            lakeInView, checkWaterDepth, on(TREES), checkNeedleDepth, cacheScenery, x, y,
                            (pass, view) -> draw(pass, MAIN, checkLatePlants, view));
            pixelReport = context + "\n" + result.report();
            pixelNotice = result.status();
            treeNotice = result.treeStatus();
            diagnosticError = result.error();
        } catch (RuntimeException error) {
            diagnosticError = true;
            pixelNotice = "Pixel check failed";
            treeNotice = null;
            String message = error.toString();
            pixelReport = context + "\n" + pixelNotice + " " + message.substring(0, Math.min(400, message.length()));
        } finally {
            cacheBank = false;
        }
        if (diagnosticError) fdx.logger().error("Cedar pixel check / " + pixelNotice);
        fdx.logger().info(pixelReport);
        hud.requestCompose();
    }

    private static String pixelPass(int index) {
        return index + " " + vertexEntry(index) + "/" + fragmentEntry(index);
    }

    // Store wave contact in a small world-aligned field. A moving viewer shifts
    // the old field by whole texels, never by a filtered fraction of a cell.
    private void updateSwash(GraphicsFrame frame, boolean economical) {
        var eye = camera.position();
        double age = elapsed - swashTime;
        if (wireActive || !on(LAKE) || enclosed || Math.abs(eye.y()) > 54
                || (!lakeInView && (age < 0 || age >= BeachSurf.DRY_SECONDS))) {
            swashTime = Double.NEGATIVE_INFINITY;
            parameters.setFloat4(swash, 0, 0, 0, 0);
            return;
        }
        // Looking inland, let the last footprint drain in place without
        // running the wave field or refreshing it with unseen crests.
        if (!lakeInView) {
            parameters.setFloat4(swash, swashX, swashZ, swashSpan, (float) age);
            return;
        }
        int size = economical ? 112 : 160;
        float span = size * .25f;
        if (swashSpan != span || age < 0 || age >= (economical ? 1. / 20 : 1. / 30)) {
            boolean reset = swashSpan != span || age < 0 || age > BeachSurf.DRY_SECONDS;
            float x = (float) Math.floor(eye.x() * 4) * .25f;
            float z = (float) Math.floor(eye.z() * 4) * .25f;
            swashNext.resize(size, size);
            parameters.setFloat4(eyeTime, x, eye.y(), z, (float) elapsed);
            parameters.setFloat4(passInfo, 0, mirror.origin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1, 0, 0);
            parameters.setFloat4(wakeDomain, canoe.wake.originX(), canoe.wake.originZ(),
                    1f / (CanoeWake.SIZE * CanoeWake.CELL), canoe.wake.active() ? 1 + canoe.wake.interpolation() : 0);
            parameters.setFloat4(swash, swashX, swashZ, span, reset ? -1 : (float) age);
            var pass = swashNext.begin(frame, false);
            try {
                pass.setPipeline(pipelines[SWASH_PIPELINE]);
                pass.setParameterBlock(0, 0, parameters);
                pass.setTextureBinding(1, 12, wakeMap);
                pass.setTextureBinding(1, 16, reset ? materials[0] : swashField.color());
                pass.setTextureBinding(1, 20, waterMesh.survey());
                pass.draw(3, 1, 0, 0);
            } finally {
                pass.end();
            }
            var previous = swashField;
            swashField = swashNext;
            swashNext = previous;
            swashTime = elapsed;
            swashX = x;
            swashZ = z;
            swashSpan = span;
        }
        parameters.setFloat4(swash, swashX, swashZ, span, (float) (elapsed - swashTime));
    }

    private Texture resolveContacts(GraphicsFrame frame) {
        contactOutput.resize(radiance.width(), radiance.height());
        var pass = contactOutput.begin(frame, false);
        try {
            pass.setPipeline(pipelines[CONTACT_PIPELINE]);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 0, mainRelief.color(radiance));
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.end();
        }
        return contactOutput.color();
    }

    private RenderPass beginBuildingLight(GraphicsFrame frame) {
        boolean first = buildingLight.resize(BEAM_WIDTH, SUN_ROWS + BEAM_ROWS);
        return buildingLight.begin(frame, first);
    }

    private void relight(GraphicsFrame frame) {
        rawProbes.resize(Warehouse.HALL_GRID.width(), SUN_ROWS);
        var pass = rawProbes.begin(frame, false);
        try {
            pass.setPipeline(pipelines[RELIGHT_PIPELINE]);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 0, sunPaths);
            pass.setTextureBinding(1, 18, freightShadow.color());
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.end();
        }
        pass = beginBuildingLight(frame);
        try {
            CloudSky.setAtlasViewport(pass, buildingLight, 0, rawProbes.width(), SUN_ROWS);
            pass.setPipeline(pipelines[FILTER_PROBES]);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 0, rawProbes.color());
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.end();
        }
    }

    private void drawLightingAndFish(GraphicsFrame frame, boolean economical, int sceneWidth, int sceneHeight) {
        // The static atlas keeps both full-size cascades. Only the frequently
        // merged layer and its depth attachment shrink on the smaller preset.
        int shadowSize = economical ? SHADOW_SIZE / 2 : SHADOW_SIZE;
        if (shadows.resize(shadowSize, shadowSize)) nearShadow.invalidateMerged();
        boolean sunShadows = on(SUN) && on(SHADOWS);
        if (on(BUILDINGS) && sunShadows && !freightReady) {
            freightShadow.resize(SHADOW_SIZE, SHADOW_SIZE);
            draw(freightShadow.begin(frame, true), FREIGHT_SHADOW);
            relight(frame);
            freightReady = true;
        }
        if (sunShadows && !worldReady) {
            draw(worldShadows.begin(frame, true), WORLD_SHADOW);
            worldReady = true;
        }
        boolean refreshedBasin = sunShadows && !farShadow.staticReady();
        if (refreshedBasin) {
            draw(nearShadow.staticReady() ? beginShadowTile(frame, false) : distantShadows.begin(frame, true), BASIN_SHADOW);
            farShadow.publishStatic();
        }
        boolean refreshedShadow = sunShadows && !nearShadow.staticReady();
        if (refreshedShadow) {
            draw(beginShadowTile(frame, true), STATIC_SHADOW);
            nearShadow.publishStatic();
        }
        // Merging a 2048² depth map is bandwidth intensive. The static tile is
        // snapped to world texels, so camera motion alone does not invalidate it.
        if (sunShadows && !enclosed && nearShadow.needsMerge(elapsed, economical ? 1. / 90 : 1. / 120)) {
            nearShadow.invalidateMerged();
            draw(beginMovingShadows(frame), SUN_SHADOW);
            nearShadow.publishMerged(elapsed);
        }
        updateFlashlight(frame, economical);
        // Each survey retains its own projection until its next update.
        boolean needCanopy = (on(SHADOWS) || on(BOUNCE)) && canopy.pending(nearShadow.centerX(), nearShadow.centerY());
        float x = camera.position().x(), z = camera.position().z();
        boolean needBed = localChart.moved(x, z, 6);
        if ((on(SHADOWS) || on(BOUNCE)) && (!canopy.ready || (needCanopy && !refreshedShadow))) {
            canopy.capture(nearShadow.centerX(), nearY, nearShadow.centerY());
            draw(overhead.begin(frame, true), OVERHEAD);
            var irradiancePass = shoreIrradiance.begin(frame, false);
            try {
                irradiancePass.setViewport(canopy.page * CanopySurvey.WIDTH, 0, CanopySurvey.WIDTH, CanopySurvey.HEIGHT);
                irradiancePass.setPipeline(pipelines[IRRADIANCE_PIPELINE]);
                irradiancePass.setParameterBlock(0, 0, parameters);
                irradiancePass.setTextureBinding(1, 24, overhead.color());
                irradiancePass.setTextureBinding(1, 0, mistHabitat);
                irradiancePass.setTextureBinding(1, 2, distantShadows.color());
                irradiancePass.draw(3, 1, 0, 0);
            } finally {
                irradiancePass.end();
            }
        }
        // Defer refraction captures while looking inland. If the near chart
        // moved meanwhile, its first visible frame must not use the old bed.
        boolean surveyLake = lakeInView && lakebed() && camera.position().y() < LakeWaves.BED_RANGE + LakeWaves.SURFACE_BOUND;
        if (!surveyLake && needBed) localChart.ready = false;
        if (surveyLake && localChart.captureLocal(x, camera.position().y(), z, needCanopy || refreshedShadow)) {
            draw(bed.begin(frame, true), LOCAL_BED);
        }
        // The basin bed starts to fade at 640 * .92 metres. Even on a busy
        // frame retain full coverage for the 448 m water detail radius.
        float bedRange = refreshedBasin || refreshedShadow || needCanopy || needBed ? 138 : 124;
        if (surveyLake && (!basinChart.ready || basinChart.moved(x, z, bedRange))) {
            basinChart.capture(Math.round(x / 64) * 64, Math.round(z / 64) * 64);
            draw(basinBed.begin(frame, true), BASIN_BED);
        }
        if (aerialPerspective.resize(Math.max(1024, CloudSky.chartWidth(cloudWidth)),
                512 + CloudSky.chartHeight(cloudHeight + reflectedCloudSize(cloudHeight))))
            airTime = Double.NEGATIVE_INFINITY;
        var airEye = camera.position();
        // The mist chart is world anchored (four metres per near texel) and advects
        // at 0.65 m/s. Looking around only changes the lookup direction. Refresh the
        // directional lighting for translation or wind, including the mirrored eye.
        float travel = Math.abs(airEye.x() - airX) + Math.abs(airEye.z() - airZ)
                + 2 * Math.abs(airEye.y() - airY);
        boolean driftingAir = (on(FOG) || on(SKY) && on(SUN) && on(SHAFTS))
                && (travel > .24f || elapsed - airTime >= .12);
        boolean resetAir = airTime == Double.NEGATIVE_INFINITY || elapsed < airTime || airMorning != morning || airEconomical != economical;
        // Rows 192..239 carry the room probes. Refresh those through twilight
        // without rebuilding the two slow wind-driven mist charts each time.
        updateRoomLighting = Math.abs(airNightfall - nightfall) >= .004f
                || (airNightfall != nightfall && (nightfall == 0 || nightfall == 1));
        if (resetAir || updateRoomLighting || (!enclosed && !underwater && driftingAir)) {
            // The two world-space mist charts advect slowly and do not depend on the eye.
            // Camera movement only invalidates the directional scattering tiles.
            updateAirColumns = resetAir || elapsed - airColumnsAt >= .24;
            draw(aerialPerspective.begin(frame, false), AERIAL_PERSPECTIVE);
            if (updateAirColumns) airColumnsAt = elapsed;
            if (updateAirColumns || updateRoomLighting) airNightfall = nightfall;
            airTime = elapsed;
            airX = airEye.x();
            airY = airEye.y();
            airZ = airEye.z();
            airMorning = morning;
            airEconomical = economical;
        }
        int fishDivisor = economical ? 4 : 2;
        if (!underwater && lakeInView && wildlife.fish) {
            fishView.resize(Math.max(1, sceneWidth / fishDivisor), Math.max(1, sceneHeight / fishDivisor));
            draw(fishView.begin(frame, true), Wildlife.FISH_PASS);
        }
    }

    private boolean mirrorCoversCamera(boolean stagger) {
        float fov = camera.fieldOfView();
        float aspect = camera.viewportWidth() / camera.viewportHeight();
        float height = camera.position().y();
        // The lake always reflects the upper shore, including the wave crossing. The
        // underwater path controls visibility independently of the mean water plane.
        // Reserve half the narrower angular guard for rotation and disturbed water normals.
        double guard = Math.tan(Math.toRadians(fov) * .5) * Math.min(1, aspect) * (.5 / MIRROR_SCALE - .5);
        double clearance = Math.max(0, Math.min(height, mirrorHistory.eyeY()) - 2);
        double travel = Math.max(.22, Math.min(6, clearance * guard));
        double angle = Math.toRadians(Math.min(stagger ? 1 : 6, fov * .12));
        return mirrorHistory.withinMotion(camera, stagger ? travel * .5 : travel, angle)
                && mirrorHistory.coversViewport(camera, 0);
    }

    private boolean on(GraphicsSettings.Feature feature) {
        return graphicsSettings.enabled(feature);
    }

    private boolean lakebed() {
        return on(LAKE) && on(BED) && (on(LAND) || on(MOUNTAINS));
    }

    private void applySceneFeatures() {
        int mask = graphicsSettings.disabledFeatures();
        if (mask == appliedFeatures) return;
        appliedFeatures = mask;
        airTime = Double.NEGATIVE_INFINITY;
        mainBank.invalidate();
        mirrorBank.invalidate();
        reflectedAt = Double.NEGATIVE_INFINITY;
        freightReady = worldReady = localChart.ready = basinChart.ready = false;
        nearShadow.invalidate();
        farShadow.invalidate();
        canopy.invalidate();
        forest.selectLayers(on(TREES), on(LAND), on(MOUNTAINS));
        wildlife.airborne = on(AIR);
        wildlife.fish = on(FISH);
        contacts.bankSpray = on(LAND);
        canoe.simulateWake = on(LAKE) && on(WAKE);
        if (!canoe.simulateWake) {
            canoe.wake.reset();
            contacts.reset();
        }
        parameters.setFloat4(debugLight, on(SKY) ? 1 : 0, on(SKY) && on(CLOUDS) ? 1 : 0,
                on(SHADOWS) ? 1 : 0, on(SKY) && on(SUN) && on(SHAFTS) ? 1 : 0);
        radiance.clearColor(.018f, .025f, .03f, 1);
        mirror.clearColor(.018f, .025f, .03f, 1);
    }

    private Texture environmentSky() {
        return on(SKY) ? clouds.texture() : materials[5];
    }

    private static int reflectedCloudSize(int size) {
        return (size + 1) / 2;
    }

    private boolean localOrbit() {
        return benchmark == null && !boarded && !walking && flight == null && view == View.ORBIT;
    }

    private boolean prepareBackdrop(GraphicsFrame frame, OffscreenTarget target, int mode, boolean cacheScenery) {
        var bank = mode == MAIN ? mainBank : mirrorBank;
        boolean cloudUpdate = on(SKY) && on(CLOUDS) && skyCoverage > 0
                && clouds.updateView(frame, camera, cloudDensity, mode == REFLECTION,
                morning, on(SUN), elapsed, aerialPerspective,
                mode == MAIN ? cloudWidth : reflectedCloudSize(cloudWidth),
                mode == MAIN ? cloudHeight : reflectedCloudSize(cloudHeight),
                512 + (mode == MAIN ? 0 : CloudSky.chartHeight(cloudHeight)),
                graphicsSettings.quality() == GraphicsSettings.Quality.PERFORMANCE);
        if (cloudUpdate) {
            // Only surfaces reached through the cloud layer change when the cloud chart moves.
            // From the shore the distant peaks follow the bank's regular lighting refresh.
            float cloudEye = mode == REFLECTION ? -camera.position().y() : camera.position().y();
            if (cloudEye > 820) bank.invalidate();
        }
        if (cacheScenery && bank.refresh(camera, target, bankScale, focalPixels, elapsed, morning, lastStrike,
                        localOrbit(), mode == REFLECTION, cloudUpdate)) {
            Camera source = camera;
            camera = bank.beginCapture(source);
            try {
                camera.combined().copyValues(matrix, 0);
                drawingBank = true;
                cacheBank = true;
                draw(bank.image.begin(frame, true), mode);
                bank.finishCapture(source);
            } finally {
                drawingBank = false;
                cacheBank = false;
                camera = source;
                camera.combined().copyValues(matrix, 0);
            }
            return true;
        }
        return cloudUpdate;
    }

    private void drawView(GraphicsFrame frame, OffscreenTarget target, int mode, boolean cacheScenery) {
        boolean reflected = mode == REFLECTION;
        boolean full = graphicsSettings.quality() == GraphicsSettings.Quality.FULL;
        boolean interior = walking && flight == null && on(BUILDINGS)
                && Warehouse.inside(camera.position().x(), camera.position().z());
        boolean resolve = !wireActive && usesScreenRelief() && !enclosed
                && (reflected ? full && !interior : full || !interior);
        float pixels = focalPixels * (reflected ? reflectionScale : 1f) / .65f;
        boolean shore = resolve && on(LAND) && shoreGround.hasSurfaceWithin(camera, reflected, pixels * .12f);
        // A moving blade in the depth field can abort a displacement ray on
        // the bank beside it. Resolve the uninterrupted soil first. Keep
        // the original order when crossing the waterline or viewing a cache.
        boolean latePlants = shore && immersion <= 0
                && (reflected || !cabinScissor || !cabinView.empty());
        cacheBank = cacheScenery;
        try {
            var pass = target.begin(frame, true);
            if (checkPixels && !reflected) checkLatePlants = latePlants;
            draw(wireActive && !reflected ? wireframe.begin(pass) : pass, mode, latePlants, null);
            if (resolve) {
                drawScreenRelief(frame, target, reflected, pixels, shore, latePlants);
            } else {
                (reflected ? reflectedRelief : mainRelief).applied = false;
            }
        } finally {
            cacheBank = false;
        }
    }

    private void updateWireframe() {
        wire.advanceIfNeeded();
        boolean active = graphicsSettings.wireframe() && pipelines[WIRE_FILL] != null && pipelines[WIRE_EDGES] != null;
        if (active != wireActive) {
            wireActive = active;
            wireLabelTime = 0;
            mainBank.invalidate();
            mirrorBank.invalidate();
            reflectedAt = Double.NEGATIVE_INFINITY;
            hud.requestCompose();
            if (active) wireframe.configure(pipelines[WIRE_FILL], pipelines[WIRE_EDGES], pipelines[MAIN],
                    pipelines[GRASS_PIPELINE], pipelines[WATER_PIPELINE], pipelines[SEDGE_EDGE_PIPELINE],
                    parameters, surfaceRelief, gaitData, wakeMap, waterMesh.survey());
            else wireframe.releaseEdges();
        }
        if (active) wireframe.prepare(fdx.graphics().main().device());
    }

    // Each optional mode needs both passes. A rejected pass must never make a half-ready
    // pair selectable, even when the player changes modes before the callback arrives.
    private final class OptionalPipelines {
        private final int first;
        private final GraphicsSettings.Relief relief;
        private final ShaderPipelineRequest[] requests = new ShaderPipelineRequest[2];
        private final ShaderPreparedResult[] prepared = new ShaderPreparedResult[2];
        private boolean failed;

        OptionalPipelines(int first, GraphicsSettings.Relief relief) {
            this.first = first;
            this.relief = relief;
        }

        void advanceIfNeeded() {
            boolean selected = relief == null ? graphicsSettings.wireframe() : graphicsSettings.relief() == relief;
            if ((!selected || failed || pipelines[first] != null && pipelines[first + 1] != null)
                    && compiling[first] == null && compiling[first + 1] == null) return;
            for (int slot = 0; slot < requests.length; slot++) {
                int index = first + slot;
                if (failed) {
                    // Cancellation cannot free an in-flight native callback's inputs.
                    var pending = compiling[index];
                    if (pending != null && pending.isDone()) {
                        pending.dispose();
                        compiling[index] = null;
                    }
                    continue;
                }
                var request = requests[slot];
                if (request != null && selected) {
                    var device = fdx.graphics().main().device();
                    // Submit the two large WebGPU programs in sequence. WebGL can link them in parallel.
                    if (browser && first == PARALLAX_PIPELINE && slot == 1 && pipelines[first] == null
                            && device.providerId().value().equals("wgpu")) return;
                    if (device.shaderPreparationCapabilities().equals(ShaderPreparationCapabilities.UNAVAILABLE)) {
                        var module = own(device.createShaderModule(request.sourceDescriptor()));
                        pipelines[index] = own(device.createRenderPipeline(request.pipelineDescriptor(module)));
                    } else {
                        compiling[index] = device.prepareRenderPipeline(request);
                    }
                    requests[slot] = null;
                }
                var operation = compiling[index];
                if (operation == null) continue;
                operation.advanceLoading();
                if (!operation.isDone()) continue;
                try {
                    prepared[slot] = finishCompilation(index);
                } catch (ShaderPipelineException error) {
                    disable(index, error);
                    return;
                }
                hud.requestCompose();
            }
        }

        private void disable(int index, ShaderPipelineException error) {
            failed = true;
            for (int slot = 0; slot < requests.length; slot++) {
                requests[slot] = null;
                if (compiling[first + slot] != null) compiling[first + slot].cancel();
                release(prepared[slot]);
                prepared[slot] = null;
                pipelines[first + slot] = null;
            }
            if (relief == null) graphicsSettings.disableWireframe();
            else graphicsSettings.disableRelief(relief);
            graphicsSettings.saveChanges();
            String name = relief == null ? "Wireframe" : relief.label;
            shaderNotice = name + " unavailable (pass " + index + ")";
            shaderReason = error.reason();
            shaderEntries = error.vertexEntryPoint() + " / " + error.fragmentEntryPoint();
            String report = shaderNotice + "\n" + error.getMessage()
                    + "\nCurrent relief: " + graphicsSettings.relief().label
                    + (shaderReportContext == null ? "" : "\n" + shaderReportContext.get());
            shaderReport = report + (shaderReport == null ? "" : "\n\n" + shaderReport);
            fdx.logger().warn(report);
            hud.requestCompose();
        }

    }

    private void buildRidgeHeightMap(GraphicsFrame frame, GraphicsDevice device) {
        ridgeHeights = own(new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR));
        ridgeHeights.resize(PebbleRidge.MAP_WIDTH, PebbleRidge.MAP_HEIGHT);
        parameters.setFloat4(surfaceRelief, ridgeHeights.width(), ridgeHeights.height(), 0, 0);
        var pass = ridgeHeights.begin(frame, true);
        try {
            pass.setPipeline(pipelines[RIDGE_MAP]);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 6, materials[3]);
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.end();
        }
    }

    private boolean preparingRelief(GraphicsSettings.Relief mode) {
        return (mode == GraphicsSettings.Relief.PARALLAX && (pipelines[PARALLAX_PIPELINE] == null || pipelines[WORLD_PARALLAX] == null))
                || (mode == GraphicsSettings.Relief.SILHOUETTE && (pipelines[RIDGE_PIPELINE] == null || pipelines[RIDGE_MAP] == null));
    }

    private void bindRelief(RenderPass field, int index) {
        field.setPipeline(pipelines[index]);
        field.setParameterBlock(0, 0, parameters);
        field.setTextureBinding(1, 0, materials[0]);
        field.setTextureBinding(1, 6, materials[3]);
        if (index == RELIEF_FIELD) field.setTextureBinding(1, 12, materials[6]);
        field.setTextureBinding(1, 30, aerialPerspective.color());
    }

    private boolean usesScreenRelief() {
        return activeRelief == GraphicsSettings.Relief.SCREEN || activeRelief == GraphicsSettings.Relief.SILHOUETTE;
    }

    private float sceneryFocal(boolean reflected) {
        float focal = reflected ? focalPixels * reflectionScale : focalPixels;
        return drawingBank ? focal * bankScale : focal;
    }

    private void drawScreenRelief(
            GraphicsFrame frame, OffscreenTarget target, boolean reflected, float pixels, boolean shore, boolean latePlants) {
        ReliefView view = reflected ? reflectedRelief : mainRelief;
        float scale = reflected ? reflectionScale : 1f;
        // Use the maximum physical depth in each batch, including the cabin's granite chimney.
        float terrainRadius = pixels * .082f, shoreRadius = pixels * .12f, trunkRadius = ForestStands.barkRange(focalPixels * scale);
        boolean structures = on(BUILDINGS) && buildingsAndDock.hasSurfaceWithin(camera, reflected, terrainRadius);
        boolean woods = on(TREES) && woodland.hasSurfaceWithin(camera, reflected, trunkRadius);
        boolean stands = on(TREES) && forest.hasTrunkWithin(reflected, trunkRadius);
        boolean basin = on(MOUNTAINS) && mountains.hasSurfaceWithin(camera, reflected, terrainRadius);
        view.applied = structures || shore || woods || stands || basin;
        if (!view.applied) return;
        view.resize(fdx.graphics().main().device(), target);
        int width = Math.max(1, Math.round(target.width() * scale)), height = Math.max(1, Math.round(target.height() * scale));
        parameters.setFloat4(surfaceRelief, width, height, 1, traceRidge ? 1 : 0);
        var eye = camera.position();
        RenderPass field = frame.commandEncoder().beginRenderPass(view.fieldPass);
        try {
            CloudSky.setAtlasViewport(field, view.field, 0, width, height);
            if (stands) {
                bindRelief(field, RELIEF_FIELD);
                forest.drawReliefTrunks(field, reflected, trunkRadius);
            }
            if (structures || shore || woods || basin) bindRelief(field, WORLD_RELIEF);
            if (structures) buildingsAndDock.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, terrainRadius, sceneryFocal(reflected));
            if (shore) shoreGround.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, shoreRadius, sceneryFocal(reflected));
            if (woods) woodland.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, trunkRadius, sceneryFocal(reflected));
            if (basin) {
                field.setTextureBinding(1, 0, materials[7]);
                mountains.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, terrainRadius, sceneryFocal(reflected));
            }
        } finally {
            field.end();
        }
        RenderPass resolve = frame.commandEncoder().beginRenderPass(view.resolvePass);
        try {
            resolve.setPipeline(pipelines[RELIEF_RESOLVE]);
            resolve.setParameterBlock(0, 0, parameters);
            resolve.setTextureBinding(1, 0, target.color());
            resolve.setTextureBinding(1, 4, view.field.color());
            resolve.draw(3, 1, 0, 0);
            if (latePlants) drawLatePlants(resolve, reflected);
        } finally {
            resolve.end();
        }
    }

    /** One reusable displacement field per view. The lit depth attachment rejects hidden surfaces. */
    private static final class ReliefView {
        OffscreenTarget field, output;
        RenderPassDescriptor fieldPass, resolvePass;
        Texture sceneDepth;
        boolean applied;

        void resize(GraphicsDevice device, OffscreenTarget source) {
            if (field == null) {
                field = new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR);
                output = new OffscreenTarget(device, source.color().format(), null, 1, TextureFilter.LINEAR);
            }
            boolean resizedField = field.resize(source.width(), source.height());
            boolean resizedOutput = output.resize(source.width(), source.height());
            if (resizedField || resizedOutput || sceneDepth != source.depth()) {
                sceneDepth = source.depth();
                var depth = RenderPassDepthStencilAttachment.of(sceneDepth.view(),
                        LoadOp.load(), StoreOp.store(), LoadOp.load(), StoreOp.store());
                // Keep the same scene depth for the blades, glass and smoke.
                resolvePass = RenderPassDescriptor.color(output.color().view(), LoadOp.clear(0, 0, 0, 0), StoreOp.store())
                        .depthStencilAttachment(depth);
                fieldPass = RenderPassDescriptor.color(field.color().view(), LoadOp.clear(0, 0, 0, 0), StoreOp.store())
                        .depthStencilAttachment(depth);
            }
        }

        Texture color(OffscreenTarget source) {
            return applied ? output.color() : source.color();
        }

        void dispose() {
            if (field != null) field.dispose();
            if (output != null) output.dispose();
            field = output = null;
            fieldPass = resolvePass = null;
            sceneDepth = null;
            applied = false;
        }

    }

    private static String vertexEntry(int index) {
        return switch (index) {
            case SKY_PIPELINE -> "skyVertex";
            case AIR_PIPELINE, IRRADIANCE_PIPELINE -> "airVertex";
            case WATER_DEPTH -> "waterDepthVertex";
            case WATER_PIPELINE -> "waterVertex";
            case FOLIAGE_PIPELINE, CROWN_DEPTH, NEEDLE_COLOR -> "sceneryVertex";
            case CARD_PIPELINE -> "cardVertex";
            case SCENERY_PIPELINE, TRUNK_PIPELINE, PARALLAX_PIPELINE -> "groundVertex";
            case WORLD_SCENERY, WORLD_TRUNK, TERRAIN_PIPELINE, BASIN_PIPELINE, WORLD_PARALLAX -> "worldGroundVertex";
            case WORLD_FOLIAGE -> "worldCrownVertex";
            case WORLD_SURVEY -> "worldSurveyVertex";
            case WORLD_RELIEF -> "worldReliefVertex";
            case BUILDING_DEPTH, WAREHOUSE_PIPELINE, GLASS_PIPELINE, FLOOR_PIPELINE -> "freightVertex";
            case RELIEF_FIELD -> "reliefVertex";
            case SWASH_PIPELINE, BEAM_BOUNCE, FILTER_PROBES, RELIGHT_PIPELINE, CONTACT_PIPELINE, RELIEF_RESOLVE -> "reliefResolveVertex";
            case RIDGE_PIPELINE -> "ridgeVertex";
            case RIDGE_MAP -> "ridgeMapVertex";
            case WIRE_FILL, WIRE_EDGES -> "wireVertex";
            case SEDGE_PIPELINE, WORLD_SEDGE_EDGE -> "worldSedgeVertex";
            case SEDGE_EDGE_PIPELINE -> "sedgeVertex";
            case GRASS_PIPELINE -> "grassVertex";
            default -> "vertexMain";
        };
    }

    private static boolean worldSpace(int index) {
        return switch (index) {
            case WORLD_SCENERY, TERRAIN_PIPELINE, BASIN_PIPELINE, WORLD_TRUNK, WORLD_PARALLAX, WORLD_FOLIAGE,
                    SEDGE_PIPELINE, WORLD_SEDGE_EDGE, WORLD_SURVEY, WORLD_RELIEF, SKY_PIPELINE,
                    BUILDING_DEPTH, WAREHOUSE_PIPELINE, FLOOR_PIPELINE, GLASS_PIPELINE -> true;
            default -> false;
        };
    }

    private static String fragmentEntry(int index) {
        return switch (index) {
            case MAIN -> "movingFragment";
            case SCENERY_PIPELINE -> "propFragment";
            case SKY_PIPELINE -> "skyFragment";
            case AIR_PIPELINE -> "airFragment";
            case IRRADIANCE_PIPELINE -> "irradianceFragment";
            case WATER_DEPTH -> "waterDepthFragment";
            case CROWN_DEPTH -> "crownDepthFragment";
            case CARD_PIPELINE -> "cardFragment";
            case WATER_PIPELINE -> "waterFragment";
            case BUILDING_DEPTH -> "buildingDepthFragment";
            case WAREHOUSE_PIPELINE -> "warehouseFragment";
            case FLOOR_PIPELINE -> "floorFragment";
            case CONTACT_PIPELINE -> "contactFragment";
            case RELIGHT_PIPELINE -> "relightFragment";
            case FILTER_PROBES -> "filterProbesFragment";
            case BEAM_BOUNCE -> "beamBounceFragment";
            case SWASH_PIPELINE -> "swashFragment";
            case GLASS_PIPELINE -> "glassFragment";
            case FOLIAGE_PIPELINE, WORLD_FOLIAGE, NEEDLE_COLOR -> "crownFragment";
            case TRUNK_PIPELINE, WORLD_TRUNK -> "trunkFragment";
            case TERRAIN_PIPELINE -> "terrainFragment";
            case BASIN_PIPELINE -> "basinFragment";
            case SEDGE_PIPELINE -> "sedgeFragment";
            case SEDGE_EDGE_PIPELINE, WORLD_SEDGE_EDGE -> "sedgeEdgeFragment";
            case GRASS_PIPELINE -> "grassFragment";
            case SUN_SHADOW, WORLD_SURVEY -> "surveyFragment";
            case PARALLAX_PIPELINE -> "propParallaxFragment";
            case WORLD_PARALLAX -> "parallaxFragment";
            case RELIEF_FIELD, WORLD_RELIEF -> "reliefField";
            case RELIEF_RESOLVE -> "reliefResolve";
            case RIDGE_PIPELINE -> "ridgeFragment";
            case RIDGE_MAP -> "ridgeMapFragment";
            case WIRE_FILL, WIRE_EDGES -> "wireFragment";
            case SMOKE_PIPELINE -> "mistFragment";
            default -> "fragmentMain";
        };
    }

    private RenderPipelineDescriptor pipelineState(int index, RenderTargetLayout target) {
        TextureFormat color = target.colorFormat(0);
        boolean translucent = index == SMOKE_PIPELINE || index == SEDGE_EDGE_PIPELINE || index == WORLD_SEDGE_EDGE || index == GLASS_PIPELINE;
        var colors = translucent ? ColorTargetState.alpha(color) : ColorTargetState.opaque(color);
        if (index == BUILDING_DEPTH || index == WATER_DEPTH || index == CROWN_DEPTH) colors = ColorTargetState.of(color, null, 0);
        if (index == WATER_PIPELINE && completePipelineState) {
            // Alpha on the underlying terrain is negative eye distance for contact
            // shadows. Blending that value creates a false ridge along the wash.
            var water = BlendState.of(BlendState.alphaBlend().color(), BlendComponent.replace());
            colors = ColorTargetState.of(color, water, ColorWriteMask.ALL);
        } else if (index == WATER_PIPELINE) {
            colors = ColorTargetState.alpha(color);
        }
        var state = new RenderPipelineDescriptor().label("Cedar Inlet pass " + index)
                .vertexEntryPoint(vertexEntry(index)).fragmentEntryPoint(fragmentEntry(index))
                .renderTargetLayout(target)
                .colorTargets(colors)
                .depthTestEnabled(true).depthWriteEnabled(!translucent && index != RELIEF_FIELD && index != WORLD_RELIEF);
        // The cutout prepass owns depth for the mesh needles. Keep the
        // original fragment shader to reject transparent samples that tie
        // another branch at the precision of the depth buffer.
        if (index == NEEDLE_COLOR) {
            state.depthStencilState(DepthStencilState.builder(target.depthStencilFormat())
                    .depthCompare(CompareFunction.EQUAL).depthWriteEnabled(false).build());
        }
        if (worldSpace(index)) state.vertexLayouts(SceneryMesh.VERTICES);
        else if (index == RIDGE_PIPELINE) state.vertexLayouts(PebbleRidge.CORNERS, PebbleRidge.FACES);
        else state.vertexLayouts(SceneryMesh.VERTICES, SceneryMesh.INSTANCES);
        // Only the main eye uses this pipeline. Reflecting Y reverses the winding.
        if ((index == TRUNK_PIPELINE || index == WORLD_TRUNK) && completePipelineState)
            state.primitiveState(PrimitiveState.of(PrimitiveTopology.TRIANGLE_LIST, FrontFace.COUNTER_CLOCKWISE, CullMode.BACK));
        if (index == WIRE_EDGES) state.primitiveTopology(PrimitiveTopology.LINE_LIST).depthWriteEnabled(false);
        return state;
    }

    private String readShader(String name) {
        return fdx.files().internal("shaders/" + name + ".wgsl").readString(StandardCharsets.UTF_8).get();
    }

    private String readShoreStage(String name) {
        return shoreLocations.index(name + ".wgsl", readShader(name));
    }

    private void beginCompilation(GraphicsDevice device) {
        completePipelineState = device.capabilities().supports(GraphicsFeature.COMPLETE_RENDER_PIPELINE_STATE);
        shoreLocations = new ShoreShaders.Locations();
        cloudSource = readShader("cloud-volume");
        shoreSource = ShoreShaders.source(cloudSource, readShader("wind-waves"), readShader("timber"),
                readShoreStage("shore"), readShoreStage("surface-relief"), readShoreStage("warehouse"));
        cloudSource = ShoreShaders.cloudSource(cloudSource, readShader("clouds"));
        boolean webGpu = device.providerId().value().equals("wgpu");
        if (browser) {
            var asset = fdx.files().internal(ShoreShaders.ASSET);
            if (asset.exists()) {
                try {
                    openingLibrary = ShoreShaders.read(asset.readBytes().get(), shoreSource, webGpu);
                    if (openingLibrary == null) fdx.logger().warn("Shoreline stages are out of date. Compiling from source.");
                } catch (java.io.IOException error) {
                    fdx.logger().warn("Could not read the shoreline stages: " + error.getMessage());
                }
            }
        }
    }

    private void submitPasses(GraphicsDevice device, long deadline) {
        var target = RenderTargetLayout.of(new TextureFormat[]{EffectQuality.bestSupported(device.capabilities()).sceneFormat()},
                TextureFormat.DEPTH32_FLOAT, 1);
        var survey = RenderTargetLayout.of(new TextureFormat[]{TextureFormat.RGBA8_UNORM}, TextureFormat.DEPTH32_FLOAT, 1);
        while (nextPass < OPENING_PASSES.length && System.nanoTime() < deadline) {
            // Avoid compiling dozens of large shader variants concurrently on a phone.
            if (mobile && shadersQueued - shadersReady >= 6) return;
            int index = OPENING_PASSES[nextPass++];
            // The opaque color pass must accept equal depth. A reversed projection
            // uses a strict comparison, so retain the single pass there.
            if ((index == BUILDING_DEPTH || index == WATER_DEPTH || index == CROWN_DEPTH || index == NEEDLE_COLOR)
                    && (!completePipelineState || ClipDepthRange.getDefault().isReversed())) continue;
            if (index == CLOUD_SKY || index == CLOUD_VIEW) {
                var format = index == CLOUD_SKY ? TextureFormat.RGBA8_UNORM : target.colorFormat(0);
                var source = ShaderModuleDescriptor.wgsl("Cedar Inlet clouds.wgsl", cloudSource);
                var state = new RenderPipelineDescriptor().label("Cedar Inlet pass " + index
                        + (index == CLOUD_SKY ? " cloud sky" : " cloud view"))
                        .renderTargetLayout(RenderTargetLayout.color(format)).sampledTextureCount(1)
                        .colorTargets(ColorTargetState.opaque(format)).depthTestEnabled(false).depthWriteEnabled(false);
                submitPass(device, index, source, state);
                continue;
            }
            String vertex = vertexEntry(index), fragment = fragmentEntry(index);
            var source = ShaderModuleDescriptor.wgsl(shoreLocations.label(index, vertex, fragment), shoreSource)
                    .entryPoints(vertex, fragment);
            if (openingLibrary != null) source = openingLibrary.prepare(source);
            boolean irradiance = index == IRRADIANCE_PIPELINE;
            boolean field = index == BEAM_BOUNCE || index == RELIGHT_PIPELINE || index == FILTER_PROBES || index == SWASH_PIPELINE;
            var atlasFormat = irradiance || index == RIDGE_MAP || field
                    ? TextureFormat.RGBA8_UNORM : target.colorFormat(0);
            var state = index == AIR_PIPELINE || irradiance
                    ? new RenderPipelineDescriptor().label(irradiance ? "Shore diffuse irradiance" : "Lake aerial perspective")
                            .vertexEntryPoint(vertexEntry(index)).fragmentEntryPoint(fragmentEntry(index))
                            .colorTargets(ColorTargetState.opaque(atlasFormat))
                            .renderTargetLayout(RenderTargetLayout.color(atlasFormat))
                            .depthTestEnabled(false).depthWriteEnabled(false)
                    : index == RELIEF_RESOLVE || index == RIDGE_MAP || index == CONTACT_PIPELINE || field
                    ? new RenderPipelineDescriptor()
                            .label(index == SWASH_PIPELINE ? "Shoreline wash and drying" :
                                    index == BEAM_BOUNCE ? "Flashlight diffuse return" :
                                    index == FILTER_PROBES ? "Filter diffuse probes" :
                                    index == RELIGHT_PIPELINE ? "Relight diffuse probes" :
                                    index == CONTACT_PIPELINE ? "Screen-space contact shadows" :
                                    index == RIDGE_MAP ? "Cache pebble bank heights" : "Resolve screen-space displacement")
                            .vertexEntryPoint(vertexEntry(index)).fragmentEntryPoint(fragmentEntry(index))
                            .renderTargetLayout(index == RELIEF_RESOLVE ? target : RenderTargetLayout.color(atlasFormat))
                            .colorTargets(ColorTargetState.opaque(atlasFormat))
                            .depthTestEnabled(false).depthWriteEnabled(false)
                    : pipelineState(index, index == SUN_SHADOW || index == WORLD_SURVEY || index == RELIEF_FIELD || index == WORLD_RELIEF ? survey : target);
            OptionalPipelines optional = switch (index) {
                case PARALLAX_PIPELINE, WORLD_PARALLAX -> parallax;
                case RIDGE_PIPELINE, RIDGE_MAP -> ridge;
                case WIRE_FILL, WIRE_EDGES -> wire;
                default -> null;
            };
            if (optional != null) {
                optional.requests[index - optional.first] = new ShaderPipelineRequest(source, state, ShaderPassId.FORWARD, 0);
            } else submitPass(device, index, source, state);
        }
    }

    private void submitPass(GraphicsDevice device, int index, ShaderModuleDescriptor source, RenderPipelineDescriptor state) {
        shadersQueued++;
        if (device.shaderPreparationCapabilities().equals(ShaderPreparationCapabilities.UNAVAILABLE)) {
            var module = own(device.createShaderModule(source));
            pipelines[index] = own(device.createRenderPipeline(state.shaderModule(module)));
            if (index == MAIN) sceneLayout = module.reflection().requireBinding(0, 0).bufferLayout();
            if (index == CLOUD_SKY) cloudLayout = module.reflection().requireBinding(0, 0).bufferLayout();
            shadersReady++;
        } else {
            compiling[index] = device.prepareRenderPipeline(new ShaderPipelineRequest(source, state, ShaderPassId.FORWARD, 0));
        }
    }

    private boolean advanceCompilation(long deadline) {
        boolean finished = nextPass == OPENING_PASSES.length;
        for (int i = 0; i < compiling.length; i++) {
            var operation = compiling[i];
            if (operation == null) continue;
            if (System.nanoTime() >= deadline) return false;
            operation.advanceLoading();
            if (operation.isDone()) {
                finishCompilation(i);
                shadersReady++;
            } else finished = false;
        }
        return finished;
    }

    private ShaderPreparedResult finishCompilation(int index) {
        var operation = compiling[index];
        try {
            var result = own(operation.finish());
            var pass = result.pass();
            pipelines[index] = pass.pipeline();
            if (index == MAIN) sceneLayout = pass.resourceLayout().require(0, 0).bufferLayout();
            if (index == CLOUD_SKY) cloudLayout = pass.resourceLayout().require(0, 0).bufferLayout();
            return result;
        } finally {
            compiling[index] = null;
            operation.dispose();
        }
    }

    private RenderPipeline pipeline(int index) {
        if (activeRelief == GraphicsSettings.Relief.PARALLAX) {
            if (index == SCENERY_PIPELINE) return pipelines[PARALLAX_PIPELINE];
            if (index == WORLD_SCENERY) return pipelines[WORLD_PARALLAX];
        }
        return pipelines[index == REFLECTION ? MAIN : index == OVERHEAD ? SUN_SHADOW : index];
    }

    private void drawLowPlants(RenderPass pass, boolean reflected, int layer) {
        var bank = reflected ? mirrorBank : mainBank;
        bindFoliage(pass, GRASS_PIPELINE);
        forest.drawGrass(pass, reflected, layer, wireActive);
        bindFoliage(pass, SEDGE_PIPELINE);
        shoreSedges.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, 32, sceneryFocal(reflected));
    }

    private void finishView(RenderPass pass, int mode) {
        if (mode == MAIN && on(BUILDINGS) && warehouse.hasSurfaceWithin(camera, false, 145)) {
            pass.setPipeline(pipelines[GLASS_PIPELINE]);
            pass.setParameterBlock(0, 0, parameters);
            pass.setVertexBuffer(vertices);
            pass.setTextureBinding(1, 0, warehouseGlass);
            pass.setTextureBinding(1, 4, windowViews);
            pass.setTextureBinding(1, 10, environmentSky());
            pass.setTextureBinding(1, 26, warehouseFinish);
            pass.setTextureBinding(1, 28, warehouseProbes);
            pass.draw(firstSmoke - firstGlass, 1, firstGlass, 0);
        }
        if (mode == MAIN && !wireActive && on(TREES) && immersion <= 0
                && graphicsSettings.quality() == GraphicsSettings.Quality.FULL && needles.hasSurfaceWithin(camera, false, 17)) {
            // Include cells overlapping the fourteen metre needle transition and wind envelope.
            bindFoliage(pass, WORLD_SEDGE_EDGE);
            needles.drawLayer(pass, camera, false, camera.position().x(), camera.position().z(), -1, 17, sceneryFocal(false));
        }
        if (mode == MAIN && !wireActive && on(LAND)) {
            bindFoliage(pass, WORLD_SEDGE_EDGE);
            // Include the complete cells touching the six-metre edge transition.
            shoreSedges.drawLayer(pass, camera, false, camera.position().x(), camera.position().z(), -1, 7, sceneryFocal(false));
            bindFoliage(pass, SEDGE_EDGE_PIPELINE);
            forest.drawLeafEdges(pass);
        }
        if (on(SMOKE) && on(BUILDINGS))
            drawRange(pass, mode, SMOKE_PIPELINE, firstSmoke, total - firstSmoke);
        else if (canoe.simulateWake) bind(pass, mode, SMOKE_PIPELINE, false, false);
        if (canoe.simulateWake) contacts.draw(pass);
    }

    private void drawLatePlants(RenderPass pass, boolean reflected) {
        int mode = reflected ? REFLECTION : MAIN;
        setViewRelief(mode);
        if (reflected)
            CloudSky.setAtlasViewport(pass, mirror, 0, Math.max(1, Math.round(mirror.width() * reflectionScale)),
                    Math.max(1, Math.round(mirror.height() * reflectionScale)));
        boolean trim = !reflected && cabinScissor;
        if (trim) pass.setScissor(cabinView.x(), cabinView.y(), cabinView.width(), cabinView.height());
        bind(pass, mode, WORLD_SCENERY, false, false);
        groundCover.drawLayer(pass, camera, reflected, 0, 0, 0, 0, sceneryFocal(reflected));
        drawLowPlants(pass, reflected, cacheBank ? -1 : 0);
        if (trim) pass.setScissor(0, 0, radiance.width(), radiance.height());
        finishView(pass, mode);
    }

    private void setViewRelief(int mode) {
        parameters.setFloat4(surfaceRelief, traceRidge ? camera.near() : 0,
                graphicsSettings.quality() == GraphicsSettings.Quality.PERFORMANCE ? -1 : 0,
                activeRelief == GraphicsSettings.Relief.CURRENT ? 0 : 1,
                traceRidge && (mode == MAIN || mode == REFLECTION) ? (camera.clipDepthRange().isZeroToOne() ? 1 : 2) : 0);
    }

    private void drawBedTile(RenderPass pass, int mode, boolean close) {
        boolean wide = mode == BASIN_BED;
        var chart = wide ? basinChart : localChart;
        int scale = close ? LakeWaves.BED_DETAIL_SCALE : 1;
        if (!wide) {
            int size = LakeWaves.BED_SIZE;
            pass.setViewport(close ? size : 0, 0, size, size);
            // The canopy center is unused while rendering depth. Both local
            // tiles use the same center, so the high-resolution grid nests
            // exactly in the wider one as the camera moves.
            parameters.setFloat4(localMaps, scale, 0, chart.x, chart.z);
        }
        float radius = wide ? LakeWaves.BASIN_BED_RADIUS + 1 : (float) LakeWaves.LOCAL_BED_RADIUS / scale + .5f;
        if (on(MOUNTAINS)) {
            bind(pass, mode, WORLD_SURVEY, false, true);
            mountains.drawSurvey(pass, camera, chart.x, chart.z, radius, null);
        }
        if (on(LAND)) {
            bind(pass, mode, WORLD_SURVEY, false, false);
            shoreGround.drawSurvey(pass, camera, chart.x, chart.z, radius, null);
        }
        bind(pass, mode, SUN_SHADOW, false, false);
        pass.setTextureBinding(1, 12, materials[6]);
        pass.setTextureBinding(1, 0, crownAtlas);
        pass.setTextureBinding(1, 16, crownNormals);
        // The two local tiles share an instance buffer until the pass ends.
        float range = wide ? radius : ForestStands.OVERHEAD_RANGE;
        forest.drawSurvey(pass, true, false, range, chart.x, chart.z);
    }

    private void draw(RenderPass pass, int mode) {
        draw(pass, mode, false, null);
    }

    private void draw(RenderPass pass, int mode, boolean latePlants, ScenePixelCheck.View check) {
        try {
            if (check == ScenePixelCheck.View.BACKDROP) {
                // Reuse the exact capture and projection of the displayed frame, with no live draws.
                mainBank.compose(pass, camera, false, bankScale < 1);
                return;
            }
            if (mode == REFLECTION && !drawingBank)
                CloudSky.setAtlasViewport(pass, mirror, 0, Math.max(1, Math.round(mirror.width() * reflectionScale)),
                        Math.max(1, Math.round(mirror.height() * reflectionScale)));
            var range = camera.clipDepthRange();
            parameters.setFloat4(hullState, hull.heave, hull.heel, hull.trim, focalPixels);
            parameters.setFloat4(hullRates, hull.heaveRate(), hull.heelRate(), hull.trimRate(), 0);
            setViewRelief(mode);
            parameters.setFloatVector(grip, paddle.grip, 0);
            parameters.setFloatVector(paddleAngles, paddle.angles, 0);
            parameters.setFloatVector(chest, paddle.chest, 0);
            parameters.setFloatVector(shaftWrist, paddle.shaftWrist, 0);
            parameters.setFloatVector(capWrist, paddle.capWrist, 0);
            parameters.setFloatVector(shaftElbow, paddle.shaftElbow, 0);
            parameters.setFloatVector(capElbow, paddle.capElbow, 0);
            parameters.setFloat2(bladeTwist, paddle.bladeTwist[0], paddle.bladeTwist[1]);
            for (int i = 0; i < ripples.length; i++)
                parameters.setFloatVector(ripples[i], contacts.ripples, 4 * i);
            parameters.setFloat4(crew, boarded ? 1 : 0, on(BOAT) ? 1 : 0, MIRROR_SCALE, reflectionScale);
            parameters.setFloat4(
                    boatPose,
                    canoe.x,
                    canoe.z,
                    (float) Math.sin(canoe.yaw),
                    (float) Math.cos(canoe.yaw));
            parameters.setFloat4(boatMotion, canoe.speed, canoe.turn, canoe.stroke, canoe.effort);
            parameters.setFloat4(surveyCenters, nearShadow.centerX(), nearShadow.centerY(),
                    farShadow.centerX(), farShadow.centerY());
            parameters.setFloat4(surveyHeights, nearY, farY, canopy.y, on(TREES) ? 1 : 0);
            parameters.setFloat4(localMaps, canopy.x, canopy.z, localChart.x, localChart.z);
            parameters.setFloat4(previousCanopy, canopy.previousX, canopy.previousY, canopy.previousZ, canopy.previousWeight);
            parameters.setFloat(canopyPage, canopy.page);
            parameters.setFloat4(basinBedCenter, basinChart.x, basinChart.z, on(BUILDINGS) ? 1 : 0, on(MOUNTAINS) ? 1 : 0);
            parameters.setFloat4(wakeDomain, canoe.wake.originX(), canoe.wake.originZ(),
                    1f / (CanoeWake.SIZE * CanoeWake.CELL), canoe.wake.active() ? 1 + canoe.wake.interpolation() : 0);
            parameters.setFloatMatrix(projection, matrix, 0);
            parameters.setFloat4(
                    eyeTime,
                    camera.position().x(),
                    camera.position().y(),
                    camera.position().z(),
                    (float) elapsed);
            parameters.setFloat4(
                    passInfo,
                    mode == Wildlife.FISH_PASS ? -1 : mode,
                    mirror.origin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1,
                    range.nearPlaneDepth(),
                    range.isReversed() ? 0 : 1);
            double age = elapsed - lastStrike;
            float flash =
                    on(LIGHTNING) && age < 1. ? (float) (Math.exp(-age * 7) * Math.min(1, .32 + age * 34.)) : 0f;
            var mouth = Boathouse.FLUE_MOUTH;
            parameters.setFloat4(flue, mouth.x(), mouth.y(), mouth.z(), drawingBank ? 1 : 0);
            var lantern = Boathouse.LANTERN;
            parameters.setFloat4(illumination, lantern.x(), on(BUILDINGS) ? lantern.y() : -1000, lantern.z(), flash);
            var forward = camera.direction();
            parameters.setFloat4(torch, forward.x(), forward.y(), forward.z(),
                    firstPerson() && inspectionLamp && mode == MAIN ? (shadowedBeam ? 2 : 1) : 0);
            // Dim skylight and direct light together using the same twilight
            // phase as the visible sky. Keep the cloud and shadow caches live.
            float day = 1 - nightfall;
            float light = day * day * day;
            float warmth = 4 * day * nightfall;
            parameters.setFloat4(exterior, light + .022f * (1 - light),
                    light * (1 - .34f * warmth) + .038f * (1 - light),
                    light * (1 - .54f * warmth) + .070f * (1 - light), nightfall);
            parameters.setFloat4(weather, skyCoverage, (float) Math.toRadians(skyClearing),
                    mode == MAIN ? floorWeight : 0, screenContacts && mode == MAIN ? 1 : 0);
            double angle = benchmark != null ? Math.PI * .5 : walker == null ? 0 : walker.doorAngle();
            parameters.setFloat4(doorPose, ShoreWalk.HINGE.x(), ShoreWalk.HINGE.z(),
                    (float) Math.cos(angle), (float) Math.sin(angle));
            ImageBasedLighting3D probe = probes[morning ? 1 : 0];
            clouds.sunlight(parameters, landscapeSun, morning);
            if (previewSun) parameters.setFloat4(sunDirection, previewX, previewY, previewZ, CloudSky.environmentRotation(morning));
            else clouds.sunlight(parameters, sunDirection, morning);
            parameters.setFloatMatrix(cloudProjection, clouds.projection(mode == REFLECTION), 0);
            float dusk = Math.clamp((18f - previewAltitude) / 13f, 0f, 1f);
            dusk = dusk * dusk * (3 - 2 * dusk);
            dusk = Math.max(dusk, warmth);
            float red = on(SUN) ? light * (morning ? 4.15f : 6.65f) + (1 - light) * .074f : 0;
            float green = on(SUN) ? light * (morning ? 4.06f : 5.81f) * (1 - .49f * dusk) + (1 - light) * .122f : 0;
            float blue = on(SUN) ? light * (morning ? 3.82f : 4.67f) * (1 - .76f * dusk) + (1 - light) * .204f : 0;
            if (mode == MAIN && cacheBank && !drawingBank) {
                mainBank.waterline(immersion, (float) elapsed, previewSun ? previewX : clouds.sunX(),
                        previewSun ? previewZ : clouds.sunZ(), night, on(SKY) && on(SUN) && on(SHAFTS), red, green, blue);
            }
            parameters.setFloat4(sunRadiance, red, green, blue,
                    probe == null ? -1 : probe.specularTexture().mipLevelCount() - 1);
            if (mode == AERIAL_PERSPECTIVE) {
                CloudSky.setAtlasViewport(pass, aerialPerspective, 0, 1024, 512);
                if (!updateAirColumns) {
                    boolean economical = graphicsSettings.quality() == GraphicsSettings.Quality.PERFORMANCE;
                    int rows = updateRoomLighting ? 240 : economical ? 96 : 192;
                    int y = aerialPerspective.origin() == TextureOrigin.TOP_LEFT ? aerialPerspective.height() - rows : 0;
                    pass.setScissor(0, y, economical ? 512 : 1024, rows);
                }
                pass.setPipeline(pipelines[AIR_PIPELINE]);
                pass.setTextureBinding(1, 0, mistHabitat);
                pass.setTextureBinding(1, 4, standCanopy);
                pass.setTextureBinding(1, 8, porchDepth);
                pass.setTextureBinding(1, 12, warehouseVolume);
                pass.setParameterBlock(0, 0, parameters);
                pass.setTextureBinding(1, 2, distantShadows.color());
                pass.setTextureBinding(1, 10, environmentSky());
                pass.setTextureBinding(1, 14, worldShadows.color());
                pass.setTextureBinding(1, 18, shadows.color());
                pass.setTextureBinding(1, 24, shoreIrradiance.color());
                pass.setTextureBinding(1, 26, probe == null ? materials[5] : probe.diffuseTexture());
                pass.setTextureBinding(1, 30, probe == null ? materials[0] : probe.brdfTexture());
                pass.draw(3, 1, 0, 0);
                return;
            }
            int gpuPipeline = mode >= SUN_SHADOW ? WORLD_SURVEY : mode;
            if (mode == Wildlife.FISH_PASS) {
                bind(pass, mode, MAIN, false, false);
                pass.setTextureBinding(1, 20, waterMesh.survey());
                drawTrout(pass);
                return;
            }
            if (mode == MAIN && enclosed) {
                bindWarehouse(pass);
                drawWarehouse(pass, camera, false, false, 0, 0, 0);
                return;
            }
            if (mode == FREIGHT_SHADOW) {
                bind(pass, mode, WORLD_SURVEY, false, false);
                drawWarehouse(pass, camera, false, true, -21, 16, 40);
                buildingsAndDock.draw(pass, camera, false, true, -21, 16, 48);
                if (on(TREES)) {
                    woodland.draw(pass, camera, false, true, -21, 16, 48);
                    needles.draw(pass, camera, false, true, -21, 16, 48);
                    bind(pass, mode, SUN_SHADOW, false, false);
                    pass.setTextureBinding(1, 12, materials[6]);
                    pass.setTextureBinding(1, 0, crownAtlas);
                    pass.setTextureBinding(1, 16, crownNormals);
                    forest.drawSurvey(pass, false, true, 48, -21, 16);
                }
                return;
            }
            if (mode == FLOOR_REFLECTION) {
                pass.setPipeline(pipelines[FLOOR_PIPELINE]);
                pass.setParameterBlock(0, 0, parameters);
                pass.setTextureBinding(1, 10, environmentSky());
                pass.setTextureBinding(1, 30, aerialPerspective.color());
                pass.setTextureBinding(1, 18, freightReady ? freightShadow.color() : materials[0]);
                drawWarehouse(pass, floorCamera, false, false, 0, 0, 0);
                return;
            }
            if (mode == FLASHLIGHT_SHADOW) {
                bind(pass, mode, WORLD_SURVEY, false, false);
                drawWarehouse(pass, camera, false, true, beamX, beamZ, 26);
                return;
            }
            if (mode == LOCAL_BED || mode == BASIN_BED) {
                drawBedTile(pass, mode, false);
                if (mode == LOCAL_BED && localChart.detailed()) drawBedTile(pass, mode, true);
                return;
            }
            if (mode == SUN_SHADOW) {
                bind(pass, mode, mode, false, false);
                if (on(BOAT)) boatMesh.draw(pass, identity, 1, distantBoat);
                if (wildlife.airborne) drawBirdsAndInsects(pass);
                if (on(ANIMALS)) drawMammals(pass);
                if (on(BOAT) && boarded && crewMesh != null) {
                    bind(pass, mode, mode, true, false);
                    crewMesh.draw(pass, identity, 1, distantCrew);
                }
                return;
            }
            if (mode == STATIC_SHADOW || mode == BASIN_SHADOW)
                pass.setViewport(
                        mode == STATIC_SHADOW ? SHADOW_SIZE : 0, 0, SHADOW_SIZE, SHADOW_SIZE);
            boolean survey = mode >= SUN_SHADOW, reflected = mode == REFLECTION;
            boolean wide = mode == BASIN_SHADOW;
            float cx = wide ? farShadow.centerX() : nearShadow.centerX();
            float cz = wide ? farShadow.centerY() : nearShadow.centerY();
            float surveyRadius = switch (mode) {
                case WORLD_SHADOW -> 18000;
                case BASIN_SHADOW -> 850;
                case STATIC_SHADOW -> ForestStands.LOCAL_SHADOW_RANGE;
                default -> ForestStands.OVERHEAD_RANGE;
            };
            var lightVolume = mode == STATIC_SHADOW || mode == BASIN_SHADOW
                    ? forest.sunVolume(wide, clouds.sunX(), clouds.sunY(), clouds.sunZ(), wide ? farY : nearY)
                    : null;
            float cellRange = mode == OVERHEAD ? 35.5f : surveyRadius;
            if (survey && on(MOUNTAINS)) {
                bind(pass, mode, gpuPipeline, false, true);
                mountains.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
            }
            // The backdrop and static scenery each bind their own pipeline. Avoid
            // uploading the moving-object parameters around draws that never use them.
            if (survey) bind(pass, mode, gpuPipeline, false, false);
            var bank = reflected ? mirrorBank : mainBank;
            if (!survey && cacheBank && !drawingBank) bank.compose(pass, camera, reflected, bankScale < 1);
            if (!survey && !drawingBank) {
                bind(pass, mode, gpuPipeline, false, false);
                if (on(BOAT)) boatMesh.draw(pass, identity, 1, distantBoat);
                if (wildlife.airborne) drawBirdsAndInsects(pass);
                if (mode == MAIN && wildlife.fish && (underwater || !on(LAKE))) drawTrout(pass);
                if (on(ANIMALS)) drawMammals(pass);
                if (on(BOAT) && boarded && crewMesh != null) {
                    bind(pass, mode, mode, true, false);
                    crewMesh.draw(pass, identity, 1, distantCrew);
                }
            }
            boolean aboveGround = mode != WORLD_SHADOW;
            int layer = cacheBank ? (drawingBank ? 1 : -1) : 0;
            float treeRadius = forest.liveCanopyRadius(reflected);
            // Keep nearby opaque surfaces in the same view as their foliage, rocks and
            // pilings. Reprojecting only the ground or cabin makes occlusion edges swim.
            if (drawingBank) {
                float radius = Math.max(18, treeRadius);
                // When even the closest ground is distant, keep the whole mesh on
                // one raster grid. Splitting it across resolutions opens pixel cracks.
                bank.liveGroundRadius = bank.local || groundClearance > radius ? 0 : radius;
            }
            float liveRadius = bank.liveGroundRadius;
            if (!survey) {
                // Terrain, buildings and planted stands have no joint or hull transforms.
                gpuPipeline = WORLD_SCENERY;
                bind(pass, mode, gpuPipeline, false, false);
            }
            if (aboveGround && on(BUILDINGS)) {
                if (survey) {
                    buildingsAndDock.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
                    warehouse.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
                    fittings.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
                } else {
                    // The landing and pier share the bank's snow grains in winter.
                    if (snowCover > 0) pass.setTextureBinding(1, 12, shoreDeposits);
                    buildingsAndDock.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, liveRadius, sceneryFocal(reflected));
                    if (snowCover > 0) pass.setTextureBinding(1, 12, materials[6]);
                    if (!drawingBank && warehouse.hasSurfaceWithin(camera, reflected, camera.far())) {
                        // Occlude the rooms behind the wall and the backs of furnishings
                        // before evaluating their light maps, probes and material detail.
                        if (mode == MAIN && !wireActive && pipelines[BUILDING_DEPTH] != null) {
                            pass.setPipeline(pipelines[BUILDING_DEPTH]);
                            pass.setParameterBlock(0, 0, parameters);
                            warehouse.draw(pass, camera, false, false, 0, 0, 0);
                            fittings.draw(pass, camera, false, false, 0, 0, 0);
                        }
                        bindWarehouse(pass);
                        drawWarehouse(pass, camera, reflected, false, 0, 0, 0);
                        bind(pass, mode, gpuPipeline, false, false);
                    }
                }
            }
            // Only trim the live exterior. The shell, furniture, windows and any
            // reusable bank or mirror have to cover the complete render target.
            boolean trimExterior = mode == MAIN && !drawingBank && cabinScissor;
            if (trimExterior) {
                if (cabinView.empty()) return;
                // RenderPass always takes lower-left coordinates, independent of texture origin.
                pass.setScissor(cabinView.x(), cabinView.y(), cabinView.width(), cabinView.height());
            }
            // The island and pier frequently cover the lake at grazing angles. Fill their
            // depth first; water can still reject the much larger submerged basin.
            boolean lakeSurface = mode == MAIN && !drawingBank && lakeInView && check != ScenePixelCheck.View.WATER;
            // Reject hidden terrain and trees before sampling their materials.
            // At the surface both sides of a ripple may contribute to one pixel.
            if (lakeSurface && pipelines[WATER_DEPTH] != null && !wireActive && immersion == 0
                    && check != ScenePixelCheck.View.WATER_DEPTH) {
                if (checkPixels) checkWaterDepth = true;
                pass.setPipeline(pipelines[WATER_DEPTH]);
                pass.setParameterBlock(0, 0, parameters);
                pass.setTextureBinding(1, 12, wakeMap);
                waterMesh.draw(pass);
                bind(pass, mode, gpuPipeline, false, false);
            }
            boolean specialized = !survey && !wireActive && activeRelief != GraphicsSettings.Relief.PARALLAX;
            // In dense stands the cutout mesh can hide several more layers
            // of needles and most of the expensive terrain fragments.
            boolean primeNeedles = specialized && mode == MAIN && !drawingBank && immersion == 0
                    && pipelines[CROWN_DEPTH] != null && on(TREES)
                    && check != ScenePixelCheck.View.NEEDLE_DEPTH && check != ScenePixelCheck.View.NEEDLES;
            if (primeNeedles) {
                if (checkPixels) checkNeedleDepth = true;
                pass.setPipeline(pipelines[CROWN_DEPTH]);
                pass.setParameterBlock(0, 0, parameters);
                pass.setTextureBinding(1, 12, gaitData);
                pass.setTextureBinding(1, 8, materials[4]);
                forest.drawNeedles(pass, false, layer);
                bind(pass, mode, gpuPipeline, false, false);
            }
            boolean solidBark = specialized && !reflected;
            if (mode != WORLD_SHADOW && on(LAND)) {
                if (survey) shoreGround.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
                else {
                    if (specialized) bind(pass, mode, TERRAIN_PIPELINE, false, false);
                    // Use the headland's caustic atlas for the landing floor as well.
                    boolean wet = mode == MAIN && !drawingBank && immersion > 0;
                    if (wet) pass.setTextureBinding(1, 8, shoreDeposits);
                    // The landing's foliage slot carries fallen leaves. Bind the snow grains in
                    // the bark slot for the terrain draw, including its high-relief silhouette.
                    if (snowCover > 0) pass.setTextureBinding(1, 12, shoreDeposits);
                    shoreGround.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, liveRadius, sceneryFocal(reflected));
                    if (specialized) bind(pass, mode, gpuPipeline, false, false);
                    else {
                        if (wet) pass.setTextureBinding(1, 8, materials[4]);
                        if (snowCover > 0) pass.setTextureBinding(1, 12, materials[6]);
                    }
                }
                if (!survey && !drawingBank && traceRidge && pebbleRidge.visible(camera, reflected)) {
                    bind(pass, mode, RIDGE_PIPELINE, false, false);
                    if (snowCover > 0) pass.setTextureBinding(1, 12, shoreDeposits);
                    pass.setTexture(8, ridgeHeights.color());
                    pebbleRidge.draw(pass);
                    bind(pass, mode, gpuPipeline, false, false);
                }
            }
            boolean diving = mode == MAIN && underwater;
            if (aboveGround && !diving && on(LAND)) {
                if (survey) groundCover.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
                else if (!drawingBank && !latePlants) groundCover.drawLayer(pass, camera, reflected, 0, 0, 0, 0, sceneryFocal(reflected));
                if (survey) shoreSedges.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
            }
            boolean drawWoodland = aboveGround && !diving && on(TREES);
            if (drawWoodland) {
                if (survey) woodland.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
                else {
                    if (solidBark) bind(pass, mode, WORLD_TRUNK, false, false);
                    woodland.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, treeRadius, sceneryFocal(reflected));
                }
            }
            if (survey && drawWoodland) needles.drawSurvey(pass, camera, cx, cz, cellRange, lightVolume);
            // Resolve the last centimetres of wash over the actual shore.
            // Keep early depth rejection inland and over the open lake.
            boolean crossing = lakeSurface && immersion > 0 && !underwater;
            boolean waterLast = nearY >= 16 || blendShore || crossing;
            if (lakeSurface && !waterLast) drawWater(pass);
            boolean drawMountains = !survey && on(MOUNTAINS);
            if (drawMountains) {
                // Opaque water and mountains reject hidden canopy fragments in the depth test.
                bind(pass, mode, specialized ? BASIN_PIPELINE : gpuPipeline, false, true);
                mountains.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, liveRadius, sceneryFocal(reflected));
            }
            if (lakeSurface && waterLast && !crossing) drawWater(pass);
            // The remaining batches place shared prototypes using a second vertex stream.
            bind(pass, mode, survey ? SUN_SHADOW : SCENERY_PIPELINE, false, false);
            pass.setTextureBinding(1, 12, materials[6]);
            pass.setTextureBinding(1, 0, crownAtlas);
            pass.setTextureBinding(1, 16, crownNormals);

            if (!survey) {
                // A submerged solid samples the same caustic field as the lakebed.
                // The understory needs the leaf atlas in that slot during a crossing.
                boolean wet = mode == MAIN && immersion > 0;
                if (wet) pass.setTextureBinding(1, 8, shoreDeposits);
                forest.drawSolids(pass, reflected, layer, bank.local);
                if (diving) {
                    // The underside of the lake and the horizon sit behind submerged
                    // stones, logs and cobbles, even at full immersion.
                    drawRange(pass, mode, SKY_PIPELINE, 0, firstTerrain);
                    return;
                }
                if (wet) pass.setTextureBinding(1, 8, materials[4]);
                forest.drawUnderstory(pass, reflected, layer);
                if (solidBark) bind(pass, mode, TRUNK_PIPELINE, false, false);
                forest.drawTrunks(pass, reflected, layer);
            } else forest.drawSurvey(
                    pass, false,
                    mode == OVERHEAD || mode == STATIC_SHADOW,
                    surveyRadius,
                    cx, cz);
            if (!survey && on(TREES)) {
                bindFoliage(pass, WORLD_FOLIAGE);
                needles.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, treeRadius, sceneryFocal(reflected));
                bindFoliage(pass, primeNeedles ? NEEDLE_COLOR : FOLIAGE_PIPELINE);
                if (check != ScenePixelCheck.View.NEEDLES) forest.drawNeedles(pass, reflected, layer);
                if (check != ScenePixelCheck.View.CARDS) {
                    bindFoliage(pass, CARD_PIPELINE);
                    forest.drawCards(pass, camera, reflected, layer);
                }
            }
            if (!survey && on(LAND) && !latePlants) drawLowPlants(pass, reflected, layer);
            if (!survey && !drawingBank) {
                if (on(SKY)) drawRange(pass, mode, SKY_PIPELINE, 0, firstTerrain);
                if (flash > .002f) drawRange(pass, mode, mode, firstTerrain, lightningVertices);
                // When the interface crosses the eye, both the air and
                // submerged parts of the view must be behind its thin edge.
                if (crossing) drawWater(pass);
            }
            if (trimExterior) pass.setScissor(0, 0, radiance.width(), radiance.height());
            if (mode < SUN_SHADOW && !drawingBank && !latePlants) finishView(pass, mode);
        } finally {
            pass.end();
        }
    }

    private boolean firstPerson() {
        return benchmark != null || walking && flight == null;
    }

    // Only static freight geometry participates in this short-range pass.
    // Reuse the projection while stationary, including when the sky changes.
    private void updateFlashlight(GraphicsFrame frame, boolean economical) {
        if (!firstPerson() || !inspectionLamp || !on(SHADOWS) || !on(BUILDINGS)
                || !warehouse.hasSurfaceWithin(camera, false, 26)) {
            shadowedBeam = false;
            return;
        }
        var eye = camera.position();
        var dir = camera.direction();
        int resolution = economical ? 512 : 1024;
        if (shadowedBeam && bouncedBeam == on(BOUNCE) && beamDepth.width() == resolution
                && beamX == eye.x() && beamY == eye.y() && beamZ == eye.z()
                && beamDX == dir.x() && beamDY == dir.y() && beamDZ == dir.z()) return;
        beamX = eye.x();
        beamY = eye.y();
        beamZ = eye.z();
        beamDX = dir.x();
        beamDY = dir.y();
        beamDZ = dir.z();
        beamDepth.resize(resolution, resolution);
        draw(beamDepth.begin(frame, true), FLASHLIGHT_SHADOW);
        shadowedBeam = true;
        bouncedBeam = on(BOUNCE);
        if (bouncedBeam) {
            // 32 x 20 directions at 40 depths, with the six faces of the ambient cube in rows.
            var pass = beginBuildingLight(frame);
            try {
                CloudSky.setAtlasViewport(pass, buildingLight, SUN_ROWS, BEAM_WIDTH, BEAM_ROWS);
                pass.setPipeline(pipelines[BEAM_BOUNCE]);
                pass.setParameterBlock(0, 0, parameters);
                pass.setTextureBinding(1, 24, beamDepth.color());
                pass.draw(3, 1, 0, 0);
            } finally {
                pass.end();
            }
        }
    }

    private void drawWarehouse(RenderPass pass, Camera view, boolean reflected, boolean shadow,
            float x, float z, float range) {
        // Inside the pump room the receivers cover much of the screen.
        // Let their depth reject the wall shading. Outside, walls hide the fittings.
        var eye = view.position();
        boolean machineryFirst = !shadow && !reflected && Warehouse.inPumpRoom(eye.x(), eye.y(), eye.z());
        // Fittings use the probe volume and vertex visibility. Their paper and
        // leather can reuse the wall lightmap slot on the main colour pass.
        boolean colour = !shadow && view != floorCamera;
        if (machineryFirst) {
            if (colour) pass.setTextureBinding(1, 20, warehousePrint);
            fittings.draw(pass, view, reflected, shadow, x, z, range);
        }
        if (!shadow) pass.setTextureBinding(1, 20, morning ? warehouseMorning : warehouseLight);
        warehouse.draw(pass, view, reflected, shadow, x, z, range);
        if (!machineryFirst) {
            if (colour) pass.setTextureBinding(1, 20, warehousePrint);
            fittings.draw(pass, view, reflected, shadow, x, z, range);
        }
    }

    private void bindWarehouse(RenderPass pass) {
        pass.setPipeline(pipelines[WAREHOUSE_PIPELINE]);
        pass.setParameterBlock(0, 0, parameters);
        if (pass == wireframe) pass.setVertexBuffer(1, identity);
        pass.setTextureBinding(1, 0, warehouseSurfaces);
        pass.setTextureBinding(1, 2, freightReady || shadowedBeam && bouncedBeam ? buildingLight.color() : materials[0]);
        pass.setTextureBinding(1, 4, materials[0]);
        pass.setTextureBinding(1, 6, warehouseFinish);
        pass.setTextureBinding(1, 8, timberDetail);
        pass.setTextureBinding(1, 10, environmentSky());
        pass.setTextureBinding(1, 14, floorWeight > 0 ? floorMirror.color() : materials[0]);
        pass.setTextureBinding(1, 16, warehouseContact);
        pass.setTextureBinding(1, 18, freightReady ? freightShadow.color() : materials[0]);
        pass.setTextureBinding(1, 22, warehouseNormals);
        pass.setTextureBinding(1, 24, shadowedBeam ? beamDepth.color() : materials[0]);
        pass.setTextureBinding(1, 26, warehousePlaster);
        pass.setTextureBinding(1, 28, warehouseProbes);
        pass.setTextureBinding(1, 30, aerialPerspective.color());
    }

    private void bindFoliage(RenderPass pass, int index) {
        pass.setPipeline(pipeline(index));
        pass.setParameterBlock(0, 0, parameters);
        if (index == CARD_PIPELINE) {
            pass.setTextureBinding(1, 0, crownAtlas);
            pass.setTextureBinding(1, 16, crownNormals);
        }
        if (index == GRASS_PIPELINE) pass.setTextureBinding(1, 16, reliefMap);
        pass.setTextureBinding(1, 2, distantShadows.color());
        if (index != GRASS_PIPELINE) {
            if (index != CARD_PIPELINE) pass.setTextureBinding(1, 8, materials[4]);
            if (!worldSpace(index)) pass.setTextureBinding(1, 12, gaitData);
        }
        pass.setTextureBinding(1, 10, environmentSky());
        pass.setTextureBinding(1, 14, worldShadows.color());
        pass.setTextureBinding(1, 18, shadows.color());
        pass.setTextureBinding(1, 24, shoreIrradiance.color());
        pass.setTextureBinding(1, 30, aerialPerspective.color());
        if (pass == wireframe) pass.setVertexBuffer(1, identity);
    }

    private void drawWater(RenderPass pass) {
        pass.setPipeline(pipeline(WATER_PIPELINE));
        // Wireframe records just the mesh. The fish and reflection passes
        // can still be unallocated when this is the first view of the lake.
        if (pass == wireframe) {
            waterMesh.draw(pass);
            return;
        }
        pass.setParameterBlock(0, 0, parameters);
        pass.setTextureBinding(1, 0, wildlife.fish && !underwater ? fishView.color() : materials[0]);
        pass.setTextureBinding(1, 2, distantShadows.color());
        pass.setTextureBinding(1, 4, basinBed.color());
        pass.setTextureBinding(1, 6, windRipples);
        pass.setTextureBinding(1, 8, shoreDeposits);
        pass.setTextureBinding(1, 10, environmentSky());
        pass.setTextureBinding(1, 12, wakeMap);
        pass.setTextureBinding(1, 14, worldShadows.color());
        pass.setTextureBinding(1, 16, lakeMirror > 0 ? reflectedRelief.color(mirror) : materials[0]);
        pass.setTextureBinding(1, 18, shadows.color());
        pass.setTextureBinding(1, 22, materials[3]);
        pass.setTextureBinding(1, 24, bed.color());
        // The water pass uses the diffuse probe slot for the submerged pile grain.
        pass.setTextureBinding(1, 26, materials[0]);
        pass.setTextureBinding(1, 30, aerialPerspective.color());
        waterMesh.draw(pass);
    }

    private void drawTrout(RenderPass pass) {
        // Reuse the animal color and foliage slots for the bed and caustics.
        pass.setTextureBinding(1, 0, bed.color());
        pass.setTextureBinding(1, 8, shoreDeposits);
        wildlife.draw(pass, true);
    }

    private void drawBirdsAndInsects(RenderPass pass) {
        pass.setTextureBinding(1, 0, plumage);
        wildlife.draw(pass, false);
    }

    private void drawMammals(RenderPass pass) {
        pass.setTextureBinding(1, 0, coats);
        pass.setTextureBinding(1, 12, gaitData);
        mammals.draw(pass);
    }

    private void drawRange(RenderPass pass, int mode, int pipelineIndex, int start, int count) {
        bind(pass, mode, pipelineIndex, false, false);
        pass.draw(count, 1, start, 0);
    }

    private void bind(
            RenderPass pass,
            int mode,
            int pipelineIndex,
            boolean crewMesh,
            boolean mountain) {
        pass.setPipeline(pipeline(pipelineIndex));
        if (pipelineIndex == SKY_PIPELINE) {
            pass.setVertexBuffer(vertices);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 8, cloudDensity);
            pass.setTextureBinding(1, 30, aerialPerspective.color());
            return;
        }
        if (pipelineIndex == SMOKE_PIPELINE) {
            pass.setVertexBuffer(vertices);
            pass.setVertexBuffer(1, identity);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 10, environmentSky());
            pass.setTextureBinding(1, 12, gaitData);
            pass.setTextureBinding(1, 20, waterMesh.survey());
            pass.setTextureBinding(1, 30, aerialPerspective.color());
            return;
        }
        // Wireframe replays all captured batches through one instanced line pipeline.
        if (pass == wireframe || !worldSpace(pipelineIndex) && pipelineIndex != RIDGE_PIPELINE) {
            pass.setVertexBuffer(vertices);
            pass.setVertexBuffer(1, identity);
        }
        if (mode >= SUN_SHADOW && mode != Wildlife.FISH_PASS) {
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 0, mountain ? materials[7] : materials[0]);
            pass.setTextureBinding(1, 2, (mode == SUN_SHADOW || mode == OVERHEAD) ? distantShadows.color() : materials[0]);
            pass.setTextureBinding(1, 6, materials[3]);
            pass.setTextureBinding(1, 8, materials[4]);
            if (pipelineIndex != WORLD_SURVEY) pass.setTextureBinding(1, 12, gaitData);
            pass.setTextureBinding(1, 16, crownNormals);
            pass.setTextureBinding(1, 20, stoneAlbedo);
            pass.setTextureBinding(1, 22, crewMesh ? paddlerSurface : materialDetail);
            return;
        }
        // Scenery uses the air pass's diffuse probe slot for wave contact.
        pass.setTextureBinding(1, 0, mountain ? materials[7] : crewMesh ? paddlerColor : materials[0]);
        pass.setTextureBinding(1, 2, distantShadows.color());
        if (pipelineIndex == WORLD_SCENERY || pipelineIndex == TERRAIN_PIPELINE
                || pipelineIndex == BASIN_PIPELINE || pipelineIndex == RIDGE_PIPELINE)
            pass.setTextureBinding(1, 4, materials[2]);
        pass.setTextureBinding(1, 6, materials[3]);
        // Mountain tiles have no needle cards. Reuse the foliage slot for sediment and snow.
        pass.setTextureBinding(1, 8, mountain ? shoreDeposits : materials[4]);
        pass.setTextureBinding(1, 10, environmentSky());
        pass.setTextureBinding(1, 12, mountain ? headwall : materials[6]);
        pass.setTextureBinding(1, 14, worldShadows.color());
        pass.setTextureBinding(1, 16, mountain ? reliefMap : timberDetail);
        pass.setTextureBinding(1, 18, shadows.color());
        // The basin has no stone instances. Its sand reads wave contact per pixel
        // here so a 2 m terrain triangle doesn't smear the 25 cm swash field.
        pass.setTextureBinding(1, 20, mountain && swashTime != Double.NEGATIVE_INFINITY ? swashField.color() : stoneAlbedo);
        pass.setTextureBinding(1, 22, crewMesh ? paddlerSurface : materialDetail);
        pass.setTextureBinding(1, 24, shoreIrradiance.color());
        if (pipelineIndex == SCENERY_PIPELINE || pipelineIndex == WORLD_SCENERY
                || pipelineIndex == TRUNK_PIPELINE || pipelineIndex == WORLD_TRUNK
                || pipelineIndex == TERRAIN_PIPELINE || pipelineIndex == BASIN_PIPELINE || pipelineIndex == RIDGE_PIPELINE) {
            pass.setTextureBinding(1, 26, swashTime == Double.NEGATIVE_INFINITY ? materials[0] : swashField.color());
        }
        ImageBasedLighting3D probe = probes[morning ? 1 : 0];
        pass.setTextureBinding(1, 28, probe == null ? materials[5] : probe.specularTexture());
        pass.setTextureBinding(1, 30, aerialPerspective.color());
        pass.setParameterBlock(0, 0, parameters);
    }

    @Override
    public void pause() {
        looking = false;
        clearTouch();
        suspended = true;
        if (benchmark != null) benchmark.pause();
    }

    @Override
    public void resume() {
        suspended = false;
    }

    @Override
    public void dispose() {
        if (openingScene != null) openingScene.cancel();
        pixelMonitor.dispose();
        wireframe.dispose();
        mainRelief.dispose();
        reflectedRelief.dispose();
        leaveFlight();
        if (fdx != null) {
            fdx.input().removeProcessor(hudInput);
            fdx.input().removeProcessor(controls);
        }
        for (var operation : compiling) {
            if (operation == null || operation.isDisposed()) continue;
            // Runtime shutdown drains native workers. Never free a live compiler input.
            if (!operation.isDone()) operation.cancel();
            if (operation.isDone()) operation.dispose();
        }
        openingImages.clear();
        for (int i = owned.size() - 1; i >= 0; i--) owned.get(i).dispose();
        owned.clear();
        fdx = null;
    }

}
