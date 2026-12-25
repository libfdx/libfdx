package io.github.libfdx.graphics.wgpu;

import com.github.xpenatan.webgpu.WGPUSampler;
import com.github.xpenatan.webgpu.WGPUTexture;
import com.github.xpenatan.webgpu.WGPUTextureView;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureUsage;
import io.github.libfdx.graphics.texture.TextureView;
import io.github.libfdx.graphics.texture.TextureWrap;

/**
 * Represents a WGPU texture handle.
 *
 * @author xpenatan
 */
final class WGPUTextureHandle implements Texture {
    private final WGPUResourceDomain resourceDomain;
    private WGPUTextureAllocation allocation;
    private final WGPUTextureViewHandle[] views;
    private final String label;
    private final int width;
    private final int height;
    private final int mipLevelCount;
    private final int sampleCount;
    private final TextureFormat format;
    private final TextureUsage usage;
    private final TextureFilter filter;
    private final TextureFilter magFilter;
    private final io.github.libfdx.graphics.texture.TextureMipmapFilter mipmapFilter;
    private final int maxAnisotropy;
    private final TextureWrap wrapS;
    private final TextureWrap wrapT;
    private boolean disposed;

    WGPUTextureHandle(WGPUResourceDomain resourceDomain, WGPUTextureAllocation allocation, String label, int width,
            int height, int mipLevelCount, int sampleCount, TextureFormat format, TextureUsage usage, TextureFilter filter,
            TextureWrap wrapS, TextureWrap wrapT) {
        this(resourceDomain, allocation, label, width, height, mipLevelCount, sampleCount, format, usage, filter,
                filter, io.github.libfdx.graphics.texture.TextureMipmapFilter.NONE, 1, wrapS, wrapT);
    }

    WGPUTextureHandle(WGPUResourceDomain resourceDomain, WGPUTextureAllocation allocation, String label, int width,
            int height, int mipLevelCount, int sampleCount, TextureFormat format, TextureUsage usage, TextureFilter filter,
            TextureFilter magFilter, io.github.libfdx.graphics.texture.TextureMipmapFilter mipmapFilter, int maxAnisotropy,
            TextureWrap wrapS, TextureWrap wrapT) {
        if (resourceDomain == null || allocation == null || allocation.resourceDomain() != resourceDomain) {
            throw new FdxException("WGPU texture allocation is incompatible with its resource domain");
        }
        this.resourceDomain = resourceDomain;
        this.allocation = allocation;
        this.label = label != null ? label : "";
        this.width = width;
        this.height = height;
        this.mipLevelCount = Math.max(1, mipLevelCount);
        this.sampleCount = sampleCount;
        this.format = format != null ? format : TextureFormat.RGBA8_UNORM;
        this.usage = usage != null ? usage : TextureUsage.SAMPLED;
        this.filter = filter != null ? filter : TextureFilter.LINEAR;
        this.magFilter = magFilter;
        this.mipmapFilter = mipmapFilter;
        this.maxAnisotropy = maxAnisotropy;
        this.wrapS = wrapS != null ? wrapS : TextureWrap.CLAMP_TO_EDGE;
        this.wrapT = wrapT != null ? wrapT : TextureWrap.CLAMP_TO_EDGE;
        views = new WGPUTextureViewHandle[mipLevelCount];
        for (int i = 0; i < views.length; i++) views[i] = new WGPUTextureViewHandle(this, i);
    }

    WGPUTexture nativeTexture() {
        return allocation.nativeTexture();
    }

    WGPUTextureView nativeView() {
        return allocation.nativeView();
    }

    WGPUTextureView nativeAttachmentView(int level) { return allocation.nativeAttachmentView(level); }

    WGPUTextureView nativeStorageView() {
        return allocation.nativeStorageView();
    }

    WGPUSampler nativeSampler() {
        return allocation.nativeSampler();
    }

    WGPUTextureAllocation allocation() {
        return allocation;
    }

    WGPUResourceDomain resourceDomain() {
        return resourceDomain;
    }

    void replaceAllocation(WGPUTextureAllocation replacement) {
        if (replacement == null || replacement.resourceDomain() != resourceDomain) {
            throw new FdxException("Replacement WGPU texture allocation is incompatible");
        }
        WGPUTextureAllocation previous = allocation;
        allocation = replacement;
        previous.retire();
    }

    String label() {
        return label;
    }

    @Override
    public int mipLevelCount() {
        return mipLevelCount;
    }

    TextureFilter filter() {
        return filter;
    }

    TextureFilter magFilter() { return magFilter; }
    io.github.libfdx.graphics.texture.TextureMipmapFilter mipmapFilter() { return mipmapFilter; }

    int maxAnisotropy() {
        return maxAnisotropy;
    }

    TextureWrap wrapS() {
        return wrapS;
    }

    TextureWrap wrapT() {
        return wrapT;
    }

    /**
     * Returns the width.
     *
     * @return the width
     */
    @Override
    public int width() {
        return width;
    }

    /**
     * Returns the height.
     *
     * @return the height
     */
    @Override
    public int height() {
        return height;
    }

    /**
     * Returns the format.
     *
     * @return the format
     */
    @Override
    public TextureFormat format() {
        return format;
    }

    /**
     * Returns the usage.
     *
     * @return the usage
     */
    @Override
    public TextureUsage usage() {
        return usage;
    }

    @Override
    public int sampleCount() {
        return sampleCount;
    }

    /**
     * Returns the default texture view.
     *
     * @return the default texture view
     */
    @Override
    public TextureView view() {
        return views[0];
    }

    @Override
    public TextureView view(int level) {
        mipWidth(level);
        return views[level];
    }

    /**
     * Returns the identifier of the provider backing this object.
     *
     * @return the provider ID
     */
    @Override
    public ProviderId providerId() {
        return WGPUProvider.ID;
    }

    /**
     * Returns the provider-specific representation requested by the caller.
     *
     * @param <T> the value type
     * @return the as
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T) this;
    }

    /**
     * Releases resources held by this instance.
     */
    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        allocation.retire();
    }

    /**
     * Returns whether this instance has already been disposed.
     *
     * @return true if disposed is enabled or true; false otherwise
     */
    @Override
    public boolean isDisposed() {
        return disposed;
    }
}
