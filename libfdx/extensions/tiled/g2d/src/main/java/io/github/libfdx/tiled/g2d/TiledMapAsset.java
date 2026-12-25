package io.github.libfdx.tiled.g2d;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.tiled.TiledMap;

/**
 * Renderable bindings for a borrowed Tiled map and borrowed managed textures.
 * The manager owns this binding; callers release their asset lease/scope.
 * Disposing a binding never disposes its dependency resources.
 */
public final class TiledMapAsset implements Disposable {
    private final TiledMap map;
    private final TileSet tiles;
    private boolean disposed;

    TiledMapAsset(TiledMap map, TileSet tiles) {
        this.map = map;
        this.tiles = tiles;
    }

    /** Returns the shared Tiled data borrowed for the asset lease's lifetime. */
    public TiledMap map() {
        check();
        return map;
    }

    /** Returns the borrowed texture bindings and animation clock shared by this asset's users. */
    public TileSet tiles() {
        check();
        return tiles;
    }

    @Override
    public void dispose() {
        if (!disposed) {
            disposed = true;
            tiles.clear();
        }
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    private void check() {
        if (disposed) throw new FdxException("TiledMapAsset is disposed");
    }

}
