package io.github.libfdx.graphics.vulkan.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferUsage;
import io.github.libfdx.graphics.CommandEncoder;
import io.github.libfdx.graphics.ComputePass;
import io.github.libfdx.graphics.ComputePassDescriptor;
import io.github.libfdx.graphics.LoadOp;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.RenderPassColorAttachment;
import io.github.libfdx.graphics.RenderPassCompatibility;
import io.github.libfdx.graphics.RenderPassDepthStencilAttachment;
import io.github.libfdx.graphics.RenderPassDescriptor;
import io.github.libfdx.graphics.RenderPipeline;
import io.github.libfdx.graphics.RenderTargetLayout;
import io.github.libfdx.graphics.Sampler;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterHandle;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.graphics.vulkan.VulkanProvider;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanDevice.ComputePassHandle;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.BufferHandle;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.PipelineHandle;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.TextureHandle;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.TextureViewHandle;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

/** Records Vulkan commands and enforces frame and pass ordering. */
final class NativeVulkanEncoder implements CommandEncoder {
    private final NativeVulkanAttachment attachment;
    private Pass[] renderPasses = new Pass[4];
    private int renderPassCount;
    private final ArrayList<ComputePassHandle> computePasses = new ArrayList<>();
    private int computePassCount;
    private final int[] passState = new int[51];
    private final long[] passTextures = new long[17];
    private final float[] passClears = new float[33];

    NativeVulkanEncoder(NativeVulkanAttachment attachment) {
        this.attachment = attachment;
    }

    @Override
    public ComputePass beginComputePass(ComputePassDescriptor descriptor) {
        attachment.ensureFrameStarted("begin a compute pass");
        if (descriptor == null) throw new FdxException("Compute descriptor cannot be null");
        ensurePreviousPassEnded();
        if (computePassCount == computePasses.size())
            computePasses.add(new ComputePassHandle(attachment));
        ComputePassHandle pass = computePasses.get(computePassCount++);
        pass.begin();
        return pass;
    }

    @Override
    public void copyBufferToBuffer(
            Buffer source,
            int sourceOffset,
            Buffer destination,
            int destinationOffset,
            int size) {
        attachment.ensureFrameStarted("copy buffers");
        ensurePreviousPassEnded();
        BufferHandle from = NativeVulkanResources.requireBuffer(source, attachment, "Copy source");
        BufferHandle to = NativeVulkanResources.requireBuffer(destination, attachment, "Copy destination");
        if (size < 0
                || sourceOffset < 0
                || destinationOffset < 0
                || sourceOffset > from.size() - size
                || destinationOffset > to.size() - size
                || (from == to
                        && sourceOffset < destinationOffset + size
                        && destinationOffset < sourceOffset + size)) {
            throw new FdxException("Invalid Vulkan buffer copy range");
        }
        if (size > 0)
            attachment.api.copyBuffer(
                    attachment.context,
                    from.handle(),
                    sourceOffset,
                    to.handle(),
                    destinationOffset,
                    size);
    }

    @Override
    public RenderPass beginRenderPass(RenderPassDescriptor descriptor) {
        if (descriptor == null) {
            throw new FdxException("RenderPassDescriptor cannot be null");
        }
        attachment.ensureFrameStarted("begin a render pass");
        ensurePreviousPassEnded();
        RenderPassCompatibility compatibility =
                descriptor.validate(attachment.device.capabilities());
        RenderTargetLayout targets = compatibility.targetLayout();
        passState[0] = targets.colorAttachmentCount();
        passState[1] = NativeVulkanFormats.toNativeTextureFormat(targets.depthStencilFormat());
        passState[2] = targets.sampleCount();
        passState[3] = compatibility.width();
        passState[4] = compatibility.height();
        RenderPassColorAttachment[] colors = descriptor.colorAttachments();
        for (int i = 0; i < colors.length; i++) {
            TextureViewHandle view =
                    NativeVulkanResources.requireTextureView(
                            colors[i].view(), attachment, "Color attachment");
            TextureViewHandle resolve =
                    colors[i].resolveView() == null
                            ? null
                            : NativeVulkanResources.requireTextureView(
                                    colors[i].resolveView(), attachment, "Resolve attachment");
            passTextures[i] = view.handle();
            passTextures[8 + i] = resolve == null ? 0 : resolve.handle();
            int offset = 11 + i * 5;
            passState[offset] = NativeVulkanFormats.toNativeTextureFormat(view.format());
            passState[offset + 1] = view.mipLevel();
            passState[offset + 2] = resolve == null ? 0 : resolve.mipLevel();
            passState[offset + 3] = colors[i].loadOp().isClear() ? 1 : 0;
            passState[offset + 4] = colors[i].storeOp().isStore() ? 0 : 1;
            LoadOp clear = colors[i].loadOp();
            passClears[i * 4] = clear.red();
            passClears[i * 4 + 1] = clear.green();
            passClears[i * 4 + 2] = clear.blue();
            passClears[i * 4 + 3] = clear.alpha();
        }
        RenderPassDepthStencilAttachment depth = descriptor.depthStencilAttachment();
        passTextures[16] = 0;
        passState[5] = 0;
        passState[6] = descriptor.depthClearEnabled() ? 1 : 0;
        passState[7] = 0;
        passState[8] = 2;
        passState[9] = 1;
        passState[10] = 0;
        passClears[32] = descriptor.depthClearValue();
        if (depth != null) {
            TextureViewHandle view =
                    NativeVulkanResources.requireTextureView(depth.view(), attachment, "Depth attachment");
            passTextures[16] = view.handle();
            passState[5] = view.mipLevel();
            passState[6] = depth.depthLoadOp().isClear() ? 1 : 0;
            passState[7] = depth.depthStoreOp().isStore() ? 0 : 1;
            passState[8] = depth.stencilLoadOp().isClear() ? 1 : 0;
            passState[9] = depth.stencilStoreOp().isStore() ? 0 : 1;
            passState[10] = (int) depth.stencilLoadOp().red();
            passClears[32] = depth.depthLoadOp().red();
        } else if (targets.hasDepthStencil()) {
            TextureViewHandle color = (TextureViewHandle) colors[0].view();
            passTextures[16] = color.implicitDepth();
        }
        attachment.api.beginRenderPass(
                attachment.context, passState, passTextures, passClears);
        Pass renderPass = nextRenderPass();
        renderPass.begin(compatibility);
        renderPassCount++;
        return renderPass;
    }

