package io.github.libfdx.ui;

import io.github.libfdx.collections.Array;
import io.github.libfdx.collections.ArrayView;
import io.github.libfdx.collections.ObjectIterable;
import io.github.libfdx.collections.ObjectIterator;
import io.github.libfdx.collections.OrderedMap;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.internal.Cleanup;
import io.github.libfdx.display.Display;
import io.github.libfdx.files.FileSystem;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.input.Input;
import io.github.libfdx.input.InputRouter;
import io.github.libfdx.input.Key;
import io.github.libfdx.input.KeyEvent;
import io.github.libfdx.input.MouseButton;
import io.github.libfdx.input.PointerEvent;
import io.github.libfdx.input.PointerType;
import io.github.libfdx.input.TextInputEvent;
import io.github.libfdx.input.TextInputRequest;
import io.github.libfdx.input.TextInputType;
import io.github.libfdx.graphics.g2d.BitmapFont;
import io.github.libfdx.graphics.g2d.BitmapFontGlyph;
import io.github.libfdx.graphics.g2d.BitmapFontLayout;
import java.util.Arrays;

/**
 * Represents an ui root.
 *
 * @author xpenatan
 */
public final class UiRoot implements Disposable, UiStateListener {
    private static final UiModifier ROOT_MODIFIER = UiModifier.none().fill();
    private static final int WINDOW_POINTER_NONE = 0;
    private static final int WINDOW_POINTER_DRAG = 1;
    private static final int WINDOW_POINTER_RESIZE = 2;
    private static final int SCROLL_POINTER_NONE = 0;
    private static final int SCROLL_POINTER_VERTICAL = 1;
    private static final int SCROLL_POINTER_HORIZONTAL = 2;
    private static final int SCROLL_POINTER_BODY = 3;
    private static final float CHECKBOX_SIZE = 20.0f;
    private static final float CHECKBOX_LABEL_GAP = 8.0f;
    private static final float SWITCH_WIDTH = 48.0f;
    private static final float SWITCH_HEIGHT = 28.0f;
    private static final float RADIO_SIZE = 28.0f;
    private static final float COLLAPSE_HEADER_HEIGHT = 44.0f;
    private static final float WINDOW_TITLE_HEIGHT = 30.0f;
    private static final float WINDOW_RESIZE_HANDLE = 18.0f;
    private static final float SCROLLBAR_HIT_SIZE = 12.0f;
    private static final float SCROLLBAR_MIN_THUMB = 22.0f;
    private static final float SCROLL_BODY_DRAG_SLOP = 8.0f;
    private static final float TOUCH_TEXT_AREA_DRAG_SLOP = 8.0f;
    private static final int RECT_WINDOW_TITLE = 3;
    private static final int RECT_WINDOW_RESIZE = 4;
    private static final int RECT_TEXT_INPUT = 5;
    private static final int RECT_TEXT_CARET = 6;
    private static final int RECT_SCROLL_VERTICAL_TRACK = 7;
    private static final int RECT_SCROLL_HORIZONTAL_TRACK = 8;
    private static final int RECT_SCROLL_VERTICAL_THUMB = 9;
    private static final int RECT_SCROLL_HORIZONTAL_THUMB = 10;
    private static final int RECT_PLATFORM_TEXT_INPUT = 11;
    private static final int RECT_TAB_BASE = 16;
    private static final int RECT_LAYOUT_AREA = 32;
    private static final int RECT_LAYOUT_TARGET = 33;
    private static final int RECT_LAYOUT_ANIMATED_SIZE = 34;
    private static final int RECT_LAYOUT_INNER = 35;
    private static final int RECT_LAYOUT_SCROLLED = 36;
    private static final int RECT_LAYOUT_CHILD_INPUT = 37;
    private static final int RECT_LAYOUT_WINDOW_AREA = 38;
    private static final int RECT_LAYOUT_WINDOW_TARGET = 39;
    private static final int RECT_LAYOUT_OVERLAY_TARGET = 40;
    private static final int RECT_LAYOUT_ROOT = 41;
    private static final int SIZE_PREFERRED_BASE = 0;
    private static final int SIZE_PREFERRED_RESULT = 1;
    private static final int SIZE_TEXT = 2;
    private static final int SIZE_TEXT_AREA = 3;
    private static final int SIZE_COLUMN = 4;
    private static final int SIZE_ROW = 5;
    private static final int SIZE_TABS = 6;
    private static final int SIZE_ANIMATION_TARGET = 7;
    private static final int KEY_CONTENT_SIZE_ANIMATION = 0;
    private static final int KEY_PLACEMENT_ANIMATION = 1;

    private final FileSystem files;
    private final Display display;
    private final GraphicsContext graphics;
    private final UiTextEngine textEngine;
    private final OrderedMap<String, UiNode> retainedNodes = new OrderedMap<String, UiNode>();
    private final Array<UiNode> retainedNodeValues = new Array<UiNode>();
    private final Array<UiNode> renderAnimationNodes = new Array<UiNode>();
    private final Array<UiObservableState> observedStateValues = new Array<UiObservableState>();
    private final OrderedMap<String, UiAnimatable<?>> animatables = new OrderedMap<String, UiAnimatable<?>>();
    private final Array<String> animatableKeys = new Array<String>();
    private final Array<UiAnimatable<?>> animatableValues = new Array<UiAnimatable<?>>();
    private final OrderedMap<String, UiFloatAnimatable> floatAnimatables =
            new OrderedMap<String, UiFloatAnimatable>();
    private final Array<String> floatAnimatableKeys = new Array<String>();
    private final Array<UiFloatAnimatable> floatAnimatableValues = new Array<UiFloatAnimatable>();
    private final OrderedMap<String, UiScrollState> scrollStates = new OrderedMap<String, UiScrollState>();
    private final OrderedMap<String, UiListState> listStates = new OrderedMap<String, UiListState>();
    private final Array<String> scrollStateKeys = new Array<String>();
    private final Array<String> listStateKeys = new Array<String>();
    private final OrderedMap<String, UiRect> tooltipAnchors = new OrderedMap<String, UiRect>();
    private final Array<String> unusedNodeIdentities = new Array<String>();
    private final Array<UiNode> focusableNodes = new Array<UiNode>();
    private final Array<UiNode> modalStack = new Array<UiNode>();
    private final Array<UiNode> modalPreviousFocus = new Array<UiNode>();
    private UiNode activeModal;
    private UiNode activePopup;
    private UiScope[] compositionScopes = new UiScope[64];
    private Array<?>[] compositionLists = new Array<?>[8];
    private int compositionScopeCount;
    private int compositionListCount;
    private final UiInputHandler inputHandler = new UiInputHandler(this);
    private final boolean feedbackOnly;
    private final HitResult hitResult = new HitResult();
    private final UiPointerEvent surfacePointerEvent = new UiPointerEvent();
    private UiTheme theme = UiTheme.dark();
    private UiRenderer renderer;
    private Input input;
    private InputRouter inputRouter;
    private UiContent content;
    private UiNode rootNode;
    private UiNode hoveredNode;
    private UiNode pressedNode;
    private int feedbackPointerId;
    private PointerType feedbackPointerType;
    private float feedbackSliderValue;
    private UiNode focusedNode;
    private static final class HeldPointer {
        int id;
        PointerType type;
        UiNode node;
        UiHoldState state;
    }

    private final Array<HeldPointer> heldPointers = new Array<>();
    private UiNode capturedSurfaceNode;
    private int capturedSurfacePointerId;
    private PointerType capturedSurfacePointerType = PointerType.MOUSE;
    private MouseButton capturedSurfaceButton = MouseButton.UNKNOWN;
    private long capturedSurfaceTimeNanos;
    private float capturedSurfaceX;
    private float capturedSurfaceY;
    private UiNode tooltipHoverNode;
    private float tooltipHoverStartSeconds;
    private float tooltipWakeSeconds = -1.0f;
    private UiInsets safeArea = UiInsets.ZERO;
    private UiRect viewport;
    private float uiScale = 1.0f;
    private boolean autoUiScale = true;
    private boolean debugLines;
    private float animationScale = 1.0f;
    private UiWindowState activeWindowState;
    private UiNode activeWindowNode;
    private int activeWindowPointerMode = WINDOW_POINTER_NONE;
    private UiRect activeWindowArea = UiRect.ZERO;
    private float activeWindowStartPointerX;
    private float activeWindowStartPointerY;
    private float activeWindowStartX;
    private float activeWindowStartY;
    private float activeWindowStartWidth;
    private float activeWindowStartHeight;
    private UiNode activeScrollNode;
    private int activeScrollPointerMode = SCROLL_POINTER_NONE;
    private float activeScrollPointerOffset;
    private float activeScrollStartPointerX;
    private float activeScrollStartPointerY;
    private float activeScrollStartX;
    private float activeScrollStartY;
    private UiNode pendingScrollBodyNode;
    private float pendingScrollBodyStartX;
    private float pendingScrollBodyStartY;
    private UiNode activeTextNode;
    private int activeTextSelectionAnchor;
    private float activeTextSelectionStartX;
    private float activeTextSelectionStartY;
    private boolean activeTextSelectionMoved;
    private final UiTapSequence textTaps = new UiTapSequence();
    private UiNode pendingTouchTextAreaNode;
    private float pendingTouchTextAreaStartX;
    private float pendingTouchTextAreaStartY;
    private UiNode pendingTextInputTapNode;
    private float pendingTextInputTapStartX;
    private float pendingTextInputTapStartY;
    private int nextWindowZOrder = 1;
    private long childOrderRevision;
    private long compositionPass;
    private boolean dirty = true;
    private boolean disposed;
    private int width;
    private int height;
    private float elapsedSeconds;
    private int layoutPass;
    private float lastLayoutRenderWidth = Float.NaN;
    private float lastLayoutRenderHeight = Float.NaN;
    private float lastLayoutUiScale = Float.NaN;

    /**
     * Represents the result of a hit operation.
     *
     * @author xpenatan
     */
    private static final class HitResult {
        UiNode node;
        boolean blocked;

        void set(UiNode node, boolean blocked) {
            this.node = node;
            this.blocked = blocked;
        }

        void reset() {
            node = null;
            blocked = false;
        }

        boolean handled() {
            return node != null || blocked;
        }
    }

    UiRoot(FileSystem files, Display display, GraphicsContext graphics, UiTheme theme) {
        this(files, display, graphics, theme, false);
    }

    UiRoot(FileSystem files, Display display, GraphicsContext graphics, UiTheme theme, boolean feedbackOnly) {
        this.files = files;
        this.display = display;
        this.graphics = graphics;
        this.feedbackOnly = feedbackOnly;
        this.textEngine = new UiTextEngine(files, graphics);
        this.theme = theme != null ? theme : UiTheme.dark();
        this.width = display != null ? display.width() : 0;
        this.height = display != null ? display.height() : 0;
        this.renderer = graphics != null ? new UiG2DRenderer(graphics) : null;
    }

    /**
     * Allows substitute fonts when a requested font cannot be loaded. Defaults to
     * false: missing/invalid files, unavailable rasterizers and unsupported font
     * families throw an {@link io.github.libfdx.core.FdxException} with the font
     * source and original cause during text measurement or rendering.
     *
     * <p>When enabled, failures are logged once per source/scale and the configured
     * {@link UiFont#fallback(UiFont)} chain is tried before the built-in diagnostic
     * bitmap text. Fonts passed through {@link UiFont#bitmap} remain borrowed.
     * Changing this flag invalidates text layouts; disabling it also rejects
     * previously cached failures. Call on the root's application thread.</p>
     *
     * @param allow whether font substitution is allowed
     * @return this root
     */
    public UiRoot allowFontFallback(boolean allow) {
        if (textEngine.allowFontFallback() != allow) {
            textEngine.allowFontFallback(allow);
            requestCompose();
        }
        return this;
    }

    /** Returns whether font substitution is allowed; false by default. */
    public boolean allowFontFallback() {
        return textEngine.allowFontFallback();
    }

    /**
     * Sets the content.
     *
     * @param content the content
     */
    public void setContent(UiContent content) {
        this.content = content;
        requestCompose();
    }

    /**
     * Runs the request compose step.
     */
    public void requestCompose() {
        dirty = true;
    }

    /**
     * Updates this instance.
     *
     * @param deltaSeconds the delta seconds
     */
    public void update(float deltaSeconds) {
        syncDisplayMetrics();
        if (!heldPointers.isEmpty() && display != null && !display.focused()) releaseHolds();
        if (feedbackOnly && (hoveredNode != null || pressedNode != null) && display != null && !display.focused()) {
            clearPointerFeedback();
        }
        ensureComposed();
        float previousElapsedSeconds = elapsedSeconds;
        elapsedSeconds += Math.max(0.0f, deltaSeconds);
        boolean renderAnimationChanged = false;
        for (int i = 0; i < renderAnimationNodes.size(); i++) {
            renderAnimationChanged |= renderAnimationNodes.get(i).updateRenderAnimation(Math.max(0, deltaSeconds) * animationScale);
        }
        boolean animationRunning = false;
        for (int i = 0; i < animatableValues.size(); i++) {
            UiAnimatable<?> animatable = animatableValues.get(i);
            boolean wasRunning = animatable.isRunning();
            animatable.update(deltaSeconds * animationScale);
            animationRunning = animationRunning || wasRunning || animatable.isRunning();
        }
        for (int i = 0; i < floatAnimatableValues.size(); i++) {
            UiFloatAnimatable animatable = floatAnimatableValues.get(i);
            boolean wasRunning = animatable.isRunning();
            animatable.update(deltaSeconds * animationScale);
            animationRunning = animationRunning || wasRunning || animatable.isRunning();
        }
        boolean tooltipWakeDue = tooltipWakeDue(previousElapsedSeconds, elapsedSeconds);
        if (animationRunning || tooltipWakeDue) {
            requestCompose();
        }
        if (animationRunning || tooltipWakeDue) {
            ensureComposed();
        }
        if (renderAnimationChanged) updateRenderTransforms(rootNode);
    }

    /**
     * Renders the current content.
     */
    public void render() {
        syncDisplayMetrics();
        ensureComposed();
        if (renderer != null && rootNode != null) {
            renderer.render(this, rootNode);
        }
    }

    /**
     * Handles a size change.
     *
     * @param width the width in pixels
     * @param height the height in pixels
     */
    public void resize(int width, int height) {
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        layout();
    }

    /** Returns the framebuffer viewport, or null when this root uses the whole framebuffer. */
    public UiRect viewport() {
        return viewport;
    }

    /**
     * Sets a viewport in framebuffer pixels, measured from the top left. The root lays out
     * and draws inside it, and continues to receive input in display coordinates.
     * Update the viewport when the framebuffer resizes. Null restores the full framebuffer.
     */
    public UiRoot viewport(UiRect viewport) {
        if (viewport != null && (viewport.x() < 0 || viewport.y() < 0
                || viewport.width() <= 0 || viewport.height() <= 0
                || (int) viewport.x() != viewport.x() || (int) viewport.y() != viewport.y()
                || (int) viewport.width() != viewport.width() || (int) viewport.height() != viewport.height())) {
            throw new IllegalArgumentException("UI viewport requires positive dimensions and nonnegative pixel coordinates");
        }
        this.viewport = viewport;
        layout();
        return this;
    }

    /**
     * Returns the display.
     *
     * @return the display
     */
    public Display display() {
        return display;
    }

    /**
     * Returns the files.
     *
     * @return the files
     */
    public FileSystem files() {
        return files;
    }

    /**
     * Returns the graphics.
     *
     * @return the graphics
     */
    public GraphicsContext graphics() {
        return graphics;
    }

    /**
     * Returns the theme.
     *
     * @return the theme
     */
    public UiTheme theme() {
        return theme;
    }

    /**
     * Runs the theme step.
     *
     * @param theme the theme
     */
    public void theme(UiTheme theme) {
        this.theme = theme != null ? theme : UiTheme.dark();
        requestCompose();
    }

    /**
     * Returns the safe area.
     *
     * @return the safe area
     */
    public UiInsets safeArea() {
        return safeArea;
    }

    /**
     * Sets the safe area and returns this UI root.
     *
     * @param safeArea the safe area
     * @return this UI root for chaining
     */
    public UiRoot safeArea(UiInsets safeArea) {
        this.safeArea = safeArea != null ? safeArea : UiInsets.ZERO;
        layout();
        return this;
    }

    /**
     * Returns the UI scale.
     *
     * @return the UI scale
     */
    public float uiScale() {
        return uiScale;
    }

    /**
     * Sets the UI scale and returns this UI root.
     *
     * @param uiScale the UI scale
     * @return this UI root for chaining
     */
    public UiRoot uiScale(float uiScale) {
        this.uiScale = uiScale > 0.0f ? uiScale : 1.0f;
        layout();
        return this;
    }

    /**
     * Returns whether the root automatically applies {@link Display#contentScale()}.
     *
     * <p>Automatic display scaling is enabled by default.</p>
     *
     * @return true when display content scaling is applied
     */
    public boolean autoUiScale() {
        return autoUiScale;
    }

    /**
     * Sets whether the root automatically applies {@link Display#contentScale()} and returns this UI root.
     *
     * <p>Enabled by default. When disabled, rendering uses only {@link #uiScale(float)}.
     * Pointer conversion still accounts for framebuffer density in either mode.</p>
     *
     * @param autoUiScale true to apply display content scaling
     * @return this UI root for chaining
     */
    public UiRoot autoUiScale(boolean autoUiScale) {
        this.autoUiScale = autoUiScale;
        layout();
        return this;
    }

    /**
     * Returns the debug lines.
     *
     * @return true if debug lines succeeds or is active; false otherwise
     */
    public boolean debugLines() {
        return debugLines;
    }

    /**
     * Sets the debug lines and returns this UI root.
     *
     * @param debugLines the debug lines
     * @return this UI root for chaining
     */
    public UiRoot debugLines(boolean debugLines) {
        this.debugLines = debugLines;
        return this;
    }

    /**
     * Runs the display x step.
     *
     * @param uiX the UI x
     * @return the display x
     */
    public int displayX(float uiX) {
        return Math.round(uiX * logicalUiScale() + viewportOffset(true));
    }

    /**
     * Runs the display y step.
     *
     * @param uiY the UI y
     * @return the display y
     */
    public int displayY(float uiY) {
        return Math.round(uiY * logicalUiScale() + viewportOffset(false));
    }

    /**
     * Runs the UI x step.
     *
     * @param displayX the display x
     * @return the UI x
     */
    public float uiX(int displayX) {
        return (displayX - viewportOffset(true)) / logicalUiScale();
    }

    /**
     * Runs the UI y step.
     *
     * @param displayY the display y
     * @return the UI y
     */
    public float uiY(int displayY) {
        return (displayY - viewportOffset(false)) / logicalUiScale();
    }

    private float viewportOffset(boolean horizontal) {
        if (viewport == null) return 0.0f;
        return (horizontal ? viewport.x() : viewport.y()) / (display == null ? 1.0f : framebufferScale());
    }

    /**
     * Returns the resolved line height used to render and hit-test the supplied text node.
     *
     * @param node the text node
     * @return the resolved logical line height
     */
    public float textLineHeight(UiNode node) {
        return textLineHeight(textStyleFor(node));
    }

    /**
     * Returns the animation scale.
     *
     * @return the animation scale
     */
    public float animationScale() {
        return animationScale;
    }

    /**
     * Sets the animation scale and returns this UI root.
     *
     * @param animationScale the animation scale
     * @return this UI root for chaining
     */
    public UiRoot animationScale(float animationScale) {
        this.animationScale = Math.max(0.0f, animationScale);
        return this;
    }

    /**
     * Returns the root node.
     *
     * @return the root node
     */
    public UiNode rootNode() {
        ensureComposed();
        return rootNode;
    }

    /**
     * Returns the renderer.
     *
     * @return the renderer
     */
    public UiRenderer renderer() {
        return renderer;
    }

    /**
     * Renders er.
     *
     * @param renderer the renderer
     */
    public void renderer(UiRenderer renderer) {
        if (this.renderer != null && this.renderer != renderer) {
            this.renderer.dispose();
        }
        this.renderer = renderer;
    }

