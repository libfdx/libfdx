package io.github.libfdx.backend.desktop.vulkan;

import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanContext;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanMultipleTargets;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanRenderPipelineHandle;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanResources;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanTextureAllocation;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanTextureHandle;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanTextureViewHandle;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.internal.DrawValidation;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pipeline.RenderPassCompatibility;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.graphics.texture.Sampler;
import io.github.libfdx.graphics.texture.Texture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.LongBuffer;
import java.util.Arrays;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkViewport;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.VK_INDEX_TYPE_UINT16;
import static org.lwjgl.vulkan.VK10.VK_NULL_HANDLE;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_BIND_POINT_GRAPHICS;
import static org.lwjgl.vulkan.VK10.vkCmdBindDescriptorSets;
import static org.lwjgl.vulkan.VK10.vkCmdBindIndexBuffer;
import static org.lwjgl.vulkan.VK10.vkCmdBindPipeline;
import static org.lwjgl.vulkan.VK10.vkCmdBindVertexBuffers;
import static org.lwjgl.vulkan.VK10.vkCmdDraw;
import static org.lwjgl.vulkan.VK10.vkCmdDrawIndexed;
import static org.lwjgl.vulkan.VK10.vkCmdEndRenderPass;
import static org.lwjgl.vulkan.VK10.vkCmdSetScissor;
import static org.lwjgl.vulkan.VK10.vkCmdSetViewport;

/** A pooled pass for one command encoder. Bound resources stay recorded until the frame releases them. */
final class VulkanRenderPass implements RenderPass {
    private VulkanMultipleTargets multipleTargets;
    private final VulkanContext context;
    private VulkanTextureViewHandle colorAttachment;
    private VulkanTextureAllocation renderTargetAllocation;
    private int renderTargetHeight;
    private final ByteBuffer uniformBytes = ByteBuffer.allocateDirect(DesktopVulkanProvider.MAX_UNIFORM_BYTE_COUNT)
            .order(ByteOrder.nativeOrder());
    private ShaderParameterBlock compatibilityUniformBlock;
    private VulkanRenderPipelineHandle pipeline;
    private RenderPassCompatibility compatibility;
    private final VulkanBuffers.Handle[] vertexBuffers = new VulkanBuffers.Handle[DesktopVulkanProvider.CAPABILITIES.limits().maxVertexBuffers()];
    private VulkanBuffers.Handle indexBuffer;
    private VulkanTextureHandle[] textures = new VulkanTextureHandle[0];
    // A texture handle can acquire new native storage during an upload. Compare the
    // allocation bound in this pass, even if the application reuses the same handle.
    private VulkanTextureAllocation[] boundTextures = new VulkanTextureAllocation[0];
    private long uniformDescriptorSet;
    private boolean uniformDataDirty;
    private boolean hasUniformData;
    private boolean ended = true;

    VulkanRenderPass(VulkanContext context) {
        this.context = context;
    }

    void begin(VulkanTextureViewHandle colorAttachment, VulkanTextureAllocation renderTargetAllocation,
            int renderTargetHeight, RenderPassCompatibility compatibility, VulkanMultipleTargets multipleTargets) {
        if (!ended) {
            throw new FdxException("Cannot reuse an active Vulkan render pass");
        }
        this.colorAttachment = colorAttachment;
        this.multipleTargets = multipleTargets;
        this.renderTargetAllocation = renderTargetAllocation;
        this.renderTargetHeight = renderTargetHeight;
        this.compatibility = compatibility;
        pipeline = null;
        Arrays.fill(vertexBuffers, null);
        indexBuffer = null;
        Arrays.fill(textures, null);
        Arrays.fill(boundTextures, null);
        uniformDescriptorSet = VK_NULL_HANDLE;
        uniformDataDirty = false;
        hasUniformData = false;
        compatibilityUniformBlock = null;
        ended = false;
    }

    boolean isEnded() {
        return ended;
    }

    @Override
    public RenderPassCompatibility compatibility() {
        ensureOpen();
        return compatibility;
    }

    @Override
    public void setPipeline(RenderPipeline pipeline) {
        ensureOpen();
        this.pipeline = VulkanResources.requirePipeline(pipeline, context.resourceDomain(), "Render pipeline");
        if (!compatibility.isCompatible(this.pipeline.targetLayout())) {
            this.pipeline = null;
            throw new FdxException(
                    "Desktop Vulkan render pipeline target layout is incompatible with the active pass");
        }
        context.markRecordedResource(this.pipeline.allocation());
        prepareTextureSlots(this.pipeline.sampledTextureCount());
        uniformDescriptorSet = VK_NULL_HANDLE;
        uniformDataDirty = true;
        hasUniformData = false;
        compatibilityUniformBlock = null;
        vkCmdBindPipeline(context.commandBuffer(), VK_PIPELINE_BIND_POINT_GRAPHICS, this.pipeline.pipeline());
    }

