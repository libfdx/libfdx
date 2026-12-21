package io.github.libfdx.backend.desktopcpp;

import io.github.libfdx.collections.map.IntMap;
import io.github.libfdx.collections.map.LongMap;
import io.github.libfdx.runtime.core.RuntimeCoreException;
import io.github.libfdx.runtime.core.font.FontRasterizer;
import io.github.libfdx.runtime.core.font.FontRasterizerOptions;
import io.github.libfdx.runtime.core.font.RasterizedFont;
import io.github.libfdx.runtime.core.font.RasterizedGlyph;
import java.nio.ByteBuffer;
import com.github.xpenatan.jnative.interop.NativeImport;
import com.github.xpenatan.jnative.interop.NativeInclude;

/**
 * Represents a desktop C++ FreeType font rasterizer.
 *
 * @author xpenatan
 */
@NativeInclude("libfdx_jnative.hpp")
final class DesktopCppFreeTypeFontRasterizer implements FontRasterizer {
    /**
     * Runs the rasterize step.
     *
     * @param fontBytes the font bytes
     * @param options the options
     * @return the rasterize
     */
    @Override
    public RasterizedFont rasterize(byte[] fontBytes, FontRasterizerOptions options) {
        if (fontBytes == null || fontBytes.length == 0) {
            throw new RuntimeCoreException("FreeType font data cannot be empty");
        }
        FontRasterizerOptions actualOptions =
                options != null ? options : new FontRasterizerOptions(16.0f, null, 2, 512);
        int[] codePoints = codePoints(actualOptions.characters());
        int[] metricInts = new int[4];
        float[] metricFloats = new float[3];
        ByteBuffer emptyTarget = ByteBuffer.allocateDirect(1);

        int measured =
                fdxFreeTypeRasterize(
                        fontBytes,
                        fontBytes.length,
                        codePoints,
                        codePoints.length,
                        actualOptions.size(),
                        actualOptions.padding(),
                        actualOptions.atlasWidth(),
                        metricInts,
                        metricFloats,
                        emptyTarget,
                        0,
                        null,
                        0,
                        null,
                        0,
                        null,
                        0);
        if (measured == 0) {
            throw new RuntimeCoreException("FreeType failed to measure native font");
        }

        int atlasWidth = metricInts[0];
        int atlasHeight = metricInts[1];
        int glyphCount = metricInts[2];
        int kerningCount = metricInts[3];
        if (atlasWidth <= 0 || atlasHeight <= 0 || glyphCount < 0 || kerningCount < 0) {
            throw new RuntimeCoreException("FreeType returned invalid native font metrics");
        }

        ByteBuffer rgba = ByteBuffer.allocateDirect(atlasWidth * atlasHeight * 4);
        int[] glyphInts = new int[glyphCount * 5];
        float[] glyphFloats = new float[glyphCount * 3];
        int[] kerningInts = new int[kerningCount * 3];
        int rasterized =
                fdxFreeTypeRasterize(
                        fontBytes,
                        fontBytes.length,
                        codePoints,
                        codePoints.length,
                        actualOptions.size(),
                        actualOptions.padding(),
                        actualOptions.atlasWidth(),
                        metricInts,
                        metricFloats,
                        rgba,
                        rgba.capacity(),
                        glyphInts,
                        glyphInts.length,
                        glyphFloats,
                        glyphFloats.length,
                        kerningInts,
                        kerningInts.length);
        if (rasterized == 0) {
            throw new RuntimeCoreException("FreeType failed to rasterize native font");
        }
        rgba.clear();

        IntMap<RasterizedGlyph> glyphs = new IntMap<RasterizedGlyph>();
        for (int i = 0; i < glyphCount; i++) {
            int intIndex = i * 5;
            int floatIndex = i * 3;
            int codePoint = glyphInts[intIndex];
            glyphs.put(
                    codePoint,
                    new RasterizedGlyph(
                            codePoint,
                            glyphInts[intIndex + 1],
                            glyphInts[intIndex + 2],
                            glyphInts[intIndex + 3],
                            glyphInts[intIndex + 4],
                            glyphFloats[floatIndex],
                            glyphFloats[floatIndex + 1],
                            glyphFloats[floatIndex + 2]));
        }

        LongMap<Integer> kernings = new LongMap<Integer>();
        for (int i = 0; i < kerningCount; i++) {
            int index = i * 3;
            kernings.put(
                    kerningKey(kerningInts[index], kerningInts[index + 1]),
                    Integer.valueOf(kerningInts[index + 2]));
        }

        return new RasterizedFont(
                "freetype",
                metricFloats[0],
                metricFloats[1],
                metricFloats[2],
                metricInts[0],
                metricInts[1],
                rgba,
                glyphs,
                kernings);
    }

    private int[] codePoints(String characters) {
        String text = characters != null ? characters : "";
        int[] codePoints = new int[text.codePointCount(0, text.length())];
        int index = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            codePoints[index++] = codePoint;
            i += Character.charCount(codePoint);
        }
        return codePoints;
    }

    private static long kerningKey(int first, int second) {
        return ((long) first << 32) ^ (second & 0xffffffffL);
    }

    @NativeImport("fdx_cpp_freetype_rasterize")
    private static native int fdxFreeTypeRasterize(
            byte[] fontData,
            int fontDataSize,
            int[] codePoints,
            int codePointCount,
            float pixelSize,
            int padding,
            int atlasWidth,
            int[] metricInts,
            float[] metricFloats,
            ByteBuffer rgba,
            int rgbaSize,
            int[] glyphInts,
            int glyphIntCount,
            float[] glyphFloats,
            int glyphFloatCount,
            int[] kerningInts,
            int kerningIntCount);
}