    /**
     * Sets the input and returns this UI root.
     *
     * @param input the input
     * @return this UI root for chaining
     */
    public UiRoot input(Input input) {
        return input(input, null);
    }

    /**
     * Routes UI through a borrowed ordered router. Register that router with input
     * once and attach UI before adding gameplay processors. The root removes only
     * its own handler on detach/dispose. Null router keeps direct registration.
     * If the new router rejects registration, the previous route stays attached.
     * Configure outside input dispatch; modal gamepad contexts need explicit gating.
     */
    public UiRoot input(Input input, InputRouter router) {
        if (disposed && input != null) {
            throw new IllegalStateException("Cannot attach input to a disposed UI root");
        }
        if (input == null && router != null) {
            throw new IllegalArgumentException("Routed UI requires its input service");
        }
        if (this.input == input && this.inputRouter == router) {
            return this;
        }
        boolean keepRoute = router != null && router == inputRouter;
        if (input != null && !keepRoute) {
            if (router != null) router.add(inputHandler);
            else input.addProcessor(inputHandler);
        }
        try {
            releaseHolds();
            if (this.input != null) {
                if (feedbackOnly) clearPointerFeedback();
                hidePlatformTextInput(this.input);
                if (!keepRoute) removeInputHandler(this.input, inputRouter);
            }
        } catch (RuntimeException | Error failure) {
            if (input != null && !keepRoute) {
                removeInputHandler(input, router);
            }
            throw failure;
        }
        this.input = input;
        this.inputRouter = router;
        requestPlatformTextInput(focusedNode);
        return this;
    }

    private void removeInputHandler(Input source, InputRouter router) {
        if (router != null) router.remove(inputHandler);
        else source.removeProcessor(inputHandler);
    }

    /**
     * Returns the input.
     *
     * @return the input
     */
    public Input input() {
        return input;
    }

    <T> UiAnimatable<T> animatable(String key, T value) {
        String id = key != null ? key : "animatable-" + animatables.size();
        UiAnimatable<?> current = animatables.get(id);
        if (current == null) {
            current = new UiAnimatable<T>(value);
            animatables.put(id, current);
            animatableKeys.add(id);
            animatableValues.add(current);
        }
        @SuppressWarnings("unchecked")
        UiAnimatable<T> typed = (UiAnimatable<T>) current;
        return typed;
    }

    UiFloatAnimatable floatAnimatable(String key, float value) {
        String id = key != null ? key : "float-animatable-" + floatAnimatables.size();
        UiFloatAnimatable current = floatAnimatables.get(id);
        if (current == null) {
            current = new UiFloatAnimatable(value);
            floatAnimatables.put(id, current);
            floatAnimatableKeys.add(id);
            floatAnimatableValues.add(current);
        }
        return current;
    }

    UiScrollState scrollState(String key) {
        String id = key != null ? key : "scroll-" + scrollStates.size();
        UiScrollState state = scrollStates.get(id);
        if (state == null) {
            state = new UiScrollState();
            scrollStates.put(id, state);
            scrollStateKeys.add(id);
        }
        return state;
    }

    UiListState listState(String key) {
        String id = key != null ? key : "list-" + listStates.size();
        UiListState state = listStates.get(id);
        if (state == null) {
            state = new UiListState();
            listStates.put(id, state);
            listStateKeys.add(id);
        }
        return state;
    }

    void observe(UiObservableState state) {
        if (state != null && !observedStateValues.contains(state)) {
            observedStateValues.add(state);
            state.addListener(this);
        }
    }

    UiNode retainNode(String identity, UiNodeType type, String key, UiModifier modifier) {
        UiNode node = retainedNodes.get(identity);
        if (node == null || node.isDisposed() || node.type() != type) {
            int retainedIndex = node != null ? retainedNodeValues.indexOf(node) : -1;
            if (node != null) {
                node.dispose();
            }
            node = new UiNode(type, identity);
            retainedNodes.put(identity, node);
            if (retainedIndex >= 0) {
                retainedNodeValues.set(retainedIndex, node);
            } else {
                retainedNodeValues.add(node);
            }
        }
        boolean wasHovered = node == hoveredNode && node.hovered();
        boolean wasPressed = node == pressedNode && node.pressed();
        node.begin(key, modifier);
        UiStyle style = styleFor(node);
        node.configurePressAnimation(node.type() == UiNodeType.BUTTON && node.modifier().enabled() && style != null
                ? style.pressAnimation() : null);
        node.hovered(wasHovered);
        node.pressed(wasPressed);
        if (node.hasRenderAnimation()) {
            if (!renderAnimationNodes.contains(node)) renderAnimationNodes.add(node);
        } else {
            renderAnimationNodes.removeValue(node, true);
        }
        node.usedInComposition(compositionPass);
        return node;
    }

    /**
     * Runs the state changed step.
     *
     * @param state the state
     */
    @Override
    public void stateChanged(UiObservableState state) {
        requestCompose();
        updatePlatformTextInput(focusedNode);
    }

    /**
     * Detaches input and releases owned resources. If a callback or disposer throws,
     * cleanup continues and the first failure is rethrown with later failures suppressed.
     */
    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        Cleanup cleanup = new Cleanup();
        if (feedbackOnly) clearPointerFeedback();
        cleanup.run(this::cancelSurfaceCapture);
        cleanup.run(() -> notifySurfaceFocus(focusedNode, false));
        if (input != null) {
            cleanup.run(() -> hidePlatformTextInput(input));
            cleanup.run(() -> removeInputHandler(input, inputRouter));
            input = null;
            inputRouter = null;
        }
        releaseHolds();
        for (int i = 0; i < observedStateValues.size(); i++) {
            observedStateValues.get(i).removeListener(this);
        }
        observedStateValues.clear();
        for (int i = 0; i < retainedNodeValues.size(); i++) {
            retainedNodeValues.get(i).dispose();
        }
        retainedNodes.clear();
        retainedNodeValues.clear();
        renderAnimationNodes.clear();
        animatables.clear();
        animatableKeys.clear();
        animatableValues.clear();
        floatAnimatables.clear();
        floatAnimatableKeys.clear();
        floatAnimatableValues.clear();
        scrollStates.clear();
        listStates.clear();
        scrollStateKeys.clear();
        listStateKeys.clear();
        tooltipAnchors.clear();
        modalStack.clear();
        modalPreviousFocus.clear();
        activeModal = null;
        activePopup = null;
        if (renderer != null) {
            cleanup.run(renderer::dispose);
            renderer = null;
        }
        cleanup.run(textEngine::dispose);
        cleanup.throwIfFailed();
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

    private void ensureComposed() {
        for (int pass = 0; dirty && !disposed && pass < 8; pass++) composeOnce();
    }

    private void composeOnce() {
        if (!dirty || disposed) {
            return;
        }
        dirty = false;
        for (int i = 0; i < observedStateValues.size(); i++) {
            observedStateValues.get(i).removeListener(this);
        }
        observedStateValues.clear();
        compositionPass++;
        tooltipWakeSeconds = -1.0f;

        UiRoot previous = UiComposition.CURRENT_ROOT.get();
        UiComposition.CURRENT_ROOT.set(this);
        beginCompositionScratch();
        try {
            rootNode = retainNode("root", UiNodeType.ROOT, "root", ROOT_MODIFIER);
            if (content != null) {
                content.build(obtainScope(rootNode, "root"));
            }
        } catch (RuntimeException | Error failure) {
            dirty = true;
            throw failure;
        } finally {
            releaseCompositionScratch();
            UiComposition.CURRENT_ROOT.set(previous);
        }
        reconcileInputState();
        activePopup = topOverlay(activeModal != null ? activeModal : rootNode, UiNodeType.POPUP);
        disposeUnusedNodes();
        layout();
    }

    UiScope obtainScope(UiNode parent, String path) {
        if (compositionScopeCount >= compositionScopes.length) {
            compositionScopes = Arrays.copyOf(compositionScopes, compositionScopes.length * 2);
        }
        UiScope scope = compositionScopes[compositionScopeCount];
        if (scope == null) {
            scope = new UiScope(this);
            compositionScopes[compositionScopeCount] = scope;
        }
        compositionScopeCount++;
        return scope.reset(parent, path);
    }

    @SuppressWarnings("unchecked")
    <T> ArrayView<T> materialize(ObjectIterable<T> items) {
        if (items instanceof ArrayView<?>) {
            return (ArrayView<T>)items;
        }
        if (compositionListCount >= compositionLists.length) {
            compositionLists = Arrays.copyOf(compositionLists, compositionLists.length * 2);
        }
        Array<Object> values = (Array<Object>)compositionLists[compositionListCount];
        if (values == null) {
            values = new Array<Object>();
            compositionLists[compositionListCount] = values;
        }
        compositionListCount++;
        values.clear();
        ObjectIterator<T> iterator = items.iterator();
        while (iterator.hasNext()) {
            values.add(iterator.next());
        }
        return (ArrayView<T>)(ArrayView<?>)values.view();
    }

    private void beginCompositionScratch() {
        releaseCompositionScratch();
    }

    private void releaseCompositionScratch() {
        for (int i = 0; i < compositionScopeCount; i++) {
            compositionScopes[i].clear();
        }
        for (int i = 0; i < compositionListCount; i++) {
            compositionLists[i].clear();
        }
        compositionScopeCount = 0;
        compositionListCount = 0;
    }



    private void disposeUnusedNodes() {
        unusedNodeIdentities.clear();
        try {
            for (int i = 0; i < retainedNodeValues.size(); i++) {
                UiNode node = retainedNodeValues.get(i);
                if (!node.wasUsedInComposition(compositionPass)) {
                    unusedNodeIdentities.add(node.identity());
                }
            }
            for (int i = 0; i < unusedNodeIdentities.size(); i++) {
                String identity = unusedNodeIdentities.get(i);
                UiNode node = retainedNodes.remove(identity);
                retainedNodeValues.removeValue(node, true);
                clearReferencesToNode(node);
                removeAnimationsForNode(identity);
                removeStatesForNode(identity);
                renderAnimationNodes.removeValue(node, true);
                if (node != null) {
                    node.dispose();
                }
            }
        }
        finally {
            unusedNodeIdentities.clear();
        }
    }

    private void clearReferencesToNode(UiNode node) {
        if (node == null) {
            return;
        }
        if (hoveredNode == node) {
            hoveredNode = null;
        }
        if (pressedNode == node) {
            pressedNode = null;
        }
        if (capturedSurfaceNode == node) {
            cancelSurfaceCapture();
        }
        if (focusedNode == node) {
            if (input != null && requestsPlatformTextInput(focusedNode)) {
                input.hideTextInput();
            }
            notifySurfaceFocus(focusedNode, false);
            focusedNode.focused(false);
            focusedNode = null;
        }
        if (tooltipHoverNode == node) {
            tooltipHoverNode = null;
            tooltipWakeSeconds = -1.0f;
        }
        if (activeScrollNode == node) {
            activeScrollNode = null;
            activeScrollPointerMode = SCROLL_POINTER_NONE;
            activeScrollPointerOffset = 0.0f;
        }
        if (activeTextNode == node) {
            activeTextNode = null;
            activeTextSelectionAnchor = 0;
            activeTextSelectionStartX = 0.0f;
            activeTextSelectionStartY = 0.0f;
            activeTextSelectionMoved = false;
        }
        textTaps.forget(node);
    }

    private void removeAnimationsForNode(String identity) {
        removeObjectAnimationsForNode(identity);
        removeFloatAnimationsForNode(identity);
    }

    private void removeStatesForNode(String identity) {
        String prefix = identity + ":";
        for (int i = scrollStateKeys.size() - 1; i >= 0; i--) {
            String key = scrollStateKeys.get(i);
            if (key.equals(identity) || key.startsWith(prefix)) {
                scrollStates.remove(key);
                scrollStateKeys.removeIndex(i);
            }
        }
        for (int i = listStateKeys.size() - 1; i >= 0; i--) {
            String key = listStateKeys.get(i);
            if (key.equals(identity) || key.startsWith(prefix)) {
                listStates.remove(key);
                listStateKeys.removeIndex(i);
            }
        }
    }

    private void removeObjectAnimationsForNode(String identity) {
        String prefix = identity + ":";
        for (int i = animatableKeys.size() - 1; i >= 0; i--) {
            String key = animatableKeys.get(i);
            if (key.equals(identity) || key.startsWith(prefix)) {
                animatables.remove(key);
                animatableKeys.removeIndex(i);
                animatableValues.removeIndex(i);
            }
        }
    }

    private void removeFloatAnimationsForNode(String identity) {
        String prefix = identity + ":";
        for (int i = floatAnimatableKeys.size() - 1; i >= 0; i--) {
            String key = floatAnimatableKeys.get(i);
            if (key.equals(identity) || key.startsWith(prefix)) {
                floatAnimatables.remove(key);
                floatAnimatableKeys.removeIndex(i);
                floatAnimatableValues.removeIndex(i);
            }
        }
    }


    float renderWidth() {
        if (viewport != null) return viewport.width();
        int value = display != null ? display.framebufferWidth() : width;
        if(value <= 0 && display != null) {
            value = display.width();
        }
        return value > 0 ? value : width;
    }

    float renderHeight() {
        if (viewport != null) return viewport.height();
        int value = display != null ? display.framebufferHeight() : height;
        if(value <= 0 && display != null) {
            value = display.height();
        }
        return value > 0 ? value : height;
    }

    float effectiveUiScale() {
        float scale = uiScale > 0.0f ? uiScale : 1.0f;
        if (autoUiScale && display != null) {
            float contentScale = display.contentScale();
            scale *= contentScale > 0.0f && Float.isFinite(contentScale) ? contentScale : framebufferScale();
        }
        return Math.max(0.25f, Math.min(4.0f, scale));
    }

    private float logicalUiScale() {
        // Input uses display coordinates, while rendering uses framebuffer pixels.
        return effectiveUiScale() / (display != null ? framebufferScale() : 1.0f);
    }

    private float framebufferScale() {
        int logicalWidth = display.width();
        int logicalHeight = display.height();
        int framebufferWidth = display.framebufferWidth();
        int framebufferHeight = display.framebufferHeight();
        float scaleX = logicalWidth > 0 && framebufferWidth > 0
                ? framebufferWidth / (float)logicalWidth : 0.0f;
        float scaleY = logicalHeight > 0 && framebufferHeight > 0
                ? framebufferHeight / (float)logicalHeight : 0.0f;
        boolean validX = scaleX > 0.0f && Float.isFinite(scaleX);
        boolean validY = scaleY > 0.0f && Float.isFinite(scaleY);
        if(validX && validY) {
            return (scaleX + scaleY) * 0.5f;
        }
        if(validX) {
            return scaleX;
        }
        if(validY) {
            return scaleY;
        }
        float fallback = display.contentScale();
        return fallback > 0.0f && Float.isFinite(fallback) ? fallback : 1.0f;
    }

    float elapsedSeconds() {
        return elapsedSeconds;
    }

    boolean tooltipActive(UiTooltip tooltip) {
        if (tooltip == null || hoveredNode == null || hoveredNode != tooltipHoverNode) {
            return false;
        }
        String target = tooltip.text();
        if (target == null || target.length() == 0 || !target.equals(tooltipTarget(hoveredNode))) {
            return false;
        }
        float wakeSeconds = tooltipHoverStartSeconds + tooltip.delayMillis() / 1000.0f;
        if (elapsedSeconds < wakeSeconds) {
            scheduleTooltipWake(wakeSeconds);
            return false;
        }
        return true;
    }

    UiRect tooltipAnchorBounds(UiTooltip tooltip) {
        if (tooltip == null || tooltip.text() == null) {
            return null;
        }
        if (tooltipActive(tooltip)) {
            UiRect bounds = hoveredNode.bounds();
            tooltipAnchors.put(tooltip.text(), bounds);
            return bounds;
        }
        return tooltipAnchors.get(tooltip.text());
    }

    private boolean handlePointerFeedback(PointerEvent event, UiPointerPhase phase) {
        if (phase != UiPointerPhase.MOVE && event.button() != MouseButton.LEFT) {
            return false;
        }
        if (pressedNode != null
                && (feedbackPointerId != event.pointerId() || feedbackPointerType != event.type())) {
            return false;
        }
        float x = uiX(event.x());
        HitResult hit = hitTestResult(x, uiY(event.y()));
        UiNode target = feedbackEligible(hit.node) ? hit.node : null;
        setHovered(phase == UiPointerPhase.UP && event.type() == PointerType.TOUCH ? null : target);
        boolean handled = target != null || hit.blocked || pressedNode != null;
        if (phase == UiPointerPhase.UP) {
            clearFeedbackPress();
        } else {
            if (phase == UiPointerPhase.DOWN) {
                clearFeedbackPress();
                pressedNode = target;
                feedbackPointerId = event.pointerId();
                feedbackPointerType = event.type();
            }
            if (pressedNode != null) {
                boolean slider = pressedNode.descriptor() instanceof UiSliderModel;
                if (slider) {
                    UiSliderModel model = (UiSliderModel)pressedNode.descriptor();
                    feedbackSliderValue = sliderValueFromPointer(pressedNode, x, model.range());
                }
                pressedNode.pressed(slider || pressedNode == target);
            }
        }
        return handled;
    }

    private boolean feedbackEligible(UiNode node) {
        return inputEligible(node) && (activeModal == null || descendantOf(node, activeModal));
    }

    private void clearFeedbackPress() {
        if (pressedNode != null) {
            pressedNode.pressed(false);
            pressedNode = null;
        }
    }

    private void clearPointerFeedback() {
        setHovered(null);
        clearFeedbackPress();
    }

    UiNode pointerFeedbackNode() {
        if (!feedbackOnly) return null;
        return pressedNode != null && pressedNode.pressed() ? pressedNode : hoveredNode;
    }

    private HeldPointer heldPointer(PointerEvent event) {
        for (int i = 0; i < heldPointers.size(); i++) {
            HeldPointer held = heldPointers.get(i);
            if (held.state != null && held.id == event.pointerId() && held.type == event.type()) return held;
        }
        return null;
    }

    private void pressHold(UiNode node, UiHoldState state, PointerEvent event) {
        HeldPointer held = heldPointer(event);
        if (held != null) releaseHold(held);
        for (int i = 0; i < heldPointers.size(); i++) {
            if (heldPointers.get(i).state == null) {
                held = heldPointers.get(i);
                break;
            }
        }
        if (held == null) {
            held = new HeldPointer();
            heldPointers.add(held);
        }
        held.id = event.pointerId();
        held.type = event.type();
        held.node = node;
        held.state = state;
        state.press();
        node.pressed(true);
    }

    private void releaseHold(HeldPointer held) {
        held.state.release();
        UiNode node = held.node;
        held.state = null;
        held.node = null;
        for (int i = 0; i < heldPointers.size(); i++) {
            if (heldPointers.get(i).node == node) return;
        }
        node.pressed(false);
    }

    private void releaseHolds() {
        for (int i = 0; i < heldPointers.size(); i++) {
            HeldPointer held = heldPointers.get(i);
            if (held.state != null) releaseHold(held);
        }
    }