    @Override
    public void setVertexBuffer(Buffer buffer) {
        setVertexBuffer(0, buffer);
    }

    @Override
    public void setVertexBuffer(int slot, Buffer buffer) {
        ensureOpen();
        if (buffer == null) {
            throw new FdxException("Vertex buffer cannot be null");
        }
        DrawValidation.requireSlot(slot, vertexBuffers.length);
        var vertexBuffer = VulkanResources.requireBuffer(buffer, context.resourceDomain(), "Vertex buffer");
        if (vertexBuffer.usage() != BufferUsage.VERTEX) {
            throw new FdxException("RenderPass.setVertexBuffer requires a vertex buffer");
        }
        try (MemoryStack stack = stackPush()) {
            LongBuffer buffers = stack.longs(vertexBuffer.buffer());
            LongBuffer offsets = stack.longs(0L);
            vkCmdBindVertexBuffers(context.commandBuffer(), slot, buffers, offsets);
        }
        context.markRecordedResource(vertexBuffer.resource());
        vertexBuffers[slot] = vertexBuffer;
    }

    @Override
    public void setIndexBuffer(Buffer buffer) {
        ensureOpen();
        if (buffer == null) {
            throw new FdxException("Index buffer cannot be null");
        }
        var nextIndex = VulkanResources.requireBuffer(buffer, context.resourceDomain(), "Index buffer");
        if (nextIndex.usage() != BufferUsage.INDEX) {
            throw new FdxException("RenderPass.setIndexBuffer requires an index buffer");
        }
        vkCmdBindIndexBuffer(context.commandBuffer(), nextIndex.buffer(), 0L, VK_INDEX_TYPE_UINT16);
        context.markRecordedResource(nextIndex.resource());
        indexBuffer = nextIndex;
    }

    @Override
    public void setTexture(int slot, Texture texture) {
        ensureOpen();
        if (pipeline == null) {
            throw new FdxException("Render pipeline must be set before binding a texture");
        }
        if (texture == null) {
            throw new FdxException("Texture cannot be null");
        }
        if (slot < 0 || slot >= pipeline.sampledTextureCount()) {
            throw new FdxException("Texture slot is not declared by the active Vulkan pipeline: " + slot);
        }
        VulkanTextureHandle vulkanTexture = VulkanResources.requireTexture(texture, context.resourceDomain(),
                "Texture");
        if (colorAttachment != null && colorAttachment.texture() == texture) {
            throw new FdxException("Cannot sample the active render target");
        }
        if (multipleTargets != null) multipleTargets.rejectSampling(vulkanTexture);
        textures[slot] = vulkanTexture;
    }

    @Override
    public void setTextureBinding(int group, int binding, Texture texture) {
        requirePipeline();
        int slot = pipeline.resourceBindings().textureSlot(group, binding);
        if (slot < 0) {
            throw new FdxException("Texture binding is not declared by the active Vulkan pipeline: "
                    + group + ':' + binding);
        }
        setTexture(slot, texture);
    }

    @Override
    public void setTextureSamplerBinding(int group, int binding, Texture texture) {
        requirePipeline();
        int slot = pipeline.resourceBindings().samplerSlot(group, binding);
        if (slot < 0) {
            throw new FdxException("Sampler binding is not declared by the active Vulkan pipeline: "
                    + group + ':' + binding);
        }
        setTexture(slot, texture);
    }

    @Override
    public void setSamplerBinding(int group, int binding, Sampler sampler) {
        throw new FdxException("Separate sampler objects are not supported by this Vulkan render path");
    }

    @Override
    public void setParameterBlock(int group, int binding, ShaderParameterBlock block) {
        requirePipeline();
        pipeline.resourceBindings().requireParameterBlock(group, binding, block);
        block.copyTo(uniformBytes, 0);
        markUniformDirty();
        uniformDescriptorSet = VK_NULL_HANDLE;
    }

    @Override
    public void setScissor(int x, int y, int width, int height) {
        ensureOpen();
        if (width <= 0 || height <= 0) {
            throw new FdxException("Scissor size must be greater than zero");
        }
        try (MemoryStack stack = stackPush()) {
            VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
            scissor.offset().set(x, renderTargetHeight - y - height);
            scissor.extent().set(width, height);
            vkCmdSetScissor(context.commandBuffer(), 0, scissor);
        }
    }

