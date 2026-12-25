package io.github.libfdx.graphics.vulkan.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.internal.DrawValidation;
import io.github.libfdx.graphics.internal.ShaderRenderBindings;
import io.github.libfdx.graphics.internal.TextureUploads;
import io.github.libfdx.graphics.pass.ComputePass;
import io.github.libfdx.graphics.pipeline.ComputePipeline;
import io.github.libfdx.graphics.pipeline.ComputePipelineDescriptor;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderLanguage;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptors;
import io.github.libfdx.graphics.shader.reflection.ShaderBinding;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.shader.reflection.ShaderResourceLayout;
import io.github.libfdx.graphics.shader.runtime.ResolvedShaderPass;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineRequest;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationCapabilities;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationOperation;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparationPhase;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparedResult;
import io.github.libfdx.graphics.shader.runtime.resource.ShaderResourceSet;
import io.github.libfdx.graphics.shader.runtime.resource.ShaderResourceValueKind;
import io.github.libfdx.graphics.shader.target.RuntimeShaderTargetCompiler;
import io.github.libfdx.graphics.shader.target.ShaderCompilerRegistry;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.graphics.shader.target.artifact.ShaderArtifactStage;
import io.github.libfdx.graphics.shader.target.artifact.ShaderTargetArtifact;
import io.github.libfdx.graphics.shader.target.verification.ShaderVerificationRequirement;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.vertex.VertexLayout;
import io.github.libfdx.graphics.vulkan.VulkanProvider;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.BufferHandle;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.PipelineHandle;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.ShaderHandle;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.TextureHandle;
import io.github.libfdx.runtime.core.RuntimeCore;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.CancellationException;

/** Creates resources and prepares native pipelines for one Vulkan context. */
final class NativeVulkanDevice implements GraphicsDevice {
    private static final ShaderPreparationCapabilities PREPARATION_CAPABILITIES =
            new ShaderPreparationCapabilities(
                    ShaderPreparationCapabilities.Execution.WORKERS,
                    ShaderPreparationCapabilities.Execution.WORKERS,
                    true,
                    2,
                    false,
                    false);
    private final NativeVulkanAttachment attachment;
    private final Thread owner = Thread.currentThread();
    private final ArrayList<Preparation> preparations = new ArrayList<>();
    private ShaderCompilerRegistry preparationCompilers;
    private NativeVulkanBindings.Workers preparationWorkers;

    NativeVulkanDevice(NativeVulkanAttachment attachment) {
        this.attachment = attachment;
    }

    @Override
    public ShaderPreparationCapabilities shaderPreparationCapabilities() {
        return PREPARATION_CAPABILITIES;
    }

    @Override
    public ShaderPreparationOperation prepareRenderPipeline(ShaderPipelineRequest request) {
        requirePreparationOwner();
        attachment.ensureNotDisposed("prepare a pipeline");
        if (preparationWorkers == null) {
            preparationCompilers =
                    ShaderCompilerRegistry.builder()
                            .compiler(
                                    new RuntimeShaderTargetCompiler(
                                            RuntimeCore.shaderCompiler()))
                            .build();
            preparationWorkers = attachment.api.createWorkers(2, 256);
        }
        Preparation operation = new Preparation(Objects.requireNonNull(request, "request"));
        preparations.add(operation);
        attachment.api.retain(attachment.context);
        try {
            if (!preparationWorkers.submit(operation::run))
                throw new FdxException("Vulkan shader preparation queue is full");
        } catch (RuntimeException | Error failure) {
            preparations.remove(operation);
            attachment.api.destroy(attachment.context);
            throw failure;
        }
        return operation;
    }

    private void requirePreparationOwner() {
        if (Thread.currentThread() != owner)
            throw new FdxException(attachment.api.backendName() + " preparation requires the owner thread");
    }

