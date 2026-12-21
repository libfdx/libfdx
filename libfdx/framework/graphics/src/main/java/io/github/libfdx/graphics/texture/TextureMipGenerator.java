package io.github.libfdx.graphics.texture;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.internal.Cleanup;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.pipeline.state.ColorTargetState;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Objects;

/**
 * Render-thread area filtering of tightly packed RGBA8 data on a single graphics device.
 * The application owns this helper, the device and each returned texture. A generator
 * owns its pipeline and intermediate textures. Call {@link #releaseStaging()} after
 * the recording frame has been submitted or abandoned, typically at the start of the
 * next frame. Dispose on the same thread after the last such frame and before the device.
 *
 * <p>Use {@link TextureMipmaps#rgba8} for CPU preparation or when the application
 * has no active frame. GPU rounding may differ from CPU rounding.
 */
public final class TextureMipGenerator implements Disposable {
    private static final TextureFormat FORMAT = TextureFormat.RGBA8_UNORM;
    private final GraphicsDevice device;
    private final ShaderModule shader;
    private final ShaderParameterBlock block;
    private final ShaderParameterHandle extent, options;
    private final RenderPassDescriptor pass = new RenderPassDescriptor()
            .label("Filter RGBA8 mip").colorLoadOp(LoadOp.clear(0, 0, 0, 0)).colorStoreOp(StoreOp.store());
    private final ArrayList<Texture> staging = new ArrayList<>();
    private RenderPipeline pipeline;
    private boolean disposed;

    /** Checks whether the device advertises the required mip, sampling and render target support. */
    public static boolean supported(GraphicsCapabilities capabilities) {
        return capabilities.supports(GraphicsFeature.TEXTURE_MIP_LEVELS)
                && capabilities.supportsColorFormat(FORMAT) && capabilities.supportsColorFiltering(FORMAT)
                && capabilities.supportsSampleCount(FORMAT, 1);
    }