    void beginFrame() {
        ensurePassesEnded();
        renderPassCount = 0;
        computePassCount = 0;
    }

    void ensurePassesEnded() {
        for (int i = 0; i < computePassCount; i++) {
            if (!computePasses.get(i).isEnded())
                throw new FdxException("Vulkan compute pass must be ended");
        }
        for (int i = 0; i < renderPassCount; i++) {
            if (!renderPasses[i].isEnded()) {
                throw new FdxException(
                        attachment.label + " render pass must be ended before ending the frame");
            }
        }
    }

    private void ensurePreviousPassEnded() {
        if (computePassCount > 0 && !computePasses.get(computePassCount - 1).isEnded()) {
            throw new FdxException("Previous Vulkan compute pass must be ended");
        }
        if (renderPassCount > 0 && !renderPasses[renderPassCount - 1].isEnded()) {
            throw new FdxException(
                    "Previous " + attachment.label
                            + " render pass must be ended before beginning another pass");
        }
    }

    private Pass nextRenderPass() {
        if (renderPassCount == renderPasses.length) {
            Pass[] grown = new Pass[renderPasses.length * 2];
            System.arraycopy(renderPasses, 0, grown, 0, renderPasses.length);
            renderPasses = grown;
        }
        Pass renderPass = renderPasses[renderPassCount];
        if (renderPass == null) {
            renderPass = new Pass(attachment);
            renderPasses[renderPassCount] = renderPass;
        }
        return renderPass;
    }