    @Override
    public void setViewport(int x, int y, int width, int height) {
        ensureOpen();
        if (width <= 0 || height <= 0) {
            throw new FdxException("Viewport size must be greater than zero");
        }
        try (MemoryStack stack = stackPush()) {
            VkViewport.Buffer viewport = VkViewport.calloc(1, stack)
                    .x(x)
                    // The public origin is bottom-left; negative height starts at the native bottom edge.
                    .y(renderTargetHeight - y)
                    .width(width)
                    .height(-height)
                    .minDepth(0.0f)
                    .maxDepth(1.0f);
            vkCmdSetViewport(context.commandBuffer(), 0, viewport);
        }
    }

    @Override
    public void setUniform1i(String name, int value) {
        throw namedUniformUnsupported(name);
    }

    @Override
    public void setUniform1i(ShaderParameterHandle parameter, int value) {
        ShaderParameterBlock block = compatibilityUniformBlock();
        switch (parameter.valueType().scalarType()) {
            case F32 -> block.setFloat(parameter, value);
            case I32 -> block.setInt(parameter, value);
            case U32 -> block.setUnsignedInt(parameter, value);
            case BOOL -> block.setBoolean(parameter, value != 0);
            default -> throw new FdxException("Uniform handle is not integer-compatible: "
                    + parameter.path());
        }
        snapshotCompatibilityBlock();
    }

    @Override
    public void setUniform1f(String name, float value) {
        throw namedUniformUnsupported(name);
    }

    @Override
    public void setUniform1f(ShaderParameterHandle parameter, float value) {
        compatibilityUniformBlock().setFloat(parameter, value);
        snapshotCompatibilityBlock();
    }

    @Override
    public void setUniform3f(String name, float x, float y, float z) {
        throw namedUniformUnsupported(name);
    }

    @Override
    public void setUniform3f(ShaderParameterHandle parameter, float x, float y, float z) {
        ShaderParameterBlock block = compatibilityUniformBlock();
        block.setFloat(parameter.component(0), x);
        block.setFloat(parameter.component(1), y);
        block.setFloat(parameter.component(2), z);
        snapshotCompatibilityBlock();
    }

    @Override
    public void setUniform4f(String name, float x, float y, float z, float w) {
        throw namedUniformUnsupported(name);
    }

    @Override
    public void setUniform4f(ShaderParameterHandle parameter, float x, float y, float z, float w) {
        compatibilityUniformBlock().setFloat4(parameter, x, y, z, w);
        snapshotCompatibilityBlock();
    }

    @Override
    public void setUniformMatrix4(String name, float[] values) {
        throw namedUniformUnsupported(name);
    }

    @Override
    public void setUniformMatrix4(ShaderParameterHandle parameter, float[] values) {
        compatibilityUniformBlock().setFloatMatrix(parameter, values, 0);
        snapshotCompatibilityBlock();
    }

    @Override
    public void draw(int vertexCount, int instanceCount, int firstVertex, int firstInstance) {
        ensureOpen();
        if (!DrawValidation.hasWork(vertexCount, instanceCount, firstVertex, firstInstance)) return;
        validateBoundResources(false);
        pipeline.draws.draw(vertexBuffers, vertexCount, instanceCount, firstVertex, firstInstance);
        bindTextures();
        bindUniforms();
        vkCmdDraw(context.commandBuffer(), vertexCount, instanceCount, firstVertex, firstInstance);
    }

    @Override
    public void drawIndexed(int indexCount, int instanceCount, int firstIndex, int baseVertex, int firstInstance) {
        ensureOpen();
        if (!DrawValidation.hasWork(indexCount, instanceCount, firstIndex, firstInstance)) return;
        validateBoundResources(true);
        pipeline.draws.drawIndexed(vertexBuffers, indexBuffer, indexCount, instanceCount, firstIndex, baseVertex, firstInstance);
        bindTextures();
        bindUniforms();
        vkCmdDrawIndexed(context.commandBuffer(), indexCount, instanceCount, firstIndex, baseVertex, firstInstance);
    }

    @Override
    public void end() {
        if (ended) {
            return;
        }
        ended = true;
        if (!context.resourceDomain().isLost()) {
            vkCmdEndRenderPass(context.commandBuffer());
            if (multipleTargets != null) multipleTargets.end();
        }
        multipleTargets = null;
        if (colorAttachment != null && !context.resourceDomain().isLost()) {
            colorAttachment.markRenderPassEnded(renderTargetAllocation);
        }
        pipeline = null;
        Arrays.fill(vertexBuffers, null);
        indexBuffer = null;
        Arrays.fill(textures, null);
        Arrays.fill(boundTextures, null);
        colorAttachment = null;
        renderTargetAllocation = null;
        compatibility = null;
    }

