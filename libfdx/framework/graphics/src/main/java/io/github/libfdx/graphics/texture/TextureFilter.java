package io.github.libfdx.graphics.texture;

/**
 * Lists the supported texture sampling filters.
 *
 * @author xpenatan
 */
public enum TextureFilter {
    /**
     * Samples the nearest texel.
     */
    NEAREST,

    /**
     * Linearly blends neighboring texels.
     */
    LINEAR
}
