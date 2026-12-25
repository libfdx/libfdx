package io.github.libfdx.graphics.d3d12;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.internal.DrawValidation;
import io.github.libfdx.graphics.internal.ShaderRenderBindings;
import io.github.libfdx.graphics.pass.CommandEncoder;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderTargetLayout;
import io.github.libfdx.graphics.shader.ShaderLanguage;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.target.FrameBuffer;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureUsage;
import io.github.libfdx.graphics.texture.TextureView;
import io.github.libfdx.graphics.texture.TextureWrap;

import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

abstract class D3D12Resource {
    private final D3D12Context context;
    private long nativeHandle;
    private boolean disposed;

    D3D12Resource(D3D12Context context, long nativeHandle) {
        this.context = context;
        this.nativeHandle = nativeHandle;
        context.register(this);
    }

    final D3D12Context context() {
        return context;
    }

    final long nativeHandle() {
        return nativeHandle;
    }

    final boolean resourceDisposed() {
        return disposed;
    }

    final void disposeResource() {
        if (disposed) {
            return;
        }
        disposed = true;
        long handle = nativeHandle;
        nativeHandle = 0L;
        if (handle != 0L && !context.isDisposed()) {
            destroyNative(context.nativeHandle(), handle);
        }
        context.unregister(this);
    }

    abstract void destroyNative(long contextHandle, long resourceHandle);

    final ProviderId id() {
        return D3D12Provider.ID;
    }
}

final class D3D12Buffer extends D3D12Resource implements Buffer {
    private final int size;
    private final BufferUsage usage;
    private ByteBuffer staging;
    private MemorySegment stagingMemory;
    private ByteBuffer cachedDirectSource;
    private MemorySegment cachedDirectMemory;
    private int cachedDirectPosition = -1;
    private int cachedDirectRemaining = -1;

    D3D12Buffer(D3D12Context context, long nativeHandle, int size, BufferUsage usage) {
        super(context, nativeHandle);
        this.size = size;
        this.usage = usage;
    }

    MemorySegment uploadSource(ByteBuffer source, int sourceSize) {
        if (source.isDirect()) {
            if (source != cachedDirectSource || source.position() != cachedDirectPosition
                    || source.remaining() != cachedDirectRemaining) {
                cachedDirectSource = source;
                cachedDirectPosition = source.position();
                cachedDirectRemaining = source.remaining();
                cachedDirectMemory = MemorySegment.ofBuffer(source);
            }
            return cachedDirectMemory;
        }
        if (staging == null || staging.capacity() < sourceSize) {
            staging = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
            stagingMemory = MemorySegment.ofBuffer(staging);
        }
        staging.put(0, source, source.position(), sourceSize);
        return stagingMemory;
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
        return id();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T)Long.valueOf(nativeHandle());
    }

    @Override
    public void dispose() {
        disposeResource();
    }

    @Override
    public boolean isDisposed() {
        return resourceDisposed();
    }

    @Override
    void destroyNative(long contextHandle, long resourceHandle) {
        D3D12Native.destroyBuffer(contextHandle, resourceHandle);
    }
}

final class D3D12Texture extends D3D12Resource implements Texture {
    private final int width;
    private final int height;
    private final TextureFormat format;
    private final TextureUsage usage;
    private final TextureFilter filter;
    private final TextureWrap wrapS;
    private final TextureWrap wrapT;
    private final D3D12TextureView view;
    private final D3D12TextureView[] mipViews;
    private final int samples;
    private ByteBuffer staging;
    private MemorySegment stagingMemory;
    private ByteBuffer cachedDirectSource;
    private MemorySegment cachedDirectMemory;
    private int cachedDirectPosition = -1;
    private int cachedDirectRemaining = -1;

