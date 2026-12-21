package io.github.libfdx.graphics.camera.viewport;

import io.github.libfdx.core.FdxException;

/**
 * Reusable output borrowed by a {@link ViewportStrategy}. Set the world and target rectangle
 * first, then optionally override centering and perspective framing. The viewport validates
 * and copies the result before using it for rendering and logical input.
 */
public final class ViewportLayout {
    float worldWidth, worldHeight, centerX, centerY, perspectiveWidth, referenceHeight;
    int x, y, width, height;

    ViewportLayout() {
    }

    /**
     * Sets the visible world size at zoom one and a bottom-left framebuffer rectangle in pixels.
     * The rectangle must fit inside the target. Resets centering to half the world size and
     * perspective to the rectangle's aspect and the camera's original vertical angle.
     */
    public ViewportLayout set(float worldWidth, float worldHeight, int x, int y, int width, int height) {
        this.worldWidth = worldWidth;
        this.worldHeight = worldHeight;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        centerX = worldWidth * .5f;
        centerY = worldHeight * .5f;
        perspectiveWidth = width;
        referenceHeight = worldHeight;
        return this;
    }

    /** Like {@link #set}, with a centered, uniformly scaled rectangle rounded to physical pixels. */
    public ViewportLayout fit(double worldWidth, double worldHeight, int targetWidth, int targetHeight) {
        double scale = Math.min(targetWidth / worldWidth, targetHeight / worldHeight);
        int w = Math.max(1, (int) Math.round(worldWidth * scale));
        int h = Math.max(1, (int) Math.round(worldHeight * scale));
        return set((float) worldWidth, (float) worldHeight, (targetWidth - w) / 2, (targetHeight - h) / 2, w, h);
    }

    /** Sets the world position used when centering an orthographic camera. */
    public ViewportLayout center(float x, float y) {
        centerX = x;
        centerY = y;
        return this;
    }

    /** Overrides the perspective width-to-height ratio while keeping the actual pixel height. */
    public ViewportLayout perspectiveAspect(float aspect) {
        perspectiveWidth = height * aspect;
        return this;
    }

    /**
     * Sets the positive world height corresponding to the original vertical field of view.
     * {@link Viewport#verticalFieldOfView} adjusts the angle to cover the visible world height.
     */
    public ViewportLayout referenceHeight(float height) {
        referenceHeight = height;
        return this;
    }

    static void checkSize(float width, float height) {
        if (!(width > 0 && height > 0) || !Float.isFinite(width) || !Float.isFinite(height))
            throw new FdxException("Viewport dimensions must be positive and finite");
    }

    void validate(int targetWidth, int targetHeight) {
        if (width < 1 || height < 1 || x < 0 || y < 0 || x > targetWidth - width || y > targetHeight - height)
            throw new FdxException("Expected a nonempty viewport rectangle inside the render target");
        checkSize(worldWidth, worldHeight);
        checkSize(perspectiveWidth, referenceHeight);
        if (!Float.isFinite(centerX) || !Float.isFinite(centerY))
            throw new FdxException("Viewport center must be finite");
    }

}
