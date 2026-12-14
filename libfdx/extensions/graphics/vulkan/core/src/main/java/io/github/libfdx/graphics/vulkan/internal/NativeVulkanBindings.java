package io.github.libfdx.graphics.vulkan.internal;

import java.nio.ByteBuffer;

/** Native operations used by the desktop Vulkan attachment. Handles belong to one context. */
public interface NativeVulkanBindings {
    String backendName();

    Workers createWorkers(int workers, int capacity);

    /**
     * Each accepted task releases a retained context on completion. Disposal stops admission
     * and must allow those tasks to finish even while the owner waits in native code.
     */
    interface Workers {
        /** Returns false on saturation. Rejected tasks never run and stay owned by the caller. */
        boolean submit(Runnable task);

        void dispose();

    }

    void waitPreparations(long context);

    long createCompute(long context, int[] words, String entry, int[] bindings);

    void dispatchCompute(
            long context, long pipeline, long[] resources, int count, int x, int y, int z);

    void copyBuffer(
            long context,
            long source,
            int sourceOffset,
            long destination,
            int destinationOffset,
            int size);

    void readBuffer(long source, int offset, ByteBuffer output, int size);

    String supportFailureReason();

    long create(
            long windowHandle,
            int width,
            int height,
            boolean vSync,
            boolean preferMailboxPresentMode,
            int framesInFlight);

    void resize(long context, int width, int height);

    boolean beginFrame(long context);

    void endFrame(long context);

    boolean supportsReadPixelsRgba8(long context);

    void readPixelsRgba8(long context, ByteBuffer target, int byteCount);

    void clear(long context, float red, float green, float blue, float alpha);

    long createBuffer(long context, int size, int usage);

    void writeBuffer(long buffer, ByteBuffer data, int byteCount);

    long createTexture(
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

    void writeTexture(long texture, int level, ByteBuffer data, int byteCount);

    long createShaderModule(
            long context,
            int[] vertexWords,
            int[] fragmentWords,
            String vertexEntry,
            String fragmentEntry);

    long createRenderPipeline(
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
            int[] state);

    void beginRenderPass(long context, int[] state, long[] textures, float[] clears);

    void setPipeline(long context, long pipeline);

    void setVertexBuffer(long context, int slot, long buffer);

    void setIndexBuffer(long context, long buffer);

    void setScissor(long context, int x, int y, int width, int height);

    void setViewport(long context, int x, int y, int width, int height);

    void bindTextures(long context, long pipeline, long[] textures, int count);

    void bindUniforms(long context, long pipeline, ByteBuffer data, int byteCount);

    void draw(
            long context, int vertexCount, int instanceCount, int firstVertex, int firstInstance);

    void drawIndexed(
            long context,
            int indexCount,
            int instanceCount,
            int firstIndex,
            int baseVertex,
            int firstInstance);

    void endRenderPass(long context);

    int surfaceFormat(long context);

    void destroyShaderModule(long shaderModule);

    void destroyRenderPipeline(long pipeline, boolean published);

    void destroyBuffer(long buffer);

    void destroyTexture(long texture);

    void destroy(long context);

    void retain(long context);

}