    void closePreparation() {
        requirePreparationOwner();
        while (!preparations.isEmpty()) preparations.get(preparations.size() - 1).dispose();
        if (preparationWorkers != null) preparationWorkers.dispose();
        // Final context disposal may wait; ordinary preparation cancellation never does.
        // The backend must retain the native window until all device workers have left.
        attachment.api.waitPreparations(attachment.context);
    }

    /** Workers prepare an unpublished pipeline; only its owner may publish it. */
    private final class Preparation implements ShaderPreparationOperation {
        private final ShaderPipelineRequest request;
        private volatile ShaderPreparationPhase phase = ShaderPreparationPhase.QUEUED;
        private PipelineHandle pipeline;
        private Throwable failure;
        private volatile boolean done, cancelled, disposed;
        private boolean finished;

        Preparation(ShaderPipelineRequest request) {
            this.request = request;
        }

        private void run() {
            ShaderModule module = null;
            try {
                requireActive();
                phase = ShaderPreparationPhase.SOURCE;
                ShaderModuleDescriptor source = request.sourceDescriptor();
                requireActive();
                phase = ShaderPreparationPhase.TRANSLATION;
                ShaderTarget target = ShaderTarget.VULKAN_SPIRV;
                source =
                        ShaderModuleDescriptors.requireTarget(
                                source,
                                target.id(),
                                target.format(),
                                target.environment(),
                                preparationCompilers,
                                ShaderVerificationRequirement.PROVIDER_PIPELINE,
                                attachment.label);
                requireActive();
                phase = ShaderPreparationPhase.COMPILATION;
                module = createShaderModule(source);
                ((ShaderHandle) module).preparing = true;
                phase = ShaderPreparationPhase.PIPELINE;
                pipeline =
                        (PipelineHandle)
                                createRenderPipeline(request.pipelineDescriptor(module));
                pipeline.published = false;
            } catch (Throwable error) {
                failure = error;
            } finally {
                try {
                    if (module != null) module.dispose();
                } catch (Throwable error) {
                    if (failure == null) failure = error;
                    else if (failure != error) failure.addSuppressed(error);
                }
                try {
                    synchronized (this) {
                        try {
                            if (failure != null || cancelled || disposed) discard();
                        } catch (Throwable error) {
                            if (failure == null) failure = error;
                            else if (failure != error) failure.addSuppressed(error);
                        } finally {
                            phase = ShaderPreparationPhase.PUBLICATION;
                            done = true;
                        }
                    }
                } finally {
                    attachment.api.destroy(attachment.context);
                }
            }
        }

        private void requireActive() {
            if (cancelled || disposed || attachment.isDisposed()) {
                throw new CancellationException(attachment.label + " preparation cancelled");
            }
        }

        @Override
        public boolean isDone() {
            return done;
        }

        @Override
        public ShaderPreparationPhase phase() {
            return phase;
        }

        @Override
        public synchronized ShaderPreparedResult finish() {
            requirePreparationOwner();
            if (!done || finished)
                throw new FdxException(attachment.label + " preparation cannot be published now");
            finished = true;
            try {
                requireActive();
                if (failure instanceof Error error) throw error;
                if (failure instanceof RuntimeException error) throw error;
                if (failure != null)
                    throw new FdxException(attachment.label + " preparation failed", failure);
                ShaderPreparedResult result =
                        new ShaderPreparedResult(
                                ResolvedShaderPass.of(
                                        request.passId(),
                                        pipeline,
                                        pipeline.resourceBindings().layout(),
                                        request.providerRevision()),
                                pipeline);
                pipeline.published = true;
                pipeline = null;
                return result;
            } finally {
                discard();
                preparations.remove(this);
            }
        }

        @Override
        public synchronized void cancel() {
            requirePreparationOwner();
            cancelled = true;
            if (done) discard();
        }

        private void discard() {
            if (pipeline != null) {
                pipeline.dispose();
                pipeline = null;
            }
        }