    D3D12Texture(D3D12Context context, long nativeHandle, int width, int height, TextureFormat format,
            TextureUsage usage, TextureFilter filter, TextureWrap wrapS, TextureWrap wrapT, int mipCount, int samples) {
        super(context, nativeHandle);
        this.width = width;
        this.samples = samples;
        this.height = height;
        this.format = format;
        this.usage = usage;
        this.filter = filter;
        this.wrapS = wrapS;
        this.wrapT = wrapT;
        mipViews = new D3D12TextureView[mipCount];
        for (int level = 0; level < mipCount; level++) mipViews[level] = new D3D12TextureView(context, this, level);
        view = mipViews[0];
    }

    MemorySegment uploadMipSource(ByteBuffer[] levels) {
        int bytes = 0;
        for (int level = 0; level < levels.length; level++) bytes = Math.addExact(bytes,
                io.github.libfdx.graphics.internal.TextureUploads.byteCount(this, level));
        if (staging == null || staging.capacity() < bytes) {
            staging = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
            stagingMemory = MemorySegment.ofBuffer(staging);
        }
        int offset = 0;
        for (int level = 0; level < levels.length; level++) {
            int count = io.github.libfdx.graphics.internal.TextureUploads.byteCount(this, level);
            staging.put(offset, levels[level], levels[level].position(), count);
            offset += count;
        }
        return stagingMemory.asSlice(0, bytes);
    }

    @Override
    public int mipLevelCount() { return mipViews.length; }
    @Override
    public int sampleCount() { return samples; }
    @Override
    public TextureView view(int level) {
        if (level < 0 || level >= mipViews.length) throw new FdxException("Texture mip level outside range");
        return mipViews[level];
    }

    MemorySegment uploadSource(ByteBuffer source, int sourceSize) {
        if (source.isDirect()) {
            if (source != cachedDirectSource || source.position() != cachedDirectPosition
                    || source.remaining() != cachedDirectRemaining) {
                cachedDirectSource = source;
                cachedDirectPosition = source.position();
                cachedDirectRemaining = source.remaining();
                cachedDirectMemory = MemorySegment.ofBuffer(source);
            }
            return cachedDirectMemory;
        }
        if (staging == null || staging.capacity() < sourceSize) {
            staging = ByteBuffer.allocateDirect(sourceSize).order(ByteOrder.nativeOrder());
            stagingMemory = MemorySegment.ofBuffer(staging);
        }
        staging.put(0, source, source.position(), sourceSize);
        return stagingMemory;
    }

    TextureFilter filter() {
        return filter;
    }

    TextureWrap wrapS() {
        return wrapS;
    }

    TextureWrap wrapT() {
        return wrapT;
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
    public TextureView view() {
        return view;
    }

    @Override
    public ProviderId providerId() {
        return id();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T)Long.valueOf(nativeHandle());
    }

    @Override
    public void dispose() {
        disposeResource();
    }

    @Override
    public boolean isDisposed() {
        return resourceDisposed();
    }

    @Override
    void destroyNative(long contextHandle, long resourceHandle) {
        D3D12Native.destroyTexture(contextHandle, resourceHandle);
    }
}

final class D3D12TextureView implements TextureView {
    @Override
    public int sampleCount() { return texture != null ? texture.sampleCount() : 1; }
    private final D3D12Context context;
    private final D3D12Texture texture;
    final int mipLevel;

    private D3D12TextureView(D3D12Context context, D3D12Texture texture) {
        this(context, texture, 0);
    }

    D3D12TextureView(D3D12Context context, D3D12Texture texture, int mipLevel) {
        this.context = context;
        this.texture = texture;
        this.mipLevel = mipLevel;
    }

    static D3D12TextureView frame(D3D12Context context) {
        return new D3D12TextureView(context, null);
    }

    static D3D12TextureView texture(D3D12Context context, D3D12Texture texture) {
        return new D3D12TextureView(context, texture);
    }

    D3D12Context context() {
        return context;
    }

    D3D12Texture texture() {
        return texture;
    }

    long nativeHandle() {
        return texture != null ? texture.nativeHandle() : 0L;
    }

    @Override
    public int width() {
        return texture != null ? texture.mipWidth(mipLevel) : context.width();
    }

    @Override
    public int height() {
        return texture != null ? texture.mipHeight(mipLevel) : context.height();
    }

