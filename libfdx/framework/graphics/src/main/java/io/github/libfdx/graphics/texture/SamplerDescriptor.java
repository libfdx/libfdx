package io.github.libfdx.graphics.texture;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.GraphicsLimits;
import io.github.libfdx.graphics.pipeline.state.CompareFunction;
import io.github.libfdx.graphics.shader.reflection.ShaderSamplerKind;

/**
 * Describes an independently bindable shader sampler.
 */
public final class SamplerDescriptor {
    private String label = "";
    private TextureFilter minFilter = TextureFilter.LINEAR;
    private TextureFilter magFilter = TextureFilter.LINEAR;
    private TextureFilter mipmapFilter = TextureFilter.LINEAR;
    private int maxAnisotropy = 1;
    private TextureWrap wrapU = TextureWrap.CLAMP_TO_EDGE;
    private TextureWrap wrapV = TextureWrap.CLAMP_TO_EDGE;
    private TextureWrap wrapW = TextureWrap.CLAMP_TO_EDGE;
    private ShaderSamplerKind kind = ShaderSamplerKind.FILTERING;
    private CompareFunction compareFunction = CompareFunction.LESS_EQUAL;

    public static SamplerDescriptor filtering(String label) {
        return new SamplerDescriptor().label(label);
    }

    public String label() {
        return label;
    }

    public SamplerDescriptor label(String value) {
        label = value != null ? value : "";
        return this;
    }

    public TextureFilter minFilter() {
        return minFilter;
    }

    public TextureFilter magFilter() {
        return magFilter;
    }

    public TextureFilter mipmapFilter() {
        return mipmapFilter;
    }

    public SamplerDescriptor filters(TextureFilter min, TextureFilter mag, TextureFilter mipmap) {
        minFilter = require(min, "minimum");
        magFilter = require(mag, "magnification");
        mipmapFilter = require(mipmap, "mipmap");
        return this;
    }

    /** Returns the requested ratio, one by default. */
    public int maxAnisotropy() {
        return maxAnisotropy;
    }

    /**
     * Requests anisotropic filtering up to {@link GraphicsLimits#maxSamplerAnisotropy()}.
     * Ratios above one require a filtering sampler and linear minification, magnification
     * and mip filtering. The exact footprint depends on the device.
     */
    public SamplerDescriptor maxAnisotropy(int value) {
        maxAnisotropy = checkedAnisotropy(value);
        return this;
    }

    /** Checks independent sampler support and the requested filter before allocation. */
    public void validate(GraphicsCapabilities capabilities) {
        if (capabilities == null) throw new FdxException("Graphics capabilities cannot be null");
        capabilities.require(GraphicsFeature.SEPARATE_SAMPLERS);
        validateAnisotropy(capabilities, maxAnisotropy, minFilter, magFilter,
                kind == ShaderSamplerKind.FILTERING && mipmapFilter == TextureFilter.LINEAR);
    }

    static int checkedAnisotropy(int value) {
        if (value < 1) throw new FdxException("Sampler anisotropy must be at least one");
        return value;
    }

    static void validateAnisotropy(GraphicsCapabilities capabilities, int value, TextureFilter min,
            TextureFilter mag, boolean linearMips) {
        if (value == 1) return;
        int limit = capabilities.limits().maxSamplerAnisotropy();
        if (value > limit) throw new FdxException("Requested anisotropy " + value + " exceeds device limit " + limit);
        if (min != TextureFilter.LINEAR || mag != TextureFilter.LINEAR || !linearMips) {
            throw new FdxException("Anisotropy requires a filtering sampler with linear min, mag and mip filters");
        }
    }

    public TextureWrap wrapU() {
        return wrapU;
    }

    public TextureWrap wrapV() {
        return wrapV;
    }

    public TextureWrap wrapW() {
        return wrapW;
    }

    public SamplerDescriptor wrap(TextureWrap u, TextureWrap v, TextureWrap w) {
        wrapU = require(u, "U");
        wrapV = require(v, "V");
        wrapW = require(w, "W");
        return this;
    }

    public ShaderSamplerKind kind() {
        return kind;
    }

    public SamplerDescriptor kind(ShaderSamplerKind value) {
        if (value == null || value == ShaderSamplerKind.NONE
                || value == ShaderSamplerKind.UNKNOWN) {
            throw new FdxException("Sampler descriptor kind must be filtering, non-filtering, or comparison");
        }
        kind = value;
        return this;
    }

    /**
     * Returns the comparison function used by comparison samplers.
     *
     * @return comparison function
     */
    public CompareFunction compareFunction() {
        return compareFunction;
    }

    /**
     * Sets the comparison function used when {@link #kind()} is comparison.
     *
     * @param value comparison function
     * @return this descriptor
     */
    public SamplerDescriptor compareFunction(CompareFunction value) {
        compareFunction = require(value, "comparison");
        return this;
    }

    private static <T> T require(T value, String label) {
        if (value == null) {
            throw new FdxException("Sampler " + label + " value cannot be null");
        }
        return value;
    }
}
