package io.github.libfdx.assets;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.loaders.BinaryAssetLoader;
import io.github.libfdx.assets.loaders.JsonAssetLoader;
import io.github.libfdx.audio.Audio;
import io.github.libfdx.audio.loaders.AudioAssetLoaders;
import io.github.libfdx.audio.music.MusicBuffering;
import io.github.libfdx.graphics.g2d.asset.G2DAssetLoaders;

import java.util.Objects;

/**
 * Standard game asset setup. Each call creates an independent manager for the main graphics
 * context. Register extensions such as Tiled or G3D and any overrides before the first load.
 * For complete control over registration use {@link DefaultAssetManager} directly.
 */
public final class Assets {
    private Assets() {
    }

    /**
     * Creates a manager on the application thread with cooperative preparation and automatic
     * platform image preparation where available. Equivalent to {@code create(fdx, null)}.
     * @param fdx live application services
     * @return a new manager owned by the application
     */
    public static AssetManager create(Fdx fdx) {
        return create(fdx, null);
    }

    /**
     * Registers binary, JSON and G2D loaders including image, atlas, texture, region and font
     * support. A live audio service enables PCM and sound. Streamed music additionally requires
     * a positive stream count and uses {@link MusicBuffering#DEFAULT}. No files are read here.
     * Call on the application thread and dispose the manager before its borrowed services
     * and executor. Each manager has its own cache and loader registrations.
     * @param fdx live application services
     * @param executor optional borrowed preparation and music executor, or null for cooperative work
     * @return a new manager owned by the application
     */
    public static AssetManager create(Fdx fdx, AssetExecutor executor) {
        Objects.requireNonNull(fdx, "fdx");
        AssetManager assets = new DefaultAssetManager(fdx.files(), executor);
        BinaryAssetLoader.register(assets);
        JsonAssetLoader.register(assets);
        G2DAssetLoaders.register(assets, fdx.graphics().main());

        Audio audio = fdx.audio();
        if (audio != null && !audio.isDisposed()) {
            AudioAssetLoaders.register(assets, audio);
            if (audio.maxMusicStreams() > 0) {
                AudioAssetLoaders.registerMusic(assets, audio, MusicBuffering.DEFAULT, executor);
            }
        }
        return assets;
    }

}
