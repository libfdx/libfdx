package io.github.libfdx.graphics.camera.viewport;

/**
 * Computes a viewport's world, camera framing and framebuffer rectangle on the render thread.
 * A {@link Viewport} retains its strategy. The built-in implementations are immutable and may
 * be shared. Custom strategies own their state and should reuse the provided output on each call.
 */
@FunctionalInterface
public interface ViewportStrategy {
    /**
     * Write a complete result using {@link ViewportLayout#set} or {@link ViewportLayout#fit}.
     * The layout is borrowed only during this call. Do not retain it or reenter the viewport.
     * Display dimensions are logical input units. Target dimensions are physical pixels.
     * All four dimensions are positive.
     */
    void update(ViewportLayout layout, int displayWidth, int displayHeight, int targetWidth, int targetHeight);

    /** Describes the strategy for inspection. Layout and camera behavior do not depend on this value. */
    default Viewport.Style style() {
        return Viewport.Style.CUSTOM;
    }

}
