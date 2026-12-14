package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.math.BoundingBox;

/** Caches radiance and radial depth for the stationary shore and distant basin at the selected quality. */
public final class Backdrop implements Disposable {
    private static final float TRAVEL_PIXEL_METRES = 380;
    public final OffscreenTarget image;
    final GraphicsDevice device;
    final float[] projection = new float[16];
    private final float[] current = new float[16];
    private final ShaderModule shader;
    private final ShaderParameterBlock block;
    private final ShaderParameterHandle capture, view, right, up, forward, origin, translation, convention, waterLight, waterSun;
    private float immersion;
    private RenderPipeline pipeline;
    public float x, z;
    /** Keep the live/cached terrain split fixed until this image is replaced. */
    public float liveGroundRadius;
    private float y, fx, fy, fz, fov, capturedFocal;
    private float lastX = Float.NaN, lastY, lastZ, lastFx, lastFy, lastFz;
    private int guardX, guardY;
    private double nextUpdate;
    private double captured = Double.NEGATIVE_INFINITY;
    public boolean local;
    private boolean morning, disposed, staggerTravel;

    public Backdrop(GraphicsDevice device, TextureFormat format) {
        this.device = device;
        image = new OffscreenTarget(device, format, TextureFormat.DEPTH32_FLOAT, 1, TextureFilter.LINEAR)
                .clearColor(0, 0, 0, 1);
        shader = device.createShaderModule(ShaderModuleDescriptor.wgsl("Project the basin radiance and depth", SHADER));
        var layout = shader.reflection().requireBinding(0, 0).bufferLayout();
        block = ShaderParameterBlock.allocate(layout);
        capture = layout.requireHandle("capture");
        view = layout.requireHandle("view");
        right = layout.requireHandle("right");
        up = layout.requireHandle("up");
        forward = layout.requireHandle("forward");
        origin = layout.requireHandle("origin");
        translation = layout.requireHandle("translation");
        convention = layout.requireHandle("convention");
        waterLight = layout.requireHandle("waterLight");
        waterSun = layout.requireHandle("waterSun");
    }

    /** A native-resolution capture costs more than drawing directly when it expires every frame. */
    public boolean movingBeyondCapture(Camera camera, int height, boolean local) {
        var eye = camera.position();
        float dx = eye.x() - lastX, dy = eye.y() - lastY, dz = eye.z() - lastZ;
        var dir = camera.direction();
        boolean turning = !Float.isNaN(lastX) && lastFx * dir.x() + lastFy * dir.y() + lastFz * dir.z() < .9962f;
        lastX = eye.x();
        lastY = eye.y();
        lastZ = eye.z();
        lastFx = dir.x();
        lastFy = dir.y();
        lastFz = dir.z();
        float limit = travelLimit(height, local);
        // A yaw over five degrees between rendered views normally exhausts the
        // capture. This happens especially often between two mirror updates.
        return turning || dx*dx + dy*dy + dz*dz > limit*limit;
    }

    private static float travelLimit(int height, boolean local) {
        return local ? .00001f : TRAVEL_PIXEL_METRES / height;
    }

    public static float liveCanopyRadius(float focalPixels, int targetHeight) {
        // A larger target refreshes after proportionally less camera travel. At a given
        // field of view its maximum parallax is the same, regardless of pixel density.
        // A canopy several pixels away from its captured silhouette exposes background through
        // the needles. Render that range live; depth reprojection handles the more distant crowns.
        float travel = TRAVEL_PIXEL_METRES / targetHeight;
        return Math.max(140, focalPixels * travel / 2.25f);
    }

    public static boolean distant(BoundingBox bounds, float x, float z, float radius) {
        float dx = Math.max(0, Math.max(bounds.min().x() - x, x - bounds.max().x()));
        float dz = Math.max(0, Math.max(bounds.min().z() - z, z - bounds.max().z()));
        return dx * dx + dz * dz > radius * radius;
    }

