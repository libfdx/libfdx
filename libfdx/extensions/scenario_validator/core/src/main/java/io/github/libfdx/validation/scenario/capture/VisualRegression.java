package io.github.libfdx.validation.scenario.capture;

import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * Compares two equally sized frames in the same color encoding. Coordinates start
 * at the top left. All callbacks run synchronously on the calling thread. No frame,
 * pixel source or destination is retained after comparison.
 */
public final class VisualRegression {
    private VisualRegression() {
    }

    /** Supplies one packed 0xAARRGGBB pixel, for example BufferedImage::getRGB on a JVM. */
    @FunctionalInterface
    public interface Pixels {
        int argb(int x, int y);

    }

    /** Receives one opaque visualization pixel per input pixel, in top-to-bottom scan order. */
    @FunctionalInterface
    public interface Difference {
        void set(int x, int y, int argb);

    }

    /** Borrowed pixel source. Keep the source alive and unchanged throughout comparison. */
    public record Image(int width, int height, Pixels pixels) {
        public Image {
            if (width <= 0 || height <= 0 || (long) width * height > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid image dimensions " + width + "x" + height);
            Objects.requireNonNull(pixels, "pixels");
        }

        /**
         * Wraps exactly width * height * 4 remaining bytes of tightly packed RGBA8.
         * Leaves the original buffer's position, limit and byte order untouched.
         * Set bottomRowFirst for libFDX framebuffer readback.
         */
        public static Image rgba8(int width, int height, ByteBuffer bytes, boolean bottomRowFirst) {
            if (width <= 0 || height <= 0 || (long) width * height > Integer.MAX_VALUE / 4
                    || bytes.remaining() != width * height * 4)
                throw new IllegalArgumentException("RGBA8 size does not match " + width + "x" + height);
            ByteBuffer data = bytes.slice();
            return new Image(width, height, (x, y) -> {
                int offset = ((bottomRowFirst ? height - 1 - y : y) * width + x) * 4;
                return (data.get(offset + 3) & 255) << 24 | (data.get(offset) & 255) << 16
                        | (data.get(offset + 1) & 255) << 8 | (data.get(offset + 2) & 255);
            });
        }

    }

    /**
     * Inclusive allowances. A pixel differs if any compared channel exceeds channelDelta.
     * An unexpected black pixel has all RGB channels at most 8 where the reference has a
     * channel above 32. Its budget applies independently, even with a loose channel tolerance.
     * Use the same alpha convention on both sides when compareAlpha is enabled.
     */
    public record Tolerance(int channelDelta, int differentPixels, int unexpectedBlackPixels, boolean compareAlpha) {
        public static final Tolerance EXACT = new Tolerance(0, 0, 0, true);

        public Tolerance {
            if (channelDelta < 0 || channelDelta > 255 || differentPixels < 0 || unexpectedBlackPixels < 0)
                throw new IllegalArgumentException("Invalid visual tolerance");
        }

    }

    /** Counts before applying pixel budgets. The first affected coordinate is (-1,-1) for a clean frame. */
    public record Result(boolean matched, int differentPixels, int unexpectedBlackPixels,
            int maxChannelDelta, int firstX, int firstY) {
        public String summary() {
            return "different=" + differentPixels + " unexpectedBlack=" + unexpectedBlackPixels
                    + " maxDelta=" + maxChannelDelta + (firstX < 0 ? "" : " first=" + firstX + "," + firstY);
        }

    }

    /** Compares without generating a difference image. */
    public static Result compare(Image expected, Image actual, Tolerance tolerance) {
        return compare(expected, actual, tolerance, null);
    }

    /**
     * Checks every pixel. Missing inputs and mismatched dimensions are errors.
     * The optional difference sink marks changes red and unexpected black magenta
     * against a dim grayscale copy of the reference.
     */
    public static Result compare(Image expected, Image actual, Tolerance tolerance, Difference difference) {
        Objects.requireNonNull(tolerance, "tolerance");
        if (expected.width != actual.width || expected.height != actual.height)
            throw new IllegalArgumentException("Expected " + expected.width + "x" + expected.height
                    + " but captured " + actual.width + "x" + actual.height);
        int changed = 0, black = 0, maximum = 0, firstX = -1, firstY = -1;
        for (int y = 0; y < actual.height; y++) {
            for (int x = 0; x < actual.width; x++) {
                int a = expected.pixels.argb(x, y), b = actual.pixels.argb(x, y);
                int delta = Math.max(channelDelta(a, b, 16), Math.max(channelDelta(a, b, 8), channelDelta(a, b, 0)));
                if (tolerance.compareAlpha) delta = Math.max(delta, channelDelta(a, b, 24));
                maximum = Math.max(maximum, delta);
                boolean different = delta > tolerance.channelDelta;
                boolean lost = brightest(b) <= 8 && brightest(a) > 32;
                if (different) changed++;
                if (lost) black++;
                if (firstX < 0 && (different || lost)) {
                    firstX = x;
                    firstY = y;
                }
                if (difference != null) {
                    int gray = ((54 * ((a >>> 16) & 255) + 183 * ((a >>> 8) & 255) + 19 * (a & 255)) >>> 10) * 0x010101;
                    difference.set(x, y, lost ? 0xffff00ff : different ? 0xffff0000 : 0xff000000 | gray);
                }
            }
        }
        return new Result(changed <= tolerance.differentPixels && black <= tolerance.unexpectedBlackPixels,
                changed, black, maximum, firstX, firstY);
    }

    private static int channelDelta(int a, int b, int shift) {
        return Math.abs(((a >>> shift) & 255) - ((b >>> shift) & 255));
    }

    private static int brightest(int argb) {
        return Math.max((argb >>> 16) & 255, Math.max((argb >>> 8) & 255, argb & 255));
    }

}
