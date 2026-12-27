package io.github.libfdx.samples.g2d.platformer;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.Application;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.application.FixedStepClock;
import io.github.libfdx.assets.AssetExecutor;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.assets.Assets;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.logging.Logger;
import io.github.libfdx.display.Display;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.atlas.SpriteAtlas;
import io.github.libfdx.graphics.g2d.sprite.SpriteBatch;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.input.Input;
import io.github.libfdx.input.InputRouter;
import io.github.libfdx.samples.g2d.platformer.input.BackendPlatformerInput;
import io.github.libfdx.samples.g2d.platformer.input.PlatformerMenuInput;
import io.github.libfdx.samples.g2d.platformer.render.AuthoredPlatformerRenderer;
import io.github.libfdx.samples.g2d.platformer.render.PlatformerFramebufferCapture;
import io.github.libfdx.samples.g2d.platformer.render.PlatformerHud;
import io.github.libfdx.samples.g2d.platformer.render.PlatformerHud.Screen;
import io.github.libfdx.tiled.TiledMapLoader;
import io.github.libfdx.ui.UiRoot;
import io.github.libfdx.ui.UiToolkit;

import static io.github.libfdx.samples.g2d.platformer.input.PlatformerMenuInput.*;

/** The title screen and effects live for the whole game. Each visit to a trail owns a LevelSession. */
public final class PlatformerApplication extends ApplicationAdapter {
    private static final String MENU_SKY = "levels/art/meadow-sky.jpg";

    private final FixedStepClock simulationClock = new FixedStepClock(1.0 / 60, 8);
    private final PlatformerView view = new PlatformerView();
    private final PlatformerHud hud = new PlatformerHud();
    private final InputRouter router = new InputRouter();
    private final long exitAfterFrames;
    private final AssetExecutor executor;

    private Application application;
    private GraphicsContext graphics;
    private Display display;
    private Input input;
    private Logger logger;
    private AssetManager assets;
    private PlatformerAudio audio;
    private BackendPlatformerInput controls;
    private PlatformerMenuInput menu;
    private SpriteBatch sprites;
    private UiRoot ui;
    private AuthoredPlatformerRenderer renderer;

    private LevelSession pending;
    private LevelSession current;
    private LevelSession retiring;
    private boolean menuArtFailed;
    private boolean systemPaused;
    private boolean disposed;
    private double elapsed, arrival;
    private int previousVolume = 7;
    private int loadedLevels;

    private String capturePath;
    private long captureAt, renderedFrames;
    private boolean captured;

    public PlatformerApplication() {
        this(0, null);
    }

    public PlatformerApplication(long exitAfterFrames) {
        this(exitAfterFrames, null);
    }

    /** Transfers ownership of an optional executor, closed after the asset manager. */
    public PlatformerApplication(long exitAfterFrames, AssetExecutor executor) {
        this.exitAfterFrames = exitAfterFrames;
        this.executor = executor;
    }

