package io.github.libfdx.tests.utils.assetbatchtest;

import io.github.libfdx.assets.AssetBatch;
import io.github.libfdx.assets.AssetScope;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.tests.utils.assetdemo.DelayedFiles;

/** The visible pair finishes in declaration order. Run a second pair in reverse alongside a failure. */
public final class BatchChecks {
    private final DelayedFiles.Read held;
    private int first;
    private int second;
    private int failed;
    private boolean previewObserved;

    public BatchChecks(AssetScope scene, DelayedFiles files) {
        held = files.hold("fdx.png");
        AssetBatch slow = scene.createBatch();
        slow.load("fdx.png", byte[].class);
        slow.whenReady(() -> first++);

        AssetBatch fast = scene.createBatch();
        fast.load("fdx_logo_dark.png", TextureRegion.class);
        fast.whenReady(() -> second++);

        AssetBatch invalid = scene.createBatch();
        invalid.load("unsupported.invalid", BitmapFont.class);
        invalid.whenReady(() -> {
            throw new FdxException("Invalid font unexpectedly loaded");
        }, failure -> failed++);
    }

    public void verify(AssetBatch artwork, AssetBatch menu) {
        // Only the first preview frame guarantees the font read is still held.
        // A settled menu can reach 100% before the next update delivers its callback.
        if (!previewObserved && artwork.isReady() && menu.isLoading()) {
            if (artwork.progress() != 1 || menu.progress() != 0) {
                throw new FdxException("Batch progress changed with a sibling");
            }
            previewObserved = true;
        }
        if (menu.isReady() && !previewObserved) throw new FdxException("Preview did not appear before the menu");
        if (first > 1 || second > 1 || failed > 1) throw new FdxException("A batch notified more than once");
        if (first != 0 && (second == 0 || failed == 0)) throw new FdxException("Delayed batch finished early");
        if (second == 1 && failed == 1) held.release();
    }

    public boolean completed() {
        return previewObserved && first == 1 && second == 1 && failed == 1;
    }

}