    @Override
    public ProviderId providerId() {
        return VulkanProvider.ID;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T) this;
    }

    private static final class Pass implements RenderPass {
        private final NativeVulkanAttachment attachment;
        private final ByteBuffer uniformBytes =
                ByteBuffer.allocateDirect(NativeVulkanAttachment.MAX_UNIFORM_BYTE_COUNT)
                        .order(ByteOrder.nativeOrder());
        private ShaderParameterBlock compatibilityUniformBlock;
        private PipelineHandle pipeline;
        private RenderPassCompatibility compatibility;
        private BufferHandle indexBuffer;
        private BufferHandle[] vertexBuffers = new BufferHandle[0];
        private TextureHandle[] textures = new TextureHandle[0];
        private long[] textureHandles = new long[0];
        private boolean uniformDataDirty;
        private boolean hasUniformData;
        private boolean ended = true;

        Pass(NativeVulkanAttachment attachment) {
            this.attachment = attachment;
        }

        void begin(RenderPassCompatibility compatibility) {
            if (!ended) {
                throw new FdxException("Cannot reuse an active " + attachment.label + " render pass");
            }
            pipeline = null;
            this.compatibility = compatibility;
            indexBuffer = null;
            for (int i = 0; i < vertexBuffers.length; i++) {
                vertexBuffers[i] = null;
            }
            for (int i = 0; i < textures.length; i++) {
                textures[i] = null;
                textureHandles[i] = 0L;
            }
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
            this.pipeline = NativeVulkanResources.requirePipeline(pipeline, attachment, "Render pipeline");
            if (!compatibility.isCompatible(this.pipeline.targetLayout())) {
                this.pipeline = null;
                throw new FdxException(
                        attachment.label + " render pipeline target layout is incompatible with the"
                                + " active pass");
            }
            prepareTextureSlots(this.pipeline.sampledTextureCount());
            uniformDataDirty = true;
            hasUniformData = false;
            compatibilityUniformBlock = null;
            attachment.api.setPipeline(attachment.context, this.pipeline.handle());
        }

        @Override
        public void setVertexBuffer(Buffer buffer) {
            setVertexBuffer(0, buffer);
        }

        @Override
        public void setVertexBuffer(int slot, Buffer buffer) {
            ensureOpen();
            if (slot < 0) {
                throw new FdxException("Vertex buffer slot cannot be negative");
            }
            BufferHandle vulkanBuffer =
                    NativeVulkanResources.requireBuffer(buffer, attachment, "Vertex buffer");
            if (vulkanBuffer.usage() != BufferUsage.VERTEX) {
                throw new FdxException("RenderPass.setVertexBuffer requires a vertex buffer");
            }
            rememberVertexBuffer(slot, vulkanBuffer);
            attachment.api.setVertexBuffer(attachment.context, slot, vulkanBuffer.handle());
        }

        @Override
        public void setIndexBuffer(Buffer buffer) {
            ensureOpen();
            indexBuffer = NativeVulkanResources.requireBuffer(buffer, attachment, "Index buffer");
            if (indexBuffer.usage() != BufferUsage.INDEX) {
                throw new FdxException("RenderPass.setIndexBuffer requires an index buffer");
            }
            attachment.api.setIndexBuffer(attachment.context, indexBuffer.handle());
        }

        @Override
        public void setScissor(int x, int y, int width, int height) {
            ensureOpen();
            if (width <= 0 || height <= 0) {
                throw new FdxException("Scissor size must be greater than zero");
            }
            attachment.api.setScissor(
                    attachment.context, x, compatibility.height() - y - height, width, height);
        }

        @Override
        public void setViewport(int x, int y, int width, int height) {
            ensureOpen();
            if (width <= 0 || height <= 0) {
                throw new FdxException("Viewport size must be greater than zero");
            }
            attachment.api.setViewport(
                    attachment.context, x, compatibility.height() - y - height, width, height);
        }

        @Override
        public void setTexture(int slot, Texture texture) {
            ensureOpen();
            if (pipeline == null) {
                throw new FdxException("Render pipeline must be set before binding a texture");
            }
            if (slot < 0 || slot >= pipeline.sampledTextureCount()) {
                throw new FdxException(
                        "Texture slot is not declared by the active " + attachment.label + " pipeline: "
                                + slot);
            }
            textures[slot] = NativeVulkanResources.requireTexture(texture, attachment, "Texture");
        }

        @Override
        public void setTextureBinding(int group, int binding, Texture texture) {
            requirePipeline();
            int slot = pipeline.resourceBindings().textureSlot(group, binding);
            if (slot < 0) {
                throw new FdxException(
                        "Texture binding is not declared by the active " + attachment.label + " pipeline: "
                                + group
                                + ':'
                                + binding);
            }
            setTexture(slot, texture);
        }

        @Override
        public void setTextureSamplerBinding(int group, int binding, Texture texture) {
            requirePipeline();
            int slot = pipeline.resourceBindings().samplerSlot(group, binding);
            if (slot < 0) {
                throw new FdxException(
                        "Sampler binding is not declared by the active " + attachment.label + " pipeline: "
                                + group
                                + ':'
                                + binding);
            }
            setTexture(slot, texture);
        }

        @Override
        public void setSamplerBinding(int group, int binding, Sampler sampler) {
            throw new FdxException("Separate sampler objects are not supported by " + attachment.label);
        }

        @Override
        public void setParameterBlock(int group, int binding, ShaderParameterBlock block) {
            requirePipeline();
            pipeline.resourceBindings().requireParameterBlock(group, binding, block);
            block.copyTo(uniformBytes, 0);
            markUniformDirty();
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
                default ->
                        throw new FdxException(
                                "Uniform handle is not integer-compatible: " + parameter.path());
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
        public void setUniform4f(
                ShaderParameterHandle parameter, float x, float y, float z, float w) {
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
            if (pipeline == null) {
                throw new FdxException("Render pipeline must be set before draw");
            }
            validateBoundResources(false);
            bindTextures();
            bindUniforms();
            attachment.api.draw(
                    attachment.context, vertexCount, instanceCount, firstVertex, firstInstance);
        }

        @Override
        public void drawIndexed(
                int indexCount,
                int instanceCount,
                int firstIndex,
                int baseVertex,
                int firstInstance) {
            ensureOpen();
            if (pipeline == null) {
                throw new FdxException("Render pipeline must be set before drawIndexed");
            }
            if (indexBuffer == null) {
                throw new FdxException("Index buffer must be set before drawIndexed");
            }
            validateBoundResources(true);
            bindTextures();
            bindUniforms();
            attachment.api.drawIndexed(
                    attachment.context,
                    indexCount,
                    instanceCount,
                    firstIndex,
                    baseVertex,
                    firstInstance);
        }

        @Override
        public void end() {
            if (ended) {
                return;
            }
            attachment.ensureFrameStarted("end a render pass");
            ended = true;
            attachment.api.endRenderPass(attachment.context);
            pipeline = null;
            compatibility = null;
            indexBuffer = null;
            for (int i = 0; i < vertexBuffers.length; i++) {
                vertexBuffers[i] = null;
            }
            for (int i = 0; i < textures.length; i++) {
                textures[i] = null;
                textureHandles[i] = 0L;
            }
        }

        private void ensureOpen() {
            attachment.ensureFrameStarted("use a render pass");
            if (ended) {
                throw new FdxException("Render pass has already ended");
            }
        }

        private void validateBoundResources(boolean indexed) {
            NativeVulkanResources.requirePipeline(pipeline, attachment, "Render pipeline");
            for (int i = 0; i < vertexBuffers.length; i++) {
                if (vertexBuffers[i] != null) {
                    NativeVulkanResources.requireBuffer(
                            vertexBuffers[i], attachment, "Vertex buffer at slot " + i);
                }
            }
            if (indexed) {
                NativeVulkanResources.requireBuffer(indexBuffer, attachment, "Index buffer");
            }
        }

        private void bindTextures() {
            int sampledTextureCount = pipeline.sampledTextureCount();
            if (sampledTextureCount == 0) {
                return;
            }
            for (int i = 0; i < sampledTextureCount; i++) {
                if (textures[i] == null) {
                    throw new FdxException(
                            "Texture slot "
                                    + i
                                    + " must be set before drawing with " + attachment.label + " pipeline");
                }
                textureHandles[i] =
                        NativeVulkanResources.requireTexture(textures[i], attachment, "Texture at slot " + i)
                                .handle();
            }
            attachment.api.bindTextures(
                    attachment.context, pipeline.handle(), textureHandles, sampledTextureCount);
        }

        private void prepareTextureSlots(int sampledTextureCount) {
            if (textures.length < sampledTextureCount) {
                textures = new TextureHandle[sampledTextureCount];
                textureHandles = new long[sampledTextureCount];
            }
            for (int i = 0; i < textures.length; i++) {
                textures[i] = null;
                textureHandles[i] = 0L;
            }
        }

        private void rememberVertexBuffer(int slot, BufferHandle buffer) {
            if (slot >= vertexBuffers.length) {
                int nextLength = Math.max(slot + 1, Math.max(1, vertexBuffers.length * 2));
                BufferHandle[] grown = new BufferHandle[nextLength];
                System.arraycopy(vertexBuffers, 0, grown, 0, vertexBuffers.length);
                vertexBuffers = grown;
            }
            vertexBuffers[slot] = buffer;
        }

        private void bindUniforms() {
            if (!pipeline.uniformBufferEnabled()) {
                return;
            }
            if (!hasUniformData) {
                throw new FdxException(
                        attachment.label + " uniform parameter block must be bound before drawing");
            }
            if (uniformDataDirty) {
                attachment.api.bindUniforms(
                        attachment.context,
                        pipeline.handle(),
                        uniformBytes,
                        pipeline.resourceBindings().uniformByteCount());
                uniformDataDirty = false;
            }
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
            NativeVulkanResources.requirePipeline(pipeline, attachment, "Render pipeline");
        }

        private ShaderParameterBlock compatibilityUniformBlock() {
            requirePipeline();
            if (!pipeline.resourceBindings().hasUniformBuffer()) {
                throw new FdxException(
                        "Active " + attachment.label + " pipeline has no reflected uniform buffer");
            }
            if (compatibilityUniformBlock == null) {
                compatibilityUniformBlock =
                        ShaderParameterBlock.allocate(
                                pipeline.resourceBindings().uniformBuffer().bufferLayout());
            }
            return compatibilityUniformBlock;
        }

        private void snapshotCompatibilityBlock() {
            setParameterBlock(
                    pipeline.resourceBindings().uniformGroup(),
                    pipeline.resourceBindings().uniformBinding(),
                    compatibilityUniformBlock);
        }

        private FdxException namedUniformUnsupported(String name) {
            ensureOpen();
            return new FdxException(
                    attachment.label + " named uniform '"
                            + name
                            + "' is not portable; bind a reflected ShaderParameterBlock");
        }

        @Override
        public ProviderId providerId() {
            return VulkanProvider.ID;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T) this;
        }

    }

}
