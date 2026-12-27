package io.github.libfdx.tests.utils.assetscopetest;

import io.github.libfdx.assets.AssetBatch;
import io.github.libfdx.assets.AssetLease;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.assets.AssetScope;
import io.github.libfdx.assets.AssetStatus;
import io.github.libfdx.assets.loaders.image.ImageData;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.input.Input;
import io.github.libfdx.input.InputAdapter;
import io.github.libfdx.input.Key;
import io.github.libfdx.input.event.KeyEvent;
import io.github.libfdx.tests.utils.assetdemo.Card;
import io.github.libfdx.tests.utils.assetdemo.CardLoader;
import io.github.libfdx.tests.utils.assetdemo.Cargo;

import java.util.Arrays;

/** Records the leases only to check their identities and disposal after each transition. */
public final class ScopeChecks extends InputAdapter {
    private final AssetLease<?>[] first = new AssetLease<?>[Cargo.COUNT];
    private final AssetLease<?>[] second = new AssetLease<?>[Cargo.COUNT];
    private final Card[] cards = new Card[Cargo.COUNT];
    private final AssetManager assets;
    private final Input input;
    private final boolean automatic;
    private boolean requested;
    private long nextFrame = -1;
    private BitmapFont font;

    public ScopeChecks(Input input, AssetManager assets, boolean automatic) {
        this.input = input;
        this.assets = assets;
        this.automatic = automatic;
        input.addProcessor(this);
        assets.load(CardLoader.LOGO, TextureRegion.class);
    }

    public void track(int index, AssetLease<Card> a, AssetLease<Card> b) {
        first[index] = a;
        second[index] = b;
    }

    public void cancelExtraRequest() {
        AssetScope cancelled = assets.createScope();
        AssetBatch pending = cancelled.createBatch();
        AssetLease<Card> lease = pending.load("0", Card.class, card -> staleCallback());
        pending.whenReady(this::staleCallback, failure -> staleCallback());
        cancelled.dispose();
        if (!lease.isDisposed() || !lease.future().isFailed()) throw new FdxException("Pending request survived cancellation");
    }

    private void staleCallback() {
        throw new FdxException("A cancelled level received an asset callback");
    }

    public boolean started() {
        return nextFrame >= 0;
    }

    public void start(long frame) {
        nextFrame = frame + 1;
    }

    @Override
    public boolean keyDown(KeyEvent event) {
        if (event.key() != Key.SPACE) return false;
        if (started()) requested = true;
        return true;
    }

    public boolean advance(long frame) {
        if (!started() || (automatic ? frame < nextFrame : !requested)) return false;
        requested = false;
        nextFrame = frame + 24;
        return true;
    }

    public void verifyShared() {
        for (int i = 0; i < Cargo.COUNT; i++) {
            if (first[i].asset() != second[i].asset()) throw new FdxException("Duplicate parent asset");
        }
    }

    public void verifySurvivors() {
        assets.unload(CardLoader.LOGO);
        for (int i = 0; i < Cargo.COUNT; i++) {
            Card card = (Card)second[i].asset();
            if (!first[i].isDisposed() || card == null || card.isDisposed() || card.logo().texture().isDisposed()) {
                throw new FdxException("Closing the first level invalidated the second");
            }
        }
    }

    public void rememberResources() {
        font = assets.get(CardLoader.FONT, BitmapFont.class);
        for (int i = 0; i < cards.length; i++) cards[i] = (Card)second[i].asset();
    }

    public void verifyReleased() {
        for (int i = 0; i < cards.length; i++) {
            if (second[i].status() != AssetStatus.UNLOADED || second[i].asset() != null || !cards[i].isDisposed()) {
                throw new FdxException("Closing the second level leaked a card");
            }
        }
        if (!cards[0].logo().texture().isDisposed() || assets.find(CardLoader.LOGO, Texture.class) != null) {
            throw new FdxException("Final level release leaked the shared logo");
        }
        if (!font.isDisposed() || assets.find(CardLoader.FONT, BitmapFont.class) != null
                || assets.find(Cargo.PAGE, ImageData.class) != null) {
            throw new FdxException("Final level release leaked the deferred font");
        }
        Arrays.fill(first, null);
        Arrays.fill(second, null);
        Arrays.fill(cards, null);
        font = null;
    }

    public void detach() {
        input.removeProcessor(this);
    }

}
