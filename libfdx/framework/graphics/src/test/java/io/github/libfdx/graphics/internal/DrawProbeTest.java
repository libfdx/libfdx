package io.github.libfdx.graphics.internal;

import io.github.libfdx.core.FdxException;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DrawProbeTest {
    @Test
    void checksThePaddedRowAndIdentifiesTheMissingDraw() {
        var pixels = ByteBuffer.allocate(512);
        writePattern(pixels, 256, 255);
        DrawProbe.verify("webgpu", pixels, 256, 2, false);
        for (int x : new int[]{2, 5, 9, 13}) {
            writePattern(pixels, 256, 255);
            pixels.putInt(256 + x * 4, 0);
            var error = assertThrows(FdxException.class, () -> DrawProbe.verify("webgpu", pixels, 256, 2, false));
            assertTrue(error.getMessage().contains("webgpu"));
            assertTrue(error.getMessage().contains("pixel " + x + ","));
            if (x == 13) assertTrue(error.getMessage().contains("one instance after a pipeline switch"));
        }
    }

    @Test
    void acceptsDimDrawableColorsAndChecksClearAndReadbackSize() {
        int pitch = 80;
        var pixels = ByteBuffer.allocate(pitch * 5);
        writePattern(pixels, pitch * 2, 5);
        DrawProbe.verify("vulkan", pixels, pitch, 5, true);
        pixels.put(pitch * 2, (byte) 255);
        assertThrows(FdxException.class, () -> DrawProbe.verify("vulkan", pixels, pitch, 5, true));
        pixels.limit(pitch * 2);
        assertThrows(FdxException.class, () -> DrawProbe.verify("vulkan", pixels, pitch, 5, true));
        assertThrows(FdxException.class, () -> DrawProbe.verify("webgl", null, 64, 2, false));
    }

    private static void writePattern(ByteBuffer pixels, int row, int channel) {
        pixels.put(row + 2 * 4, (byte) channel);
        pixels.put(row + 5 * 4, (byte) channel);
        pixels.put(row + 5 * 4 + 1, (byte) channel);
        pixels.put(row + 9 * 4 + 2, (byte) channel);
        pixels.put(row + 13 * 4 + 1, (byte) channel);
    }

}
