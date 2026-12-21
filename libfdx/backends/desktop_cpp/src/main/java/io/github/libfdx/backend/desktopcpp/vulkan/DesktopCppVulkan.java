package io.github.libfdx.backend.desktopcpp.vulkan;

import com.github.xpenatan.jnative.interop.NativeImport;
import com.github.xpenatan.jnative.interop.NativeInclude;

import io.github.libfdx.backend.desktopcpp.DesktopCppAssetExecutor;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanBindings;

import java.nio.ByteBuffer;

/** jNative Vulkan bindings and shader preparation workers. */
@NativeInclude("libfdx_jnative.hpp")
final class DesktopCppVulkan implements NativeVulkanBindings {
    static final DesktopCppVulkan INSTANCE = new DesktopCppVulkan();

    private DesktopCppVulkan() {
    }

    @Override
    public String backendName() {
        return "jNative";
    }

    @Override
    public Workers createWorkers(int workers, int capacity) {
        return new PreparationWorkers(new DesktopCppAssetExecutor(workers, capacity));
    }

    private static final class PreparationWorkers implements Workers {
        private final DesktopCppAssetExecutor executor;

        PreparationWorkers(DesktopCppAssetExecutor executor) {
            this.executor = executor;
        }

        @Override
        public boolean submit(Runnable task) {
            return executor.submit(task);
        }

        @Override
        public void dispose() {
            // The worker threads drain independently during the native context wait.
            executor.dispose();
        }

    }

    @Override
    public void waitPreparations(long context) {
        native_waitPreparations(context);
    }

    @NativeImport("fdx_desktop_vulkan_wait_preparations")
    private static native void native_waitPreparations(long context);

    @Override
    public long createCompute(long context, int[] words, String entry, int[] bindings) {
        return native_createCompute(context, words, entry, bindings);
    }

    @NativeImport("fdx_jn_vulkan_create_compute")
    private static native long native_createCompute(long context, int[] words, String entry, int[] bindings);

    @Override
    public void dispatchCompute(
            long context, long pipeline, long[] resources, int count, int x, int y, int z) {
        native_dispatchCompute(context, pipeline, resources, count, x, y, z);
    }

    @NativeImport("fdx_jn_vulkan_dispatch_compute")
    private static native void native_dispatchCompute(
            long context, long pipeline, long[] resources, int count, int x, int y, int z);

    @Override
    public void copyBuffer(
            long context,
            long source,
            int sourceOffset,
            long destination,
            int destinationOffset,
            int size) {
        native_copyBuffer(context, source, sourceOffset, destination, destinationOffset, size);
    }

    @NativeImport("fdx_desktop_vulkan_copy_buffer")
    private static native void native_copyBuffer(
            long context,
            long source,
            int sourceOffset,
            long destination,
            int destinationOffset,
            int size);

    @Override
    public void readBuffer(long source, int offset, ByteBuffer output, int size) {
        native_readBuffer(source, offset, output, size);
    }

    @NativeImport("fdx_jn_vulkan_read_buffer")
    private static native void native_readBuffer(long source, int offset, ByteBuffer output, int size);

    private static boolean vulkanSupported() {
        return glfwVulkanSupported();
    }

    private static int requiredInstanceExtensionCount() {
        return glfwGetRequiredInstanceExtensions();
    }

    @Override
    public String supportFailureReason() {
        if (!vulkanSupported()) {
            return "Vulkan is not supported by GLFW on this system";
        }
        if (requiredInstanceExtensionCount() <= 0) {
            return "GLFW did not expose required jNative Vulkan instance extensions";
        }
        if (fdxDesktopVulkanProbeInstance() == 0) {
            return "Could not probe a jNative Vulkan instance; see native stderr for Vulkan loader"
                    + " details";
        }
        return null;
    }

    @Override
    public long create(
            long windowHandle,
            int width,
            int height,
            boolean vSync,
            boolean preferMailboxPresentMode,
            int framesInFlight) {
        return requireHandle(
                fdxDesktopVulkanCreate(
                        windowHandle,
                        width,
                        height,
                        bool(vSync),
                        bool(preferMailboxPresentMode),
                        framesInFlight),
                "Could not create jNative Vulkan context");
    }