        @Override
        public synchronized void dispose() {
            requirePreparationOwner();
            if (disposed) return;
            cancel();
            disposed = true;
            preparations.remove(this);
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }

    }

    @Override
    public Buffer createBuffer(BufferDescriptor descriptor) {
        attachment.ensureNotDisposed("create a buffer");
        if (descriptor == null) {
            throw new FdxException("BufferDescriptor cannot be null");
        }
        return new BufferHandle(
                attachment,
                attachment.api.createBuffer(
                        attachment.context,
                        descriptor.size(),
                        NativeVulkanFormats.toNativeBufferUsage(descriptor.usage())),
                descriptor.size(),
                descriptor.usage());
    }

    @Override
    public void writeBuffer(Buffer buffer, ByteBuffer data) {
        attachment.ensureNotDisposed("write a buffer");
        if (data == null) {
            throw new FdxException("Buffer data cannot be null");
        }
        BufferHandle vulkanBuffer = NativeVulkanResources.requireBuffer(buffer, attachment, "Buffer");
        if (data.remaining() > vulkanBuffer.size()) {
            throw new FdxException("Buffer data is larger than the destination buffer");
        }
        ByteBuffer source = data.position() == 0 ? data : data.slice();
        attachment.api.writeBuffer(vulkanBuffer.handle(), source, source.remaining());
    }

    @Override
    public ByteBuffer readBuffer(Buffer buffer, int offset, int size) {
        BufferHandle source = NativeVulkanResources.requireBuffer(buffer, attachment, "Readback buffer");
        if (source.usage() != BufferUsage.READBACK
                || offset < 0
                || size < 0
                || offset > source.size() - size) {
            throw new FdxException("Invalid Vulkan buffer readback range or usage");
        }
        ByteBuffer output = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
        if (size > 0) attachment.api.readBuffer(source.handle(), offset, output, size);
        return output;
    }

    @Override
    public ComputePipeline createComputePipeline(ComputePipelineDescriptor descriptor) {
        attachment.ensureNotDisposed("create a compute pipeline");
        if (descriptor == null) throw new FdxException("Compute descriptor cannot be null");
        descriptor.validate(capabilities());
        if (!(descriptor.shaderModule() instanceof ComputeModule module)
                || module.attachment != attachment
                || module.isDisposed()) {
            throw new FdxException("Invalid Vulkan compute shader module or device");
        }
        return new ComputePipelineHandle(attachment, module, descriptor);
    }

    @Override
    public Texture createTexture(TextureDescriptor descriptor) {
        attachment.ensureNotDisposed("create a texture");
        if (descriptor == null) {
            throw new FdxException("TextureDescriptor cannot be null");
        }
        descriptor.validate(capabilities());
        return new TextureHandle(
                attachment,
                attachment.api.createTexture(
                        attachment.context,
                        descriptor.width(),
                        descriptor.height(),
                        NativeVulkanFormats.toNativeTextureFormat(descriptor.format()),
                        NativeVulkanFormats.toNativeWrap(descriptor.wrapS()),
                        NativeVulkanFormats.toNativeWrap(descriptor.wrapT()),
                        NativeVulkanFormats.toNativeFilter(descriptor.minFilter()),
                        NativeVulkanFormats.toNativeFilter(descriptor.magFilter()),
                        descriptor.mipmapFilter().ordinal(),
                        descriptor.mipLevelCount(),
                        descriptor.sampleCount(),
                        (descriptor.usage().sampled() ? 1 : 0)
                                | (descriptor.usage().renderAttachment() ? 2 : 0)
                                | (descriptor.usage().storage() ? 4 : 0)),
                descriptor.width(),
                descriptor.height(),
                descriptor.format(),
                descriptor.usage(),
                descriptor.mipLevelCount(),
                descriptor.sampleCount());
    }

