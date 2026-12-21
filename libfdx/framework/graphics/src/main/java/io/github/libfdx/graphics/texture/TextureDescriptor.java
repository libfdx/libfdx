package io.github.libfdx.graphics.texture;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.GraphicsLimits;

/**
 * Describes the values used to create or identify a texture.
 *
 * @author xpenatan
 */
public final class TextureDescriptor {
    private String label = "";
    private int width;
    private int height;
    private TextureFormat format = TextureFormat.RGBA8_UNORM;
    private TextureUsage usage = TextureUsage.SAMPLED;
    private int sampleCount = 1;
    private TextureFilter filter = TextureFilter.LINEAR;
    private TextureFilter magFilter = TextureFilter.LINEAR;
    private TextureMipmapFilter mipmapFilter = TextureMipmapFilter.NONE;
    private int maxAnisotropy = 1;
    private int mipLevelCount = 1;
    private TextureWrap wrapS = TextureWrap.CLAMP_TO_EDGE;
    private TextureWrap wrapT = TextureWrap.CLAMP_TO_EDGE;

    /**
     * Creates an RGBA8 texture descriptor.
     *
     * @param label the debug label
     * @param width the width in pixels
     * @param height the height in pixels
     * @return a new texture descriptor
     */
    public static TextureDescriptor rgba8(String label, int width, int height) {
        return new TextureDescriptor()
                .label(label)
                .size(width, height)
                .format(TextureFormat.RGBA8_UNORM)
                .usage(TextureUsage.SAMPLED);
    }

    /**
     * Creates an RGBA8 texture descriptor for render-to-texture workflows.
     *
     * @param label the debug label
     * @param width the width in pixels
     * @param height the height in pixels
     * @return a new texture descriptor
     */
    public static TextureDescriptor rgba8RenderTarget(String label, int width, int height) {
        return new TextureDescriptor()
                .label(label)
                .size(width, height)
                .format(TextureFormat.RGBA8_UNORM)
                .usage(TextureUsage.SAMPLED_RENDER_ATTACHMENT);
    }

    /**
     * Returns the label.
     *
     * @return the label
     */
    public String label() {
        return label;
    }

    /**
     * Sets the label and returns this texture descriptor.
     *
     * @param label the debug label
     * @return this texture descriptor for chaining
     */
    public TextureDescriptor label(String label) {
        this.label = label != null ? label : "";
        return this;
    }

    /**
     * Returns the width.
     *
     * @return the width
     */
    public int width() {
        return width;
    }

    /**
     * Returns the height.
     *
     * @return the height
     */
    public int height() {
        return height;
    }

