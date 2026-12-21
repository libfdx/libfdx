package io.github.libfdx.samples.starter;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.Application;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.assets.loaders.image.ImageAssetLoader;
import io.github.libfdx.assets.loaders.image.ImageData;
import io.github.libfdx.display.Display;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.g2d.Batch2D;
import io.github.libfdx.graphics.g2d.sprite.SpriteBatch;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;
/**
 * Clears the main display and draws the bundled libFDX logo.
 *
 * <p>This class contains the complete portable application. Platform modules
 * only choose a backend and graphics provider before starting it.</p>
 *
 * @author xpenatan
 */
public final class StarterProjectApplication extends ApplicationAdapter {
    private static final String LOGO_ASSET = "fdx_logo_dark.png";
    private static final float MAX_LOGO_WIDTH = 1.35f;
    private static final float MAX_LOGO_HEIGHT = 1.00f;

    private final long exitAfterFrames;
    private Application application;
    private Display display;
    private Batch2D batch;
    private Texture logo;
    private long renderedFrames;

    /**
     * Creates an application that runs until the platform requests an exit.
     */
    public StarterProjectApplication() {
        this(0L);
    }

    /**
     * Creates an application with an optional bounded lifetime for smoke tests.
     *
     * @param exitAfterFrames frames to render before exiting, or zero to keep running
     */
    public StarterProjectApplication(long exitAfterFrames) {
        this.exitAfterFrames = exitAfterFrames;
    }

    /**
     * Loads the logo and creates portable rendering resources.
     *
     * @param fdx the backend-owned libFDX runtime root
     */
    @Override
    public void create(Fdx fdx) {
        application = fdx.app();
        display = fdx.displays().main();
        GraphicsContext graphics = fdx.graphics().main();

        ImageData image = ImageAssetLoader.decode(
                LOGO_ASSET, fdx.files().internal(LOGO_ASSET).readBytes().get());
        logo = graphics.device().createTexture(
                TextureDescriptor.rgba8(LOGO_ASSET, image.width(), image.height()));
        graphics.device().writeTexture(logo, image.rgba());
        batch = new SpriteBatch(graphics);
    }

    /**
     * Clears the screen and draws the logo centered at its original aspect ratio.
     */
    @Override
    public void render() {
        float height = logoHeight();
        float width = logoWidth(height);

        batch.begin(LoadOp.clear(0.035f, 0.047f, 0.075f, 1.0f));
        batch.draw(logo, -width * 0.5f, -height * 0.5f, width, height);
        batch.end();

        renderedFrames++;
        if (exitAfterFrames > 0L && renderedFrames >= exitAfterFrames) {
            application.requestExit();
        }
    }

    /**
     * Releases the resources owned by the portable application.
     */
    @Override
    public void dispose() {
        if (batch != null) {
            batch.dispose();
            batch = null;
        }
        if (logo != null) {
            logo.dispose();
            logo = null;
        }
    }

    private float logoWidth(float height) {
        float width = height * textureAspect() / displayAspect();
        return Math.min(width, MAX_LOGO_WIDTH);
    }

    private float logoHeight() {
        float widthAtMaximumHeight =
                MAX_LOGO_HEIGHT * textureAspect() / displayAspect();
        if (widthAtMaximumHeight <= MAX_LOGO_WIDTH) {
            return MAX_LOGO_HEIGHT;
        }
        return MAX_LOGO_WIDTH * displayAspect() / textureAspect();
    }

    private float textureAspect() {
        return logo.width() / (float) logo.height();
    }

    private float displayAspect() {
        int width = display.framebufferWidth() > 0
                ? display.framebufferWidth()
                : display.width();
        int height = display.framebufferHeight() > 0
                ? display.framebufferHeight()
                : display.height();
        if (width <= 0 || height <= 0) {
            return 4.0f / 3.0f;
        }
        return width / (float) height;
    }

}
