package io.github.libfdx.tiled.g2d;

import io.github.libfdx.assets.*;
import io.github.libfdx.collections.array.Array;
import io.github.libfdx.collections.map.ObjectMap;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.TextureLoadOptions;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.tiled.TileAtlas;
import io.github.libfdx.tiled.TiledMap;
import io.github.libfdx.tiled.layer.GroupLayer;
import io.github.libfdx.tiled.layer.ImageLayer;
import io.github.libfdx.tiled.layer.MapLayer;

/** Binds a loaded Tiled map to borrowed G2D textures managed by the same asset manager. */
public final class TiledMapAssetLoader implements AssetLoader<TiledMapAsset> {
    private static final String TEXTURE_OPTIONS = "tiled.texture";

    private TiledMapAssetLoader() {
    }

    /** Register alongside TiledMapLoader and G2DAssetLoaders before loading renderable maps. */
    public static void register(AssetLoaderRegistry assets) {
        assets.registerLoader(TiledMapAsset.class, new TiledMapAssetLoader());
    }

    /** Requests the same sampling settings for every image used by this map. */
    public static AssetDescriptor<TiledMapAsset> descriptor(String path, TextureLoadOptions options) {
        if (options == null) throw new IllegalArgumentException("Texture settings are required");
        if (options.equals(TextureLoadOptions.DEFAULT)) return AssetDescriptor.of(path, TiledMapAsset.class);
        ObjectMap<String, Object> settings = new ObjectMap<>(1);
        settings.put(TEXTURE_OPTIONS, options);
        return AssetDescriptor.of(path, TiledMapAsset.class, settings.view());
    }

    @Override
    public Class<TiledMapAsset> type() { return TiledMapAsset.class; }

    @Override
    public FdxFuture<TiledMapAsset> load(AssetLoadContext context, AssetDescriptor<TiledMapAsset> descriptor) {
        FdxFuture<TiledMapAsset> result = FdxFuture.pending();
        Object setting = descriptor.options().get(TEXTURE_OPTIONS);
        if (setting != null && !(setting instanceof TextureLoadOptions)) {
            throw new IllegalArgumentException("Invalid Tiled texture options");
        }
        TextureLoadOptions options = setting == null ? TextureLoadOptions.DEFAULT : (TextureLoadOptions)setting;
        context.dependency(AssetDescriptor.of(descriptor.path(), TiledMap.class)).onSuccess(map -> {
            try {
                ObjectMap<String, FdxFuture<Texture>> textures = new ObjectMap<>();
                for (int i = 0; i < map.atlasCount(); i++) {
                    TileAtlas atlas = map.atlas(i);
                    if (atlas.isImageCollection()) {
                        for (int tile = 0; tile < atlas.tileCount(); tile++) {
                            request(context, options, textures, atlas.imagePath(atlas.localId(tile)));
                        }
                    } else { request(context, options, textures, atlas.imagePath()); }
                }
                Array<ImageLayer> imageLayers=new Array<>(0);
                for(int i=0;i<map.mapLayerCount();i++) collectImages(map.mapLayer(i),imageLayers);
                for(int i=0;i<imageLayers.size();i++) {
                    request(context, options, textures, imageLayers.get(i).imagePath());
                }
                context.completeOnUpdate(() -> {
                    TileSet tiles = new TileSet();
                    for(int i=0;i<imageLayers.size();i++) {
                        ImageLayer layer=imageLayers.get(i); Texture texture=textures.get(layer.imagePath()).get();
                        if(layer.imageWidth()!=0 && (texture.width()!=layer.imageWidth() || texture.height()!=layer.imageHeight())) {
                            throw new FdxException(descriptor.path()+": image size disagrees with layer "+layer.id()+" "+layer.imagePath());
                        }
                        tiles.imageRegion(layer.imagePath(),new TextureRegion(texture));
                    }
                    for (int i = 0; i < map.atlasCount(); i++) {
                        TileAtlas atlas = map.atlas(i);
                        for (int tile = 0; tile < atlas.tileCount(); tile++) {
                            int local = atlas.localId(tile);
                            Texture texture = textures.get(atlas.imagePath(local)).get();
                            if (texture.width() != atlas.imageWidth(local) || texture.height() != atlas.imageHeight(local)) {
                                throw new FdxException(descriptor.path() + ": image size disagrees with tileset "
                                        + atlas.name() + " tile " + local + " " + atlas.imagePath(local));
                            }
                            tiles.atlasRegion(map.firstId(i) + local, new TextureRegion(texture, atlas.sourceX(local),
                                    atlas.sourceY(local), atlas.regionWidth(local), atlas.regionHeight(local)), atlas.offsetX(), atlas.offsetY());
                        }
                        for (int tile = 0; tile < atlas.tileCount(); tile++) {
                            int local = atlas.localId(tile);
                            if (atlas.animation(local) != null) {
                                tiles.animation(map.firstId(i) + local, atlas.animation(local), map.firstId(i));
                            }
                        }
                    }
                    return new TiledMapAsset(map, tiles);
                }).onSuccess(result::complete).onFailure(result::completeExceptionally);
            } catch (RuntimeException | Error failure) { result.completeExceptionally(failure); }
        }).onFailure(result::completeExceptionally);
        return result;
    }

    private static void request(AssetLoadContext context, TextureLoadOptions options,
            ObjectMap<String, FdxFuture<Texture>> textures, String path) {
        if (!textures.containsKey(path)) { textures.put(path, context.dependency(options.descriptor(path, Texture.class))); }
    }

    private static void collectImages(MapLayer layer,Array<ImageLayer> images) {
        if(layer instanceof ImageLayer image) images.add(image);
        else if(layer instanceof GroupLayer group) for(int i=0;i<group.layerCount();i++) collectImages(group.layer(i),images);
    }

}
