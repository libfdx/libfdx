package io.github.libfdx.tests.utils.assetdemo;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.tests.utils.shared.GraphicsParityTest;

/** Keeps test timing, the optional worker and capture checks out of each loading example. */
public abstract class AssetExample extends GraphicsParityTest {
    protected final AssetExecutor executor;
    protected AssetManager assets;
    protected DelayedFiles files;
    protected long frame;
    protected float seconds;

    /** Each launcher transfers ownership of its optional preparation executor. */
    protected AssetExample(long exitAfterFrames, AssetExecutor executor) {
        super(exitAfterFrames);
        this.executor = executor;
    }

    @Override
    public final void create(Fdx fdx) {
        initialize(fdx, getClass().getSimpleName());
        files = new DelayedFiles(fdx.files());
        load(files.withDelays(fdx));
        markCreated();
    }

    protected abstract void load(Fdx fdx);

    @Override
    public final void render() {
        seconds += Math.max(0, Math.min(.1f, application.deltaTime()));
        draw(framebufferWidth(), framebufferHeight());
        frame++;
        finishFrame();
    }

    protected abstract void draw(int width, int height);

    @Override
    protected abstract boolean readyForCapture();

    protected abstract void closeScene();

    @Override
    public final void dispose() {
        try {
            if (requiresCompletion() && !readyForCapture()) {
                throw new FdxException(getClass().getSimpleName() + " ended before all checks finished");
            }
        } finally {
            try {
                closeScene();
            } finally {
                try {
                    dispose(assets);
                } finally {
                    dispose(executor);
                }
            }
        }
        verifyDisposed();
    }

}