    @Override
    public void resize(long context, int width, int height) {
        fdxDesktopVulkanResize(context, width, height);
    }

    @Override
    public boolean beginFrame(long context) {
        return fdxDesktopVulkanBeginFrame(context) != 0;
    }

    @Override
    public void endFrame(long context) {
        fdxDesktopVulkanEndFrame(context);
    }

    @Override
    public boolean supportsReadPixelsRgba8(long context) {
        return fdxDesktopVulkanSupportsReadPixelsRgba8(context) != 0;
    }

    @Override
    public void readPixelsRgba8(long context, ByteBuffer target, int byteCount) {
        fdxDesktopVulkanReadPixelsRgba8(context, target, byteCount);
    }

    @Override
    public void clear(long context, float red, float green, float blue, float alpha) {
        fdxDesktopVulkanClear(context, red, green, blue, alpha);
    }

    @Override
    public long createBuffer(long context, int size, int usage) {
        return requireHandle(
                fdxDesktopVulkanCreateBuffer(context, size, usage),
                "Could not create jNative Vulkan buffer");
    }

    @Override
    public void writeBuffer(long buffer, ByteBuffer data, int byteCount) {
        fdxDesktopVulkanWriteBuffer(buffer, data, byteCount);
    }

    @Override
    public long createTexture(
            long context,
            int width,
            int height,
            int format,
            int wrapS,
            int wrapT,
            int filter,
            int magFilter,
            int mipFilter,
            int mipLevels,
            int samples,
            int usage) {
        return requireHandle(
                fdxDesktopVulkanCreateTexture(
                        context, width, height, format, wrapS, wrapT, filter, magFilter, mipFilter,
                        mipLevels, samples, usage),
                "Could not create jNative Vulkan texture");
    }

    @Override
    public void writeTexture(long texture, int level, ByteBuffer data, int byteCount) {
        if (fdxDesktopVulkanWriteTexture(texture, level, data, byteCount) == 0)
            throw new FdxException("Could not upload Vulkan texture; see native stderr");
    }

    @Override
    public long createShaderModule(
            long context,
            int[] vertexWords,
            int[] fragmentWords,
            String vertexEntry,
            String fragmentEntry) {
        if (vertexWords == null || fragmentWords == null) {
            throw new FdxException("jNative Vulkan requires vertex and fragment SPIR-V words");
        }
        return requireHandle(
                fdxDesktopVulkanCreateShaderModule(
                        context,
                        vertexWords,
                        vertexWords.length,
                        fragmentWords,
                        fragmentWords.length,
                        vertexEntry,
                        fragmentEntry),
                "Could not create jNative Vulkan shader module");
    }

    @Override
    public long createRenderPipeline(
            long context,
            long shaderModule,
            int primitiveTopology,
            int[] vertexStrides,
            int[] vertexStepModes,
            int[] attributeBindings,
            int[] attributeLocations,
            int[] attributeFormats,
            int[] attributeOffsets,
            int sampledTextureCount,
            boolean uniformBufferEnabled,
            int[] state) {
        int vertexLayoutCount = vertexStrides != null ? vertexStrides.length : 0;
        int attributeCount = attributeLocations != null ? attributeLocations.length : 0;
        int[] strides = addressOf(vertexStrides, vertexLayoutCount);
        int[] stepModes = addressOf(vertexStepModes, vertexLayoutCount);
        int[] bindings = addressOf(attributeBindings, attributeCount);
        int[] locations = addressOf(attributeLocations, attributeCount);
        int[] formats = addressOf(attributeFormats, attributeCount);
        int[] offsets = addressOf(attributeOffsets, attributeCount);
        return requireHandle(
                fdxDesktopVulkanCreateRenderPipeline(
                        context,
                        shaderModule,
                        primitiveTopology,
                        strides,
                        stepModes,
                        vertexLayoutCount,
                        bindings,
                        locations,
                        formats,
                        offsets,
                        attributeCount,
                        sampledTextureCount,
                        bool(uniformBufferEnabled),
                        state),
                "Could not create jNative Vulkan render pipeline");
    }

    @Override
    public void beginRenderPass(long context, int[] state, long[] textures, float[] clears) {
        if (fdxDesktopVulkanBeginRenderPass(context, state, textures, clears) == 0)
            throw new FdxException("Could not begin Vulkan render pass; see native stderr");
    }

