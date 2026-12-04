package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.boating.CanoeWake;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.boating.PaddlePose;
import io.github.libfdx.samples.cedarinlet.boating.Paddler;
import io.github.libfdx.samples.cedarinlet.boating.WaterContacts;
import io.github.libfdx.samples.cedarinlet.render.Backdrop;
import io.github.libfdx.samples.cedarinlet.render.LakeSurface;
import io.github.libfdx.samples.cedarinlet.render.MaterialMipmaps;
import io.github.libfdx.samples.cedarinlet.render.ReflectionBudget;
import io.github.libfdx.samples.cedarinlet.render.ShoreShaders;
import io.github.libfdx.samples.cedarinlet.render.WebSceneBudget;
import io.github.libfdx.samples.cedarinlet.sky.CloudSky;
import io.github.libfdx.samples.cedarinlet.sky.MistHabitat;
import io.github.libfdx.samples.cedarinlet.ui.GraphicsSettings;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import io.github.libfdx.samples.cedarinlet.wildlife.Wildlife;
import io.github.libfdx.samples.cedarinlet.world.AlpineShore;
import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.ForestStands;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import io.github.libfdx.samples.cedarinlet.world.PebbleRidge;
import io.github.libfdx.samples.cedarinlet.world.SceneryCells;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.ShoreStones;