    @Override
    public void writeTexture(Texture texture, ByteBuffer data) {
        attachment.ensureNotDisposed("write a texture");
        if (data == null) {
            throw new FdxException("Texture data cannot be null");
        }
        TextureHandle vulkanTexture = NativeVulkanResources.requireTexture(texture, attachment, "Texture");
        int byteCount =
                vulkanTexture.width()
                        * vulkanTexture.height()
                        * vulkanTexture.format().bytesPerPixel();
        if (data.remaining() != byteCount) {
            throw new FdxException(
                    attachment.label + " texture upload expects " + byteCount + " bytes");
        }
        ByteBuffer source = data.position() == 0 ? data : data.slice();
        attachment.api.writeTexture(vulkanTexture.handle(), 0, source, source.remaining());
    }

    @Override
    public void writeTextureMipLevels(Texture texture, ByteBuffer... levels) {
        TextureHandle target = NativeVulkanResources.requireTexture(texture, attachment, "Texture");
        TextureUploads.validate(texture, levels);
        for (int level = 0; level < levels.length; level++) {
            ByteBuffer source = levels[level].slice();
            attachment.api.writeTexture(target.handle(), level, source, source.remaining());
        }
    }

    @Override
    public ShaderModule createShaderModule(ShaderModuleDescriptor descriptor) {
        attachment.ensureNotDisposed("create a shader module");
        if (descriptor == null) {
            throw new FdxException("ShaderModuleDescriptor cannot be null");
        }
        if (descriptor.hasSource(ShaderLanguage.WGSL) && !descriptor.reflection().complete()) {
            descriptor =
                    ShaderModuleDescriptors.requireTarget(
                                    descriptor, ShaderTarget.WGPU_WGSL, "Vulkan reflection")
                            .entryPoints(
                                    descriptor.vertexEntryPoint(),
                                    descriptor.fragmentEntryPoint());
        }
        descriptor =
                ShaderModuleDescriptors.requireTarget(
                        descriptor, ShaderTarget.VULKAN_SPIRV, attachment.label);
        if (ShaderModuleDescriptors.computeOnly(descriptor.reflection())) {
            shaderTargetSupport().require(descriptor.targetArtifact());
            return new ComputeModule(attachment, descriptor);
        }
        if (descriptor.targetArtifact() != null) {
            shaderTargetSupport().require(descriptor.targetArtifact());
            VulkanShaderLayoutValidator.requireArtifact(descriptor.targetArtifact());
        }
        if (!descriptor.hasSource(ShaderLanguage.SPIRV)) {
            throw new FdxException(attachment.label + " requires SPIR-V shader modules");
        }
        return new ShaderHandle(
                attachment,
                attachment.api.createShaderModule(
                        attachment.context,
                        descriptor.spirvVertexWords(),
                        descriptor.spirvFragmentWords(),
                        descriptor.vertexEntryPoint(),
                        descriptor.fragmentEntryPoint()),
                descriptor.reflection());
    }

    @Override
    public RenderPipeline createRenderPipeline(RenderPipelineDescriptor descriptor) {
        attachment.ensureNotDisposed("create a render pipeline");
        if (descriptor == null) {
            throw new FdxException("RenderPipelineDescriptor cannot be null");
        }
        ShaderHandle shaderModule =
                NativeVulkanResources.requireShaderModule(
                        descriptor.shaderModule(), attachment, "Shader module");
        descriptor.validate(capabilities());
        ShaderRenderBindings resourceBindings = ShaderRenderBindings.from(descriptor);
        VulkanShaderLayoutValidator.requireRenderLayout(resourceBindings);
        boolean uniformBufferEnabled = resourceBindings.hasUniformBuffer();
        VertexLayout[] vertexLayouts = descriptor.vertexLayouts();
        return new PipelineHandle(
                attachment,
                attachment.api.createRenderPipeline(
                        attachment.context,
                        shaderModule.handle(),
                        NativeVulkanFormats.toNativeTopology(descriptor.primitiveTopology()),
                        NativeVulkanFormats.vertexStrides(vertexLayouts),
                        NativeVulkanFormats.vertexStepModes(vertexLayouts),
                        NativeVulkanFormats.attributeBindings(vertexLayouts),
                        NativeVulkanFormats.attributeLocations(vertexLayouts),
                        NativeVulkanFormats.attributeFormats(vertexLayouts),
                        NativeVulkanFormats.attributeOffsets(vertexLayouts),
                        descriptor.sampledTextureCount(),
                        uniformBufferEnabled,
                        NativeVulkanFormats.pipelineState(descriptor)),
                descriptor.primitiveTopology(),
                descriptor.sampledTextureCount(),
                resourceBindings,
                resourceBindings.uniformSetIndex(),
                descriptor.renderTargetLayout(), new DrawValidation(descriptor));
    }

