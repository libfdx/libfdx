package io.github.libfdx.graphics.g3d.asset;

import io.github.libfdx.assets.AssetLoadContext;
import io.github.libfdx.assets.AssetLoader;
import io.github.libfdx.assets.AssetLoaderRegistry;
import io.github.libfdx.assets.loaders.BinaryAssetLoader;
import io.github.libfdx.assets.loaders.image.ImageAssetLoader;
import io.github.libfdx.assets.loaders.image.ImageData;
import io.github.libfdx.assets.loaders.image.ImageDecoder;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.g3d.lighting.ImageBasedLighting3D;
import io.github.libfdx.graphics.g3d.model.Model;
import io.github.libfdx.graphics.texture.TextureMipmapPreparer;

/**
 * Represents a G3 d asset loaders.
 *
 * @author xpenatan
 */
public final class G3DAssetLoaders {
    private G3DAssetLoaders() {
    }

    /**
     * Registers standard model, image, buffer and lighting loaders. Initial mesh uploads use
     * bounded byte ranges on supporting providers, with whole-buffer writes as a compatibility
     * fallback. A model is published only after every upload completes. Default image and glTF mipmap
     * preparation uses manager-owned platform strategies (a shared worker on web).
     * Geometry accessor decoding, validation and mesh interleaving run as bounded CPU preparation;
     * graphics finalization yields between
     * textures, nodes and primitives under the asset manager's update budget. A single graphics
     * upload cannot be interrupted and may exceed that cooperative budget.
     *
     * @param assets the assets
     * @param graphics the graphics context
     */
    public static void register(AssetLoaderRegistry assets, GraphicsContext graphics) {
        if (assets == null || graphics == null) throw new FdxException("AssetLoaderRegistry and GraphicsContext are required");
        ImageAssetLoader.register(assets);
        BinaryAssetLoader.register(assets);
        assets.registerLoader(Model.class, new GltfModelLoader(graphics));
        assets.registerLoader(ImageBasedLighting3D.class, new ImageBasedLightingAssetLoader(graphics));
    }

    /** Web compilation binds this hook to the same manager-owned worker as image decoding. */
    static TextureMipmapPreparer defaultMipmaps(AssetLoadContext context) {
        return null;
    }

    /** Overrides platform defaults with borrowed CPU strategies; null mipmaps uses the loading executor.
     * The application must keep strategies alive until its asset manager is disposed. */
    public static void register(AssetLoaderRegistry assets, GraphicsContext graphics, ImageDecoder decoder,
            TextureMipmapPreparer mipmaps) {
        if (assets == null) {
            throw new FdxException("AssetLoaderRegistry cannot be null");
        }
        if (graphics == null) {
            throw new FdxException("GraphicsContext cannot be null");
        }
        assets.registerLoader(ImageData.class, new ImageAssetLoader(decoder));
        BinaryAssetLoader.register(assets);
        assets.registerLoader(Model.class, new GltfModelLoader(graphics, decoder, mipmaps));
        assets.registerLoader(ImageBasedLighting3D.class, new ImageBasedLightingAssetLoader(graphics));
    }

    /**
     * Creates the standard glTF/GLB model loader without registering it.
     *
     * <p>This is useful for asset managers that dispatch between a default
     * loader and more-specific suffix loaders. Register BinaryAssetLoader and
     * ImageAssetLoader in that manager for external buffer/image dependencies.</p>
     *
     * @param graphics the graphics context used for model uploads
     * @return the standard model loader
     */
    public static AssetLoader<Model> modelLoader(GraphicsContext graphics) {
        if (graphics == null) {
            throw new FdxException("GraphicsContext cannot be null");
        }
        return new GltfModelLoader(graphics);
    }

    /**
     * Creates a glTF/GLB loader with optional CPU attribute retention for mesh editing/LOD generation.
     * Retention increases CPU memory use; ordinary loaders keep their existing memory policy.
     * Register the ordinary loaders first, then replace the Model loader with this one when editing.
     */
    public static AssetLoader<Model> modelLoader(GraphicsContext graphics, boolean retainEditingSource) {
        if (graphics == null) throw new FdxException("GraphicsContext cannot be null");
        return new GltfModelLoader(graphics, retainEditingSource);
    }
}
