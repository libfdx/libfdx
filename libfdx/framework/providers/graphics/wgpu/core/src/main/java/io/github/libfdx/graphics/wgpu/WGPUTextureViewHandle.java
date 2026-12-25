package io.github.libfdx.graphics.wgpu;

import com.github.xpenatan.webgpu.WGPUTextureView;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureView;

/**
 * Represents a WGPU texture view handle.
 *
 * @author xpenatan
 */
final class WGPUTextureViewHandle implements TextureView {
    private final WGPUResourceDomain resourceDomain;
    private final WGPUTextureHandle textureHandle;
    private final WGPUContext frameOwner;
    private final WGPUTextureView frameView;
    private final TextureFormat format;
    private final int level;

    WGPUTextureViewHandle(WGPUContext frameOwner, WGPUTextureView frameView, TextureFormat format) {
        this.resourceDomain = frameOwner.resourceDomain();
        this.textureHandle = null;
        this.frameOwner = frameOwner;
        this.frameView = frameView;
        this.format = format;
        level = 0;
    }

    WGPUTextureViewHandle(WGPUTextureHandle textureHandle) {
        this(textureHandle, 0);
    }

    WGPUTextureViewHandle(WGPUTextureHandle textureHandle, int level) {
        this.resourceDomain = textureHandle.resourceDomain();
        this.textureHandle = textureHandle;
        this.frameOwner = null;
        this.frameView = null;
        this.format = textureHandle.format();
        this.level = level;
    }

    WGPUTextureView nativeView() {
        if (frameOwner != null) frameOwner.ensureFrameTexture();
        return textureHandle != null ? textureHandle.nativeAttachmentView(level) : frameView;
    }

    @Override
    public int width() {
        return textureHandle != null ? textureHandle.mipWidth(level) : 0;
    }

    @Override
    public int height() {
        return textureHandle != null ? textureHandle.mipHeight(level) : 0;
    }

    @Override
    public int mipLevel() { return level; }

    WGPUResourceDomain resourceDomain() {
        return resourceDomain;
    }

    WGPUTextureHandle textureHandle() {
        return textureHandle;
    }

    WGPUContext frameOwner() {
        return frameOwner;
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

    @Override
    public int sampleCount() {
        return textureHandle != null ? textureHandle.sampleCount() : 1;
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
}
