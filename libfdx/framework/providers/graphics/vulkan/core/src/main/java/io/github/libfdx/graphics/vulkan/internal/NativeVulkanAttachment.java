package io.github.libfdx.graphics.vulkan.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsEnvironment;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.GraphicsLimits;
import io.github.libfdx.graphics.attachment.GraphicsAttachment;
import io.github.libfdx.graphics.attachment.NativeWindow;
import io.github.libfdx.graphics.attachment.NativeWindowPlatform;
import io.github.libfdx.graphics.internal.DrawProbe;
import io.github.libfdx.graphics.pass.CommandEncoder;
import io.github.libfdx.graphics.shader.ShaderProfile;
import io.github.libfdx.graphics.target.FrameBuffer;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureOrigin;
import io.github.libfdx.graphics.texture.TextureView;
import io.github.libfdx.graphics.vulkan.VulkanConfiguration;
import io.github.libfdx.graphics.vulkan.VulkanProvider;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanResources.TextureViewHandle;
import io.github.libfdx.math.ClipDepthRange;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Owns one desktop Vulkan context, its swapchain surface and the current frame. */
public final class NativeVulkanAttachment implements GraphicsAttachment {
    static final int MAX_UNIFORM_BYTE_COUNT = 64 * 1024;
    static final GraphicsCapabilities CAPABILITIES =
            GraphicsCapabilities.builder()
                    .profile(ShaderProfile.PORTABLE_WEBGL2)
                    .profile(ShaderProfile.PORTABLE_WEBGPU)
                    .profile(ShaderProfile.NATIVE)
                    .feature(GraphicsFeature.INDEXED_DRAW)
                    .feature(GraphicsFeature.INSTANCED_DRAW)
                    .feature(GraphicsFeature.DEPTH_STENCIL_ATTACHMENTS)
                    .feature(GraphicsFeature.EXPLICIT_DEPTH_STENCIL_ATTACHMENTS)
                    .feature(GraphicsFeature.TEXTURE_MIP_LEVELS)
                    .feature(GraphicsFeature.TEXTURE_MIN_MAG_FILTERS)
                    .feature(GraphicsFeature.ALPHA_BLEND_CONTROL)
                    .feature(GraphicsFeature.COMPLETE_RENDER_PIPELINE_STATE)
                    .feature(GraphicsFeature.MULTIPLE_COLOR_ATTACHMENTS)
                    .feature(GraphicsFeature.MULTISAMPLE)
                    .feature(GraphicsFeature.RESOLVE_ATTACHMENTS)
                    .feature(GraphicsFeature.COMPUTE)
                    .feature(GraphicsFeature.STORAGE_BUFFERS)
                    .feature(GraphicsFeature.STORAGE_TEXTURES)
                    .feature(GraphicsFeature.ATOMICS)
                    .colorFormats(
                            TextureFormat.RGBA8_UNORM,
                            TextureFormat.RGBA8_UNORM_SRGB,
                            TextureFormat.BGRA8_UNORM,
                            TextureFormat.BGRA8_UNORM_SRGB,
                            TextureFormat.RGBA16_FLOAT,
                            TextureFormat.R32_FLOAT)
                    .filterableColorFormats(
                            TextureFormat.RGBA8_UNORM,
                            TextureFormat.RGBA8_UNORM_SRGB,
                            TextureFormat.BGRA8_UNORM,
                            TextureFormat.BGRA8_UNORM_SRGB,
                            TextureFormat.RGBA16_FLOAT)
                    .blendableColorFormats(
                            TextureFormat.RGBA8_UNORM,
                            TextureFormat.RGBA8_UNORM_SRGB,
                            TextureFormat.BGRA8_UNORM,
                            TextureFormat.BGRA8_UNORM_SRGB,
                            TextureFormat.RGBA16_FLOAT)
                    .resolveFormats(
                            TextureFormat.RGBA8_UNORM,
                            TextureFormat.RGBA8_UNORM_SRGB,
                            TextureFormat.BGRA8_UNORM,
                            TextureFormat.BGRA8_UNORM_SRGB,
                            TextureFormat.RGBA16_FLOAT,
                            TextureFormat.R32_FLOAT)
                    .depthStencilFormats(
                            TextureFormat.DEPTH32_FLOAT, TextureFormat.DEPTH24_STENCIL8)
                    .renderedTextureOrigin(TextureOrigin.TOP_LEFT)
                    // Vulkan clips depth to 0..w.
                    .clipDepthRange(ClipDepthRange.ZERO_TO_ONE)
                    .sampleCounts(1, 4)
                    .limits(
                            GraphicsLimits.builder()
                                    .maxBindGroups(2)
                                    .maxStorageBuffersPerStage(4)
                                    .maxStorageTexturesPerStage(4)
                                    .maxStorageBufferBindingSize(128L * 1024 * 1024)
                                    .maxComputeWorkgroupsPerDimension(65535)
                                    .maxComputeWorkgroupSize(128, 128, 64)
                                    .maxComputeInvocationsPerWorkgroup(128)
                                    .maxComputeWorkgroupStorageSize(16384)
                                    .maxBindingsPerGroup(32)
                                    .maxUniformBuffersPerStage(1)
                                    .maxSampledTexturesPerStage(16)
                                    .maxSamplersPerStage(16)
                                    .maxColorAttachments(8)
                                    .maxVertexBuffers(4)
                                    .maxVertexAttributes(16)
                                    .maxUniformBufferBindingSize(MAX_UNIFORM_BYTE_COUNT)
                                    .build())
                    .build();