    @Override
    public TextureFormat format() {
        return texture != null ? texture.format() : context.surfaceFormat();
    }

    @Override
    public ProviderId providerId() {
        return D3D12Provider.ID;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T)Long.valueOf(nativeHandle());
    }
}

final class D3D12Shader extends D3D12Resource implements ShaderModule {
    private final ShaderReflection reflection;

    D3D12Shader(D3D12Context context, long nativeHandle, ShaderReflection reflection) {
        super(context, nativeHandle);
        this.reflection = reflection != null ? reflection : ShaderReflection.empty();
    }

    @Override
    public ShaderLanguage language() {
        return ShaderLanguage.HLSL;
    }

    @Override
    public ShaderReflection reflection() {
        return reflection;
    }

    @Override
    public ProviderId providerId() {
        return id();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T)Long.valueOf(nativeHandle());
    }

    @Override
    public void dispose() {
        disposeResource();
    }

    @Override
    public boolean isDisposed() {
        return resourceDisposed();
    }

    @Override
    void destroyNative(long contextHandle, long resourceHandle) {
        D3D12Native.destroyShader(contextHandle, resourceHandle);
    }
}

final class D3D12Pipeline extends D3D12Resource implements RenderPipeline {
    final DrawValidation draws;
    private final int sampledTextureCount;
    private final ShaderRenderBindings resourceBindings;
    private final RenderTargetLayout targetLayout;

    D3D12Pipeline(D3D12Context context, long nativeHandle, int sampledTextureCount,
            ShaderRenderBindings resourceBindings, RenderTargetLayout targetLayout, DrawValidation draws) {
        super(context, nativeHandle);
        this.sampledTextureCount = sampledTextureCount;
        this.resourceBindings = resourceBindings;
        this.targetLayout = targetLayout;
        this.draws = draws;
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

    @Override
    public RenderTargetLayout targetLayout() {
        return targetLayout;
    }

    @Override
    public ProviderId providerId() {
        return id();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T)Long.valueOf(nativeHandle());
    }

    @Override
    public void dispose() {
        disposeResource();
    }

    @Override
    public boolean isDisposed() {
        return resourceDisposed();
    }

    @Override
    void destroyNative(long contextHandle, long resourceHandle) {
        D3D12Native.destroyPipeline(contextHandle, resourceHandle);
    }
}

final class D3D12FrameBuffer implements FrameBuffer {
    private final D3D12Context context;
    private final D3D12TextureView colorAttachment;
    D3D12FrameBuffer(D3D12Context context, D3D12TextureView colorAttachment) {
        this.context = context;
        this.colorAttachment = colorAttachment;
    }

    @Override
    public TextureView colorAttachment() {
        return colorAttachment;
    }

    @Override
    public TextureFormat format() {
        return context.surfaceFormat();
    }

    @Override
    public int width() {
        return context.width();
    }

    @Override
    public int height() {
        return context.height();
    }

    @Override
    public ByteBuffer readPixelsRgba8() {
        return context.readPixels();
    }

    @Override
    public ProviderId providerId() {
        return D3D12Provider.ID;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T)this;
    }
}

final class D3D12GraphicsFrame implements GraphicsFrame {
    private final D3D12Context context;
    private final D3D12CommandEncoder encoder;
    private final D3D12FrameBuffer frameBuffer;
    private final D3D12TextureView colorAttachment;
    D3D12GraphicsFrame(D3D12Context context, D3D12CommandEncoder encoder,
            D3D12FrameBuffer frameBuffer, D3D12TextureView colorAttachment) {
        this.context = context;
        this.encoder = encoder;
        this.frameBuffer = frameBuffer;
        this.colorAttachment = colorAttachment;
    }

    @Override
    public CommandEncoder commandEncoder() {
        return encoder;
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
        return context.width();
    }

    @Override
    public int height() {
        return context.height();
    }

    @Override
    public ProviderId providerId() {
        return D3D12Provider.ID;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T)this;
    }
}
