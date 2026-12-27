package io.github.libfdx.samples.g2d.platformer;

import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.audio.Audio;
import io.github.libfdx.audio.Sound;
import io.github.libfdx.audio.mixer.AudioBus;
import io.github.libfdx.audio.mixer.AudioMixer;
import io.github.libfdx.audio.music.Music;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.logging.Logger;

/** Owns the mixer. The manager owns sound effects and the level sessions own their tracks. */
final class PlatformerAudio implements Disposable {
    private static final double FADE_SECONDS = .6;

    private enum Effect {
        JUMP("jump"), COIN("coin"), UI("ui"), HURT("hurt"), STEP("step"), BELL("bell");

        final String path;

        Effect(String name) {
            path = "audio/" + name + ".wav";
        }

    }

    private final AudioMixer mixer;
    private final Sound[] sounds = new Sound[Effect.values().length];
    private Music playing;
    private Music outgoing;
    private double fadeRemaining;
    private double footsteps;
    private boolean reportedFailure;
    private boolean disposed;

    final boolean streamsMusic;
    boolean ready;
    Throwable failure;

    PlatformerAudio(Audio audio, int volume) {
        streamsMusic = audio != null && audio.maxMusicStreams() > 0;
        mixer = audio == null ? null : new AudioMixer(audio).busGain(AudioBus.MUSIC, .55f);
        ready = audio == null;
        volume(volume);
    }

    void loadEffects(AssetManager assets) {
        if (ready) return;
        for (Effect effect : Effect.values()) {
            if (failure != null) assets.unload(effect.path);
            assets.load(effect.path, Sound.class);
        }
        failure = null;
        assets.whenReady(() -> {
            for (Effect effect : Effect.values()) {
                sounds[effect.ordinal()] = assets.get(effect.path, Sound.class);
            }
            ready = true;
        }, error -> failure = error);
    }

    void volume(int volume) {
        if (mixer != null) mixer.masterGain(volume / 10f);
    }

    void menuClick() {
        play(Effect.UI, .4f, 1);
    }

    void effects(PlatformerGame game, int events, double step) {
        if (mixer == null) return;
        if ((events & PlatformerGame.JUMP) != 0) play(Effect.JUMP, .7f, 1);
        if ((events & PlatformerGame.COIN) != 0) play(Effect.COIN, .65f, 1);
        if ((events & PlatformerGame.TURN) != 0) {
            ClockworkGate gate = game.gate();
            play(gate.bells() ? Effect.BELL : Effect.UI, .8f, .82f + .22f * gate.lastDial());
        }
        if ((events & PlatformerGame.STOMP) != 0) play(Effect.STEP, .95f, 1);
        if ((events & PlatformerGame.HURT) != 0) play(Effect.HURT, .8f, 1);
        if ((events & PlatformerGame.COMPLETE) != 0) play(Effect.COIN, .8f, 1);

        if (game.playerOnGround() && Math.abs(game.playerVelocityX()) > .001 && !game.gameOver() && !game.completed()) {
            footsteps += step;
            if (footsteps >= .23) {
                footsteps -= .23;
                play(Effect.STEP, .16f, 1);
            }
        } else {
            footsteps = 0;
        }
    }

    private void play(Effect effect, float gain, float pitch) {
        if (mixer == null || !ready) return;
        AudioBus bus = effect == Effect.UI ? AudioBus.UI : AudioBus.SFX;
        mixer.play(bus, sounds[effect.ordinal()], gain, pitch, 0, false);
    }

    void switchTo(Music next) {
        footsteps = 0;
        if (next == playing) return;
        try {
            mixer.music(next.looping(true), .55f);
            if (playing != null && playing.failure() == null) {
                mixer.crossfade(playing, next, FADE_SECONDS);
                outgoing = playing;
                fadeRemaining = FADE_SECONDS;
            } else {
                next.play();
            }
        } catch (RuntimeException error) {
            mixer.remove(next);
            throw error;
        }
        playing = next;
        reportedFailure = false;
    }

    void update(double delta, Logger logger) {
        if (mixer == null) return;
        mixer.update(delta);
        if (outgoing != null && (fadeRemaining -= delta) <= 0) finishFade();
        if (playing != null && playing.failure() != null && !reportedFailure) {
            reportedFailure = true;
            logger.warn("Platformer music failed: " + playing.failure().getMessage());
        }
    }

    boolean fading() {
        return outgoing != null;
    }

    void finishFade() {
        if (outgoing == null) return;
        if (fadeRemaining > 0) mixer.update(fadeRemaining);
        mixer.remove(outgoing);
        outgoing = null;
    }

    void pause() {
        if (playing != null && playing.failure() == null) playing.pause();
        if (outgoing != null && outgoing.failure() == null) outgoing.pause();
    }

    void resume() {
        if (playing != null && playing.failure() == null) playing.play();
        if (outgoing != null && outgoing.failure() == null) outgoing.play();
    }

    void detachMusic() {
        if (outgoing != null) mixer.remove(outgoing);
        if (playing != null) mixer.remove(playing);
        outgoing = playing = null;
        footsteps = 0;
    }

    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        if (mixer != null) mixer.dispose();
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

}
