package io.github.libfdx.tests.utils.assetdemo;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.g2d.sprite.SpriteBatch;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.tests.utils.shared.ShowcaseFont;
import io.github.libfdx.tests.utils.shared.ShowcaseHud;

/** The same set of cards can appear in one or two bays, depending on the lesson. */
final class CargoScene implements Disposable {
    private final GraphicsContext graphics;
    private final ShowcaseFont font;
    private final ShowcaseHud hud;
    private final SpriteBatch sprites;
    private final RenderPassDescriptor screen = new RenderPassDescriptor().label("ASSET LOADING CARGO BAYS")
            .colorLoadOp(LoadOp.clear(.025f, .035f, .055f, 1)).colorStoreOp(StoreOp.store());
    private final String[] progress = new String[25];
    private boolean disposed;

    CargoScene(Fdx fdx, AssetManager assets) {
        this.graphics = fdx.graphics().main();
        font = new ShowcaseFont(assets.createScope(), false);
        hud = new ShowcaseHud(fdx);
        sprites = new SpriteBatch(graphics);
        for (int i = 0; i <= 24; i++) progress[i] = i + " / 24 CARGO ASSETS READY";
    }

    boolean hasFont() {
        return hud.hasFont();
    }

    void draw(int width, int height, Card[] cards, int loaded, boolean twoLevels,
                     boolean firstClosed, boolean allClosed, float time, boolean automatic) {
        hud.font(font.poll());
        float scale = Math.min(width / 960f, height / 640f);
        float left = (width - 960 * scale) / 2, top = (height - 640 * scale) / 2;
        GraphicsFrame frame = graphics.currentFrame();
        RenderPass pass = frame.commandEncoder().beginRenderPass(screen.colorAttachment(frame.colorAttachment()));
        hud.begin(pass, width, height, scale, left, top);
        hud.text(twoLevels ? "03   /   SHARED ASSET SCOPES" : "04   /   CUSTOM ASSET DEPENDENCIES",
                28, 24, 2, .88f, .95f, 1);
        hud.text(twoLevels ? "TWO LEVELS SHARE 24 CARGO ASSETS. EACH CRATE USES THE SAME LOGO TEXTURE."
                : "EACH CARD OWNS ITS TILE. ALL 24 CARDS BORROW THE SAME LOGO AND FONT.",
                28, 62, 1.2f, .61f, .73f, .83f);
        hud.text(!twoLevels ? loaded == 24 ? "ALL CARDS READY" : "PREPARING CARDS"
                : allClosed ? "03 / ALL RESOURCES RELEASED" : firstClosed ? "02 / BAY A CLOSED - BAY B STILL OWNS THE CARGO"
                : loaded == 24 ? "01 / READY - BOTH BAYS SHARE THE SAME ASSETS" : "01 / LOADING CARGO", 28, 106, 1.4f, .35f, .89f, .73f);
        int bays = twoLevels ? 2 : 1;
        for (int bay = 0; bay < bays; bay++) {
            float x = 28 + bay * 466;
            boolean closed = bay == 0 ? firstClosed : allClosed;
            hud.panel(x, 148, 438, 302, .065f, .10f, .15f, 1);
            hud.text(!twoLevels ? "GPU UPLOADS" : bay == 0 ? "BAY A / FIRST LEVEL" : "BAY B / SECOND LEVEL",
                    x + 18, 164, 1.4f, .83f, .90f, .97f);
            hud.text(closed ? "CLOSED / NO OWNERSHIP" : "OPEN / HOLDS 24 ASSET LEASES", x + 18, 191, 1, .51f, .66f, .77f);
            for (int i = 0; i < cards.length; i++) {
                float cx = x + 18 + i % 6 * 68, cy = 228 + i / 6 * 50;
                hud.panel(cx, cy, 60, 40, .12f, .18f, .24f, 1);
            }
            if (closed) hud.text("RELEASED", x + 166, 426, 1, .91f, .66f, .38f);
        }
        if (!twoLevels) {
            hud.panel(494, 148, 438, 302, .065f, .10f, .15f, 1);
            hud.text("CARD LOADER", 512, 164, 1.4f, .83f, .90f, .97f);
            hud.text("1   REQUEST THE SHARED LOGO AND FONT", 512, 235, 1.1f, .61f, .73f, .83f);
            hud.text("2   PREPARE THE TILE PIXELS", 512, 282, 1.1f, .61f, .73f, .83f);
            hud.text("3   WAIT FOR BOTH DEPENDENCIES", 512, 329, 1.1f, .61f, .73f, .83f);
            hud.text("4   UPLOAD ON THE APPLICATION THREAD", 512, 376, 1.1f, .35f, .89f, .73f);
        }
        hud.progress(28, 480, 904, 10, loaded / 24f);
        hud.text(allClosed ? "24 CARGO ASSETS + SHARED TEXTURE DISPOSED / CHECKS PASSED" : progress[loaded], 28, 505, 1.3f, .85f, .94f, .93f);
        hud.text(allClosed ? "THE LAST OWNER CLOSED. THE EMPTY BAYS CONFIRM THAT ASSETS ARE GONE."
                : firstClosed ? "THE LOGO AND CARGO REMAIN VALID UNTIL THE LAST LEVEL CLOSES."
                : "COLORED CRATES APPEAR WHEN GPU UPLOADS FINISH. GRAY SLOTS ARE WAITING.", 28, 537, 1.15f, .62f, .74f, .83f);
        hud.text(!twoLevels ? "A CARD APPEARS ONLY AFTER THE DEPENDENCIES AND GPU UPLOAD ARE READY."
                : automatic ? "AUTOMATIC VALIDATION / TRANSITIONS ADVANCE WITHOUT INPUT"
                : allClosed ? "COMPLETE / RETURN TO THE CHOOSER TO RUN AGAIN"
                : loaded == 24 ? firstClosed ? "SPACE / CLOSE BAY B AND RELEASE ALL CARGO" : "SPACE / CLOSE BAY A AND KEEP BAY B ALIVE"
                : "LOADING IS PACED FOR THIS DEMO. THE MOVING SHUTTLE SHOWS RENDERING STAYS LIVE.", 28, 571, 1.15f, .95f, .76f, .38f);
        hud.rect(28 + (time * 110 % 880), 615, 24, 5, .95f, .76f, .38f, 1);
        hud.end();
        sprites.viewport(width, height);
        sprites.begin(pass);
        sprites.color(1, 1, 1, 1);
        for (int bay = 0; bay < bays; bay++) {
            if (bay == 0 ? firstClosed : allClosed) continue;
            for (int i = 0; i < cards.length; i++) {
                Card card = cards[i];
                if (card == null) continue;
                float x = 46 + bay * 466 + i % 6 * 68, y = 228 + i / 6 * 50;
                float nx = (left + x * scale) * 2 / width - 1;
                float ny = 1 - (top + (y + 40) * scale) * 2 / height;
                sprites.draw(card.tile(), nx, ny, 120 * scale / width, 80 * scale / height);
                sprites.draw(card.logo(), nx + 8 * scale / width, ny + 20 * scale / height,
                        104 * scale / width, 40 * scale / height);
            }
        }
        sprites.end();
        pass.end();
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        sprites.dispose();
        hud.dispose();
        font.dispose();
    }

}