    final NativeVulkanBindings api;
    final String label;
    final long context;
    final NativeVulkanDevice device = new NativeVulkanDevice(this);
    private final NativeVulkanEncoder commandEncoder = new NativeVulkanEncoder(this);
    private final TextureViewHandle colorAttachment = new TextureViewHandle(this);
    private final SurfaceBuffer frameBuffer = new SurfaceBuffer(this, colorAttachment);
    private final Frame currentFrame =
            new Frame(this, commandEncoder, frameBuffer, colorAttachment);
    final TextureFormat surfaceFormat;
    private int width;
    private int height;
    private int pendingResizeWidth;
    private int pendingResizeHeight;
    private boolean frameStarted;
    private boolean drawChecked;
    private boolean pendingResize;
    private volatile boolean disposed;

    /** The backend must keep the GLFW window alive until attachment disposal completes. */
    public static GraphicsAttachment create(
            NativeVulkanBindings api,
            VulkanConfiguration configuration,
            GraphicsEnvironment environment) {
        String label = api.backendName() + " Vulkan";
        if (environment == null) {
            throw new FdxException("GraphicsEnvironment cannot be null");
        }
        NativeWindow nativeWindow = environment.nativeWindow();
        if (nativeWindow == null
                || nativeWindow.platform() != NativeWindowPlatform.GLFW
                || nativeWindow.backendHandle() == 0L) {
            throw new FdxException(label + " requires a GLFW native window");
        }
        GraphicsContext sharedContext = environment.sharedContext();
        if (sharedContext != null) {
            if (!VulkanProvider.ID.equals(sharedContext.providerId())) {
                throw new FdxException(
                        "Cannot share a non-Vulkan graphics context with " + label);
            }
            throw new FdxException(
                    label + " does not currently support shared graphics contexts");
        }
        String supportFailure = api.supportFailureReason();
        if (supportFailure != null) {
            throw new FdxException(supportFailure);
        }
        return new NativeVulkanAttachment(
                api,
                label,
                configuration,
                nativeWindow.backendHandle(),
                environment.display().framebufferWidth(),
                environment.display().framebufferHeight());
    }

    private NativeVulkanAttachment(
            NativeVulkanBindings api,
            String label,
            VulkanConfiguration configuration,
            long windowHandle,
            int width,
            int height) {
        this.api = api;
        this.label = label;
        VulkanConfiguration actualConfiguration =
                configuration != null ? configuration : new VulkanConfiguration();
        this.width = width;
        this.height = height;
        context =
                api.create(
                        windowHandle,
                        width,
                        height,
                        actualConfiguration.vSync(),
                        actualConfiguration.preferMailboxPresentMode(),
                        actualConfiguration.framesInFlight());
        surfaceFormat = NativeVulkanFormats.toCommonFormat(api.surfaceFormat(context));
    }

    @Override
    public void resize(int framebufferWidth, int framebufferHeight) {
        ensureNotDisposed("resize");
        int nextWidth = Math.max(1, framebufferWidth);
        int nextHeight = Math.max(1, framebufferHeight);
        api.resize(context, nextWidth, nextHeight);
        if (frameStarted) {
            pendingResizeWidth = nextWidth;
            pendingResizeHeight = nextHeight;
            pendingResize = true;
        } else {
            width = nextWidth;
            height = nextHeight;
            pendingResize = false;
        }
    }

    @Override
    public void processEvents() {}

