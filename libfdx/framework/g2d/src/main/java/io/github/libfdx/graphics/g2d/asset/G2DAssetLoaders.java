package io.github.libfdx.graphics.g2d.asset;

import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.assets.loaders.image.ImageAssetLoader;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.atlas.SpriteAtlas;

/**
 * Represents a G2 d asset loaders.
 *
 * @author xpenatan
 */
public final class G2DAssetLoaders {
    private G2DAssetLoaders() {
    }

    /**
     * Runs the register step.
     *
     * @param assets the assets
     * @param graphics the graphics context
     */
    public static void register(AssetManager assets, GraphicsContext graphics) {
        if (assets == null) {
            throw new FdxException("AssetManager cannot be null");
        }
        if (graphics == null) {
            throw new FdxException("GraphicsContext cannot be null");
        }
        ImageAssetLoader.register(assets);
        io.github.libfdx.assets.loaders.atlas.AtlasDataLoader.register(assets);
        assets.registerLoader(SpriteAtlas.class, new SpriteAtlasLoader());
        assets.registerLoader(io.github.libfdx.graphics.texture.Texture.class, new TextureAssetLoader(graphics));
        assets.registerLoader(TextureRegion.class, new TextureRegionAssetLoader());
        assets.registerLoader(TileMapAsset.class, new TileMapAssetLoader());
        assets.registerLoader(BitmapFont.class, new BitmapFontAssetLoader(graphics));
    }
}
