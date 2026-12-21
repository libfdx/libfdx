package io.github.libfdx.ui;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.drawing.ShapeRenderer;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.graphics.g2d.asset.BitmapFontGlyph;
import io.github.libfdx.graphics.g2d.asset.BitmapFontLayout;
import io.github.libfdx.graphics.g2d.sprite.SpriteBatch;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.ui.layout.UiInsets;
import io.github.libfdx.ui.layout.UiRange;
import io.github.libfdx.ui.layout.UiRect;
import io.github.libfdx.ui.overlay.UiModal;
import io.github.libfdx.ui.render.UiDrawContext;
import io.github.libfdx.ui.render.UiRenderer;
import io.github.libfdx.ui.style.UiColor;
import io.github.libfdx.ui.style.UiDrawable;
import io.github.libfdx.ui.style.UiDrawableType;
import io.github.libfdx.ui.style.UiNinePatch;
import io.github.libfdx.ui.style.UiStyle;
import io.github.libfdx.ui.style.UiTextStyle;
import io.github.libfdx.ui.text.UiTextAlign;

/**
 * Renders UI nodes using the libFDX 2D graphics pipeline.
 *
 * @author xpenatan
 */
public final class UiG2DRenderer implements UiRenderer {
    private static final int FALLBACK_GLYPH_COLUMNS = 5;
    private static final int FALLBACK_GLYPH_ROWS = 7;
    private static final int CONTROL_ANTIALIAS_SAMPLES = 4;
    private static final int CONTROL_ANTIALIAS_SAMPLE_COUNT =
            CONTROL_ANTIALIAS_SAMPLES * CONTROL_ANTIALIAS_SAMPLES;
    private static final float PIXEL_HALF_DIAGONAL = 0.70710677f;
    private static final long FALLBACK_GLYPH_SPACE = 0L;
    private static final long FALLBACK_GLYPH_NEWLINE = Long.MIN_VALUE;
    private static final long UNKNOWN_FALLBACK_GLYPH = rows(31, 17, 1, 6, 4, 0, 4);
    private static final UiDrawable BUTTON_DISABLED_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x222a33bb));
    private static final UiDrawable BUTTON_PRESSED_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x2f7edcff));
    private static final UiDrawable BUTTON_HOVERED_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x395064ff));
    private static final UiDrawable BUTTON_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x303843ff));
    private static final UiDrawable PANEL_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x18202aff));
    private static final UiDrawable WINDOW_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x18212bff));
    private static final UiDrawable TEXT_INPUT_FOCUSED_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x202a36ff));
    private static final UiDrawable TEXT_INPUT_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x121820ff));
    private static final UiColor TEXT_SELECTION = UiColor.rgb(0.25f, 0.50f, 0.90f);
    private static final UiColor TEXT_CARET = UiColor.rgb(0.85f, 0.92f, 1.0f);
    private static final UiDrawable TABS_BACKGROUND =
            UiDrawable.color(UiColor.rgba8888(0x101820ff));
    private static final UiColor DEBUG_INVALID = UiColor.rgba8888(0xff3b30ff);
    private static final UiColor DEBUG_FOCUSED = UiColor.rgba8888(0x7bd88fff);
    private static final UiColor DEBUG_HOVERED = UiColor.rgba8888(0xffffffff);
    private static final UiColor DEBUG_WINDOW = UiColor.rgba8888(0xffd166cc);
    private static final UiColor DEBUG_CONTROL = UiColor.rgba8888(0x4cc9f0cc);
    private static final UiColor DEBUG_OVERLAY = UiColor.rgba8888(0xf72585cc);
    private static final UiColor DEBUG_DEFAULT = UiColor.rgba8888(0xa9b6c599);
    private static final UiColor DEBUG_WINDOW_TITLE = UiColor.rgba8888(0xffd166ee);
    private static final UiColor DEBUG_WINDOW_RESIZE = UiColor.rgba8888(0xff4fd8ff);
    private static final UiColor CONTROL_DARK = UiColor.rgba8888(0x17202aff);
    private static final UiColor PREVIEW_POINTER_FEEDBACK = UiColor.rgba8888(0x47a8ffff);
    private static final UiShape PILL_SHAPE = UiShape.rounded(Float.MAX_VALUE);

    private final GraphicsContext graphics;
    private final ShapeRenderer shapes;
    private final RenderPassDescriptor renderPassDescriptor = new RenderPassDescriptor().label("ui g2d pass");
    private final Array<CustomTextDraw> customTextDraws = new Array<CustomTextDraw>();
    private final Array<CustomImageDraw> customImageDraws = new Array<CustomImageDraw>();
    private final Array<UiNode> overlayNodes = new Array<UiNode>();
    private final CustomDrawContext customDrawContext = new CustomDrawContext();
    private int customTextDrawCount;
    private int customImageDrawCount;
    private SpriteBatch batch;
    private UiRect currentClip;
    private UiNode drawingNode;
    private final UiSurfaceClip surfaceClip = new UiSurfaceClip();
    private final UiNinePatchLayout patchLayout = new UiNinePatchLayout();
    private RenderPass activePass;
    private boolean shapesActive;
    private boolean batchActive;
    private boolean drawingBatch;
    private boolean disposed;

    /**
     * Creates an UI G2 d renderer.
     *
     * @param graphics the graphics context
     */
    public UiG2DRenderer(GraphicsContext graphics) {
        this.graphics = graphics;
        this.shapes = graphics != null ? new ShapeRenderer(graphics) : null;
    }

    /**
     * Renders the current content.
     *
     * @param root the root
     * @param node the node
     */
    @Override
    public void render(UiRoot root, UiNode node) {
        if (disposed || root == null || node == null || shapes == null) {
            return;
        }
        GraphicsFrame frame = graphics.currentFrame();
        UiRect viewport = root.viewport();
        if (viewport != null && (viewport.right() > frame.width() || viewport.bottom() > frame.height())) return;
        resetCustomDraws();
        overlayNodes.clear();
        prepareText(root, node);
        RenderPass pass = frame.commandEncoder().beginRenderPass(renderPassDescriptor
                .colorAttachment(frame.colorAttachment())
                .colorLoadOp(LoadOp.load())
                .colorStoreOp(StoreOp.store()));
        try {
            drawInto(root, node, pass, viewport, frame);
        } finally {
            pass.end();
        }
    }

    /**
     * Draws an updated root into the caller's active color pass on this renderer's graphics thread.
     * The pass must target the current frame dimensions. The caller owns the pass and reapplies
     * its viewport, scissor and drawing state before continuing its own rendering.
     */
    public void renderInto(UiRoot root, RenderPass pass) {
        if (disposed || shapes == null || pass == null || root == null || root.rootNode() == null) return;
        GraphicsFrame frame = graphics.currentFrame();
        UiRect viewport = root.viewport();
        if (viewport != null && (viewport.right() > frame.width() || viewport.bottom() > frame.height())) return;
        resetCustomDraws();
        overlayNodes.clear();
        prepareText(root, root.rootNode());
        drawInto(root, root.rootNode(), pass, viewport, frame);
    }

    private void drawInto(UiRoot root, UiNode node, RenderPass pass, UiRect viewport, GraphicsFrame frame) {
        try {
            activePass = pass;
            if (viewport != null) {
                int bottom = frame.height() - (int) viewport.bottom();
                pass.setViewport((int) viewport.x(), bottom, (int) viewport.width(), (int) viewport.height());
                pass.setScissor((int) viewport.x(), bottom, (int) viewport.width(), (int) viewport.height());
            } else {
                pass.setViewport(0, 0, frame.width(), frame.height());
                pass.setScissor(0, 0, frame.width(), frame.height());
            }
            renderSubtree(root, node);
            renderOverlayQueue(root);
            UiNode feedback = root.pointerFeedbackNode();
            if (feedback != null) renderPreviewFeedback(root, feedback);
            if (root.debugLines()) {
                useShapes();
                renderDebugLines(root, node);
            }
        } finally {
            finishDrawing();
            activePass = null;
            resetCustomDraws();
            overlayNodes.clear();
        }
    }

    private void renderPreviewFeedback(UiRoot root, UiNode node) {
        boolean pressed = node.pressed();
        UiStyle style = root.styleFor(node);
        if (style != null && (pressed ? style.pressed() : style.hover()) != null) {
            return;
        }
        // Draw over both shapes and images, with the same clipping as the control.
        UiRect worldClip = null;
        float alpha = pressed ? 1.0f : 0.5f;
        for (UiNode ancestor = node; ancestor != null; ancestor = ancestor.parent()) {
            worldClip = nodeClip(ancestor, worldClip);
            alpha *= ancestor.renderAlpha();
        }
        UiRect previousClip = currentClip;
        UiNode previousNode = drawingNode;
        try {
            drawingNode = node;
            surfaceClip.node(root, node);
            currentClip = localClip(node, worldClip);
            drawOutline(root, node.bounds(), PREVIEW_POINTER_FEEDBACK, alpha);
        } finally {
            drawingNode = previousNode;
            currentClip = previousClip;
        }
    }

    private void renderSubtree(UiRoot root, UiNode node) {
        if (!node.visible()) {
            return;
        }
        float parentAlpha = 1;
        for (UiNode parent = node.parent(); parent != null; parent = parent.parent()) {
            parentAlpha *= parent.renderAlpha();
        }
        renderNode(root, node, parentAlpha, null);
    }

    private void useShapes() {
        if (batchActive && drawingBatch) batch.flush();
        drawingBatch = false;
        if (!shapesActive) {
            shapes.begin(activePass);
            shapesActive = true;
        }
    }

    private void useFilledShapes() {
        useShapes();
        // ShapeRenderer submits triangles before lines in each flush.
        // Finish earlier strokes before queuing a fill that can cover them.
        if (shapes.getQueuedLineCount() > 0) {
            shapes.flush();
        }
    }

    private void useBatch() {
        if (shapesActive && !drawingBatch) shapes.flush();
        drawingBatch = true;
        if (!batchActive) {
            batch().begin(activePass);
            batchActive = true;
        }
    }

    private void finishDrawing() {
        if (shapesActive) shapes.end();
        if (batchActive) batch.end();
        shapesActive = false;
        batchActive = false;
    }


    private void renderOverlayQueue(UiRoot root) {
        for (int i = 0; i < overlayNodes.size(); i++) {
            renderSubtree(root, overlayNodes.get(i));
        }
    }

    private void prepareText(UiRoot root, UiNode node) {
        if (!node.visible()) {
            return;
        }
        if (node.text() != null || isTextInput(node)) {
            if (hasBitmapFont(root, node)) {
                root.textFont(nodeTextStyle(root, node));
            } else {
                node.cacheFallbackGlyphRows(nodeText(node));
            }
        } else if (node.type() == UiNodeType.TABS) {
            if (hasBitmapFont(root, node)) {
                root.textFont(nodeTextStyle(root, node));
            } else {
                int count = root.tabCount(node);
                for (int i = 0; i < count; i++) {
                    node.cacheFallbackTabGlyphRows(i, root.tabLabel(node, i));
                }
            }
        }
        ArrayView<UiNode> children = root.renderChildren(node);
        for (int i = 0; i < children.size(); i++) {
            prepareText(root, children.get(i));
        }
    }

    private void renderNode(UiRoot root, UiNode node, float parentAlpha, UiRect inheritedClip) {
        if (!node.visible()) {
            return;
        }
        UiRect previousClip = currentClip;
        UiNode previousNode = drawingNode;
        drawingNode = node;
        surfaceClip.node(root, node);
        UiRect worldClip = nodeClip(node, inheritedClip);
        currentClip = localClip(node, worldClip);
        float alpha = combinedAlpha(parentAlpha, node.renderAlpha());
        drawBackground(root, node, alpha);
        if (node.type() == UiNodeType.CUSTOM) {
            drawCustom(root, node, alpha);
            finishCustomLayer(root, node);
        }
        drawControl(root, node, alpha);
        drawNodeContent(root, node, alpha);
        ArrayView<UiNode> children = root.renderChildren(node);
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (root.isOverlayNode(child)) {
                overlayNodes.add(child);
            } else {
                renderNode(root, child, alpha, worldClip);
            }
        }
        if (node.type() == UiNodeType.SCROLL || node.type() == UiNodeType.TEXT_AREA) {
            drawingNode = node;
            surfaceClip.node(root, node);
            currentClip = localClip(node, worldClip);
            drawScrollbars(root, node, alpha);
        }
        currentClip = previousClip;
        drawingNode = previousNode;
        surfaceClip.node(root, previousNode);
    }

    private void drawControl(UiRoot root, UiNode node, float alpha) {
        if (node.type() == UiNodeType.CHECKBOX) {
            drawCheckbox(root, node, alpha);
        } else if (node.type() == UiNodeType.SWITCH) {
            drawSwitch(root, node, alpha);
        } else if (node.type() == UiNodeType.RADIO_BUTTON) {
            drawRadioButton(root, node, alpha);
        } else if (node.type() == UiNodeType.SLIDER) {
            drawSlider(root, node, alpha);
        } else if (node.type() == UiNodeType.JOYSTICK) {
            drawJoystick(root, node, alpha);
        } else if (node.type() == UiNodeType.PROGRESS_BAR) {
            drawProgressBar(root, node, alpha);
        } else if (node.type() == UiNodeType.LOADING_BAR) {
            drawLoadingBar(root, node, alpha);
        } else if (node.type() == UiNodeType.LOADING_SPINNER) {
            drawLoadingSpinner(root, node, alpha);
        } else if (node.type() == UiNodeType.DIVIDER) {
            drawDivider(root, node, alpha);
        } else if (node.type() == UiNodeType.COLLAPSE_BAR) {
            drawCollapseBar(root, node, alpha);
        } else if (node.type() == UiNodeType.TABS) {
            drawTabs(root, node, alpha);
        }
    }

    private void drawNodeContent(UiRoot root, UiNode node, float alpha) {
        if (isTextInput(node)) {
            drawTextSelection(root, node, alpha);
            UiTextFieldModel model = node.descriptor() instanceof UiTextFieldModel
                    ? (UiTextFieldModel) node.descriptor()
                    : null;
            if (node.focused() && model != null && !model.readOnly()) {
                drawTextInputCaret(root, node, alpha);
            }
        }
        if ((node.text() != null || isTextInput(node)) && !hasBitmapFont(root, node)) {
            drawNodeFallbackText(root, node, alpha);
        } else if (node.type() == UiNodeType.TABS && !hasBitmapFont(root, node)) {
            drawTabsFallbackText(root, node, alpha);
        }
        drawImage(root, node, alpha);
        if (node.text() != null || isTextInput(node)) {
            drawNodeBitmapText(root, node, alpha);
        } else if (node.type() == UiNodeType.TABS) {
            drawTabsBitmapText(root, node, alpha);
        }
    }

    private void drawBackground(UiRoot root, UiNode node, float alpha) {
        if (node.type() == UiNodeType.MODAL && node.descriptor() instanceof UiModal) {
            UiColor scrim = ((UiModal) node.descriptor()).scrimColor();
            if (scrim != null) {
                drawRect(root, node.bounds(), scrim.red(), scrim.green(), scrim.blue(), scrim.alpha() * alpha);
            }
            return;
        }
        if (usesInternalBackground(node)) {
            return;
        }
        UiStyle style = root.styleFor(node);
        UiDrawable background = style != null ? UiRoot.stateStyle(node, style).background() : defaultBackground(node);
        if (background == null || background.type() == UiDrawableType.NONE) {
            return;
        }
        drawDrawable(root, background, node.bounds(), root.shapeFor(node), alpha);
        if (node.type() == UiNodeType.WINDOW) {
            drawWindowChrome(root, node, alpha);
        }
    }

    private SpriteBatch batch() {
        if (batch == null) {
            batch = new SpriteBatch(graphics);
        }
        return batch;
    }

    private void drawDrawable(UiRoot root, UiDrawable drawable, UiRect bounds, UiShape shape, float alpha) {
        drawDrawable(root, drawable, bounds, shape, alpha, 0, 0);
    }

    // Translate cached, immutable bounds so moving artwork needs no rectangle per frame.
    private void drawDrawable(UiRoot root, UiDrawable drawable, UiRect bounds, UiShape shape, float alpha,
            float dx, float dy) {
        if (drawable == null || drawable.type() == UiDrawableType.NONE || bounds.width() <= 0 || bounds.height() <= 0) return;
        surfaceClip.surface(shape, bounds, dx, dy);
        float x = bounds.x() + dx, y = bounds.y() + dy;
        try {
            if (drawable.type() == UiDrawableType.COLOR && drawable.color() != null) {
                UiColor color = drawable.color();
                drawRect(root, x, y, bounds.width(), bounds.height(), color.red(), color.green(), color.blue(), color.alpha() * alpha);
            } else if (drawable.type() == UiDrawableType.TEXTURE && drawable.region() != null) {
                drawRegion(root, drawable.region(), x, y, bounds.width(), bounds.height(),
                        1, 1, 1, alpha);
            } else if (drawable.type() == UiDrawableType.NINE_PATCH && drawable.ninePatch() != null) {
                if (drawable.ninePatch().region() != null) drawNinePatch(root, drawable.ninePatch(), bounds, alpha, dx, dy);
                else drawRect(root, x, y, bounds.width(), bounds.height(), 0.12f, 0.14f, 0.18f, alpha);
            }
        } finally {
            surfaceClip.clearSurface();
        }
    }

    private boolean textured(UiDrawable drawable) {
        return drawable != null && (drawable.type() == UiDrawableType.TEXTURE
                || drawable.type() == UiDrawableType.NINE_PATCH);
    }

    private void drawControlPart(UiRoot root, UiStyle style, boolean foreground, UiRect bounds,
            UiColor fallback, float alpha) {
        UiDrawable drawable = style == null ? null : foreground ? style.foreground() : style.background();
        UiShape shape = style != null ? root.shapeFor(drawingNode) : UiShape.rectangle();
        if (textured(drawable)) {
            drawDrawable(root, drawable, bounds, shape, alpha);
        } else {
            surfaceClip.surface(shape, bounds);
            try {
                drawRect(root, bounds, fallback.red(), fallback.green(), fallback.blue(), fallback.alpha() * alpha);
            } finally {
                surfaceClip.clearSurface();
            }
        }
    }

    private void drawCheckbox(UiRoot root, UiNode node, float alpha) {
        UiRect box = checkboxBox(root, node);
        UiStyle style = controlStyle(root, node);
        UiColor track = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x121820ff));
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x47a8ffff));
        float localAlpha = node.modifier().enabled() ? alpha : alpha * 0.55f;
        drawControlPart(root, style, false, box, track, localAlpha);
        if (root.shapeFor(node).rectangular()) drawOutline(root, box, accent, localAlpha * 0.62f);
        if (node.checked()) {
            float inset = Math.max(2.0f, box.width() * 0.16f);
            UiRect indicator = node.rendererRect(5, box.x() + inset, box.y() + inset,
                    Math.max(0, box.width() - inset * 2), Math.max(0, box.height() - inset * 2));
            drawControlPart(root, style, true, indicator, accent, localAlpha);
        }
    }

    private void drawSwitch(UiRoot root, UiNode node, float alpha) {
        UiRect content = node.bounds().inset(root.effectivePadding(node));
        float height = Math.min(24.0f, Math.max(0.0f, content.height() - 4.0f));
        float width = Math.min(44.0f, Math.max(0.0f, content.width() - 4.0f));
        if (height <= 0.0f || width <= 0.0f) {
            return;
        }
        height = Math.min(height, width);
        width = Math.max(height, width);
        float x = content.x() + Math.max(0.0f, (Math.min(48.0f, content.width()) - width) * 0.5f);
        float y = content.y() + Math.max(0.0f, (content.height() - height) * 0.5f);
        UiRect trackBounds = node.rendererRect(3, x, y, width, height);
        UiStyle style = controlStyle(root, node);
        UiColor off = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x303946ff));
        UiColor on = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x47a8ffff));
        UiColor label = style != null && style.textStyle() != null && style.textStyle().color() != null
                ? style.textStyle().color()
                : UiColor.WHITE;
        float localAlpha = node.modifier().enabled() ? alpha : alpha * 0.55f;
        UiColor track = node.checked() ? on : off;
        float trackRed = track.red();
        float trackGreen = track.green();
        float trackBlue = track.blue();
        if (node.focused() || node.hovered()) {
            UiColor interaction = node.checked() ? contrastingColor(on) : on;
            float interactionAmount = node.focused() ? 0.16f : 0.08f;
            trackRed += (interaction.red() - trackRed) * interactionAmount;
            trackGreen += (interaction.green() - trackGreen) * interactionAmount;
            trackBlue += (interaction.blue() - trackBlue) * interactionAmount;
        }
        UiDrawable trackDrawable = style == null ? null : node.checked() ? style.foreground() : style.background();
        if (textured(trackDrawable)) {
            drawDrawable(root, trackDrawable, trackBounds, PILL_SHAPE, localAlpha);
        } else {
            drawRoundedTrack(root, trackBounds, trackRed, trackGreen, trackBlue, track.alpha() * localAlpha);
        }
        float thumbRadius = Math.max(0.0f, height * 0.5f - 3.0f);
        float thumbCenterX = node.checked()
                ? trackBounds.right() - height * 0.5f
                : trackBounds.x() + height * 0.5f;
        UiColor thumb = node.checked() ? contrastingColor(on) : label;
        if (style != null && style.thumb().type() != UiDrawableType.NONE) {
            drawDrawable(root, style.thumb(), node.rendererRect(5,
                    thumbCenterX - thumbRadius, trackBounds.y() + height * 0.5f - thumbRadius,
                    thumbRadius * 2, thumbRadius * 2), UiShape.circle(), localAlpha);
        } else {
            drawFilledCircle(root, thumbCenterX, trackBounds.y() + height * 0.5f,
                    thumbRadius, thumb, localAlpha);
        }
    }

    private void drawRadioButton(UiRoot root, UiNode node, float alpha) {
        UiRect hitBox = checkboxBox(root, node);
        float visualSize = Math.min(20.0f, Math.min(hitBox.width(), hitBox.height()));
        if (visualSize <= 0.0f) {
            return;
        }
        UiRect box = node.rendererRect(4,
                hitBox.x() + (hitBox.width() - visualSize) * 0.5f,
                hitBox.y() + (hitBox.height() - visualSize) * 0.5f,
                visualSize, visualSize);
        UiStyle style = controlStyle(root, node);
        UiColor track = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x303946ff));
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x47a8ffff));
        float localAlpha = node.modifier().enabled() ? alpha : alpha * 0.55f;
        float centerX = box.x() + box.width() * 0.5f;
        float centerY = box.y() + box.height() * 0.5f;
        float radius = visualSize * 0.5f;
        if (node.focused() || node.hovered()) {
            drawFilledCircle(root, centerX, centerY, radius + (node.focused() ? 3.0f : 2.0f),
                    accent, localAlpha * (node.focused() ? 0.28f : 0.14f));
        }
        drawFilledCircle(root, centerX, centerY, radius, accent, localAlpha * 0.92f);
        if (style != null && textured(style.background())) {
            drawDrawable(root, style.background(), box, UiShape.circle(), localAlpha);
        } else {
            drawFilledCircle(root, centerX, centerY, Math.max(0.0f, radius - 2.0f), track, localAlpha);
        }
        if (node.checked()) {
            if (style != null && textured(style.foreground())) {
                float size = Math.max(4, visualSize - 10);
                drawDrawable(root, style.foreground(), node.rendererRect(5,
                        centerX - size * 0.5f, centerY - size * 0.5f, size, size), UiShape.circle(), localAlpha);
            } else {
                drawFilledCircle(root, centerX, centerY, Math.max(2.0f, radius - 5.0f), accent, localAlpha);
            }
        }
    }

    private UiRect checkboxBox(UiRoot root, UiNode node) {
        UiRect bounds = node.bounds();
        UiInsets padding = root.effectivePadding(node);
        float contentX = bounds.x() + padding.left();
        float contentY = bounds.y() + padding.top();
        float contentWidth = Math.max(0.0f, bounds.width() - padding.horizontal());
        float contentHeight = Math.max(0.0f, bounds.height() - padding.vertical());
        float boxSize = Math.max(0.0f, Math.min(contentWidth, contentHeight));
        float x = node.checkboxLabel()
                ? contentX
                : contentX + Math.max(0.0f, contentWidth - boxSize) * 0.5f;
        return node.rendererRect(0, x, contentY + Math.max(0.0f, contentHeight - boxSize) * 0.5f,
                boxSize, boxSize);
    }

    private void drawJoystick(UiRoot root, UiNode node, float alpha) {
        UiJoystickState stick = (UiJoystickState) node.descriptor();
        UiStyle style = controlStyle(root, node);
        if (style == null) return;
        UiJoystickStyle art = UiJoystickStyle.of(node);
        UiRect bounds = node.bounds();
        float cx = bounds.x() + bounds.width() * 0.5f + stick.baseOffsetX();
        float cy = bounds.y() + bounds.height() * 0.5f + stick.baseOffsetY();
        float w = art.baseWidth(bounds), h = art.baseHeight(bounds);
        drawDrawable(root, style.background(), node.rendererRect(4, -w / 2, -h / 2, w, h),
                art.baseShape(stick.config), alpha, cx, cy);
        UiDrawable markers = art.skin == null ? style.foreground() : art.markers;
        if (markers != null && markers.type() != UiDrawableType.NONE) {
            float mark = Math.min(w, h) * 0.0225f;
            UiRect dot = node.rendererRect(5, -mark, -mark, mark * 2, mark * 2);
            for (int i = 0; i < 4; i++) {
                float offset = i < 2 ? -0.4f : 0.4f;
                drawDrawable(root, markers, dot, UiShape.circle(), alpha,
                        cx + (i % 2 == 0 ? w * offset : 0), cy + (i % 2 == 1 ? h * offset : 0));
            }
        }
        UiDrawable handle = style.thumb();
        if (art.skin == null) {
            if (handle == null || handle.type() == UiDrawableType.NONE) handle = style.foreground();
            if (!stick.down()) alpha *= 0.82f;
        }
        float hw = art.handleWidth(bounds), hh = art.handleHeight(bounds);
        drawDrawable(root, handle, node.rendererRect(6, -hw / 2, -hh / 2, hw, hh), art.handleShape(),
                alpha, cx + stick.handleOffsetX(), cy + stick.handleOffsetY());
    }

    private void drawSlider(UiRoot root, UiNode node, float alpha) {
        UiRect bounds = node.bounds();
        float y = bounds.y() + bounds.height() * 0.5f - 2.0f;
        float trackX = bounds.x() + 8.0f;
        float trackWidth = Math.max(0.0f, bounds.width() - 16.0f);
        float trackHeight = 4.0f;
        boolean enabled = node.modifier().enabled();
        float sliderAlpha = enabled ? alpha : alpha * 0.55f;
        UiStyle style = controlStyle(root, node);
        UiColor track = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x303946ff));
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x47a8ffff));
        drawControlPart(root, style, false, node.rendererRect(5, trackX, y, trackWidth, trackHeight),
                track, sliderAlpha);
        float progress = sliderProgress(root, node);
        if (enabled || style != null && textured(style.foreground())) {
            drawControlPart(root, style, true, node.rendererRect(6,
                    trackX, y, trackWidth * progress, trackHeight), accent, sliderAlpha);
        } else {
            drawRect(root, trackX, y, trackWidth * progress, trackHeight, 0.36f, 0.43f, 0.50f, sliderAlpha);
        }
        float knobX = trackX + trackWidth * progress - 5.0f;
        if (style != null && style.thumb().type() != UiDrawableType.NONE) {
            drawDrawable(root, style.thumb(), node.rendererRect(7, knobX, y - 5, 10, 14),
                    root.shapeFor(node), sliderAlpha);
        } else if (enabled) {
            drawRect(root, knobX, y - 5.0f, 10.0f, 14.0f, 0.86f, 0.90f, 0.96f, sliderAlpha);
        } else {
            drawRect(root, knobX, y - 5.0f, 10.0f, 14.0f, 0.48f, 0.55f, 0.62f, sliderAlpha);
        }
    }

    private void drawProgressBar(UiRoot root, UiNode node, float alpha) {
        UiRect bounds = node.bounds().inset(root.effectivePadding(node));
        if (bounds.width() <= 0.0f || bounds.height() <= 0.0f) {
            return;
        }
        float trackHeight = Math.min(bounds.height(), 14.0f);
        float trackX = bounds.x();
        float trackY = bounds.y() + Math.max(0.0f, (bounds.height() - trackHeight) * 0.5f);
        float trackWidth = bounds.width();
        boolean enabled = node.modifier().enabled();
        float localAlpha = enabled ? alpha : alpha * 0.55f;
        UiStyle style = controlStyle(root, node);
        UiColor track = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x28313cff));
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x63cd8fff));
        drawControlPart(root, style, false, node.rendererRect(5, trackX, trackY, trackWidth, trackHeight),
                track, localAlpha);
        float progress = progressValue(node);
        if (enabled || style != null && textured(style.foreground())) {
            drawControlPart(root, style, true, node.rendererRect(6,
                    trackX, trackY, trackWidth * progress, trackHeight), accent, localAlpha);
        } else {
            drawRect(root, trackX, trackY, trackWidth * progress, trackHeight, 0.36f, 0.43f, 0.50f, localAlpha);
        }
        drawRect(root, trackX, trackY, trackWidth, 1.0f,
                accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha * 0.58f);
    }

    private void drawLoadingBar(UiRoot root, UiNode node, float alpha) {
        UiRect bounds = node.bounds().inset(root.effectivePadding(node));
        if (bounds.width() <= 0.0f || bounds.height() <= 0.0f) {
            return;
        }
        float height = Math.min(8.0f, bounds.height());
        float y = bounds.y() + Math.max(0.0f, (bounds.height() - height) * 0.5f);
        UiStyle style = controlStyle(root, node);
        UiColor track = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x28313cff));
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x47a8ffff));
        float localAlpha = node.modifier().enabled() ? alpha : alpha * 0.55f;
        drawControlPart(root, style, false, node.rendererRect(5, bounds.x(), y, bounds.width(), height),
                track, localAlpha);
        float segment = Math.max(12.0f, bounds.width() * 0.32f);
        float travel = bounds.width() + segment;
        float phase = (root.elapsedSeconds() * 0.72f) % 1.0f;
        float x = bounds.x() - segment + travel * phase;
        float clippedX = Math.max(bounds.x(), x);
        float clippedRight = Math.min(bounds.right(), x + segment);
        if (clippedRight > clippedX) {
            drawControlPart(root, style, true, node.rendererRect(6, clippedX, y, clippedRight - clippedX, height),
                    accent, localAlpha);
        }
    }

    private void drawLoadingSpinner(UiRoot root, UiNode node, float alpha) {
        UiRect bounds = node.bounds().inset(root.effectivePadding(node));
        UiStyle style = controlStyle(root, node);
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x47a8ffff));
        float localAlpha = node.modifier().enabled() ? alpha : alpha * 0.55f;
        float centerX = bounds.x() + bounds.width() * 0.5f;
        float centerY = bounds.y() + bounds.height() * 0.5f;
        float radius = Math.max(2.0f, Math.min(bounds.width(), bounds.height()) * 0.34f);
        int leading = (int) (root.elapsedSeconds() * 10.0f) & 7;
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2.0 * i / 8.0;
            float x = centerX + (float) Math.cos(angle) * radius - 1.5f;
            float y = centerY + (float) Math.sin(angle) * radius - 1.5f;
            int distance = (i - leading + 8) & 7;
            float fade = 1.0f - distance / 9.0f;
            drawControlPart(root, style, true, node.rendererRect(5, x, y, 3, 3), accent, localAlpha * fade);
        }
    }

    private void drawDivider(UiRoot root, UiNode node, float alpha) {
        UiRect bounds = node.bounds().inset(root.effectivePadding(node));
        if (bounds.width() <= 0.0f || bounds.height() <= 0.0f) {
            return;
        }
        UiStyle style = controlStyle(root, node);
        UiColor color = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x465362ff));
        float height = Math.min(bounds.height(), 1.0f);
        drawControlPart(root, style, true, node.rendererRect(5, bounds.x(),
                bounds.y() + Math.max(0, (bounds.height() - height) * 0.5f), bounds.width(), height), color, alpha);
    }

    private void drawCollapseBar(UiRoot root, UiNode node, float alpha) {
        UiRect bounds = node.bounds();
        float headerHeight = Math.min(44.0f, bounds.height());
        UiStyle style = controlStyle(root, node);
        UiColor surface = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x202a35ff));
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x47a8ffff));
        float localAlpha = node.modifier().enabled() ? alpha : alpha * 0.55f;
        drawControlPart(root, style, false, bounds, surface, localAlpha);
        float stateAlpha = node.checked() ? 0.11f : 0.0f;
        if (node.hovered()) {
            stateAlpha = Math.max(stateAlpha, 0.15f);
        }
        if (node.pressed()) {
            stateAlpha = Math.max(stateAlpha, 0.22f);
        }
        if (stateAlpha > 0.0f) {
            drawRect(root, bounds.x(), bounds.y(), bounds.width(), headerHeight,
                    accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha * stateAlpha);
        }
        drawOutline(root, bounds, accent, localAlpha * (node.focused() ? 0.92f : 0.30f));
        drawRect(root, bounds.x(), bounds.y() + headerHeight - 1.0f, bounds.width(), 1.0f,
                accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha * 0.58f);
        if (node.checked() && bounds.height() > headerHeight) {
            drawRect(root, bounds.x(), bounds.y() + headerHeight, 3.0f, bounds.height() - headerHeight,
                    accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha * 0.72f);
        }
        UiInsets padding = root.effectivePadding(node);
        float leading = Math.max(14.0f, padding.left());
        float centerX = bounds.x() + leading + 7.0f;
        float centerY = bounds.y() + headerHeight * 0.5f;
        if (style != null && textured(style.foreground())) {
            drawDrawable(root, style.foreground(), node.rendererRect(5,
                    centerX - 8, centerY - 8, 16, 16), root.shapeFor(node), localAlpha);
        } else if (node.checked()) {
            drawFilledTriangle(root,
                    centerX - 7.0f, centerY - 3.5f,
                    centerX + 7.0f, centerY - 3.5f,
                    centerX, centerY + 4.5f,
                    accent, localAlpha);
        } else {
            drawFilledTriangle(root,
                    centerX - 3.5f, centerY - 7.0f,
                    centerX + 4.5f, centerY,
                    centerX - 3.5f, centerY + 7.0f,
                    accent, localAlpha);
        }
    }

    private void drawTabs(UiRoot root, UiNode node, float alpha) {
        int count = root.tabCount(node);
        if (count <= 0) {
            return;
        }
        UiRect content = node.bounds().inset(root.effectivePadding(node));
        boolean enabled = node.modifier().enabled();
        float localAlpha = enabled ? alpha : alpha * 0.55f;
        int active = root.tabActiveIndex(node);
        UiStyle style = controlStyle(root, node);
        UiColor surface = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x10141bff));
        UiColor accent = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x4fb3ffff));
        drawRect(root, content.x(), content.bottom() - 1.0f, content.width(), 1.0f,
                accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha * 0.38f);
        for (int i = 0; i < count; i++) {
            UiRect tab = root.tabBounds(node, i);
            boolean selected = i == active;
            if (selected) {
                float fillAlpha = style != null && textured(style.foreground()) ? localAlpha : localAlpha * 0.24f;
                drawControlPart(root, style, true, tab, accent, fillAlpha);
            } else {
                drawControlPart(root, style, false, tab, surface, localAlpha);
            }
            drawRect(root, tab.right() - 1.0f, tab.y() + 5.0f, 1.0f, Math.max(0.0f, tab.height() - 10.0f),
                    accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha * 0.26f);
            if (selected) {
                drawRect(root, tab.x(), tab.y(), tab.width(), 2.0f,
                        accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha);
                drawRect(root, tab.x(), tab.bottom() - 1.0f, tab.width(), 1.0f,
                        accent.red(), accent.green(), accent.blue(), accent.alpha() * localAlpha * 0.24f);
            }
        }
        if (node.focused()) {
            float focusAlpha = localAlpha * 0.9f;
            drawRect(root, content.x(), content.y(), content.width(), 1.0f,
                    accent.red(), accent.green(), accent.blue(), accent.alpha() * focusAlpha);
            drawRect(root, content.x(), content.bottom() - 1.0f, content.width(), 1.0f,
                    accent.red(), accent.green(), accent.blue(), accent.alpha() * focusAlpha);
            drawRect(root, content.x(), content.y(), 1.0f, content.height(),
                    accent.red(), accent.green(), accent.blue(), accent.alpha() * focusAlpha);
            drawRect(root, content.right() - 1.0f, content.y(), 1.0f, content.height(),
                    accent.red(), accent.green(), accent.blue(), accent.alpha() * focusAlpha);
        }
    }

    private void drawScrollbars(UiRoot root, UiNode node, float alpha) {
        UiScrollState state = node.scrollState();
        if (state == null) {
            return;
        }
        UiRect bounds = node.bounds().inset(root.effectivePadding(node));
        float trackAlpha = alpha * 0.72f;
        float thumbAlpha = alpha * 0.92f;
        UiStyle style = controlStyle(root, node);
        UiColor track = drawableColor(style != null ? style.background() : null, UiColor.rgba8888(0x212b38ff));
        UiColor thumb = drawableColor(style != null ? style.foreground() : null, UiColor.rgba8888(0x6b8099ff));
        if (state.canScrollY() && state.contentHeight() > 0.0f) {
            float width = 4.0f;
            float trackHeight = Math.max(0.0f, bounds.height());
            float thumbHeight = Math.max(22.0f, trackHeight * state.viewportHeight() / state.contentHeight());
            thumbHeight = Math.min(trackHeight, thumbHeight);
            float travel = Math.max(0.0f, trackHeight - thumbHeight);
            float y = bounds.y() + travel * state.y() / Math.max(1.0f, state.maxY());
            drawRect(root, bounds.right() - width, bounds.y(), width, trackHeight,
                    track.red(), track.green(), track.blue(), track.alpha() * trackAlpha);
            drawRect(root, bounds.right() - width, y, width, thumbHeight,
                    thumb.red(), thumb.green(), thumb.blue(), thumb.alpha() * thumbAlpha);
        }
        if (state.canScrollX() && state.contentWidth() > 0.0f) {
            float height = 4.0f;
            float trackWidth = Math.max(0.0f, bounds.width());
            float thumbWidth = Math.max(22.0f, trackWidth * state.viewportWidth() / state.contentWidth());
            thumbWidth = Math.min(trackWidth, thumbWidth);
            float travel = Math.max(0.0f, trackWidth - thumbWidth);
            float x = bounds.x() + travel * state.x() / Math.max(1.0f, state.maxX());
            drawRect(root, bounds.x(), bounds.bottom() - height, trackWidth, height,
                    track.red(), track.green(), track.blue(), track.alpha() * trackAlpha);
            drawRect(root, x, bounds.bottom() - height, thumbWidth, height,
                    thumb.red(), thumb.green(), thumb.blue(), thumb.alpha() * thumbAlpha);
        }
    }

    private void drawWindowChrome(UiRoot root, UiNode node, float alpha) {
        UiRect title = root.windowTitleBar(node);
        drawRect(root, title, 0.10f, 0.14f, 0.19f, alpha);
        drawRect(root, title.x(), title.bottom() - 1.0f, title.width(), 1.0f,
                0.25f, 0.33f, 0.42f, alpha);
        UiRect handle = root.windowResizeHandle(node);
        drawRect(root, handle.right() - 12.0f, handle.bottom() - 4.0f, 9.0f, 2.0f,
                0.42f, 0.54f, 0.68f, alpha);
        drawRect(root, handle.right() - 8.0f, handle.bottom() - 8.0f, 5.0f, 2.0f,
                0.42f, 0.54f, 0.68f, alpha);
        drawRect(root, handle.right() - 4.0f, handle.bottom() - 12.0f, 1.5f, 9.0f,
                0.42f, 0.54f, 0.68f, alpha);
    }

    private void drawTextSelection(UiRoot root, UiNode node, float alpha) {
        if (!(node.descriptor() instanceof UiTextFieldModel)) {
            return;
        }
        UiTextFieldModel model = (UiTextFieldModel) node.descriptor();
        if (!model.hasSelection()) {
            return;
        }
        UiTextStyle style = nodeTextStyle(root, node);
        UiRect bounds = nodeTextBounds(root, node);
        int start = model.selectionMin();
        int end = model.selectionMax();
        UiColor selection = textInputForeground(root, node, TEXT_SELECTION);
        float selectionAlpha = selection.alpha() * alpha * 0.65f;
        if (node.type() == UiNodeType.TEXT_AREA) {
            drawMultilineSelection(root, model.value(), start, end, bounds, style,
                    textAreaScrollX(node), textAreaScrollY(node), selection, selectionAlpha);
        } else {
            String text = nodeText(node);
            int safeStart = Math.max(0, Math.min(start, text.length()));
            int safeEnd = Math.max(safeStart, Math.min(end, text.length()));
            float startX = textWidth(root, text, 0, safeStart, style);
            float endX = textWidth(root, text, 0, safeEnd, style);
            float x = bounds.x() + startX - model.scrollX();
            float width = Math.max(0.0f, endX - startX);
            float height = Math.min(bounds.height(), Math.max(12.0f, textLineHeight(root, style)));
            float y = bounds.y() + Math.max(0.0f, (bounds.height() - height) * 0.5f);
            drawRect(root, x, y, width, height, selection.red(), selection.green(), selection.blue(), selectionAlpha);
        }
    }

    private void drawMultilineSelection(UiRoot root, String value, int start, int end, UiRect bounds,
            UiTextStyle style, float scrollX, float scrollY, UiColor selection, float alpha) {
        String text = value != null ? value : "";
        float lineHeight = textLineHeight(root, style);
        int lineStart = 0;
        int lineIndex = 0;
        for (int i = 0; i <= text.length(); i++) {
            if (i == text.length() || text.charAt(i) == '\n') {
                int rangeStart = Math.max(start, lineStart);
                int rangeEnd = Math.min(end, i);
                if (rangeEnd > rangeStart || (start <= i && end > i && rangeStart == i)) {
                    int from = Math.max(lineStart, rangeStart);
                    int to = Math.max(from, Math.min(i, rangeEnd));
                    float startX = textWidth(root, text, lineStart, from, style);
                    float endX = textWidth(root, text, lineStart, to, style);
                    float x = bounds.x() + startX - scrollX;
                    float width = Math.max(3.0f, endX - startX);
                    float y = bounds.y() + lineIndex * lineHeight - scrollY;
                    drawRect(root, x, y, width, lineHeight, selection.red(), selection.green(), selection.blue(), alpha);
                }
                lineStart = i + 1;
                lineIndex++;
            }
        }
    }

    private void drawTextInputCaret(UiRoot root, UiNode node, float alpha) {
        if (!(node.descriptor() instanceof UiTextFieldModel)) {
            return;
        }
        if (((int) (root.elapsedSeconds() * 2.0f)) % 2 != 0) {
            return;
        }
        UiColor caret = textInputForeground(root, node, TEXT_CARET);
        drawRect(root, root.textCaretBounds(node, ((UiTextFieldModel) node.descriptor()).cursor()),
                caret.red(), caret.green(), caret.blue(), caret.alpha() * alpha);
    }

    private UiColor textInputForeground(UiRoot root, UiNode node, UiColor fallback) {
        UiStyle style = controlStyle(root, node);
        return drawableColor(style != null ? style.foreground() : null, fallback);
    }

    private void drawCustom(final UiRoot root, UiNode node, float alpha) {
        UiCustomContext custom = node.customContext();
        if (custom == null || custom.drawFunction() == null) {
            return;
        }
        custom.drawFunction().draw(customDrawContext.configure(root, node, alpha), node.bounds());
    }

    private void finishCustomLayer(UiRoot root, UiNode node) {
        renderCustomImages(root, node);
        renderCustomText(root, node);
        resetCustomDraws();
    }

    private void queueCustomImage(UiNode node, TextureRegion region, float x, float y, float width, float height,
            UiColor color, float inheritedAlpha) {
        if (region == null || width <= 0.0f || height <= 0.0f || color == null || color.alpha() <= 0.0f) {
            return;
        }
        CustomImageDraw draw;
        if (customImageDrawCount == customImageDraws.size()) {
            draw = new CustomImageDraw();
            customImageDraws.add(draw);
        }
        else {
            draw = customImageDraws.get(customImageDrawCount);
        }
        customImageDrawCount++;
        draw.set(node, region, x, y, width, height, color.red(), color.green(), color.blue(),
                color.alpha() * inheritedAlpha);
    }

    private void renderCustomImages(UiRoot root, UiNode node) {
        for (int i = 0; i < customImageDrawCount; i++) {
            CustomImageDraw draw = customImageDraws.get(i);
            if (draw.node != node) {
                continue;
            }
            drawRegion(root, draw.region, draw.x, draw.y, draw.width, draw.height,
                    draw.red, draw.green, draw.blue, draw.alpha);
        }
    }

    private void renderCustomText(UiRoot root, UiNode node) {
        for (int i = 0; i < customTextDrawCount; i++) {
            CustomTextDraw draw = customTextDraws.get(i);
            if (draw.node != node) {
                continue;
            }
            BitmapFont font = root.textFont(draw.style);
            if (font != null) {
                drawBitmapText(root, font, draw.text, draw.node, draw.bounds, draw.style, draw.alpha);
            }
        }
    }

    private String nodeText(UiNode node) {
        String text = node.text();
        if (isTextInput(node)) {
            Object descriptor = node.descriptor();
            if (descriptor instanceof UiTextFieldModel) {
                UiTextFieldModel model = (UiTextFieldModel) descriptor;
                text = model.password() ? node.maskedText(model.value()) : model.value();
            } else {
                text = String.valueOf(node.value());
            }
        }
        return text;
    }

    private UiTextStyle nodeTextStyle(UiRoot root, UiNode node) {
        return root.textStyleFor(node);
    }

    private UiRect nodeTextBounds(UiRoot root, UiNode node) {
        UiInsets padding = root.effectivePadding(node);
        UiRect bounds = node.bounds();
        if (node.type() == UiNodeType.CHECKBOX || node.type() == UiNodeType.RADIO_BUTTON) {
            UiRect box = checkboxBox(root, node);
            float textX = box.right() + 8.0f;
            return node.rendererRect(1, textX, bounds.y(), Math.max(0.0f, bounds.right() - textX), bounds.height());
        }
        if (node.type() == UiNodeType.SWITCH) {
            float textX = bounds.x() + padding.left() + 56.0f;
            return node.rendererRect(1, textX, bounds.y(),
                    Math.max(0.0f, bounds.right() - padding.right() - textX), bounds.height());
        }
        if (node.type() == UiNodeType.COLLAPSE_BAR) {
            float leading = Math.max(14.0f, padding.left());
            float x = bounds.x() + leading + 28.0f;
            float rightInset = Math.max(14.0f, padding.right());
            return node.rendererRect(1, x, bounds.y(),
                    Math.max(0.0f, bounds.right() - rightInset - x),
                    Math.min(44.0f, Math.max(0.0f, bounds.height())));
        }
        if (node.type() == UiNodeType.WINDOW) {
            UiRect title = root.windowTitleBar(node);
            return node.rendererRect(1, title.x() + 12.0f, title.y(),
                    Math.max(0.0f, title.width() - 24.0f), title.height());
        }
        return node.rendererRect(1, bounds.x() + padding.left(), bounds.y() + padding.top(),
                bounds.width() - padding.horizontal(), bounds.height() - padding.vertical());
    }

    private boolean hasBitmapFont(UiRoot root, UiNode node) {
        return root.textFont(nodeTextStyle(root, node)) != null;
    }

    private void drawNodeBitmapText(UiRoot root, UiNode node, float alpha) {
        String text = nodeText(node);
        if (text == null || text.length() == 0) {
            return;
        }
        if ((node.type() == UiNodeType.CHECKBOX
                || node.type() == UiNodeType.SWITCH
                || node.type() == UiNodeType.RADIO_BUTTON) && !node.checkboxLabel()) {
            return;
        }
        UiTextStyle textStyle = nodeTextStyle(root, node);
        BitmapFont font = root.textFont(textStyle);
        if (font == null) {
            return;
        }
        if (node.type() == UiNodeType.TEXT_AREA) {
            drawTextAreaBitmapText(root, font, text, nodeTextBounds(root, node), textStyle, alpha,
                    textAreaScrollX(node), textAreaScrollY(node));
            return;
        }
        drawBitmapText(root, font, text, node, nodeTextBounds(root, node), textStyle, alpha);
    }

    private void drawTabsBitmapText(UiRoot root, UiNode node, float alpha) {
        int count = root.tabCount(node);
        if (count <= 0) {
            return;
        }
        UiTextStyle style = nodeTextStyle(root, node);
        BitmapFont font = root.textFont(style);
        if (font == null) {
            return;
        }
        boolean enabled = node.modifier().enabled();
        int active = root.tabActiveIndex(node);
        float localAlpha = enabled ? alpha : alpha * 0.55f;
        float lineHeight = textLineHeight(root, style);
        for (int i = 0; i < count; i++) {
            String label = root.tabLabel(node, i);
            UiRect tab = root.tabBounds(node, i);
            float labelWidth = textWidth(root, label, style);
            float x = tab.x() + Math.max(0.0f, (tab.width() - labelWidth) * 0.5f);
            float y = tab.y() + Math.max(0.0f, (tab.height() - lineHeight) * 0.5f);
            float labelAlpha = i == active ? localAlpha : localAlpha * 0.72f;
            drawBitmapLine(root, font, label, x, y, style.size(), style.color(), labelAlpha);
        }
    }

    private void drawNodeFallbackText(UiRoot root, UiNode node, float alpha) {
        String text = nodeText(node);
        if (text == null || text.length() == 0) {
            return;
        }
        if ((node.type() == UiNodeType.CHECKBOX
                || node.type() == UiNodeType.SWITCH
                || node.type() == UiNodeType.RADIO_BUTTON) && !node.checkboxLabel()) {
            return;
        }
        int length = text.codePointCount(0, text.length());
        long[] glyphRows = node.fallbackGlyphRows(text);
        if (glyphRows == null || glyphRows.length < length) {
            return;
        }
        UiTextStyle textStyle = nodeTextStyle(root, node);
        UiRect bounds = nodeTextBounds(root, node);
        UiColor color = textStyle.color() != null ? textStyle.color() : UiColor.WHITE;
        float textAlpha = color.alpha() * alpha;
        if (textAlpha <= 0.0f) {
            return;
        }
        float x = bounds.x();
        float y;
        if (node.type() == UiNodeType.TEXT_AREA) {
            x -= textAreaScrollX(node);
            y = bounds.y() - textAreaScrollY(node);
        } else {
            if (node.type() == UiNodeType.TEXT_FIELD) x -= ((UiTextFieldModel)node.descriptor()).scrollX();
            y = bounds.y() + Math.max(0.0f, (bounds.height() - 7.0f) * 0.5f);
        }
        float cursor = x;
        for (int i = 0; i < length; i++) {
            long rows = glyphRows[i];
            if (rows == FALLBACK_GLYPH_NEWLINE) {
                cursor = x;
                y += 10.0f;
                continue;
            }
            if (rows == FALLBACK_GLYPH_SPACE) {
                cursor += node.type() == UiNodeType.TEXT_FIELD ? 8.0f : 5.0f;
                continue;
            }
            drawGlyphRows(root, rows, cursor, y, color.red(), color.green(), color.blue(), textAlpha);
            cursor += node.type() == UiNodeType.TEXT_FIELD ? 8.0f : 7.0f;
        }
    }

    private void drawTabsFallbackText(UiRoot root, UiNode node, float alpha) {
        int count = root.tabCount(node);
        if (count <= 0) {
            return;
        }
        UiTextStyle style = nodeTextStyle(root, node);
        boolean enabled = node.modifier().enabled();
        int active = root.tabActiveIndex(node);
        float localAlpha = enabled ? alpha : alpha * 0.55f;
        for (int i = 0; i < count; i++) {
            String label = root.tabLabel(node, i);
            int labelLength = label != null ? label.codePointCount(0, label.length()) : 0;
            long[] glyphRows = node.fallbackTabGlyphRows(i, label);
            if (labelLength <= 0 || glyphRows == null || glyphRows.length < labelLength) {
                continue;
            }
            UiRect tab = root.tabBounds(node, i);
            float labelWidth = labelLength * 7.0f;
            float x = tab.x() + Math.max(0.0f, (tab.width() - labelWidth) * 0.5f);
            float y = tab.y() + Math.max(0.0f, (tab.height() - 7.0f) * 0.5f);
            float labelAlpha = i == active ? localAlpha : localAlpha * 0.72f;
            UiColor color = style.color() != null ? style.color() : UiColor.WHITE;
            float textAlpha = color.alpha() * labelAlpha;
            if (textAlpha > 0.0f) {
                float cursor = x;
                for (int j = 0; j < labelLength; j++) {
                    long rows = glyphRows[j];
                    if (rows == FALLBACK_GLYPH_NEWLINE) {
                        continue;
                    }
                    if (rows == FALLBACK_GLYPH_SPACE) {
                        cursor += 5.0f;
                        continue;
                    }
                    drawGlyphRows(root, rows, cursor, y, color.red(), color.green(), color.blue(), textAlpha);
                    cursor += 7.0f;
                }
            }
        }
    }

    private void drawImage(UiRoot root, UiNode node, float alpha) {
        if (node.image() == null) {
            return;
        }
        drawRegion(root, node.image(), node.bounds().x(), node.bounds().y(), node.bounds().width(),
                node.bounds().height(), 1.0f, 1.0f, 1.0f, alpha);
    }

    private void drawNinePatch(UiRoot root, UiNinePatch patch, UiRect bounds, float alpha, float dx, float dy) {
        patchLayout.set(patch, bounds);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                drawPatchRegion(root, patch.region(), patchLayout.sourceX[column], patchLayout.sourceY[row],
                        patchLayout.sourceX[column + 1] - patchLayout.sourceX[column],
                        patchLayout.sourceY[row + 1] - patchLayout.sourceY[row],
                        patchLayout.targetX[column] + dx, patchLayout.targetY[row] + dy,
                        patchLayout.targetX[column + 1] - patchLayout.targetX[column],
                        patchLayout.targetY[row + 1] - patchLayout.targetY[row], alpha);
            }
        }
    }

    private void drawPatchRegion(UiRoot root, TextureRegion source, int x, int y, int width, int height,
            float boundsX, float boundsY, float boundsWidth, float boundsHeight, float alpha) {
        if (width <= 0 || height <= 0 || boundsWidth <= 0.0f || boundsHeight <= 0.0f) {
            return;
        }
        drawRegion(root, source.texture(), x, y, width, height, boundsX, boundsY, boundsWidth, boundsHeight,
                1.0f, 1.0f, 1.0f, alpha);
    }

    private void drawRegion(UiRoot root, TextureRegion region, UiRect bounds) {
        drawRegion(root, region, bounds, UiColor.WHITE);
    }

    private void drawRegion(UiRoot root, TextureRegion region, UiRect bounds, UiColor color) {
        if (bounds == null) {
            return;
        }
        drawRegion(root, region, bounds.x(), bounds.y(), bounds.width(), bounds.height(), color);
    }

    private void drawRegion(UiRoot root, TextureRegion region, float x, float y, float width, float height,
            UiColor color) {
        if (region == null || width <= 0.0f || height <= 0.0f) {
            return;
        }
        UiColor finalColor = color != null ? color : UiColor.WHITE;
        if (finalColor.alpha() <= 0.0f) {
            return;
        }
        drawRegion(root, region, x, y, width, height, finalColor.red(), finalColor.green(), finalColor.blue(),
                finalColor.alpha());
    }

    private void drawRegion(UiRoot root, TextureRegion region, float x, float y, float width, float height,
            float red, float green, float blue, float alpha) {
        if (region == null) {
            return;
        }
        drawRegion(root, region.texture(), region.x(), region.y(), region.width(), region.height(),
                x, y, width, height, red, green, blue, alpha, region.v() > region.v2());
    }

    private void drawRegion(UiRoot root, Texture texture, int sourceX, int sourceY, int sourceWidth,
            int sourceHeight, float x, float y, float width, float height,
            float red, float green, float blue, float alpha) {
        drawRegion(root, texture, sourceX, sourceY, sourceWidth, sourceHeight,
                x, y, width, height, red, green, blue, alpha, false);
    }

    private void drawRegion(UiRoot root, Texture texture, int sourceX, int sourceY, int sourceWidth,
            int sourceHeight, float x, float y, float width, float height,
            float red, float green, float blue, float alpha, boolean bottomLeftOrigin) {
        if (texture == null || sourceWidth <= 0 || sourceHeight <= 0
                || width <= 0.0f || height <= 0.0f || alpha <= 0.0f) {
            return;
        }
        float clippedX = x;
        float clippedY = y;
        float clippedRight = x + width;
        float clippedBottom = y + height;
        if (currentClip != null) {
            clippedX = Math.max(currentClip.x(), clippedX);
            clippedY = Math.max(currentClip.y(), clippedY);
            clippedRight = Math.min(currentClip.right(), clippedRight);
            clippedBottom = Math.min(currentClip.bottom(), clippedBottom);
            if (clippedRight <= clippedX || clippedBottom <= clippedY) {
                return;
            }
        }
        useBatch();
        float brightness = brightness();
        batch.color(red * brightness, green * brightness, blue * brightness, alpha);
        float u = sourceX / (float) texture.width();
        float v = sourceY / (float) texture.height();
        float du = sourceWidth / (float) texture.width() / width;
        float dv = sourceHeight / (float) texture.height() / height;
        if (bottomLeftOrigin) {
            v = 1 - v;
            dv = -dv;
        }
        float step = surfaceClip.active() ? rasterStep(root) : clippedBottom - clippedY;
        for (float top = clippedY; top < clippedBottom; top += step) {
            float bottom = Math.min(clippedBottom, top + step);
            float left = clippedX;
            float right = clippedRight;
            if (surfaceClip.active()) {
                surfaceClip.span((top + bottom) * 0.5f);
                left = Math.max(left, surfaceClip.left);
                right = Math.min(right, surfaceClip.right);
            }
            if (right <= left) continue;
            batch.drawUv(texture, u + (left - x) * du, v + (top - y) * dv,
                    u + (right - x) * du, v + (bottom - y) * dv,
                    ndcX(root, left), ndcY(root, top, bottom - top),
                    ndcWidth(root, right - left), ndcHeight(root, bottom - top));
        }
    }

    private void drawRect(UiRoot root, UiRect rect, UiColor color) {
        if (rect == null) {
            return;
        }
        drawRect(root, rect.x(), rect.y(), rect.width(), rect.height(), color);
    }

    private void drawRect(UiRoot root, UiRect rect, float red, float green, float blue, float alpha) {
        if (rect == null) {
            return;
        }
        drawRect(root, rect.x(), rect.y(), rect.width(), rect.height(), red, green, blue, alpha);
    }

    private void drawRect(UiRoot root, float x, float y, float width, float height, UiColor color) {
        if (color == null) {
            return;
        }
        drawRect(root, x, y, width, height, color.red(), color.green(), color.blue(), color.alpha());
    }

    private void drawRect(UiRoot root, float x, float y, float width, float height, float red, float green, float blue,
            float alpha) {
        if (alpha <= 0.0f || width <= 0.0f || height <= 0.0f) {
            return;
        }
        float clippedX = x;
        float clippedY = y;
        float clippedRight = x + width;
        float clippedBottom = y + height;
        if (currentClip != null) {
            clippedX = Math.max(currentClip.x(), clippedX);
            clippedY = Math.max(currentClip.y(), clippedY);
            clippedRight = Math.min(currentClip.right(), clippedRight);
            clippedBottom = Math.min(currentClip.bottom(), clippedBottom);
            if (clippedRight <= clippedX || clippedBottom <= clippedY) {
                return;
            }
        }
        useFilledShapes();
        float brightness = brightness();
        red *= brightness;
        green *= brightness;
        blue *= brightness;
        float step = surfaceClip.active() ? rasterStep(root) : clippedBottom - clippedY;
        for (float top = clippedY; top < clippedBottom; top += step) {
            float bottom = Math.min(clippedBottom, top + step);
            float left = clippedX;
            float right = clippedRight;
            if (surfaceClip.active()) {
                surfaceClip.span((top + bottom) * 0.5f);
                left = Math.max(left, surfaceClip.left);
                right = Math.min(right, surfaceClip.right);
            }
            if (right <= left) continue;
            shapes.filledRect(ndcX(root, left), ndcY(root, top, bottom - top),
                    ndcWidth(root, right - left), ndcHeight(root, bottom - top), red, green, blue, alpha);
        }
    }

    private float rasterStep(UiRoot root) {
        float scale = drawingNode != null ? drawingNode.renderHeight(root.effectiveUiScale())
                : root.effectiveUiScale();
        return 0.5f / Math.max(0.01f, scale);
    }

    private float brightness() {
        return drawingNode != null ? drawingNode.renderBrightness() : 1;
    }

    private void drawOutline(UiRoot root, UiRect rect, UiColor color, float alpha) {
        if (rect == null || color == null || rect.width() <= 0.0f || rect.height() <= 0.0f) {
            return;
        }
        float lineAlpha = color.alpha() * alpha;
        drawRect(root, rect.x(), rect.y(), rect.width(), 1.0f,
                color.red(), color.green(), color.blue(), lineAlpha);
        drawRect(root, rect.x(), rect.bottom() - 1.0f, rect.width(), 1.0f,
                color.red(), color.green(), color.blue(), lineAlpha);
        drawRect(root, rect.x(), rect.y(), 1.0f, rect.height(),
                color.red(), color.green(), color.blue(), lineAlpha);
        drawRect(root, rect.right() - 1.0f, rect.y(), 1.0f, rect.height(),
                color.red(), color.green(), color.blue(), lineAlpha);
    }

    private void drawRoundedTrack(UiRoot root, UiRect rect, UiColor color, float alpha) {
        if (rect == null || color == null || rect.width() <= 0.0f || rect.height() <= 0.0f) {
            return;
        }
        drawRoundedTrack(root, rect, color.red(), color.green(), color.blue(), color.alpha() * alpha);
    }

    private void drawRoundedTrack(UiRoot root, UiRect rect,
            float red, float green, float blue, float alpha) {
        if (rect == null || rect.width() <= 0.0f || rect.height() <= 0.0f || alpha <= 0.0f) {
            return;
        }
        float radius = Math.min(rect.width(), rect.height()) * 0.5f;
        drawAntialiasedCapsule(root,
                rect.x() + radius, rect.right() - radius,
                rect.y() + rect.height() * 0.5f, radius,
                red, green, blue, alpha);
    }

    private void drawFilledCircle(UiRoot root, float centerX, float centerY, float radius,
            UiColor color, float alpha) {
        if (color == null || !Float.isFinite(radius) || radius <= 0.0f || alpha <= 0.0f) {
            return;
        }
        drawFilledCircle(root, centerX, centerY, radius,
                color.red(), color.green(), color.blue(), color.alpha() * alpha);
    }

    private void drawFilledCircle(UiRoot root, float centerX, float centerY, float radius,
            float red, float green, float blue, float alpha) {
        if (radius <= 0.0f || alpha <= 0.0f) {
            return;
        }
        drawAntialiasedCapsule(root, centerX, centerX, centerY, radius,
                red, green, blue, alpha);
    }

    private void drawAntialiasedCapsule(UiRoot root,
            float startCenterX, float endCenterX, float centerY, float radius,
            float red, float green, float blue, float alpha) {
        if (root == null || radius <= 0.0f || alpha <= 0.0f) {
            return;
        }
        // Resolve coverage in display pixels because the common UI render target is single-sampled.
        float scale = Math.max(0.25f, root.effectiveUiScale());
        float startCenterPixel = Math.min(startCenterX, endCenterX) * scale;
        float endCenterPixel = Math.max(startCenterX, endCenterX) * scale;
        float centerPixelY = centerY * scale;
        float radiusPixels = radius * scale;
        int firstPixelX = Math.max(0, (int) Math.floor(startCenterPixel - radiusPixels));
        int lastPixelX = Math.min((int) Math.ceil(root.renderWidth()),
                (int) Math.ceil(endCenterPixel + radiusPixels));
        int firstPixelY = Math.max(0, (int) Math.floor(centerPixelY - radiusPixels));
        int lastPixelY = Math.min((int) Math.ceil(root.renderHeight()),
                (int) Math.ceil(centerPixelY + radiusPixels));
        if (currentClip != null) {
            firstPixelX = Math.max(firstPixelX, (int) Math.floor(currentClip.x() * scale));
            lastPixelX = Math.min(lastPixelX, (int) Math.ceil(currentClip.right() * scale));
            firstPixelY = Math.max(firstPixelY, (int) Math.floor(currentClip.y() * scale));
            lastPixelY = Math.min(lastPixelY, (int) Math.ceil(currentClip.bottom() * scale));
        }
        if (lastPixelX <= firstPixelX || lastPixelY <= firstPixelY) {
            return;
        }
        float inverseScale = 1.0f / scale;
        float pixelSize = inverseScale;
        for (int pixelY = firstPixelY; pixelY < lastPixelY; pixelY++) {
            int runCoverage = 0;
            int runStart = firstPixelX;
            for (int pixelX = firstPixelX; pixelX <= lastPixelX; pixelX++) {
                int coverage = pixelX < lastPixelX
                        ? capsuleCoverage(pixelX, pixelY, startCenterPixel, endCenterPixel,
                                centerPixelY, radiusPixels)
                        : -1;
                if (coverage == runCoverage) {
                    continue;
                }
                if (runCoverage > 0) {
                    drawRect(root,
                            runStart * inverseScale, pixelY * inverseScale,
                            (pixelX - runStart) * inverseScale, pixelSize,
                            red, green, blue,
                            alpha * runCoverage / CONTROL_ANTIALIAS_SAMPLE_COUNT);
                }
                runCoverage = coverage;
                runStart = pixelX;
            }
        }
    }

    private int capsuleCoverage(int pixelX, int pixelY,
            float startCenterX, float endCenterX, float centerY, float radius) {
        float sampleCenterX = pixelX + 0.5f;
        float sampleCenterY = pixelY + 0.5f;
        float closestCenterX = Math.max(startCenterX, Math.min(endCenterX, sampleCenterX));
        float centerDistanceX = sampleCenterX - closestCenterX;
        float centerDistanceY = sampleCenterY - centerY;
        float centerDistanceSquared =
                centerDistanceX * centerDistanceX + centerDistanceY * centerDistanceY;
        float innerRadius = Math.max(0.0f, radius - PIXEL_HALF_DIAGONAL);
        if (centerDistanceSquared <= innerRadius * innerRadius) {
            return CONTROL_ANTIALIAS_SAMPLE_COUNT;
        }
        float outerRadius = radius + PIXEL_HALF_DIAGONAL;
        if (centerDistanceSquared >= outerRadius * outerRadius) {
            return 0;
        }
        int covered = 0;
        float radiusSquared = radius * radius;
        float sampleStep = 1.0f / CONTROL_ANTIALIAS_SAMPLES;
        float firstSampleOffset = sampleStep * 0.5f;
        for (int sampleY = 0; sampleY < CONTROL_ANTIALIAS_SAMPLES; sampleY++) {
            float y = pixelY + firstSampleOffset + sampleY * sampleStep;
            float distanceY = y - centerY;
            for (int sampleX = 0; sampleX < CONTROL_ANTIALIAS_SAMPLES; sampleX++) {
                float x = pixelX + firstSampleOffset + sampleX * sampleStep;
                float closestX = Math.max(startCenterX, Math.min(endCenterX, x));
                float distanceX = x - closestX;
                if (distanceX * distanceX + distanceY * distanceY <= radiusSquared) {
                    covered++;
                }
            }
        }
        return covered;
    }

    private void drawFilledTriangle(UiRoot root,
            float x1, float y1, float x2, float y2, float x3, float y3,
            UiColor color, float alpha) {
        if (color == null || alpha <= 0.0f) {
            return;
        }
        if (surfaceClip.active()) {
            drawMaskedTriangle(root, x1, y1, x2, y2, x3, y3, color, alpha);
            return;
        }
        float left = Math.min(x1, Math.min(x2, x3));
        float top = Math.min(y1, Math.min(y2, y3));
        float right = Math.max(x1, Math.max(x2, x3));
        float bottom = Math.max(y1, Math.max(y2, y3));
        if (currentClip != null && (left < currentClip.x() || top < currentClip.y()
                || right > currentClip.right() || bottom > currentClip.bottom())) {
            return;
        }
        useFilledShapes();
        shapes.filledTriangle(
                ndcX(root, x1), ndcY(root, y1, 0.0f),
                ndcX(root, x2), ndcY(root, y2, 0.0f),
                ndcX(root, x3), ndcY(root, y3, 0.0f),
                color.red() * brightness(), color.green() * brightness(), color.blue() * brightness(), color.alpha() * alpha);
    }

    private void drawMaskedTriangle(UiRoot root, float x1, float y1, float x2, float y2, float x3, float y3,
            UiColor color, float alpha) {
        if (y1 > y2) {
            float x = x1;
            x1 = x2;
            x2 = x;
            float y = y1;
            y1 = y2;
            y2 = y;
        }
        if (y2 > y3) {
            float x = x2;
            x2 = x3;
            x3 = x;
            float y = y2;
            y2 = y3;
            y3 = y;
        }
        if (y1 > y2) {
            float x = x1;
            x1 = x2;
            x2 = x;
            float y = y1;
            y1 = y2;
            y2 = y;
        }
        if (y3 <= y1) return;
        float step = rasterStep(root);
        for (float top = y1; top < y3; top += step) {
            float bottom = Math.min(y3, top + step);
            float y = (top + bottom) * 0.5f;
            float longEdge = x1 + (x3 - x1) * (y - y1) / (y3 - y1);
            float shortEdge = y < y2 ? x1 + (x2 - x1) * (y - y1) / (y2 - y1)
                    : x2 + (x3 - x2) * (y - y2) / (y3 - y2);
            drawRect(root, Math.min(longEdge, shortEdge), top, Math.abs(longEdge - shortEdge), bottom - top,
                    color.red(), color.green(), color.blue(), color.alpha() * alpha);
        }
    }

    private UiColor contrastingColor(UiColor color) {
        if (color == null) {
            return UiColor.WHITE;
        }
        float luminance = color.red() * 0.2126f + color.green() * 0.7152f + color.blue() * 0.0722f;
        return luminance > 0.58f ? CONTROL_DARK : UiColor.WHITE;
    }

    private void drawLine(UiRoot root, float x1, float y1, float x2, float y2, UiColor color, float alpha) {
        drawLine(root, x1, y1, x2, y2, 1.0f, color, alpha);
    }

    private void drawLine(UiRoot root, float x1, float y1, float x2, float y2, float width,
            UiColor color, float alpha) {
        if (color == null || alpha <= 0.0f || width <= 0.0f) {
            return;
        }
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float)Math.sqrt(dx * dx + dy * dy);
        if (length <= 0.0001f) {
            float radius = width * 0.5f;
            drawRect(root, x1 - radius, y1 - radius, width, width,
                    color.red(), color.green(), color.blue(), color.alpha() * alpha);
            return;
        }
        if (surfaceClip.active()) {
            float halfNormalX = -dy / length * width * 0.5f;
            float halfNormalY = dx / length * width * 0.5f;
            drawMaskedTriangle(root, x1 - halfNormalX, y1 - halfNormalY,
                    x2 - halfNormalX, y2 - halfNormalY, x2 + halfNormalX, y2 + halfNormalY, color, alpha);
            drawMaskedTriangle(root, x1 - halfNormalX, y1 - halfNormalY,
                    x2 + halfNormalX, y2 + halfNormalY, x1 + halfNormalX, y1 + halfNormalY, color, alpha);
            return;
        }
        float scale = root.effectiveUiScale();
        int bands = Math.max(1, (int)Math.ceil(width * scale));
        float step = 1.0f / scale;
        float normalX = -dy / length;
        float normalY = dx / length;
        float center = (bands - 1) * 0.5f;
        float finalAlpha = color.alpha() * alpha;
        for (int i = 0; i < bands; i++) {
            float offset = (i - center) * step;
            emitClippedLine(root,
                    x1 + normalX * offset, y1 + normalY * offset,
                    x2 + normalX * offset, y2 + normalY * offset,
                    color.red(), color.green(), color.blue(), finalAlpha);
        }
    }

    private void drawPath(UiRoot root, UiPath path, float width, UiColor color, float alpha) {
        if (path == null || path.isEmpty() || color == null || width <= 0.0f || alpha <= 0.0f) {
            return;
        }
        int coordinateIndex = 0;
        float currentX = 0.0f;
        float currentY = 0.0f;
        float subpathX = 0.0f;
        float subpathY = 0.0f;
        boolean hasCurrent = false;
        for (int commandIndex = 0; commandIndex < path.commandCount(); commandIndex++) {
            byte command = path.command(commandIndex);
            if (command == UiPath.MOVE_TO) {
                currentX = path.coordinate(coordinateIndex++);
                currentY = path.coordinate(coordinateIndex++);
                subpathX = currentX;
                subpathY = currentY;
                hasCurrent = true;
            } else if (command == UiPath.LINE_TO) {
                float x = path.coordinate(coordinateIndex++);
                float y = path.coordinate(coordinateIndex++);
                if (hasCurrent) {
                    drawLine(root, currentX, currentY, x, y, width, color, alpha);
                }
                currentX = x;
                currentY = y;
            } else if (command == UiPath.QUADRATIC_TO) {
                float controlX = path.coordinate(coordinateIndex++);
                float controlY = path.coordinate(coordinateIndex++);
                float x = path.coordinate(coordinateIndex++);
                float y = path.coordinate(coordinateIndex++);
                int segments = curveSegments(
                        distance(currentX, currentY, controlX, controlY)
                                + distance(controlX, controlY, x, y));
                float previousX = currentX;
                float previousY = currentY;
                for (int segment = 1; segment <= segments; segment++) {
                    float t = segment / (float)segments;
                    float inverse = 1.0f - t;
                    float nextX = inverse * inverse * currentX
                            + 2.0f * inverse * t * controlX + t * t * x;
                    float nextY = inverse * inverse * currentY
                            + 2.0f * inverse * t * controlY + t * t * y;
                    drawLine(root, previousX, previousY, nextX, nextY, width, color, alpha);
                    previousX = nextX;
                    previousY = nextY;
                }
                currentX = x;
                currentY = y;
            } else if (command == UiPath.CUBIC_TO) {
                float control1X = path.coordinate(coordinateIndex++);
                float control1Y = path.coordinate(coordinateIndex++);
                float control2X = path.coordinate(coordinateIndex++);
                float control2Y = path.coordinate(coordinateIndex++);
                float x = path.coordinate(coordinateIndex++);
                float y = path.coordinate(coordinateIndex++);
                int segments = curveSegments(
                        distance(currentX, currentY, control1X, control1Y)
                                + distance(control1X, control1Y, control2X, control2Y)
                                + distance(control2X, control2Y, x, y));
                float previousX = currentX;
                float previousY = currentY;
                for (int segment = 1; segment <= segments; segment++) {
                    float t = segment / (float)segments;
                    float inverse = 1.0f - t;
                    float inverseSquared = inverse * inverse;
                    float tSquared = t * t;
                    float nextX = inverseSquared * inverse * currentX
                            + 3.0f * inverseSquared * t * control1X
                            + 3.0f * inverse * tSquared * control2X
                            + tSquared * t * x;
                    float nextY = inverseSquared * inverse * currentY
                            + 3.0f * inverseSquared * t * control1Y
                            + 3.0f * inverse * tSquared * control2Y
                            + tSquared * t * y;
                    drawLine(root, previousX, previousY, nextX, nextY, width, color, alpha);
                    previousX = nextX;
                    previousY = nextY;
                }
                currentX = x;
                currentY = y;
            } else if (command == UiPath.CLOSE && hasCurrent) {
                drawLine(root, currentX, currentY, subpathX, subpathY, width, color, alpha);
                currentX = subpathX;
                currentY = subpathY;
            }
        }
    }

    private void emitClippedLine(UiRoot root, float x1, float y1, float x2, float y2,
            float red, float green, float blue, float alpha) {
        UiRect clip = currentClip;
        if (clip != null) {
            if (clip.width() <= 0.0f || clip.height() <= 0.0f) {
                return;
            }
            int code1 = lineOutCode(x1, y1, clip);
            int code2 = lineOutCode(x2, y2, clip);
            boolean accepted = false;
            for (int iteration = 0; iteration < 8; iteration++) {
                if ((code1 | code2) == 0) {
                    accepted = true;
                    break;
                }
                if ((code1 & code2) != 0) {
                    break;
                }
                int outside = code1 != 0 ? code1 : code2;
                float x;
                float y;
                if ((outside & 8) != 0) {
                    if (Float.compare(y2, y1) == 0) {
                        break;
                    }
                    y = clip.bottom();
                    x = x1 + (x2 - x1) * (y - y1) / (y2 - y1);
                } else if ((outside & 4) != 0) {
                    if (Float.compare(y2, y1) == 0) {
                        break;
                    }
                    y = clip.y();
                    x = x1 + (x2 - x1) * (y - y1) / (y2 - y1);
                } else if ((outside & 2) != 0) {
                    if (Float.compare(x2, x1) == 0) {
                        break;
                    }
                    x = clip.right();
                    y = y1 + (y2 - y1) * (x - x1) / (x2 - x1);
                } else {
                    if (Float.compare(x2, x1) == 0) {
                        break;
                    }
                    x = clip.x();
                    y = y1 + (y2 - y1) * (x - x1) / (x2 - x1);
                }
                if (outside == code1) {
                    x1 = x;
                    y1 = y;
                    code1 = lineOutCode(x1, y1, clip);
                } else {
                    x2 = x;
                    y2 = y;
                    code2 = lineOutCode(x2, y2, clip);
                }
            }
            if (!accepted) {
                return;
            }
        }
        useShapes();
        shapes.line(ndcX(root, x1), ndcY(root, y1, 0.0f),
                ndcX(root, x2), ndcY(root, y2, 0.0f),
                red * brightness(), green * brightness(), blue * brightness(), alpha);
    }

    private int lineOutCode(float x, float y, UiRect clip) {
        int code = 0;
        if (x < clip.x()) {
            code |= 1;
        } else if (x > clip.right()) {
            code |= 2;
        }
        if (y < clip.y()) {
            code |= 4;
        } else if (y > clip.bottom()) {
            code |= 8;
        }
        return code;
    }

    private int curveSegments(float controlLength) {
        return Math.max(4, Math.min(64, (int)Math.ceil(controlLength / 10.0f)));
    }

    private float distance(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        return (float)Math.sqrt(dx * dx + dy * dy);
    }

    private boolean usesInternalBackground(UiNode node) {
        if (node == null) {
            return false;
        }
        UiNodeType type = node.type();
        return type == UiNodeType.CHECKBOX
                || type == UiNodeType.JOYSTICK
                || type == UiNodeType.SWITCH
                || type == UiNodeType.RADIO_BUTTON
                || type == UiNodeType.SLIDER
                || type == UiNodeType.PROGRESS_BAR
                || type == UiNodeType.LOADING_BAR
                || type == UiNodeType.LOADING_SPINNER
                || type == UiNodeType.DIVIDER
                || type == UiNodeType.COLLAPSE_BAR;
    }

    private UiStyle controlStyle(UiRoot root, UiNode node) {
        UiStyle style = root.styleFor(node);
        return style != null ? UiRoot.stateStyle(node, style) : null;
    }

    private UiColor drawableColor(UiDrawable drawable, UiColor fallback) {
        return drawable != null && drawable.type() == UiDrawableType.COLOR && drawable.color() != null
                ? drawable.color()
                : fallback;
    }

    private UiRect nodeClip(UiNode node, UiRect inheritedClip) {
        UiRect clip = inheritedClip;
        if (node.type() == UiNodeType.SCROLL || node.type() == UiNodeType.TEXT_FIELD
                || node.type() == UiNodeType.TEXT_AREA || node.type() == UiNodeType.TABS
                || node.modifier().clipsToBounds()) {
            UiRect bounds = node.bounds();
            clip = intersect(node, clip, node.rendererRect(42,
                    node.renderX(bounds.x()), node.renderY(bounds.y()),
                    node.renderWidth(bounds.width()), node.renderHeight(bounds.height())));
        }
        return clip;
    }

    private UiRect localClip(UiNode node, UiRect worldClip) {
        if (worldClip == null) return null;
        float x = node.localX(worldClip.x());
        float y = node.localY(worldClip.y());
        if (!Float.isFinite(x) || !Float.isFinite(y)) return node.rendererRect(43, 0, 0, 0, 0);
        return node.rendererRect(43, x, y,
                Math.max(0, node.localX(worldClip.right()) - x),
                Math.max(0, node.localY(worldClip.bottom()) - y));
    }

    private UiRect intersect(UiNode node, UiRect clip, UiRect rect) {
        if (rect == null || rect.width() <= 0.0f || rect.height() <= 0.0f) {
            float x = rect != null ? rect.x() : 0.0f;
            float y = rect != null ? rect.y() : 0.0f;
            return node.rendererRect(2, x, y, 0.0f, 0.0f);
        }
        if (clip == null) {
            return rect;
        }
        float x = Math.max(clip.x(), rect.x());
        float y = Math.max(clip.y(), rect.y());
        float right = Math.min(clip.right(), rect.right());
        float bottom = Math.min(clip.bottom(), rect.bottom());
        if (right <= x || bottom <= y) {
            return node.rendererRect(2, x, y, 0.0f, 0.0f);
        }
        return node.rendererRect(2, x, y, right - x, bottom - y);
    }

    private void renderDebugLines(UiRoot root, UiNode node) {
        if (!node.visible()) {
            return;
        }
        UiNode previousNode = drawingNode;
        drawingNode = node;
        drawOutline(root, node.bounds(), debugColor(node));
        if (node.type() == UiNodeType.WINDOW) {
            drawOutline(root, root.windowTitleBar(node), DEBUG_WINDOW_TITLE);
            drawOutline(root, root.windowResizeHandle(node), DEBUG_WINDOW_RESIZE);
        }
        ArrayView<UiNode> children = root.renderChildren(node);
        for (int i = 0; i < children.size(); i++) {
            renderDebugLines(root, children.get(i));
        }
        drawingNode = previousNode;
    }

    private void drawOutline(UiRoot root, UiRect rect, UiColor color) {
        if (rect == null || rect.width() <= 0.0f || rect.height() <= 0.0f || color == null || color.alpha() <= 0.0f) {
            return;
        }
        float scale = root.effectiveUiScale();
        float pixel = 1.0f / Math.max(0.25f, scale);
        float maxRight = root.renderWidth() / Math.max(0.25f, scale);
        float maxBottom = root.renderHeight() / Math.max(0.25f, scale);
        float edgeTolerance = pixel * 0.5f;
        float x = rect.x();
        float y = rect.y();
        float right = rect.right();
        float bottom = rect.bottom();
        if (x <= edgeTolerance) {
            x += pixel;
        }
        if (y <= edgeTolerance) {
            y += pixel;
        }
        if (right >= maxRight - edgeTolerance) {
            right -= pixel;
        }
        if (bottom >= maxBottom - edgeTolerance) {
            bottom -= pixel;
        }
        float width = Math.max(0.0f, right - x);
        float height = Math.max(0.0f, bottom - y);
        useShapes();
        shapes.rect(ndcX(root, x), ndcY(root, y, height), ndcWidth(root, width), ndcHeight(root, height),
                color.red(), color.green(), color.blue(), color.alpha());
    }

    private UiColor debugColor(UiNode node) {
        if (node.invalid()) {
            return DEBUG_INVALID;
        }
        if (node.focused()) {
            return DEBUG_FOCUSED;
        }
        if (node.hovered()) {
            return DEBUG_HOVERED;
        }
        if (node.type() == UiNodeType.WINDOW) {
            return DEBUG_WINDOW;
        }
        if (node.type() == UiNodeType.BUTTON || node.type() == UiNodeType.CHECKBOX
                || node.type() == UiNodeType.SLIDER || node.type() == UiNodeType.PROGRESS_BAR
                || node.type() == UiNodeType.TABS || node.type() == UiNodeType.TEXT_FIELD
                || node.type() == UiNodeType.TEXT_AREA) {
            return DEBUG_CONTROL;
        }
        if (node.type() == UiNodeType.MODAL || node.type() == UiNodeType.POPUP || node.type() == UiNodeType.TOOLTIP) {
            return DEBUG_OVERLAY;
        }
        return DEBUG_DEFAULT;
    }

    private void drawTextAreaBitmapText(UiRoot root, BitmapFont font, String text, UiRect bounds, UiTextStyle style,
            float alpha, float scrollX, float scrollY) {
        float x = bounds.x() - scrollX;
        float y = bounds.y() - scrollY;
        float lineHeight = textLineHeight(root, style);
        int start = 0;
        int lineIndex = 0;
        String value = text != null ? text : "";
        for (int i = 0; i <= value.length(); i++) {
            if (i == value.length() || value.charAt(i) == '\n') {
                drawBitmapLine(root, font, value, start, i, x,
                        y + lineIndex * lineHeight, style.size(), style.color(), alpha);
                start = i + 1;
                lineIndex++;
            }
        }
    }

    private void drawBitmapText(UiRoot root, BitmapFont font, String text, UiNode node, UiRect bounds, UiTextStyle style,
            float alpha) {
        boolean field = node.type() == UiNodeType.TEXT_FIELD;
        float maxWidth = !field && (style.wrap() || style.ellipsis()) ? bounds.width() : 0.0f;
        float x = bounds.x() - (field ? ((UiTextFieldModel)node.descriptor()).scrollX() : 0);
        BitmapFontLayout layout = root.textLayout(node, text, style, maxWidth);
        if (layout == null) {
            return;
        }
        float y = bounds.y() + Math.max(0.0f, (bounds.height() - layout.height()) * 0.5f);
        if (style.shadowColor().alpha() > 0.0f && style.shadowOffset() != 0.0f) {
            drawBitmapTextLines(root, font, layout, x + style.shadowOffset(),
                    y + style.shadowOffset(), style, style.shadowColor(), alpha, bounds.width());
        }
        if (style.outlineColor().alpha() > 0.0f && style.outlineWidth() > 0.0f) {
            float outline = style.outlineWidth();
            drawBitmapTextLines(root, font, layout, x - outline, y, style,
                    style.outlineColor(), alpha, bounds.width());
            drawBitmapTextLines(root, font, layout, x + outline, y, style,
                    style.outlineColor(), alpha, bounds.width());
            drawBitmapTextLines(root, font, layout, x, y - outline, style,
                    style.outlineColor(), alpha, bounds.width());
            drawBitmapTextLines(root, font, layout, x, y + outline, style,
                    style.outlineColor(), alpha, bounds.width());
        }
        drawBitmapTextLines(root, font, layout, x, y, style, style.color(), alpha, bounds.width());
    }

    private void drawBitmapTextLines(UiRoot root, BitmapFont font, BitmapFontLayout layout, float x, float y,
            UiTextStyle style, UiColor color, float alpha, float availableWidth) {
        ArrayView<String> lines = layout.lines();
        for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
            String line = lines.get(lineIndex);
            float lineX = alignedLineX(x, layout.lineWidth(lineIndex), style.align(), availableWidth);
            drawBitmapLine(root, font, line, lineX, y + lineIndex * layout.lineHeight(), style.size(), color, alpha);
        }
    }

    private void drawBitmapLine(UiRoot root, BitmapFont font, String text, float x, float y, float size,
            UiColor color, float alpha) {
        drawBitmapLine(root, font, text, 0, text != null ? text.length() : 0, x, y, size, color, alpha);
    }

    private void drawBitmapLine(UiRoot root, BitmapFont font, String text, int start, int end, float x, float y,
            float size, UiColor color, float alpha) {
        if (text == null || color == null || color.alpha() <= 0.0f || alpha <= 0.0f) {
            return;
        }
        int safeStart = Math.max(0, Math.min(start, text.length()));
        int safeEnd = Math.max(safeStart, Math.min(end, text.length()));
        float scale = font.scale(size);
        float displayScale = root.effectiveUiScale();
        float cursor = x;
        int previous = -1;
        for (int i = safeStart; i < safeEnd;) {
            int codePoint = text.codePointAt(i);
            BitmapFontGlyph glyph = font.glyph(codePoint);
            if (glyph == null) {
                cursor += size * 0.5f;
                previous = -1;
                i += Character.charCount(codePoint);
                continue;
            }
            if (previous >= 0) {
                cursor += font.kerning(previous, codePoint) * scale;
            }
            TextureRegion region = glyph.region();
            float glyphX = snapToDisplayPixel(cursor + glyph.xOffset() * scale, displayScale);
            float glyphY = snapToDisplayPixel(y + glyph.yOffset() * scale, displayScale);
            float glyphWidth = snapSizeToDisplayPixel(region.width() * scale, displayScale);
            float glyphHeight = snapSizeToDisplayPixel(region.height() * scale, displayScale);
            drawRegion(root, region, glyphX, glyphY, glyphWidth, glyphHeight,
                    color.red(), color.green(), color.blue(), color.alpha() * alpha);
            cursor += glyph.xAdvance() * scale;
            previous = codePoint;
            i += Character.charCount(codePoint);
        }
    }

    private float snapToDisplayPixel(float value, float displayScale) {
        float scale = Math.max(0.25f, displayScale);
        return Math.round(value * scale) / scale;
    }

    private float snapSizeToDisplayPixel(float value, float displayScale) {
        if (value <= 0.0f) {
            return value;
        }
        float scale = Math.max(0.25f, displayScale);
        return Math.max(1.0f / scale, Math.round(value * scale) / scale);
    }

    private float alignedLineX(float x, float lineWidth, UiTextAlign align, float availableWidth) {
        if (align == UiTextAlign.CENTER) {
            return x + (availableWidth - lineWidth) * 0.5f;
        }
        if (align == UiTextAlign.END) {
            return x + availableWidth - lineWidth;
        }
        return x;
    }

    private void drawGlyphRows(UiRoot root, long rows, float x, float y, float red, float green, float blue,
            float alpha) {
        for (int row = 0; row < FALLBACK_GLYPH_ROWS; row++) {
            int bits = glyphRow(rows, row);
            int column = 0;
            while (column < FALLBACK_GLYPH_COLUMNS) {
                while (column < FALLBACK_GLYPH_COLUMNS && !glyphColumnSet(bits, column)) {
                    column++;
                }
                int start = column;
                while (column < FALLBACK_GLYPH_COLUMNS && glyphColumnSet(bits, column)) {
                    column++;
                }
                if (column > start) {
                    drawRect(root, x + start, y + row, column - start, 1.0f, red, green, blue, alpha);
                }
            }
        }
    }

    static long fallbackGlyphRows(int codePoint) {
        if (!Character.isBmpCodePoint(codePoint)) {
            return UNKNOWN_FALLBACK_GLYPH;
        }
        char glyph = fallbackGlyphChar((char) codePoint);
        if (glyph == '\n') {
            return FALLBACK_GLYPH_NEWLINE;
        }
        if (glyph == ' ') {
            return FALLBACK_GLYPH_SPACE;
        }
        return glyph(glyph);
    }

    private static char fallbackGlyphChar(char c) {
        if (c >= 'a' && c <= 'z') {
            return (char) (c - ('a' - 'A'));
        }
        return c;
    }

    private static long glyph(char c) {
        switch (c) {
            case 'A': return rows(14, 17, 17, 31, 17, 17, 17);
            case 'B': return rows(30, 17, 17, 30, 17, 17, 30);
            case 'C': return rows(14, 17, 16, 16, 16, 17, 14);
            case 'D': return rows(30, 17, 17, 17, 17, 17, 30);
            case 'E': return rows(31, 16, 16, 30, 16, 16, 31);
            case 'F': return rows(31, 16, 16, 30, 16, 16, 16);
            case 'G': return rows(14, 17, 16, 23, 17, 17, 14);
            case 'H': return rows(17, 17, 17, 31, 17, 17, 17);
            case 'I': return rows(14, 4, 4, 4, 4, 4, 14);
            case 'J': return rows(7, 2, 2, 2, 18, 18, 12);
            case 'K': return rows(17, 18, 20, 24, 20, 18, 17);
            case 'L': return rows(16, 16, 16, 16, 16, 16, 31);
            case 'M': return rows(17, 27, 21, 21, 17, 17, 17);
            case 'N': return rows(17, 25, 21, 19, 17, 17, 17);
            case 'O': return rows(14, 17, 17, 17, 17, 17, 14);
            case 'P': return rows(30, 17, 17, 30, 16, 16, 16);
            case 'Q': return rows(14, 17, 17, 17, 21, 18, 13);
            case 'R': return rows(30, 17, 17, 30, 20, 18, 17);
            case 'S': return rows(15, 16, 16, 14, 1, 1, 30);
            case 'T': return rows(31, 4, 4, 4, 4, 4, 4);
            case 'U': return rows(17, 17, 17, 17, 17, 17, 14);
            case 'V': return rows(17, 17, 17, 17, 17, 10, 4);
            case 'W': return rows(17, 17, 17, 21, 21, 21, 10);
            case 'X': return rows(17, 17, 10, 4, 10, 17, 17);
            case 'Y': return rows(17, 17, 10, 4, 4, 4, 4);
            case 'Z': return rows(31, 1, 2, 4, 8, 16, 31);
            case '0': return rows(14, 17, 19, 21, 25, 17, 14);
            case '1': return rows(4, 12, 4, 4, 4, 4, 14);
            case '2': return rows(14, 17, 1, 2, 4, 8, 31);
            case '3': return rows(30, 1, 1, 14, 1, 1, 30);
            case '4': return rows(2, 6, 10, 18, 31, 2, 2);
            case '5': return rows(31, 16, 16, 30, 1, 1, 30);
            case '6': return rows(14, 16, 16, 30, 17, 17, 14);
            case '7': return rows(31, 1, 2, 4, 8, 8, 8);
            case '8': return rows(14, 17, 17, 14, 17, 17, 14);
            case '9': return rows(14, 17, 17, 15, 1, 1, 14);
            case ':': return rows(0, 4, 4, 0, 4, 4, 0);
            case '.': return rows(0, 0, 0, 0, 0, 12, 12);
            case '-': return rows(0, 0, 0, 31, 0, 0, 0);
            case '_': return rows(0, 0, 0, 0, 0, 0, 31);
            case '/': return rows(1, 2, 2, 4, 8, 8, 16);
            default: return UNKNOWN_FALLBACK_GLYPH;
        }
    }

    private static int glyphRow(long rows, int row) {
        int shift = (FALLBACK_GLYPH_ROWS - 1 - row) * FALLBACK_GLYPH_COLUMNS;
        return (int) ((rows >> shift) & 31L);
    }

    private static boolean glyphColumnSet(int bits, int column) {
        return (bits & (1 << (FALLBACK_GLYPH_COLUMNS - 1 - column))) != 0;
    }

    private static long rows(int a, int b, int c, int d, int e, int f, int g) {
        return ((long) a << 30)
                | ((long) b << 25)
                | ((long) c << 20)
                | ((long) d << 15)
                | ((long) e << 10)
                | ((long) f << 5)
                | (long) g;
    }

    private UiDrawable defaultBackground(UiNode node) {
        if (node.type() == UiNodeType.BUTTON) {
            if (!node.modifier().enabled()) {
                return BUTTON_DISABLED_BACKGROUND;
            }
            return node.pressed() ? BUTTON_PRESSED_BACKGROUND
                    : node.hovered() ? BUTTON_HOVERED_BACKGROUND : BUTTON_BACKGROUND;
        }
        if (node.type() == UiNodeType.PANEL) {
            return PANEL_BACKGROUND;
        }
        if (node.type() == UiNodeType.WINDOW) {
            return WINDOW_BACKGROUND;
        }
        if (node.type() == UiNodeType.TEXT_FIELD || node.type() == UiNodeType.TEXT_AREA) {
            return node.focused() ? TEXT_INPUT_FOCUSED_BACKGROUND : TEXT_INPUT_BACKGROUND;
        }
        if (node.type() == UiNodeType.TABS) {
            return TABS_BACKGROUND;
        }
        return UiDrawable.none();
    }

    private float sliderProgress(UiRoot root, UiNode node) {
        Object descriptor = node.descriptor();
        if (!(descriptor instanceof UiSliderModel)) {
            return 0.0f;
        }
        UiRange range = ((UiSliderModel) descriptor).range();
        float span = Math.max(0.0001f, range.maximum() - range.minimum());
        return (range.clamp(root.sliderDisplayValue(node)) - range.minimum()) / span;
    }

    private float progressValue(UiNode node) {
        Object descriptor = node.descriptor();
        if (!(descriptor instanceof UiProgressBarModel)) {
            return Math.max(0.0f, Math.min(1.0f, node.floatValue()));
        }
        UiRange range = ((UiProgressBarModel) descriptor).range();
        float span = Math.max(0.0001f, range.maximum() - range.minimum());
        return (range.clamp(node.floatValue()) - range.minimum()) / span;
    }

    private float textAreaScrollY(UiNode node) {
        if (node.scrollState() != null) {
            return node.scrollState().y();
        }
        return 0.0f;
    }

    private float textAreaScrollX(UiNode node) {
        if (node.scrollState() != null) {
            return node.scrollState().x();
        }
        return 0.0f;
    }

    private int lineStart(String value, int targetLine) {
        String text = value != null ? value : "";
        if (targetLine <= 0) {
            return 0;
        }
        int line = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                line++;
                if (line == targetLine) {
                    return i + 1;
                }
            }
        }
        return text.length();
    }

    private int lineEnd(String value, int start) {
        String text = value != null ? value : "";
        int index = Math.max(0, Math.min(start, text.length()));
        while (index < text.length() && text.charAt(index) != '\n') {
            index++;
        }
        return index;
    }

    private int lineIndexForOffset(String value, int offset) {
        String text = value != null ? value : "";
        int clamped = Math.max(0, Math.min(offset, text.length()));
        int line = 0;
        for (int i = 0; i < clamped; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    private float textLineHeight(UiRoot root, UiTextStyle style) {
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        BitmapFont font = root.textFont(actual);
        if (font != null) {
            return Math.max(actual.lineHeight(), font.lineHeight(actual.size()));
        }
        return Math.max(10.0f, actual.lineHeight());
    }

    private float textWidth(UiRoot root, String text, UiTextStyle style) {
        return textWidth(root, text, 0, text != null ? text.length() : 0, style);
    }

    private float textWidth(UiRoot root, String text, int start, int end, UiTextStyle style) {
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        int safeStart = text != null ? Math.max(0, Math.min(start, text.length())) : 0;
        int safeEnd = text != null ? Math.max(safeStart, Math.min(end, text.length())) : 0;
        BitmapFont font = root.textFont(actual);
        if (font != null) {
            float scale = font.scale(actual.size());
            float width = 0.0f;
            int previous = -1;
            for (int i = safeStart; i < safeEnd;) {
                int codePoint = text.codePointAt(i);
                BitmapFontGlyph glyph = font.glyph(codePoint);
                if (glyph == null) {
                    width += actual.size() * 0.5f;
                    previous = -1;
                    i += Character.charCount(codePoint);
                    continue;
                }
                if (previous >= 0) {
                    width += font.kerning(previous, codePoint) * scale;
                }
                width += glyph.xAdvance() * scale;
                previous = codePoint;
                i += Character.charCount(codePoint);
            }
            return width;
        }
        return text.codePointCount(safeStart, safeEnd) * 8.0f;
    }

    private boolean isTextInput(UiNode node) {
        return node != null && (node.type() == UiNodeType.TEXT_FIELD || node.type() == UiNodeType.TEXT_AREA);
    }

    private float combinedAlpha(float parentAlpha, float localAlpha) {
        return Math.max(0.0f, Math.min(1.0f, parentAlpha * localAlpha));
    }

    private float ndcX(UiRoot root, UiRect rect) {
        return ndcX(root, rect.x());
    }

    private float ndcX(UiRoot root, float x) {
        if (drawingNode != null) x = drawingNode.renderX(x);
        float width = Math.max(1.0f, root.renderWidth());
        float scale = root.effectiveUiScale();
        return x * scale / width * 2.0f - 1.0f;
    }

    private float ndcY(UiRoot root, UiRect rect) {
        return ndcY(root, rect.y(), rect.height());
    }

    private float ndcY(UiRoot root, float y, float heightValue) {
        if (drawingNode != null) {
            y = drawingNode.renderY(y);
            heightValue = drawingNode.renderHeight(heightValue);
        }
        float height = Math.max(1.0f, root.renderHeight());
        float scale = root.effectiveUiScale();
        return 1.0f - (y + heightValue) * scale / height * 2.0f;
    }

    private float ndcWidth(UiRoot root, UiRect rect) {
        return ndcWidth(root, rect.width());
    }

    private float ndcWidth(UiRoot root, float widthValue) {
        if (drawingNode != null) widthValue = drawingNode.renderWidth(widthValue);
        float width = Math.max(1.0f, root.renderWidth());
        return widthValue * root.effectiveUiScale() / width * 2.0f;
    }

    private float ndcHeight(UiRoot root, UiRect rect) {
        return ndcHeight(root, rect.height());
    }

    private float ndcHeight(UiRoot root, float heightValue) {
        if (drawingNode != null) heightValue = drawingNode.renderHeight(heightValue);
        float height = Math.max(1.0f, root.renderHeight());
        return heightValue * root.effectiveUiScale() / height * 2.0f;
    }

    /**
     * Releases resources held by this instance.
     */
    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        resetCustomDraws();
        customTextDraws.clear();
        customImageDraws.clear();
        if (shapes != null) {
            shapes.dispose();
        }
        if (batch != null) {
            batch.dispose();
        }
    }

    /**
     * Returns whether this instance has already been disposed.
     *
     * @return true if disposed is enabled or true; false otherwise
     */
    @Override
    public boolean isDisposed() {
        return disposed;
    }


    /**
     * Represents a custom image draw.
     *
     * @author xpenatan
     */
    private static final class CustomImageDraw {
        UiNode node;
        TextureRegion region;
        float x;
        float y;
        float width;
        float height;
        float red;
        float green;
        float blue;
        float alpha;

        void set(UiNode node, TextureRegion region, float x, float y, float width, float height,
                float red, float green, float blue, float alpha) {
            this.node = node;
            this.region = region;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
        }

        void clear() {
            node = null;
            region = null;
        }
    }

    /**
     * Represents a custom text draw.
     *
     * @author xpenatan
     */
    private static final class CustomTextDraw {
        UiNode node;
        String text;
        UiRect bounds;
        UiTextStyle style;
        float alpha;

        void set(UiNode node, String text, UiRect bounds, UiTextStyle style, float alpha) {
            this.node = node;
            this.text = text;
            this.bounds = bounds;
            this.style = style;
            this.alpha = alpha;
        }

        void clear() {
            node = null;
            text = null;
            bounds = null;
            style = null;
        }
    }

    private void queueCustomText(UiNode node, String text, UiRect bounds, UiTextStyle style, float alpha) {
        CustomTextDraw draw;
        if (customTextDrawCount == customTextDraws.size()) {
            draw = new CustomTextDraw();
            customTextDraws.add(draw);
        }
        else {
            draw = customTextDraws.get(customTextDrawCount);
        }
        customTextDrawCount++;
        draw.set(node, text, bounds, style, alpha);
    }

    private void resetCustomDraws() {
        for (int i = 0; i < customTextDrawCount; i++) {
            customTextDraws.get(i).clear();
        }
        for (int i = 0; i < customImageDrawCount; i++) {
            customImageDraws.get(i).clear();
        }
        customTextDrawCount = 0;
        customImageDrawCount = 0;
    }

    private final class CustomDrawContext implements UiDrawContext {
        private UiRoot root;
        private UiNode node;
        private float alpha;

        CustomDrawContext configure(UiRoot root, UiNode node, float alpha) {
            this.root = root;
            this.node = node;
            this.alpha = alpha;
            return this;
        }

        @Override
        public void beginLayer() {
            finishCustomLayer(root, node);
        }

        @Override
        public void rect(UiRect bounds, UiColor color) {
            if (color != null) {
                drawRect(root, bounds, color.red(), color.green(), color.blue(), color.alpha() * alpha);
            }
        }

        @Override
        public void circle(float centerX, float centerY, float radius, UiColor color) {
            drawFilledCircle(root, centerX, centerY, radius, color, alpha);
        }

        @Override
        public void rect(float x, float y, float width, float height, UiColor color) {
            if (color != null) {
                drawRect(root, x, y, width, height,
                        color.red(), color.green(), color.blue(), color.alpha() * alpha);
            }
        }

        @Override
        public void image(TextureRegion region, UiRect bounds, UiColor color) {
            if (bounds != null) {
                queueCustomImage(node, region, bounds.x(), bounds.y(), bounds.width(), bounds.height(), color, alpha);
            }
        }

        @Override
        public void image(TextureRegion region, float x, float y, float width, float height, UiColor color) {
            queueCustomImage(node, region, x, y, width, height, color, alpha);
        }

        @Override
        public void line(float x1, float y1, float x2, float y2, float width, UiColor color) {
            drawLine(root, x1, y1, x2, y2, width, color, alpha);
        }

        @Override
        public void path(UiPath path, float width, UiColor color) {
            drawPath(root, path, width, color, alpha);
        }

        @Override
        public void text(String text, UiRect bounds, UiTextStyle style) {
            UiTextStyle actualStyle = style != null ? style : UiTextStyle.text();
            queueCustomText(node, text, bounds, actualStyle, alpha);
        }

    }
}
