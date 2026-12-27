package io.github.libfdx.samples.orbitscene;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.assets.Assets;
import io.github.libfdx.assets.loaders.image.ImageData;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.camera.controller.CameraInputBindings3D;
import io.github.libfdx.graphics.camera.controller.OrbitCameraController3D;
import io.github.libfdx.graphics.g3d.animation.DefaultModelInstance;
import io.github.libfdx.graphics.g3d.effect.BillboardRenderer3D;
import io.github.libfdx.graphics.g3d.environment.Environment;
import io.github.libfdx.graphics.g3d.lighting.DirectionalLight;
import io.github.libfdx.graphics.g3d.material.Material;
import io.github.libfdx.graphics.g3d.material.MaterialAttributes;
import io.github.libfdx.graphics.g3d.material.PbrAttributes;
import io.github.libfdx.graphics.g3d.material.ShadingModel;
import io.github.libfdx.graphics.g3d.model.Model;
import io.github.libfdx.graphics.g3d.model.ModelBuilder;
import io.github.libfdx.graphics.g3d.model.ModelVertexUsage;
import io.github.libfdx.graphics.g3d.pipeline.ModelBatch;
import io.github.libfdx.graphics.g3d.shadow.DirectionalShadowMap3D;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureMipmapFilter;
import io.github.libfdx.graphics.texture.TextureMipmaps;
import io.github.libfdx.graphics.texture.TextureWrap;
import io.github.libfdx.input.InputAdapter;
import io.github.libfdx.input.Key;
import io.github.libfdx.input.MouseButton;
import io.github.libfdx.input.event.KeyEvent;
import io.github.libfdx.math.ClipDepthRange;
import io.github.libfdx.math.Color;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** A rotating gas giant and its moons, viewed through a freely orbiting camera. */
public final class OrbitSceneApplication extends ApplicationAdapter {
    private static final LoadOp SPACE = LoadOp.clear(.009f, .012f, .024f, 1);
    private static final String SKY = "star-field.jpg";
    private static final String STARS = "stars.bin";
    private static final String CLOUDS = "cloud-belts.jpg";
    private static final String RINGS = "ring-bands.png";
    private static final String OPTICS = "saturn-optics.wgsl";
    private static final String GLOW = "comet-glow.png";
    private static final long SURFACE = ModelVertexUsage.STANDARD_PBR;
    private static final float AXIAL_TILT = .35f;
    private static final Vector3 POLE = new Vector3(-(float) Math.sin(AXIAL_TILT), (float) Math.cos(AXIAL_TILT), 0);
    private static final float EQUATORIAL_RADIUS = 1.52f;
    private static final float POLAR_RATIO = .902f;
    private static final double HOURS_PER_SECOND = 120.0 / 3600;
    private static final double ROTATION_HOURS = 10.7;
    private static final double TAU = 2 * Math.PI;

    private record Moon(String map, float radius, float orbitRadius, float periodHours, float phase, float inclination) {
        void position(DefaultModelInstance body, double seconds) {
            float angle = phase + rotation(seconds, periodHours);
            body.transform().setToRotationZ(AXIAL_TILT).rotateX(inclination).rotateY(angle).translate(orbitRadius, 0, 0)
                    .scale(radius, radius, radius);
        }

    }

    private static final Moon[] MOONS = {
            new Moon("dione.jpg", .185f, 4.49f, 65.7f, 3.73f, .001f),
            new Moon("enceladus.jpg", .119f, 4.05f, 32.9f, -.70f, .001f),
            new Moon("mimas.jpg", .088f, 3.66f, 22.6f, -1.47f, .027f)
    };

    private final Camera camera = new Camera().projection(CameraProjection.PERSPECTIVE).nearFar(.1f, 65);
    private final ArrayList<Disposable> resources = new ArrayList<>();
    private final DefaultModelInstance[] moons = new DefaultModelInstance[MOONS.length];
    private final DefaultModelInstance[] casters = new DefaultModelInstance[1 + MOONS.length];
    private final long exitAfterFrames;
    private final RenderPassDescriptor scenePass = new RenderPassDescriptor().label("Orbit Scene")
            .colorLoadOp(SPACE).colorStoreOp(StoreOp.store());
    private final Comet comet = new Comet();
    private final Matrix4 skyRotation = new Matrix4().setToRotationY(.65f).rotateZ(-.22f);
    private final InputAdapter playback = new InputAdapter() {
        @Override
        public boolean keyDown(KeyEvent event) {
            if (event.key() != Key.SPACE) return false;
            if (!event.repeat()) frozen = !frozen;
            return true;
        }

    };