    boolean handlePointerMoved(PointerEvent event) {
        if (feedbackOnly) return handlePointerFeedback(event, UiPointerPhase.MOVE);
        ensureComposed();
        float x = uiX(event.x());
        float y = uiY(event.y());
        if (ownsSurfaceCapture(event)) {
            HitResult hit = hitTestResult(x, y);
            setHovered(hit.node);
            UiPointerResult result = dispatchSurfacePointer(capturedSurfaceNode, UiPointerPhase.MOVE, event, x, y);
            applySurfacePointerResult(capturedSurfaceNode, event, x, y, result);
            return true;
        }
        if (activeWindowState != null) {
            updateActiveWindowPointer(x, y);
            return true;
        }
        if (activeScrollNode != null) {
            updateActiveScrollPointer(x, y);
            return true;
        }
        if (pendingTouchTextAreaNode != null) {
            if (updatePendingTouchTextAreaGesture(x, y)) {
                setHovered(hitTest(x, y));
                return true;
            }
            if (pendingTouchTextAreaNode != null) {
                setHovered(hitTest(x, y));
                return true;
            }
        }
        if (updatePendingScrollBodyGesture(x, y)) {
            setHovered(hitTest(x, y));
            return true;
        }
        if (updatePendingTextInputTapGesture(x, y)) {
            setHovered(hitTest(x, y));
            return true;
        }
        if (activeTextNode != null) {
            updateActiveTextSelection(x, y, true);
            setHovered(hitTest(x, y));
            return true;
        }
        if (isSlider(pressedNode)) {
            updateSliderFromPointer(pressedNode, x);
            setHovered(hitTest(x, y));
            return true;
        }
        HitResult hit = hitTestResult(x, y);
        setHovered(hit.node);
        if (surfaceInput(hit.node) != null) {
            UiPointerResult result = dispatchSurfacePointer(hit.node, UiPointerPhase.MOVE, event, x, y);
            applySurfacePointerResult(hit.node, event, x, y, result);
            return true;
        }
        return hit.handled();
    }

    boolean handlePointerDown(PointerEvent event) {
        if (feedbackOnly) return handlePointerFeedback(event, UiPointerPhase.DOWN);
        ensureComposed();
        float x = uiX(event.x());
        float y = uiY(event.y());
        UiNode popup = activePopup;
        if (popup != null && popup.descriptor() instanceof UiPopup descriptor && descriptor.dismissal() != null
                && !insidePopupContent(popup, x, y)) {
            descriptor.dismissal().run();
            if (descriptor.blockingInput()) return true;
            ensureComposed();
        }
        HitResult hit = hitTestResult(x, y);
        if (hit.node != null && hit.node.descriptor() instanceof UiHoldState state && event.button() == MouseButton.LEFT) {
            pressHold(hit.node, state, event);
            return true;
        }
        if (!isTextInput(hit.node)) {
            textTaps.clear();
        }
        setHovered(hit.node);
        clearPendingScrollBodyGesture();
        clearPendingTextInputTapGesture();
        if (capturedSurfaceNode != null) {
            cancelSurfaceCapture();
        }
        if (surfaceInput(hit.node) != null) {
            pressedNode = hit.node;
            bringWindowToFront(windowState(findAncestorOrSelf(pressedNode, UiNodeType.WINDOW)));
            pressedNode.pressed(true);
            if (isFocusable(pressedNode)) {
                setFocused(pressedNode);
            }
            UiPointerResult result = dispatchSurfacePointer(pressedNode, UiPointerPhase.DOWN, event, x, y);
            applySurfacePointerResult(pressedNode, event, x, y, result);
            if (result != UiPointerResult.IGNORED) {
                return true;
            }
            pressedNode.pressed(false);
            pressedNode = null;
        }
        if (hit.node != null && hit.node.type() == UiNodeType.TEXT_AREA
                && beginScrollPointer(hit.node, x, y, false)) {
            pressedNode = null;
            return true;
        }
        UiNode scroll = findAncestorOrSelf(hit.node, UiNodeType.SCROLL);
        if (scroll != null && beginScrollPointer(scroll, x, y, hit.node == scroll)) {
            setFocused(null);
            pressedNode = null;
            return true;
        }
        pressedNode = hit.node;
        if (pressedNode != null) {
            bringWindowToFront(windowState(findAncestorOrSelf(pressedNode, UiNodeType.WINDOW)));
            pressedNode.pressed(true);
            boolean focusedTextInputTap = isTextInput(pressedNode) && focusedNode == pressedNode;
            boolean deferTextInputTap = event.type() == PointerType.TOUCH && isTextInput(pressedNode);
            if (isFocusable(pressedNode) && !deferTextInputTap) {
                setFocused(pressedNode);
            }
            if (beginWindowPointer(pressedNode, x, y)) {
                return true;
            }
            if (pressedNode.type() == UiNodeType.TEXT_AREA && beginScrollPointer(pressedNode, x, y, false)) {
                return true;
            }
            if (isTextInput(pressedNode)) {
                if (deferTextInputTap) {
                    beginPendingTextInputTapGesture(pressedNode, x, y);
                    if (pressedNode.type() == UiNodeType.TEXT_AREA) {
                        beginTouchTextAreaGesture(pressedNode, x, y);
                    }
                    beginPendingScrollBodyGesture(scroll, pressedNode, x, y);
                    return true;
                }
                if (pressedNode.type() == UiNodeType.TEXT_AREA && event.type() == PointerType.TOUCH) {
                    beginTouchTextAreaGesture(pressedNode, x, y);
                } else {
                    beginTextSelection(pressedNode, x, y, focusedTextInputTap && isShiftDown());
                }
                if (focusedTextInputTap) {
                    requestPlatformTextInput(pressedNode);
                }
                return true;
            }
            if (!isSlider(pressedNode)) {
                beginPendingScrollBodyGesture(scroll, pressedNode, x, y);
            }
            updateSliderFromPointer(pressedNode, x);
            return true;
        }
        setFocused(null);
        return hit.blocked;
    }

    boolean handlePointerUp(PointerEvent event) {
        if (feedbackOnly) return handlePointerFeedback(event, UiPointerPhase.UP);
        ensureComposed();
        float x = uiX(event.x());
        float y = uiY(event.y());
        HeldPointer held = heldPointer(event);
        if (held != null && event.button() == MouseButton.LEFT) {
            releaseHold(held);
            return true;
        }
        HitResult hit = hitTestResult(x, y);
        if (ownsSurfaceCapture(event)) {
            UiNode captured = capturedSurfaceNode;
            dispatchSurfacePointer(captured, UiPointerPhase.UP, event, x, y);
            releaseSurfaceCapture(captured);
            if (pressedNode != null) {
                pressedNode.pressed(false);
            }
            pressedNode = null;
            setHovered(hit.node);
            return true;
        }
        boolean handled = false;
        UiNode completedTextTapNode = null;
        if (activeScrollNode != null) {
            activeScrollNode = null;
            activeScrollPointerMode = SCROLL_POINTER_NONE;
            activeScrollPointerOffset = 0.0f;
            handled = true;
        }
        if (activeTextNode != null) {
            updateActiveTextSelection(x, y, false);
            if (!activeTextSelectionMoved && activeTextNode == hit.node) {
                completedTextTapNode = activeTextNode;
            } else {
                textTaps.clear();
            }
            activeTextNode = null;
            activeTextSelectionAnchor = 0;
            activeTextSelectionStartX = 0.0f;
            activeTextSelectionStartY = 0.0f;
            activeTextSelectionMoved = false;
            handled = true;
        }
        if (pendingTouchTextAreaNode != null) {
            pendingTouchTextAreaNode = null;
        }
        clearPendingScrollBodyGesture();
        UiNode pendingTextInputTap = pendingTextInputTapNode;
        clearPendingTextInputTapGesture();
        if (pressedNode != null) {
            pressedNode.pressed(false);
            if (activeWindowState != null) {
                updateActiveWindowPointer(x, y);
                activeWindowState = null;
                activeWindowNode = null;
                activeWindowPointerMode = WINDOW_POINTER_NONE;
                activeWindowArea = UiRect.ZERO;
                handled = true;
            }
            if (isSlider(pressedNode)) {
                updateSliderFromPointer(pressedNode, x);
                handled = true;
            } else if (pressedNode == hit.node) {
                updateSliderFromPointer(pressedNode, x);
                if (!handled && surfaceInput(pressedNode) != null) {
                    UiPointerResult result = dispatchSurfacePointer(
                            pressedNode, UiPointerPhase.UP, event, x, y);
                    applySurfacePointerResult(pressedNode, event, x, y, result);
                    releaseSurfaceCapture(pressedNode);
                    handled = true;
                } else if (!handled && isTabs(pressedNode)) {
                    selectTabFromPointer(pressedNode, x, y);
                    handled = true;
                } else if (!handled && pressedNode.activatable()) {
                    pressedNode.activate();
                    handled = true;
                } else if (!handled && isTextInput(pressedNode)) {
                    if (pendingTextInputTap == pressedNode) {
                        activateTextInputTap(pressedNode, x, y);
                        completedTextTapNode = pressedNode;
                    }
                    handled = true;
                }
            }
        }
        if (completedTextTapNode != null) {
            completeTextTap(completedTextTapNode, event, x, y);
        }
        pressedNode = null;
        setHovered(hit.node);
        return handled || hit.handled();
    }

    boolean handleScrolled(PointerEvent event) {
        if (feedbackOnly) return false;
        ensureComposed();
        float x = uiX(event.x());
        float y = uiY(event.y());
        HitResult hit = hitTestResult(x, y);
        if (surfaceInput(hit.node) != null) {
            UiPointerResult result = dispatchSurfacePointer(hit.node, UiPointerPhase.SCROLL, event, x, y);
            applySurfacePointerResult(hit.node, event, x, y, result);
            if (result != UiPointerResult.IGNORED) {
                return true;
            }
        }
        UiNode scroll = scrollTarget(hit.node);
        if (scroll != null && scroll.scrollState() != null) {
            scroll.scrollState().scrollBy(event.scrollX() * 24.0f, event.scrollY() * 24.0f);
            requestCompose();
            return true;
        }
        return hit.handled();
    }

    boolean handleKeyDown(KeyEvent event) {
        if (feedbackOnly) return false;
        textTaps.clear();
        ensureComposed();
        reconcileInputState();
        if (focusedNode == null) {
            if (event.key() == Key.TAB || event.key() == Key.DOWN || event.key() == Key.RIGHT) {
                return focusNext(1);
            }
            if (event.key() == Key.UP || event.key() == Key.LEFT) {
                return focusNext(-1);
            }
            return activeModal != null;
        }
        UiSurfaceInput focusedSurfaceInput = surfaceInput(focusOwner(focusedNode));
        if (focusedSurfaceInput != null && focusedSurfaceInput.keyDown(event)) {
            return true;
        }
        if (handleTabsKey(focusedNode, event.key())) {
            return true;
        }
        if (handleRadioKey(focusedNode, event.key())) {
            return true;
        }
        if (event.key() == Key.TAB || (!isTextInput(focusedNode) && event.key() == Key.DOWN)
                || (!isTextInput(focusedNode) && event.key() == Key.RIGHT)) {
            return focusNext(1);
        }
        if ((!isTextInput(focusedNode) && event.key() == Key.UP)
                || (!isTextInput(focusedNode) && event.key() == Key.LEFT)) {
            return focusNext(-1);
        }
        if (isTextInput(focusedNode) && focusedNode.descriptor() instanceof UiTextFieldModel) {
            UiTextFieldModel model = (UiTextFieldModel) focusedNode.descriptor();
            if (handleTextShortcut(model, event.key())) {
                updateEditingCaret(focusedNode, model);
                return true;
            }
            if (event.key() == Key.BACKSPACE) {
                model.backspace();
                updateEditingCaret(focusedNode, model);
                return true;
            }
            if (event.key() == Key.DELETE) {
                model.delete();
                updateEditingCaret(focusedNode, model);
                return true;
            }
            if (event.key() == Key.LEFT) {
                model.moveCursor(model.previousCursor(), isShiftDown());
                ensureTextCursorVisible(focusedNode);
                updatePlatformTextInput(focusedNode);
                return true;
            }
            if (event.key() == Key.RIGHT) {
                model.moveCursor(model.nextCursor(), isShiftDown());
                ensureTextCursorVisible(focusedNode);
                updatePlatformTextInput(focusedNode);
                return true;
            }
            if (event.key() == Key.HOME) {
                model.moveCursor(0, isShiftDown());
                ensureTextCursorVisible(focusedNode);
                updatePlatformTextInput(focusedNode);
                return true;
            }
            if (event.key() == Key.END) {
                model.moveCursor(model.value().length(), isShiftDown());
                ensureTextCursorVisible(focusedNode);
                updatePlatformTextInput(focusedNode);
                return true;
            }
            if (event.key() == Key.ENTER) {
                if (model.multiline()) {
                    model.insert("\n");
                    updateEditingCaret(focusedNode, model);
                    return true;
                }
                if (model.submit()) {
                    updatePlatformTextInput(focusedNode);
                    return true;
                }
            }
        }
        if ((event.key() == Key.ENTER || event.key() == Key.SPACE) && focusedNode.activatable()) {
            focusedNode.pulsePress();
            focusedNode.activate();
            return true;
        }
        return activeModal != null;
    }

    private boolean handleRadioKey(UiNode node, Key key) {
        if (node == null || node.type() != UiNodeType.RADIO_BUTTON
                || !(node.descriptor() instanceof UiRadioModel)) {
            return false;
        }
        int direction;
        if (key == Key.RIGHT || key == Key.DOWN) {
            direction = 1;
        } else if (key == Key.LEFT || key == Key.UP) {
            direction = -1;
        } else {
            return false;
        }
        UiRadioModel group = (UiRadioModel) node.descriptor();
        focusableNodes.clear();
        try {
            collectRadioGroup(activeModal != null ? activeModal : rootNode, group, focusableNodes);
            if (focusableNodes.isEmpty()) {
                return false;
            }
            int current = focusableNodes.indexOf(node);
            int next = current + direction;
            if (next < 0) {
                next = focusableNodes.size() - 1;
            } else if (next >= focusableNodes.size()) {
                next = 0;
            }
            UiNode choice = focusableNodes.get(next);
            choice.activate();
            setFocused(choice);
            return true;
        }
        finally {
            focusableNodes.clear();
        }
    }

