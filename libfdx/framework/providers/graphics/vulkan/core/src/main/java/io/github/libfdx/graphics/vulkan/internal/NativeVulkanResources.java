package io.github.libfdx.graphics.vulkan.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.internal.DrawValidation;
import io.github.libfdx.graphics.internal.ShaderRenderBindings;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderTargetLayout;
import io.github.libfdx.graphics.pipeline.state.PrimitiveTopology;
import io.github.libfdx.graphics.shader.ShaderLanguage;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureUsage;
import io.github.libfdx.graphics.texture.TextureView;
import io.github.libfdx.graphics.vulkan.VulkanProvider;

/** Checks context ownership and tracks the native lifetime of buffers, textures and pipelines. */
final class NativeVulkanResources {
    private NativeVulkanResources() {
    }

    static BufferHandle requireBuffer(Buffer value, NativeVulkanAttachment attachment, String name) {
        if (value == null) {
            throw new FdxException(name + " cannot be null");
        }
        if (!(value instanceof BufferHandle handle)) {
            throw new FdxException(name + " belongs to another graphics provider");
        }
        requireOwner(handle.attachment, attachment, name);
        if (handle.isDisposed()) {
            throw new FdxException(name + " has been disposed");
        }
        return handle;
    }

    static TextureHandle requireTexture(Texture value, NativeVulkanAttachment attachment, String name) {
        if (value == null) {
            throw new FdxException(name + " cannot be null");
        }
        if (!(value instanceof TextureHandle handle)) {
            throw new FdxException(name + " belongs to another graphics provider");
        }
        requireOwner(handle.attachment, attachment, name);
        if (handle.isDisposed()) {
            throw new FdxException(name + " has been disposed");
        }
        return handle;
    }

    static ShaderHandle requireShaderModule(
            ShaderModule value, NativeVulkanAttachment attachment, String name) {
        if (value == null) {
            throw new FdxException(name + " cannot be null");
        }
        if (!(value instanceof ShaderHandle handle)) {
            throw new FdxException(name + " belongs to another graphics provider");
        }
        requireOwner(handle.attachment, attachment, name);
        if (handle.isDisposed()) {
            throw new FdxException(name + " has been disposed");
        }
        return handle;
    }

    static PipelineHandle requirePipeline(
            RenderPipeline value, NativeVulkanAttachment attachment, String name) {
        if (value == null) {
            throw new FdxException(name + " cannot be null");
        }
        if (!(value instanceof PipelineHandle handle)) {
            throw new FdxException(name + " belongs to another graphics provider");
        }
        requireOwner(handle.attachment, attachment, name);
        if (handle.isDisposed()) {
            throw new FdxException(name + " has been disposed");
        }
        return handle;
    }

    static TextureViewHandle requireTextureView(
            TextureView value, NativeVulkanAttachment attachment, String name) {
        if (value == null) {
            throw new FdxException(name + " cannot be null");
        }
        if (!(value instanceof TextureViewHandle handle)) {
            throw new FdxException(name + " belongs to another graphics provider");
        }
        requireOwner(handle.attachment, attachment, name);
        if (handle.texture != null) requireTexture(handle.texture, attachment, name);
        else if (attachment.isDisposed() || !attachment.isFrameStarted())
            attachment.ensureFrameStarted("use " + name.toLowerCase());
        return handle;
    }

    private static void requireOwner(
            NativeVulkanAttachment actual, NativeVulkanAttachment expected, String name) {
        if (actual != expected) {
            if (actual.api != expected.api) {
                throw new FdxException(name + " belongs to another graphics provider");
            }
            throw new FdxException(name + " belongs to another " + expected.label + " context");
        }
        if (expected.isDisposed()) expected.ensureNotDisposed("use " + name.toLowerCase());
    }

    static final class BufferHandle implements Buffer {
        private final NativeVulkanAttachment attachment;
        private final long handle;
        private final int size;
        private final BufferUsage usage;
        private boolean disposed;

        BufferHandle(NativeVulkanAttachment attachment, long handle, int size, BufferUsage usage) {
            this.attachment = attachment;
            this.handle = handle;
            this.size = size;
            this.usage = usage != null ? usage : BufferUsage.VERTEX;
        }

