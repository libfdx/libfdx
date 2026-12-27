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
import io.github.libfdx.tests.utils.assetscopetest.ScopeChecks;

/** Two levels share the same cards. Press Space to close each level in turn. */
public final class AssetScopeTest extends AssetExample {
    private AssetScope previous;
    private AssetScope current;
    private Cargo cargo;
    private ScopeChecks checks;
    private boolean previousReady;
    private boolean currentReady;

    public AssetScopeTest(long exitAfterFrames) {
        this(exitAfterFrames, null);
    }

    public AssetScopeTest(long exitAfterFrames, AssetExecutor executor) {
        super(exitAfterFrames, executor);
    }

    @Override
    protected void load(Fdx fdx) {
        assets = Assets.create(fdx, executor);
        CardLoader loader = new CardLoader(graphics);
        assets.registerLoader(Card.class, loader);
        cargo = new Cargo(fdx, files, assets, loader, requiresCompletion());
        checks = new ScopeChecks(fdx.input(), assets, requiresCompletion());

        previous = assets.createScope();
        current = assets.createScope();
        AssetBatch first = previous.createBatch();
        AssetBatch second = current.createBatch();
        for (int index = 0; index < Cargo.COUNT; index++) {
            String path = Integer.toString(index);
            var previousCard = first.load(path, Card.class);
            var currentCard = second.load(path, Card.class, cargo::receive);
            checks.track(index, previousCard, currentCard);
        }
        first.whenReady(() -> previousReady = true);
        second.whenReady(() -> currentReady = true);
        checks.cancelExtraRequest();
    }

    @Override
    protected void draw(int width, int height) {
        cargo.update(frame, seconds);
        if (checks.advance(frame)) closeNextLevel();
        cargo.drawLevels(width, height, seconds, previous, current);
        if (previousReady && currentReady && !checks.started()) {
            cargo.verify(executor != null);
            checks.start(frame);
        }
    }

    private void closeNextLevel() {
        if (!previous.isDisposed()) {
            checks.verifyShared();
            previous.dispose();
            checks.verifySurvivors();
        } else if (!current.isDisposed()) {
            checks.rememberResources();
            current.dispose();
            checks.verifyReleased();
        }
    }

    @Override
    protected boolean readyForCapture() {
        return cargo.ready() && (!requiresCompletion() || current.isDisposed());
    }

    @Override
    protected void closeScene() {
        if (checks != null) checks.detach();
        dispose(cargo);
        dispose(previous);
        dispose(current);
    }

}
