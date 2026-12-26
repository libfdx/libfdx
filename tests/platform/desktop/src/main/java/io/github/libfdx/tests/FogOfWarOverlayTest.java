package io.github.libfdx.tests;

import io.github.libfdx.Fdx;
import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.gl.DesktopOpenGLProvider;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.g2d.effect.FogOfWarRenderer2D;
import io.github.libfdx.graphics.g3d.effect.FogOfWarRenderer3D;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.tests.utils.shared.FramebufferCapture;
import io.github.libfdx.tests.utils.shared.GraphicsParityTest;

import java.nio.ByteBuffer;

/** Draws the 2D overlay on the left and a world-space fog plane on the right. */
public final class FogOfWarOverlayTest extends GraphicsParityTest {
    private final Camera camera = new Camera().projection(CameraProjection.ORTHOGRAPHIC)
            .position(0, 2, 0).direction(0, -1, 0).up(0, 0, -1)
            .viewport(2, 2).nearFar(0.1f, 10).update();
    private final LoadOp background = LoadOp.clear(1, 1, 1, 1);
    private FogOfWarRenderer2D left;
    private FogOfWarRenderer3D right;
    private boolean checked;

    private FogOfWarOverlayTest() {
        super(3);
    }

    public static void main(String[] args) {
        DesktopApplicationConfig config = new DesktopApplicationConfig()
                .size(320, 320).visible(false).graphics(new DesktopOpenGLProvider());
        new DesktopApplicationBackend().start(config, new FogOfWarOverlayTest());
    }

    @Override
    public void create(Fdx fdx) {
        initialize(fdx, "FogOfWarOverlayTest");
        left = new FogOfWarRenderer2D(graphics).color(0, 0, 0, 1)
                .light(-0.5f, 0, 0.35f, 0.1f);
        right = new FogOfWarRenderer3D(graphics).color(0, 0, 0, 1)
                .light(0.5f, 0, 0, 0.35f, 0.1f);
        markCreated();
    }

    @Override
    public void render() {
        left.begin(background);
        left.draw(-1, -1, 1, 2);
        left.end();
        right.begin();
        right.draw(camera, 0, -1, 1, 2, 0);
        right.end();

        // A GL readback ends the frame. Leave the later capture to GraphicsParityTest.
        if (!checked) {
            ByteBuffer pixels = FramebufferCapture.readPixelsRgba8(graphics);
            checkReveal(pixels, framebufferWidth() / 4, "2D");
            checkReveal(pixels, 3 * framebufferWidth() / 4, "3D");
            checked = true;
        }
        finishFrame();
    }

    private void checkReveal(ByteBuffer pixels, int x, String dimension) {
        int stride = framebufferWidth() * 4;
        int center = pixels.get((framebufferHeight() / 2) * stride + x * 4) & 255;
        int edge = pixels.get((framebufferHeight() / 8) * stride + x * 4) & 255;
        if (center < 250 || edge > 5) {
            throw new AssertionError(dimension + " fog expected a white center and black edge, got "
                    + center + " and " + edge);
        }
    }

    @Override
    public void dispose() {
        dispose(right);
        dispose(left);
        verifyDisposed();
    }

}