    private Fdx fdx;
    private AssetManager inputs;
    private boolean inputsReady;
    private Model moonModel;
    private int nextMoon;
    private OrbitCameraController3D orbit;
    private ModelBatch batch;
    private DirectionalLight sun;
    private DirectionalShadowMap3D shadows;
    private DefaultModelInstance skyDome, planet;
    private SaturnOptics optics;
    private StarField starField;
    private BillboardRenderer3D billboards;
    private Texture glow;
    private boolean frozen, suspended;
    private double elapsed;
    private long frames;

    public OrbitSceneApplication(long exitAfterFrames) {
        this.exitAfterFrames = exitAfterFrames;
    }

    @Override
    public void create(Fdx fdx) {
        this.fdx = fdx;
        GraphicsContext graphics = fdx.graphics().main();
        try {
            sun = new DirectionalLight().direction(.73f, -.34f, -.60f)
                    .color(new Color(1f, .987f, .963f, 1)).intensity(3.05f);
            shadows = own(new DirectionalShadowMap3D(graphics, 1024, 1024))
                    .bounds(0, 0, 0, 4.8f, .1f, 19f).autoBias(true).strength(.92f).shadowFadeFraction(0);
            batch = own(new ModelBatch(graphics)).environment(new Environment()
                    .ambientColor(new Color(.021f, .026f, .035f, 1)).add(sun).directionalShadowMap(shadows));
            orbit = own(new OrbitCameraController3D(fdx.input(), camera))
                    .inputBindings(CameraInputBindings3D.defaults().lookButton(MouseButton.LEFT))
                    .radiusRange(4.3f, 16f).position(0, 3.14f, 8.96f, 0, 0, 0);

            loadInputs();
            fdx.input().addProcessor(playback);
        } catch (RuntimeException | Error failure) {
            dispose();
            throw failure;
        }
    }

    private void loadInputs() {
        inputs = own(Assets.create(fdx));
        inputs.load(STARS, byte[].class);
        inputs.load(OPTICS, byte[].class);
        inputs.load(SKY, ImageData.class);
        inputs.load(CLOUDS, ImageData.class);
        inputs.load(RINGS, ImageData.class);
        inputs.load(GLOW, ImageData.class);
        for (Moon moon : MOONS) {
            inputs.load(moon.map, ImageData.class);
        }
        inputs.whenReady(() -> inputsReady = true);
    }

    /** Build one part of the scene per frame. The renderer owns the custom mipmapped textures. */
    private void prepareScene(GraphicsContext graphics) {
        if (skyDome == null) {
            Material sky = surface("Milky Way", texture(SKY, TextureWrap.REPEAT), 1, 1, 1)
                    .shadingModel(ShadingModel.UNLIT).doubleSided(true);
            skyDome = new DefaultModelInstance(own(new ModelBuilder(graphics).material(sky)
                    .sphere("Sky", 1, 64, 32, SURFACE)));
            starField = new StarField(inputs.get(STARS, byte[].class), skyRotation);
            inputs.unload(STARS);
        } else if (planet == null) {
            Material clouds = surface("Cloud tops", texture(CLOUDS, TextureWrap.REPEAT), 1, 1, 1);
            planet = new DefaultModelInstance(own(new ModelBuilder(graphics).material(clouds)
                    .sphere("Saturn", EQUATORIAL_RADIUS, 160, 96, SURFACE)));
            casters[0] = planet;
        } else if (optics == null) {
            String scattering = new String(inputs.get(OPTICS, byte[].class), StandardCharsets.UTF_8);
            optics = own(new SaturnOptics(graphics, scattering, texture(RINGS, TextureWrap.CLAMP_TO_EDGE)));
            inputs.unload(OPTICS);
        } else if (moonModel == null) {
            billboards = own(new BillboardRenderer3D(graphics, 1024));
            glow = texture(GLOW, TextureWrap.CLAMP_TO_EDGE);
            moonModel = own(new ModelBuilder(graphics).material(new Material("Moon")).sphere("Moon", 1, 64, 40, SURFACE));
        } else {
            String map = MOONS[nextMoon].map;
            DefaultModelInstance moon = new DefaultModelInstance(moonModel);
            moon.nodeMaterial("Moon", 0, surface(map, texture(map, TextureWrap.REPEAT), 1, 1, 1));
            moons[nextMoon] = moon;
            casters[1 + nextMoon] = moon;
            nextMoon++;
        }
    }