    public boolean refresh(Camera camera, OffscreenTarget output, float scale, float focal, double time, boolean morning,
            double strike, boolean local, boolean reflection, boolean cloudUpdated) {
        double phase = reflection ? .09 : 0;
        int width = Math.max(1, Math.round(output.width() * scale));
        int height = Math.max(1, Math.round(output.height() * scale));
        // A yaw uses up the horizontal guard fastest. Keep the same texel density
        // in the middle and capture enough at both sides for several moving views.
        guardX = local ? 0 : Math.max(4, width / (reflection ? 22 : 10));
        guardY = local ? 0 : Math.max(4, height / (reflection ? 22 : 16));
        boolean resized = image.resize(width + 2 * guardX, height + 2 * guardY);
        var eye = camera.position();
        var dir = camera.direction();
        float dx = eye.x()-x, dy = eye.y()-y, dz = eye.z()-z;
        float limit = travelLimit(height, local);
        if (!local && staggerTravel) limit *= .5f;
        boolean moved = dx*dx + dy*dy + dz*dz > limit*limit;
        if (!resized && morning == this.morning && local == this.local && time >= captured
                && time - strike >= 1 && time < nextUpdate + (cloudUpdated ? .035 : 0)
                && Math.abs(focal - capturedFocal) < .01f * focal && !moved && fov == camera.fieldOfView()
                && (local ? Math.abs(dir.x()-fx) + Math.abs(dir.y()-fy) + Math.abs(dir.z()-fz) < .00001f
                        : coversViewport(camera))) return false;
        this.morning = morning;
        this.local = local;
        x = eye.x();
        y = eye.y();
        z = eye.z();
        fx = dir.x();
        fy = dir.y();
        fz = dir.z();
        fov = camera.fieldOfView();
        capturedFocal = focal;
        captured = time;
        staggerTravel = false;
        // An early recapture for motion also refreshes the lighting. Avoid paying for
        // a second capture a frame later merely because its original deadline fell there.
        nextUpdate = Math.max(time + .09, (Math.floor((time - phase) / .18) + 1) * .18 + phase);
        return true;
    }

    /** Time until the lighting refresh. Motion can still force a capture sooner. */
    public double secondsToRefresh(double time) {
        return nextUpdate - time;
    }

    public void invalidate() {
        nextUpdate = Double.NEGATIVE_INFINITY;
    }

    /** After two coincident captures, take the next moving reflection half a stride early. */
    public void staggerTravelAfter(Backdrop other) {
        if (!local && captured == other.captured) staggerTravel = true;
    }

    private boolean coversViewport(Camera camera) {
        // Pure rotation reprojects exactly. The projected viewport is a convex
        // quadrilateral. Its four corners must fit with room for parallax and filtering.
        camera.inverseViewMatrix().copyValues(current, 0);
        double sy = Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        double sx = sy * camera.viewportWidth() / camera.viewportHeight();
        double limitX = 1 - 8. / image.width(), limitY = 1 - 8. / image.height();
        for (int v = -1; v <= 1; v += 2) {
            for (int u = -1; u <= 1; u += 2) {
                double x = u * sx * current[0] + v * sy * current[4] - current[8];
                double y = u * sx * current[1] + v * sy * current[5] - current[9];
                double z = u * sx * current[2] + v * sy * current[6] - current[10];
                double w = projection[3] * x + projection[7] * y + projection[11] * z;
                if (Math.abs(projection[0] * x + projection[4] * y + projection[8] * z) > limitX * w
                        || Math.abs(projection[1] * x + projection[5] * y + projection[9] * z) > limitY * w) return false;
            }
        }
        return true;
    }

    public void beginCapture(Camera camera) {
        double half = Math.tan(Math.toRadians(fov) * .5) * image.height() / (image.height() - 2 * guardY);
        camera.viewport(image.width(), image.height()).fieldOfView((float) Math.toDegrees(2 * Math.atan(half))).update();
        camera.combined().copyValues(projection, 0);
    }

    /** Only the fully submerged view and the local orbit need a live dive floor beyond the split. */
    public static boolean canReuseShore(float immersion, boolean local) {
        return immersion == 0 || (immersion < 1 && !local);
    }

    public void waterline(float depth, float time, float sunX, float sunZ, boolean night, boolean shafts,
            float red, float green, float blue) {
        immersion = depth;
        if (depth <= 0) return;
        block.setFloat4(waterLight, red, green, blue, time);
        block.setFloat4(waterSun, sunX, sunZ, night ? 1 : 0, shafts ? 1 : 0);
    }

