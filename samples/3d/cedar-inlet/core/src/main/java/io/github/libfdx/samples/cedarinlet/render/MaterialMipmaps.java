package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.assets.loaders.ImageData;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import java.util.ArrayList;

/** Build the scanned materials' mip chains on the graphics device as each image arrives. */
public final class MaterialMipmaps implements Disposable {
    private final GraphicsDevice device;
    private final ShaderModule shader;
    private final ShaderParameterBlock block;
    private final ShaderParameterHandle extent, options;
    private final RenderPassDescriptor pass = new RenderPassDescriptor()
            .label("Filter material mip").colorLoadOp(LoadOp.clear(0,0,0,0)).colorStoreOp(StoreOp.store());
    private final ArrayList<Texture> staging = new ArrayList<>();
    private RenderPipeline pipeline;
    private boolean disposed;

    public MaterialMipmaps(GraphicsDevice device) {
        this.device = device;
        shader = device.createShaderModule(ShaderModuleDescriptor.wgsl("Area filter material mipmaps", FILTER));
        var layout = shader.reflection().requireBinding(0, 0).bufferLayout();
        block = ShaderParameterBlock.allocate(layout);
        extent = layout.requireHandle("extent");
        options = layout.requireHandle("options");
    }

    public Texture upload(GraphicsFrame frame, TextureDescriptor descriptor, ImageData image, boolean srgb, boolean alpha) {
        int w = image.width(), h = image.height(), levels = descriptor.mipLevelCount();
        Texture source = device.createTexture(TextureDescriptor.rgba8("Material upload", w, h));
        staging.add(source);
        device.writeTexture(source, image.rgba());
        Texture target = device.createTexture(descriptor.usage(TextureUsage.SAMPLED_RENDER_ATTACHMENT));
        try {
            filter(frame, source, 0, target, 0, false, false);
            if (levels == 1) return target;
            Texture scratch = device.createTexture(TextureDescriptor.rgba8("Intermediate material mips",
                    Math.max(1,w/2),Math.max(1,h/2)).usage(TextureUsage.SAMPLED_RENDER_ATTACHMENT)
                    .mipLevelCount(levels-1).filters(TextureFilter.NEAREST,TextureFilter.NEAREST,TextureMipmapFilter.NEAREST));
            staging.add(scratch);
            for (int level = 1; level < levels; level++) {
                if ((level & 1) == 1) filter(frame, level == 1 ? source : target, level-1, scratch, level-1, srgb, alpha);
                else filter(frame, scratch, level-2, target, level, srgb, alpha);
            }
            for (int level = 1; level < levels; level += 2) filter(frame, scratch, level-1, target, level, false, false);
            return target;
        } catch (RuntimeException | Error failure) {
            staging.add(target);
            throw failure;
        }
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
            render.setTexture(0,source);
            render.setParameterBlock(0,0,block);
            render.draw(3,1,0,0);
        } finally {
            render.end();
        }
    }

    public void afterSubmission() {
        for (var texture : staging) texture.dispose();
        staging.clear();
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        if (disposed) return;
        afterSubmission();
        if (pipeline != null) pipeline.dispose();
        shader.dispose();
        disposed = true;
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
                let ratio=params.extent.xy/params.extent.zw;
                let lo=floor(p.uv*params.extent.zw)*ratio;let hi=lo+ratio;
                let level=i32(params.options.x);
                if(all(ratio==vec2f(1.))){return textureSampleLevel(scan,scanSampler,(floor(lo)+.5)/params.extent.xy,params.options.x);}
                var total=vec4f(0.);var weight=0.;
                for(var y=i32(floor(lo.y));y<i32(ceil(hi.y));y++){
                    for(var x=i32(floor(lo.x));x<i32(ceil(hi.x));x++){
                        let area=min(hi,vec2f(f32(x+1),f32(y+1)))-max(lo,vec2f(f32(x),f32(y)));
                        let sample=textureLoad(scan,vec2i(x,y),level);
                        var rgb=sample.rgb;
                        if(params.options.y>.5){rgb=select(rgb/12.92,pow((rgb+.055)/1.055,vec3f(2.4)),rgb>vec3f(.04045));}
                        let a=area.x*area.y;let w=a*select(1.,sample.a,params.options.z>.5);
                        total+=vec4f(rgb*w,sample.a*a);weight+=w;
                    }
                }
                var rgb=total.rgb/max(weight,.000001);
                if(params.options.y>.5){rgb=select(12.92*rgb,1.055*pow(rgb,vec3f(1./2.4))-.055,rgb>vec3f(.0031308));}
                return floor(clamp(vec4f(rgb,total.a/(ratio.x*ratio.y)),vec4f(0.),vec4f(1.))*255.+.5)/255.;
            }
            """;
}