import static io.github.libfdx.samples.cedarinlet.ui.GraphicsSettings.Feature.*;
import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.assets.AssetDescriptor;
import io.github.libfdx.assets.DefaultAssetManager;
import io.github.libfdx.assets.loaders.ImageAssetLoader;
import io.github.libfdx.assets.loaders.ImageData;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxFuture;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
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
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.graphics.shader.runtime.ShaderPassId;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineRequest;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationCapabilities;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationPhase;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationOperation;
import io.github.libfdx.input.InputAdapter;
import io.github.libfdx.input.Key;
import io.github.libfdx.input.KeyEvent;
import io.github.libfdx.input.MouseButton;
import io.github.libfdx.input.PointerEvent;
import io.github.libfdx.input.TouchEvent;
import io.github.libfdx.math.ClipDepthRange;
import io.github.libfdx.ui.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;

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
            AERIAL_PERSPECTIVE = 10;
    private static final int SMOKE_PIPELINE = 4, WATER_PIPELINE = 5, FOLIAGE_PIPELINE = 6, AIR_PIPELINE = 7, SKY_PIPELINE = 8;
    private static final int IRRADIANCE_PIPELINE = 9;
    private static final int SCENERY_PIPELINE = 10, SEDGE_EDGE_PIPELINE = 11, SEDGE_PIPELINE = 12, GRASS_PIPELINE = 13;
    private static final int PARALLAX_PIPELINE = 14, RELIEF_FIELD = 15, RELIEF_RESOLVE = 16, RIDGE_PIPELINE = 17, RIDGE_MAP = 18;
    private static final VertexLayout VERTICES =
            VertexLayout.of(
                    SceneryMesh.VERTEX_BYTES,
                    VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0),
                    VertexAttribute.of(1, VertexFormat.UNORM8X4, 12),
                    VertexAttribute.of(2, VertexFormat.FLOAT32X2, 16),
                    VertexAttribute.of(3, VertexFormat.UNORM8X4, 24));
    private final ArrayList<Disposable> owned = new ArrayList<>();
    private final Camera camera =
            new Camera().projection(CameraProjection.PERSPECTIVE).nearFar(.18f, 22000);
    private final RenderPassDescriptor mainPass =
            new RenderPassDescriptor()
                    .label("Cedar Inlet")
                    .colorLoadOp(LoadOp.clear(.66f, .71f, .76f, 1))
                    .colorStoreOp(StoreOp.store());
    private final Texture[] materials = new Texture[8];
    private final RenderPipeline[] pipelines = new RenderPipeline[RIDGE_MAP + 1];
    private final float[] matrix = new float[16];
    private final long exitAfterFrames;
    private Fdx fdx;
    private OrbitCameraController3D orbit;
    private FreeCameraController3D flight;
    private io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout sceneLayout;
    private String shoreSource, cloudSource;
    private final ShaderPreparationOperation[] compiling =
            new ShaderPreparationOperation[RIDGE_MAP + 1];
    private final ShaderPipelineRequest[] ridgeRequests = new ShaderPipelineRequest[2];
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
    private final Canoe canoe = new Canoe();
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
    private MaterialMipmaps materialMips;
    private boolean drawingBank;
    private boolean cacheBank;
    private float bankScale = 1;
    private boolean looking;
    private int lookX, lookY;
    private float lookYaw, lookPitch, chaseRange = 7.1f, bowZoom = 1f;
    private float wheelUnits, orbitZoomFactor = 1f;
    private Texture crownAtlas, crownNormals, reliefMap, headwall;
    private OffscreenTarget fishView;
    private ShaderParameterHandle hullState, debugLight, debugLake, atmosphere, cloudProjection;
    private static final VertexLayout WATER_CAPTURE = VertexLayout.instance(48,
            VertexAttribute.of(4, VertexFormat.FLOAT32X4, 0), VertexAttribute.of(5, VertexFormat.FLOAT32X4, 16),
            VertexAttribute.of(6, VertexFormat.FLOAT32X4, 32));
    private final ByteBuffer captureRows = ByteBuffer.allocateDirect(48).order(ByteOrder.nativeOrder());
    private Buffer waterCapture;
    private int cloudWidth, cloudHeight;
    private int appliedFeatures = -1;
    private GraphicsSettings.Relief activeRelief = GraphicsSettings.Relief.CURRENT;
    private boolean pollParallax;
    private ShaderParameterHandle surfaceRelief;
    private double reliefNoticeSeconds;
    private float focalPixels;
    private final ReflectionBudget reflectionBudget = new ReflectionBudget();
    private float reflectionScale = 1;
    private final float[] reflectedBasis = new float[16];
    private float reflectedFov, reflectedAspect, reflectedMinTrace;
    private boolean lakeInView;
    private double reflectedAt = Double.NEGATIVE_INFINITY;
    private int reflectedWidth, reflectedHeight;
    private boolean reflectedMorning;
    private final ShaderParameterHandle[] mammalSlopes =
            new ShaderParameterHandle[(ShoreMammals.HABITAT_COUNT + 1) / 2];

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
    // These large opaque scans can be decoded by the browser while the opening shaders compile.
    private static final String[] SCANS = {
        "structures/cedar.jpg", "terrain/shore-geology.jpg", "terrain/shore-materials.jpg", "terrain/alpine-meadow.jpg", "terrain/basin.jpg"
    };
    private static final String[] OPENING_DETAILS = {"structures/timber-surface.jpg", "terrain/moss-stones.jpg",
            "terrain/basin-relief.jpg", "terrain/basin-canopy.png", "terrain/alpine-headwall.png",
            "wildlife/bird-plumage.jpg", "terrain/surface-heights.png"};
    private final java.util.HashMap<String, FdxFuture<ImageData>> openingImages = new java.util.HashMap<>();
    private int loadingStep = -1, mapIndex;
    private int previewStep = -2, previewMap = -1;
    private double nextPreview;
    private DefaultAssetManager imageManager;
    private SceneryCells groundCover;
    private SceneryCells shoreSedges;
    private SceneryMesh openingMesh;
    private AlpineShore openingShore;
    private ShoreStones openingStones;
    private OffscreenTarget openingTarget;
    private Buffer openingSky;
    private RenderPipeline openingPipeline;
    private ShaderParameterBlock openingParameters;
    private ShaderParameterHandle openingProjection, openingEye, openingScans, openingLayers;

    /** Assets requested by the scene after the launch menu is available. */
    public static String[] streamedWebAssets() {
        var files = new ArrayList<>(Arrays.asList(SCANS));
        files.addAll(Arrays.asList(OPENING_DETAILS));
        files.addAll(java.util.List.of("forest/fir-crowns.png", "forest/fir-crown-normals.png", "sky/cloud-density.png", "sky/morning-sky.jpg", "sky/morning.fdxibl", "canoe/paddler.bin", "canoe/paddler.jpg", "canoe/paddler-surface.png"));
        return files.toArray(new String[0]);
    }

    private FdxFuture<byte[]> morningProbe;
    private FdxFuture<ImageData> morningImage;
    private static final String[] OPENING_MAPS = {
            "structures/cedar.jpg",
            null,
            "terrain/alpine-meadow.jpg",
            "terrain/shore-geology.jpg",
            "forest/fir-needles.png",
            "sky/evening-sky.jpg",
            "forest/pine-bark.jpg",
            "terrain/basin.jpg"
        };
    private int outputWidth, outputHeight;
    private boolean boarded, touch, showHelp = true;
    private float touchDrive, touchSteer;
    private int finger = -1, touchX, touchY;
    private float nearX, nearY, nearZ, farX, farY, farZ, canopyY;
    private boolean farCentered, nearReady, basinBedReady, canopyReady, bedReady;
    private float canopyX, canopyZ, bedX, bedZ;
    private ShaderParameterHandle localMaps;
    private ShaderParameterHandle wakeDomain;
    private Texture wakeMap, windRipples;
    private LakeSurface waterMesh;
    private ShaderParameterHandle boatPose, boatMotion, surveyCenters, surveyHeights, crew;
    private boolean morning;
    private OffscreenTarget bed, basinBed, distantShadows, worldShadows;
    private boolean worldReady;
    private SceneryMesh.DistanceModel boatMesh;
    private boolean distantBoat, distantCrew;
    private SceneryCells mountains, shoreGround, buildingsAndDock, woodland, needles;
    private boolean distantShadowReady, localStaticReady;
    private RenderPassDescriptor localShadowPass;
    private RenderPipeline clearShadowTile, seedMovingShadows;
    private int firstTerrain, lightningVertices;
    private OffscreenTarget mirror, shadows, overhead, radiance;
    private final ReliefView mainRelief = new ReliefView(), reflectedRelief = new ReliefView();
    private OffscreenTarget shoreIrradiance;
    private OffscreenTarget aerialPerspective;
    private float airX, airY, airZ;
    private boolean airMorning, airEconomical, updateAirColumns;
    private double airColumnsAt;
    private double airTime = Double.NEGATIVE_INFINITY;
    private Texture stoneAlbedo, materialDetail, timberDetail, paddlerColor, paddlerSurface;
    private PostProcessor effects;
    private Buffer vertices, identity;
    private ForestStands forest;
    private static final VertexLayout INSTANCES =
            VertexLayout.instance(
                    24,
                    VertexAttribute.of(4, VertexFormat.FLOAT32X4, 0),
                    VertexAttribute.of(5, VertexFormat.FLOAT32X2, 16));
    private int firstSmoke, total;
    private SceneryMesh.DistanceModel crewMesh;
    private FdxFuture<byte[]> crewData;
    private FdxFuture<ImageData> crewColorImage, crewSurfaceImage;
    private boolean crewFailed;
    private static final SceneryMesh.Point LANTERN = Boathouse.world(-7.68, 3.34, -3.785);
    private double lastStrike = -10;
    private long frames;
    private double elapsed;
    private double lastShadowTime = -1;
    private boolean frozen, suspended;

    private final InputAdapter controls =
            new InputAdapter() {
                @Override
                public boolean keyDown(KeyEvent event) {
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
                    if (touch) {
                        touch = false;
                        clearTouch();
                        hud.requestCompose();
                    }
                    if (event.key() == Key.SPACE) {
                        if (!event.repeat()) {
                            frozen = !frozen;
                            lastShadowTime = -1;
                            distantShadowReady = false;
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
                    if (event.key() == Key.L) {
                        if (!event.repeat() && on(LIGHTNING) && elapsed - lastStrike > 2.2 && !frozen)
                            lastStrike = elapsed;
                        return true;
                    }
                    if (event.key() == Key.T) {
                        if (!event.repeat()) {
                            requestMorning();
                        }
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
                    if (event.key() == Key.H) {
                        if (!event.repeat()) {
                            showHelp = !showHelp;
                            hud.requestCompose();
                        }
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
                    if (mainMenu || settingsOpen || flight != null || view == View.ORBIT || e.button() != MouseButton.LEFT || finger != -1)
                        return false;
                    looking = true;
                    lookX = e.x();
                    lookY = e.y();
                    return true;
                }

                @Override
                public boolean pointerMoved(PointerEvent e) {
                    if (!looking) return false;
                    lookYaw -= (e.x() - lookX) * .005f;
                    lookPitch =
                            Math.clamp(
                                    lookPitch + (e.y() - lookY) * .005f,
                                    view == View.BOW ? -.96f : -.21f,
                                    1.16f);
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
                    if (mainMenu || settingsOpen || flight != null) return false;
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
                    if (mainMenu || settingsOpen || flight != null || finger != -1) return false;
                    if (showHelp && hud.uiY(e.point().y()) < 52
                            && hud.uiX(fdx.displays().main().width() - e.point().x()) < 122) return false;
                    if (touch
                            && showHelp
                            && hud.uiX(e.point().x()) < 162
                            && hud.uiY(e.point().y()) < 83) return false;
                    if (touch && boarded && view == View.ORBIT) return false;
                    finger = e.point().id();
                    touchX = e.point().x();
                    touchY = e.point().y();
                    touch = true;
                    hud.requestCompose();
                    if (view == View.ORBIT) changeView(View.CHASE);
                    return true;
                }

                @Override
                public boolean touchMoved(TouchEvent e) {
                    if (e.point().id() != finger) return false;
                    float range =
                            Math.max(
                                    36,
                                    Math.min(
                                                    fdx.displays().main().width(),
                                                    fdx.displays().main().height())
                                            * .16f);
                    touchDrive = Math.clamp((touchY - e.point().y()) / range, -1, 1);
                    touchSteer = Math.clamp((e.point().x() - touchX) / range, -1, 1);
                    return true;
                }

                @Override
                public boolean touchUp(TouchEvent e) {
                    if (e.point().id() != finger) return false;
                    clearTouch();
                    return true;
                }
            };

    private final boolean webGpuRequested;
    private WebSceneBudget webBudget;
    private float geometryScale = 1;
    private final Runnable switchRenderer;

    public CedarInletApplication(long exitAfterFrames) {
        this(exitAfterFrames, false, null);
    }

    public CedarInletApplication(long exitAfterFrames, boolean webGpuRequested, Runnable switchRenderer) {
        this(exitAfterFrames, webGpuRequested, switchRenderer, null);
    }

    public CedarInletApplication(long exitAfterFrames, boolean webGpuRequested, Runnable switchRenderer, Disposable shaderStorage) {
        if (shaderStorage != null) own(shaderStorage);
        this.exitAfterFrames = exitAfterFrames;
        this.webGpuRequested = webGpuRequested;
        this.switchRenderer = switchRenderer;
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
            graphicsSettings = new GraphicsSettings(fdx);
            menuLandscape = new TextureRegion(load(device, "ui/inlet-menu.png", false, false, true));
            materials[5] = load(device, "sky/evening-sky.jpg", true, false, false);
            if (fdx.app().providerId().value().equals("web")) {
                webBudget = new WebSceneBudget();
            }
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
            hud.input(fdx.input());
            hud.theme(hud.theme()
                    .style("brass", UiStyle.style().background(UiDrawable.color(UiColor.rgba8888(0xd9b884ff))))
                    .style("inletTitle", UiStyle.style().text(UiTextStyle.text().font(UiFonts.defaultFont(39))
                            .size(39).align(UiTextAlign.CENTER).shadow(UiColor.rgba8888(0x152a30ff), 1).color(UiColor.rgba8888(0xfff1d8ff))))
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
                        if (!ready && openingTarget != null && openingTarget.width() > 0) {
                            ui.image(TextureRegion.rendered(openingTarget), Ui.modifier()
                                    .size(uiWidth, hud.uiY(fdx.displays().main().height())));
                        }
                        if (settingsOpen) {
                            graphicsSettings.compose(ui, uiWidth, hud.uiY(fdx.displays().main().height()), outputWidth,
                                    outputHeight, this::inspectPebbleBank, this::inspectDockWood, this::toggleSettings);
                            return;
                        }
                        if (mainMenu) {
                            composeMenu(ui, uiWidth);
                            return;
                        }
                        ui.stack(Ui.modifier().fillWidth().height(86), toolbar -> composeToolbar(toolbar, uiWidth, device));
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

    private void prepareStone(GraphicsDevice device) {
        timberDetail = load(device, "structures/timber-surface.jpg", true, false, false);
        // The PNG channels hold consecutive strips of heights, local lighting and cut-end grain.
        // Unpack into the rock texture's spare alpha, sharing its sampler and mip chain.
        var stone = openingImage("terrain/moss-stones.jpg");
        var heights = openingImage("terrain/surface-heights.png");
        var colors = stone.rgba();
        var source = heights.rgba();
        for (int channel = 0; channel < 3; channel++) {
            for (int y = 0; y < heights.height(); y++) {
                int dest = 4 * (channel * heights.height() + y) * stone.width() + 3;
                int src = 4 * y * heights.width() + channel;
                for (int x = 0; x < heights.width(); x++) colors.put(dest + 4 * x, source.get(src + 4 * x));
            }
        }
        stoneAlbedo = upload(device, "Rock colour and surface heights", stone, false, false, true);
        materialDetail = loadShoreMaterial(device);
    }

    private void prepareCrown(GraphicsDevice device) {
        crownAtlas = load(device, "forest/fir-crowns.png", false, true, true);
    }

    private void prepareClouds(GraphicsDevice device) {
        crownNormals = load(device, "forest/fir-crown-normals.png", false, false, false);
        var volume = openingImage("sky/cloud-density.png");
        cloudDensity = own(device.createTexture(TextureDescriptor.rgba8("Cloud water content and transmittance",
                volume.width(), volume.height()).filter(TextureFilter.LINEAR)));
        device.writeTexture(cloudDensity, volume.rgba());
        clouds =
                own(
                        new CloudSky(
                                device,
                                cloudSource + fdx.files()
                                        .internal("shaders/clouds.wgsl")
                                        .readString(StandardCharsets.UTF_8)
                                        .get()));
    }

    private void prepareLighting(GraphicsDevice device) {
        coats = load(device, "wildlife/mammal-coats.jpg", false, false, true);
        plumage = load(device, "wildlife/bird-plumage.jpg", false, false, false);
        var gaits =
                ImageAssetLoader.decode(
                        "wildlife/mammal-gaits.png",
                        fdx.files().internal("wildlife/mammal-gaits.png").readBytes().get());
        gaitData =
                own(
                        device.createTexture(
                                TextureDescriptor.rgba8(
                                        "Mammal joint poses", gaits.width(), gaits.height())));
        device.writeTexture(gaitData, gaits.rgba());
        var relief = openingImage("terrain/basin-relief.jpg");
        var cover = openingImage("terrain/basin-canopy.png");
        if (relief.width() != cover.width() || relief.height() != cover.height())
            throw new IllegalArgumentException("The basin canopy and relief maps must cover the same survey grid");
        var rgba = relief.rgba();
        var mask = cover.rgba();
        for (int i = 0; i < relief.width() * relief.height() * 4; i += 4) rgba.put(i + 3, mask.get(i));
        reliefMap = upload(device, "Basin relief and canopy", relief, false, false, false);
        headwall = load(device, "terrain/alpine-headwall.png", true, false, false);
        skies[0] = materials[5];
        if (ImageBasedLighting3D.isSupported(fdx.graphics().main())) {
            probes[0] = own(ImageBasedLighting3D.create(fdx.graphics().main(),
                    ImageBasedLightingData.decode(fdx.files().internal("sky/evening.fdxibl").readBytes().get())));
        }
    }

    private void prepareParameters() {
        var layout = sceneLayout;
        parameters = ShaderParameterBlock.allocate(layout);
        projection = layout.requireHandle("viewProjection");
        eyeTime = layout.requireHandle("eyeTime");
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
        wakeDomain = layout.requireHandle("wakeDomain");
        for (int i = 0; i < mammalSlopes.length; i++)
            mammalSlopes[i] = layout.requireHandle("mammalSlopes").element(i);
        illumination = layout.requireHandle("illumination");
        sunDirection = layout.requireHandle("sunDirection");
        sunRadiance = layout.requireHandle("sunRadiance");
    }

    private void prepareRenderer(GraphicsDevice device) {
        EffectQuality quality = EffectQuality.bestSupported(device.capabilities());
        effects =
                own(new PostProcessor(device, quality))
                        .toneMapping(PostProcessor.ToneMapping.ACES_FILMIC)
                        .exposure(.94f)
                        .bloom(.9f, .095f);
        radiance = target(device, quality.sceneFormat(), TextureFilter.LINEAR);
        aerialPerspective = own(new OffscreenTarget(device, quality.sceneFormat(), null, 1, TextureFilter.LINEAR));

        fishView =
                target(device, quality.sceneFormat(), TextureFilter.LINEAR)
                        .clearColor(0, 0, 0, 0);
        mirror = target(device, quality.sceneFormat(), TextureFilter.LINEAR);
        mainBank = own(new Backdrop(device, quality.sceneFormat()));
        mirrorBank = own(new Backdrop(device, quality.sceneFormat()));
        shadows = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        overhead = target(device, TextureFormat.RGBA8_UNORM, TextureFilter.NEAREST);
        shoreIrradiance = own(new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR));
        // Sixteen 96x96 height slices, with a second bank for the lower hemisphere.
        // Four rows of diffuse lobes and two rows of shadowed woodland air.
        shoreIrradiance.resize(8 * 96, 6 * 96);
        bed =
                target(device, TextureFormat.RGBA8_UNORM, TextureFilter.LINEAR)
                        .clearColor(.15f, .18f, .17f, 1);
        bed.resize(1024, 1024);
        basinBed =
                target(device, TextureFormat.RGBA8_UNORM, TextureFilter.LINEAR)
                        .clearColor(.15f, .18f, .17f, 1);
        basinBed.resize(1024, 1024);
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
        shadows.resize(SHADOW_SIZE, SHADOW_SIZE);
        overhead.resize(1024, 1024);
    }

    private void prepareLanding(GraphicsDevice device) {
        openingMesh = new SceneryMesh();
        forest = own(new ForestStands(lake));
        openingStones = new ShoreStones(fdx.files().internal("terrain/shore-stones.bin").readBytes().get(), forest);
        openingShore = new AlpineShore(openingMesh, openingStones);
        openingShore.sky();
        firstTerrain = openingMesh.count();
        openingSky = own(openingMesh.upload(device));
        openingTarget = own(new OffscreenTarget(device, true));
        var mesh = new SceneryMesh();
        Boathouse buildings = new Boathouse(mesh, lake.perches);
        buildings.cabin();
        buildings.dock();
        mesh.survey(lake, 0, true);
        buildingsAndDock = own(mesh.cells(0, mesh.count(), 9));
        buildingsAndDock.extract(device, mesh, 0, .21f);
    }

    private void prepareMountains(GraphicsDevice device) {
        var mesh = openingMesh;
        MountainBasin.build(
                mesh,
                fdx.files().internal("terrain/elevation.bin").readBytes().get(),
                fdx.files().internal("terrain/basin-ridges.bin").readBytes().get(),
                fdx.files().internal("terrain/basin-cover.bin").readBytes().get(),
                forest,
                openingStones,
                lake);
        forest.prepareTalus(fdx.files().internal("terrain/basin-talus.bin").readBytes().get());
        forest.prepareMeadows(fdx.files().internal("terrain/meadow-grass.bin").readBytes().get());
        mountains = own(mesh.cells(firstTerrain, mesh.count(), 352));
        mountains.extract(device, mesh, firstTerrain, 132, 160, lake);
        mountains.basin = forest.basin;
    }

    private void prepareGround(GraphicsDevice device) {
        var mesh = openingMesh;
        openingShore.groundSurface();
        mesh.survey(lake, firstTerrain, true);
        int firstProps = mesh.count();
        // Establish the trunk locations before fitting understory leaves around them.
        var trees = new SceneryMesh();
        new AlpineShore(trees, openingStones).forest(forest);
        int foliage = trees.partitionNeedles(0);
        needles = own(trees.cells(foliage, trees.count(), 5));
        needles.extract(device, trees, foliage, .28f);
        woodland = own(trees.cells(0, trees.count(), 5));
        woodland.extract(device, trees, 0, .32f);
        plantOuterBank();
        // Root contact shadows and flattened leaves follow the fitted shoreline props.
        var sedges = new SceneryMesh();
        openingShore.plantGround(sedges);
        shoreSedges = own(sedges.cells(0, sedges.count(), 4));
        shoreSedges.extract(device, sedges, 0, .12f);
        mesh.survey(lake, firstProps, true);
        groundCover = own(mesh.cells(firstProps, mesh.count(), 4));
        groundCover.extract(device, mesh, firstProps, .15f);
        openingShore.shadeGround(firstTerrain);
        pebbleRidge = own(mesh.pebbleRidge(device, firstTerrain));
        shoreGround = own(mesh.cells(firstTerrain, mesh.count(), 12));
        // Keep the original soil under every nearby grass crown throughout its 62 m fade.
        shoreGround.extract(device, mesh, firstTerrain, 1.18f, 66, lake);
        mistHabitat = own(MistHabitat.upload(device, lake));
    }

    private void plantOuterBank() {
        // Continue vegetation and rocks around the outer rim of the cabin peninsula.
        Random planting = new Random(4713);
        for (int i = 0; i < 11500; i++) {
            double x = -129 + planting.nextDouble() * 208,
                    z = -85 + planting.nextDouble() * 170;
            if (z > -42
                    && z < 39
                    && x > AlpineShore.coast(z) - 33
                    && x < AlpineShore.coast(z) + 5) continue;
            if (Landing.reserved(x, z, .8)) continue;
            double y = lake.plantingHeight(x, z);
            if (y > 1.1 && planting.nextDouble() < .033)
                forest.plant(p(x, y, z), 10 + 12 * planting.nextDouble(), planting);
            else
                MountainBasin.dressBank(
                        forest, planting, x, y, z, .5 + .5 * Math.sin(.16 * x + .21 * z));
        }
    }

    private void prepareDock(GraphicsDevice device) {
        var mesh = openingMesh;
        lightning(mesh);
        lightningVertices = mesh.count() - firstTerrain;
        var shore = openingShore;
        var stones = openingStones;
        var buildings = new Boathouse(mesh);
        ByteBuffer transform = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder());
        transform.putFloat(0).putFloat(0).putFloat(0).putFloat(1).putFloat(1).putFloat(0);
        identity = own(ForestStands.upload(device, transform));
        waterCapture = own(device.createBuffer(BufferDescriptor.vertex("Lake reflection capture", captureRows.capacity())));
        device.writeBuffer(waterCapture, captureRows);
        int boatFirst = mesh.count();
        buildings.canoe();
        boatMesh = own(mesh.distanceModel(device, boatFirst, .13f, 1.25f));
        waterMesh = own(new LakeSurface(device, mesh));
        firstSmoke = mesh.count();
        var mouth = Boathouse.FLUE_MOUTH;
        mesh.box(mouth.x() - 1.1, mouth.y(), mouth.z() - 1.25, 4.5, 4.4, 2.5, 20, WHITE);
        total = mesh.count();
        wildlife = own(new Wildlife());
        wildlife.prepare(device, mesh);
        own(mammals)
                .prepare(
                        device,
                        mesh,
                        fdx.files().internal("wildlife/shore-mammals.bin").readBytes().get());
        own(contacts).prepare(device, mesh);
        standCanopy = own(forest.uploadCanopy(device));
        forest.prepare(device, mesh, shore, stones, lake);
        vertices = own(mesh.upload(device));
        openingMesh = null;
        openingShore = null;
        openingStones = null;
    }

    private void loadOpening(GraphicsDevice device) {
        if (imageManager != null) imageManager.update(8, 2_000_000L);
        if (loadingStep >= 2 && crewMesh == null && !crewFailed) streamCrew(device);
        boolean compiled = advanceCompilation();
        switch (loadingStep++) {
            case -1 -> {
                prepareLanding(device);
                if (webBudget != null) {
                    imageManager = own(new DefaultAssetManager(fdx.files()));
                    ImageAssetLoader.register(imageManager);
                    for (String name : new String[]{"forest/fir-crowns.png", "forest/fir-crown-normals.png", "sky/cloud-density.png"}) {
                        openingImages.put(name, imageManager.load(AssetDescriptor.of(name, ImageData.class)).future());
                    }
                    for (String name : SCANS) openingImages.put(name, requestImage(name));
                    for (String name : OPENING_DETAILS) openingImages.put(name, requestImage(name));
                }
                requestCrew();
            }
            case 0 -> {
                prepareMountains(device);
                beginCompilation(device);
                if (webBudget != null) materialMips = own(new MaterialMipmaps(device));
            }
            case 1 -> {
                prepareGround(device);
                prepareWater(device);
            }
            case 2 -> {
                int i = mapIndex;
                String name = OPENING_MAPS[i];
                if (waitingForImage(name)) { loadingStep--; return; }
                mapIndex++;
                if (name != null && materials[i] == null)
                    materials[i] = load(device, name, i < 4 || i == 6, i == 4, true);

                if (mapIndex < OPENING_MAPS.length) loadingStep--;
            }
            case 3 -> {
                if (waitingForImage("terrain/shore-materials.jpg") || waitingForImage("structures/timber-surface.jpg")
                        || waitingForImage("terrain/moss-stones.jpg") || waitingForImage("terrain/surface-heights.png")) { loadingStep--; return; }
                prepareStone(device);
            }
            case 4 -> {
                if (waitingForImage("forest/fir-crowns.png")) { loadingStep--; return; }
                prepareCrown(device);
            }
            case 5 -> {
                if (waitingForImage("forest/fir-crown-normals.png") || waitingForImage("sky/cloud-density.png")) { loadingStep--; return; }
                prepareClouds(device);
            }
            case 6 -> {
                if (waitingForImage("terrain/basin-relief.jpg") || waitingForImage("terrain/basin-canopy.png")
                        || waitingForImage("terrain/alpine-headwall.png")
                        || waitingForImage("wildlife/bird-plumage.jpg")) { loadingStep--; return; }
                prepareLighting(device);
            }
            case 7 -> prepareRenderer(device);
            case 8 -> prepareDock(device);
            default -> {
                if (!compiled || (crewMesh == null && !crewFailed)) { loadingStep--; return; }
                prepareParameters();
                if (imageManager != null) {
                    imageManager.dispose();
                    imageManager = null;
                }
                shoreSource = null;
                if (preparingRelief(graphicsSettings.relief()))
                    activeRelief = GraphicsSettings.Relief.SCREEN;
                resetView();
                ready = true;
                hud.requestCompose();
            }
        }
    }

    private boolean waitingForImage(String name) {
        var image = openingImages.get(name);
        return image != null && !image.isDone();
    }

    private ImageData openingImage(String name) {
        var image = openingImages.remove(name);
        return image != null ? image.get() : ImageAssetLoader.decode(name, fdx.files().internal(name).readBytes().get());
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
        crewData = fdx.files().internal("canoe/paddler.bin").readBytes();
        crewColorImage = requestImage("canoe/paddler.jpg");
        crewSurfaceImage = imageManager != null ? imageManager.load(AssetDescriptor.of("canoe/paddler-surface.png", ImageData.class)).future() : requestImage("canoe/paddler-surface.png");
    }

    private void streamCrew(GraphicsDevice device) {
        if (crewData == null) requestCrew();
        if (crewData.isFailed() || crewColorImage.isFailed() || crewSurfaceImage.isFailed()) {
            fdx.logger().warn("Could not load the paddler. Reopen the menu to retry.");
            crewFailed = true;
            return;
        }
        if (paddlerColor == null && crewColorImage.isDone()) {
            paddlerColor = upload(device, "canoe/paddler.jpg", crewColorImage.get(), false, false, true);
        } else if (paddlerSurface == null && crewSurfaceImage.isDone()) {
            paddlerSurface = upload(device, "canoe/paddler-surface.png", crewSurfaceImage.get(), false, false, false);
        } else if (paddlerColor != null && paddlerSurface != null && crewData.isDone()) {
            SceneryMesh builder = new SceneryMesh();
            Paddler.build(builder, crewData.get());
            crewMesh = own(builder.distanceModel(device, 0, .052f, 2.5f));
            crewData = null;
            crewColorImage = crewSurfaceImage = null;
        }
    }

    private void requestMorning() {
        if (skies[1] != null) {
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
        } else {
            skies[1] = upload(device, "sky/morning-sky.jpg", morningImage.get(), true, false, false);
            if (morningProbe != null) probes[1] = own(ImageBasedLighting3D.create(
                    fdx.graphics().main(), ImageBasedLightingData.decode(morningProbe.get())));
            changeLight();
        }
        morningImage = null;
        morningProbe = null;
    }

    private void changeLight() {
        morning = !morning;
        canopyReady = false;
        worldReady = false;
        distantShadowReady = false;
        lastShadowTime = -1;
    }

    private void play() {
        if (!ready) return;
        hasPlayed = true;
        mainMenu = false;
        updateMenu();
    }

    private void openMenu() {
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
        orbit.enabled(active && flight == null && view == View.ORBIT);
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
        boolean changed = resized || loadingStep != previewStep || mapIndex != previewMap;
        if (!changed && elapsed < nextPreview) return;
        if (changed) hud.requestCompose();
        previewStep = loadingStep;
        previewMap = mapIndex;
        nextPreview = elapsed + .25;
        float aspect = (float) frame.width() / frame.height();
        camera.viewport(frame.width(), frame.height()).fieldOfView((float) Math.toDegrees(
                2 * Math.atan(Math.tan(Math.toRadians(22)) * Math.max(1, 1.20 / aspect)))).update();
        var pass = openingTarget.begin(frame, true);
        try {
            if (openingPipeline == null) {
                var device = fdx.graphics().main().device();
                String code = waterAndTimberSource() + fdx.files().internal("shaders/landing.wgsl").readString(StandardCharsets.UTF_8).get();
                var module = own(device.createShaderModule(ShaderModuleDescriptor.wgsl("Landing under construction", code)));
                var layout = module.reflection().requireBinding(0, 0).bufferLayout();
                openingParameters = ShaderParameterBlock.allocate(layout);
                openingProjection = layout.requireHandle("projection");
                openingEye = layout.requireHandle("eye");
                openingScans = layout.requireHandle("scans");
                openingLayers = layout.requireHandle("layers");
                openingPipeline = own(device.createRenderPipeline(RenderPipelineDescriptor.shader(module, TextureFormat.RGBA8_UNORM)
                        .renderTargetLayout(pass.compatibility().targetLayout()).vertexLayouts(VERTICES)
                        .sampledTextureCount(4).depthTestEnabled(true).depthWriteEnabled(true)));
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
            pass.setVertexBuffer(openingSky);
            pass.draw(firstTerrain, 1, 0, 0);
            if (on(MOUNTAINS) && mountains != null) mountains.draw(pass, camera, false, false, 0, 0, 0);
            if (on(LAND) && shoreGround != null) shoreGround.draw(pass, camera, false, false, 0, 0, 0);
            if (on(BUILDINGS) && shoreGround != null) buildingsAndDock.draw(pass, camera, false, false, 0, 0, 0);
        } finally {
            pass.end();
        }
    }

    private void composeMenu(UiScope ui, float available) {
        float w = Math.min(448, available - 16), inner = w - 48;
        float h = Math.min(ready ? 294 : 224, hud.uiY(fdx.displays().main().height()) - 12);
        float header = Math.min(w * .33f, h - (ready ? 132 : 72));
        ui.modal(Ui.modal("inlet").scrim(UiColor.rgba8888(0x0a171c32)).dismissOnEscape(false), modal ->
                modal.stack(Ui.modifier().size(w, h), card -> {
                    card.panel(Ui.modifier().size(w, h).style("settingsPanel"), null);
                    card.image(menuLandscape, Ui.modifier().size(w, header));
                    card.text("Cedar Inlet", Ui.modifier().offset(24, header - 62).size(inner, 54).style("inletTitle"));
                    card.panel(Ui.modifier().offset(0, header).size(w, 2).style("brass"), null);
                    if (ready) card.button(hasPlayed ? "Resume" : "Play",
                            Ui.modifier().offset(24, header + 18).size(inner, 44).style("launchButton"), this::play);
                    else {
                        String status = loadingStep >= 9 ? "Finishing scene preparation…"
                                : loadingStep >= 2 && loadingStep <= 6 ? "Loading shoreline textures…" : "Preparing the shoreline…";
                        card.text(status,
                                Ui.modifier().offset(24, header + 18).size(inner, 22).style("canoeText"));
                        card.progressBar(Ui.modifier().offset(24, header + 45).size(inner, 4),
                                Math.min(.95f, (loadingStep + 1 + mapIndex) / 20f));
                    }
                    if (ready) card.button("Settings", Ui.modifier().offset(24, header + 72).size(inner, 42).style("inletSettings"),
                            this::toggleSettings);
                }));
    }

    private void composeToolbar(UiScope ui, float uiWidth, GraphicsDevice device) {
        var relief = graphicsSettings.relief();
        boolean silhouette = relief == GraphicsSettings.Relief.SILHOUETTE;
        boolean preparingRelief = ready && preparingRelief(relief);
        if (showHelp || reliefNoticeSeconds > 0 || preparingRelief) {
            float width = silhouette ? Math.min(312, uiWidth - (showHelp ? 24 : 155)) : 226;
            String message = preparingRelief ? (silhouette ? "Preparing Silhouette POM…" : "Preparing material parallax…")
                    : silhouette && width >= 295 ? "V   Silhouette POM   ·   G   Inspect pebble bank" : "V   " + relief.label;
            ui.stack(Ui.modifier().offset(12, showHelp ? 90 : 14).size(width, 30), notice -> {
                notice.panel(Ui.modifier().size(width, 30).style("canoeHint"), null);
                notice.text(message, Ui.modifier().offset(8, 5).size(width - 14, 22).style("canoeText"));
            });
        }
        ui.stack(Ui.modifier().offset(uiWidth - 132, 17).size(66, 30), counter -> {
            counter.panel(Ui.modifier().size(66, 30).style("canoeHint"), null);
            counter.text(graphicsSettings.fpsText(), Ui.modifier().offset(7, 5).size(56, 22).style("canoeText"));
        });
        ui.button(Ui.modifier().offset(uiWidth - 58, 12).size(44, 40).semanticLabel("Menu"), this::openMenu, button ->
                button.stack(Ui.modifier().size(24, 18), icon -> {
                    for (int i = 0; i < 3; i++)
                        icon.panel(Ui.modifier().offset(1, 2 + 6 * i).size(21, 2).style("brass"), null);
                }));
        if (!showHelp) return;
        boolean narrow = uiWidth < 780;
        String line =
                flight != null
                        ? (narrow ? "WASD fly   Q/E height   F return" : "WASD fly   Q/E height   Drag to look   Wheel speed   Shift faster   V relief   F return")
                        : touch
                        ? (view == View.ORBIT && boarded
                                ? "Drag to look around"
                                : "Drag to paddle and steer")
                        : narrow
                                ? (uiWidth < 380 ? "W/S paddle   A/D steer" : "W/S paddle   A/D steer   C view")
                                : "W/S paddle   A/D steer   Drag to look   Wheel zoom   C view   F fly   R dock   V relief   H hide";
        float width = Math.min(uiWidth - 152, touch ? 196 : narrow ? 259 : 690);
        ui.stack(
                Ui.modifier().offset(12, 12).size(touch && switchRenderer != null ? 297 : width,
                        touch || switchRenderer != null ? 71 : 30),
                bar -> {
                    bar.panel(
                            Ui.modifier().size(width, 30).style("canoeHint"), null);
                    bar.text(
                            line,
                            Ui.modifier()
                                    .offset(10, 5)
                                    .size(width - 14, 22)
                                    .style("canoeText"));
                    if (touch) {
                        bar.button(
                                "View",
                                Ui.modifier().offset(0, 34).size(69, 37),
                                this::cycleView);
                        bar.button(
                                "Dock",
                                Ui.modifier().offset(74, 34).size(69, 37),
                                this::resetView);
                    }
                    if (webGpuRequested && !device.providerId().value().equals("wgpu")) {
                        bar.text("WebGL fallback", Ui.modifier().offset(touch ? 147 : 0, 38)
                                .size(150, 28).style("canoeText"));
                    } else if (switchRenderer != null) {
                        bar.button(webGpuRequested ? "Use WebGL" : "Use WebGPU",
                                Ui.modifier().offset(touch ? 147 : 0, 34)
                                .size(150, 37), switchRenderer::run);
                    }
                });
    }

    private void toggleSettings() {
        if (!ready) return;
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
        play();
        leaveFlight();
        camera.position(x, y, z).up(0, 1, 0).lookAt(lookX, lookY, lookZ).update();
        toggleFlight();
        flight.speed(1.4f);
        reliefNoticeSeconds = 3;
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
        canoe.reset();
        hull.reset();
        wildlife.reset();
        contacts.reset();
        chaseRange = 7.1f;
        bowZoom = 1f;
        lastShadowTime = -1;
        boarded = false;
        reflectedAt = Double.NEGATIVE_INFINITY;
        clearTouch();
        changeView(View.ORBIT);
        nearReady = false;
        orbit.position(3.3f, 2.91f, 16.75f, -.85f, 2.16f, -6.0f);
    }

    private void clearTouch() {
        finger = -1;
        touchDrive = touchSteer = 0;
    }

    private void cycleView() {
        if (flight != null) {
            toggleFlight();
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
            lastShadowTime = -1;
        }
        looking = false;
        orbitZoomFactor = 1f;
        lookYaw = lookPitch = 0;
        view = next;
        orbit.enabled(!mainMenu && !settingsOpen && next == View.ORBIT);
        hud.requestCompose();
    }

    private boolean pressed(Key a, Key b) {
        return !mainMenu && !settingsOpen && (fdx.input().isKeyPressed(a) || fdx.input().isKeyPressed(b));
    }

    private void navigate(float dt) {
        float drive =
                Math.clamp(
                        touchDrive
                                + (pressed(Key.W, Key.UP) ? 1 : 0)
                                - (pressed(Key.S, Key.DOWN) ? 1 : 0),
                        -1,
                        1);
        float steer =
                Math.clamp(
                        touchSteer
                                + (pressed(Key.D, Key.RIGHT) ? 1 : 0)
                                - (pressed(Key.A, Key.LEFT) ? 1 : 0),
                        -1,
                        1);
        float oldX = canoe.x, oldZ = canoe.z;
        if (!frozen && !suspended) {
            if (flight == null && view == View.ORBIT && !boarded && (drive != 0 || steer != 0)) {
                changeView(View.CHASE);
                if (!boarded) drive = steer = 0;
            }
            canoe.update(dt, flight == null ? drive : 0, flight == null ? -steer : 0,
                    flight == null && pressed(Key.SHIFT_LEFT, Key.SHIFT_RIGHT), lake);
        }
        hull.update(elapsed, frozen || suspended ? 0 : dt, canoe);
        paddle.update(canoe, hull, elapsed, boarded, lake);
        if (flight != null) {
            flight.update(suspended ? 0 : dt);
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
        float pitch = .3f + lookPitch;
        float behind = chaseRange * (float) Math.cos(pitch);
        float height = .80f + hull.heave * .35f;
        float camX = canoe.x - aimX * behind, camZ = canoe.z - aimZ * behind;
        float y = height + chaseRange * (float) Math.sin(pitch);
        for (int i = 1; i <= 8; i++) {
            float t = i / 8f;
            float clearance =
                    lake.height(canoe.x - aimX * behind * t, canoe.z - aimZ * behind * t) + .46f;
            y = Math.max(y, height + (clearance - height) / t);
        }
        camera.position(camX, y, camZ)
                .up(0, 1, 0)
                .lookAt(canoe.x + aimX * 1.55f, height, canoe.z + aimZ * 1.55f)
                .update();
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

    // The two static cascades share a colour atlas. Clear only the local tile on an update.
    private RenderPass beginLocalShadow(GraphicsFrame frame) {
        if (localShadowPass == null) {
            localShadowPass =
                    new RenderPassDescriptor()
                            .label("Local static shadow")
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
        var pass = frame.commandEncoder().beginRenderPass(localShadowPass);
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
            pass.setViewport(SHADOW_SIZE, 0, SHADOW_SIZE, SHADOW_SIZE);
            pass.setPipeline(clearShadowTile);
            pass.draw(3, 1, 0, 0);
            return pass;
        } catch (RuntimeException | Error error) {
            pass.end();
            throw error;
        }
    }

    // Full-resolution tangent normals and roughness, followed by two half-width AO panels.
    private Texture loadShoreMaterial(GraphicsDevice device) {
        String name = "terrain/shore-materials.jpg";
        var packed = openingImage(name);
        int width = packed.width(), height = packed.height() * 4 / 5;
        ByteBuffer rgba = packed.rgba();
        for (int y = 0; y < height; y++) {
            int row = (height + (y / 2) % (height / 4)) * width + (y >= height / 2 ? width / 2 : 0);
            for (int x = 0; x < width; x++)
                rgba.put(4 * (y * width + x) + 3, rgba.get(4 * (row + x / 2)));
        }
        rgba.limit(4 * width * height);
        return upload(device, name, new ImageData(width, height, rgba), false, false, false);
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
        var descriptor = TextureDescriptor.rgba8(name, image.width(), image.height())
                .wrap(tile ? TextureWrap.REPEAT : TextureWrap.CLAMP_TO_EDGE)
                .mipLevelCount(TextureMipmaps.levelCount(image.width(), image.height()))
                .filters(TextureFilter.LINEAR, TextureFilter.LINEAR, TextureMipmapFilter.LINEAR);
        if (materialMips != null) return own(materialMips.upload(fdx.graphics().main().currentFrame(), descriptor, image, srgb, alpha));
        var levels = TextureMipmaps.rgba8(image.rgba(), image.width(), image.height(), srgb, alpha);
        Texture result = own(device.createTexture(descriptor));
        device.writeTextureMipLevels(result, levels);
        return result;
    }

    private <T extends Disposable> T own(T resource) {
        owned.add(resource);
        return resource;
    }

    @Override
    public void render() {
        GraphicsFrame frame = fdx.graphics().main().currentFrame();
        if (materialMips != null) materialMips.afterSubmission();
        int width = frame.width(), height = frame.height();
        if (width <= 0 || height <= 0) return;
        float dt = Math.min(.15f, Math.max(0, fdx.app().deltaTime()));
        if (outputWidth != width || outputHeight != height) {
            outputWidth = width;
            outputHeight = height;
            hud.requestCompose();
        }
        graphicsSettings.saveChanges();
        if (!ready) {
            boolean first = loadingStep == -1;
            if (first) loadOpening(fdx.graphics().main().device());
            drawOpening(frame, dt);
            var backdrop = frame.commandEncoder().beginRenderPass(mainPass.colorLoadOp(LoadOp.clear(.046f, .096f, .104f, 1))
                    .colorAttachment(frame.colorAttachment()));
            backdrop.end();
            hud.update(dt);
            hud.render();
            if (!first) loadOpening(fdx.graphics().main().device());
            return;
        }
        graphicsSettings.measureFrame();
        if (compiling[PARALLAX_PIPELINE] != null && compiling[PARALLAX_PIPELINE].isDone()) {
            finishCompilation(PARALLAX_PIPELINE);
            hud.requestCompose();
        }
        var requested = graphicsSettings.relief();
        if ((requested == GraphicsSettings.Relief.SILHOUETTE && preparingRelief(requested))
                || compiling[RIDGE_PIPELINE] != null || compiling[RIDGE_MAP] != null) advanceRidge(requested);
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
            reliefNoticeSeconds = 2.5;
            hud.requestCompose();
        } else if (reliefNoticeSeconds > 0 && (reliefNoticeSeconds -= dt) <= 0) hud.requestCompose();
        if (openingTarget != null) {
            openingTarget.dispose();
            openingSky.dispose();
            openingTarget = null;
        }
        if (morningImage != null) finishMorning(fdx.graphics().main().device());
        var quality = graphicsSettings.quality();
        boolean full = quality == GraphicsSettings.Quality.FULL;
        boolean economical = quality == GraphicsSettings.Quality.PERFORMANCE;
        bankScale = full ? 1 : economical ? .55f : .8f;
        int sceneWidth = graphicsSettings.scenePixels(width);
        int sceneHeight = graphicsSettings.scenePixels(height);
        float cloudDivisor = Math.max(full ? 3.5f : economical ? 5.5f : 4.25f,
                Math.max(sceneWidth, sceneHeight) / (full ? 700f : economical ? 320f : 512f));
        // Preserve the main chart's angular texel density across the wider guard band.
        cloudWidth = Math.max(1, (int) Math.ceil(sceneWidth * (1.16f / 1.04f) / cloudDivisor));
        cloudHeight = Math.max(5, (int) Math.ceil(sceneHeight * (1.16f / 1.04f) / cloudDivisor));
        parameters.setFloat4(atmosphere, on(FOG) ? 1 : 0, on(BOUNCE) ? 1 : 0, cloudWidth, cloudHeight);
        float detail = economical ? .5f : 1f;
        if (!full && !economical && webBudget != null)
            detail = webBudget.scale(sceneWidth, sceneHeight, frozen || suspended ? 0 : dt);
        if (!frozen && !suspended) {
            elapsed += dt;
        }
        // Keep the cabin and the dock in the opening composition when the browser is narrow.
        double halfFov =
                Math.tan(Math.toRadians(view == View.ORBIT ? 22 : 32))
                        * (view == View.BOW ? bowZoom : 1)
                        * Math.max(1, 1.20 * height / width);
        camera.viewport(width, height).fieldOfView((float) Math.toDegrees(2 * Math.atan(halfFov)));
        geometryScale += (detail - geometryScale) * Math.min(1, dt * 2);
        float targetFocal = (float) (.5 * sceneHeight / halfFov) * geometryScale;
        // Zoom and view changes may be instantaneous. Give the geometry time to cross-fade.
        float ratio = (float) Math.exp(1.8 * Math.min(dt, 1. / 30));
        focalPixels = focalPixels > 0 ? Math.clamp(targetFocal, focalPixels / ratio, focalPixels * ratio) : targetFocal;
        applySceneFeatures();
        navigate(dt);
        boolean nearbyRidge = activeRelief == GraphicsSettings.Relief.SILHOUETTE && on(LAND) && pebbleRidge.nearby(camera);
        if (nearbyRidge != traceRidge) {
            traceRidge = nearbyRidge;
            mainBank.invalidate();
            mirrorBank.invalidate();
            reflectedAt = Double.NEGATIVE_INFINITY;
        }
        var device = fdx.graphics().main().device();
        if (traceRidge && ridgeHeights == null) buildRidgeHeightMap(frame, device);
        if (canoe.simulateWake) {
            contacts.update(elapsed, frozen || suspended ? 0 : dt, canoe, paddle, boarded, lake,
                    camera.position().x(), camera.position().z());
            canoe.wake.upload(device, wakeMap);
            contacts.upload(device);
        }
        if (wildlife.airborne || wildlife.fish) {
            wildlife.update(elapsed, frozen || suspended ? 0 : dt, canoe, lake);
            wildlife.upload(device, camera, focalPixels);
        }
        if (on(ANIMALS)) {
            mammals.update(frozen || suspended ? 0 : dt, canoe, lake);
            mammals.upload(device, camera, focalPixels);
            for (int i = 0; i < mammalSlopes.length; i++) {
                var first = mammals.animals[2 * i];
                var second = mammals.animals[Math.min(2 * i + 1, mammals.animals.length - 1)];
                parameters.setFloat4(mammalSlopes[i], (float) first.slopeX, (float) first.slopeZ,
                        (float) second.slopeX, (float) second.slopeZ);
            }
        }
        float cx = flight != null || view == View.ORBIT ? camera.position().x() : canoe.x;
        distantBoat = boatMesh.distant(camera, focalPixels, canoe.x, hull.heave, canoe.z, 1, distantBoat);
        if (crewMesh != null) distantCrew = crewMesh.distant(camera, focalPixels, canoe.x, hull.heave + .8, canoe.z, 1, distantCrew);
        float cz = flight != null || view == View.ORBIT ? camera.position().z() : canoe.z;
        if (forest.updateFloor(lake, camera)) {
            localStaticReady = false;
            canopyReady = false;
            if (mainBank.local) mainBank.invalidate();
            if (mirrorBank.local) mirrorBank.invalidate();
        }
        if (!nearReady || Math.abs(cx - nearX) > 12 || Math.abs(cz - nearZ) > 12) {
            nearX = Math.round(cx / 8) * 8;
            nearZ = Math.round(cz / 8) * 8;
            nearY = (float) Math.max(0., lake.floorHeight(nearX, nearZ));
            nearReady = true;
            localStaticReady = false;
            lastShadowTime = -1;
        }
        if (!farCentered || Math.abs(cx - farX) > 112 || Math.abs(cz - farZ) > 112) {
            farCentered = true;
            farX = Math.round(cx / 64) * 64;
            farZ = Math.round(cz / 64) * 64;
            farY = (float) Math.max(0., lake.floorHeight(farX, farZ));
            basinBedReady = false;
            distantShadowReady = false;
        }
        if (on(SKY)) clouds.update(
                frame,
                cloudDensity,
                morning,
                on(CLOUDS),
                on(SUN),
                elapsed,
                camera.position().x(),
                camera.position().y(),
                camera.position().z());
        camera.combined().copyValues(matrix, 0);
        effects.edgeSmoothing(!full && !economical).bloom(.9f, economical || !on(BLOOM) ? 0 : .095f);
        effects.resize(sceneWidth, sceneHeight);
        radiance.resize(sceneWidth, sceneHeight);
        // Rough water filters reflected radiance. Keep the surface, normal and sun highlight
        // native.
        float mirrorScale = full ? .75f : economical
                ? Math.min(.45f, Math.min(800f / sceneWidth, 450f / sceneHeight))
                : Math.min(.65f, Math.min(1280f / sceneWidth, 720f / sceneHeight));
        lakeInView = on(LAKE) && waterMesh.inView(camera);
        boolean reflect = lakeInView && on(MIRROR);
        if (reflect) mirror.resize(
                Math.max(1, Math.round(radiance.width() * mirrorScale)),
                Math.max(1, Math.round(radiance.height() * mirrorScale)));
        boolean sunShadows = on(SUN) && on(SHADOWS);
        if (sunShadows && !worldReady) {
            draw(worldShadows.begin(frame, true), WORLD_SHADOW);
            worldReady = true;
        }
        if (sunShadows && !distantShadowReady) {
            draw(distantShadows.begin(frame, true), BASIN_SHADOW);
            localStaticReady = false;
            distantShadowReady = true;
        }
        boolean refreshedShadow = sunShadows && !localStaticReady;
        if (refreshedShadow) {
            draw(beginLocalShadow(frame), STATIC_SHADOW);
            localStaticReady = true;
        }
        if (sunShadows && lastShadowTime != elapsed) {
            draw(beginMovingShadows(frame), SUN_SHADOW);
            lastShadowTime = elapsed;
        }
        // Each survey retains its own projection until its next update.
        boolean needCanopy = (on(SHADOWS) || on(BOUNCE)) && (canopyX != nearX || canopyZ != nearZ);
        boolean needBed = bedX != nearX || bedZ != nearZ;
        if ((on(SHADOWS) || on(BOUNCE)) && (!canopyReady || (needCanopy && !refreshedShadow))) {
            canopyX = nearX;
            canopyY = nearY;
            canopyZ = nearZ;
            canopyReady = true;
            draw(overhead.begin(frame, true), OVERHEAD);
            var irradiancePass = shoreIrradiance.begin(frame, false);
            try {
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
        if (lakebed() && (!bedReady || (needBed && !needCanopy && !refreshedShadow))) {
            bedX = nearX;
            bedZ = nearZ;
            bedReady = true;
            draw(bed.begin(frame, true), LOCAL_BED);
        }
        if (lakebed() && !basinBedReady) {
            draw(basinBed.begin(frame, true), BASIN_BED);
            basinBedReady = true;
        }
        if (aerialPerspective.resize(Math.max(1024, CloudSky.chartWidth(cloudWidth)), 512 + cloudHeight + reflectedCloudSize(cloudHeight)))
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
        if (resetAir || driftingAir) {
            // The two world-space mist charts advect slowly and do not depend on the eye.
            // Camera movement only invalidates the directional scattering tiles.
            updateAirColumns = resetAir || elapsed - airColumnsAt >= .24;
            draw(aerialPerspective.begin(frame, false), AERIAL_PERSPECTIVE);
            if (updateAirColumns) airColumnsAt = elapsed;
            airTime = elapsed;
            airX = airEye.x();
            airY = airEye.y();
            airZ = airEye.z();
            airMorning = morning;
            airEconomical = economical;
        }
        int fishDivisor = economical ? 4 : 2;
        if (lakeInView && wildlife.fish) {
            fishView.resize(Math.max(1, sceneWidth / fishDivisor), Math.max(1, sceneHeight / fishDivisor));
            draw(fishView.begin(frame, true), Wildlife.FISH_PASS);
        }
        if (on(MOUNTAINS)) forest.basin.update(camera.position().x(), camera.position().y(), camera.position().z());
        boolean cacheScenery = radiance.color().format() == TextureFormat.RGBA16_FLOAT;
        boolean mainForestUpdated = forest.prepareView(device, camera, false, focalPixels, false,
                cacheScenery ? Backdrop.liveCanopyRadius(focalPixels, Math.max(1, Math.round(radiance.height() * bankScale))) : 0, mainBank);
        boolean mainCapture = prepareBackdrop(frame, radiance, MAIN, cacheScenery);
        float nextMirrorScale = full ? 1 : reflectionBudget.update(frozen || suspended ? 0 : dt);
        // March this frame's water rays through the last wide capture in its own coordinates.
        // Give the primary view its capture frame. A valid reflected depth image can
        // cover another display interval without moving the reflection on the waves.
        double mirrorAge = economical ? .066 : mainCapture ? .052 : 1. / 30;
        boolean reuseMirror = elapsed >= reflectedAt && elapsed - reflectedAt < mirrorAge
                && elapsed - lastStrike > 1 && reflectedMorning == morning
                && reflectedWidth == mirror.width() && reflectedHeight == mirror.height()
                && mirrorCoversCamera();
        if (reflect && !reuseMirror) {
            reflectedAt = elapsed;
            reflectedMorning = morning;
            reflectedWidth = mirror.width();
            reflectedHeight = mirror.height();
            reflectionScale = nextMirrorScale;
            float viewFov = camera.fieldOfView();
            camera.inverseViewMatrix().copyValues(reflectedBasis, 0);
            reflectedFov = viewFov;
            reflectedAspect = camera.viewportWidth() / camera.viewportHeight();
            reflectedMinTrace = 1 + 2 * (float) Math.cos(Math.toRadians(Math.min(6, viewFov * .12)));
            camera.fieldOfView((float) Math.toDegrees(2 * Math.atan(halfFov / MIRROR_SCALE))).update();
            camera.combined().copyValues(matrix, 0);
            var sourceEye = camera.position();
            // Clip X, Y and W in reflected world coordinates, plus the origin of the depth survey.
            captureRows.clear();
            captureRows.putFloat(matrix[0]).putFloat(-matrix[4]).putFloat(matrix[8]).putFloat(sourceEye.x());
            captureRows.putFloat(matrix[1]).putFloat(-matrix[5]).putFloat(matrix[9]).putFloat(-sourceEye.y());
            captureRows.putFloat(matrix[3]).putFloat(-matrix[7]).putFloat(matrix[11]).putFloat(sourceEye.z());
            captureRows.flip();
            device.writeBuffer(waterCapture, captureRows);
            float mainFocalPixels = focalPixels;
            focalPixels *= MIRROR_SCALE * mirror.height() / radiance.height();
            forest.prepareView(device, camera, true, focalPixels, mainForestUpdated,
                    cacheScenery ? Backdrop.liveCanopyRadius(focalPixels, Math.max(1, Math.round(mirror.height() * bankScale))) : 0, mirrorBank);
            prepareBackdrop(frame, mirror, REFLECTION, cacheScenery);
            drawView(frame, mirror, REFLECTION, cacheScenery);
            focalPixels = mainFocalPixels;
            camera.fieldOfView(viewFov).update();
            camera.combined().copyValues(matrix, 0);
        }
        drawView(frame, radiance, MAIN, cacheScenery);
        if (cacheScenery && reflect && (flight != null || boarded && Math.abs(canoe.speed) > .5f)) mirrorBank.staggerTravelAfter(mainBank);
        effects.process(
                frame,
                mainRelief.color(radiance),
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
        hud.render();
        if (on(BOAT) && crewMesh == null && !crewFailed) streamCrew(device);
        if (exitAfterFrames > 0 && ++frames >= exitAfterFrames) fdx.app().requestExit();
    }

    private boolean mirrorCoversCamera() {
        if (camera.fieldOfView() != reflectedFov || camera.viewportWidth() / camera.viewportHeight() != reflectedAspect) return false;
        var eye = camera.position();
        float dx = eye.x() - reflectedBasis[12], dy = eye.y() - reflectedBasis[13], dz = eye.z() - reflectedBasis[14];
        // All reflected land lies behind the lake plane. Its nearest possible depth grows with
        // altitude. Reserve half the capture's narrower guard band for rotation and wave normals.
        double guard = Math.tan(Math.toRadians(reflectedFov) * .5) * Math.min(1, reflectedAspect) * (.5 / MIRROR_SCALE - .5);
        double clearance = Math.max(0, Math.min(eye.y(), reflectedBasis[13]) - 2);
        double travel = Math.max(.22, Math.min(6, clearance * guard));
        if (dx * dx + dy * dy + dz * dz > travel * travel) return false;
        var basis = camera.inverseViewMatrix();
        float trace = 0;
        for (int col = 0; col < 3; col++) for (int row = 0; row < 3; row++)
            trace += basis.get(row, col) * reflectedBasis[4 * col + row];
        return trace >= reflectedMinTrace;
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
        worldReady = distantShadowReady = localStaticReady = canopyReady = bedReady = basinBedReady = false;
        lastShadowTime = -1;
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
        parameters.setFloat4(debugLake, wildlife.fish ? 1 : 0, on(MIRROR) ? 1 : 0,
                canoe.simulateWake ? 1 : 0, lakebed() ? 1 : 0);
        radiance.clearColor(.018f, .025f, .03f, 1);
        mirror.clearColor(.018f, .025f, .03f, 1);
    }

    private Texture environmentSky() {
        return on(SKY) ? clouds.texture() : materials[5];
    }

    private static int reflectedCloudSize(int size) {
        return (size + 1) / 2;
    }

    private boolean prepareBackdrop(GraphicsFrame frame, OffscreenTarget target, int mode, boolean cacheScenery) {
        var bank = mode == MAIN ? mainBank : mirrorBank;
        boolean cloudUpdate = on(SKY) && on(CLOUDS) && clouds.updateView(frame, camera, cloudDensity, mode == REFLECTION,
                morning, on(SUN), elapsed, aerialPerspective,
                mode == MAIN ? cloudWidth : reflectedCloudSize(cloudWidth),
                mode == MAIN ? cloudHeight : reflectedCloudSize(cloudHeight),
                512 + (mode == MAIN ? 0 : cloudHeight), mountains);
        if (cloudUpdate) {
            // Only surfaces reached through the cloud layer change when the cloud chart moves.
            // From the shore the distant peaks follow the bank's regular lighting refresh.
            float cloudEye = mode == REFLECTION ? -camera.position().y() : camera.position().y();
            if (cloudEye > 820) bank.invalidate();
        }
        if (cacheScenery && bank.refresh(camera, target, bankScale, focalPixels, elapsed, morning, lastStrike,
                        bankScale == 1 && !boarded && flight == null && view == View.ORBIT,
                        mode == MAIN ? 0 : .09, cloudUpdate)) {
            float w = camera.viewportWidth(), h = camera.viewportHeight(), fov = camera.fieldOfView();
            bank.beginCapture(camera);
            camera.combined().copyValues(matrix, 0);
            drawingBank = true;
            cacheBank = true;
            try {
                draw(bank.image.begin(frame, true), mode);
            } finally {
                drawingBank = false;
                cacheBank = false;
                camera.viewport(w, h).fieldOfView(fov).update();
                camera.combined().copyValues(matrix, 0);
            }
            return true;
        }
        return cloudUpdate;
    }

    private void drawView(GraphicsFrame frame, OffscreenTarget target, int mode, boolean cacheScenery) {
        cacheBank = cacheScenery;
        try {
            draw(target.begin(frame, true), mode);
        } finally {
            cacheBank = false;
        }
        if (usesScreenRelief()) drawScreenRelief(frame, target, mode == REFLECTION);
    }

    private void advanceRidge(GraphicsSettings.Relief selected) {
        for (int slot = 0; slot < ridgeRequests.length; slot++) {
            int index = RIDGE_PIPELINE + slot;
            var request = ridgeRequests[slot];
            if (request != null && selected == GraphicsSettings.Relief.SILHOUETTE) {
                var device = fdx.graphics().main().device();
                if (device.shaderPreparationCapabilities().equals(ShaderPreparationCapabilities.UNAVAILABLE)) {
                    var module = own(device.createShaderModule(request.sourceDescriptor()));
                    pipelines[index] = own(device.createRenderPipeline(request.pipelineDescriptor(module)));
                } else {
                    compiling[index] = device.prepareRenderPipeline(request);
                }
                ridgeRequests[slot] = null;
            }
            var operation = compiling[index];
            if (operation != null) {
                operation.advanceLoading();
                if (operation.isDone()) {
                    finishCompilation(index);
                    reliefNoticeSeconds = 3;
                    hud.requestCompose();
                }
            }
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
            pass.setTextureBinding(1, 20, stoneAlbedo);
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.end();
        }
    }

    private boolean preparingRelief(GraphicsSettings.Relief mode) {
        return (mode == GraphicsSettings.Relief.PARALLAX && pipelines[PARALLAX_PIPELINE] == null)
                || (mode == GraphicsSettings.Relief.SILHOUETTE && (pipelines[RIDGE_PIPELINE] == null || pipelines[RIDGE_MAP] == null));
    }

    private boolean usesScreenRelief() {
        return activeRelief == GraphicsSettings.Relief.SCREEN || activeRelief == GraphicsSettings.Relief.SILHOUETTE;
    }

    private void drawScreenRelief(GraphicsFrame frame, OffscreenTarget target, boolean reflected) {
        ReliefView view = reflected ? reflectedRelief : mainRelief;
        float scale = reflected ? reflectionScale : 1f;
        float pixels = focalPixels * scale / .65f;
        // Use the maximum physical depth in each batch, including the cabin's granite chimney.
        float terrainRadius = pixels * .082f, shoreRadius = pixels * .12f, trunkRadius = pixels * .048f;
        boolean structures = on(BUILDINGS) && buildingsAndDock.hasSurfaceWithin(camera, reflected, terrainRadius);
        boolean shore = on(LAND) && shoreGround.hasSurfaceWithin(camera, reflected, shoreRadius);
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
            field.setViewport(0, 0, width, height);
            field.setPipeline(pipelines[RELIEF_FIELD]);
            field.setParameterBlock(0, 0, parameters);
            field.setVertexBuffer(1, identity);
            field.setTextureBinding(1, 0, materials[0]);
            field.setTextureBinding(1, 12, materials[6]);
            field.setTextureBinding(1, 20, stoneAlbedo);
            field.setTextureBinding(1, 30, aerialPerspective.color());
            if (structures) buildingsAndDock.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, terrainRadius);
            if (shore) shoreGround.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, shoreRadius);
            if (woods) woodland.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, trunkRadius);
            if (stands) forest.drawReliefTrunks(field, reflected, trunkRadius);
            if (basin) {
                field.setVertexBuffer(1, identity);
                field.setTextureBinding(1, 0, materials[7]);
                mountains.drawLayer(field, camera, reflected, eye.x(), eye.z(), -1, terrainRadius);
            }
        } finally {
            field.end();
        }
        RenderPass resolve = view.output.begin(frame, false);
        try {
            resolve.setPipeline(pipelines[RELIEF_RESOLVE]);
            resolve.setParameterBlock(0, 0, parameters);
            resolve.setTextureBinding(1, 0, target.color());
            resolve.setTextureBinding(1, 4, view.field.color());
            resolve.draw(3, 1, 0, 0);
        } finally {
            resolve.end();
        }
    }

    /** One reusable displacement field per view. The lit depth attachment rejects hidden surfaces. */
    private static final class ReliefView {
        OffscreenTarget field, output;
        RenderPassDescriptor fieldPass;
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
                fieldPass = RenderPassDescriptor.color(field.color().view(), LoadOp.clear(0, 0, 0, 0), StoreOp.store())
                        .depthStencilAttachment(RenderPassDepthStencilAttachment.of(sceneDepth.view(),
                                LoadOp.load(), StoreOp.store(), LoadOp.load(), StoreOp.store()));
            }
        }

        Texture color(OffscreenTarget source) {
            return applied ? output.color() : source.color();
        }

        void dispose() {
            if (field != null) field.dispose();
            if (output != null) output.dispose();
            field = output = null;
            fieldPass = null;
            sceneDepth = null;
            applied = false;
        }

    }

    private static String vertexEntry(int index) {
        return switch (index) {
            case SKY_PIPELINE -> "skyVertex";
            case AIR_PIPELINE, IRRADIANCE_PIPELINE -> "airVertex";
            case WATER_PIPELINE -> "waterVertex";
            case FOLIAGE_PIPELINE, SCENERY_PIPELINE, PARALLAX_PIPELINE -> "sceneryVertex";
            case RELIEF_FIELD -> "reliefVertex";
            case RELIEF_RESOLVE -> "reliefResolveVertex";
            case RIDGE_PIPELINE -> "ridgeVertex";
            case RIDGE_MAP -> "ridgeMapVertex";
            case SEDGE_PIPELINE, SEDGE_EDGE_PIPELINE -> "sedgeVertex";
            case GRASS_PIPELINE -> "grassVertex";
            default -> "vertexMain";
        };
    }

    private static String fragmentEntry(int index) {
        return switch (index) {
            case SKY_PIPELINE -> "skyFragment";
            case AIR_PIPELINE -> "airFragment";
            case IRRADIANCE_PIPELINE -> "irradianceFragment";
            case WATER_PIPELINE -> "waterFragment";
            case FOLIAGE_PIPELINE -> "crownFragment";
            case SEDGE_PIPELINE -> "sedgeFragment";
            case SEDGE_EDGE_PIPELINE -> "sedgeEdgeFragment";
            case GRASS_PIPELINE -> "grassFragment";
            case SUN_SHADOW -> "surveyFragment";
            case PARALLAX_PIPELINE -> "parallaxFragment";
            case RELIEF_FIELD -> "reliefField";
            case RELIEF_RESOLVE -> "reliefResolve";
            case RIDGE_PIPELINE -> "ridgeFragment";
            case RIDGE_MAP -> "ridgeMapFragment";
            case SMOKE_PIPELINE -> "mistFragment";
            default -> "fragmentMain";
        };
    }

    private RenderPipelineDescriptor pipelineState(int index, RenderTargetLayout target) {
        TextureFormat color = target.colorFormat(0);
        boolean translucent = index == SMOKE_PIPELINE || index == SEDGE_EDGE_PIPELINE;
        var state = new RenderPipelineDescriptor().label("Cedar Inlet pass " + index)
                .vertexEntryPoint(vertexEntry(index)).fragmentEntryPoint(fragmentEntry(index))
                .renderTargetLayout(target).vertexLayouts(VERTICES, INSTANCES)
                .colorTargets(translucent ? ColorTargetState.alpha(color) : ColorTargetState.opaque(color))
                .depthTestEnabled(true).depthWriteEnabled(!translucent && index != RELIEF_FIELD);
        if (index == RIDGE_PIPELINE) state.vertexLayouts(PebbleRidge.CORNERS, PebbleRidge.FACES);
        if (index == WATER_PIPELINE) state.vertexLayouts(VERTICES, WATER_CAPTURE);
        return state;
    }

    private String waterAndTimberSource() {
        return LakeWaves.shaderConstants() + readShader("wind-waves") + readShader("timber");
    }

    private String readShader(String name) {
        return fdx.files().internal("shaders/" + name + ".wgsl").readString(StandardCharsets.UTF_8).get();
    }

    private void beginCompilation(GraphicsDevice device) {
        cloudSource = readShader("cloud-volume");
        shoreSource = ShoreShaders.source(cloudSource, readShader("wind-waves"), readShader("timber"),
                readShader("shore"), readShader("surface-relief"));
        boolean webGpu = device.providerId().value().equals("wgpu");
        var preparation = device.shaderPreparationCapabilities();
        pollParallax = webBudget != null && !preparation.pipelineCache()
                && preparation.nativeExecution() == ShaderPreparationCapabilities.Execution.DRIVER_POLLING;
        ShoreShaders library = null;
        if (webBudget != null) {
            var asset = fdx.files().internal(ShoreShaders.ASSET);
            if (asset.exists()) {
                try {
                    library = ShoreShaders.read(asset.readBytes().get(), shoreSource, webGpu);
                    if (library == null) fdx.logger().warn("Shoreline stages are out of date. Compiling from source.");
                } catch (java.io.IOException error) {
                    fdx.logger().warn("Could not read the shoreline stages: " + error.getMessage());
                }
            }
        }
        var target = RenderTargetLayout.of(new TextureFormat[]{EffectQuality.bestSupported(device.capabilities()).sceneFormat()},
                TextureFormat.DEPTH32_FLOAT, 1);
        var survey = RenderTargetLayout.of(new TextureFormat[]{TextureFormat.RGBA8_UNORM}, TextureFormat.DEPTH32_FLOAT, 1);
        for (int index : new int[]{MAIN, SCENERY_PIPELINE, FOLIAGE_PIPELINE, WATER_PIPELINE, SUN_SHADOW, SMOKE_PIPELINE, AIR_PIPELINE, SKY_PIPELINE, IRRADIANCE_PIPELINE, SEDGE_PIPELINE, SEDGE_EDGE_PIPELINE, GRASS_PIPELINE, PARALLAX_PIPELINE, RELIEF_FIELD, RELIEF_RESOLVE, RIDGE_PIPELINE, RIDGE_MAP}) {
            var source = ShaderModuleDescriptor.wgsl("Cedar Inlet " + index, shoreSource)
                    .entryPoints(vertexEntry(index), fragmentEntry(index));
            if (library != null) source = library.prepare(source, webGpu);
            boolean irradiance = index == IRRADIANCE_PIPELINE;
            var atlasFormat = irradiance || index == RIDGE_MAP ? TextureFormat.RGBA8_UNORM : target.colorFormat(0);
            var state = index == AIR_PIPELINE || irradiance
                    ? new RenderPipelineDescriptor().label(irradiance ? "Shore diffuse irradiance" : "Lake aerial perspective")
                            .vertexEntryPoint(vertexEntry(index)).fragmentEntryPoint(fragmentEntry(index))
                            .colorTargets(ColorTargetState.opaque(atlasFormat))
                            .renderTargetLayout(RenderTargetLayout.color(atlasFormat))
                            .depthTestEnabled(false).depthWriteEnabled(false)
                    : index == RELIEF_RESOLVE || index == RIDGE_MAP ? new RenderPipelineDescriptor()
                            .label(index == RIDGE_MAP ? "Cache pebble bank heights" : "Resolve screen-space displacement")
                            .vertexEntryPoint(vertexEntry(index)).fragmentEntryPoint(fragmentEntry(index))
                            .renderTargetLayout(RenderTargetLayout.color(atlasFormat)).colorTargets(ColorTargetState.opaque(atlasFormat))
                            .depthTestEnabled(false).depthWriteEnabled(false)
                    : pipelineState(index, index == SUN_SHADOW || index == RELIEF_FIELD ? survey : target);
            if (index == RIDGE_PIPELINE || index == RIDGE_MAP) {
                // Link this experimental material only when selected.
                ridgeRequests[index - RIDGE_PIPELINE] = new ShaderPipelineRequest(source, state, ShaderPassId.FORWARD, 0);
                continue;
            }
            if (device.shaderPreparationCapabilities().equals(ShaderPreparationCapabilities.UNAVAILABLE)) {
                var module = own(device.createShaderModule(source));
                pipelines[index] = own(device.createRenderPipeline(state.shaderModule(module)));
                if (index == MAIN) sceneLayout = module.reflection().requireBinding(0, 0).bufferLayout();
            } else {
                var request = new ShaderPipelineRequest(source, state,
                        ShaderPassId.FORWARD, 0);
                compiling[index] = device.prepareRenderPipeline(request);
            }
        }
    }

    private boolean advanceCompilation() {
        boolean finished = true;
        for (int i = 0; i < compiling.length; i++) {
            var operation = compiling[i];
            if (operation == null) continue;
            operation.advanceLoading();
            if (operation.isDone()) finishCompilation(i);
            else if (!(i == PARALLAX_PIPELINE && pollParallax && operation.phase() == ShaderPreparationPhase.PIPELINE)) finished = false;
        }
        return finished;
    }

    private void finishCompilation(int index) {
        var operation = compiling[index];
        try {
            var pass = own(operation.finish()).pass();
            pipelines[index] = pass.pipeline();
            if (index == MAIN) sceneLayout = pass.resourceLayout().require(0, 0).bufferLayout();
        } finally {
            compiling[index] = null;
            operation.dispose();
        }
    }

    private RenderPipeline pipeline(int index) {
        if (index == SCENERY_PIPELINE && activeRelief == GraphicsSettings.Relief.PARALLAX) return pipelines[PARALLAX_PIPELINE];
        return pipelines[index == REFLECTION ? MAIN : index == OVERHEAD ? SUN_SHADOW : index];
    }

    private void draw(RenderPass pass, int mode) {
        try {
            if (mode == REFLECTION && !drawingBank)
                pass.setViewport(0, 0, Math.max(1, Math.round(mirror.width() * reflectionScale)),
                        Math.max(1, Math.round(mirror.height() * reflectionScale)));
            var range = camera.clipDepthRange();
            parameters.setFloat4(hullState, hull.heave, hull.heel, hull.trim, focalPixels);
            parameters.setFloat4(surfaceRelief, traceRidge ? camera.near() : 0,
                    graphicsSettings.quality() == GraphicsSettings.Quality.PERFORMANCE ? -1 : 0,
                    activeRelief == GraphicsSettings.Relief.CURRENT ? 0 : 1,
                    traceRidge && (mode == MAIN || mode == REFLECTION) ? (range.isZeroToOne() ? 1 : 2) : 0);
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
            parameters.setFloat4(surveyCenters, nearX, nearZ, farX, farZ);
            parameters.setFloat4(surveyHeights, nearY, farY, canopyY, on(TREES) ? 1 : 0);
            parameters.setFloat4(localMaps, canopyX, canopyZ, bedX, bedZ);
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
            parameters.setFloat4(illumination, LANTERN.x(), on(BUILDINGS) ? LANTERN.y() : -1000, LANTERN.z(), flash);
            ImageBasedLighting3D probe = probes[morning ? 1 : 0];
            CloudSky.sunlight(parameters, sunDirection, morning);
            parameters.setFloatMatrix(cloudProjection, clouds.projection(mode == REFLECTION), 0);
            parameters.setFloat4(
                    sunRadiance,
                    on(SUN) ? (morning ? 4.15f : 6.65f) : 0,
                    on(SUN) ? (morning ? 4.06f : 5.81f) : 0,
                    on(SUN) ? (morning ? 3.82f : 4.67f) : 0,
                    probe == null ? -1 : probe.specularTexture().mipLevelCount() - 1);
            if (mode == AERIAL_PERSPECTIVE) {
                CloudSky.setAtlasViewport(pass, aerialPerspective, 0, 1024, 512);
                if (!updateAirColumns) {
                    boolean economical = graphicsSettings.quality() == GraphicsSettings.Quality.PERFORMANCE;
                    int rows = economical ? 96 : 192;
                    int y = aerialPerspective.origin() == TextureOrigin.TOP_LEFT ? aerialPerspective.height() - rows : 0;
                    pass.setScissor(0, y, economical ? 512 : 1024, rows);
                }
                pass.setPipeline(pipelines[AIR_PIPELINE]);
                pass.setTextureBinding(1, 0, mistHabitat);
                pass.setTextureBinding(1, 4, standCanopy);
                pass.setParameterBlock(0, 0, parameters);
                pass.setTextureBinding(1, 2, distantShadows.color());
                pass.setTextureBinding(1, 10, environmentSky());
                pass.setTextureBinding(1, 14, worldShadows.color());
                pass.setTextureBinding(1, 18, shadows.color());
                pass.setTextureBinding(1, 24, shoreIrradiance.color());
                pass.setTextureBinding(1, 30, probe == null ? materials[0] : probe.brdfTexture());
                pass.draw(3, 1, 0, 0);
                return;
            }
            int gpuPipeline = mode >= LOCAL_BED ? OVERHEAD : mode;
            if (mode == Wildlife.FISH_PASS) {
                bind(pass, mode, MAIN, false, false);
                wildlife.draw(pass, true);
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
            boolean wide = mode == BASIN_SHADOW || mode == BASIN_BED;
            float cx = wide ? farX : nearX, cz = wide ? farZ : nearZ;
            float surveyRadius =
                    mode == WORLD_SHADOW
                            ? 18000
                            : mode == BASIN_SHADOW
                                    ? 850
                                    : mode == BASIN_BED ? 641 : mode == STATIC_SHADOW ? 57 : 58;
            if (survey && on(MOUNTAINS)) {
                bind(pass, mode, gpuPipeline, false, true);
                mountains.draw(pass, camera, reflected, true, cx, cz, surveyRadius);
            }
            bind(pass, mode, gpuPipeline, false, false);
            var bank = reflected ? mirrorBank : mainBank;
            if (!survey && cacheBank && !drawingBank) bank.compose(pass, camera, reflected, bankScale < 1);
            if (!survey && !drawingBank) {
                bind(pass, mode, gpuPipeline, false, false);
                if (on(BOAT)) boatMesh.draw(pass, identity, 1, distantBoat);
                if (wildlife.airborne) drawBirdsAndInsects(pass);
                if (mode == MAIN && wildlife.fish && !on(LAKE)) wildlife.draw(pass, true);
                if (on(ANIMALS)) drawMammals(pass);
                if (on(BOAT) && boarded && crewMesh != null) {
                    bind(pass, mode, mode, true, false);
                    crewMesh.draw(pass, identity, 1, distantCrew);
                }
                bind(pass, mode, gpuPipeline, false, false);
            }
            boolean aboveGround = mode != WORLD_SHADOW && mode != LOCAL_BED && mode != BASIN_BED;
            int layer = cacheBank ? (drawingBank ? 1 : -1) : 0;
            float treeRadius = forest.liveCanopyRadius(reflected);
            // Keep nearby opaque surfaces in the same view as their foliage, rocks and
            // pilings. Reprojecting only the ground or cabin makes occlusion edges swim.
            float liveRadius = bank.local ? 0 : Math.max(18, treeRadius);
            if (!survey) {
                // Terrain, buildings and planted stands have no joint or hull transforms.
                gpuPipeline = SCENERY_PIPELINE;
                bind(pass, mode, gpuPipeline, false, false);
            }
            if (aboveGround && on(BUILDINGS)) {
                if (survey) buildingsAndDock.draw(pass, camera, reflected, true, cx, cz, surveyRadius);
                else buildingsAndDock.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, liveRadius);
            }
            // The island and pier frequently cover the lake at grazing angles. Fill their
            // depth first; water can still reject the much larger submerged basin.
            boolean lakeSurface = mode == MAIN && !drawingBank && lakeInView;
            if (mode != WORLD_SHADOW && on(LAND)) {
                if (survey) shoreGround.draw(pass, camera, reflected, true, cx, cz, surveyRadius);
                else shoreGround.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, liveRadius);
                if (!survey && !drawingBank && traceRidge && pebbleRidge.visible(camera, reflected)) {
                    bind(pass, mode, RIDGE_PIPELINE, false, false);
                    pass.setTexture(8, ridgeHeights.color());
                    pebbleRidge.draw(pass);
                    bind(pass, mode, gpuPipeline, false, false);
                }
            }
            if (aboveGround && on(LAND)) {
                if (!drawingBank) groundCover.draw(pass, camera, reflected, survey, cx, cz, surveyRadius);
                if (survey) shoreSedges.draw(pass, camera, reflected, true, cx, cz, surveyRadius);
            }
            if (aboveGround && on(TREES)) {
                if (survey) woodland.draw(pass, camera, reflected, true, cx, cz, surveyRadius);
                else woodland.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, treeRadius);
            }
            if (survey && aboveGround && on(TREES)) needles.draw(pass, camera, reflected, true, cx, cz, surveyRadius);
            if (lakeSurface && nearY < 16) drawWater(pass);
            if (!survey && on(MOUNTAINS)) {
                // Opaque water and mountains reject hidden canopy fragments in the depth test.
                bind(pass, mode, gpuPipeline, false, true);
                mountains.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, liveRadius);
                bind(pass, mode, gpuPipeline, false, false);
            }
            if (lakeSurface && (nearY >= 16 || !on(MOUNTAINS))) {
                if (nearY >= 16) drawWater(pass);
                bind(pass, mode, gpuPipeline, false, false);
            }
            pass.setTextureBinding(1, 12, materials[6]);
            pass.setTextureBinding(1, 0, crownAtlas);
            pass.setTextureBinding(1, 16, crownNormals);

            if (!survey) forest.drawVisible(pass, reflected, layer, bank.local);
            else forest.drawSurvey(
                    pass, mode == BASIN_BED || mode == LOCAL_BED,
                    mode == OVERHEAD || mode == STATIC_SHADOW,
                    surveyRadius,
                    wide ? farX : nearX,
                    wide ? farZ : nearZ);
            if (!survey && on(TREES)) {
                bindFoliage(pass, FOLIAGE_PIPELINE);
                needles.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, treeRadius);
                forest.drawCrowns(pass, camera, reflected, layer);
            }
            if (!survey && on(LAND)) {
                bindFoliage(pass, GRASS_PIPELINE);
                forest.drawGrass(pass, reflected, layer);
                bindFoliage(pass, SEDGE_PIPELINE);
                shoreSedges.drawLayer(pass, camera, reflected, bank.x, bank.z, layer, 32);
            }
            if (!survey && !drawingBank) {
                if (on(SKY)) drawRange(pass, mode, SKY_PIPELINE, 0, firstTerrain);
                if (flash > .002f) drawRange(pass, mode, mode, firstTerrain, lightningVertices);
            }
            if (mode < SUN_SHADOW && !drawingBank) {
                if (mode == MAIN && on(LAND)) {
                    bindFoliage(pass, SEDGE_EDGE_PIPELINE);
                    // Include the complete cells touching the six-metre edge transition.
                    shoreSedges.drawLayer(pass, camera, false, camera.position().x(), camera.position().z(), -1, 7);
                    forest.drawLeafEdges(pass);
                }
                if (on(SMOKE) && on(BUILDINGS))
                    drawRange(pass, mode, SMOKE_PIPELINE, firstSmoke, total - firstSmoke);
                else if (canoe.simulateWake) bind(pass, mode, SMOKE_PIPELINE, false, false);
                if (canoe.simulateWake) contacts.draw(pass);
            }
        } finally {
            pass.end();
        }
    }

    private void bindFoliage(RenderPass pass, int index) {
        pass.setPipeline(pipeline(index));
        pass.setParameterBlock(0, 0, parameters);
        if (index == FOLIAGE_PIPELINE) {
            pass.setTextureBinding(1, 0, crownAtlas);
            pass.setTextureBinding(1, 16, crownNormals);
        }
        if (index == GRASS_PIPELINE) pass.setTextureBinding(1, 16, reliefMap);
        pass.setTextureBinding(1, 2, distantShadows.color());
        if (index != GRASS_PIPELINE) {
            pass.setTextureBinding(1, 8, materials[4]);
            pass.setTextureBinding(1, 12, gaitData);
        }
        pass.setTextureBinding(1, 10, environmentSky());
        pass.setTextureBinding(1, 14, worldShadows.color());
        pass.setTextureBinding(1, 18, shadows.color());
        pass.setTextureBinding(1, 24, shoreIrradiance.color());
        pass.setTextureBinding(1, 30, aerialPerspective.color());
        pass.setVertexBuffer(1, identity);
    }

    private void drawWater(RenderPass pass) {
        pass.setPipeline(pipeline(WATER_PIPELINE));
        pass.setParameterBlock(0, 0, parameters);
        pass.setTextureBinding(1, 0, wildlife.fish ? fishView.color() : materials[0]);
        pass.setTextureBinding(1, 2, distantShadows.color());
        pass.setTextureBinding(1, 4, basinBed.color());
        pass.setTextureBinding(1, 6, windRipples);
        pass.setTextureBinding(1, 10, environmentSky());
        pass.setTextureBinding(1, 12, wakeMap);
        pass.setTextureBinding(1, 14, worldShadows.color());
        pass.setTextureBinding(1, 16, on(MIRROR) ? reflectedRelief.color(mirror) : materials[0]);
        pass.setTextureBinding(1, 18, shadows.color());
        pass.setTextureBinding(1, 24, bed.color());
        pass.setTextureBinding(1, 30, aerialPerspective.color());
        waterMesh.draw(pass, waterCapture, camera);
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
            pass.setVertexBuffer(1, identity);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 30, aerialPerspective.color());
            return;
        }
        if (pipelineIndex == SMOKE_PIPELINE) {
            pass.setVertexBuffer(vertices);
            pass.setVertexBuffer(1, identity);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 10, environmentSky());
            pass.setTextureBinding(1, 12, gaitData);
            pass.setTextureBinding(1, 30, aerialPerspective.color());
            return;
        }
        pass.setVertexBuffer(vertices);
        pass.setVertexBuffer(1, identity);
        if (mode >= SUN_SHADOW && mode != Wildlife.FISH_PASS) {
            pass.setParameterBlock(0, 0, parameters);
            pass.setTextureBinding(1, 0, mountain ? materials[7] : materials[0]);
            pass.setTextureBinding(1, 2, (mode == SUN_SHADOW || mode == OVERHEAD) ? distantShadows.color() : materials[0]);
            pass.setTextureBinding(1, 6, materials[3]);
            pass.setTextureBinding(1, 8, materials[4]);
            pass.setTextureBinding(1, 12, gaitData);
            pass.setTextureBinding(1, 16, crownNormals);
            pass.setTextureBinding(1, 20, stoneAlbedo);
            pass.setTextureBinding(1, 22, crewMesh ? paddlerSurface : materialDetail);
            return;
        }
        for (int i = 0; i < materials.length; i++) {
            if (materials[i] != null && i != 2 && i != 5 && i != 7)
                pass.setTexture(i, materials[i]);
        }
        pass.setTexture(
                1,
                mode > SUN_SHADOW && mode != Wildlife.FISH_PASS
                        ? materials[0]
                        : distantShadows.color());
        pass.setTexture(5, environmentSky());
        if (crewMesh) pass.setTexture(0, paddlerColor);
        if (mountain) {
            pass.setTexture(0, materials[7]);
            pass.setTexture(6, headwall);
        }
        pass.setTexture(
                7,
                mode >= SUN_SHADOW && mode != Wildlife.FISH_PASS
                        ? materials[7]
                        : worldShadows.color());
        pass.setTexture(8, mountain ? reliefMap : timberDetail);
        pass.setTexture(
                9,
                mode >= SUN_SHADOW && mode != Wildlife.FISH_PASS ? materials[0] : shadows.color());
        pass.setTexture(10, stoneAlbedo);
        pass.setTexture(11, crewMesh ? paddlerSurface : materialDetail);
        pass.setTexture(2, materials[2]);
        pass.setTexture(12, mode >= SUN_SHADOW && mode != Wildlife.FISH_PASS ? materials[0] : shoreIrradiance.color());
        ImageBasedLighting3D probe = probes[morning ? 1 : 0];
        pass.setTexture(13, probe == null ? materials[5] : probe.diffuseTexture());
        pass.setTexture(14, probe == null ? materials[5] : probe.specularTexture());
        pass.setTexture(15, aerialPerspective.color());
        pass.setParameterBlock(0, 0, parameters);
    }

    @Override
    public void pause() {
        looking = false;
        clearTouch();
        suspended = true;
    }

    @Override
    public void resume() {
        suspended = false;
    }

    @Override
    public void dispose() {
        mainRelief.dispose();
        reflectedRelief.dispose();
        leaveFlight();
        if (fdx != null) fdx.input().removeProcessor(controls);
        for (var operation : compiling) {
            if (operation != null && !operation.isDisposed()) operation.dispose();
        }
        openingImages.clear();
        for (int i = owned.size() - 1; i >= 0; i--) owned.get(i).dispose();
        owned.clear();
        fdx = null;
    }

}