    @Override
    public boolean beginFrame() {
        if (!acquireFrame()) return false;
        if (drawChecked || !DrawProbe.fits(currentFrame())) return true;
        boolean consumed = DrawProbe.checkDrawable(device(), currentFrame());
        drawChecked = true;
        return !consumed || acquireFrame();
    }

    private boolean acquireFrame() {
        if (disposed || width <= 0 || height <= 0) {
            return false;
        }
        if (frameStarted) {
            throw new FdxException(label + " frame is already started");
        }
        commandEncoder.beginFrame();
        frameStarted = api.beginFrame(context);
        if (frameStarted) {
            applyPendingResizeDimensions();
        }
        return frameStarted;
    }

    @Override
    public void endFrame() {
        if (!frameStarted) {
            return;
        }
        commandEncoder.ensurePassesEnded();
        try {
            api.endFrame(context);
            applyPendingResizeDimensions();
        } finally {
            frameStarted = false;
        }
    }

    @Override
    public GraphicsDevice device() {
        ensureNotDisposed("access the graphics device");
        return device;
    }

    @Override
    public TextureFormat surfaceFormat() {
        ensureNotDisposed("access the surface format");
        return surfaceFormat;
    }

    @Override
    public GraphicsFrame currentFrame() {
        ensureFrameStarted("access the current frame");
        return currentFrame;
    }

    @Override
    public void clear(float red, float green, float blue, float alpha) {
        ensureFrameStarted("clear");
        api.clear(context, red, green, blue, alpha);
    }

    ByteBuffer readPixelsRgba8() {
        ensureFrameStarted("read pixels");
        int byteCount = width * height * 4;
        ByteBuffer pixels = ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder());
        try {
            api.readPixelsRgba8(context, pixels, byteCount);
            applyPendingResizeDimensions();
        } finally {
            frameStarted = false;
        }
        pixels.position(0);
        pixels.limit(byteCount);
        return pixels;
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
        device.closePreparation();
        disposed = true;
        try {
            api.destroy(context);
        } finally {
            frameStarted = false;
        }
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    private void applyPendingResizeDimensions() {
        if (!pendingResize) {
            return;
        }
        width = pendingResizeWidth;
        height = pendingResizeHeight;
        pendingResize = false;
    }

    void ensureNotDisposed(String operation) {
        if (disposed) {
            throw new FdxException(
                    "Cannot " + operation + " after the " + label + " context is disposed");
        }
    }

    int frameWidth() {
        return width;
    }

    int frameHeight() {
        return height;
    }

    boolean isFrameStarted() {
        return frameStarted;
    }

    void ensureFrameStarted(String operation) {
        ensureNotDisposed(operation);
        if (!frameStarted) {
            throw new FdxException(
                    "Cannot " + operation + " outside an active " + label + " frame");
        }

    }

    private static final class Frame implements GraphicsFrame {
        private final NativeVulkanAttachment attachment;
        private final CommandEncoder commandEncoder;
        private final FrameBuffer frameBuffer;
        private final TextureView colorAttachment;

        Frame(
                NativeVulkanAttachment attachment,
                CommandEncoder commandEncoder,
                FrameBuffer frameBuffer,
                TextureView colorAttachment) {
            this.attachment = attachment;
            this.commandEncoder = commandEncoder;
            this.frameBuffer = frameBuffer;
            this.colorAttachment = colorAttachment;
        }

        @Override
        public CommandEncoder commandEncoder() {
            return commandEncoder;
        }

        @Override
        public FrameBuffer frameBuffer() {
            return frameBuffer;
        }

        @Override
        public TextureView colorAttachment() {
            return colorAttachment;
        }

        @Override
        public int width() {
            return attachment.width;
        }

        @Override
        public int height() {
            return attachment.height;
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

    private static final class SurfaceBuffer implements FrameBuffer {
        private final NativeVulkanAttachment attachment;
        private final TextureView colorAttachment;

        SurfaceBuffer(NativeVulkanAttachment attachment, TextureView colorAttachment) {
            this.attachment = attachment;
            this.colorAttachment = colorAttachment;
        }

        @Override
        public TextureView colorAttachment() {
            return colorAttachment;
        }

        @Override
        public TextureFormat format() {
            return attachment.surfaceFormat;
        }

        @Override
        public int width() {
            return attachment.width;
        }

        @Override
        public int height() {
            return attachment.height;
        }

        @Override
        public boolean supportsReadPixelsRgba8() {
            return !attachment.disposed && attachment.api.supportsReadPixelsRgba8(attachment.context);
        }

        @Override
        public ByteBuffer readPixelsRgba8() {
            return attachment.readPixelsRgba8();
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
