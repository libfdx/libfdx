package io.github.libfdx.tests.utils.assetdemo;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.texture.Texture;

/** Each card owns its tile and borrows its shared logo from the manager. */
public record Card(int index, Texture tile, TextureRegion logo) implements Disposable {
    @Override
    public void dispose() {
        tile.dispose();
    }

    @Override
    public boolean isDisposed() {
        return tile.isDisposed();
    }

}
