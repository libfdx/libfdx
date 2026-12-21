package io.github.libfdx.graphics.g2d.asset;

import io.github.libfdx.assets.AssetDescriptor;
import io.github.libfdx.assets.AssetLoadContext;
import io.github.libfdx.assets.AssetLoader;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.texture.Texture;

/**
 * Loads texture region asset data.
 *
 * @author xpenatan
 */
final class TextureRegionAssetLoader implements AssetLoader<TextureRegion> {
    /**
     * Returns the type.
     *
     * @return the type
     */
    @Override
    public Class<TextureRegion> type() {
        return TextureRegion.class;
    }

    /**
     * Loads the requested resource.
     *
     * @param context the context
     * @param descriptor the descriptor
     * @return the created value
     */
    @Override
    public FdxFuture<TextureRegion> load(AssetLoadContext context, AssetDescriptor<TextureRegion> descriptor) {
        FdxFuture<Texture> texture = context.dependency(TextureLoadOptions.from(descriptor).descriptor(descriptor.path(), Texture.class));
        return context.completeOnUpdate(() -> new TextureRegion(texture.get()));
    }
}
