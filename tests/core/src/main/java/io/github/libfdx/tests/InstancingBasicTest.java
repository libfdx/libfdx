package io.github.libfdx.tests;

import io.github.libfdx.tests.utils.instancingbasictest.InstancingPixels;
import io.github.libfdx.tests.utils.shared.GraphicsParityTest;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import io.github.libfdx.Fdx;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.vertex.VertexAttribute;
import io.github.libfdx.graphics.vertex.VertexFormat;
import io.github.libfdx.graphics.vertex.VertexLayout;

/**
 * Runs the instance-step vertex layout parity test.
 *
 * @author xpenatan
 */
public final class InstancingBasicTest extends GraphicsParityTest {
    private static final int QUAD_VERTEX_COUNT = 4;
    private static final int QUAD_INDEX_COUNT = 6;
    private static final int INSTANCE_COUNT = 12;
    private static final int BYTES_PER_QUAD_VERTEX = 28;
    private static final int FLOATS_PER_INSTANCE = 6;
    private static final int BYTES_PER_INSTANCE = FLOATS_PER_INSTANCE * 4;
    private static final VertexLayout QUAD_LAYOUT = VertexLayout.of(BYTES_PER_QUAD_VERTEX,
            VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0),
            VertexAttribute.of(1, VertexFormat.UNORM8X4, 12),
            VertexAttribute.of(2, VertexFormat.FLOAT32X2, 16),
            VertexAttribute.of(3, VertexFormat.UNORM8X4, 24));
    private static final VertexLayout INSTANCE_LAYOUT = VertexLayout.instance(BYTES_PER_INSTANCE,
            VertexAttribute.of(4, VertexFormat.FLOAT32X4, 0),
            VertexAttribute.of(5, VertexFormat.FLOAT32X2, 16));
    private static final short[] QUAD_INDICES = { 0, 0, 0, 0, 0, 1, 2, 0, 2, 3 };
    private static final int FIRST_INDEX = QUAD_INDICES.length - QUAD_INDEX_COUNT;
    // Offset XY, red, scale, green and blue. The one-record buffer has no spare stride.
    private static final float[] SINGLE_INSTANCE = { 0, 0, 0, 1, 1, 0 };
    private static final float[] INSTANCE_DATA = {
            -0.66f, 0.42f, 0.98f, 1.0f, 0.24f, 0.24f,
            -0.22f, 0.42f, 0.95f, 1.0f, 0.72f, 0.18f,
            0.22f, 0.42f, 0.18f, 1.0f, 0.75f, 0.98f,
            0.66f, 0.42f, 0.30f, 1.0f, 0.96f, 0.46f,
            -0.66f, 0.00f, 0.96f, 1.0f, 0.36f, 0.84f,
            -0.22f, 0.00f, 0.32f, 1.0f, 0.90f, 0.88f,
            0.22f, 0.00f, 0.98f, 1.0f, 0.88f, 0.24f,
            0.66f, 0.00f, 0.48f, 0.54f, 1.0f, 1.0f,
            -0.66f, -0.42f, 0.86f, 1.0f, 0.26f, 0.30f,
            -0.22f, -0.42f, 0.22f, 1.0f, 0.82f, 0.42f,
            0.22f, -0.42f, 0.92f, 1.0f, 0.54f, 0.18f,
            0.66f, -0.42f, 0.18f, 1.0f, 0.62f, 0.96f
    };
    private static final String VERTEX_TYPES = """
            struct Quad {
                @location(0) position : vec3f,
                @location(1) tint : vec4f,
                @location(2) uv : vec2f,
                @location(3) paint : vec4f,
            };
            struct VertexOutput {
                @builtin(position) position : vec4f,
                @location(0) color : vec4f,
            };
            fn quad(input : Quad, offset : vec2f, scale : f32, rgb : vec3f) -> VertexOutput {
                let position = vec4f(input.position.xy * scale + offset, input.position.z, 1.);
                let color = input.tint * input.paint * vec4f(input.uv, 1., 1.) * vec4f(rgb, 1.);
                return VertexOutput(position, color);
            }
            @fragment fn fragmentMain(input : VertexOutput) -> @location(0) vec4f {
                return input.color;
            }
            """;
    private static final String SHADER_SOURCE = VERTEX_TYPES + """
            @vertex fn vertexMain(input : Quad, @location(4) data : vec4f, @location(5) gb : vec2f) -> VertexOutput {
                return quad(input, data.xy, data.w, vec3f(data.z, gb));
            }
            """;
    private static final String STATIC_SOURCE = VERTEX_TYPES + """
            @vertex fn vertexMain(input : Quad) -> VertexOutput {
                return quad(input, vec2f(.88, 0.), 1., vec3f(0., 0., 1.));
            }
            """;

    private final RenderPassDescriptor passDescriptor = new RenderPassDescriptor()
            .label("instancing basic pass")
            .colorLoadOp(LoadOp.clear(0.02f, 0.025f, 0.035f, 1.0f))
            .colorStoreOp(StoreOp.store());
    private ShaderModule shaderModule;
    private RenderPipeline pipeline;
    private Buffer quadVertexBuffer;
    private Buffer indexBuffer;
    private Buffer instanceBuffer;
    private Buffer singleInstance;
    private ShaderModule staticShader;
    private RenderPipeline staticPipeline;
    private boolean checked;

    private static ByteBuffer quadVertices() {
        ByteBuffer data = ByteBuffer.allocateDirect(QUAD_VERTEX_COUNT * BYTES_PER_QUAD_VERTEX).order(ByteOrder.nativeOrder());
        for (int i = 0; i < QUAD_VERTEX_COUNT; i++) {
            data.putFloat(i == 0 || i == 3 ? -.1f : .1f).putFloat(i < 2 ? -.1f : .1f).putFloat(0);
            data.putInt(-1).putFloat(1).putFloat(1).putInt(-1);
        }
        return data.flip();
    }

    /**
     * Creates an instance-step vertex layout parity test.
     *
     * @param exitAfterFrames the exit after frames
     */
    public InstancingBasicTest(long exitAfterFrames) {
        super(exitAfterFrames);
    }

    @Override
    public void create(Fdx fdx) {
        initialize(fdx, "InstancingBasicTest");
        quadVertexBuffer = graphics.device().createBuffer(BufferDescriptor.staticVertex(
                "instancing basic quad vertices", QUAD_VERTEX_COUNT * BYTES_PER_QUAD_VERTEX));
        graphics.device().writeBuffer(quadVertexBuffer, quadVertices());
        indexBuffer = graphics.device().createBuffer(BufferDescriptor.staticIndex(
                "instancing basic quad indices", QUAD_INDICES.length * 2));
        graphics.device().writeBuffer(indexBuffer, shorts(QUAD_INDICES));
        instanceBuffer = graphics.device().createBuffer(BufferDescriptor.staticVertex(
                "instancing basic instance data", INSTANCE_COUNT * BYTES_PER_INSTANCE));
        graphics.device().writeBuffer(instanceBuffer, floats(INSTANCE_DATA));
        shaderModule = graphics.device().createShaderModule(ShaderModuleDescriptor
                .wgsl("instancing basic shader", SHADER_SOURCE));
        pipeline = graphics.device().createRenderPipeline(RenderPipelineDescriptor
                .shader(shaderModule, graphics.surfaceFormat())
                .label("instancing basic pipeline")
                .vertexLayouts(QUAD_LAYOUT, INSTANCE_LAYOUT)
                .depthWriteEnabled(false));
        singleInstance = graphics.device().createBuffer(BufferDescriptor.staticVertex(
                "one instance", BYTES_PER_INSTANCE));
        graphics.device().writeBuffer(singleInstance, floats(SINGLE_INSTANCE));
        staticShader = graphics.device().createShaderModule(ShaderModuleDescriptor.wgsl("packed quad", STATIC_SOURCE));
        staticPipeline = graphics.device().createRenderPipeline(RenderPipelineDescriptor
                .shader(staticShader, graphics.surfaceFormat())
                .label("single stream control")
                .vertexLayout(QUAD_LAYOUT)
                .depthWriteEnabled(false));
        markCreated();
    }

    @Override
    public void render() {
        GraphicsFrame frame = graphics.currentFrame();
        passDescriptor.colorAttachment(frame.colorAttachment());
        RenderPass pass = frame.commandEncoder().beginRenderPass(passDescriptor);
        pass.setPipeline(pipeline);
        pass.setVertexBuffer(0, quadVertexBuffer);
        pass.setVertexBuffer(1, instanceBuffer);
        pass.setIndexBuffer(indexBuffer);
        pass.drawIndexed(QUAD_INDEX_COUNT, INSTANCE_COUNT, FIRST_INDEX, 0, 0);
        pass.setPipeline(staticPipeline);
        pass.drawIndexed(QUAD_INDEX_COUNT, 1, FIRST_INDEX, 0, 0);
        pass.setPipeline(pipeline);
        pass.setVertexBuffer(1, singleInstance);
        pass.drawIndexed(QUAD_INDEX_COUNT, 1, FIRST_INDEX, 0, 0);
        pass.end();
        if (!checked && requiresCompletion()) {
            checked = true;
            if (frame.frameBuffer().supportsReadPixelsRgba8()) {
                ByteBuffer pixels = frame.frameBuffer().readPixelsRgba8();
                int width = framebufferWidth();
                InstancingPixels.verify(width, framebufferHeight(), (x, y) -> {
                    int i = (y * width + x) * 4;
                    return (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8 | (pixels.get(i + 2) & 255);
                });
                logger.info("InstancingBasicTest PIXELS_VERIFIED");
            } else {
                logger.info("InstancingBasicTest PIXELS_UNSUPPORTED by framebuffer, external capture required");
            }
        }
        finishFrame();
    }

    @Override
    public void dispose() {
        dispose(staticPipeline);
        dispose(staticShader);
        dispose(singleInstance);
        dispose(pipeline);
        dispose(shaderModule);
        dispose(quadVertexBuffer);
        dispose(indexBuffer);
        dispose(instanceBuffer);
        verifyDisposed();
    }
}