    @Override
    public ProviderId providerId() {
        return VulkanProvider.ID;
    }

    @Override
    public GraphicsCapabilities capabilities() {
        return NativeVulkanAttachment.CAPABILITIES;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T) this;
    }

    private static final class ComputeModule implements ShaderModule {
        final NativeVulkanAttachment attachment;
        final ShaderTargetArtifact artifact;
        final ShaderReflection reflection;
        private boolean disposed;

        ComputeModule(NativeVulkanAttachment attachment, ShaderModuleDescriptor descriptor) {
            this.attachment = attachment;
            artifact = descriptor.targetArtifact();
            reflection = descriptor.reflection();
            if (artifact == null)
                throw new FdxException("Vulkan compute requires translated stage artifacts");
        }

        @Override
        public ShaderReflection reflection() {
            return reflection;
        }

        @Override
        public ShaderLanguage language() {
            return ShaderLanguage.SPIRV;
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

        @Override
        public boolean isDisposed() {
            return disposed;
        }

        @Override
        public void dispose() {
            disposed = true;
        }

    }

    private static final class ComputePipelineHandle implements ComputePipeline {
        final NativeVulkanAttachment attachment;
        final ShaderResourceLayout layout;
        final long handle;
        private boolean disposed;

        ComputePipelineHandle(
                NativeVulkanAttachment attachment, ComputeModule module, ComputePipelineDescriptor descriptor) {
            this.attachment = attachment;
            layout = descriptor.resourceLayout();
            int[] bindings = new int[layout.bindingCount() * 3];
            for (int i = 0; i < layout.bindingCount(); i++) {
                ShaderBinding binding = layout.binding(i);
                var remap =
                        module.artifact
                                .translatedInterface()
                                .findBinding(
                                        ShaderArtifactStage.COMPUTE,
                                        descriptor.entryPoint(),
                                        binding.group(),
                                        binding.binding());
                if (remap == null || remap.targetCount() != 1)
                    throw new FdxException("Invalid Vulkan compute resource remap");
                bindings[i * 3] = remap.target(0).group();
                bindings[i * 3 + 1] = remap.target(0).binding();
                bindings[i * 3 + 2] =
                        switch (binding.resourceKind()) {
                            case STORAGE_BUFFER -> 7;
                            case UNIFORM_BUFFER -> 6;
                            case STORAGE_TEXTURE -> 3;
                            default ->
                                    throw new FdxException(
                                            "Unsupported Vulkan compute resource: "
                                                    + binding.resourceKind());
                        };
            }
            String entry = null;
            for (var remap : module.artifact.translatedInterface().entryPoints()) {
                if (remap.sourceName().equals(descriptor.entryPoint())) entry = remap.targetName();
            }
            var stage =
                    entry == null ? null : module.artifact.find(ShaderArtifactStage.COMPUTE, entry);
            if (stage == null)
                throw new FdxException(
                        "Missing Vulkan compute entry point " + descriptor.entryPoint());
            byte[] payload = stage.payload();
            int[] words = new int[payload.length / 4];
            ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(words);
            handle = attachment.api.createCompute(attachment.context, words, entry, bindings);
            if (handle == 0) throw new FdxException("Could not create Vulkan compute pipeline");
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

        @Override
        public boolean isDisposed() {
            return disposed;
        }

        @Override
        public void dispose() {
            if (disposed) return;
            disposed = true;
            if (!attachment.isDisposed()) attachment.api.destroyRenderPipeline(handle, true);
        }

    }

    static final class ComputePassHandle implements ComputePass {
        private final NativeVulkanAttachment attachment;
        private final ShaderResourceSet[] sets = new ShaderResourceSet[2];
        private final long[] resources = new long[64 * 3];
        private ComputePipelineHandle pipeline;
        private boolean ended = true;

        ComputePassHandle(NativeVulkanAttachment attachment) {
            this.attachment = attachment;
        }

        boolean isEnded() {
            return ended;
        }

        void begin() {
            ended = false;
            pipeline = null;
            java.util.Arrays.fill(sets, null);
        }

        private void requireOpen() {
            attachment.ensureFrameStarted("record compute commands");
            if (ended) throw new FdxException("Vulkan compute pass has ended");
        }

        @Override
        public void setPipeline(ComputePipeline value) {
            requireOpen();
            if (!(value instanceof ComputePipelineHandle candidate)
                    || candidate.attachment != attachment
                    || candidate.isDisposed()) {
                throw new FdxException("Invalid Vulkan compute pipeline or device");
            }
            pipeline = candidate;
            java.util.Arrays.fill(sets, null);
        }

        @Override
        public void setResourceSet(ShaderResourceSet value) {
            requireOpen();
            if (pipeline == null
                    || value == null
                    || value.group() < 0
                    || value.group() >= sets.length
                    || !pipeline.layout.physicalHash().equals(value.layout().physicalHash())) {
                throw new FdxException("Mismatched Vulkan compute resources");
            }
            sets[value.group()] = value;
        }

        @Override
        public void dispatch(int x, int y, int z) {
            requireOpen();
            validateDispatch(x, y, z, attachment.device.capabilities().limits());
            if (pipeline == null || pipeline.isDisposed())
                throw new FdxException("No live Vulkan compute pipeline");
            for (int i = 0; i < pipeline.layout.bindingCount(); i++) {
                ShaderBinding binding = pipeline.layout.binding(i);
                ShaderResourceSet set = sets[binding.group()];
                if (set == null) throw new FdxException("Missing Vulkan compute resource group");
                var value = set.find(binding.binding());
                if (value == null)
                    throw new FdxException("Missing Vulkan compute resource binding");
                if (value.kind() == ShaderResourceValueKind.BUFFER) {
                    BufferHandle buffer =
                            NativeVulkanResources.requireBuffer(value.buffer(), attachment, "Compute buffer");
                    resources[i * 3] = buffer.handle();
                    resources[i * 3 + 1] = value.offset();
                    resources[i * 3 + 2] = value.size();
                } else if (value.kind() == ShaderResourceValueKind.TEXTURE) {
                    TextureHandle texture =
                            NativeVulkanResources.requireTexture(value.texture(), attachment, "Compute image");
                    if (!texture.usage().storage())
                        throw new FdxException("Compute image requires storage usage");
                    resources[i * 3] = texture.handle();
                    resources[i * 3 + 1] = 0;
                    resources[i * 3 + 2] = 0;
                } else {
                    throw new FdxException(
                            "Vulkan compute requires explicit buffer or texture resources");
                }
            }
            attachment.api.dispatchCompute(
                    attachment.context,
                    pipeline.handle,
                    resources,
                    pipeline.layout.bindingCount(),
                    x,
                    y,
                    z);
        }

        @Override
        public void end() {
            requireOpen();
            ended = true;
            pipeline = null;
            java.util.Arrays.fill(sets, null);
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