    /**
     * Sets the size and returns this texture descriptor.
     *
     * @param width the width in pixels
     * @param height the height in pixels
     * @return this texture descriptor for chaining
     */
    public TextureDescriptor size(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new FdxException("Texture size must be greater than zero");
        }
        this.width = width;
        this.height = height;
        return this;
    }

    /**
     * Returns the format.
     *
     * @return the format
     */
    public TextureFormat format() {
        return format;
    }

    /**
     * Sets the format and returns this texture descriptor.
     *
     * @param format the format
     * @return this texture descriptor for chaining
     */
    public TextureDescriptor format(TextureFormat format) {
        this.format = format != null ? format : TextureFormat.RGBA8_UNORM;
        return this;
    }

    /**
     * Returns the usage.
     *
     * @return the usage
     */
    public TextureUsage usage() {
        return usage;
    }

    /**
     * Sets the usage and returns this texture descriptor.
     *
     * @param usage the usage
     * @return this texture descriptor for chaining
     */
    public TextureDescriptor usage(TextureUsage usage) {
        this.usage = usage != null ? usage : TextureUsage.SAMPLED;
        return this;
    }

    /**
     * Returns the texture sample count.
     *
     * @return the sample count
     */
    public int sampleCount() {
        return sampleCount;
    }

    /**
     * Sets the texture sample count.
     *
     * @param value positive power-of-two sample count
     * @return this descriptor
     */
    public TextureDescriptor sampleCount(int value) {
        if (value <= 0 || (value & (value - 1)) != 0) {
            throw new FdxException("Texture sample count must be a positive power of two");
        }
        sampleCount = value;
        return this;
    }

    /**
     * Returns the sampled texture filter.
     *
     * @return the sampled texture filter
     */
    public TextureFilter filter() {
        return filter;
    }

    /** Returns the minification filter; filter() is its legacy alias. */
    public TextureFilter minFilter() { return filter; }
    public TextureFilter magFilter() { return magFilter; }
    public TextureMipmapFilter mipmapFilter() { return mipmapFilter; }
    public int mipLevelCount() { return mipLevelCount; }

    /** Returns the default sampler's requested anisotropy ratio, one by default. */
    public int maxAnisotropy() {
        return maxAnisotropy;
    }

    /**
     * Requests a default sampler ratio up to {@link GraphicsLimits#maxSamplerAnisotropy()}.
     * Values above one require a sampled color texture with linear min, mag and mip filters.
     * Use {@link #mipLevelCount(int)} and supply the mip chain separately.
     */
    public TextureDescriptor maxAnisotropy(int value) {
        maxAnisotropy = SamplerDescriptor.checkedAnisotropy(value);
        return this;
    }

    /** Requests exactly this many allocated levels, including level zero. No levels are generated. */
    public TextureDescriptor mipLevelCount(int count) {
        if (count < 1) throw new FdxException("Texture mip count must be positive");
        mipLevelCount = count;
        return this;
    }

    /** Selects this texture's default sampler. Mip filtering requires explicitly allocated/uploaded levels. */
    public TextureDescriptor filters(TextureFilter min, TextureFilter mag, TextureMipmapFilter mipmap) {
        if (min == null || mag == null || mipmap == null) throw new FdxException("Texture filters cannot be null");
        filter = min;
        magFilter = mag;
        mipmapFilter = mipmap;
        return this;
    }

    /**
     * Sets both minification and magnification filters and disables mip sampling. The allocated
     * mip count is unchanged. Use filters(min, mag, mipmap) for independent choices.
     *
     * @param filter the sampled texture filter
     * @return this texture descriptor for chaining
     */
    public TextureDescriptor filter(TextureFilter filter) {
        this.filter = filter != null ? filter : TextureFilter.LINEAR;
        magFilter = this.filter;
        mipmapFilter = TextureMipmapFilter.NONE;
        return this;
    }

    /**
     * Returns the horizontal texture wrap mode.
     *
     * @return the wrap s
     */
    public TextureWrap wrapS() {
        return wrapS;
    }

    /**
     * Returns the vertical texture wrap mode.
     *
     * @return the wrap t
     */
    public TextureWrap wrapT() {
        return wrapT;
    }

    /**
     * Sets the wrap and returns this texture descriptor.
     *
     * @param wrap the wrap
     * @return this texture descriptor for chaining
     */
    public TextureDescriptor wrap(TextureWrap wrap) {
        return wrap(wrap, wrap);
    }

    /**
     * Sets the wrap and returns this texture descriptor.
     *
     * @param wrapS the horizontal wrap mode
     * @param wrapT the vertical wrap mode
     * @return this texture descriptor for chaining
     */
    public TextureDescriptor wrap(TextureWrap wrapS, TextureWrap wrapT) {
        this.wrapS = wrapS != null ? wrapS : TextureWrap.CLAMP_TO_EDGE;
        this.wrapT = wrapT != null ? wrapT : TextureWrap.CLAMP_TO_EDGE;
        return this;
    }

    /**
     * Validates format, usage, and sample-count requirements before a provider
     * allocates a native texture.
     *
     * @param capabilities device capabilities
     */
    public void validate(GraphicsCapabilities capabilities) {
        if (capabilities == null) {
            throw new FdxException("Graphics capabilities cannot be null");
        }
        if (width <= 0 || height <= 0) {
            throw new FdxException("Texture size must be set before creation");
        }
        if (mipLevelCount > 32 - Integer.numberOfLeadingZeros(Math.max(width, height))) {
            throw new FdxException("Texture mip count exceeds its size");
        }
        if (mipLevelCount > 1 || mipmapFilter != TextureMipmapFilter.NONE) {
            capabilities.require(GraphicsFeature.TEXTURE_MIP_LEVELS);
            if (format.isDepthStencil() || sampleCount != 1) {
                throw new FdxException("Mip chains require single-sample color textures");
            }
        }
        if (filter != magFilter) capabilities.require(GraphicsFeature.TEXTURE_MIN_MAG_FILTERS);
        if (maxAnisotropy > 1 && !usage.sampled()) {
            throw new FdxException("Anisotropy requires a sampled texture");
        }
        SamplerDescriptor.validateAnisotropy(capabilities, maxAnisotropy, filter, magFilter,
                mipmapFilter == TextureMipmapFilter.LINEAR);
        if (format.isDepthStencil()) {
            if (!capabilities.supportsDepthStencilFormat(format)) {
                throw new FdxException("Graphics device does not support depth/stencil format "
                        + format);
            }
        } else if (!capabilities.supportsColorFormat(format)) {
            throw new FdxException("Graphics device does not support texture format " + format);
        }
        if (!capabilities.supportsSampleCount(format, sampleCount)) {
            throw new FdxException("Graphics device does not support sample count "
                    + sampleCount + " for texture format " + format);
        }
        if (format.isColor() && usage.sampled() && sampleCount == 1
                && (filter == TextureFilter.LINEAR || magFilter == TextureFilter.LINEAR || mipmapFilter == TextureMipmapFilter.LINEAR)
                && !capabilities.supportsColorFiltering(format)) {
            throw new FdxException("Graphics device does not support linear filtering for " + format);
        }
        if (sampleCount > 1 && !usage.renderAttachment()) {
            throw new FdxException("Multisampled textures must allow render attachment use");
        }
        if (usage.storage()) {
            capabilities.require(GraphicsFeature.STORAGE_TEXTURES);
            if (format.isDepthStencil()) {
                throw new FdxException("Depth/stencil textures cannot use storage bindings");
            }
            if (sampleCount > 1) {
                throw new FdxException("Multisampled textures cannot use storage bindings");
            }
        }
    }
}
