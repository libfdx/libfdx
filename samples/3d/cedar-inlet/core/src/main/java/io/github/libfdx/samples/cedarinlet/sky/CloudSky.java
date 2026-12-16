package io.github.libfdx.samples.cedarinlet.sky;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;

/**
 * Integrates the main and reflected cloud views and maintains a lower-frequency lighting environment.
 */
public final class CloudSky implements Disposable {
    private static final int WIDTH = 1024, HEIGHT = 320, STRIPS = 32;
    public static final float OVERSCAN = 1.16f;
    // Matches the physical transform in cloud-volume.wgsl and the offline lighting bake.
    public static final float AFTERNOON_HEIGHT = .81f;
    private OffscreenTarget map, nextMap, segments;
    private final View[] views = {new View(), new View()};
    private final RenderPipeline viewPipeline;
    private final float[] basis = new float[16];
    private float captureX, captureY, captureZ, captureTime;
    private float nextX, nextY, nextZ, nextTime;
    private final ShaderParameterBlock parameters;
    private final ShaderParameterHandle eyeTime, sun, source, right, up, forward, controls;
    private float bearing = Float.NaN, altitude, cover, opening;
    private float sunX, sunY, sunZ;
    private boolean morningSky;
    private final GraphicsDevice device;
    private final RenderPipeline pipeline;
    private int strip, sky = -1;
    private boolean refined;
    private boolean disposed;

