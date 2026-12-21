package io.github.libfdx.graphics;

import io.github.libfdx.core.ProviderHandle;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.graphics.pass.CommandEncoder;
import io.github.libfdx.graphics.pipeline.RenderPassCompatibility;
import io.github.libfdx.graphics.target.FrameBuffer;
import io.github.libfdx.graphics.texture.TextureView;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

/**
 * Defines the contract for graphics frame implementations.
 *
 * @author xpenatan
 */
public interface GraphicsFrame extends ProviderHandle {
    /**
     * Returns the command encoder.
     *
     * @return the command encoder
     */
    CommandEncoder commandEncoder();

    /**
     * Returns the frame buffer.
     *
     * @return the frame buffer
     */
    FrameBuffer frameBuffer();

    /**
     * Returns the color attachment.
     *
     * @return the color attachment
     */
    TextureView colorAttachment();

    /**
     * Returns the width.
     *
     * @return the width
     */
    int width();

    /**
     * Returns the height.
     *
     * @return the height
     */
    int height();

    /** Whether the provider can record and read a small offscreen pass at the end of this frame. */
    default boolean supportsOffscreenReadback() {
        return false;
    }

    /**
     * Records into a temporary single-sample RGBA8_UNORM color target and reads it back.
     * Intended for occasional checks during loading. Readback synchronizes with the GPU.
     * Call on the render thread with all passes ended. The callback runs immediately and
     * must use this frame's encoder, clear and store the target and end its passes. The
     * view and texture are borrowed only during the callback. Do not retain or dispose them.
     * Successful readback consumes this frame, including any previously recorded presentation.
     *
     * @param width positive target width
     * @param height positive target height
     * @param record records drawing commands into the borrowed target
     * @return an owned, tightly packed RGBA8 snapshot at position zero, bottom row first
     * @throws UnsupportedOperationException if {@link #supportsOffscreenReadback()} is false
     */
    default ByteBuffer readOffscreenRgba8(int width, int height, Consumer<TextureView> record) {
        throw new UnsupportedOperationException("Offscreen frame readback is unavailable");
    }

    /** Whether small offscreen checks can be submitted without waiting for the GPU. */
    default boolean supportsAsyncOffscreenReadback() {
        return false;
    }

    /**
     * Records and consumes the frame as in {@link #readOffscreenRgba8}, without waiting for
     * the copy to finish. Call last on the render thread, with all passes ended. The recorder
     * runs immediately and borrows the target only for the duration of the call. Recording
     * and submission failures throw here. The provider completes the future on the application
     * thread, exceptionally if mapping fails or the context closes before delivery.
     *
     * @param width positive target width
     * @param height positive target height
     * @param record records drawing commands into the borrowed RGBA8_UNORM target
     * @return future of an owned, tightly packed RGBA8 snapshot at position zero, bottom row first
     * @throws UnsupportedOperationException if {@link #supportsAsyncOffscreenReadback()} is false
     */
    default FdxFuture<ByteBuffer> readOffscreenRgba8Async(int width, int height, Consumer<TextureView> record) {
        throw new UnsupportedOperationException("Asynchronous offscreen frame readback is unavailable");
    }

    /**
     * Returns exact compatibility metadata for the frame's render target.
     *
     * @return render-pass compatibility
     */
    default RenderPassCompatibility compatibility() {
        return frameBuffer().compatibility();
    }
}
