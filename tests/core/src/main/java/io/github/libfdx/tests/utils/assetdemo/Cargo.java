package io.github.libfdx.tests.utils.assetdemo;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.assets.AssetScope;
import io.github.libfdx.assets.DefaultAssetManager;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.logging.Logger;
import io.github.libfdx.graphics.texture.Texture;

/** Timing probes shared by the custom-loader and overlapping-level examples. */
public final class Cargo implements Disposable {
    public static final int COUNT = 24;
    public static final String PAGE = "deferred-image/gray.png";
    private static final int TASK_BUDGET = 3;
    private static final long TIME_BUDGET = 1_000_000L;

    private final Card[] cards = new Card[COUNT];
    private final CardLoader loader;
    private final AssetManager assets;
    private final DelayedFiles.Read image;
    private final DelayedFiles.Read font;
    private final DelayedFiles.Read fontPage;
    private final Logger logger;
    private final CargoScene scene;
    private final boolean automatic;
    private int loaded;
    private boolean complete;
    private int finalizationFrames;
    private int maxSteps;
    private int overruns;
    private long maxStepNanos;
    private long maxUpdateNanos;
    private long maxFrameNanos;
    private long loadingFrameNanos;
    private int loadingFrames;
    private long started;

    public Cargo(Fdx fdx, DelayedFiles files, AssetManager assets, CardLoader loader, boolean automatic) {
        this.assets = assets;
        this.loader = loader;
        this.automatic = automatic;
        this.logger = fdx.logger();
        image = files.hold(CardLoader.LOGO);
        font = files.hold(CardLoader.FONT);
        fontPage = files.hold(PAGE);
        scene = new CargoScene(fdx, assets);
    }

    public void receive(Card card) {
        loader.requireApplicationThread();
        if (cards[card.index()] != null) throw new FdxException("Duplicate card assignment");
        cards[card.index()] = card;
        loaded++;
    }

    public void update(long frame, float seconds) {
        started = System.nanoTime();
        if (automatic ? frame >= 12 : seconds >= 1.5f) image.release();
        if (automatic ? frame >= 18 : seconds >= 1.8f) font.release();
        if (automatic ? frame >= 24 : seconds >= 2.1f) fontPage.release();
        int before = loader.finalized;
        assets.update(TASK_BUDGET, TIME_BUDGET);
        if (complete) return;
        if (loader.finalized > before) finalizationFrames++;
        if (assets instanceof DefaultAssetManager manager) {
            if (manager.lastUpdateTaskCount() > TASK_BUDGET) throw new FdxException("Task budget exceeded");
            maxSteps = Math.max(maxSteps, manager.lastUpdateTaskCount());
            maxStepNanos = Math.max(maxStepNanos, manager.lastUpdateMaxTaskNanos());
            maxUpdateNanos = Math.max(maxUpdateNanos, manager.lastUpdateNanos());
            if (manager.lastUpdateMaxTaskNanos() > TIME_BUDGET) overruns++;
        }
        if (automatic && frame < 24 && (loaded != 0 || loader.finalized != 0)) {
            throw new FdxException("Card published before the shared font page arrived");
        }
    }

    public void drawUploads(int width, int height, float seconds) {
        scene.draw(width, height, cards, loaded, false, false, false, seconds, automatic);
        measureFrame();
    }

    public void drawLevels(int width, int height, float seconds, AssetScope previous, AssetScope current) {
        if (current.isDisposed() && cards[0] != null) java.util.Arrays.fill(cards, null);
        scene.draw(width, height, cards, loaded, true, previous.isDisposed(), current.isDisposed(), seconds, automatic);
        measureFrame();
    }

    private void measureFrame() {
        if (!complete) {
            long elapsed = System.nanoTime() - started;
            maxFrameNanos = Math.max(maxFrameNanos, elapsed);
            loadingFrameNanos += elapsed;
            loadingFrames++;
        }
    }

    public void verify(boolean hasExecutor) {
        loader.requireApplicationThread();
        if (loaded != COUNT || loader.finalized != COUNT || image.count() != 1 || font.count() != 1
                || fontPage.count() != 1 || finalizationFrames <= 1 || hasExecutor && !loader.preparedOnWorker) {
            throw new FdxException("Incomplete load, duplicate I/O, or uploads not spread across frames");
        }
        Texture shared = cards[0].logo().texture();
        for (Card card : cards) {
            if (card.logo().texture() != shared) throw new FdxException("Shared texture was duplicated");
        }
        logger.info("Cargo complete: cards=" + loaded + ", imageReads=" + image.count()
                + ", fontReads=" + font.count() + ", fontPageReads=" + fontPage.count()
                + ", frames=" + loadingFrames + ", finalizationFrames=" + finalizationFrames
                + ", maxSteps=" + maxSteps + ", maxStepNs=" + maxStepNanos + ", maxUpdateNs=" + maxUpdateNanos
                + ", stepOverruns=" + overruns + ", meanRenderNs=" + (loadingFrameNanos / loadingFrames)
                + ", maxRenderNs=" + maxFrameNanos + ", workerPreparation=" + loader.preparedOnWorker);
        complete = true;
    }

    public boolean ready() {
        return complete && scene.hasFont();
    }

    @Override
    public boolean isDisposed() {
        return scene.isDisposed();
    }

    @Override
    public void dispose() {
        scene.dispose();
    }

}