    private void ensureOpen() {
        context.requireDeviceUsable("use a render pass");
        if (ended) {
            throw new FdxException("Render pass has already ended");
        }
        if (!context.frameStarted()) {
            throw new FdxException("Cannot use a Vulkan render pass outside its active frame");
        }
        if (colorAttachment != null && colorAttachment.texture().isDisposed()) {
            throw new FdxException("Render target texture has been disposed");
        }
        if (multipleTargets != null) multipleTargets.validateAttachments();
    }

    private void validateBoundResources(boolean indexed) {
        if (pipeline == null) {
            throw new FdxException("Render pipeline must be set before drawing");
        }
        VulkanResources.requirePipeline(pipeline, context.resourceDomain(), "Render pipeline");
        if (indexed) {
            if (indexBuffer == null) {
                throw new FdxException("Index buffer must be set before drawIndexed");
            }
            VulkanResources.requireBuffer(indexBuffer, context.resourceDomain(), "Index buffer");
        }
    }

    private void bindTextures() {
        int sampledTextureCount = pipeline.sampledTextureCount();
        if (sampledTextureCount == 0) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < sampledTextureCount; i++) {
            VulkanTextureHandle texture = textures[i];
            if (texture == null) {
                throw new FdxException("Texture slot " + i + " must be set before drawing with Vulkan pipeline");
            }
            // setTexture checked ownership. Disposal can still occur between two draws.
            if (texture.isDisposed()) throw new FdxException("Texture slot " + i + " has been disposed");
            changed |= boundTextures[i] != texture.allocation();
        }
        if (!changed) return;
        for (int i = 0; i < sampledTextureCount; i++) context.markRecordedResource(textures[i].allocation());
        long descriptorSet = context.textureDescriptorSet(textures, sampledTextureCount);
        try (MemoryStack stack = stackPush()) {
            vkCmdBindDescriptorSets(context.commandBuffer(), VK_PIPELINE_BIND_POINT_GRAPHICS,
                    pipeline.pipelineLayout(), pipeline.resourceBindings().textureSetIndex(),
                    stack.longs(descriptorSet), null);
        }
        for (int i = 0; i < sampledTextureCount; i++) boundTextures[i] = textures[i].allocation();
    }

    private void prepareTextureSlots(int sampledTextureCount) {
        if (textures.length < sampledTextureCount) {
            textures = new VulkanTextureHandle[sampledTextureCount];
            boundTextures = new VulkanTextureAllocation[sampledTextureCount];
        }
        Arrays.fill(textures, null);
        Arrays.fill(boundTextures, null);
    }

    private void bindUniforms() {
        if (!pipeline.uniformBufferEnabled()) {
            return;
        }
        if (!hasUniformData) {
            throw new FdxException("Vulkan uniform parameter block must be bound before drawing");
        }
        if (uniformDescriptorSet != VK_NULL_HANDLE && !uniformDataDirty) return;
        uniformDescriptorSet = context.uniformDescriptorSet(uniformBytes,
                pipeline.resourceBindings().uniformByteCount());
        try (MemoryStack stack = stackPush()) {
            vkCmdBindDescriptorSets(context.commandBuffer(), VK_PIPELINE_BIND_POINT_GRAPHICS,
                    pipeline.pipelineLayout(), pipeline.uniformDescriptorSetIndex(),
                    stack.longs(uniformDescriptorSet), null);
        }
        uniformDataDirty = false;
    }

    private void markUniformDirty() {
        hasUniformData = true;
        uniformDataDirty = true;
    }

    private void requirePipeline() {
        ensureOpen();
        if (pipeline == null) {
            throw new FdxException("Render pipeline must be set before binding resources");
        }
        VulkanResources.requirePipeline(pipeline, context.resourceDomain(), "Render pipeline");
    }

    private ShaderParameterBlock compatibilityUniformBlock() {
        requirePipeline();
        if (!pipeline.resourceBindings().hasUniformBuffer()) {
            throw new FdxException("Active Vulkan pipeline has no reflected uniform buffer");
        }
        if (compatibilityUniformBlock == null) {
            compatibilityUniformBlock = ShaderParameterBlock.allocate(
                    pipeline.resourceBindings().uniformBuffer().bufferLayout());
        }
        return compatibilityUniformBlock;
    }

    private void snapshotCompatibilityBlock() {
        setParameterBlock(pipeline.resourceBindings().uniformGroup(),
                pipeline.resourceBindings().uniformBinding(), compatibilityUniformBlock);
    }

    private FdxException namedUniformUnsupported(String name) {
        ensureOpen();
        return new FdxException("Vulkan named uniform '" + name
                + "' is not portable; bind a reflected ShaderParameterBlock");
    }

    @Override
    public ProviderId providerId() {
        return DesktopVulkanProvider.ID;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T) this;
    }

}
