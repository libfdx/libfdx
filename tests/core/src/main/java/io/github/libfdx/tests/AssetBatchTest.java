package io.github.libfdx.tests;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.AssetBatch;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.AssetScope;
import io.github.libfdx.assets.Assets;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.tests.utils.assetbatchtest.BatchChecks;
import io.github.libfdx.tests.utils.assetdemo.AssetExample;
import io.github.libfdx.tests.utils.assetdemo.LoadingScreen;

/** One scene owns both groups. Each group can update the screen independently. */
public final class AssetBatchTest extends AssetExample {
    private static final String LOGO = "fdx_logo_dark.png";
    private AssetScope scene;
    private AssetBatch artwork;
    private AssetBatch menu;
    private LoadingScreen screen;
    private BatchChecks checks;

    public AssetBatchTest(long exitAfterFrames) {
        this(exitAfterFrames, null);
    }

    public AssetBatchTest(long exitAfterFrames, AssetExecutor executor) {
        super(exitAfterFrames, executor);
    }

    @Override
    protected void load(Fdx fdx) {
        screen = new LoadingScreen(fdx, files, requiresCompletion());
        assets = Assets.create(fdx, executor);
        scene = assets.createScope();

        artwork = scene.createBatch();
        artwork.load(LOGO, TextureRegion.class);
        artwork.whenReady(() -> screen.showLogo(scene.get(LOGO, TextureRegion.class)));

        menu = scene.createBatch();
        menu.load(LoadingScreen.FONT, BitmapFont.class);
        menu.whenReady(() -> screen.showMenu(scene.get(LoadingScreen.FONT, BitmapFont.class)));

        if (requiresCompletion()) checks = new BatchChecks(scene, files);
    }

    @Override
    protected void draw(int width, int height) {
        assets.update(4, 1_000_000L);
        screen.progress(artwork.progress(), menu.progress());
        screen.draw(width, height, seconds);
        if (checks != null) checks.verify(artwork, menu);
    }

    @Override
    protected boolean readyForCapture() {
        return screen.menuVisible() && (checks == null || checks.completed());
    }

    @Override
    protected void closeScene() {
        dispose(screen);
        dispose(scene);
    }

}