    private void collectRadioGroup(UiNode node, UiRadioModel group, Array<UiNode> result) {
        if (!inputEligible(node)) {
            return;
        }
        if (node.type() == UiNodeType.RADIO_BUTTON && node.modifier().enabled()
                && node.descriptor() instanceof UiRadioModel
                && group.sameGroup((UiRadioModel) node.descriptor())) {
            result.add(node);
        }
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            collectRadioGroup(children.get(i), group, result);
        }
    }

    private boolean focusNext(int direction) {
        focusableNodes.clear();
        try {
            var scope = activePopup != null && blocksInput(activePopup) && descendantOf(focusedNode, activePopup)
                    ? activePopup : activeModal != null ? activeModal : rootNode;
            collectFocusable(scope, focusableNodes);
            if (focusableNodes.isEmpty()) {
                setFocused(null);
                return activeModal != null;
            }
            int current = focusedNode != null ? focusableNodes.indexOf(focusedNode) : -1;
            int next = current + (direction >= 0 ? 1 : -1);
            if (next < 0) {
                next = focusableNodes.size() - 1;
            }
            if (next >= focusableNodes.size()) {
                next = 0;
            }
            setFocused(focusableNodes.get(next));
            return true;
        }
        finally {
            focusableNodes.clear();
        }
    }

    private void collectFocusable(UiNode node, Array<UiNode> result) {
        if (!inputEligible(node)) {
            return;
        }
        if (isFocusable(node)) {
            if (node.type() == UiNodeType.RADIO_BUTTON && node.descriptor() instanceof UiRadioModel) {
                UiRadioModel group = (UiRadioModel) node.descriptor();
                int existing = radioGroupIndex(result, group);
                if (existing < 0) {
                    result.add(node);
                } else if (node.checked() && !result.get(existing).checked()) {
                    result.set(existing, node);
                }
            } else {
                result.add(node);
            }
        }
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            collectFocusable(children.get(i), result);
        }
    }

    private int radioGroupIndex(ArrayView<UiNode> nodes, UiRadioModel group) {
        for (int i = 0; i < nodes.size(); i++) {
            UiNode node = nodes.get(i);
            if (node.descriptor() instanceof UiRadioModel
                    && group.sameGroup((UiRadioModel) node.descriptor())) {
                return i;
            }
        }
        return -1;
    }

    boolean handleTextInput(TextInputEvent event) {
        if (feedbackOnly) return false;
        ensureComposed();
        reconcileInputState();
        UiNode owner = focusOwner(focusedNode);
        if (owner != null && owner.customContext() != null && !isTextInput(focusedNode)) {
            UiNode editor = owner.customContext().focusTarget();
            if (isFocusable(editor) && isTextInput(editor)) setFocused(editor);
        }
        UiSurfaceInput focusedSurfaceInput = isTextInput(focusedNode) ? null : surfaceInput(owner);
        if (focusedSurfaceInput != null && focusedSurfaceInput.textInput(event)) {
            return true;
        }
        if (focusedNode != null && isTextInput(focusedNode)
                && focusedNode.descriptor() instanceof UiTextFieldModel model) {
            model.insert(event.text());
            updateEditingCaret(focusedNode, model);
            return true;
        }
        return activeModal != null;
    }

    UiNode hitTest(float x, float y) {
        return hitTestResult(x, y).node;
    }

    private HitResult hitTestResult(float x, float y) {
        hitResult.reset();
        if (rootNode == null || !rootNode.visible()) {
            return hitResult;
        }
        hitTest(rootNode, x, y, hitResult);
        return hitResult;
    }

    ArrayView<UiNode> renderChildren(UiNode node) {
        return orderedChildren(node, false);
    }

    boolean isOverlayNode(UiNode node) {
        return isOverlay(node);
    }

    UiInsets effectivePadding(UiNode node) {
        UiInsets modifierPadding = node.modifier().padding();
        UiStyle style = styleFor(node);
        UiInsets stylePadding = style != null ? style.padding() : UiInsets.ZERO;
        return node.effectivePadding(modifierPadding, stylePadding);
    }

    UiStyle styleFor(UiNode node) {
        UiStyle inline = node.modifier().inlineStyle();
        if (inline != null) {
            return inline;
        }
        String styleName = node.modifier().style();
        if (styleName == null) {
            styleName = isTextInput(node) && node.text() != null ? "text" : defaultStyleName(node.type());
        }
        return styleName != null ? theme.style(styleName) : null;
    }

    UiShape shapeFor(UiNode node) {
        UiStyle style = styleFor(node);
        return style != null ? style.shape() : UiShape.rectangle();
    }

    BitmapFontLayout textLayout(String text, UiTextStyle style, float maxWidth) {
        return textEngine.layout(text, style, maxWidth, effectiveUiScale());
    }

    BitmapFontLayout textLayout(UiNode node, String text, UiTextStyle style, float maxWidth) {
        if (node == null) {
            return textLayout(text, style, maxWidth);
        }
        BitmapFontLayout cached = node.cachedTextLayout(layoutPass, text, style, maxWidth);
        if (cached != null) {
            return cached;
        }
        BitmapFontLayout layout = textLayout(text, style, maxWidth);
        node.cacheTextLayout(layoutPass, text, style, maxWidth, layout);
        return layout;
    }

    io.github.libfdx.graphics.g2d.BitmapFont textFont(UiTextStyle style) {
        UiTextStyle actualStyle = style != null ? style : UiTextStyle.text();
        return textEngine.resolve(actualStyle.font(), effectiveUiScale());
    }

    private void layout() {
        if (rootNode == null) {
            return;
        }
        float scale = effectiveUiScale();
        int layoutWidth = (int) Math.ceil(renderWidth() / scale);
        int layoutHeight = (int) Math.ceil(renderHeight() / scale);
        if (layoutWidth <= 0) {
            layoutWidth = width;
        }
        if (layoutHeight <= 0) {
            layoutHeight = height;
        }
        if (layoutWidth <= 0 || layoutHeight <= 0) {
            return;
        }
        UiRect rootBounds = rootNode.rendererRect(RECT_LAYOUT_ROOT, safeArea.left(), safeArea.top(),
                layoutWidth - safeArea.horizontal(), layoutHeight - safeArea.vertical());
        if (rootBounds.width() <= 0.0f || rootBounds.height() <= 0.0f) {
            return;
        }
        rootNode.bounds(rootBounds);
        lastLayoutRenderWidth = renderWidth();
        lastLayoutRenderHeight = renderHeight();
        lastLayoutUiScale = scale;
        layoutPass++;
        layoutChildren(rootNode, rootBounds);
        updateRenderTransforms(rootNode);
        updatePlatformTextInput(focusedNode);
    }

    private void updateRenderTransforms(UiNode node) {
        if (node == null) return;
        node.updateRenderTransform();
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) updateRenderTransforms(children.get(i));
    }

    private void syncDisplayMetrics() {
        if (display == null || rootNode == null) {
            return;
        }
        float renderWidth = renderWidth();
        float renderHeight = renderHeight();
        float scale = effectiveUiScale();
        if (Float.floatToIntBits(renderWidth) != Float.floatToIntBits(lastLayoutRenderWidth)
                || Float.floatToIntBits(renderHeight) != Float.floatToIntBits(lastLayoutRenderHeight)
                || Float.floatToIntBits(scale) != Float.floatToIntBits(lastLayoutUiScale)) {
            layout();
        }
    }

    private void layoutNode(UiNode node, UiRect bounds) {
        layoutNode(node, bounds, false, false);
    }

    private void layoutNode(UiNode node, UiRect bounds, boolean allowWidthOverflow, boolean allowHeightOverflow) {
        UiModifier modifier = node.modifier();
        UiInsets margin = modifier.margin();
        UiRect area = node.rendererRect(RECT_LAYOUT_AREA, bounds.x() + margin.left(), bounds.y() + margin.top(),
                bounds.width() - margin.horizontal(), bounds.height() - margin.vertical());
        UiSize preferred = preferredSize(node, area.width(), area.height());
        float widthValue = chooseDimension(modifier.width(), modifier.isFillWidth(), preferred.width(), area.width(),
                minimumWidth(node), modifier.maxWidth(), allowWidthOverflow);
        float heightValue = chooseDimension(modifier.height(), modifier.isFillHeight(), preferred.height(), area.height(),
                minimumHeight(node), modifier.maxHeight(), allowHeightOverflow);
        float x = alignX(area, widthValue, modifier.align()) + modifier.offsetX();
        float y = area.y() + modifier.offsetY();
        UiRect targetBounds = node.rendererRect(RECT_LAYOUT_TARGET, x, y, widthValue, heightValue);
        UiRect actualBounds = animatedBounds(node, targetBounds);
        node.bounds(actualBounds);
        if (node.focused() && node.type() == UiNodeType.TEXT_FIELD && node.descriptor() instanceof UiTextFieldModel model) {
            if (model.readOnly()) {
                model.scrollFieldBy(0, textWidth(model.value(), textStyleFor(node)), textInputBounds(node).width());
            } else {
                ensureTextCursorVisible(node);
            }
        }
        updateTextAreaMetrics(node);
        layoutChildren(node, actualBounds);
    }

    private UiRect animatedBounds(UiNode node, UiRect targetBounds) {
        UiModifier modifier = node.modifier();
        UiRect bounds = targetBounds;
        if (modifier.contentSizeAnimation() != null) {
            UiSize targetSize = node.layoutSize(SIZE_ANIMATION_TARGET,
                    targetBounds.width(), targetBounds.height());
            UiAnimatable<UiSize> size = animatable(node.derivedKey(KEY_CONTENT_SIZE_ANIMATION, ":content-size"),
                    targetSize);
            size.animateTo(targetSize, modifier.contentSizeAnimation());
            UiSize animated = size.get();
            bounds = node.rendererRect(RECT_LAYOUT_ANIMATED_SIZE, targetBounds.x(), targetBounds.y(),
                    animated.width(), animated.height());
        }
        if (modifier.placementAnimation() != null) {
            UiAnimatable<UiRect> placement = animatable(node.derivedKey(KEY_PLACEMENT_ANIMATION, ":placement"),
                    bounds);
            placement.animateTo(bounds, modifier.placementAnimation());
            bounds = placement.get();
        }
        return bounds;
    }

    private void layoutChildren(UiNode node, UiRect bounds) {
        if (!node.visible()) {
            return;
        }
        UiInsets padding = effectivePadding(node);
        UiRect inner = node.rendererRect(RECT_LAYOUT_INNER, bounds.x() + padding.left(), bounds.y() + padding.top(),
                Math.max(0.0f, bounds.width() - padding.horizontal()),
                Math.max(0.0f, bounds.height() - padding.vertical()));
        if (node.type() == UiNodeType.COLLAPSE_BAR) {
            float headerHeight = Math.min(COLLAPSE_HEADER_HEIGHT, inner.height());
            inner = node.rendererRect(RECT_LAYOUT_INNER, inner.x(), inner.y() + headerHeight,
                    inner.width(), Math.max(0.0f, inner.height() - headerHeight));
        }
        if (node.type() == UiNodeType.SCROLL && node.scrollState() != null) {
            if (node.descriptor() instanceof UiVirtualListModel) layoutVirtualList(node, inner);
            else layoutScroll(node, inner);
            layoutOverlayChildren(node, bounds);
            return;
        }
        layoutContainerChildren(node, inner);
        layoutOverlayChildren(node, bounds);
    }

    private void layoutContainerChildren(UiNode node, UiRect inner) {
        UiCustomContext custom = node.customContext();
        if (custom != null) {
            for (int i = 0; i < node.children().size(); i++) {
                UiNode child = node.children().get(i);
                if (isLayoutChild(child)) layoutNode(child, child == custom.overlayNode() ? custom.overlayBounds(inner) : inner);
            }
        } else if (node.type() == UiNodeType.MODAL || node.type() == UiNodeType.POPUP
                || node.type() == UiNodeType.TOOLTIP) {
            layoutOverlay(node, inner);
        } else if (isColumnContainer(node.type())) {
            layoutColumn(node, inner);
        } else if (node.type() == UiNodeType.ROW || node.type() == UiNodeType.BUTTON) {
            layoutRow(node, inner);
        } else if (node.type() == UiNodeType.GRID) {
            layoutGrid(node, inner);
        } else {
            ArrayView<UiNode> children = node.children();
            for (int i = 0; i < children.size(); i++) {
                UiNode child = children.get(i);
                if (isLayoutChild(child)) layoutNode(child, inner);
            }
        }
    }

    private void layoutScroll(UiNode node, UiRect viewport) {
        UiScrollState state = node.scrollState();
        UiRect scrolled = scrolledViewport(node, viewport, state);
        layoutContainerChildren(node, scrolled);
        boolean changed = updateScrollMetrics(node, viewport, scrolled);
        if (node.descriptor() instanceof UiTreeState tree) {
            changed |= tree.revealSelection(UiTreeView.ROW_HEIGHT, node.modifier().gap());
        }
        if (changed) {
            scrolled = scrolledViewport(node, viewport, state);
            layoutContainerChildren(node, scrolled);
            updateScrollMetrics(node, viewport, scrolled);
        }
    }

    private void layoutVirtualList(UiNode node, UiRect viewport) {
        UiVirtualListModel model = (UiVirtualListModel)node.descriptor();
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            model.measuredHeight(model.firstComposed + i,
                    preferredSize(children.get(i), viewport.width(), Float.MAX_VALUE).height());
        }
        if (model.updateEstimate(children.size())) requestCompose();
        if (model.updateMetrics(viewport.width(), viewport.height())) requestCompose();
        if (children.size() != model.endComposed() - model.firstComposed) requestCompose();
        float y = viewport.y() + model.top(model.firstComposed) - model.scroll.y();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            float height = model.height(model.firstComposed + i);
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT,
                    viewport.x(), y, viewport.width(), height), false, true);
            y += height;
        }
    }

    private UiRect scrolledViewport(UiNode node, UiRect viewport, UiScrollState state) {
        return node.rendererRect(RECT_LAYOUT_SCROLLED,
                viewport.x() - state.x(), viewport.y() - state.y(), viewport.width(), viewport.height());
    }

    private boolean updateScrollMetrics(UiNode node, UiRect viewport, UiRect scrolled) {
        float contentRight = scrolled.x() + viewport.width();
        float contentBottom = scrolled.y() + viewport.height();
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiRect childBounds = child.bounds();
            contentRight = Math.max(contentRight, childBounds.right());
            contentBottom = Math.max(contentBottom, childBounds.bottom());
        }
        float contentWidth = Math.max(viewport.width(), contentRight - scrolled.x());
        float contentHeight = Math.max(viewport.height(), contentBottom - scrolled.y());
        return node.scrollState().updateMetrics(viewport.width(), viewport.height(), contentWidth, contentHeight);
    }

    private void layoutColumn(UiNode node, UiRect inner) {
        ArrayView<UiNode> children = node.children();
        int childCount = layoutChildCount(children);
        float gap = node.modifier().gap();
        float availableHeight = Math.max(0.0f, inner.height() - gap * Math.max(0, childCount - 1));
        boolean allowOverflow = node.type() == UiNodeType.SCROLL;
        float fixedPreferred = 0.0f;
        float fixedMinimum = 0.0f;
        float weightedMinimum = 0.0f;
        float weight = 0.0f;
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            if (child.modifier().weight() > 0.0f) {
                weight += child.modifier().weight();
                weightedMinimum += minimumHeight(child);
            } else if (child.modifier().isFillHeight()) {
                weight += 1.0f;
                weightedMinimum += minimumHeight(child);
            } else {
                fixedPreferred += preferredSize(child, inner.width(), availableHeight).height();
                fixedMinimum += minimumHeight(child);
            }
        }
        float minimumTotal = fixedMinimum + weightedMinimum;
        float minimumScale = minimumTotal > 0.0f
                ? Math.min(1.0f, availableHeight / minimumTotal)
                : 1.0f;
        float fixedAllocated = fixedPreferred;
        if (!allowOverflow && minimumScale >= 1.0f && fixedPreferred > fixedMinimum) {
            float fixedRoom = Math.max(fixedMinimum, availableHeight - weightedMinimum);
            float fixedRatio = clamp((fixedRoom - fixedMinimum) / (fixedPreferred - fixedMinimum), 0.0f, 1.0f);
            fixedAllocated = fixedMinimum + (fixedPreferred - fixedMinimum) * fixedRatio;
        } else if (!allowOverflow && minimumScale < 1.0f) {
            fixedAllocated = fixedMinimum * minimumScale;
        }
        float weightedAllocated = allowOverflow
                ? Math.max(0.0f, availableHeight - fixedPreferred)
                : Math.max(0.0f, availableHeight - fixedAllocated);
        float y = inner.y();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            float heightValue;
            float childWeight = child.modifier().weight() > 0.0f
                    ? child.modifier().weight()
                    : child.modifier().isFillHeight() ? 1.0f : 0.0f;
            if (childWeight > 0.0f && weight > 0.0f) {
                if (allowOverflow) {
                    heightValue = weightedAllocated * childWeight / weight;
                } else if (minimumScale < 1.0f) {
                    heightValue = minimumHeight(child) * minimumScale;
                } else {
                    float minimum = minimumHeight(child);
                    float extra = Math.max(0.0f, weightedAllocated - weightedMinimum);
                    heightValue = minimum + extra * childWeight / weight;
                }
            } else {
                float preferred = preferredSize(child, inner.width(), availableHeight).height();
                if (allowOverflow) {
                    heightValue = preferred;
                } else if (minimumScale < 1.0f) {
                    heightValue = minimumHeight(child) * minimumScale;
                } else if (fixedPreferred > fixedMinimum) {
                    float ratio = (fixedAllocated - fixedMinimum) / (fixedPreferred - fixedMinimum);
                    heightValue = minimumHeight(child)
                            + Math.max(0.0f, preferred - minimumHeight(child)) * ratio;
                } else {
                    heightValue = minimumHeight(child);
                }
            }
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT,
                    inner.x(), y, inner.width(), heightValue), allowOverflow, allowOverflow);
            y += heightValue + gap;
        }
    }

    private void layoutRow(UiNode node, UiRect inner) {
        ArrayView<UiNode> children = node.children();
        int childCount = layoutChildCount(children);
        float gap = node.modifier().gap();
        float availableWidth = Math.max(0.0f, inner.width() - gap * Math.max(0, childCount - 1));
        float fixedPreferred = 0.0f;
        float fixedMinimum = 0.0f;
        float weightedMinimum = 0.0f;
        float weight = 0.0f;
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            if (child.modifier().weight() > 0.0f) {
                weight += child.modifier().weight();
                weightedMinimum += minimumWidth(child);
            } else if (child.modifier().isFillWidth()) {
                weight += 1.0f;
                weightedMinimum += minimumWidth(child);
            } else {
                fixedPreferred += preferredSize(child, availableWidth, inner.height()).width();
                fixedMinimum += minimumWidth(child);
            }
        }
        float minimumTotal = fixedMinimum + weightedMinimum;
        float minimumScale = minimumTotal > 0.0f
                ? Math.min(1.0f, availableWidth / minimumTotal)
                : 1.0f;
        float fixedAllocated = fixedPreferred;
        if (minimumScale >= 1.0f && fixedPreferred > fixedMinimum) {
            float fixedRoom = Math.max(fixedMinimum, availableWidth - weightedMinimum);
            float fixedRatio = clamp((fixedRoom - fixedMinimum) / (fixedPreferred - fixedMinimum), 0.0f, 1.0f);
            fixedAllocated = fixedMinimum + (fixedPreferred - fixedMinimum) * fixedRatio;
        } else if (minimumScale < 1.0f) {
            fixedAllocated = fixedMinimum * minimumScale;
        }
        float weightedAllocated = Math.max(0.0f, availableWidth - fixedAllocated);
        float x = inner.x();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize preferred = preferredSize(child, availableWidth, inner.height());
            float widthValue;
            float childWeight = child.modifier().weight() > 0.0f
                    ? child.modifier().weight()
                    : child.modifier().isFillWidth() ? 1.0f : 0.0f;
            if (childWeight > 0.0f && weight > 0.0f) {
                if (minimumScale < 1.0f) {
                    widthValue = minimumWidth(child) * minimumScale;
                } else {
                    float minimum = minimumWidth(child);
                    float extra = Math.max(0.0f, weightedAllocated - weightedMinimum);
                    widthValue = minimum + extra * childWeight / weight;
                }
            } else {
                if (minimumScale < 1.0f) {
                    widthValue = minimumWidth(child) * minimumScale;
                } else if (fixedPreferred > fixedMinimum) {
                    float ratio = (fixedAllocated - fixedMinimum) / (fixedPreferred - fixedMinimum);
                    widthValue = minimumWidth(child)
                            + Math.max(0.0f, preferred.width() - minimumWidth(child)) * ratio;
                } else {
                    widthValue = minimumWidth(child);
                }
            }
            UiModifier childModifier = child.modifier();
            float heightValue = chooseDimension(childModifier.height(), childModifier.isFillHeight(),
                    preferred.height(), inner.height(), minimumHeight(child), childModifier.maxHeight(), false);
            float y = inner.y() + Math.max(0.0f, inner.height() - heightValue) * 0.5f;
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT, x, y, widthValue, heightValue));
            x += widthValue + gap;
        }
    }

    private void layoutGrid(UiNode node, UiRect inner) {
        ArrayView<UiNode> children = node.children();
        int columns = Math.max(1, node.intValue());
        float gap = node.modifier().gap();
        float cellWidth = Math.max(0.0f,
                (inner.width() - gap * Math.max(0, columns - 1)) / columns);
        float y = inner.y();
        float rowHeight = 0.0f;
        int layoutIndex = 0;
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            int column = layoutIndex % columns;
            if (column == 0 && layoutIndex > 0) {
                y += rowHeight + gap;
                rowHeight = 0.0f;
            }
            UiSize preferred = preferredSize(child, cellWidth, inner.height());
            float availableHeight = Math.max(0.0f, inner.bottom() - y);
            float childHeight = Math.min(preferred.height(), availableHeight);
            rowHeight = Math.max(rowHeight, childHeight);
            float x = inner.x() + column * (cellWidth + gap);
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT, x, y, cellWidth, childHeight));
            layoutIndex++;
        }
    }

    private int layoutChildCount(ArrayView<UiNode> children) {
        int count = 0;
        for (int i = 0; i < children.size(); i++) {
            if (isLayoutChild(children.get(i))) {
                count++;
            }
        }
        return count;
    }

    private boolean isLayoutChild(UiNode child) {
        return child != null && child.visible() && !isOverlay(child);
    }

    private void layoutOverlayChildren(UiNode node, UiRect bounds) {
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (child.visible() && isOverlay(child)) {
                if (child.type() == UiNodeType.WINDOW) {
                    layoutWindow(child, bounds);
                } else {
                    child.bounds(bounds);
                    layoutChildren(child, bounds);
                }
            }
        }
    }

    private void layoutWindow(UiNode node, UiRect bounds) {
        if (!(node.descriptor() instanceof UiWindowModel)) {
            return;
        }
        UiRect area = visibleWindowArea(node, bounds);
        UiWindowModel model = (UiWindowModel) node.descriptor();
        UiWindowState state = model.state();
        ensureWindowZOrder(state);
        model.layoutArea(area);
        state.clamp(area);
        UiRect target = node.rendererRect(RECT_LAYOUT_WINDOW_TARGET,
                state.x(), state.y(), state.width(), state.height());
        UiRect actualBounds = animatedBounds(node, target);
        node.bounds(actualBounds);
        layoutChildren(node, actualBounds);
    }

    private UiRect visibleWindowArea(UiNode node, UiRect bounds) {
        UiRect rootBounds = rootNode != null ? rootNode.bounds() : bounds;
        float x = Math.max(bounds.x(), rootBounds.x());
        float y = Math.max(bounds.y(), rootBounds.y());
        float right = Math.min(bounds.right(), rootBounds.right());
        float bottom = Math.min(bounds.bottom(), rootBounds.bottom());
        return node.rendererRect(RECT_LAYOUT_WINDOW_AREA, x, y, right - x, bottom - y);
    }

    private void layoutOverlay(UiNode node, UiRect inner) {
        UiTooltip tooltip = node.descriptor() instanceof UiTooltip ? (UiTooltip) node.descriptor() : null;
        UiRect tooltipAnchor = tooltip != null ? tooltipAnchorBounds(tooltip) : null;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize preferred = preferredSize(child, inner.width(), inner.height());
            float widthValue = chooseDimension(child.modifier().width(), child.modifier().isFillWidth(),
                    preferred.width(), inner.width(), minimumWidth(child), child.modifier().maxWidth(), false);
            float heightValue = chooseDimension(child.modifier().height(), child.modifier().isFillHeight(),
                    preferred.height(), inner.height(), minimumHeight(child), child.modifier().maxHeight(), false);
            float x;
            float y;
            if (tooltip != null) {
                if (tooltipAnchor == null) {
                    layoutChildren(child, child.bounds());
                    continue;
                }
                UiRect anchor = tooltipAnchor;
                x = clamp(anchor.x(), inner.x(), inner.right() - widthValue) + child.modifier().offsetX();
                float aboveY = anchor.y() - heightValue - 8.0f + child.modifier().offsetY();
                float belowY = anchor.bottom() + 8.0f + child.modifier().offsetY();
                y = belowY;
                if (y + heightValue > inner.bottom() && aboveY >= inner.y()) {
                    y = aboveY;
                }
                y = clamp(y, inner.y(), inner.bottom() - heightValue);
            } else if (node.descriptor() instanceof UiPopup popup && Float.isFinite(popup.anchorX())) {
                x = clamp(inner.x() + popup.anchorX(), inner.x(), Math.max(inner.x(), inner.right() - widthValue));
                y = clamp(inner.y() + popup.anchorY(), inner.y(), Math.max(inner.y(), inner.bottom() - heightValue));
            } else {
                x = alignOverlayX(inner, widthValue, overlayHorizontalAlign(node)) + child.modifier().offsetX();
                y = alignOverlayY(inner, heightValue, overlayVerticalAlign(node)) + child.modifier().offsetY();
            }
            UiRect target = child.rendererRect(RECT_LAYOUT_OVERLAY_TARGET, x, y, widthValue, heightValue);
            UiRect childBounds = animatedBounds(child, target);
            child.bounds(childBounds);
            layoutChildren(child, childBounds);
        }
    }

    private UiAlign overlayHorizontalAlign(UiNode node) {
        if (node.descriptor() instanceof UiPopup) {
            return ((UiPopup) node.descriptor()).horizontalAlign();
        }
        if (node.descriptor() instanceof UiTooltip) {
            return ((UiTooltip) node.descriptor()).align();
        }
        return UiAlign.CENTER;
    }

    private UiAlign overlayVerticalAlign(UiNode node) {
        if (node.descriptor() instanceof UiPopup) {
            return ((UiPopup) node.descriptor()).verticalAlign();
        }
        if (node.descriptor() instanceof UiTooltip) {
            return ((UiTooltip) node.descriptor()).align();
        }
        return UiAlign.CENTER;
    }

    private float alignOverlayX(UiRect area, float widthValue, UiAlign align) {
        if (align == UiAlign.START) {
            return area.x();
        }
        if (align == UiAlign.END) {
            return area.right() - widthValue;
        }
        return area.x() + (area.width() - widthValue) * 0.5f;
    }

    private float alignOverlayY(UiRect area, float heightValue, UiAlign align) {
        if (align == UiAlign.START) {
            return area.y();
        }
        if (align == UiAlign.END) {
            return area.bottom() - heightValue;
        }
        return area.y() + (area.height() - heightValue) * 0.5f;
    }

    private boolean isOverlay(UiNode node) {
        return node.type() == UiNodeType.MODAL || node.type() == UiNodeType.POPUP || node.type() == UiNodeType.TOOLTIP
                || node.type() == UiNodeType.WINDOW;
    }

    private UiSize preferredSize(UiNode node, float availableWidth, float availableHeight) {
        UiModifier modifier = node.modifier();
        if (!Float.isNaN(modifier.width())) {
            availableWidth = Math.min(availableWidth, modifier.width());
        }
        if (!Float.isNaN(modifier.maxWidth())) {
            availableWidth = Math.min(availableWidth, modifier.maxWidth());
        }
        UiSize cached = node.cachedPreferredSize(layoutPass, availableWidth, availableHeight);
        if (cached != null) {
            return cached;
        }
        if (!Float.isNaN(modifier.width()) && !Float.isNaN(modifier.height())) {
            UiSize explicit = node.layoutSize(SIZE_PREFERRED_RESULT,
                    Math.max(minimumWidth(node), modifier.width()),
                    Math.max(minimumHeight(node), modifier.height()));
            node.cachePreferredSize(layoutPass, availableWidth, availableHeight, explicit);
            return explicit;
        }
        UiInsets padding = effectivePadding(node);
        UiSize size;
        if (node.descriptor() instanceof UiVirtualListModel) {
            UiVirtualListModel model = (UiVirtualListModel)node.descriptor();
            size = node.layoutSize(SIZE_PREFERRED_BASE, availableWidth,
                    model.preferredHeight() + padding.vertical());
        } else if (isTextInput(node) && node.text() != null) {
            size = textSize(node, node.text(), padding, 0);
        } else if (node.type() == UiNodeType.TEXT) {
            size = textSize(node, node.text(), padding, availableWidth);
        } else if (node.type() == UiNodeType.BUTTON) {
            UiSize text = node.children().isEmpty()
                    ? textSize(node, node.text(), padding, availableWidth)
                    : preferredRowSize(node, availableWidth, availableHeight, padding);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    Math.max(72.0f, text.width() + 16.0f), Math.max(32.0f, text.height() + 6.0f));
        } else if (node.type() == UiNodeType.CHECKBOX) {
            if (!node.checkboxLabel()) {
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        CHECKBOX_SIZE + padding.horizontal(), CHECKBOX_SIZE + padding.vertical());
            } else {
                UiSize text = textSize(node, node.text(), padding, availableWidth);
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        text.width() + CHECKBOX_SIZE + CHECKBOX_LABEL_GAP,
                        Math.max(CHECKBOX_SIZE + padding.vertical(), text.height()));
            }
        } else if (node.type() == UiNodeType.SWITCH) {
            if (!node.checkboxLabel()) {
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        SWITCH_WIDTH + padding.horizontal(), SWITCH_HEIGHT + padding.vertical());
            } else {
                UiSize text = textSize(node, node.text(), padding, availableWidth);
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        text.width() + SWITCH_WIDTH + CHECKBOX_LABEL_GAP,
                        Math.max(SWITCH_HEIGHT + padding.vertical(), text.height()));
            }
        } else if (node.type() == UiNodeType.RADIO_BUTTON) {
            UiSize text = textSize(node, node.text(), padding, availableWidth);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    node.checkboxLabel()
                            ? text.width() + RADIO_SIZE + CHECKBOX_LABEL_GAP
                            : RADIO_SIZE + padding.horizontal(),
                    Math.max(RADIO_SIZE + padding.vertical(), text.height()));
        } else if (node.type() == UiNodeType.SLIDER) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    160.0f + padding.horizontal(), 24.0f + padding.vertical());
        } else if (node.type() == UiNodeType.PROGRESS_BAR) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    160.0f + padding.horizontal(), 16.0f + padding.vertical());
        } else if (node.type() == UiNodeType.LOADING_BAR) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    160.0f + padding.horizontal(), 12.0f + padding.vertical());
        } else if (node.type() == UiNodeType.LOADING_SPINNER) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    28.0f + padding.horizontal(), 28.0f + padding.vertical());
        } else if (node.type() == UiNodeType.DIVIDER) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    64.0f + padding.horizontal(), 1.0f + padding.vertical());
        } else if (node.type() == UiNodeType.COLLAPSE_BAR) {
            UiSize text = textSize(node, node.text(), padding, availableWidth);
            UiSize content = preferredColumnSize(node, availableWidth, availableHeight, padding);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    Math.max(text.width() + 56.0f, content.width()),
                    COLLAPSE_HEADER_HEIGHT + content.height());
        } else if (node.type() == UiNodeType.TABS) {
            size = tabsSize(node, padding);
        } else if (node.type() == UiNodeType.TEXT_FIELD) {
            UiSize text = textSize(node, nodeTextValue(node), padding, availableWidth);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    Math.max(180.0f + padding.horizontal(), text.width() + 12.0f),
                    Math.max(28.0f, text.height() + 2.0f));
        } else if (node.type() == UiNodeType.TEXT_AREA) {
            size = textAreaSize(node, padding, availableWidth);
        } else if (node.type() == UiNodeType.IMAGE && node.image() != null) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    node.image().width() + padding.horizontal(), node.image().height() + padding.vertical());
        } else if (node.type() == UiNodeType.CUSTOM && node.customContext() != null
                && node.customContext().measureFunction() != null) {
            size = node.customContext().measureFunction().measure(
                    node.layoutConstraints(0.0f, 0.0f, availableWidth, availableHeight));
        } else if (node.children().isEmpty()) {
            size = node.layoutSize(SIZE_PREFERRED_BASE, padding.horizontal(), padding.vertical());
        } else if (node.type() == UiNodeType.ROW) {
            size = preferredRowSize(node, availableWidth, availableHeight, padding);
        } else if (node.type() == UiNodeType.GRID) {
            size = preferredGridSize(node, availableWidth, availableHeight, padding);
        } else {
            size = preferredColumnSize(node, availableWidth, availableHeight, padding);
        }
        UiSize result = applyExplicitPreferredSize(node, modifier, size);
        node.cachePreferredSize(layoutPass, availableWidth, availableHeight, result);
        return result;
    }

    private UiSize applyExplicitPreferredSize(UiNode node, UiModifier modifier, UiSize size) {
        float widthValue = !Float.isNaN(modifier.width()) ? modifier.width() : size.width();
        float heightValue = !Float.isNaN(modifier.height()) ? modifier.height() : size.height();
        return node.layoutSize(SIZE_PREFERRED_RESULT,
                Math.max(minimumWidth(node), widthValue),
                Math.max(minimumHeight(node), heightValue));
    }

    private boolean isColumnContainer(UiNodeType type) {
        return type == UiNodeType.COLUMN
                || type == UiNodeType.ROOT
                || type == UiNodeType.PANEL
                || type == UiNodeType.SCROLL
                || type == UiNodeType.ITEM
                || type == UiNodeType.ANIMATED_VISIBILITY
                || type == UiNodeType.COLLAPSE_BAR
                || type == UiNodeType.WINDOW
                || type == UiNodeType.MODAL
                || type == UiNodeType.POPUP
                || type == UiNodeType.TOOLTIP;
    }

    private UiSize preferredColumnSize(UiNode node, float availableWidth, float availableHeight, UiInsets padding) {
        availableWidth = Math.max(0.0f, availableWidth - padding.horizontal());
        availableHeight = Math.max(0.0f, availableHeight - padding.vertical());
        float widthValue = padding.horizontal();
        float heightValue = padding.vertical();
        float gap = node.modifier().gap();
        int count = 0;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize childSize = preferredSize(child, availableWidth, availableHeight);
            widthValue = Math.max(widthValue, childSize.width() + padding.horizontal());
            heightValue += childSize.height();
            count++;
        }
        heightValue += gap * Math.max(0, count - 1);
        return node.layoutSize(SIZE_COLUMN, widthValue, heightValue);
    }

    private UiSize preferredRowSize(UiNode node, float availableWidth, float availableHeight, UiInsets padding) {
        availableWidth = Math.max(0.0f, availableWidth - padding.horizontal());
        availableHeight = Math.max(0.0f, availableHeight - padding.vertical());
        float widthValue = padding.horizontal();
        float heightValue = padding.vertical();
        float gap = node.modifier().gap();
        int count = 0;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize childSize = preferredSize(child, availableWidth, availableHeight);
            widthValue += childSize.width();
            heightValue = Math.max(heightValue, childSize.height() + padding.vertical());
            count++;
        }
        widthValue += gap * Math.max(0, count - 1);
        return node.layoutSize(SIZE_ROW, widthValue, heightValue);
    }

    private UiSize preferredGridSize(UiNode node, float availableWidth, float availableHeight, UiInsets padding) {
        int columns = Math.max(1, node.intValue());
        float gap = node.modifier().gap();
        float innerAvailableWidth = Math.max(0.0f, availableWidth - padding.horizontal());
        float cellAvailableWidth = Math.max(0.0f,
                (innerAvailableWidth - gap * Math.max(0, columns - 1)) / columns);
        float maxCellWidth = 0.0f;
        float rowHeight = 0.0f;
        float rowsHeight = 0.0f;
        int count = 0;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize childSize = preferredSize(child, cellAvailableWidth, availableHeight);
            maxCellWidth = Math.max(maxCellWidth, childSize.width());
            rowHeight = Math.max(rowHeight, childSize.height());
            count++;
            if (count % columns == 0) {
                rowsHeight += rowHeight;
                rowHeight = 0.0f;
            }
        }
        if (count % columns != 0) {
            rowsHeight += rowHeight;
        }
        int rows = count == 0 ? 0 : (count + columns - 1) / columns;
        int usedColumns = Math.min(columns, count);
        float widthValue = padding.horizontal() + maxCellWidth * usedColumns
                + gap * Math.max(0, usedColumns - 1);
        float heightValue = padding.vertical() + rowsHeight + gap * Math.max(0, rows - 1);
        return node.layoutSize(SIZE_COLUMN, widthValue, heightValue);
    }

    private UiSize textSize(UiNode node, String text, UiInsets padding, float availableWidth) {
        int fallbackLength = text != null ? text.codePointCount(0, text.length()) : 0;
        UiTextStyle textStyle = textStyleFor(node);
        float maxWidth = textStyle.wrap() || textStyle.ellipsis()
                ? Math.max(0.0f, availableWidth - padding.horizontal()) : 0.0f;
        BitmapFontLayout layout = textLayout(text, textStyle, maxWidth);
        node.cacheTextLayout(layoutPass, text, textStyle, maxWidth, layout);
        if (layout != null) {
            // Keep the width that produced wrapped lines. Shrinking to the longest
            // trimmed line can change the word breaks when the renderer lays it out again.
            float textWidth = textStyle.wrap() && maxWidth > 0.0f && layout.lines().size() > 1
                    ? maxWidth : (float)Math.ceil(layout.width());
            return node.layoutSize(SIZE_TEXT,
                    textWidth + padding.horizontal(), layout.height() + padding.vertical());
        }
        return node.layoutSize(SIZE_TEXT,
                fallbackLength * 8.0f + padding.horizontal(), 20.0f + padding.vertical());
    }

    private UiSize textAreaSize(UiNode node, UiInsets padding, float availableWidth) {
        UiTextFieldModel model = textModel(node);
        UiTextAreaOptions options = model != null ? model.textAreaOptions() : UiTextAreaOptions.defaults();
        UiSize text = textSize(node, nodeTextValue(node), padding, Math.max(0.0f, availableWidth - padding.horizontal()));
        float height = Math.max(options.minHeight(), text.height() + 2.0f);
        if (options.autoGrow() && !Float.isNaN(options.maxHeight())) {
            height = Math.min(height, options.maxHeight());
        } else if (!options.autoGrow()) {
            height = options.minHeight();
        }
        return node.layoutSize(SIZE_TEXT_AREA,
                Math.max(220.0f + padding.horizontal(), Math.min(availableWidth, text.width() + 12.0f)), height);
    }

    private UiSize tabsSize(UiNode node, UiInsets padding) {
        UiTabsModel model = tabsModel(node);
        int count = model != null ? model.count() : 0;
        UiTextStyle style = textStyleFor(node);
        float width = padding.horizontal();
        float height = Math.max(32.0f, textLineHeight(style) + 12.0f) + padding.vertical();
        for (int i = 0; i < count; i++) {
            width += Math.max(68.0f, textWidth(model.label(i), style) + 28.0f);
        }
        return node.layoutSize(SIZE_TABS, width, height);
    }

    private void updateTextAreaMetrics(UiNode node) {
        if (node == null || node.type() != UiNodeType.TEXT_AREA || !(node.descriptor() instanceof UiTextFieldModel)) {
            return;
        }
        UiTextFieldModel model = (UiTextFieldModel) node.descriptor();
        UiScrollState state = model.scrollState();
        if (state == null) {
            return;
        }
        UiRect viewport = textInputBounds(node);
        UiTextStyle style = textStyleFor(node);
        float lineHeight = textLineHeight(style);
        String value = model.value();
        int lineCount = textLineCount(value);
        float contentHeight = Math.max(viewport.height(), lineCount * lineHeight);
        float contentWidth = Math.max(viewport.width(), maxTextLineWidth(value, style));
        state.updateMetrics(viewport.width(), viewport.height(), contentWidth, contentHeight);
    }

    private String nodeTextValue(UiNode node) {
        if (isTextInput(node) && node.descriptor() instanceof UiTextFieldModel) {
            return ((UiTextFieldModel) node.descriptor()).value();
        }
        return node.text();
    }

    private String defaultStyleName(UiNodeType type) {
        if (type == UiNodeType.BUTTON) {
            return "button";
        }
        if (type == UiNodeType.PANEL) {
            return "panel";
        }
        if (type == UiNodeType.CHECKBOX) {
            return "checkbox";
        }
        if (type == UiNodeType.SWITCH) {
            return "switch";
        }
        if (type == UiNodeType.RADIO_BUTTON) {
            return "radio-button";
        }
        if (type == UiNodeType.SLIDER) {
            return "slider";
        }
        if (type == UiNodeType.PROGRESS_BAR) {
            return "progress-bar";
        }
        if (type == UiNodeType.LOADING_BAR || type == UiNodeType.LOADING_SPINNER) {
            return "loading-indicator";
        }
        if (type == UiNodeType.DIVIDER) {
            return "divider";
        }
        if (type == UiNodeType.COLLAPSE_BAR) {
            return "collapse-bar";
        }
        if (type == UiNodeType.TEXT_FIELD) {
            return "text-field";
        }
        if (type == UiNodeType.TEXT_AREA) {
            return "text-area";
        }
        if (type == UiNodeType.TABS) {
            return "tabs";
        }
        if (type == UiNodeType.WINDOW) {
            return "window";
        }
        if (type == UiNodeType.TEXT) {
            return "text";
        }
        return null;
    }

    private float chooseDimension(float explicit, boolean fill, float preferred, float available, float min, float max,
            boolean allowOverflow) {
        float value = !Float.isNaN(explicit) ? explicit : fill ? available : preferred;
        if (!Float.isNaN(min)) {
            value = Math.max(value, min);
        }
        if (!Float.isNaN(max)) {
            value = Math.min(value, max);
        }
        if (!allowOverflow) {
            value = Math.min(value, Math.max(0.0f, available));
        }
        return Math.max(0.0f, value);
    }

    private float minimumWidth(UiNode node) {
        float modifierMinimum = node != null ? node.modifier().minWidth() : Float.NaN;
        UiStyle style = node != null ? styleFor(node) : null;
        float styleMinimum = style != null ? style.minimumSize().width() : 0.0f;
        return Math.max(styleMinimum, Float.isNaN(modifierMinimum) ? 0.0f : modifierMinimum);
    }

    private float minimumHeight(UiNode node) {
        float modifierMinimum = node != null ? node.modifier().minHeight() : Float.NaN;
        UiStyle style = node != null ? styleFor(node) : null;
        float styleMinimum = style != null ? style.minimumSize().height() : 0.0f;
        return Math.max(styleMinimum, Float.isNaN(modifierMinimum) ? 0.0f : modifierMinimum);
    }

    private float alignX(UiRect area, float width, UiAlign align) {
        if (align == UiAlign.CENTER) {
            return area.x() + (area.width() - width) * 0.5f;
        }
        if (align == UiAlign.END) {
            return area.right() - width;
        }
        return area.x();
    }

    private boolean hitTest(UiNode node, float x, float y, HitResult result) {
        if (!node.visible() || !node.modifier().enabled()) {
            return false;
        }
        float localX = node.hitLocalX(x);
        float localY = node.hitLocalY(y);
        boolean contains = shapeFor(node).contains(node.bounds(), localX, localY);
        if (!contains && clipsHitToBounds(node)) {
            return false;
        }
        if (node.type() == UiNodeType.WINDOW
                && (windowTitleBar(node).contains(localX, localY) || windowResizeHandle(node).contains(localX, localY))) {
            result.set(node, false);
            return true;
        }
        ArrayView<UiNode> children = node.children();
        if (children.size() > 1 && hasLayeredChildren(children)) {
            ArrayView<UiNode> ordered = orderedChildren(node, true);
            for (int i = 0; i < ordered.size(); i++) {
                if (hitTest(ordered.get(i), x, y, result)) {
                    return true;
                }
            }
        } else {
            for (int i = children.size() - 1; i >= 0; i--) {
                if (hitTest(children.get(i), x, y, result)) {
                    return true;
                }
            }
        }
        if (!contains) {
            return false;
        }
        if (acceptsInput(node)) {
            result.set(node, false);
            return true;
        }
        if (blocksInput(node)) {
            result.set(null, true);
            return true;
        }
        return false;
    }

    private boolean insidePopupContent(UiNode popup, float x, float y) {
        for (int i = 0; i < popup.children().size(); i++) {
            UiNode child = popup.children().get(i);
            if (child.visible() && child.bounds().contains(child.hitLocalX(x), child.hitLocalY(y))) return true;
        }
        return false;
    }

    private boolean clipsHitToBounds(UiNode node) {
        UiNodeType type = node.type();
        return node.modifier().clipsToBounds()
                || type == UiNodeType.ROOT
                || type == UiNodeType.SCROLL
                || type == UiNodeType.TEXT_AREA
                || type == UiNodeType.WINDOW
                || type == UiNodeType.MODAL
                || type == UiNodeType.POPUP
                || type == UiNodeType.TOOLTIP;
    }

    private ArrayView<UiNode> orderedChildren(UiNode node, boolean frontToBack) {
        ArrayView<UiNode> children = node.children();
        if (children.size() < 2 || !hasLayeredChildren(children)) {
            return children;
        }
        if (!node.hasChildOrderRevision(childOrderRevision)) {
            Array<UiNode> ordered = node.mutableOrderedChildren();
            ordered.clear();
            for (int i = 0; i < children.size(); i++) {
                ordered.add(children.get(i));
            }
            sortLayeredChildren(ordered);

            Array<UiNode> reverse = node.mutableReverseOrderedChildren();
            reverse.clear();
            for (int i = ordered.size() - 1; i >= 0; i--) {
                reverse.add(ordered.get(i));
            }
            node.childOrderRevision(childOrderRevision);
        }
        return node.orderedChildren(frontToBack);
    }

    private void sortLayeredChildren(Array<UiNode> children) {
        for (int i = 1; i < children.size(); i++) {
            UiNode value = children.get(i);
            int insertion = i;
            while (insertion > 0 && compareLayeredChildren(children.get(insertion - 1), value) > 0) {
                children.set(insertion, children.get(insertion - 1));
                insertion--;
            }
            children.set(insertion, value);
        }
    }

    private int compareLayeredChildren(UiNode left, UiNode right) {
        int leftLayer = layerRank(left);
        int rightLayer = layerRank(right);
        if (leftLayer != rightLayer) {
            return leftLayer < rightLayer ? -1 : 1;
        }
        if (left.type() == UiNodeType.WINDOW && right.type() == UiNodeType.WINDOW) {
            int leftZ = windowZOrder(left);
            int rightZ = windowZOrder(right);
            if (leftZ != rightZ) {
                return leftZ < rightZ ? -1 : 1;
            }
        }
        return 0;
    }

    private boolean hasLayeredChildren(ArrayView<UiNode> children) {
        for (int i = 0; i < children.size(); i++) {
            if (layerRank(children.get(i)) > 0) {
                return true;
            }
        }
        return false;
    }

    private int layerRank(UiNode node) {
        if (node.type() == UiNodeType.WINDOW) {
            return 1;
        }
        if (node.type() == UiNodeType.POPUP || node.type() == UiNodeType.TOOLTIP) {
            return 2;
        }
        if (node.type() == UiNodeType.MODAL) {
            return 3;
        }
        return 0;
    }

    private int windowZOrder(UiNode node) {
        UiWindowState state = windowState(node);
        return state != null ? state.zOrder() : 0;
    }

    private boolean acceptsInput(UiNode node) {
        if (!node.modifier().enabled()) {
            return false;
        }
        return node.activatable() || node.modifier().focusable() || node.type() == UiNodeType.SCROLL
                || node.type() == UiNodeType.SLIDER || node.type() == UiNodeType.TABS || isTextInput(node)
                || node.type() == UiNodeType.WINDOW || hasTooltipTarget(node) || surfaceInput(node) != null;
    }

    private boolean blocksInput(UiNode node) {
        if (node == null) {
            return false;
        }
        if (node.type() == UiNodeType.MODAL) {
            return true;
        }
        return node.type() == UiNodeType.POPUP && node.descriptor() instanceof UiPopup
                && ((UiPopup) node.descriptor()).blockingInput();
    }

    private boolean isFocusable(UiNode node) {
        return inputEligible(node) && node.modifier().focusable()
                && (activeModal == null || descendantOf(node, activeModal));
    }

    private boolean inputEligible(UiNode node) {
        for (UiNode current = node; current != null; current = current.parent()) {
            if (current.isDisposed() || !current.wasUsedInComposition(compositionPass)
                    || !current.visible() || !current.modifier().enabled()) {
                return false;
            }
            if (current == rootNode) {
                return true;
            }
        }
        return false;
    }

    private boolean descendantOf(UiNode node, UiNode ancestor) {
        for (UiNode current = node; current != null; current = current.parent()) {
            if (current == ancestor) return true;
        }
        return false;
    }

    private UiNode topOverlay(UiNode node, UiNodeType type) {
        if (!inputEligible(node)) return null;
        ArrayView<UiNode> children = renderChildren(node);
        for (int i = children.size() - 1; i >= 0; i--) {
            UiNode modal = topOverlay(children.get(i), type);
            if (modal != null) return modal;
        }
        return node.type() == type ? node : null;
    }

    private void reconcileInputState() {
        UiNode nextModal = topOverlay(rootNode, UiNodeType.MODAL);
        UiNode restore = null;
        int existing = nextModal != null ? modalStack.indexOf(nextModal) : -1;
        while (!modalStack.isEmpty()) {
            int last = modalStack.size() - 1;
            if (nextModal != null && ((existing >= 0 && last <= existing)
                    || (existing < 0 && inputEligible(modalStack.get(last))))) break;
            modalStack.removeIndex(last);
            restore = modalPreviousFocus.removeIndex(last);
        }
        if (nextModal != null && (modalStack.isEmpty()
                || modalStack.get(modalStack.size() - 1) != nextModal)) {
            modalStack.add(nextModal);
            modalPreviousFocus.add(restore != null ? restore : focusedNode);
        }
        boolean modalChanged = activeModal != nextModal;
        activeModal = nextModal;
        if (!feedbackOnly && (modalChanged || (focusedNode != null && !isFocusable(focusedNode)))) {
            UiNode owner = focusOwner(focusedNode);
            if (!modalChanged && owner != focusedNode && isFocusable(owner)) restore = owner;
            setFocused(isFocusable(restore) ? restore : null);
            if (focusedNode == null && activeModal != null) focusNext(1);
        } else if (!feedbackOnly && focusedNode != null && focusedNode.customContext() != null) {
            // A focused surface may have just composed an editor.
            setFocused(focusedNode);
        }
        if (hoveredNode != null && (!inputEligible(hoveredNode)
                || feedbackOnly && !feedbackEligible(hoveredNode))) {
            setHovered(null);
        }
        for (int i = 0; i < heldPointers.size(); i++) {
            HeldPointer held = heldPointers.get(i);
            if (held.state != null && (held.node.descriptor() != held.state || !inputEligible(held.node)
                    || activeModal != null && !descendantOf(held.node, activeModal))) releaseHold(held);
        }
        if (capturedSurfaceNode != null && (!inputEligible(capturedSurfaceNode)
                || (activeModal != null && !descendantOf(capturedSurfaceNode, activeModal)))) {
            cancelSurfaceCapture();
        }
        if (pressedNode != null && (!inputEligible(pressedNode)
                || (activeModal != null && !descendantOf(pressedNode, activeModal)))) {
            pressedNode.pressed(false);
            pressedNode = null;
        }
        if (activeTextNode != null && !isFocusable(activeTextNode)) activeTextNode = null;
        if (activeScrollNode != null && (!inputEligible(activeScrollNode)
                || (activeModal != null && !descendantOf(activeScrollNode, activeModal)))) {
            activeScrollNode = null;
            activeScrollPointerMode = SCROLL_POINTER_NONE;
        }
        if (activeWindowNode != null && (!inputEligible(activeWindowNode)
                || (activeModal != null && !descendantOf(activeWindowNode, activeModal)))) {
            activeWindowNode = null;
            activeWindowState = null;
            activeWindowPointerMode = WINDOW_POINTER_NONE;
        }
    }

    private UiSurfaceInput surfaceInput(UiNode node) {
        if (node == null || node.type() != UiNodeType.CUSTOM || node.customContext() == null) {
            return null;
        }
        return node.customContext().surfaceInput();
    }

    private UiPointerResult dispatchSurfacePointer(UiNode node, UiPointerPhase phase, PointerEvent event,
            float x, float y) {
        UiSurfaceInput surface = surfaceInput(node);
        if (surface == null || event == null) {
            return UiPointerResult.IGNORED;
        }
        boolean captured = capturedSurfaceNode == node
                && capturedSurfacePointerId == event.pointerId()
                && capturedSurfacePointerType == event.type();
        UiPointerResult result = surface.pointer(surfacePointerEvent.configure(
                phase, event.timeNanos(), event.pointerId(), event.type(), event.button(),
                node.hitLocalX(x), node.hitLocalY(y), event.scrollX(), event.scrollY(), node.bounds(), captured, node.focused()));
        if (captured) {
            rememberCapturedSurfaceEvent(event, x, y);
        }
        return result != null ? result : UiPointerResult.IGNORED;
    }

    private void applySurfacePointerResult(UiNode node, PointerEvent event, float x, float y,
            UiPointerResult result) {
        UiPointerResult actual = result != null ? result : UiPointerResult.IGNORED;
        if (actual == UiPointerResult.CAPTURE) {
            captureSurfacePointer(node, event, x, y);
        } else if (actual == UiPointerResult.RELEASE) {
            releaseSurfaceCapture(node);
        }
    }

    private void captureSurfacePointer(UiNode node, PointerEvent event, float x, float y) {
        if (node == null || event == null || surfaceInput(node) == null) {
            return;
        }
        if (capturedSurfaceNode != null && capturedSurfaceNode != node) {
            cancelSurfaceCapture();
        }
        capturedSurfaceNode = node;
        capturedSurfacePointerId = event.pointerId();
        capturedSurfacePointerType = event.type();
        capturedSurfaceButton = event.button();
        rememberCapturedSurfaceEvent(event, x, y);
    }

    private void rememberCapturedSurfaceEvent(PointerEvent event, float x, float y) {
        capturedSurfaceTimeNanos = event.timeNanos();
        capturedSurfaceButton = event.button();
        capturedSurfaceX = x;
        capturedSurfaceY = y;
    }

    private boolean ownsSurfaceCapture(PointerEvent event) {
        if (capturedSurfaceNode == null || event == null) {
            return false;
        }
        if (surfaceInput(capturedSurfaceNode) == null || !capturedSurfaceNode.modifier().enabled()) {
            cancelSurfaceCapture();
            return false;
        }
        return capturedSurfacePointerId == event.pointerId() && capturedSurfacePointerType == event.type();
    }

    private void releaseSurfaceCapture(UiNode node) {
        if (capturedSurfaceNode != node) {
            return;
        }
        capturedSurfaceNode = null;
        capturedSurfacePointerId = 0;
        capturedSurfacePointerType = PointerType.MOUSE;
        capturedSurfaceButton = MouseButton.UNKNOWN;
        capturedSurfaceTimeNanos = 0L;
        capturedSurfaceX = 0.0f;
        capturedSurfaceY = 0.0f;
    }

    private void cancelSurfaceCapture() {
        UiNode captured = capturedSurfaceNode;
        if (captured == null) {
            return;
        }
        UiSurfaceInput surface = surfaceInput(captured);
        try {
            if (surface != null) {
                surface.pointer(surfacePointerEvent.configure(
                        UiPointerPhase.CANCEL, capturedSurfaceTimeNanos, capturedSurfacePointerId,
                        capturedSurfacePointerType, capturedSurfaceButton,
                        captured.hitLocalX(capturedSurfaceX), captured.hitLocalY(capturedSurfaceY),
                        0.0f, 0.0f, captured.bounds(), true, captured.focused()));
            }
        } finally {
            if (pressedNode == captured) {
                captured.pressed(false);
                pressedNode = null;
            }
            releaseSurfaceCapture(captured);
        }
    }

    private UiNode focusOwner(UiNode node) {
        for (UiNode current = node; current != null; current = current.parent()) {
            if (surfaceInput(current) != null) return current;
        }
        return node;
    }

    private void notifySurfaceFocus(UiNode node, boolean focused) {
        UiSurfaceInput surface = surfaceInput(focusOwner(node));
        if (surface != null) {
            surface.focusChanged(focused);
        }
    }

    private boolean isSlider(UiNode node) {
        return node != null && node.type() == UiNodeType.SLIDER && node.modifier().enabled();
    }

    private boolean isTabs(UiNode node) {
        return node != null && node.type() == UiNodeType.TABS && node.modifier().enabled();
    }

    UiTabsModel tabsModel(UiNode node) {
        return node != null && node.type() == UiNodeType.TABS && node.descriptor() instanceof UiTabsModel
                ? (UiTabsModel) node.descriptor()
                : null;
    }

    int tabCount(UiNode node) {
        UiTabsModel model = tabsModel(node);
        return model != null ? model.count() : 0;
    }

    String tabLabel(UiNode node, int index) {
        UiTabsModel model = tabsModel(node);
        return model != null ? model.label(index) : "";
    }

    int tabActiveIndex(UiNode node) {
        UiTabsModel model = tabsModel(node);
        return model != null ? model.clamp(node.intValue()) : -1;
    }

    UiRect tabBounds(UiNode node, int index) {
        int count = tabCount(node);
        if (count <= 0 || index < 0 || index >= count) {
            return UiRect.ZERO;
        }
        UiRect bounds = node.bounds();
        UiInsets padding = effectivePadding(node);
        float contentX = bounds.x() + padding.left();
        float contentY = bounds.y() + padding.top();
        float contentWidth = Math.max(0.0f, bounds.width() - padding.horizontal());
        float contentHeight = Math.max(0.0f, bounds.height() - padding.vertical());
        float tabWidth = contentWidth / count;
        float x = contentX + tabWidth * index;
        float width = index == count - 1 ? Math.max(0.0f, contentX + contentWidth - x) : tabWidth;
        return node.rendererRect(RECT_TAB_BASE + index, x, contentY, width, contentHeight);
    }

    private int tabIndexAt(UiNode node, float x, float y) {
        x = node.hitLocalX(x);
        y = node.hitLocalY(y);
        int count = tabCount(node);
        if (count <= 0) {
            return -1;
        }
        UiRect bounds = node.bounds();
        UiInsets padding = effectivePadding(node);
        float contentX = bounds.x() + padding.left();
        float contentY = bounds.y() + padding.top();
        float contentWidth = Math.max(0.0f, bounds.width() - padding.horizontal());
        float contentHeight = Math.max(0.0f, bounds.height() - padding.vertical());
        if (x < contentX || y < contentY || x > contentX + contentWidth || y > contentY + contentHeight
                || contentWidth <= 0.0f) {
            return -1;
        }
        int index = (int) ((x - contentX) / Math.max(1.0f, contentWidth / count));
        return Math.max(0, Math.min(count - 1, index));
    }

    private void selectTabFromPointer(UiNode node, float x, float y) {
        int index = tabIndexAt(node, x, y);
        if (index >= 0) {
            selectTab(node, index);
        }
    }

    private void selectTab(UiNode node, int index) {
        UiTabsModel model = tabsModel(node);
        if (model == null) {
            return;
        }
        int selected = model.clamp(index);
        if (selected < 0) {
            return;
        }
        model.select(selected);
        node.intValue(selected);
        requestCompose();
    }

    private boolean handleTabsKey(UiNode node, Key key) {
        if (!isTabs(node)) {
            return false;
        }
        int count = tabCount(node);
        if (count <= 0) {
            return false;
        }
        int active = tabActiveIndex(node);
        if (key == Key.LEFT) {
            selectTab(node, active <= 0 ? count - 1 : active - 1);
            return true;
        }
        if (key == Key.RIGHT) {
            selectTab(node, active >= count - 1 ? 0 : active + 1);
            return true;
        }
        if (key == Key.HOME) {
            selectTab(node, 0);
            return true;
        }
        if (key == Key.END) {
            selectTab(node, count - 1);
            return true;
        }
        return false;
    }

    private void setHovered(UiNode node) {
        if (hoveredNode == node) {
            return;
        }
        if (hoveredNode != null) {
            hoveredNode.hovered(false);
        }
        hoveredNode = node;
        if (hoveredNode != null) {
            hoveredNode.hovered(true);
        }
        if (feedbackOnly) {
            return;
        }
        tooltipHoverNode = node;
        tooltipHoverStartSeconds = elapsedSeconds;
        tooltipWakeSeconds = -1.0f;
        requestCompose();
    }

    private void scheduleTooltipWake(float wakeSeconds) {
        if (wakeSeconds < 0.0f) {
            return;
        }
        if (tooltipWakeSeconds < 0.0f || wakeSeconds < tooltipWakeSeconds) {
            tooltipWakeSeconds = wakeSeconds;
        }
    }

    private boolean tooltipWakeDue(float previousElapsedSeconds, float currentElapsedSeconds) {
        return tooltipWakeSeconds >= 0.0f
                && previousElapsedSeconds < tooltipWakeSeconds
                && currentElapsedSeconds >= tooltipWakeSeconds;
    }

    private String nodeLabel(UiNode node) {
        if (node == null) {
            return null;
        }
        String text = node.text();
        if (hasVisibleText(text)) {
            return text;
        }
        String semanticLabel = node.modifier().semanticLabel();
        return semanticLabel != null && semanticLabel.length() > 0 ? semanticLabel : text;
    }

    private boolean hasVisibleText(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasTooltipTarget(UiNode node) {
        return node != null && node.modifier() != null
                && node.modifier().tooltipTarget() != null
                && node.modifier().tooltipTarget().length() > 0;
    }

    private String tooltipTarget(UiNode node) {
        if (hasTooltipTarget(node)) {
            return node.modifier().tooltipTarget();
        }
        return nodeLabel(node);
    }

    private void setFocused(UiNode node) {
        boolean selectText = false;
        if (node != null && node.customContext() != null) {
            var context = node.customContext();
            UiNode overlay = context.focusTarget();
            if (isFocusable(overlay)) {
                node = overlay;
                selectText = context.selectInitialText();
            }
        }
        if (focusedNode == node) {
            return;
        }
        textTaps.clear();
        UiNode previous = focusedNode;
        boolean ownerChanged = focusOwner(previous) != focusOwner(node);
        if (focusedNode != null) {
            UiTextFieldModel previousText = textModel(focusedNode);
            if (previousText != null) {
                // Selection belongs to the focused editor; retain its insertion position only.
                previousText.loseFocus();
            }
            if (ownerChanged) notifySurfaceFocus(focusedNode, false);
            focusedNode.focused(false);
        }
        focusedNode = node;
        if (focusedNode != null) {
            focusedNode.focused(true);
            if (selectText && textModel(focusedNode) != null) textModel(focusedNode).selectAll();
            if (ownerChanged) notifySurfaceFocus(focusedNode, true);
        }
        updatePlatformTextInput(previous, focusedNode);
    }

    private void updatePlatformTextInput(UiNode previous, UiNode next) {
        if (input == null) {
            return;
        }
        if (requestsPlatformTextInput(next)) {
            input.showTextInput(textInputRequest(next));
        } else if (requestsPlatformTextInput(previous)) {
            input.hideTextInput();
        }
    }

    private void requestPlatformTextInput(UiNode node) {
        if (input != null && requestsPlatformTextInput(node)) {
            input.showTextInput(textInputRequest(node));
        }
    }

    private void updatePlatformTextInput(UiNode node) {
        if (input != null && requestsPlatformTextInput(node)) {
            input.updateTextInput(textInputRequest(node));
        }
    }

    private void hidePlatformTextInput(Input targetInput) {
        if (targetInput != null && requestsPlatformTextInput(focusedNode)) {
            targetInput.hideTextInput();
        }
    }

    private boolean requestsPlatformTextInput(UiNode node) {
        UiTextFieldModel model = textModel(node);
        return model != null && !model.readOnly();
    }

    private TextInputRequest textInputRequest(UiNode node) {
        UiTextFieldModel model = textModel(node);
        if (model == null) {
            return TextInputRequest.builder().build();
        }
        UiRect bounds = platformTextInputBounds(node, model);
        float scale = logicalUiScale();
        return TextInputRequest.builder()
                .text(model.value())
                .selection(model.selectionStart(), model.selectionEnd())
                .multiline(model.multiline())
                .password(model.password())
                .readOnly(model.readOnly())
                .type(textInputType(model.inputFilter()))
                .bounds(displayX(bounds.x()), displayY(bounds.y()),
                        Math.max(1, Math.round(bounds.width() * scale)),
                        Math.max(1, Math.round(bounds.height() * scale)))
                .build();
    }

    private TextInputType textInputType(UiTextInputFilter inputFilter) {
        if (inputFilter == UiTextInputFilter.INTEGER) {
            return TextInputType.INTEGER;
        }
        if (inputFilter == UiTextInputFilter.FLOAT) {
            return TextInputType.DECIMAL;
        }
        return TextInputType.TEXT;
    }

    private boolean isTextInput(UiNode node) {
        return node != null && (node.type() == UiNodeType.TEXT_FIELD || node.type() == UiNodeType.TEXT_AREA);
    }

    private UiTextFieldModel textModel(UiNode node) {
        return isTextInput(node) && node.descriptor() instanceof UiTextFieldModel
                ? (UiTextFieldModel) node.descriptor()
                : null;
    }

    UiTextStyle textStyleFor(UiNode node) {
        if (node.type() == UiNodeType.TEXT && node.modifier().style() == null
                && node.modifier().inlineStyle() == null) {
            for (UiNode parent = node.parent(); parent != null; parent = parent.parent()) {
                if (parent.type() == UiNodeType.BUTTON) {
                    UiStyle button = styleFor(parent);
                    if (button != null) return stateStyle(parent, button).textStyle();
                    break;
                }
            }
        }
        UiStyle style = styleFor(node);
        return style != null ? stateStyle(node, style).textStyle() : UiTextStyle.text();
    }

    static UiStyle stateStyle(UiNode node, UiStyle style) {
        if (!node.modifier().enabled() && style.disabled() != null) return style.disabled();
        if (node.pressed() && style.pressed() != null) return style.pressed();
        if (node.hovered() && style.hover() != null) return style.hover();
        if (node.focused() && style.focused() != null) return style.focused();
        return style;
    }

    private UiRect textInputBounds(UiNode node) {
        UiRect bounds = node.bounds();
        UiInsets padding = effectivePadding(node);
        return node.rendererRect(RECT_TEXT_INPUT, bounds.x() + padding.left(), bounds.y() + padding.top(),
                bounds.width() - padding.horizontal(), bounds.height() - padding.vertical());
    }

    private UiRect platformTextInputBounds(UiNode node, UiTextFieldModel model) {
        UiRect bounds = textInputBounds(node);
        if (node == null || model == null || node.type() != UiNodeType.TEXT_AREA) {
            return bounds;
        }
        float lineHeight = textLineHeight(textStyleFor(node));
        int line = lineIndexForOffset(model.value(), model.cursor());
        float scrollY = model.scrollState() != null ? model.scrollState().y() : 0.0f;
        return node.rendererRect(RECT_PLATFORM_TEXT_INPUT, bounds.x(),
                bounds.y() + line * lineHeight - scrollY, bounds.width(), lineHeight);
    }

    private float textLineHeight(UiTextStyle style) {
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        BitmapFontLayout layout = textLayout("M", actual, 0.0f);
        if (layout != null) {
            return Math.max(actual.lineHeight(), layout.lineHeight());
        }
        return Math.max(10.0f, actual.lineHeight());
    }

    private int textLineCount(String value) {
        String text = value != null ? value : "";
        int count = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }

    private float maxTextLineWidth(String value, UiTextStyle style) {
        String text = value != null ? value : "";
        float width = 0.0f;
        int start = 0;
        for (int i = 0; i <= text.length(); i++) {
            if (i == text.length() || text.charAt(i) == '\n') {
                width = Math.max(width, textWidth(text, start, i, style));
                start = i + 1;
            }
        }
        return width;
    }

    private void beginTextSelection(UiNode node, float x, float y, boolean extend) {
        UiTextFieldModel model = textModel(node);
        if (model == null) {
            return;
        }
        int cursor = textIndexAtPointer(node, x, y);
        if (extend) {
            model.select(model.selectionStart(), cursor);
        } else {
            model.cursor(cursor);
        }
        activeTextNode = node;
        activeTextSelectionAnchor = model.selectionStart();
        activeTextSelectionStartX = x;
        activeTextSelectionStartY = y;
        activeTextSelectionMoved = false;
        updateEditingCaret(node, model);
        requestCompose();
    }

    private void updateActiveTextSelection(float x, float y, boolean dragging) {
        UiTextFieldModel model = textModel(activeTextNode);
        if (model == null) {
            return;
        }
        float deltaX = x - activeTextSelectionStartX;
        float deltaY = y - activeTextSelectionStartY;
        float slop = UiTapSequence.SLOP;
        if (deltaX * deltaX + deltaY * deltaY >= slop * slop) {
            activeTextSelectionMoved = true;
        }
        if (model.readOnly() && dragging && activeTextSelectionMoved) {
            scrollReadOnlyDrag(activeTextNode, model, x, y);
        }
        model.select(activeTextSelectionAnchor, textIndexAtPointer(activeTextNode, x, y));
        updateEditingCaret(activeTextNode, model);
        requestCompose();
    }

    private void scrollReadOnlyDrag(UiNode node, UiTextFieldModel model, float x, float y) {
        UiRect viewport = textInputBounds(node);
        float localX = node.hitLocalX(x);
        float localY = node.hitLocalY(y);
        float dx = localX - Math.clamp(localX, viewport.x(), viewport.right());
        float dy = localY - Math.clamp(localY, viewport.y(), viewport.bottom());
        if (model.multiline()) {
            model.scrollState().scrollBy(dx, dy);
        } else if (dx != 0) {
            model.scrollFieldBy(dx, textWidth(model.value(), textStyleFor(node)), viewport.width());
        }
    }

    private void beginTouchTextAreaGesture(UiNode node, float x, float y) {
        UiTextFieldModel model = textModel(node);
        if (model == null) {
            return;
        }
        pendingTouchTextAreaNode = node;
        pendingTouchTextAreaStartX = x;
        pendingTouchTextAreaStartY = y;
    }

    private boolean updatePendingTouchTextAreaGesture(float x, float y) {
        UiNode node = pendingTouchTextAreaNode;
        if (node == null) {
            return false;
        }
        float deltaX = x - pendingTouchTextAreaStartX;
        float deltaY = y - pendingTouchTextAreaStartY;
        float slop = TOUCH_TEXT_AREA_DRAG_SLOP;
        if (deltaX * deltaX + deltaY * deltaY < slop * slop) {
            return false;
        }
        if (beginScrollBodyPointer(node, pendingTouchTextAreaStartX, pendingTouchTextAreaStartY)) {
            pendingTouchTextAreaNode = null;
            cancelPendingTextInputTapGesture();
            clearPendingScrollBodyGesture();
            updateActiveScrollPointer(x, y);
            return true;
        } else {
            pendingTouchTextAreaNode = null;
        }
        return false;
    }

    private int textIndexAtPointer(UiNode node, float x, float y) {
        UiTextFieldModel model = textModel(node);
        if (model == null) {
            return 0;
        }
        x = node.hitLocalX(x);
        y = node.hitLocalY(y);
        String value = model.value();
        UiTextStyle style = textStyleFor(node);
        UiRect bounds = textInputBounds(node);
        float localX = x - bounds.x() + model.scrollX();
        float localY = y - bounds.y();
        if (node.type() == UiNodeType.TEXT_AREA && model.scrollState() != null) {
            localY += model.scrollState().y();
        }
        int line = node.type() == UiNodeType.TEXT_AREA
                ? Math.max(0, Math.min(textLineCount(value) - 1, (int) (localY / Math.max(1.0f, textLineHeight(style)))))
                : 0;
        int lineStart = lineStart(value, line);
        int lineEnd = lineEnd(value, lineStart);
        return textIndexForX(value, lineStart, lineEnd, style, Math.max(0.0f, localX));
    }

    private int textCharacterAtPointer(UiNode node, float x, float y) {
        UiTextFieldModel model = textModel(node);
        if (model == null) {
            return -1;
        }
        String value = model.value();
        UiTextStyle style = textStyleFor(node);
        UiRect bounds = textInputBounds(node);
        float localX = x - bounds.x() + model.scrollX();
        float localY = y - bounds.y();
        if (node.type() == UiNodeType.TEXT_AREA && model.scrollState() != null) {
            localY += model.scrollState().y();
        }
        int line = node.type() == UiNodeType.TEXT_AREA
                ? Math.max(0, Math.min(textLineCount(value) - 1,
                        (int) (localY / Math.max(1.0f, textLineHeight(style)))))
                : 0;
        int start = lineStart(value, line);
        int end = lineEnd(value, start);
        if (start >= end || localX < 0.0f) {
            return -1;
        }
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        BitmapFont font = textFont(actual);
        float scale = font != null ? font.scale(actual.size()) : 1.0f;
        float cursor = 0.0f;
        int previous = -1;
        for (int i = start; i < end;) {
            int codePoint = value.codePointAt(i);
            BitmapFontGlyph glyph = font != null ? font.glyph(codePoint) : null;
            float next = cursor;
            if (glyph != null) {
                if (previous >= 0) {
                    next += font.kerning(previous, codePoint) * scale;
                }
                next += glyph.xAdvance() * scale;
                previous = codePoint;
            } else {
                next += font != null ? actual.size() * 0.5f : 8.0f;
                previous = -1;
            }
            if (localX < next) {
                return i;
            }
            cursor = next;
            i += Character.charCount(codePoint);
        }
        return -1;
    }

    private void completeTextTap(UiNode node, PointerEvent event, float x, float y) {
        UiTextFieldModel model = textModel(node);
        if (model == null || event == null || !isPrimaryTextTap(event) || isShiftDown()) {
            textTaps.clear();
            return;
        }
        int count = textTaps.complete(node, event.type(), event.pointerId(), event.timeNanos(), x, y);
        if (count >= 2) {
            if (count == 2) {
                selectTextUnitAtPointer(node, model, x, y);
            } else {
                model.selectAll();
            }
            updateEditingCaret(node, model);
            requestCompose();
            if (count == 3 || !model.selectsAllOnTripleClick()) {
                textTaps.clear();
            }
        }
    }

    private boolean isPrimaryTextTap(PointerEvent event) {
        return event.type() == PointerType.TOUCH || event.button() == MouseButton.LEFT;
    }

    private void selectTextUnitAtPointer(UiNode node, UiTextFieldModel model, float x, float y) {
        String value = model.value();
        int characterIndex = textCharacterAtPointer(node, x, y);
        if (characterIndex < 0 || characterIndex >= value.length()) {
            model.cursor(textIndexAtPointer(node, x, y));
        } else {
            int codePoint = value.codePointAt(characterIndex);
            int category = textSelectionCategory(codePoint);
            int start = characterIndex;
            int end = characterIndex + Character.charCount(codePoint);
            if (category != 2) {
                while (start > 0) {
                    int previous = value.codePointBefore(start);
                    if (previous == '\n' || textSelectionCategory(previous) != category) {
                        break;
                    }
                    start -= Character.charCount(previous);
                }
                while (end < value.length()) {
                    int next = value.codePointAt(end);
                    if (next == '\n' || textSelectionCategory(next) != category) {
                        break;
                    }
                    end += Character.charCount(next);
                }
            }
            model.select(start, end);
        }
    }

    private int textSelectionCategory(int codePoint) {
        int type = Character.getType(codePoint);
        if (Character.isLetterOrDigit(codePoint)
                || type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK
                || type == Character.CONNECTOR_PUNCTUATION) {
            return 0;
        }
        if (Character.isWhitespace(codePoint)) {
            return 1;
        }
        return 2;
    }

    private int lineStart(String value, int targetLine) {
        int line = 0;
        String text = value != null ? value : "";
        for (int i = 0; i < text.length(); i++) {
            if (line == targetLine) {
                return i;
            }
            if (text.charAt(i) == '\n') {
                line++;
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

    private int textIndexForX(String text, int start, int end, UiTextStyle style, float x) {
        if (text == null || start >= end || x <= 0.0f) {
            return Math.max(0, start);
        }
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        float cursor = 0.0f;
        int safeStart = Math.max(0, Math.min(start, text.length()));
        int safeEnd = Math.max(safeStart, Math.min(end, text.length()));
        BitmapFont font = textFont(actual);
        float scale = font != null ? font.scale(actual.size()) : 1.0f;
        int previous = -1;
        for (int i = safeStart; i < safeEnd;) {
            int codePoint = text.codePointAt(i);
            BitmapFontGlyph glyph = font != null ? font.glyph(codePoint) : null;
            float next = cursor;
            if (glyph != null) {
                if (previous >= 0) {
                    next += font.kerning(previous, codePoint) * scale;
                }
                next += glyph.xAdvance() * scale;
                previous = codePoint;
            } else {
                next += font != null ? actual.size() * 0.5f : 8.0f;
                previous = -1;
            }
            if (x < (cursor + next) * 0.5f) {
                return i;
            }
            cursor = next;
            i += Character.charCount(codePoint);
        }
        return safeEnd;
    }

    /**
     * Returns the rendered caret bounds for a text offset.
     *
     * @param node the text field or text area node
     * @param offset the UTF-16 text offset
     * @return the caret bounds, or {@code null} when the node is not a text input
     */
    public UiRect textCaretBounds(UiNode node, int offset) {
        UiTextFieldModel model = textModel(node);
        if (model == null) {
            return null;
        }
        String text = model.value();
        int cursor = codePointBoundary(text, offset);
        UiTextStyle style = textStyleFor(node);
        UiRect bounds = textInputBounds(node);
        float lineHeight = Math.min(bounds.height(), Math.max(12.0f, textLineHeight(style)));
        if (node.type() == UiNodeType.TEXT_AREA) {
            int line = lineIndexForOffset(text, cursor);
            int start = lineStart(text, line);
            int end = Math.max(start, Math.min(cursor, lineEnd(text, start)));
            float scrollX = model.scrollState() != null ? model.scrollState().x() : 0.0f;
            float x = bounds.x() + textWidth(text, start, end, style) - scrollX;
            float y = bounds.y() + line * textLineHeight(style)
                    - (model.scrollState() != null ? model.scrollState().y() : 0.0f);
            return node.rendererRect(RECT_TEXT_CARET, x, y, 1.5f, textLineHeight(style));
        }
        float cursorX = bounds.x() + textWidth(text, 0, cursor, style) - model.scrollX();
        float y = bounds.y() + Math.max(0.0f, (bounds.height() - lineHeight) * 0.5f);
        return node.rendererRect(RECT_TEXT_CARET, cursorX, y, 1.5f, lineHeight);
    }

    private float textWidth(String text, UiTextStyle style) {
        return textWidth(text, 0, text != null ? text.length() : 0, style);
    }

    private float textWidth(String text, int start, int end, UiTextStyle style) {
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        int safeStart = text != null ? Math.max(0, Math.min(start, text.length())) : 0;
        int safeEnd = text != null ? Math.max(safeStart, Math.min(end, text.length())) : 0;
        BitmapFont font = textFont(actual);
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

    private int codePointBoundary(String text, int offset) {
        int length = text != null ? text.length() : 0;
        int value = Math.max(0, Math.min(length, offset));
        if (value > 0 && value < length
                && Character.isLowSurrogate(text.charAt(value))
                && Character.isHighSurrogate(text.charAt(value - 1))) {
            value--;
        }
        return value;
    }

    private boolean handleTextShortcut(UiTextFieldModel model, Key key) {
        if (!isShortcutDown()) {
            return false;
        }
        if (key == Key.A) {
            model.selectAll();
            return true;
        }
        if (key == Key.C) {
            copySelection(model);
            return true;
        }
        if (key == Key.X) {
            copySelection(model);
            model.deleteSelection();
            return true;
        }
        if (key == Key.V) {
            model.insert(clipboardText());
            return true;
        }
        return false;
    }

    private void copySelection(UiTextFieldModel model) {
        String selected = model.selectedText();
        if (selected.length() > 0 && input != null && input.clipboard() != null) {
            input.clipboard().setText(selected);
        }
    }

    private String clipboardText() {
        if (input == null || input.clipboard() == null) {
            return "";
        }
        String text = input.clipboard().getText();
        return text != null ? text : "";
    }

    private boolean isShortcutDown() {
        return input != null && (input.isKeyPressed(Key.CONTROL_LEFT) || input.isKeyPressed(Key.CONTROL_RIGHT));
    }

    private boolean isShiftDown() {
        return input != null && (input.isKeyPressed(Key.SHIFT_LEFT) || input.isKeyPressed(Key.SHIFT_RIGHT));
    }

    /**
     * Reveals a node through its ancestor scroll containers using its laid-out bounds.
     * Call on the application thread after composition (for example, after {@link #update(float)}),
     * not from a content builder. Both axes and nested scroll containers are supported.
     * Fully visible nodes leave scrolling unchanged. An oversized node is moved only until
     * it covers the viewport on that axis. Offsets remain clamped to the available content.
     * Hidden, detached, foreign, or null nodes are ignored. This does not change focus.
     *
     * @param node the node to reveal
     * @return whether any scroll offset changed
     */
    public boolean ensureVisible(UiNode node) {
        ensureComposed();
        syncDisplayMetrics();
        UiNode ancestor = node;
        while (ancestor != null && ancestor != rootNode) {
            if (!ancestor.visible()) {
                return false;
            }
            ancestor = ancestor.parent();
        }
        if (node == null || ancestor != rootNode) {
            return false;
        }
        boolean changed = false;
        for (ancestor = node.parent(); ancestor != null; ancestor = ancestor.parent()) {
            if (ancestor.type() != UiNodeType.SCROLL || ancestor.scrollState() == null) {
                continue;
            }
            UiRect viewport = ancestor.bounds().inset(effectivePadding(ancestor));
            UiRect bounds = node.bounds();
            UiScrollState state = ancestor.scrollState();
            float x = state.x();
            float y = state.y();
            state.scrollTo(x + revealDelta(bounds.x(), bounds.right(), viewport.x(), viewport.right()),
                    y + revealDelta(bounds.y(), bounds.bottom(), viewport.y(), viewport.bottom()));
            if (state.x() != x || state.y() != y) {
                changed = true;
                layout();
            }
        }
        return changed;
    }

    private static float revealDelta(float start, float end, float visibleStart, float visibleEnd) {
        if (visibleEnd <= visibleStart || (start <= visibleStart && end >= visibleEnd)) {
            return 0.0f;
        }
        boolean fits = end - start <= visibleEnd - visibleStart;
        if (start < visibleStart) {
            return fits ? start - visibleStart : end - visibleEnd;
        }
        if (end > visibleEnd) {
            return fits ? end - visibleEnd : start - visibleStart;
        }
        return 0.0f;
    }

    private void updateEditingCaret(UiNode node, UiTextFieldModel model) {
        if (!model.readOnly()) {
            ensureTextCursorVisible(node);
            updatePlatformTextInput(node);
        }
    }

    private void ensureTextCursorVisible(UiNode node) {
        UiTextFieldModel model = textModel(node);
        if (model != null && node.type() == UiNodeType.TEXT_FIELD) {
            UiTextStyle style = textStyleFor(node);
            String text = model.value();
            float caret = textWidth(text, 0, model.cursor(), style);
            float width = model.cursor() == text.length() ? caret : textWidth(text, style);
            model.revealFieldCaret(caret, Math.max(caret, width), textInputBounds(node).width());
            return;
        }
        if (model == null || node.type() != UiNodeType.TEXT_AREA || model.scrollState() == null) {
            return;
        }
        UiScrollState state = model.scrollState();
        UiRect viewport = textInputBounds(node);
        UiTextStyle style = textStyleFor(node);
        float lineHeight = textLineHeight(style);
        String value = model.value();
        int cursor = model.cursor();
        int line = lineIndexForOffset(value, cursor);
        int start = lineStart(value, line);
        int end = Math.max(start, Math.min(cursor, lineEnd(value, start)));
        float cursorLeft = textWidth(value, start, end, style);
        float cursorRight = cursorLeft + 1.5f;
        float cursorTop = line * lineHeight;
        float cursorBottom = cursorTop + lineHeight;
        float x = state.x();
        float y = state.y();
        if (cursorLeft < x) {
            x = cursorLeft;
        } else if (cursorRight > x + viewport.width()) {
            x = cursorRight - viewport.width();
        }
        if (cursorTop < y) {
            y = cursorTop;
        } else if (cursorBottom > y + viewport.height()) {
            y = cursorBottom - viewport.height();
        }
        state.scrollTo(x, y);
    }

    private UiNode scrollTarget(UiNode node) {
        if (node == null) {
            return null;
        }
        if (node.type() == UiNodeType.TEXT_AREA && node.scrollState() != null) {
            return node;
        }
        return findAncestorOrSelf(node, UiNodeType.SCROLL);
    }

    private boolean isScrollable(UiNode node) {
        return node != null && (node.type() == UiNodeType.SCROLL || node.type() == UiNodeType.TEXT_AREA);
    }


    private UiNode findAncestorOrSelf(UiNode node, UiNodeType type) {
        UiNode current = node;
        while (current != null) {
            if (current.type() == type) {
                return current;
            }
            current = current.parent();
        }
        return null;
    }

    private boolean beginWindowPointer(UiNode node, float x, float y) {
        if (node == null || node.type() != UiNodeType.WINDOW || !(node.descriptor() instanceof UiWindowModel)) {
            return false;
        }
        UiWindowModel model = (UiWindowModel) node.descriptor();
        UiWindowState state = model.state();
        bringWindowToFront(state);
        activeWindowState = state;
        activeWindowNode = node;
        activeWindowArea = model.layoutArea();
        if (activeWindowArea.width() <= 0.0f || activeWindowArea.height() <= 0.0f) {
            activeWindowArea = rootNode != null ? rootNode.bounds() : UiRect.ZERO;
        }
        activeWindowStartPointerX = x;
        activeWindowStartPointerY = y;
        activeWindowStartX = state.x();
        activeWindowStartY = state.y();
        activeWindowStartWidth = state.width();
        activeWindowStartHeight = state.height();
        if (windowResizeHandle(node).contains(x, y)) {
            activeWindowPointerMode = WINDOW_POINTER_RESIZE;
        } else {
            activeWindowPointerMode = WINDOW_POINTER_DRAG;
        }
        return true;
    }

    private boolean beginScrollPointer(UiNode node, float pointerX, float pointerY, boolean allowBodyDrag) {
        if (node == null || !node.modifier().enabled() || !isScrollable(node) || node.scrollState() == null) {
            return false;
        }
        float worldX = pointerX;
        float worldY = pointerY;
        pointerX = node.hitLocalX(pointerX);
        pointerY = node.hitLocalY(pointerY);
        UiScrollState state = node.scrollState();
        UiRect verticalTrack = scrollVerticalTrack(node);
        UiRect verticalThumb = scrollVerticalThumb(node, state);
        if (state.canScrollY() && verticalTrack != null && verticalTrack.contains(pointerX, pointerY)) {
            activeScrollNode = node;
            activeScrollPointerMode = SCROLL_POINTER_VERTICAL;
            if (verticalThumb != null && verticalThumb.contains(pointerX, pointerY)) {
                activeScrollPointerOffset = pointerY - verticalThumb.y();
            } else {
                state.scrollTo(state.x(), scrollYFromPointer(node, state, pointerY));
                requestCompose();
                UiRect updatedThumb = scrollVerticalThumb(node, state);
                if (updatedThumb != null) {
                    activeScrollPointerOffset = pointerY - updatedThumb.y();
                } else {
                    activeScrollPointerOffset = SCROLLBAR_MIN_THUMB * 0.5f;
                }
            }
            return true;
        }
        UiRect horizontalTrack = scrollHorizontalTrack(node);
        UiRect horizontalThumb = scrollHorizontalThumb(node, state);
        if (state.canScrollX() && horizontalTrack != null && horizontalTrack.contains(pointerX, pointerY)) {
            activeScrollNode = node;
            activeScrollPointerMode = SCROLL_POINTER_HORIZONTAL;
            if (horizontalThumb != null && horizontalThumb.contains(pointerX, pointerY)) {
                activeScrollPointerOffset = pointerX - horizontalThumb.x();
            } else {
                state.scrollTo(scrollXFromPointer(node, state, pointerX), state.y());
                requestCompose();
                UiRect updatedThumb = scrollHorizontalThumb(node, state);
                if (updatedThumb != null) {
                    activeScrollPointerOffset = pointerX - updatedThumb.x();
                } else {
                    activeScrollPointerOffset = SCROLLBAR_MIN_THUMB * 0.5f;
                }
            }
            return true;
        }
        UiRect body = node.bounds().inset(effectivePadding(node));
        if (allowBodyDrag && body.contains(pointerX, pointerY) && (state.canScrollX() || state.canScrollY())) {
            return beginScrollBodyPointer(node, worldX, worldY);
        }
        return false;
    }

    private boolean beginScrollBodyPointer(UiNode node, float pointerX, float pointerY) {
        if (node == null || !node.modifier().enabled() || !isScrollable(node) || node.scrollState() == null) {
            return false;
        }
        UiScrollState state = node.scrollState();
        if (!state.canScrollX() && !state.canScrollY()) {
            return false;
        }
        activeScrollNode = node;
        activeScrollPointerMode = SCROLL_POINTER_BODY;
        activeScrollStartPointerX = node.hitLocalX(pointerX);
        activeScrollStartPointerY = node.hitLocalY(pointerY);
        activeScrollStartX = state.x();
        activeScrollStartY = state.y();
        return true;
    }

    private void beginPendingScrollBodyGesture(UiNode scroll, UiNode pressed, float pointerX, float pointerY) {
        if (scroll == null || pressed == null || scroll == pressed || isSlider(pressed)) {
            return;
        }
        if (!scroll.modifier().enabled() || !isScrollable(scroll) || scroll.scrollState() == null) {
            return;
        }
        UiScrollState state = scroll.scrollState();
        if (!state.canScrollX() && !state.canScrollY()) {
            return;
        }
        UiRect body = scroll.bounds().inset(effectivePadding(scroll));
        if (!body.contains(pointerX, pointerY)) {
            return;
        }
        pendingScrollBodyNode = scroll;
        pendingScrollBodyStartX = pointerX;
        pendingScrollBodyStartY = pointerY;
    }

    private boolean updatePendingScrollBodyGesture(float pointerX, float pointerY) {
        if (pendingScrollBodyNode == null) {
            return false;
        }
        float deltaX = pointerX - pendingScrollBodyStartX;
        float deltaY = pointerY - pendingScrollBodyStartY;
        float slop = SCROLL_BODY_DRAG_SLOP;
        if (deltaX * deltaX + deltaY * deltaY < slop * slop) {
            return false;
        }
        UiNode scroll = pendingScrollBodyNode;
        float startX = pendingScrollBodyStartX;
        float startY = pendingScrollBodyStartY;
        clearPendingScrollBodyGesture();
        if (!beginScrollBodyPointer(scroll, startX, startY)) {
            return false;
        }
        if (pressedNode != null) {
            pressedNode.pressed(false);
            pressedNode = null;
        }
        clearPendingTextInputTapGesture();
        setFocused(null);
        updateActiveScrollPointer(pointerX, pointerY);
        return true;
    }

    private void clearPendingScrollBodyGesture() {
        pendingScrollBodyNode = null;
        pendingScrollBodyStartX = 0.0f;
        pendingScrollBodyStartY = 0.0f;
    }

    private void beginPendingTextInputTapGesture(UiNode node, float pointerX, float pointerY) {
        if (!isTextInput(node)) {
            return;
        }
        pendingTextInputTapNode = node;
        pendingTextInputTapStartX = pointerX;
        pendingTextInputTapStartY = pointerY;
    }

    private boolean updatePendingTextInputTapGesture(float pointerX, float pointerY) {
        if (pendingTextInputTapNode == null) {
            return false;
        }
        float deltaX = pointerX - pendingTextInputTapStartX;
        float deltaY = pointerY - pendingTextInputTapStartY;
        float slop = SCROLL_BODY_DRAG_SLOP;
        if (deltaX * deltaX + deltaY * deltaY < slop * slop) {
            return false;
        }
        cancelPendingTextInputTapGesture();
        return true;
    }

    private void cancelPendingTextInputTapGesture() {
        clearPendingTextInputTapGesture();
        textTaps.clear();
        if (pressedNode != null && isTextInput(pressedNode)) {
            pressedNode.pressed(false);
            pressedNode = null;
        }
    }

    private void clearPendingTextInputTapGesture() {
        pendingTextInputTapNode = null;
        pendingTextInputTapStartX = 0.0f;
        pendingTextInputTapStartY = 0.0f;
    }

    private void activateTextInputTap(UiNode node, float x, float y) {
        UiTextFieldModel model = textModel(node);
        if (model == null) {
            return;
        }
        model.cursor(textIndexAtPointer(node, x, y));
        if (!model.readOnly()) ensureTextCursorVisible(node);
        boolean alreadyFocused = focusedNode == node;
        setFocused(node);
        if (alreadyFocused) {
            requestPlatformTextInput(node);
        }
        updatePlatformTextInput(node);
        requestCompose();
    }

    private void updateActiveScrollPointer(float pointerX, float pointerY) {
        if (activeScrollNode == null || activeScrollNode.scrollState() == null) {
            return;
        }
        pointerX = activeScrollNode.hitLocalX(pointerX);
        pointerY = activeScrollNode.hitLocalY(pointerY);
        UiScrollState state = activeScrollNode.scrollState();
        if (activeScrollPointerMode == SCROLL_POINTER_BODY) {
            float deltaX = pointerX - activeScrollStartPointerX;
            float deltaY = pointerY - activeScrollStartPointerY;
            state.scrollTo(activeScrollStartX - deltaX, activeScrollStartY - deltaY);
            requestCompose();
            return;
        }
        if (activeScrollPointerMode == SCROLL_POINTER_VERTICAL) {
            UiRect track = scrollVerticalTrack(activeScrollNode);
            UiRect thumb = scrollVerticalThumb(activeScrollNode, state);
            if (track == null || thumb == null || state.maxY() <= 0.0f) {
                state.scrollTo(state.x(), 0.0f);
                return;
            }
            float travel = Math.max(0.0f, track.height() - thumb.height());
            if (travel <= 0.0f) {
                state.scrollTo(state.x(), 0.0f);
                return;
            }
            float target = (pointerY - track.y() - activeScrollPointerOffset) / travel * state.maxY();
            state.scrollTo(state.x(), target);
            requestCompose();
            return;
        }
        if (activeScrollPointerMode == SCROLL_POINTER_HORIZONTAL) {
            UiRect track = scrollHorizontalTrack(activeScrollNode);
            UiRect thumb = scrollHorizontalThumb(activeScrollNode, state);
            if (track == null || thumb == null || state.maxX() <= 0.0f) {
                state.scrollTo(0.0f, state.y());
                return;
            }
            float travel = Math.max(0.0f, track.width() - thumb.width());
            if (travel <= 0.0f) {
                state.scrollTo(0.0f, state.y());
                return;
            }
            float target = (pointerX - track.x() - activeScrollPointerOffset) / travel * state.maxX();
            state.scrollTo(target, state.y());
            requestCompose();
        }
    }

    private UiRect scrollVerticalTrack(UiNode node) {
        if (node == null) {
            return null;
        }
        UiRect bounds = node.bounds();
        UiInsets padding = effectivePadding(node);
        float x = bounds.x() + padding.left();
        float y = bounds.y() + padding.top();
        float width = Math.max(0.0f, bounds.width() - padding.horizontal());
        float height = Math.max(0.0f, bounds.height() - padding.vertical());
        if (!isScrollable(node) || width <= 0.0f || height <= 0.0f) {
            return null;
        }
        float contentRight = x + width;
        float hitWidth = Math.min(bounds.width(), SCROLLBAR_HIT_SIZE + padding.right());
        return node.rendererRect(RECT_SCROLL_VERTICAL_TRACK, contentRight - SCROLLBAR_HIT_SIZE, y,
                hitWidth, height);
    }

    private UiRect scrollHorizontalTrack(UiNode node) {
        if (node == null) {
            return null;
        }
        UiRect bounds = node.bounds();
        UiInsets padding = effectivePadding(node);
        float x = bounds.x() + padding.left();
        float y = bounds.y() + padding.top();
        float width = Math.max(0.0f, bounds.width() - padding.horizontal());
        float height = Math.max(0.0f, bounds.height() - padding.vertical());
        if (!isScrollable(node) || width <= 0.0f || height <= 0.0f) {
            return null;
        }
        float contentBottom = y + height;
        float hitHeight = Math.min(bounds.height(), SCROLLBAR_HIT_SIZE + padding.bottom());
        return node.rendererRect(RECT_SCROLL_HORIZONTAL_TRACK, x, contentBottom - SCROLLBAR_HIT_SIZE,
                width, hitHeight);
    }

    private UiRect scrollVerticalThumb(UiNode node, UiScrollState state) {
        UiRect track = scrollVerticalTrack(node);
        if (track == null || state == null || !state.canScrollY() || state.contentHeight() <= 0.0f) {
            return null;
        }
        float thumbHeight = Math.max(SCROLLBAR_MIN_THUMB, track.height() * state.viewportHeight() / state.contentHeight());
        thumbHeight = Math.min(track.height(), thumbHeight);
        float travel = Math.max(0.0f, track.height() - thumbHeight);
        if (travel <= 0.0f) {
            return node.rendererRect(RECT_SCROLL_VERTICAL_THUMB,
                    track.x(), track.y(), track.width(), track.height());
        }
        float thumbY = track.y() + travel * state.y() / Math.max(1.0f, state.maxY());
        return node.rendererRect(RECT_SCROLL_VERTICAL_THUMB,
                track.x(), thumbY, track.width(), thumbHeight);
    }

    private UiRect scrollHorizontalThumb(UiNode node, UiScrollState state) {
        UiRect track = scrollHorizontalTrack(node);
        if (track == null || state == null || !state.canScrollX() || state.contentWidth() <= 0.0f) {
            return null;
        }
        float thumbWidth = Math.max(SCROLLBAR_MIN_THUMB, track.width() * state.viewportWidth() / state.contentWidth());
        thumbWidth = Math.min(track.width(), thumbWidth);
        float travel = Math.max(0.0f, track.width() - thumbWidth);
        if (travel <= 0.0f) {
            return node.rendererRect(RECT_SCROLL_HORIZONTAL_THUMB,
                    track.x(), track.y(), track.width(), track.height());
        }
        float thumbX = track.x() + travel * state.x() / Math.max(1.0f, state.maxX());
        return node.rendererRect(RECT_SCROLL_HORIZONTAL_THUMB,
                thumbX, track.y(), thumbWidth, track.height());
    }

    private float scrollYFromPointer(UiNode node, UiScrollState state, float pointerY) {
        UiRect track = scrollVerticalTrack(node);
        UiRect thumb = scrollVerticalThumb(node, state);
        if (track == null || thumb == null || state == null || state.maxY() <= 0.0f) {
            return 0.0f;
        }
        float halfThumb = thumb.height() * 0.5f;
        float clamped = clamp(pointerY - track.y() - halfThumb, 0.0f, track.height() - thumb.height());
        return clamped * state.maxY() / Math.max(1.0f, track.height() - thumb.height());
    }

    private float scrollXFromPointer(UiNode node, UiScrollState state, float pointerX) {
        UiRect track = scrollHorizontalTrack(node);
        UiRect thumb = scrollHorizontalThumb(node, state);
        if (track == null || thumb == null || state == null || state.maxX() <= 0.0f) {
            return 0.0f;
        }
        float halfThumb = thumb.width() * 0.5f;
        float clamped = clamp(pointerX - track.x() - halfThumb, 0.0f, track.width() - thumb.width());
        return clamped * state.maxX() / Math.max(1.0f, track.width() - thumb.width());
    }

    private UiWindowState windowState(UiNode node) {
        if (node == null || !(node.descriptor() instanceof UiWindowModel)) {
            return null;
        }
        return ((UiWindowModel) node.descriptor()).state();
    }

    void ensureWindowZOrder(UiWindowState state) {
        if (state == null) {
            return;
        }
        if (state.zOrder() <= 0) {
            state.zOrder(nextWindowZOrder++);
            childOrderRevision++;
        } else if (state.zOrder() >= nextWindowZOrder) {
            nextWindowZOrder = state.zOrder() + 1;
        }
    }

    void bringWindowToFront(UiWindowState state) {
        if (state == null) {
            return;
        }
        ensureWindowZOrder(state);
        if (state.zOrder() < nextWindowZOrder - 1) {
            state.zOrder(nextWindowZOrder++);
            childOrderRevision++;
        }
    }

    private void updateActiveWindowPointer(float x, float y) {
        if (activeWindowState == null) {
            return;
        }
        float deltaX = x - activeWindowStartPointerX;
        float deltaY = y - activeWindowStartPointerY;
        if (activeWindowPointerMode == WINDOW_POINTER_DRAG) {
            float maxX = Math.max(activeWindowArea.x(), activeWindowArea.right() - activeWindowStartWidth);
            float maxY = Math.max(activeWindowArea.y(), activeWindowArea.bottom() - activeWindowStartHeight);
            float nextX = clamp(activeWindowStartX + deltaX, activeWindowArea.x(), maxX);
            float nextY = clamp(activeWindowStartY + deltaY, activeWindowArea.y(), maxY);
            activeWindowState.position(nextX, nextY);
            moveActiveWindowNode(nextX, nextY);
        } else if (activeWindowPointerMode == WINDOW_POINTER_RESIZE) {
            float maxWidth = Math.max(activeWindowState.minWidth(), activeWindowArea.right() - activeWindowStartX);
            float maxHeight = Math.max(activeWindowState.minHeight(), activeWindowArea.bottom() - activeWindowStartY);
            activeWindowState.position(activeWindowStartX, activeWindowStartY)
                    .size(clamp(activeWindowStartWidth + deltaX, activeWindowState.minWidth(), maxWidth),
                            clamp(activeWindowStartHeight + deltaY, activeWindowState.minHeight(), maxHeight));
            resizeActiveWindowNode();
        }
    }

    private void moveActiveWindowNode(float nextX, float nextY) {
        if (activeWindowNode == null) {
            return;
        }
        UiRect bounds = activeWindowNode.bounds();
        float deltaX = nextX - bounds.x();
        float deltaY = nextY - bounds.y();
        if (deltaX == 0.0f && deltaY == 0.0f) {
            return;
        }
        translateNode(activeWindowNode, deltaX, deltaY);
    }

    private void resizeActiveWindowNode() {
        if (activeWindowNode == null || activeWindowState == null) {
            return;
        }
        activeWindowNode.bounds(activeWindowState.x(), activeWindowState.y(),
                activeWindowState.width(), activeWindowState.height());
        layoutChildren(activeWindowNode, activeWindowNode.bounds());
    }

    private void translateNode(UiNode node, float deltaX, float deltaY) {
        UiRect bounds = node.bounds();
        node.bounds(bounds.x() + deltaX, bounds.y() + deltaY, bounds.width(), bounds.height());
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            translateNode(children.get(i), deltaX, deltaY);
        }
    }

    private float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(value, maximum));
    }

    UiRect windowTitleBar(UiNode node) {
        if (node == null) {
            return UiRect.ZERO;
        }
        UiRect bounds = node.bounds();
        return node.rendererRect(RECT_WINDOW_TITLE, bounds.x(), bounds.y(), bounds.width(),
                Math.min(WINDOW_TITLE_HEIGHT, bounds.height()));
    }

    UiRect windowResizeHandle(UiNode node) {
        if (node == null) {
            return UiRect.ZERO;
        }
        UiRect bounds = node.bounds();
        float size = Math.min(WINDOW_RESIZE_HANDLE, Math.min(bounds.width(), bounds.height()));
        return node.rendererRect(RECT_WINDOW_RESIZE,
                bounds.right() - size, bounds.bottom() - size, size, size);
    }

    private void updateSliderFromPointer(UiNode node, float x) {
        if (node == null || node.type() != UiNodeType.SLIDER || !(node.descriptor() instanceof UiSliderModel)) {
            return;
        }
        UiSliderModel model = (UiSliderModel) node.descriptor();
        float value = sliderValueFromPointer(node, x, model.range());
        if (model.state() != null) {
            model.state().set(value);
        }
        node.floatValue(value);
    }

    float sliderDisplayValue(UiNode node) {
        return feedbackOnly && pressedNode == node ? feedbackSliderValue : node.floatValue();
    }

    private float sliderValueFromPointer(UiNode node, float x, UiRange range) {
        float trackX = node.bounds().x() + 8.0f;
        float trackWidth = Math.max(1.0f, node.bounds().width() - 16.0f);
        float progress = clamp((node.hitLocalX(x) - trackX) / trackWidth, 0.0f, 1.0f);
        float value = range.minimum() + (range.maximum() - range.minimum()) * progress;
        return range.clamp(value);
    }
}
