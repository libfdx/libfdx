package io.github.libfdx.samples.cedarinlet.sky;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;

/**
 * Integrates the main and reflected cloud views and maintains a lower-frequency lighting environment.
 */
public final class CloudSky implements Disposable {
    private static final int WIDTH = 1024, HEIGHT = 320, STRIPS = 32;
    private OffscreenTarget map, nextMap;
    private final View[] views = {new View(), new View()};
    private RenderPipeline viewPipeline;
    private final float[] basis = new float[16];
    private float captureX, captureY, captureZ, captureTime;
    private float nextX, nextY, nextZ, nextTime;
    private final ShaderModule shader;
    private final ShaderParameterBlock parameters;
    private final ShaderParameterHandle eyeTime, sun, source, right, up, forward;
    private final GraphicsDevice device;
    private RenderPipeline pipeline;
    private int strip, sky = -1;
    private boolean refined;
    private boolean disposed;

    public CloudSky(GraphicsDevice device, String code) {
        this.device = device;
        shader =
                device.createShaderModule(ShaderModuleDescriptor.wgsl("Cloud optical depth", code));
        var layout = shader.reflection().requireBinding(0, 0).bufferLayout();
        parameters = ShaderParameterBlock.allocate(layout);
        eyeTime = layout.requireHandle("eyeTime");
        sun = layout.requireHandle("sun");
        source = layout.requireHandle("source");
        right = layout.requireHandle("right");
        up = layout.requireHandle("up");
        forward = layout.requireHandle("forward");
        map = new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR);
        nextMap = new OffscreenTarget(device, TextureFormat.RGBA8_UNORM, null, 1, TextureFilter.LINEAR);
    }

    public void update(
            GraphicsFrame frame,
            Texture density,
            boolean morning,
            boolean clouds,
            boolean sunlight,
            double time,
            float x,
            float y,
            float z) {
        int next = (morning ? 1 : 0) | (clouds ? 2 : 0) | (sunlight ? 4 : 0);
        boolean full = sky != next;
        if (!full && (!clouds || refined && strip == 0
                && time >= captureTime && time - captureTime < 5
                && Math.abs(x - captureX) + Math.abs(y - captureY) + Math.abs(z - captureZ) < 12)) return;
        // Cycle the indirect environment separately from the visible sky.
        if (full || strip == 0) {
            nextX = x;
            nextY = y;
            nextZ = z;
            nextTime = (float) time;
        }
        OffscreenTarget target = full ? map : nextMap;
        if (full) target.resize(512, 160);
        else target.resize(WIDTH, HEIGHT);
        RenderPass pass = target.begin(frame, full || strip == 0);
        try {
            if (pipeline == null)
                pipeline =
                        device.createRenderPipeline(
                                RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM)
                                        .renderTargetLayout(pass.compatibility().targetLayout())
                                        .sampledTextureCount(1)
                                        .colorTargets(
                                                ColorTargetState.opaque(TextureFormat.RGBA8_UNORM))
                                        .depthTestEnabled(false)
                                        .depthWriteEnabled(false));
            parameters.setFloat4(right, 0, 0, 0, 0);
            parameters.setFloat4(eyeTime, nextX, nextY, nextZ, nextTime);
            sunlight(parameters, sun, morning);
            parameters.setFloat4(
                    source,
                    environmentRotation(morning),
                    target.origin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1,
                    clouds ? 1 : 0,
                    sunlight ? 1 : 0);
            pass.setPipeline(pipeline);
            pass.setTexture(0, density);
            pass.setParameterBlock(0, 0, parameters);
            if (!full) pass.setScissor(strip * (WIDTH / STRIPS), 0, WIDTH / STRIPS, HEIGHT);
            pass.draw(3, 1, 0, 0);
            strip = full ? 0 : (strip + 1) % STRIPS;
            if (strip == 0) {
                if (!full) {
                    nextMap = map;
                    map = target;
                }
                captureX = nextX;
                captureY = nextY;
                captureZ = nextZ;
                captureTime = nextTime;
                refined = !full;
            }
            sky = next;
        } finally {
            pass.end();
        }
    }

    // The density's finest cells are five metres wide. Integrate at a matching angular
    // footprint; the sky pass reconstructs radiance and resolves the solar disc at native pixels.
    public void updateView(GraphicsFrame frame, Camera camera, Texture density, boolean reflected,
                    boolean morning, boolean sunlight, double time, OffscreenTarget target, int width, int height) {
        View view = views[reflected ? 1 : 0];
        var eye = camera.position();
        var facing = camera.direction();
        // Offset the two expensive integrations so a steady view and its reflection
        // do not both ray march on the same frame. Fast camera changes refresh immediately.
        double interval = eye.y() > 850 ? .018 : .12;
        double phase = reflected ? .5 : 0.;
        if (view.revision == target.revision() && view.width == width && view.height == height
                && view.morning == morning && view.solar == sunlight
                && time >= view.time && Math.floor(time / interval + phase) == Math.floor(view.time / interval + phase)
                && Math.abs(eye.x()-view.x) + Math.abs(eye.y()-view.y) + Math.abs(eye.z()-view.z) < .40
                && Math.abs(facing.x()-view.fx) + Math.abs(facing.y()-view.fy) + Math.abs(facing.z()-view.fz) < .012
                && camera.fieldOfView() == view.fov) return;
        view.revision = target.revision();
        view.width = width;
        view.height = height;
        view.time = time;
        view.morning = morning;
        view.solar = sunlight;
        view.x = eye.x(); view.y = eye.y(); view.z = eye.z();
        view.fx = facing.x(); view.fy = facing.y(); view.fz = facing.z();
        view.fov = camera.fieldOfView();
        float sign = reflected ? -1 : 1;
        camera.inverseViewMatrix().copyValues(basis, 0);
        float sy = 1.04f * (float) Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        float sx = sy * camera.viewportWidth() / camera.viewportHeight();
        view.projection[0] = (float) Math.atan2(facing.x(), facing.z());
        view.projection[1] = (float) Math.asin(Math.clamp(facing.y(), -1f, 1f));
        view.projection[2] = (float) time;
        view.projection[3] = 1 / sy;
        parameters.setFloat4(right, basis[0]*sx, sign*basis[1]*sx, basis[2]*sx, 1);
        parameters.setFloat4(up, basis[4]*sy, sign*basis[5]*sy, basis[6]*sy, 0);
        parameters.setFloat4(forward, -basis[8], -sign*basis[9], -basis[10], 0);
        parameters.setFloat4(eyeTime, eye.x(), sign*eye.y(), eye.z(), (float) time);
        sunlight(parameters, sun, morning);
        parameters.setFloat4(source, environmentRotation(morning),
                target.origin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1, 1, sunlight ? 1 : 0);
        RenderPass pass = target.begin(frame, false);
        try {
            if (viewPipeline == null) {
                var layout = pass.compatibility().targetLayout();
                viewPipeline = device.createRenderPipeline(RenderPipelineDescriptor.shader(shader, layout.colorFormat(0))
                        .renderTargetLayout(layout).sampledTextureCount(1)
                        .colorTargets(ColorTargetState.opaque(layout.colorFormat(0)))
                        .depthTestEnabled(false).depthWriteEnabled(false));
            }
            setAtlasViewport(pass, target, 512 + (reflected ? height : 0), width, height);
            pass.setPipeline(viewPipeline);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTexture(0, density);
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.end();
        }
    }

    /** Atlas rows follow texture coordinates. RenderPass viewports always start at the bottom. */
    public static void setAtlasViewport(RenderPass pass, OffscreenTarget target, int row, int width, int height) {
        int y = target.origin() == TextureOrigin.TOP_LEFT ? target.height() - row - height : row;
        pass.setViewport(0, y, width, height);
    }

    private static final class View {
        final float[] projection = new float[4];
        int revision = -1, width, height;
        double time;
        boolean morning, solar;
        float x, y, z, fx, fy, fz, fov;
    }

    public float[] projection(boolean reflected) {
        return views[reflected ? 1 : 0].projection;
    }

    public static final float[] AFTERNOON = {.57f, .315f, -.759f};
    public static final float[] MORNING = {-.31207f, .69947f, .64292f};

    private static float environmentRotation(boolean morning) {
        // Turn the baked probe's bright horizon towards the scene sun.
        return morning ? .5f : .011f;
    }

    public static void sunlight(ShaderParameterBlock block, ShaderParameterHandle handle, boolean morning) {
        float[] direction = morning ? MORNING : AFTERNOON;
        block.setFloat4(handle, direction[0], direction[1], direction[2], environmentRotation(morning));
    }

    public Texture texture() {
        return map.color();
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        if (pipeline != null) pipeline.dispose();
        if (viewPipeline != null) viewPipeline.dispose();
        nextMap.dispose();
        map.dispose();
        shader.dispose();
        disposed = true;
    }

}