    @Override
    public void create(Fdx fdx) {
        if (fdx == null) throw new IllegalArgumentException("fdx required");
        try {
            application = fdx.app();
            graphics = fdx.graphics().main();
            display = fdx.displays().main();
            input = fdx.input();
            logger = fdx.logger();

            assets = Assets.create(fdx, executor);
            TiledMapLoader.register(assets);
            PlatformerLevelAsset.register(assets);

            audio = new PlatformerAudio(fdx.audio(), hud.volume.get());
            createInterface(fdx);
            audio.loadEffects(assets);
            loadMenuArtwork();
            enterScreen(Screen.TITLE);

            capturePath = System.getProperty("libfdx.sample.capture", "");
            captureAt = Long.parseLong(System.getProperty("libfdx.sample.captureFrame", "120"));
            logger.info("Platformer created: " + graphics.providerId().value()
                    + ", budget 4 tasks / 1 ms, audio=" + hud.audioAvailable.get());
        } catch (RuntimeException | Error failure) {
            try {
                dispose();
            } catch (RuntimeException | Error cleanup) {
                if (failure != cleanup) failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    private void createInterface(Fdx fdx) {
        sprites = new SpriteBatch(graphics);
        renderer = new AuthoredPlatformerRenderer(sprites, view);
        menu = new PlatformerMenuInput(input, fdx.audio(), logger);
        router.add(menu);
        controls = new BackendPlatformerInput(input, router);
        ui = new UiToolkit(fdx.files()).root(display, graphics).autoUiScale(false).input(input, router);
        router.add(menu.shortcuts());
        input.addProcessor(router);
        hud.audioAvailable.set(fdx.audio() != null);
        ui.setContent(scope -> hud.build(scope, menu, controls));
    }

    /** Start optional requests after the sound wait so they can appear independently. */
    private void loadMenuArtwork() {
        assets.onError(error -> {
            menuArtFailed = true;
            logger.warn("Platformer title artwork unavailable: " + error.getMessage());
        });
        assets.load(MENU_SKY, TextureRegion.class, hud.panorama::set);
        assets.load(PlatformerLevelAsset.SHARED_ATLAS, SpriteAtlas.class,
                atlas -> hud.emblem.set(atlas.find("actors/gear").region()));
    }

    private void requestLevel(Trail trail) {
        if (pending != null) pending.dispose();
        if (retiring != null) {
            audio.finishFade();
            releaseRetiring();
        }
        if (menuArtFailed || audio.failure != null) retrySharedAssets();

        pending = new LevelSession(assets, trail, audio.streamsMusic);
        hud.loadingTrail.set(trail);
        hud.canReplay.set(current != null);
        enterScreen(Screen.LOADING);
    }

    private void retrySharedAssets() {
        // Release failed cache entries and keep optional artwork outside the next sound wait.
        hud.panorama.set(null);
        hud.emblem.set(null);
        assets.unload(MENU_SKY);
        assets.unload(PlatformerLevelAsset.SHARED_ATLAS);
        menuArtFailed = false;
        if (audio.failure != null) audio.loadEffects(assets);
        loadMenuArtwork();
    }

    private void updateLoading() {
        assets.update(4, 1_000_000L);
        if (pending == null) return;

        pending.prepare(controls);
        if (pending.failure != null) {
            failLevel(pending.failure);
        } else if (audio.failure != null) {
            failLevel(audio.failure);
        } else if (pending.ready() && audio.ready && !systemPaused) {
            startLevel();
        } else {
            hud.loadingStage.set(pending.stage());
        }
    }

    private void startLevel() {
        try {
            audio.switchTo(pending.music);
        } catch (RuntimeException failure) {
            failLevel(failure);
            return;
        }
        renderer.detachLevel();
        retiring = current;
        current = pending;
        pending = null;
        if (!audio.fading()) releaseRetiring();

        hud.trail.set(current.trail);
        beginPlay();
        loadedLevels++;
        logger.info("Platformer level ready: " + current.trail.title + ", solids=" + current.game.solidCount()
                + ", coins=" + current.game.coinTotal() + ", loadedLevels=" + loadedLevels);
    }

    private void failLevel(Throwable failure) {
        logger.warn("Platformer level load failed: " + pending.trail.mapPath() + ": " + failure.getMessage());
        pending.dispose();
        pending = null;
        enterScreen(Screen.FAILED);
    }

    private void releaseRetiring() {
        if (retiring == null) return;
        retiring.dispose();
        retiring = null;
    }

    @Override
    public void render() {
        if (disposed || application == null) return;
        GraphicsFrame frame = graphics.currentFrame();
        view.update(display.width(), display.height(), frame.width(), frame.height());
        hud.layout(ui, view);
        commands(menu.consumeCommands());
        updateLoading();

        double delta = Math.max(0, Math.min(.1, application.deltaTime()));
        boolean running = hud.screen.get() == Screen.PLAYING && !systemPaused;
        controls.enabled(running);
        controls.update(display.width(), display.height());
        if (running) simulate();
        if (!systemPaused) updatePresentation(delta);

        PlatformerGame game = current == null ? null : current.game;
        hud.game(game);
        renderer.render(frame, current == null ? null : current.world, game, elapsed, arrival);
        ui.update((float) delta);
        ui.render();
        finishFrame(frame);
    }

    private void simulate() {
        PlatformerGame game = current.game;
        int steps = simulationClock.advance(Math.max(0, application.deltaTime()));
        double step = simulationClock.stepSeconds();
        for (int i = 0; i < steps; i++) {
            game.update((float) step);
            elapsed += step;
            int events = game.consumeEvents();
            audio.effects(game, events, step);
            renderer.effects(game, events);
            if (game.gameOver() || game.completed()) {
                if (game.completed()) logger.info("Platformer trail complete");
                arrival = 0;
                renderer.clearEffects();
                enterScreen(game.completed() ? Screen.ARRIVING : Screen.LOST);
                break;
            }
        }
    }

    private void updatePresentation(double delta) {
        Screen screen = hud.screen.get();
        if (screen == Screen.ARRIVING || screen == Screen.CLEAR) {
            arrival += delta;
            if (screen == Screen.ARRIVING && arrival >= 1.25) enterScreen(Screen.CLEAR);
        }
        if (withMusic(screen)) {
            audio.update(delta, logger);
            if (!audio.fading()) releaseRetiring();
        }
    }

    private static boolean withMusic(Screen screen) {
        return screen == Screen.PLAYING || screen == Screen.ARRIVING
                || screen == Screen.CLEAR || screen == Screen.LOADING;
    }

    private void enterScreen(Screen screen) {
        hud.screen.set(screen);
        controls.enabled(false);
        if (screen == Screen.PLAYING && !systemPaused) simulationClock.resume();
        else simulationClock.pause();
        if (!systemPaused && withMusic(screen)) audio.resume();
        else audio.pause();
    }

    private void beginPlay() {
        arrival = elapsed = 0;
        simulationClock.reset();
        enterScreen(Screen.PLAYING);
    }

    private void restart(boolean fromCheckpoint) {
        if (fromCheckpoint) current.game.retry();
        else current.game.restart();
        current.game.consumeEvents();
        renderer.clearEffects();
        beginPlay();
    }

    private void mainMenu() {
        enterScreen(Screen.TITLE);
        renderer.detachLevel();
        audio.detachMusic();
        releaseRetiring();
        if (pending != null) pending.dispose();
        if (current != null) current.dispose();
        pending = current = null;
    }

    private void commands(int commands) {
        if (commands == 0 || systemPaused) return;
        Screen screen = hud.screen.get();
        if (screen == Screen.LOADING) {
            if ((commands & (MAIN_MENU | PAUSE)) != 0) mainMenu();
            return;
        }
        if (screen == Screen.ARRIVING || (commands == NEXT && screen != Screen.CLEAR)) return;
        if ((commands & QUIETER) != 0) volume(hud.volume.get() - 1);
        if ((commands & LOUDER) != 0) volume(hud.volume.get() + 1);
        if ((commands & MUTE) != 0) {
            if (hud.volume.get() == 0) {
                volume(previousVolume);
            } else {
                previousVolume = hud.volume.get();
                volume(0);
            }
        }

        if ((commands & MAIN_MENU) != 0) {
            mainMenu();
        } else if ((commands & (OPTIONS | HELP)) != 0 && (screen == Screen.TITLE || screen == Screen.PAUSED)) {
            hud.menuParent = screen;
            enterScreen((commands & OPTIONS) != 0 ? Screen.OPTIONS : Screen.HELP);
        } else if (screen == Screen.OPTIONS || screen == Screen.HELP) {
            if ((commands & (BACK | PAUSE)) != 0) enterScreen(hud.menuParent);
        } else if (screen == Screen.TITLE) {
            if ((commands & CONFIRM) != 0) requestLevel(Trail.RAVINE);
        } else if (screen == Screen.FAILED) {
            if ((commands & (CONFIRM | RESTART)) != 0) requestLevel(hud.loadingTrail.get());
            else if (current != null && (commands & PAUSE) != 0) restart(false);
        } else if ((commands & RESTART) != 0) {
            restart(false);
        } else if (screen == Screen.CLEAR && (commands & (CONFIRM | NEXT)) != 0) {
            requestLevel(current.trail.next());
        } else if ((commands & CONFIRM) != 0) {
            switch (screen) {
                case PAUSED -> enterScreen(Screen.PLAYING);
                case LOST -> restart(true);
                default -> { return; }
            }
        } else if ((commands & PAUSE) != 0) {
            if (screen == Screen.PLAYING) enterScreen(Screen.PAUSED);
            else if (screen == Screen.PAUSED) enterScreen(Screen.PLAYING);
        }
        audio.menuClick();
    }

    private void volume(int value) {
        hud.volume.set(Math.max(0, Math.min(10, value)));
        audio.volume(hud.volume.get());
        logger.info("Platformer volume=" + hud.volume.get());
    }

    @Override
    public void pause() {
        systemPaused = true;
        simulationClock.pause();
        if (controls != null) controls.enabled(false);
        if (menu != null) menu.enabled(false);
        if (audio != null) audio.pause();
    }

    @Override
    public void resume() {
        systemPaused = false;
        if (menu != null) menu.enabled(true);
        if (hud.screen.get() == Screen.PLAYING) simulationClock.resume();
        if (audio != null && withMusic(hud.screen.get())) audio.resume();
    }

    private void finishFrame(GraphicsFrame frame) {
        renderedFrames++;
        if (!captured && !capturePath.isEmpty() && renderedFrames >= captureAt
                && (current != null || (hud.screen.get() == Screen.TITLE
                && hud.panorama.get() != null && hud.emblem.get() != null))) {
            try {
                PlatformerFramebufferCapture.writePpm(capturePath, frame.width(), frame.height(),
                        frame.frameBuffer().readPixelsRgba8());
                captured = true;
                logger.info("Platformer captured framebuffer to " + capturePath);
            } catch (Exception failure) {
                throw new FdxException("Could not capture platformer framebuffer", failure);
            }
        }
        if (exitAfterFrames > 0 && renderedFrames >= exitAfterFrames) application.requestExit();
    }

    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        Throwable failure = null;
        if (input != null) input.removeProcessor(router);
        failure = close(ui, failure);
        failure = close(menu, failure);
        failure = close(controls, failure);
        failure = close(audio, failure);
        renderer = null;
        failure = close(sprites, failure);

        SpriteAtlas actors = current == null ? null : current.world.sharedAtlas();
        Texture actorPage = current == null ? null : current.world.actors()[0].texture();
        int underruns = current == null || current.music == null ? 0 : current.music.underruns();
        failure = close(pending, failure);
        failure = close(retiring, failure);
        failure = close(current, failure);
        failure = close(assets, failure);
        failure = close(executor, failure);
        if (exitAfterFrames > 0 && renderedFrames > 0) {
            TextureRegion sky = hud.panorama.get();
            if (sky == null || !sky.texture().isDisposed() || (actors != null && (!actors.isDisposed() || !actorPage.isDisposed()))) {
                failure = append(failure, new FdxException("Platformer finite run did not load/release artwork"));
            }
        }
        if (capturePath != null && !capturePath.isEmpty() && !captured) {
            failure = append(failure, new FdxException("Platformer did not capture " + capturePath));
        }
        if (logger != null) logger.info("Platformer disposed: levels=" + loadedLevels + ", last music underruns=" + underruns);
        pending = current = retiring = null;
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error fatal) throw fatal;
    }

    private static Throwable close(Disposable value, Throwable failure) {
        if (value != null) {
            try {
                value.dispose();
            } catch (RuntimeException | Error next) {
                failure = append(failure, next);
            }
        }
        return failure;
    }

    private static Throwable append(Throwable first, Throwable next) {
        if (first == null) return next;
        if (first != next) first.addSuppressed(next);
        return first;
    }

}
