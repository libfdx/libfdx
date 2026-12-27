package io.github.libfdx.tests;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.AssetBatch;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.AssetScope;
import io.github.libfdx.assets.Assets;
import io.github.libfdx.tests.utils.assetdemo.AssetExample;
import io.github.libfdx.tests.utils.assetdemo.Card;
import io.github.libfdx.tests.utils.assetdemo.CardLoader;
import io.github.libfdx.tests.utils.assetdemo.Cargo;
import io.github.libfdx.tests.utils.assetdependencytest.FailedDependency;

/** Load custom cards. Their loader declares the logo, font and final GPU work. */
public final class AssetDependencyTest extends AssetExample {
    private AssetScope scene;
    private Cargo cargo;
    private boolean verifyCards;
    private FailedDependency failure;

    public AssetDependencyTest(long exitAfterFrames) {
        this(exitAfterFrames, null);
    }

    public AssetDependencyTest(long exitAfterFrames, AssetExecutor executor) {
        super(exitAfterFrames, executor);
    }

    @Override
    protected void load(Fdx fdx) {
        assets = Assets.create(fdx, executor);
        CardLoader loader = new CardLoader(graphics);
        assets.registerLoader(Card.class, loader);
        cargo = new Cargo(fdx, files, assets, loader, requiresCompletion());

        scene = assets.createScope();
        AssetBatch cards = scene.createBatch();
        for (int index = 0; index < Cargo.COUNT; index++) {
            cards.load(Integer.toString(index), Card.class, cargo::receive);
        }
        cards.whenReady(() -> verifyCards = true);

        if (requiresCompletion()) failure = new FailedDependency(scene);
    }

    @Override
    protected void draw(int width, int height) {
        cargo.update(frame, seconds);
        cargo.drawUploads(width, height, seconds);
        if (verifyCards) {
            cargo.verify(executor != null);
            verifyCards = false;
        }
    }

    @Override
    protected boolean readyForCapture() {
        return cargo.ready() && (failure == null || failure.reported());
    }

    @Override
    protected void closeScene() {
        dispose(cargo);
        dispose(scene);
    }

}
