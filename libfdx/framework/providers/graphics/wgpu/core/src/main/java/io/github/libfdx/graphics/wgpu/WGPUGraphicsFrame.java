package io.github.libfdx.graphics.wgpu;

import io.github.libfdx.core.ProviderId;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.pass.CommandEncoder;
import io.github.libfdx.graphics.target.FrameBuffer;
import io.github.libfdx.graphics.texture.TextureView;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

/**
 * Represents a WGPU graphics frame.
 *
 * @author xpenatan
 */
final class WGPUGraphicsFrame implements GraphicsFrame {
    private final WGPUContext context;
    private final CommandEncoder commandEncoder;
    private final FrameBuffer frameBuffer;
    private final TextureView colorAttachment;

    WGPUGraphicsFrame(WGPUContext context, CommandEncoder commandEncoder, FrameBuffer frameBuffer,
            TextureView colorAttachment) {
        this.context = context;
        this.commandEncoder = commandEncoder;
        this.frameBuffer = frameBuffer;
        this.colorAttachment = colorAttachment;
    }

    /**
     * Returns the command encoder.
     *
     * @return the command encoder
     */
    @Override
    public CommandEncoder commandEncoder() {
        return commandEncoder;
    }

    @Override
    public boolean supportsOffscreenReadback() {
        return true;
    }

    @Override
    public ByteBuffer readOffscreenRgba8(int width, int height, Consumer<TextureView> record) {
        return context.readOffscreenRgba8(width, height, record);
    }

    @Override
    public boolean supportsAsyncOffscreenReadback() {
        return context.supportsAsyncOffscreenReadback();
    }

    @Override
    public FdxFuture<ByteBuffer> readOffscreenRgba8Async(int width, int height, Consumer<TextureView> record) {
        return context.readOffscreenRgba8Async(width, height, record);
    }

    /**
     * Returns the frame buffer.
     *
     * @return the frame buffer
     */
    @Override
    public FrameBuffer frameBuffer() {
        return frameBuffer;
    }

    /**
     * Returns the color attachment.
     *
     * @return the color attachment
     */
    @Override
    public TextureView colorAttachment() {
        return colorAttachment;
    }

    /**
     * Returns the width.
     *
     * @return the width
     */
    @Override
    public int width() {
        return context.width();
    }

    /**
     * Returns the height.
     *
     * @return the height
     */
    @Override
    public int height() {
        return context.height();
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
