package io.github.libfdx.tests;

import io.github.libfdx.Fdx;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.tests.utils.shared.GraphicsParityTest;
import java.nio.ByteBuffer;

/** An asymmetric opaque and cutout sprite with an independently specified final image on the host. */
public final class GraphicsRegressionTest extends GraphicsParityTest {
    // Primaries and endpoints survive both linear and sRGB surfaces. Holes expose the far instance.
    private static final String[] SPRITE = {
            "CCCCCC..", "WWCGCC..", "CCGGGCCC", "CCCGCCCC",
            "CCGGGCCC", "CGGGGGCC", "BBBKBBBR", "BBBBBRRR"
    };
    private static final String SHADER = """
            struct VertexOutput {
                @builtin(position) position : vec4f,
                @location(0) uv : vec2f,
                @location(1) @interpolate(flat) layer : u32,
            };
            @group(0) @binding(0) var sprite : texture_2d<f32>;
            @group(0) @binding(1) var nearestSampler : sampler;

            @vertex
            fn vertexMain(@builtin(vertex_index) vertex : u32, @builtin(instance_index) layer : u32) -> VertexOutput {
                let corner = vec2f(f32((vertex << 1u) & 2u), f32(vertex & 2u));
                var out : VertexOutput;
                out.position = vec4f(corner * 2.0 - 1.0, 0.25 + f32(layer) * 0.5, 1.0);
                out.uv = vec2f(corner.x, 1.0 - corner.y);
                out.layer = layer;
                return out;
            }

            @fragment
            fn fragmentMain(input : VertexOutput) -> @location(0) vec4f {
                // Resolve exact texel boundary ties consistently on odd-sized surfaces.
                let color = textureSample(sprite, nearestSampler, input.uv + vec2f(0.000001));
                if (input.layer == 0u) {
                    if (color.a < 0.5) { discard; }
                    return color;
                }
                return vec4f(1.0, 1.0, 0.0, 1.0);
            }
            """;
    private final RenderPassDescriptor passDescriptor = new RenderPassDescriptor()
            .label("visual regression").colorLoadOp(LoadOp.clear(1, 0, 1, 1))
            .colorStoreOp(StoreOp.store()).depthClear(1.0f);
    private Texture texture;
    private ShaderModule shader;
    private RenderPipeline pipeline;

    public GraphicsRegressionTest(long exitAfterFrames) {
        super(exitAfterFrames);
    }

    @Override
    public void create(Fdx fdx) {
        initialize(fdx, "GraphicsRegressionTest");
        var device = graphics.device();
        boolean initializeBase = device.supportsTextureBaseInitialization();
        // Leave one texel before the borrowed range. A provider reading from byte zero
        // instead of the active position will shift the entire reference pattern.
        int offset = initializeBase ? 4 : 0;
        ByteBuffer data = rgba8(8, initializeBase ? 9 : 8);
        data.position(offset);
        for (String row : SPRITE) {
            for (int x = 0; x < row.length(); x++) {
                char texel = row.charAt(x);
                data.put((byte) ("RW".indexOf(texel) >= 0 ? 255 : 0));
                data.put((byte) ("GCW".indexOf(texel) >= 0 ? 255 : 0));
                data.put((byte) ("BCW".indexOf(texel) >= 0 ? 255 : 0));
                data.put((byte) (texel == '.' ? 0 : 255));
            }
        }
        data.flip().position(offset);
        var descriptor = TextureDescriptor.rgba8("cutout sprite", 8, 8).filter(TextureFilter.NEAREST);
        if (initializeBase) {
            texture = device.createTextureWithBaseLevel(descriptor, data);
            if (data.position() != offset || data.remaining() != 8 * 8 * 4)
                throw new IllegalStateException("Base upload modified the borrowed texel range");
        } else {
            texture = device.createTexture(descriptor);
            device.writeTexture(texture, data);
        }
        shader = graphics.device().createShaderModule(ShaderModuleDescriptor.wgsl("visual regression", SHADER));
        pipeline = graphics.device().createRenderPipeline(RenderPipelineDescriptor.shader(shader, graphics.surfaceFormat())
                .label("near cutout then far background").sampledTextureCount(1)
                .depthTestEnabled(true).depthWriteEnabled(true));
        markCreated();
    }

    @Override
    public void render() {
        GraphicsFrame frame = graphics.currentFrame();
        RenderPass pass = frame.commandEncoder().beginRenderPass(passDescriptor.colorAttachment(frame.colorAttachment()));
        pass.setPipeline(pipeline);
        pass.setTexture(0, texture);
        pass.draw(3, 2, 0, 0);
        pass.end();
        finishFrame();
    }

    @Override
    public void dispose() {
        dispose(pipeline);
        dispose(shader);
        dispose(texture);
        verifyDisposed();
    }

}