        long handle() {
            return handle;
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public BufferUsage usage() {
            return usage;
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
        public void dispose() {
            if (disposed) {
                return;
            }
            disposed = true;
            if (!attachment.isDisposed()) {
                attachment.api.destroyBuffer(handle);
            }
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }

    }

    static final class TextureHandle implements Texture {
        private final NativeVulkanAttachment attachment;
        private final long handle;
        private final int width;
        private final int height;
        private final TextureFormat format;
        private final TextureUsage usage;
        private final int mipLevels, samples;
        private final TextureViewHandle[] views;
        private boolean disposed;

        TextureHandle(
                NativeVulkanAttachment attachment,
                long handle,
                int width,
                int height,
                TextureFormat format,
                TextureUsage usage,
                int mipLevels,
                int samples) {
            this.attachment = attachment;
            this.handle = handle;
            this.width = width;
            this.height = height;
            this.format = format != null ? format : TextureFormat.RGBA8_UNORM;
            this.usage = usage != null ? usage : TextureUsage.SAMPLED;
            this.mipLevels = mipLevels;
            this.samples = samples;
            this.views = new TextureViewHandle[mipLevels];
        }

        @Override
        public int mipLevelCount() {
            return mipLevels;
        }

        @Override
        public int sampleCount() {
            return samples;
        }

        @Override
        public TextureView view() {
            return view(0);
        }

        @Override
        public TextureView view(int level) {
            NativeVulkanResources.requireTexture(this, attachment, "Texture view");
            if (!usage.renderAttachment() || level < 0 || level >= mipLevels)
                throw new FdxException(
                        "Texture view requires a render attachment and valid mip level");
            if (views[level] == null) views[level] = new TextureViewHandle(attachment, this, level);
            return views[level];
        }

        long handle() {
            return handle;
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }

        @Override
        public TextureFormat format() {
            return format;
        }

        @Override
        public TextureUsage usage() {
            return usage;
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
        public void dispose() {
            if (disposed) {
                return;
            }
            disposed = true;
            if (!attachment.isDisposed()) {
                attachment.api.destroyTexture(handle);
            }
            for (TextureViewHandle view : views)
                if (view != null && view.depth != null) view.depth.dispose();
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }

    }

    static final class TextureViewHandle implements TextureView {
        private final NativeVulkanAttachment attachment;
        private final TextureHandle texture;
        private final int level;
        private TextureHandle depth;

        TextureViewHandle(NativeVulkanAttachment attachment) {
            this(attachment, null, 0);
        }

        TextureViewHandle(NativeVulkanAttachment attachment, TextureHandle texture, int level) {
            this.attachment = attachment;
            this.texture = texture;
            this.level = level;
        }

        long handle() {
            return texture == null ? 0 : texture.handle();
        }

        @Override
        public int mipLevel() {
            return level;
        }

        @Override
        public int sampleCount() {
            return texture == null ? 1 : texture.sampleCount();
        }

        long implicitDepth() {
            if (texture == null) return -1;
            if (depth == null)
                depth =
                        (TextureHandle)
                                attachment.device.createTexture(
                                        new TextureDescriptor()
                                                .size(width(), height())
                                                .format(TextureFormat.DEPTH32_FLOAT)
                                                .usage(TextureUsage.RENDER_ATTACHMENT)
                                                .sampleCount(sampleCount()));
            return depth.handle();
        }

        @Override
        public int width() {
            return texture == null ? attachment.frameWidth() : texture.mipWidth(level);
        }

        @Override
        public int height() {
            return texture == null ? attachment.frameHeight() : texture.mipHeight(level);
        }

        @Override
        public TextureFormat format() {
            return texture == null ? attachment.surfaceFormat : texture.format();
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

    static final class ShaderHandle implements ShaderModule {
        boolean preparing;
        private final NativeVulkanAttachment attachment;
        private final long handle;
        private final ShaderReflection reflection;
        private boolean disposed;

        ShaderHandle(NativeVulkanAttachment attachment, long handle, ShaderReflection reflection) {
            this.attachment = attachment;
            this.handle = handle;
            this.reflection = reflection != null ? reflection : ShaderReflection.empty();
        }

        long handle() {
            return handle;
        }

        @Override
        public ShaderLanguage language() {
            return ShaderLanguage.SPIRV;
        }

        @Override
        public ShaderReflection reflection() {
            return reflection;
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
        public void dispose() {
            if (disposed) {
                return;
            }
            disposed = true;
            if (preparing || !attachment.isDisposed()) {
                attachment.api.destroyShaderModule(handle);
            }
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }

    }

    static final class PipelineHandle implements RenderPipeline {
        final DrawValidation draws;
        boolean published = true;
        private final NativeVulkanAttachment attachment;
        private final long handle;
        private final PrimitiveTopology primitiveTopology;
        private final int sampledTextureCount;
        private final ShaderRenderBindings resourceBindings;
        private final int uniformDescriptorSetIndex;
        private final RenderTargetLayout targetLayout;
        private boolean disposed;

        PipelineHandle(
                NativeVulkanAttachment attachment,
                long handle,
                PrimitiveTopology primitiveTopology,
                int sampledTextureCount,
                ShaderRenderBindings resourceBindings,
                int uniformDescriptorSetIndex,
                RenderTargetLayout targetLayout, DrawValidation draws) {
            this.attachment = attachment;
            this.handle = handle;
            this.primitiveTopology = primitiveTopology;
            this.sampledTextureCount = sampledTextureCount;
            this.resourceBindings = resourceBindings;
            this.uniformDescriptorSetIndex = uniformDescriptorSetIndex;
            this.targetLayout = targetLayout;
            this.draws = draws;
        }

        long handle() {
            return handle;
        }

        PrimitiveTopology primitiveTopology() {
            return primitiveTopology;
        }

        int sampledTextureCount() {
            return sampledTextureCount;
        }

        boolean uniformBufferEnabled() {
            return resourceBindings.hasUniformBuffer();
        }

        ShaderRenderBindings resourceBindings() {
            return resourceBindings;
        }

        int uniformDescriptorSetIndex() {
            return uniformDescriptorSetIndex;
        }

        @Override
        public RenderTargetLayout targetLayout() {
            return targetLayout;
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
        public void dispose() {
            if (disposed) {
                return;
            }
            disposed = true;
            if (!published || !attachment.isDisposed()) {
                attachment.api.destroyRenderPipeline(handle, published);
            }
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }

    }

}