    @Override
    public void setPipeline(long context, long pipeline) {
        fdxDesktopVulkanSetPipeline(context, pipeline);
    }

    @Override
    public void setVertexBuffer(long context, int slot, long buffer) {
        fdxDesktopVulkanSetVertexBuffer(context, slot, buffer);
    }

    @Override
    public void setIndexBuffer(long context, long buffer) {
        fdxDesktopVulkanSetIndexBuffer(context, buffer);
    }

    @Override
    public void setScissor(long context, int x, int y, int width, int height) {
        fdxDesktopVulkanSetScissor(context, x, y, width, height);
    }

    @Override
    public void setViewport(long context, int x, int y, int width, int height) {
        fdxDesktopVulkanSetViewport(context, x, y, width, height);
    }

    @Override
    public void bindTextures(long context, long pipeline, long[] textures, int count) {
        fdxDesktopVulkanBindTextures(context, pipeline, textures, count);
    }

    @Override
    public void bindUniforms(long context, long pipeline, ByteBuffer data, int byteCount) {
        if (data == null || byteCount <= 0 || byteCount > data.remaining()) {
            throw new FdxException("jNative Vulkan uniform upload exceeds the ByteBuffer data");
        }
        if (fdxDesktopVulkanBindUniforms(context, pipeline, data, byteCount) == 0) {
            throw new FdxException("jNative Vulkan could not bind the uniform buffer");
        }
    }

    @Override
    public void draw(
            long context, int vertexCount, int instanceCount, int firstVertex, int firstInstance) {
        fdxDesktopVulkanDraw(context, vertexCount, instanceCount, firstVertex, firstInstance);
    }

    @Override
    public void drawIndexed(
            long context,
            int indexCount,
            int instanceCount,
            int firstIndex,
            int baseVertex,
            int firstInstance) {
        fdxDesktopVulkanDrawIndexed(
                context, indexCount, instanceCount, firstIndex, baseVertex, firstInstance);
    }

    @Override
    public void endRenderPass(long context) {
        fdxDesktopVulkanEndRenderPass(context);
    }

    @Override
    public int surfaceFormat(long context) {
        return fdxDesktopVulkanSurfaceFormat(context);
    }

    @Override
    public void destroyShaderModule(long shaderModule) {
        fdxDesktopVulkanDestroyShaderModule(shaderModule);
    }

    @Override
    public void destroyRenderPipeline(long pipeline, boolean published) {
        fdxDesktopVulkanDestroyRenderPipeline(pipeline, bool(published));
    }

    @Override
    public void destroyBuffer(long buffer) {
        fdxDesktopVulkanDestroyBuffer(buffer);
    }

    @Override
    public void destroyTexture(long texture) {
        fdxDesktopVulkanDestroyTexture(texture);
    }

    @Override
    public void destroy(long context) {
        fdxDesktopVulkanDestroy(context);
    }

    @Override
    public void retain(long context) {
        fdxDesktopVulkanRetain(context);
    }

    private static int[] addressOf(int[] values, int expectedLength) {
        if (expectedLength <= 0) {
            return null;
        }
        if (values == null || values.length < expectedLength) {
            throw new FdxException("jNative Vulkan vertex attribute arrays are inconsistent");
        }
        return values;
    }

    private static long requireHandle(long handle, String message) {
        if (handle == 0L) {
            throw new FdxException(message + "; see native stderr for details");
        }
        return handle;
    }

    private static int bool(boolean value) {
        return value ? 1 : 0;
    }

    @NativeImport("fdx_jn_glfwVulkanSupported")
    private static native boolean glfwVulkanSupported();

    @NativeImport("fdx_jn_glfwGetRequiredInstanceExtensions")
    private static native int glfwGetRequiredInstanceExtensions();

    @NativeImport("fdx_jn_fdx_desktop_vulkan_probe_instance")
    private static native int fdxDesktopVulkanProbeInstance();

