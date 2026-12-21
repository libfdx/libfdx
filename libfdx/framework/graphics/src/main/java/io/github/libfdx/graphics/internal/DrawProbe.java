package io.github.libfdx.graphics.internal;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.internal.Cleanup;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.pass.CommandEncoder;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.graphics.texture.TextureView;
import io.github.libfdx.graphics.vertex.VertexAttribute;
import io.github.libfdx.graphics.vertex.VertexFormat;
import io.github.libfdx.graphics.vertex.VertexLayout;
import io.github.libfdx.runtime.core.RuntimeCore;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Runs once per programmable context, before the first application frame.
 * Uses the normal shader, binding, upload and draw paths. No test assets or
 * reference images are required. Backends own the target and submission.
 */
public final class DrawProbe implements AutoCloseable {
    public static final int WIDTH = 16;
    public static final int HEIGHT = 2;

    private static final VertexLayout VERTICES = VertexLayout.of(28,
            VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0),
            VertexAttribute.of(1, VertexFormat.UNORM8X4, 12),
            VertexAttribute.of(2, VertexFormat.FLOAT32X2, 16),
            VertexAttribute.of(3, VertexFormat.UNORM8X4, 24));
    private static final VertexLayout INSTANCES = VertexLayout.instance(24,
            VertexAttribute.of(4, VertexFormat.FLOAT32X4, 0),
            VertexAttribute.of(5, VertexFormat.FLOAT32X2, 16));

    private static final String COMMON = """
            struct Vertex {
                @location(0) position: vec3f,
                @location(1) tint: vec4f,
                @location(2) uv: vec2f,
                @location(3) paint: vec4f,
            };
            struct Output {
                @builtin(position) position: vec4f,
                @location(0) color: vec4f,
            };
            fn place(v: Vertex, x: f32, rgb: vec3f) -> Output {
                let pos = vec4f(v.position.x + x, v.position.yz, 1.);
                return Output(pos, v.tint * v.paint * vec4f(v.uv, 1., 1.) * vec4f(rgb, 1.));
            }
            @fragment fn fragmentMain(v: Output) -> @location(0) vec4f {
                return v.color;
            }
            """;
    private static final String BATCH = COMMON + """
            @vertex fn vertexMain(v: Vertex, @location(4) data: vec4f, @location(5) gb: vec2f) -> Output {
                return place(v, data.x + data.y, vec3f(data.z, gb) * data.w);
            }
            """;
    private static final String STATIC = COMMON + """
            @vertex fn vertexMain(v: Vertex) -> Output {
                return place(v, .125, vec3f(0., 0., 1.));
            }
            """;

    private final Disposable[] resources = new Disposable[8];
    private int count;

    public static boolean supported(GraphicsDevice device) {
        var caps = device.capabilities();
        if (!caps.supports(GraphicsFeature.INDEXED_DRAW) || !caps.supports(GraphicsFeature.INSTANCED_DRAW)) {
            return false;
        }
        var targets = device.shaderTargetSupport();
        if (targets.accepts(ShaderTarget.WEBGPU_WGSL.environment())
                || targets.accepts(ShaderTarget.WGPU_WGSL.environment())
                || RuntimeCore.nativeShaderCompilerAvailable()) {
            return true;
        }
        reportUnavailable(device, "requires precompiled shaders");
        return false;
    }

    private static void reportUnavailable(GraphicsDevice device, String reason) {
        System.err.println("[libFDX] Startup pixel check unavailable on " + device.providerId().value()
                + " (" + reason + "). Pipeline and draw validation remain active.");
    }

    /** Delay the check if a window starts minimized or with a placeholder surface. */
    public static boolean fits(GraphicsFrame frame) {
        return frame.width() >= WIDTH && frame.height() >= HEIGHT;
    }

    /**
     * For providers exposing only drawable readback. This consumes a separate
     * startup drawable. Restrict the pattern to a dim strip on a black clear.
     * Return true when the caller must acquire a fresh application frame.
     */
    public static boolean checkDrawable(GraphicsDevice device, GraphicsFrame frame) {
        if (!supported(device)) return false;
        if (!frame.frameBuffer().supportsReadPixelsRgba8()) {
            reportUnavailable(device, "surface does not support readback");
            return false;
        }
        int width = frame.width();
        int height = frame.height();
        try (var probe = new DrawProbe()) {
            probe.record(device, frame.commandEncoder(), frame.colorAttachment(), height, true);
            verify(device.providerId().value(), frame.frameBuffer().readPixelsRgba8(), width * 4, height, true);
        }
        return true;
    }

    public void record(GraphicsDevice device, CommandEncoder encoder, TextureView target, int height, boolean dim) {
        var instanced = pipeline(device, target, true);
        var singleStream = pipeline(device, target, false);
        byte tint = (byte) (dim ? 5 : 255);
        var vertices = bytes(4 * VERTICES.arrayStride());
        for (int i = 0; i < 4; i++) {
            vertices.putFloat(i == 0 || i == 3 ? -.125f : .125f).putFloat(i < 2 ? -1f : 1f).putFloat(.5f);
            vertices.put(tint).put(tint).put(tint).put((byte) 255).putFloat(1).putFloat(1).putInt(-1);
        }
        var geometry = upload(device, vertices, false);
        var indices = upload(device, bytes(20).putInt(0).putInt(0).putShort((short) 0).putShort((short) 1)
                .putShort((short) 2).putShort((short) 0).putShort((short) 2).putShort((short) 3), true);
        var pair = upload(device, instance(instance(bytes(48), -.75f, 1, 0, 0), -.375f, 1, 1, 0), false);
        var one = upload(device, instance(bytes(24), .625f, 0, 1, 0), false);
        var pass = encoder.beginRenderPass(new RenderPassDescriptor().label("libFDX startup draw check")
                .colorAttachment(target).colorLoadOp(LoadOp.clear(0, 0, 0, 1)).colorStoreOp(StoreOp.store()));
        try {
            pass.setViewport(0, (height - HEIGHT) / 2, WIDTH, HEIGHT);
            pass.setPipeline(instanced);
            pass.setVertexBuffer(0, geometry);
            pass.setVertexBuffer(1, pair);
            pass.setIndexBuffer(indices);
            pass.drawIndexed(6, 2, 4, 0, 0);
            pass.setPipeline(singleStream);
            pass.drawIndexed(6, 1, 4, 0, 0);
            pass.setPipeline(instanced);
            pass.setVertexBuffer(1, one);
            pass.drawIndexed(6, 1, 4, 0, 0);
        } finally {
            pass.end();
        }
    }

    private RenderPipeline pipeline(GraphicsDevice device, TextureView target, boolean instanced) {
        String label = instanced ? "libFDX startup instanced" : "libFDX startup packed";
        var shader = own(device.createShaderModule(ShaderModuleDescriptor.wgsl(label, instanced ? BATCH : STATIC)));
        var state = RenderPipelineDescriptor.shader(shader, target.format()).label(label)
                .depthTestEnabled(false).depthWriteEnabled(false);
        if (instanced) state.vertexLayouts(VERTICES, INSTANCES);
        else state.vertexLayout(VERTICES);
        return own(device.createRenderPipeline(state));
    }

    private static ByteBuffer bytes(int size) {
        return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
    }

    private static ByteBuffer instance(ByteBuffer data, float x, float r, float g, float b) {
        return data.putFloat(x).putFloat(0).putFloat(r).putFloat(1).putFloat(g).putFloat(b);
    }

    private Buffer upload(GraphicsDevice device, ByteBuffer data, boolean index) {
        Buffer buffer = own(device.createBuffer(index
                ? BufferDescriptor.staticIndex("libFDX startup indices", data.position())
                : BufferDescriptor.staticVertex("libFDX startup vertices", data.position())));
        device.writeBuffer(buffer, data.flip());
        return buffer;
    }

    private <T extends Disposable> T own(T resource) {
        resources[count++] = resource;
        return resource;
    }

    public static void verify(String provider, ByteBuffer rgba, int rowBytes, int height, boolean dim) {
        int row = height / 2 * rowBytes;
        if (rgba == null || rowBytes < WIDTH * 4 || height < HEIGHT || rgba.limit() / rowBytes < height) {
            throw new FdxException("libFDX startup draw check failed on " + provider + " (incomplete readback)");
        }
        // The low three bits are the expected R, G and B channels, respectively.
        check(provider, rgba, row, 2, 4, dim, "first instance");
        check(provider, rgba, row, 5, 6, dim, "second instance");
        check(provider, rgba, row, 9, 1, dim, "packed vertices");
        check(provider, rgba, row, 13, 2, dim, "one instance after a pipeline switch");
        check(provider, rgba, row, 0, 0, dim, "clear background");
    }

    private static void check(String provider, ByteBuffer rgba, int row, int x, int expected, boolean dim, String draw) {
        int rgb = 0;
        int mask = 0;
        for (int i = 0; i < 3; i++) {
            int value = rgba.get(row + x * 4 + i) & 255;
            rgb = (rgb << 8) | value;
            mask = (mask << 1) | (value >= (dim ? 2 : 160) ? 1 : 0);
        }
        if (mask != expected) {
            throw new FdxException("libFDX startup draw check failed on " + provider + " for " + draw
                    + " (pixel " + x + ", RGB 0x" + Integer.toHexString(rgb) + "). Rendering stopped.");
        }
    }

    @Override
    public void close() {
        var cleanup = new Cleanup();
        while (count > 0) cleanup.run(resources[--count]::dispose);
        cleanup.throwIfFailed();
    }

}
