package io.github.libfdx.graphics.vulkan.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.display.Display;
import io.github.libfdx.graphics.GraphicsEnvironment;
import io.github.libfdx.graphics.attachment.GraphicsAttachment;
import io.github.libfdx.graphics.attachment.NativeWindow;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.pass.CommandEncoder;
import io.github.libfdx.graphics.pass.ComputePass;
import io.github.libfdx.graphics.pass.ComputePassDescriptor;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderModuleSource;
import io.github.libfdx.graphics.shader.runtime.ShaderPassId;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineRequest;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationOperation;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.vulkan.VulkanConfiguration;
import io.github.libfdx.runtime.core.RuntimeCore;
import io.github.libfdx.runtime.core.RuntimeCoreProvider;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompiler;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NativeVulkanAttachmentTest {
    private final List<String> calls = new ArrayList<>();
    private final NativeVulkanBindings api = bindings("test");
    private long handle;
    private boolean canRead;

    @Test
    void reportsSwapchainReadbackAvailabilityWithoutConsumingTheFrame() {
        GraphicsAttachment graphics = create(api);
        assertTrue(graphics.beginFrame());
        var surface = graphics.currentFrame().frameBuffer();
        assertFalse(surface.supportsReadPixelsRgba8());
        graphics.endFrame();
        canRead = true;
        assertTrue(graphics.beginFrame());
        assertTrue(graphics.currentFrame().frameBuffer().supportsReadPixelsRgba8());
        graphics.endFrame();
        graphics.dispose();
        assertFalse(surface.supportsReadPixelsRgba8());
    }

    @Test
    void rejectsOverlappingPassesAndRequiresAnActiveFrame() {
        GraphicsAttachment graphics = create(api);
        assertEquals(TextureFormat.BGRA8_UNORM, graphics.surfaceFormat());
        assertThrows(FdxException.class, graphics::currentFrame);
        assertTrue(graphics.beginFrame());
        assertThrows(FdxException.class, graphics::beginFrame);
        CommandEncoder encoder = graphics.currentFrame().commandEncoder();
        RenderPassDescriptor descriptor =
                new RenderPassDescriptor().colorAttachment(graphics.currentFrame().colorAttachment());
        ComputePassDescriptor compute = ComputePassDescriptor.create("compute");
        RenderPass pass = encoder.beginRenderPass(descriptor);
        assertThrows(FdxException.class, () -> pass.draw(3, 1, 0, 0));
        assertThrows(FdxException.class, () -> encoder.beginComputePass(compute));
        assertThrows(FdxException.class, graphics::endFrame);
        pass.end();
        pass.end();
        ComputePass next = encoder.beginComputePass(compute);
        assertThrows(FdxException.class, () -> encoder.beginRenderPass(descriptor));
        assertThrows(FdxException.class, graphics::endFrame);
        next.end();
        graphics.endFrame();
        assertThrows(FdxException.class, () -> encoder.beginRenderPass(descriptor));
        assertEquals(List.of("beginFrame", "beginRenderPass", "endRenderPass", "endFrame"), calls);
        graphics.dispose();
    }

    @Test
    void rejectsForeignOrDisposedResourcesBeforeCallingTheDriver() {
        GraphicsAttachment first = create(api);
        GraphicsAttachment second = create(api);
        GraphicsAttachment other = create(bindings("other"));
        Buffer buffer = first.device().createBuffer(
                new BufferDescriptor().size(16).usage(BufferUsage.VERTEX));
        ByteBuffer data = ByteBuffer.allocateDirect(32);
        assertThrows(FdxException.class, () -> first.device().writeBuffer(buffer, data));
        data.limit(16);
        assertThrows(FdxException.class, () -> second.device().writeBuffer(buffer, data));
        assertThrows(FdxException.class, () -> other.device().writeBuffer(buffer, data));
        first.device().writeBuffer(buffer, data);
        buffer.dispose();
        buffer.dispose();
        assertThrows(FdxException.class, () -> first.device().writeBuffer(buffer, data));
        assertEquals(List.of("writeBuffer", "destroyBuffer"), calls);

        assertTrue(first.beginFrame());
        assertTrue(second.beginFrame());
        RenderPassDescriptor foreign =
                new RenderPassDescriptor().colorAttachment(first.currentFrame().colorAttachment());
        CommandEncoder encoder = second.currentFrame().commandEncoder();
        assertThrows(FdxException.class, () -> encoder.beginRenderPass(foreign));
        assertFalse(calls.contains("beginRenderPass"));
        first.endFrame();
        second.endFrame();
        first.dispose();
        second.dispose();
        other.dispose();
    }

    @Test
    void appliesResizeAtTheFrameBoundaryAndReleasesTheContextOnce() {
        GraphicsAttachment graphics = create(api);
        assertTrue(graphics.beginFrame());
        graphics.resize(800, 600);
        assertEquals(640, graphics.currentFrame().width());
        graphics.endFrame();
        assertTrue(graphics.beginFrame());
        assertEquals(800, graphics.currentFrame().width());
        assertEquals(600, graphics.currentFrame().height());
        graphics.endFrame();
        graphics.dispose();
        graphics.dispose();
        assertThrows(FdxException.class, graphics::device);
        assertFalse(graphics.beginFrame());
        assertEquals(List.of("beginFrame", "resize", "endFrame", "beginFrame", "endFrame",
                "waitPreparations", "destroy"), calls);
    }

    @Test
    void rejectedAndCancelledPreparationsReleaseTheirRetainedContextBeforeShutdown() {
        RuntimeCoreProvider original = RuntimeCore.provider();
        GraphicsAttachment graphics = create(api);
        RuntimeShaderCompiler compiler = stub(RuntimeShaderCompiler.class, (proxy, method, args) ->
                fail("Cancelled preparation invoked " + method.getName()));
        try {
            RuntimeCore.registerProvider(stub(RuntimeCoreProvider.class, (proxy, method, args) -> {
                assertEquals("shaderCompiler", method.getName());
                return compiler;
            }));
            ShaderPipelineRequest request = new ShaderPipelineRequest(
                    ShaderModuleSource.deferred("main", "main", () -> {
                        calls.add("generate");
                        return fail("Cancelled source generated");
                    }),
                    new RenderPipelineDescriptor().colorFormat(TextureFormat.BGRA8_UNORM),
                    ShaderPassId.FORWARD, 0);
            ShaderPreparationOperation accepted = graphics.device().prepareRenderPipeline(request);
            assertThrows(FdxException.class, () -> graphics.device().prepareRenderPipeline(request));
            assertFalse(accepted.isDone());
            graphics.dispose();
            assertTrue(accepted.isDisposed());
            assertTrue(accepted.isDone());
            assertEquals(List.of("retain", "retain", "destroy", "disposeWorkers", "destroy",
                    "waitPreparations", "destroy"), calls);
        } finally {
            RuntimeCore.registerProvider(original);
            graphics.dispose();
        }
    }

    private GraphicsAttachment create(NativeVulkanBindings bindings) {
        Display display = stub(Display.class, (proxy, method, args) -> switch (method.getName()) {
            case "framebufferWidth" -> 640;
            case "framebufferHeight" -> 480;
            default -> fail(method.getName());
        });
        GraphicsEnvironment environment = new GraphicsEnvironment() {
            @Override
            public Display display() {
                return display;
            }

            @Override
            public NativeWindow nativeWindow() {
                return NativeWindow.glfw(1);
            }

        };
        return NativeVulkanAttachment.create(bindings, new VulkanConfiguration(), environment);
    }

    private NativeVulkanBindings bindings(String name) {
        return stub(NativeVulkanBindings.class, (proxy, method, args) -> switch (method.getName()) {
            case "backendName" -> name;
            case "supportFailureReason" -> null;
            case "create", "createBuffer", "createTexture" -> ++handle;
            case "surfaceFormat" -> 44;
            case "supportsReadPixelsRgba8" -> canRead;
            case "createWorkers" -> new SingleSlotWorkers();
            case "beginFrame" -> calls.add(method.getName());
            case "resize", "beginRenderPass", "endRenderPass", "endFrame", "writeBuffer",
                    "destroyBuffer", "retain", "waitPreparations", "destroy" -> {
                calls.add(method.getName());
                yield null;
            }
            default -> fail(method.getName());
        });
    }

    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
    }

    private final class SingleSlotWorkers implements NativeVulkanBindings.Workers {
        private Runnable pending;

        @Override
        public boolean submit(Runnable task) {
            if (pending != null) return false;
            pending = task;
            return true;
        }

        @Override
        public void dispose() {
            calls.add("disposeWorkers");
            pending.run();
        }

    }

}