    public TextureMipGenerator(GraphicsDevice device) {
        this.device = Objects.requireNonNull(device);
        if (!supported(device.capabilities())) throw new FdxException("RGBA8 mip filtering is unsupported");
        shader = device.createShaderModule(ShaderModuleDescriptor.wgsl("Area filter RGBA8 mipmaps", FILTER));
        try {
            var layout = shader.reflection().requireBinding(0, 0).bufferLayout();
            block = ShaderParameterBlock.allocate(layout);
            extent = layout.requireHandle("extent");
            options = layout.requireHandle("options");
        } catch (RuntimeException | Error failure) {
            try {
                shader.dispose();
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    /**
     * Record an upload and generate the requested mip levels outside a render pass.
     * The frame must belong to this device. The descriptor is borrowed, unchanged,
     * and must describe a sampled, single-sample RGBA8_UNORM texture without storage
     * usage. The returned texture also supports rendering. Reads width * height * 4
     * bytes from the current buffer position without retaining or modifying the buffer.
     *
     * <p>Set srgb to decode and re-encode RGB in the filter, keeping alpha linear.
     * Set alphaWeighted for straight-alpha artwork. Levels use floor-halving and
     * area weights, including the last row and column of odd dimensions.
     * On failure abandon the frame and still release the staging resources.
     */
    public Texture upload(GraphicsFrame frame, TextureDescriptor descriptor, ByteBuffer rgba,
            boolean srgb, boolean alphaWeighted) {
        if (disposed) throw new FdxException("Texture mip generator is disposed");
        if (!device.providerId().equals(frame.providerId())) throw new FdxException("Frame provider mismatch");
        if (descriptor.format() != FORMAT || descriptor.sampleCount() != 1
                || !descriptor.usage().sampled() || descriptor.usage().storage())
            throw new FdxException("Expected a sampled, single-sample RGBA8_UNORM texture without storage usage");
        descriptor.validate(device.capabilities());
        int w = descriptor.width(), h = descriptor.height(), levels = descriptor.mipLevelCount();
        if (rgba == null || (long) w * h > rgba.remaining() / 4)
            throw new FdxException("Insufficient RGBA8 source bytes");

        var output = TextureDescriptor.rgba8RenderTarget(descriptor.label(), w, h)
                .usage(TextureUsage.SAMPLED_RENDER_ATTACHMENT)
                .wrap(descriptor.wrapS(), descriptor.wrapT()).mipLevelCount(levels)
                .filters(descriptor.minFilter(), descriptor.magFilter(), descriptor.mipmapFilter())
                .maxAnisotropy(descriptor.maxAnisotropy());
        Texture source = null;
        Texture target;
        if (device.supportsTextureBaseInitialization()) {
            target = device.createTextureWithBaseLevel(output, rgba);
        } else {
            source = stage(TextureDescriptor.rgba8("RGBA8 upload", w, h));
            device.writeTexture(source, rgba);
            target = device.createTexture(output);
        }
        try {
            if (source != null) filter(frame, source, 0, target, 0, false, false);
            if (levels == 1) return target;
            // Never sample another mip of the texture currently attached for rendering.
            Texture scratch = stage(TextureDescriptor.rgba8RenderTarget("Intermediate mip levels",
                    Math.max(1, w / 2), Math.max(1, h / 2)).mipLevelCount(levels - 1)
                    .filters(TextureFilter.NEAREST, TextureFilter.NEAREST, TextureMipmapFilter.NEAREST));
            for (int level = 1; level < levels; level++) {
                if ((level & 1) == 1)
                    filter(frame, level == 1 && source != null ? source : target,
                            level - 1, scratch, level - 1, srgb, alphaWeighted);
                else filter(frame, scratch, level - 2, target, level, srgb, alphaWeighted);
            }
            for (int level = 1; level < levels; level += 2)
                filter(frame, scratch, level - 1, target, level, false, false);
            return target;
        } catch (RuntimeException | Error failure) {
            staging.add(target);
            throw failure;
        }
    }

    private Texture stage(TextureDescriptor descriptor) {
        Texture texture = device.createTexture(descriptor);
        staging.add(texture);
        return texture;
    }

    private void filter(GraphicsFrame frame, Texture source, int src, Texture target, int dst, boolean srgb, boolean alpha) {
        var render = frame.commandEncoder().beginRenderPass(pass.colorAttachment(target.view(dst)));
        try {
            if (pipeline == null) {
                var layout = render.compatibility().targetLayout();
                pipeline = device.createRenderPipeline(RenderPipelineDescriptor.shader(shader, layout.colorFormat(0))
                        .renderTargetLayout(layout).colorTargets(ColorTargetState.opaque(layout.colorFormat(0)))
                        .sampledTextureCount(1).depthTestEnabled(false).depthWriteEnabled(false));
            }
            block.setFloat4(extent, source.mipWidth(src), source.mipHeight(src), target.mipWidth(dst), target.mipHeight(dst));
            block.setFloat4(options, src, srgb ? 1 : 0, alpha ? 1 : 0,
                    device.capabilities().renderedTextureOrigin() == TextureOrigin.BOTTOM_LEFT ? 1 : -1);
            render.setPipeline(pipeline);
            render.setTexture(0, source);
            render.setParameterBlock(0, 0, block);
            render.draw(3, 1, 0, 0);
        } finally {
            render.end();
        }
    }

    /** Retire intermediate resources only after all recorded uploads are submitted or abandoned. */
    public void releaseStaging() {
        if (staging.isEmpty()) return;
        var cleanup = new Cleanup();
        for (Texture texture : staging) cleanup.run(texture::dispose);
        staging.clear();
        cleanup.throwIfFailed();
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        var cleanup = new Cleanup();
        cleanup.run(this::releaseStaging);
        if (pipeline != null) cleanup.run(pipeline::dispose);
        cleanup.run(shader::dispose);
        cleanup.throwIfFailed();
    }

    private static final String FILTER = """
            struct Filter {extent:vec4f, options:vec4f};
            @group(0) @binding(0) var<uniform> params:Filter;
            @group(1) @binding(0) var scan:texture_2d<f32>;
            @group(1) @binding(1) var scanSampler:sampler;
            struct Pixel { @builtin(position) clip:vec4f, @location(0) uv:vec2f };
            @vertex fn vertexMain(@builtin(vertex_index) id:u32)->Pixel {
                let v=vec2f(f32((id<<1u)&2u),f32(id&2u));
                var p:Pixel;p.clip=vec4f(v*2.-1.,0.,1.);p.uv=vec2f(v.x,select(1.-v.y,v.y,params.options.w>0.));return p;
            }
            @fragment fn fragmentMain(p:Pixel)->@location(0) vec4f {
                let src=params.extent.xy;
                let dst=params.extent.zw;
                let pixel=floor(p.uv*dst);
                let level=i32(params.options.x);
                if(all(src==dst)){return textureSampleLevel(scan,scanSampler,(pixel+.5)/src,params.options.x);}
                // With 2*d+1 source texels, output i starts at 2*i and overlaps
                // three texels by (d-i)/d, 1 and (i+1)/d. Work in local weights
                // to avoid cancellation or reading beyond the last odd edge.
                let stride=min(src,vec2f(2.));
                let extra=src-stride*dst;
                let taps=vec2i(stride+extra);
                let first=vec2i(pixel*stride);
                let leading=select(vec2f(1.),(dst-pixel)/dst,extra>vec2f(0.));
                let trailing=(pixel+1.)/dst;
                let wx=vec3f(leading.x,1.,trailing.x);
                let wy=vec3f(leading.y,1.,trailing.y);
                var total=vec4f(0.);var weight=0.;
                for(var y=0;y<taps.y;y++){
                    for(var x=0;x<taps.x;x++){
                        let sample=textureLoad(scan,first+vec2i(x,y),level);
                        var rgb=sample.rgb;
                        if(params.options.y>.5){rgb=select(rgb/12.92,pow((rgb+.055)/1.055,vec3f(2.4)),rgb>vec3f(.04045));}
                        let a=wx[x]*wy[y];let w=a*select(1.,sample.a,params.options.z>.5);
                        total+=vec4f(rgb*w,sample.a*a);weight+=w;
                    }
                }
                let ratio=src/dst;
                var rgb=total.rgb/select(1.,weight,weight>0.);
                if(params.options.y>.5){rgb=select(12.92*rgb,1.055*pow(rgb,vec3f(1./2.4))-.055,rgb>vec3f(.0031308));}
                return floor(clamp(vec4f(rgb,total.a/(ratio.x*ratio.y)),vec4f(0.),vec4f(1.))*255.+.5)/255.;
            }
            """;
}
