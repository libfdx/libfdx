package io.github.libfdx.tests.utils.assetdemo;

import io.github.libfdx.Fdx;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.ui.Ui;
import io.github.libfdx.ui.UiFloatState;
import io.github.libfdx.ui.UiModifier;
import io.github.libfdx.ui.UiRoot;
import io.github.libfdx.ui.UiScope;
import io.github.libfdx.ui.UiToolkit;
import io.github.libfdx.ui.style.UiColor;
import io.github.libfdx.ui.style.UiStyle;
import io.github.libfdx.ui.style.UiTextStyle;
import io.github.libfdx.ui.text.UiFont;
import io.github.libfdx.ui.text.UiTextAlign;

/** A real image and a deliberately slow font. The animation uses frame time throughout. */
public final class LoadingScreen implements Disposable {
    public static final String FONT = "font/freetype/lsans.ttf";
    private static final UiColor TEAL = UiColor.rgba8888(0x58e0c2ff);
    private static final UiColor MUTED = UiColor.rgba8888(0xa5bdd6ff);
    private final GraphicsContext graphics;
    private final DelayedFiles.Read fontRead;
    private final boolean automatic;
    private final UiRoot ui;
    private final UiFloatState artwork = Ui.state(0f);
    private final UiFloatState menu = Ui.state(0f);
    private boolean batches;
    private TextureRegion logo;
    private BitmapFont menuFont;
    private int width, height, previewFrames;
    private float left, top, scale, time;

    public LoadingScreen(Fdx fdx, DelayedFiles files, boolean automatic) {
        this.automatic = automatic;
        fontRead = files.hold(FONT);
        graphics = fdx.graphics().main();
        ui = new UiToolkit(fdx.files()).root(fdx.displays().main(), graphics).autoUiScale(false);
        ui.setContent(this::compose);
    }

    public void showLogo(TextureRegion logo) {
        if (this.logo != null) throw new FdxException("Duplicate logo callback");
        this.logo = logo;
        ui.requestCompose();
    }

    public void showMenu(BitmapFont font) {
        if (menuFont != null || !font.hasGlyph('A') || previewFrames < 2) {
            throw new FdxException("Expected exactly one menu callback after the live preview");
        }
        menuFont = font;
        ui.requestCompose();
    }

    public void progress(float artworkFraction, float menuFraction) {
        batches = true;
        artwork.set(artworkFraction);
        menu.set(menuFraction);
    }

    public boolean menuVisible() {
        return menuFont != null;
    }

    public void draw(int width, int height, float seconds) {
        if (this.width != width || this.height != height) {
            this.width = width;
            this.height = height;
            scale = Math.min(width / 960f, height / 640f);
            left = (width - 960 * scale) * .5f;
            top = (height - 640 * scale) * .5f;
            ui.resize(width, height);
            ui.requestCompose();
        }
        graphics.clear(.025f, .035f, .055f, 1);
        ui.update(seconds - time);
        time = seconds;
        ui.render();
        if (logo != null && menuFont == null) {
            previewFrames++;
            if (previewFrames >= 2 && (automatic || seconds >= 2)) fontRead.release();
        }
    }

    private void compose(UiScope ui) {
        ui.stack(Ui.modifier().fill(), layer -> {
            label(layer, batches ? "02   /   INDEPENDENT BATCHES" : "01   /   DIRECT LOADING", 0, 38, 960, 18, TEAL);
            if (logo != null) layer.image(logo, box(288, 106, 384, 256));
            String title = menuVisible() ? "Main menu" : logo == null ? "Loading artwork" : "Preparing the menu";
            UiTextStyle style = UiTextStyle.text().align(UiTextAlign.CENTER).size(36 * scale);
            if (menuFont != null) style = style.font(UiFont.bitmap(menuFont));
            layer.text(title, box(0, 388, 960, 56).style(UiStyle.style().text(style)));

            if (batches) {
                label(layer, "ARTWORK", 100, 471, 350, 16, MUTED);
                label(layer, "MENU", 510, 471, 350, 16, MUTED);
                layer.progressBar(box(100, 505, 350, 10), artwork, 0, 1);
                layer.progressBar(box(510, 505, 350, 10), menu, 0, 1);
            } else {
                label(layer, menuVisible() ? "Logo and font ready" : "The logo can appear while the font loads.",
                        0, 476, 960, 19, MUTED);
            }

            layer.custom("animation", box(100, 570, 760, 12), surface -> surface.draw((draw, bounds) -> {
                float phase = (float)(.5 - .5 * Math.cos(time * 3));
                draw.rect(bounds.x() + phase * (bounds.width() - 42 * scale), bounds.y(), 42 * scale, 5 * scale, TEAL);
            }));
        });
    }

    private void label(UiScope ui, String text, float x, float y, float width, float size, UiColor color) {
        UiTextStyle style = UiTextStyle.text().size(size * scale).align(UiTextAlign.CENTER).color(color);
        ui.text(text, box(x, y, width, size * 1.6f).style(UiStyle.style().text(style)));
    }

    private UiModifier box(float x, float y, float width, float height) {
        return Ui.modifier().size(width * scale, height * scale).offset(left + x * scale, top + y * scale);
    }

    @Override
    public boolean isDisposed() {
        return ui.isDisposed();
    }

    @Override
    public void dispose() {
        ui.dispose();
    }

}