    @NativeImport("fdx_jn_fdx_desktop_vulkan_create")
    private static native long fdxDesktopVulkanCreate(
            long windowHandle,
            int width,
            int height,
            int vSync,
            int preferMailboxPresentMode,
            int framesInFlight);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_resize")
    private static native void fdxDesktopVulkanResize(long context, int width, int height);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_begin_frame")
    private static native int fdxDesktopVulkanBeginFrame(long context);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_supports_read_pixels_rgba8")
    private static native int fdxDesktopVulkanSupportsReadPixelsRgba8(long context);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_end_frame")
    private static native void fdxDesktopVulkanEndFrame(long context);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_read_pixels_rgba8")
    private static native void fdxDesktopVulkanReadPixelsRgba8(
            long context, ByteBuffer target, int byteCount);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_clear")
    private static native void fdxDesktopVulkanClear(
            long context, float red, float green, float blue, float alpha);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_create_buffer")
    private static native long fdxDesktopVulkanCreateBuffer(long context, int size, int usage);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_write_buffer")
    private static native void fdxDesktopVulkanWriteBuffer(
            long buffer, ByteBuffer data, int byteCount);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_create_texture")
    private static native long fdxDesktopVulkanCreateTexture(
            long context,
            int width,
            int height,
            int format,
            int wrapS,
            int wrapT,
            int filter,
            int magFilter,
            int mipFilter,
            int mipLevels,
            int samples,
            int usage);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_write_texture")
    private static native int fdxDesktopVulkanWriteTexture(
            long texture, int level, ByteBuffer data, int byteCount);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_create_shader_module")
    private static native long fdxDesktopVulkanCreateShaderModule(
            long context,
            int[] vertexWords,
            int vertexWordCount,
            int[] fragmentWords,
            int fragmentWordCount,
            String vertexEntry,
            String fragmentEntry);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_create_render_pipeline")
    private static native long fdxDesktopVulkanCreateRenderPipeline(
            long context,
            long shaderModule,
            int primitiveTopology,
            int[] vertexStrides,
            int[] vertexStepModes,
            int vertexLayoutCount,
            int[] attributeBindings,
            int[] attributeLocations,
            int[] attributeFormats,
            int[] attributeOffsets,
            int attributeCount,
            int sampledTextureCount,
            int uniformBufferEnabled,
            int[] state);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_begin_render_pass")
    private static native int fdxDesktopVulkanBeginRenderPass(
            long context, int[] state, long[] textures, float[] clears);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_set_pipeline")
    private static native void fdxDesktopVulkanSetPipeline(long context, long pipeline);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_set_vertex_buffer")
    private static native void fdxDesktopVulkanSetVertexBuffer(long context, int slot, long buffer);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_set_index_buffer")
    private static native void fdxDesktopVulkanSetIndexBuffer(long context, long buffer);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_set_scissor")
    private static native void fdxDesktopVulkanSetScissor(
            long context, int x, int y, int width, int height);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_set_viewport")
    private static native void fdxDesktopVulkanSetViewport(
            long context, int x, int y, int width, int height);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_bind_textures")
    private static native void fdxDesktopVulkanBindTextures(
            long context, long pipeline, long[] textures, int count);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_bind_uniforms")
    private static native int fdxDesktopVulkanBindUniforms(
            long context, long pipeline, ByteBuffer data, int byteCount);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_draw")
    private static native void fdxDesktopVulkanDraw(
            long context, int vertexCount, int instanceCount, int firstVertex, int firstInstance);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_draw_indexed")
    private static native void fdxDesktopVulkanDrawIndexed(
            long context,
            int indexCount,
            int instanceCount,
            int firstIndex,
            int baseVertex,
            int firstInstance);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_end_render_pass")
    private static native void fdxDesktopVulkanEndRenderPass(long context);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_surface_format")
    private static native int fdxDesktopVulkanSurfaceFormat(long context);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_destroy_shader_module")
    private static native void fdxDesktopVulkanDestroyShaderModule(long shaderModule);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_destroy_render_pipeline")
    private static native void fdxDesktopVulkanDestroyRenderPipeline(long pipeline, int published);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_destroy_buffer")
    private static native void fdxDesktopVulkanDestroyBuffer(long buffer);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_destroy_texture")
    private static native void fdxDesktopVulkanDestroyTexture(long texture);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_destroy")
    private static native void fdxDesktopVulkanDestroy(long context);

    @NativeImport("fdx_jn_fdx_desktop_vulkan_retain")
    private static native void fdxDesktopVulkanRetain(long context);

}
