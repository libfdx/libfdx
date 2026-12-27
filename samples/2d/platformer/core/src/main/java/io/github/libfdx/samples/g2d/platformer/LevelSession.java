package io.github.libfdx.samples.g2d.platformer;

import io.github.libfdx.assets.AssetBatch;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.assets.AssetScope;
import io.github.libfdx.audio.music.Music;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.samples.g2d.platformer.input.PlatformerInput;

/** One attempt to play a trail. Its world and soundtrack can finish in either order. */
final class LevelSession implements Disposable {
    private final AssetScope assets;
    private final boolean withMusic;
    private PlatformerLevel.Preparation preparation;

    final Trail trail;
    PlatformerLevelAsset world;
    PlatformerGame game;
    Music music;
    Throwable failure;

    LevelSession(AssetManager manager, Trail trail, boolean withMusic) {
        this.trail = trail;
        this.withMusic = withMusic;
        assets = manager.createScope();
        try {
            loadWorld();
            if (withMusic) loadSoundtrack();
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    private void loadWorld() {
        AssetBatch scenery = assets.createBatch();
        scenery.load(trail.mapPath(), PlatformerLevelAsset.class);
        scenery.whenReady(() -> world = assets.get(trail.mapPath(), PlatformerLevelAsset.class), this::fail);
    }

    private void loadSoundtrack() {
        AssetBatch soundtrack = assets.createBatch();
        soundtrack.load(trail.musicPath(), Music.class);
        soundtrack.whenReady(() -> music = assets.get(trail.musicPath(), Music.class), this::fail);
    }

    private void fail(Throwable error) {
        if (failure == null) failure = error;
    }

    /** Build one layer per frame, even while the music stream is still opening. */
    void prepare(PlatformerInput controls) {
        if (world == null || game != null || failure != null) return;
        try {
            if (preparation == null) preparation = new PlatformerLevel.Preparation(controls, world.map());
            if (preparation.advance()) {
                game = preparation.game;
                preparation = null;
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    boolean ready() {
        return failure == null && game != null && (!withMusic || music != null);
    }

    String stage() {
        if (world == null) return "Loading scenery…";
        if (game == null) return "Preparing trail…";
        if (withMusic && music == null) return "Opening music…";
        return "Loading sounds…";
    }

    @Override
    public void dispose() {
        preparation = null;
        game = null;
        world = null;
        music = null;
        assets.dispose();
    }

    @Override
    public boolean isDisposed() {
        return assets.isDisposed();
    }

}