    private static Material surface(String name, Texture texture, float r, float g, float b) {
        return new Material(name, MaterialAttributes.baseColorTexture(texture), MaterialAttributes.baseColor(r, g, b, 1),
                PbrAttributes.roughnessFactor(.95f));
    }

    private Texture texture(String path, TextureWrap longitude) {
        ImageData map = inputs.get(path, ImageData.class);
        GraphicsDevice device = fdx.graphics().main().device();
        ByteBuffer[] levels = TextureMipmaps.rgba8(map.rgba(), map.width(), map.height(), true, false);
        TextureDescriptor desc = TextureDescriptor.rgba8(path, map.width(), map.height())
                .wrap(longitude, TextureWrap.CLAMP_TO_EDGE).mipLevelCount(levels.length)
                .filters(TextureFilter.LINEAR, TextureFilter.LINEAR, TextureMipmapFilter.LINEAR);
        if (device.capabilities().supportsColorFormat(TextureFormat.RGBA8_UNORM_SRGB)) {
            desc.format(TextureFormat.RGBA8_UNORM_SRGB);
        }
        Texture result = own(device.createTexture(desc));
        device.writeTextureMipLevels(result, levels);
        inputs.unload(path);
        return result;
    }

    private <T extends Disposable> T own(T resource) {
        resources.add(resource);
        return resource;
    }

    private static float rotation(double seconds, double periodHours) {
        return (float) (TAU * ((seconds * HOURS_PER_SECOND) % periodHours) / periodHours);
    }

    @Override
    public void render() {
        int width = fdx.displays().main().framebufferWidth();
        int height = fdx.displays().main().framebufferHeight();
        if (width <= 0 || height <= 0) return;
        if (nextMoon < moons.length) {
            GraphicsContext graphics = fdx.graphics().main();
            inputs.update(4, 1_000_000L);
            if (inputsReady) prepareScene(graphics);
            graphics.clear(.009f, .012f, .024f, 1);
            return;
        }
        float dt = Math.max(0, fdx.app().deltaTime());
        if (!frozen && !suspended) {
            elapsed += dt;
        }
        comet.update(elapsed, sun.direction());

        // On a narrow display preserve the system's horizontal field of view.
        double halfAngle = Math.tan(Math.toRadians(18)) * Math.max(1, 1.54 * height / width);
        camera.viewport(width, height).fieldOfView((float) Math.toDegrees(2 * Math.atan(halfAngle)));
        orbit.update(Math.min(.1f, dt));
        skyDome.transform().setToTranslation(camera.position().x(), camera.position().y(), camera.position().z())
                .mul(skyRotation).scale(40, 40, 40);
        planet.transform().setToRotationZ(AXIAL_TILT).rotateY(rotation(elapsed, ROTATION_HOURS) + 2.45f)
                .scale(1, POLAR_RATIO, 1);
        for (int i = 0; i < moons.length; i++) MOONS[i].position(moons[i], elapsed);
        optics.update(camera, POLE, sun.direction(), EQUATORIAL_RADIUS, POLAR_RATIO, moons);

        shadows.render(sun, casters);
        drawScene();
        if (exitAfterFrames > 0 && ++frames >= exitAfterFrames) fdx.app().requestExit();
    }

    private void drawScene() {
        GraphicsFrame frame = fdx.graphics().main().currentFrame();
        RenderPass pass = frame.commandEncoder().beginRenderPass(scenePass.colorAttachment(frame.colorAttachment())
                .depthClear(ClipDepthRange.getDefault().depthClearValue()));
        try {
            batch.begin(pass, camera);
            try {
                batch.render(skyDome);
                batch.render(planet);
            } finally {
                batch.end();
            }
            optics.drawAtmosphere(pass);
            batch.begin(pass, camera);
            try {
                for (DefaultModelInstance moon : moons) batch.render(moon);
            } finally {
                batch.end();
            }
            drawParticles(pass, true);
            optics.drawRings(pass);
            drawParticles(pass, false);
        } finally {
            pass.end();
        }
    }

    private void drawParticles(RenderPass pass, boolean farSide) {
        billboards.begin(pass);
        try {
            if (farSide) starField.draw(camera, billboards, glow);
            comet.draw(camera, billboards, glow, POLE, farSide);
        } finally {
            billboards.end();
        }
    }

    @Override
    public void pause() {
        suspended = true;
    }

    @Override
    public void resume() {
        suspended = false;
    }

    @Override
    public void dispose() {
        if (fdx != null) fdx.input().removeProcessor(playback);
        for (int i = resources.size() - 1; i >= 0; i--) resources.get(i).dispose();
        resources.clear();
        fdx = null;
    }

}