    /** Both pipelines are borrowed from the scene's prepared passes. */
    public CloudSky(GraphicsDevice device, RenderPipeline environment, RenderPipeline view, ShaderParameterLayout layout) {
        this.device = device;
        pipeline = environment;
        viewPipeline = view;
        parameters = ShaderParameterBlock.allocate(layout);
        eyeTime = layout.requireHandle("eyeTime");
        sun = layout.requireHandle("sun");
        source = layout.requireHandle("source");
        right = layout.requireHandle("right");
        up = layout.requireHandle("up");
        forward = layout.requireHandle("forward");
        controls = layout.requireHandle("controls");
        configure(false, azimuth(false), elevation(false), 1, 0);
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

    // Each of the eight tiles integrates a disjoint segment along the same rays.
    // Accumulate them once at cloud resolution so even a bank over the whole
    // landscape costs just one read per surface behind it.
    public boolean updateView(GraphicsFrame frame, Camera camera, Texture density, boolean reflected,
                    boolean morning, boolean sunlight, double time, OffscreenTarget target, int width, int height,
                    int atlasRow, boolean economical) {
        View view = views[reflected ? 1 : 0];
        var eye = camera.position();
        float aspect = camera.viewportWidth() / camera.viewportHeight();
        float sign = reflected ? -1 : 1;
        float sy = (float) Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        float sx = sy * aspect;
        camera.inverseViewMatrix().copyValues(basis, 0);
        // Offset the two expensive integrations so a steady view and its reflection
        // do not both ray march on the same frame. Fast camera changes refresh immediately.
        float signedHeight = reflected ? -eye.y() : eye.y();
        float top = 940 + 1150 * (morning ? 1 : AFTERNOON_HEIGHT);
        float separation = Math.max(0, Math.max(940 - signedHeight, signedHeight - top));
        double interval = separation < 120 ? .08 : .12;
        // Reprojection follows wind and camera translation. On the coarser Performance
        // grid allow up to one extra texel of travel at the nearest cloud boundary.
        // Inside the bank the same short travel limit applies to every quality level.
        float parallax = economical ? Math.clamp(2f * OVERSCAN * sy / height, .003f, .008f) : .003f;
        float travel = 1.6f + parallax * separation;
        double phase = reflected ? .5 : 0.;
        // A turn can force a fresh chart just before the wind's next scheduled tick.
        // Keep that chart through the tick while its rays and origin still cover the eye.
        double age = time - view.time;
        if (view.target == target && view.revision == target.revision() && view.width == width && view.height == height
                && view.morning == morning && view.solar == sunlight && view.economical == economical
                && age >= 0 && (age < .65 * interval || Math.floor(time / interval + phase) == Math.floor(view.time / interval + phase))
                && Math.abs(eye.x()-view.x) + Math.abs(eye.y()-view.y) + Math.abs(eye.z()-view.z) < travel
                && coversView(view, sx, sy, sign)) return false;
        view.target = target;
        view.revision = target.revision();
        view.width = width;
        view.height = height;
        view.time = time;
        view.morning = morning;
        view.solar = sunlight;
        view.economical = economical;
        view.x = eye.x(); view.y = eye.y(); view.z = eye.z();
        sy *= OVERSCAN;
        sx *= OVERSCAN;
        // Invert the actual capture axes, including roll and the mirrored eye.
        // At zenith and nadir the horizontal projection of the forward axis can vanish.
        float[] p = view.projection;
        p[0] = basis[0] / sx; p[1] = sign * basis[1] / sx; p[2] = basis[2] / sx;
        p[4] = basis[4] / sy; p[5] = sign * basis[5] / sy; p[6] = basis[6] / sy;
        p[8] = -basis[8]; p[9] = -sign * basis[9]; p[10] = -basis[10];
        p[3] = eye.x(); p[7] = sign * eye.y(); p[11] = eye.z(); p[12] = (float) time;
        parameters.setFloat4(right, basis[0]*sx, sign*basis[1]*sx, basis[2]*sx, width);
        parameters.setFloat4(up, basis[4]*sy, sign*basis[5]*sy, basis[6]*sy, height);
        parameters.setFloat4(forward, -basis[8], -sign*basis[9], -basis[10], economical || reflected ? 1 : 0);
        parameters.setFloat4(eyeTime, eye.x(), sign*eye.y(), eye.z(), (float) time);
        sunlight(parameters, sun, morning);
        parameters.setFloat4(source, environmentRotation(morning),
                target.origin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1, 1, sunlight ? 1 : 0);
        int w = chartWidth(width), h = chartHeight(height);
        if (segments == null) segments = new OffscreenTarget(
                device, target.color().format(), null, 1, TextureFilter.NEAREST);
        // Main and reflection run in sequence. Borrow the corner of the same
        // scratch image for the smaller view without resizing it twice per frame.
        if (!reflected || segments.width() < w || segments.height() < h) segments.resize(w, h);
        renderChart(frame, segments, density, 0, w, h);
        parameters.setFloat4(source, 0, target.origin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1, 2, 0);
        renderChart(frame, target, segments.color(), atlasRow, w, h);
        return true;
    }

    private void renderChart(GraphicsFrame frame, OffscreenTarget target, Texture input, int atlasRow, int w, int h) {
        RenderPass pass = target.begin(frame, target == segments);
        try {
            setAtlasViewport(pass, target, atlasRow, w, h);
            pass.setPipeline(viewPipeline);
            pass.setParameterBlock(0, 0, parameters);
            pass.setTexture(0, input);
            pass.draw(3, 1, 0, 0);
        } finally {
            pass.end();
        }
    }

    public static int chartWidth(int fullWidth) {
        return 4 * fullWidth;
    }

    public static int chartHeight(int fullHeight) {
        return 2 * fullHeight;
    }

    // The chart is indexed by world rays. Its four projected corners also bound
    // the interior of a perspective viewport while all four depths are positive.
    private boolean coversView(View view, float sx, float sy, float sign) {
        float[] p = view.projection;
        // Leave space for filtering and for the wind and eye offsets in each tile.
        float limitX = .98f - 2f / view.width, limitY = .98f - 2f / view.height;
        for (int v = -1; v <= 1; v += 2) for (int u = -1; u <= 1; u += 2) {
            float x = u * sx * basis[0] + v * sy * basis[4] - basis[8];
            float y = sign * (u * sx * basis[1] + v * sy * basis[5] - basis[9]);
            float z = u * sx * basis[2] + v * sy * basis[6] - basis[10];
            float w = x * p[8] + y * p[9] + z * p[10];
            if (w <= 0 || Math.abs(x * p[0] + y * p[1] + z * p[2]) > w * limitX
                    || Math.abs(x * p[4] + y * p[5] + z * p[6]) > w * limitY) return false;
        }
        return true;
    }

    /** Atlas rows follow texture coordinates. RenderPass viewports always start at the bottom. */
    public static void setAtlasViewport(RenderPass pass, OffscreenTarget target, int row, int width, int height) {
        int y = target.origin() == TextureOrigin.TOP_LEFT ? target.height() - row - height : row;
        pass.setViewport(0, y, width, height);
    }

    private static final class View {
        OffscreenTarget target;
        final float[] projection = new float[16];
        int revision = -1, width, height;
        double time;
        boolean morning, solar, economical;
        float x, y, z;
    }

    public float[] projection(boolean reflected) {
        return views[reflected ? 1 : 0].projection;
    }

    public static final float[] AFTERNOON = {.57f, .315f, -.759f};
    public static final float[] MORNING = {-.31207f, .69947f, .64292f};

    public static float environmentRotation(boolean morning) {
        // Turn the baked probe's bright horizon towards the scene sun.
        return morning ? .5f : .011f;
    }

    public static float azimuth(boolean morning) {
        float[] direction = morning ? MORNING : AFTERNOON;
        return (float) ((Math.toDegrees(Math.atan2(direction[0], -direction[2])) + 360) % 360);
    }

    public static float elevation(boolean morning) {
        float[] direction = morning ? MORNING : AFTERNOON;
        return (float) Math.toDegrees(Math.atan2(direction[1], Math.hypot(direction[0], direction[2])));
    }

    public boolean matchesSun(boolean morning, float azimuth, float elevation) {
        return morningSky == morning && bearing == azimuth && altitude == elevation;
    }

    /** Angles in degrees, clockwise from north. Both eye charts share the same weather. */
    public boolean configure(boolean morning, float azimuth, float elevation, float coverage, float clearing) {
        if (matchesSun(morning, azimuth, elevation) && cover == coverage && opening == clearing)
            return false;
        morningSky = morning;
        bearing = azimuth;
        altitude = elevation;
        cover = coverage;
        opening = clearing;
        double a = Math.toRadians(azimuth), h = Math.toRadians(elevation);
        sunX = (float) (Math.sin(a) * Math.cos(h));
        sunY = (float) Math.sin(h);
        sunZ = (float) (-Math.cos(a) * Math.cos(h));
        boolean custom = bearing != azimuth(morning) || altitude != elevation(morning);
        parameters.setFloat4(controls, coverage, (float) Math.toRadians(clearing), custom ? 1 : 0, 0);
        invalidate();
        return true;
    }

    /** Discard both eye projections and any partial sky capture after a change to the scene clock. */
    public void invalidate() {
        sky = -1;
        strip = 0;
        for (View view : views) view.revision = -1;
    }

    public float sunX() {
        return sunX;
    }

    public float sunY() {
        return sunY;
    }

    public float sunZ() {
        return sunZ;
    }

    public void sunlight(ShaderParameterBlock block, ShaderParameterHandle handle, boolean morning) {
        block.setFloat4(handle, sunX, sunY, sunZ, environmentRotation(morning));
    }

    /** Whether the lighting panorama is available since the last invalidation. */
    public boolean hasEnvironment() {
        return sky >= 0;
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
        if (segments != null) segments.dispose();
        nextMap.dispose();
        map.dispose();
        disposed = true;
    }

}