    public void compose(RenderPass pass, Camera camera, boolean reflection, boolean upsample) {
        if (pipeline == null) {
            var layout = pass.compatibility().targetLayout();
            pipeline = device.createRenderPipeline(RenderPipelineDescriptor.shader(shader, layout.colorFormat(0))
                    .renderTargetLayout(layout).colorTargets(ColorTargetState.opaque(layout.colorFormat(0))).sampledTextureCount(1).depthTestEnabled(true).depthWriteEnabled(true));
        }
        camera.combined().copyValues(current, 0);
        block.setFloatMatrix(view, current, 0);
        block.setFloatMatrix(capture, projection, 0);
        var eye = camera.position();
        block.setFloat4(origin, eye.x(), eye.y(), eye.z(), reflection ? 0 : immersion);
        block.setFloat4(translation, eye.x()-x, eye.y()-y, eye.z()-z, 0);
        camera.inverseViewMatrix().copyValues(current,0);
        float scale = (float)Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        float sx = scale * camera.viewportWidth() / camera.viewportHeight();
        block.setFloat4(right, current[0]*sx, current[1]*sx, current[2]*sx, 0);
        block.setFloat4(up, current[4]*scale, current[5]*scale, current[6]*scale, 0);
        block.setFloat4(forward, -current[8], -current[9], -current[10], 0);
        block.setFloat4(convention, image.origin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1,
                camera.clipDepthRange().isZeroToOne() ? 1 : 0, reflection ? 1 : 0, upsample || !local ? 1 : 0);
        pass.setPipeline(pipeline);
        pass.setParameterBlock(0,0,block);
        pass.setTexture(0,image.color());
        pass.draw(3,1,0,0);
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        if (disposed) return;
        if (pipeline != null) pipeline.dispose();
        shader.dispose();
        image.dispose();
        disposed = true;
    }

    private static final String SHADER = WaterOptics.WGSL + """
            struct Frame {capture:mat4x4f, view:mat4x4f, right:vec4f, up:vec4f, forward:vec4f, origin:vec4f, translation:vec4f, convention:vec4f, waterLight:vec4f, waterSun:vec4f};
            @group(0) @binding(0) var<uniform> frame:Frame;
            @group(1) @binding(0) var bank:texture_2d<f32>;
            @group(1) @binding(1) var linearSampler:sampler;
            struct Pixel { @builtin(position) clip:vec4f, @location(0) ndc:vec2f };
            struct Hit { @location(0) color:vec4f, @builtin(frag_depth) depth:f32 };
            @vertex fn vertexMain(@builtin(vertex_index) id:u32)->Pixel {
                var v:Pixel;v.ndc=vec2f(f32((id<<1u)&2u),f32(id&2u))*2.-1.;
                v.clip=vec4f(v.ndc,0.,1.);return v;
            }
            fn texel(ndc:vec2f)->vec2f {return .5+ndc*vec2f(.5,.5*frame.convention.x);}
            fn rayDistance(depth:f32, along:f32, offsetSquared:f32)->f32 {
                let radius=depth*depth*32768.;
                return sqrt(max(0.,radius*radius+along*along-offsetSquared))-along;
            }
            fn sampleBank(uv:vec2f)->vec4f {
                let filtered=textureSampleLevel(bank,linearSampler,uv,0.);
                if(frame.convention.w>.5){
                    let size=vec2i(textureDimensions(bank,0));
                    let nearest=textureLoad(bank,clamp(vec2i(uv*vec2f(size)),vec2i(0),size-1),0);
                    // Reconstruct radiance within a surface. Interpolating a crown's
                    // radial depth with empty sky would move the result behind the ridge.
                    if(abs(filtered.a-nearest.a)>.006){return nearest;}
                }
                return filtered;
            }
            @fragment fn fragmentMain(v:Pixel)->Hit {
                let ray=normalize(frame.forward.xyz+v.ndc.x*frame.right.xyz+v.ndc.y*frame.up.xyz);
                let direction=frame.capture*vec4f(ray,0.);
                let uv=texel(direction.xy/direction.w);
                var color=sampleBank(uv);
                let advance=dot(frame.translation.xyz,ray);
                let shift=dot(frame.translation.xyz,frame.translation.xyz);
                if(shift>1e-10) {
                    let p=frame.origin.xyz+ray*rayDistance(color.a,advance,shift);
                    let last=frame.capture*vec4f(p,1.);
                    color=sampleBank(texel(last.xy/last.w));
                }
                if(color.a>=.9999){discard;}
                let distance=rayDistance(color.a,advance,shift);
                let clip=frame.view*vec4f(frame.origin.xyz+ray*distance,1.);
                var hit:Hit;hit.depth=clamp(mix(.5+.5*clip.z/clip.w,clip.z/clip.w,frame.convention.y),0.,1.);
                var radiance=color.rgb;
                if(frame.origin.w>0.){
                    // The live radius exceeds the 55 m limit of detailed lakebed shading.
                    let sky=select(vec3f(1.),vec3f(.016,.031,.063),frame.waterSun.z>.5);
                    let water=waterScatter(ray,distance,vec4f(frame.origin.xyz,frame.waterLight.w),
                        refractedSun(frame.waterSun.xy),sky,frame.waterLight.rgb,frame.waterSun.w>.5);
                    radiance=mix(radiance,water,waterlineBlend(ray,frame.origin.w));
                }
                hit.color=vec4f(radiance,select(1.,sqrt(max(0.,distance)/32768.),frame.convention.z>.5));
                return hit;
            }
            """;
}
