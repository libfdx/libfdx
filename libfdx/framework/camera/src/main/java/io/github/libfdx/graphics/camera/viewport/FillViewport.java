package io.github.libfdx.graphics.camera.viewport;

/** Crops the design about its center to cover the target at uniform scale. */
public final class FillViewport implements ViewportStrategy {
    private final float width, height;

    public FillViewport(float width, float height) {
        ViewportLayout.checkSize(width, height);
        this.width = width;
        this.height = height;
    }

    @Override
    public void update(ViewportLayout layout, int displayWidth, int displayHeight, int targetWidth, int targetHeight) {
        // Crop the camera's world so the GPU rectangle stays inside the attachment.
        double aspect = (double) targetWidth / targetHeight;
        double w = width, h = height;
        if (aspect > w / h) h = w / aspect;
        else w = h * aspect;
        layout.set((float) w, (float) h, 0, 0, targetWidth, targetHeight)
                .center(width * .5f, height * .5f).referenceHeight(height);
    }

    @Override
    public Viewport.Style style() {
        return Viewport.Style.FILL;
    }

}
