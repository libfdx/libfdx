package io.github.libfdx.tests;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.Assets;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.tests.utils.assetdemo.AssetExample;
import io.github.libfdx.tests.utils.assetdemo.LoadingScreen;

/** Show the logo as soon as it arrives. Open the menu once the whole request is ready. */
public final class AssetLoadingTest extends AssetExample {
    private LoadingScreen screen;

    public AssetLoadingTest(long exitAfterFrames) {
        this(exitAfterFrames, null);
    }

    public AssetLoadingTest(long exitAfterFrames, AssetExecutor executor) {
        super(exitAfterFrames, executor);
    }

    @Override
    protected void load(Fdx fdx) {
        screen = new LoadingScreen(fdx, files, requiresCompletion());
        assets = Assets.create(fdx, executor);

        assets.load("fdx_logo_dark.png", TextureRegion.class, screen::showLogo);
        assets.load(LoadingScreen.FONT, BitmapFont.class);
        assets.whenReady(() -> screen.showMenu(assets.get(LoadingScreen.FONT, BitmapFont.class)));
    }

    @Override
    protected void draw(int width, int height) {
        assets.update(4, 1_000_000L);
        screen.draw(width, height, seconds);
    }

    @Override
    protected boolean readyForCapture() {
        return screen.menuVisible();
    }

    @Override
    protected void closeScene() {
        dispose(screen);
    }

}
