package io.github.libfdx.graphics.camera.viewport;

/** Scales the world with logical display pixels independently of framebuffer density. */
public final class ScreenViewport implements ViewportStrategy {
    private final float unitsPerPixel;

    /** Maps one world unit to one logical pixel. */
    public ScreenViewport() {
        this(1);
    }

    public ScreenViewport(float unitsPerPixel) {
        ViewportLayout.checkSize(unitsPerPixel, unitsPerPixel);
        this.unitsPerPixel = unitsPerPixel;
    }

    @Override
    public void update(ViewportLayout layout, int displayWidth, int displayHeight, int targetWidth, int targetHeight) {
        layout.set(displayWidth * unitsPerPixel, displayHeight * unitsPerPixel, 0, 0, targetWidth, targetHeight);
    }

    @Override
    public Viewport.Style style() {
        return Viewport.Style.SCREEN;
    }

}
