# libFDX UI Kit

UI Kit is a plain-Java game UI toolkit with declarative content and a retained
runtime. Application code describes the current UI while `UiRoot` preserves
nodes, focus, hover/press state, text editing, scrolling, windows, and
animations.

Exact declarations belong to source/Javadocs. Cross-module lifecycle and
performance rules are in [Common API](COMMON_API.md).

For a desktop design preview with automatic rebuild and refresh, use the
[UI Preview runner](../libfdx/tools/ui-preview/README.md). Shared UI remains in
its existing module and an ordinary Java main calls it directly.

## Ownership And Lifecycle

Application code creates and owns each UI root. UI is not a service on `Fdx`.
Referenced textures, fonts, and themes remain application-owned unless an
explicit resource owner accepts them.

```java
public final class Menu extends ApplicationAdapter {
    private Fdx fdx;
    private UiRoot root;
    private final UiBooleanState showStats = Ui.state(false);

    @Override
    public void create(Fdx fdx) {
        this.fdx = fdx;
        root = new UiToolkit(fdx.files())
            .root(fdx.displays().main(), fdx.graphics().main());
        root.setContent(ui -> ui.column(
            Ui.modifier().fill().padding(16).gap(8),
            column -> {
                column.text("Inventory");
                column.checkbox("Show stats", showStats);
                if (showStats.get()) {
                    column.text("Damage: " + playerDamage());
                }
            }));
    }

    @Override
    public void resize(int width, int height) {
        root.resize(width, height);
    }

    @Override
    public void render() {
        root.update(fdx.app().deltaTime());
        root.render();
    }

    @Override
    public void dispose() {
        root.dispose();
    }
}
```

Installing a renderer with `root.renderer(renderer)` transfers ownership to the
root. Give each root its own renderer. The root disposes it on replacement,
removal or shutdown. Borrowed game assets remain the application's responsibility.

## Composition And State

`setContent` installs a content lambda. The runtime executes it again when
observed UI state changes and reconciles the result with retained nodes.

- Static trees use call order for identity; dynamic collections use stable
  keys.
- Internal widget state survives while identity remains stable.
- Removing a node releases retained state after any exit transition.
- Automatically retained scroll/list state follows its node's lifetime. Named
  state from a scope follows that scope's owner; root-scope state survives until
  root disposal. Application-supplied state remains application-owned.
- External game-state changes call `requestCompose()` when no observed UI state
  triggered recomposition.

Reference values use `UiState<T>`. Primitive values use dedicated
`UiBooleanState`, `UiIntState`, `UiFloatState`, `UiLongState`, and
`UiDoubleState`; do not use boxed primitive state such as `UiState<Boolean>`.
Reusable state is created outside content lambdas unless a stable retaining
mechanism owns it.

UI Kit uses ordinary Java: no annotations, reflection, generated bindings, or
compiler plugin is required.

## Layout, Style, And Drawing

Columns, rows, stacks, grids, scroll views, panels, windows, and spacers form a
small constraint-based layout vocabulary. Modifiers express size constraints,
padding/gaps, weight, alignment, aspect ratio, offset, clipping, drawing,
input, and semantics.

Rows and columns shrink fixed and weighted children down to their effective
minimums when their requested sizes do not fit. If even the combined minimums
cannot fit, the remaining space is distributed proportionally without
producing negative sizes or escaping the parent. Scroll containers are the
explicit exception: they retain overflow so it remains reachable. Dynamic
lists preserve keyed item identity. Windows retain position, size, and
z-order. Safe-area insets and parent constraints keep content inside the active
display.

`virtualList` composes the visible vertical window and an overscan row. Its row
count sets a preferred viewport height; unmeasured row heights use estimates
from measured content. Wheel input, dragging and scrollbars update the observed
`UiListState`; `scrollToItem(index, offset)` requests a pixel offset into a row
and invalidates composition automatically. Layout clamps requests at either end.
Rows leaving the composed window release their internal widget state; retain
editable values explicitly in application state when they must survive that.

`UiRoot` automatically uses `Display.contentScale()` for its render scale, including
Windows display scaling when framebuffer and window sizes are equal. Framebuffer
density is used to convert pointer coordinates, not multiplied into content scale
again. `uiScale(...)` applies an additional application-selected scale.
`autoUiScale(false)` disables automatic content scaling: rendering uses only the
explicit `uiScale(...)`, while pointer conversion still accounts for framebuffer
density. Invalid content scales fall back to framebuffer density. The root observes live logical-size, framebuffer-size, and
render-scale changes, including moving a desktop window between monitors, and
relayouts even when the platform does not emit a logical window resize.

After `root.update(...)`, call `root.ensureVisible(node)` to reveal a laid-out
node through ancestor scroll containers. It uses actual bounds, including padding,
and scrolls only as far as needed on either axis. Fully visible nodes leave offsets
unchanged; oversized nodes reveal the viewport-sized portion nearest the current
view. It does not change focus. Do not call it inside a content builder.

Themes provide reusable colors, spacing, fonts, drawables, widget states, and
motion values. `UiDrawable` supports colors, textures/regions, and nine-patch
drawing. Nine-patch splits and content padding affect both measurement and
drawing rather than creating another layout system.

Named theme styles are appropriate for reusable visual roles. A one-off
element can receive a complete `UiStyle` directly:

```java
UiStyle warning = UiStyle.button()
    .background(UiDrawable.color(UiColor.rgba8888(0xb6378cff)))
    .foreground(UiDrawable.color(UiColor.rgba8888(0xffe66dff)));

ui.button("Delete", Ui.modifier().style(warning), this::delete);
```

The inline style takes precedence over the widget's named/default theme style.
Applying a named style later replaces it. Built-in control rendering uses each
style's background, foreground, text, padding, state variants, and minimum
size, so a theme does not need renderer-specific color constants.

### Shapes, Textures, And Content Slots

`UiStyle.shape(...)` accepts `UiShape.rectangle()`, `UiShape.rounded(radius)`,
or `UiShape.circle()`. Rounded radii clamp to half the shorter side. A circle
fits inside the shorter side and stays centered in rectangular bounds. The
base style's shape applies to its surface and hit testing in every interaction
state. Add `UiModifier.clip()` to clip descendants and their input to the shape.

Colors, texture regions, and nine-patches can supply styled surfaces. Control
background and foreground drawables also customize their internal parts,
including checkbox indicators and slider/progress tracks and fills.
`UiStyle.thumb(...)` customizes slider and switch thumbs. Texture regions and
their textures remain borrowed from the application. Derive interaction styles
from the same base style when they should retain its drawables and text settings.

The content overload of `button` composes a horizontal row with the button's
padding and modifier gap. Unstyled text inherits the button's text style.
The button owns normal click, keyboard, focus, and enabled behavior. Interactive
children consume their own input. Use a semantic label for an icon-only button.

```java
UiStyle rounded = UiStyle.button()
    .shape(UiShape.rounded(12))
    .background(UiDrawable.texture(buttonTexture));

ui.button(Ui.modifier().style(rounded).gap(8).clip(), this::save, content -> {
    content.image(saveIcon, Ui.modifier().size(20, 20));
    content.text("Save");
});

ui.button("+", Ui.modifier().size(48, 48)
    .style(rounded.shape(UiShape.circle()).padding(0))
    .semanticLabel("Add item"), this::addItem);
```

Surfaces and their descendants render in composition order, including controls
and text inside textured surfaces. The Buttons section of `UiKitTest` includes
rounded, circle, and textured buttons with composed image/text content.

Use a nine-patch for a resizable game skin. Splits are source texels, measured
from the left, top, right, and bottom of the region. Corners retain their rendered
size; edges stretch along one axis and the center stretches along both. For a
high-resolution image, `borderScale` converts those source texels into logical
UI border units (the default is 1):

```java
UiNinePatch skin = UiNinePatch.region(buttonRegion,
    Ui.insets(280, 250, 280, 250), Ui.insets(0)).borderScale(1f / 16f);
UiStyle playStyle = UiStyle.button().background(UiDrawable.ninePatch(skin));
```

Resizing keeps the source cuts unchanged. A destination smaller than the combined
borders shrinks the borders proportionally to fit. Padding and explicit minimum
size remain in UI units. The texture stays application-owned. Nine-patch preserves
border geometry, while raster sharpness still depends on source resolution and
display scale. The Buttons section includes width and height sliders for Play.

Buttons can opt into retained press feedback through their base style.

```java
UiStyle gameButton = rounded.pressAnimation(UiPressAnimation.create()
    .scale(0.90f).brightness(0.72f).durationMillis(80, 220));
```

`UiPressAnimation` compresses and darkens the surface and all composed content,
then springs back on release. It handles pointer input and Enter/Space activation.
Very short clicks complete a visible press pulse. Layout and input geometry stay
stable, including nested controls and clicks near the edge. Animation ticks
update retained render transforms and brightness without recomposition or layout,
and respect `UiRoot.animationScale(...)`. A null press animation disables the
effect. The Image + text and Play examples in `UiKitTest` demonstrate it.

### Custom Surfaces

`UiScope.custom(...)` supports retained, provider-neutral custom surfaces.
`UiCustomContext` can install measurement, drawing, and input callbacks without
introducing a dependency on a platform UI system:

```java
private final UiPath connection = new UiPath();

ui.custom("node-canvas",
    Ui.modifier().fill().focusable(true).clip(),
    custom -> {
        custom.draw((draw, bounds) -> {
            connection.clear()
                .moveTo(bounds.x() + 40, bounds.y() + 80)
                .cubicTo(
                    bounds.x() + 140, bounds.y() + 80,
                    bounds.right() - 140, bounds.bottom() - 80,
                    bounds.right() - 40, bounds.bottom() - 80);
            draw.path(connection, 3, UiColor.rgba8888(0x7dd3fcff));
        });
        custom.input(canvasInput);
    });
```

`UiDrawContext` draws rectangles, images, text, lines, and retained `UiPath`
line/quadratic/cubic segments in UI-root coordinates. `UiModifier.clip()`
clips drawing, descendants, and hit testing to the node bounds. Build and retain
paths outside the draw callback when practical; a pre-sized or warmed path can
be cleared and rebuilt without steady-state allocation. Call
`UiDrawContext.beginLayer()` before drawing an overlay on a custom surface
so its background covers earlier text and images.

Interactive surfaces implement `UiSurfaceInput`. A pointer callback returns
`CAPTURE` to keep receiving that pointer outside the node, `RELEASE` to end
capture, `HANDLED`, or `IGNORED`. Pointer-up ends capture automatically, and
node removal/root disposal delivers `CANCEL`. A focusable surface receives
key-down, text-input, and focus-change callbacks. `UiPointerEvent` is reused by
the root and is valid only during its callback; handlers must copy any values
they need later rather than retaining the event object.

A focusable surface can compose a regular widget with `UiCustomContext.focusedOverlay(placement, content)`.
The placement callback receives the surface content bounds on each layout. The content callback builds
and returns a focusable child, such as `ui.textField(modifier, query)`. While the surface owns focus,
that field handles pointer selection, text input and clipboard shortcuts. The surface can consume
navigation keys such as **Up**, **Down** and **Esc**. Removing the overlay returns focus to the surface.

Use `UiCustomContext.content` to compose several regular children above a drawing surface.
Children share the surface's coordinate system and use stack layout. A child built inside
that content can receive initial focus through `context.initialFocus(node)`.

A context menu can use `Ui.popup(id).at(x, y).blockingInput(true).onDismiss(close)`.
The anchor is relative to the host. Layout keeps the popup content inside the host when
there is room. An outside press invokes the owner's callback on the UI thread. The callback
removes the popup from the next composition. A blocking popup consumes that press.

The optional shader-graph editor is one consumer of custom surfaces. UI Kit
provides node-canvas editing convenience only; graph documents, compilation,
runtime loading, and direct Java authoring remain headless. See
[Shaders](SHADERS.md#shader-graph-boundary) for that ownership boundary.

## Widgets

Build composite widgets from UI Kit controls. For example, a shader node card
should use a styled `UiScope.panel` for the card, `UiScope.text` for its title
and socket labels, and `UiScope.textField` for editable text. The field owns
caret movement, selection, and clipboard shortcuts. The graph editor owns wire
geometry, socket connections, and node placement. If a canvas needs a new way
to host or style a standard control, implement that capability in UI Kit so
other canvases can use the same control.

Containers and text can be combined with buttons, checkboxes, toggle switches,
radio-button groups, sliders, determinate progress bars, indeterminate loading
bars and spinners, dividers, tabs, text fields, multiline text areas, images,
disclosure/collapse panels, trees, virtual lists, popups, tooltips, modals, and movable/resizable
windows.

### Joysticks And Virtual Buttons

Keep one `UiJoystickState` per stick and one `UiHoldState` per independent hold
action outside the content lambda. Each stick captures its first pointer even
when it moves outside the bounds. Other fingers can operate another stick,
hold a button or tap multiple actions at the same time.

```java
var move = new UiJoystickState(UiJoystickConfig.defaults()
        .mode(UiJoystickConfig.Mode.DYNAMIC).gate(UiJoystickConfig.Gate.CIRCLE)
        .travelRadius(36).deadZone(.12f).responseExponent(1.3f)
        .sensitivity(1.1f).returnMillis(160));
var run = new UiHoldState();
// The game owns the texture regions and their underlying textures.
var art = UiJoystickStyle.create(UiDrawable.texture(base), UiDrawable.texture(handle))
        .pressed(UiDrawable.texture(activeBase), UiDrawable.texture(activeHandle))
        .disabled(UiDrawable.texture(dimBase), UiDrawable.texture(dimHandle))
        .baseSize(116, 116).handleSize(44, 44)
        .shapes(UiShape.rectangle(), UiShape.rectangle());
var action = UiStyle.virtualButton(null, UiDrawable.texture(idle),
        UiDrawable.texture(pressed), UiDrawable.texture(disabled))
        .shape(UiShape.rounded(12)).pressAnimation(UiPressAnimation.create());

root.setContent(ui -> ui.stack(Ui.modifier().fill(), hud -> {
    hud.joystick(Ui.modifier().offset(16, 36).size(180, 152)
            .semanticLabel("Move"), move, art);
    hud.virtualButton("", Ui.modifier().offset(232, 52).size(64, 56)
            .semanticLabel("Jump").style(action), this::jump);
    hud.holdButton("Run", Ui.modifier().offset(232, 124).size(64, 56)
            .style("virtual-button"), run);
}));
```

Read `move.x()` (right), `move.y()` (up) and `run.down()` on the UI thread.
Use `run.consumePressed()` for the press edge even if the finger lifted between
frames. A virtual tap fires on release over the original target. Both types
of button also accept custom content, including images and text. Supply a
semantic label for icon-only controls. Call `root.releaseHolds()` on pause.
Disabling or removing a widget cancels its capture. Use
`root.handlesPointerAt(x, y)` to keep game camera drags off controls.

The modifier sets the activation area in UI units. Apply
`modifier.mirrorX(stackWidth)` after setting the width and offset to swap
sides without flipping images, text or input axes. Recompute placement as
the stack resizes. Leave room around a floating stick for the artwork to
extend beyond the touch area. Use `hitShape` to override its initial hit test.

| Mode | Origin |
| --- | --- |
| `FIXED` | The center of the widget. Pressing away from center gives immediate movement. |
| `FLOATING` | The initial touch, held in place until release. |
| `DYNAMIC` | The initial touch, then follows any drag beyond the travel radius. |

`CIRCLE` keeps vector length at most one. `SQUARE` allows both axes to reach
full scale together. `FOUR_WAY` and `EIGHT_WAY` snap the direction while
preserving analog strength. After removing the dead zone, UI Kit raises
strength to the configured exponent, applies sensitivity and caps the result
at one. The handle follows physical travel. Both axes drop to zero immediately
on release, even while `root.update(deltaSeconds)` animates the artwork home.

For a basic stick use `new UiJoystickState()` and `ui.joystick(modifier, state)`.
The theme supplies its base, direction marks and handle through background,
foreground and thumb. A custom `UiJoystickStyle` overrides those defaults.
Use `markers(drawable)` to add marks, `UiDrawable.none()` for transparency,
or use color and nine-patch drawables in place of textures.

### Trees

Create a `UiTreeState` once from nested `UiTreeItem` values. Keys must be unique
across the tree. Pass the state to `UiScope.tree` to display a scrollable hierarchy.

```java
private final UiTreeState files = new UiTreeState(
    new UiTreeItem("project", "Project",
        new UiTreeItem("assets", "Assets",
            new UiTreeItem("logo", "logo.png")),
        new UiTreeItem("settings", "Settings")));

private void buildFiles(UiScope ui) {
    ui.tree(Ui.modifier().fillWidth().height(220), files);
    String key = files.selectedKey();
    ui.text(key == null ? "Select a file" : "Selected " + key);
    ui.button("Select logo", () -> files.select("logo"));
}
```

Click a chevron to expand or collapse a branch and a label to select an item.
Programmatic selection expands its ancestors and scrolls the row into view.
Collapsing a branch preserves its selected item. The overload accepting a
callback lets the caller decide when to accept a label selection. Themes can
override `tree-row`, `tree-selected`, `tree-ancestor`, and `tree-disclosure`.
The Tree section of `UiKitTest` shows the widget in use.

The item-content overload accepts `UiItemContent<UiTreeItem>` to compose the
horizontal content after the disclosure control in each 26-unit row. The tree
retains indentation, guides, keyed identity, expansion, selection, and scrolling.
Clicking ordinary row content selects the item. Nested controls act independently.
Retain checkbox values outside the content callback so collapsing a branch
preserves them. Content callbacks run during composition on the UI thread and
their scopes are valid only during the call.

```java
ui.tree(Ui.modifier().fillWidth().height(220), files, null, (row, item) -> {
    row.checkbox(Ui.modifier().size(20, 20), checkedStates.get(item.key()));
    row.text(item.label(), Ui.modifier().fillWidth().weight(1));
    row.button("...", Ui.modifier().size(22, 22).padding(0)
        .semanticLabel("Actions for " + item.label()), () -> openActions(item.key()));
});
```

Switches and collapse bars use `UiBooleanState`. Radio buttons share a
`UiIntState` and select their declared value. A radio group contributes one
Tab stop; arrow keys move and select within the group. Collapse headers are
full-row controls operated by click, Enter, or Space, and their bodies are
composed only while expanded. Loading indicators use `UiRoot` elapsed time and
therefore respect deterministic update and animation timing.

## Text And Input

For ordered UI/gameplay consumption, register an `InputRouter` with the input
service, attach the root using `root.input(input, router)`, then add gameplay
processors to the router. The root removes only its handler on detach/dispose.
See [input actions and routing](../libfdx/framework/input/README.md) for release
delivery, context gating, and ownership.

Text measurement/rendering uses bitmap-font data. FreeType sources are
rasterized into cached atlases during loading, not per frame. Generate or load
fonts at a suitable effective UI scale to avoid blurry upscaling.

UI Kit bundles one licensed TrueType font and uses it when a text style does not
select another font. Applications can reuse that same resource at another size
without copying it into their own assets:

```java
UiFont compact = UiFonts.defaultFont(13);
```

The shared resource lives in the published UI-kit artifact under the reserved
`libfdx-assets/` namespace. Desktop classpath loading and libFDX web/native
packaging expose that namespace through the normal internal file system. Standard
web startup preloads the shared resources listed by the generated package, including
this font. Custom or deliberately deferred font files must be ready before UI text
is measured; alternatively load a managed `BitmapFont` and pass it to `UiFont.bitmap`.
The font license is shipped beside the font. Plain `UiTextStyle.text()` and styles
whose font is reset to null use this bundled source too.

Font fallback is disabled by default. A missing/invalid font, unavailable runtime
rasterizer, disposed bitmap font, or unsupported family lookup throws
`FdxException` during measurement/rendering, identifying the requested source
and retaining its cause. On backends without runtime FreeType support, supply a
supported bitmap font. To deliberately allow substitution:

```java
root.allowFontFallback(true); // default: false
```

With this flag enabled, UI Kit logs each failed source/scale once, tries the
requested `UiFont.fallback(...)` chain, then permits the built-in diagnostic
bitmap text if that chain is unavailable. Configuring a fallback font alone does
not enable the flag. Disabling it again rejects cached failures and invalidates
text layouts. Fonts supplied through `UiFont.bitmap(...)` remain application-owned.

Text measurement, wrapping, truncation, hit testing, selection, caret movement,
insertion, backspace, and delete operate on Unicode code points. Supplementary
characters such as emoji are never split into isolated UTF-16 surrogates.
FreeType atlases remain finite: the selected font must contain the glyph and
the application must include it in the configured character set. The
convenience method below retains the normal localized Latin set:

```java
String emoji = new String(Character.toChars(0x1f600));
UiFont font = UiFont.freeType("fonts/ui.ttf", 18)
    .addCharacters(emoji);
```

The current atlas path renders a font's outline/monochrome glyph. It does not
promise color-font emoji layers.

Use `selectableText` for read-only information that users may want to copy, such
as inspector values, file paths and status messages. It uses label styling and
shares text-field selection and clipboard behavior. Use `text` for captions
inside controls that own the pointer gesture, such as buttons and graph nodes.

Text fields retain cursor, selection, filtering, masking, validation, and
scroll state. Focused editors use the platform text-input session exposed by
`Input`; native/DOM editor presentation remains backend-owned.
Single-line fields can provide a submit action through the
`textField(modifier, state, inputFilter, submitAction)` overload; Enter invokes
that action while multiline text areas continue to insert a newline.
`UiTextAreaOptions.readOnly(true)` keeps output text scrollable and selectable
for copying without opening a platform editor or allowing mutations. Ctrl+C,
Ctrl+X, and Ctrl+V use `Input.clipboard()`.
Selecting or copying read-only text keeps the current scroll position. Dragging
past the text viewport scrolls in the direction of the drag. Keyboard navigation
can also bring the active end of a selection into view.

Text selection belongs to the focused editor within each `UiRoot`. Moving focus
to another text field, text area, button or empty space clears the previous
editor's selection while preserving its value and cursor position. Recomposition
of the same focused editor keeps its selection. This also applies to read-only
text areas used as selectable report labels, preventing stale highlights from
remaining across several labels.

Clipboard behavior is backend-owned:

- JVM desktop uses the operating-system clipboard, with GLFW available for a
  headless desktop process. It retains the most recent local value if another
  process temporarily prevents system access.
- Desktop C uses the GLFW system clipboard with explicit UTF-8 conversion,
  bounded access retries, and the same last-value fallback during contention.
- Android uses `ClipboardManager` and preserves the last local value when
  lifecycle or privacy restrictions temporarily deny clipboard access.
- Desktop browsers edit the focused canvas field directly. An invisible native
  text control handles typed text, IME composition and paste. Mobile browsers
  open a bottom editor with the on-screen keyboard and accept/cancel buttons.
  Web mirrors programmatic clipboard writes to `navigator.clipboard` and caches
  the last value for synchronous reads. Reading the system clipboard is
  asynchronous and subject to browser permissions.
- iOS C and PSP currently use `MemoryClipboard`; PSP has no general platform
  text clipboard. Applications on a backend without a system bridge still get
  deterministic in-process copy/paste.

Multiline text, caret, hit testing, and selection highlights all use the same
resolved font line height so their geometry remains aligned after scrolling. A
primary-button double-click or touch double-tap selects the text unit under the
pointer. Letters, digits, combining marks and underscores form words. A double-click
on punctuation selects that character, and a double-click on whitespace selects
the whitespace run. A third consecutive click or tap in the same spot selects
the full value of a `selectableText` label. Text areas can enable the same
third-click gesture with `UiTextAreaOptions.selectAllOnTripleClick(true)`.

`UiRoot` owns hit testing and event routing for pointer/touch, wheel scrolling,
keyboard/text focus, navigation, gestures, and drag/drop. Pointer capture keeps
a drag active until release. Disabled, hidden, modal, and read-only state affect
focus and hit testing consistently.

Disabling or hiding a focused control or one of its ancestors clears focus and
selection and cancels its active capture. The top visible modal takes keyboard
focus, contains Tab/radio navigation, and consumes keys/text outside its controls.
Closing it restores the previously focused control when that control remains
attached, visible and enabled.

One root normally owns an ordered stack of base content, overlays, popups,
modals, toasts, and debug content. Draw and hit-test order agree. Prefer layers
inside one root unless content truly belongs to another display, graphics
context, or lifecycle.

## Animation And Performance

Animation state belongs to retained nodes. Recomposition changes targets;
`UiRoot.update(deltaTime)` advances deterministic time before layout and
rendering. Stable keys retain animations, and exit transitions may keep removed
content alive until completion.

`UiModifier.transition(state, transition)` animates retained alpha and scale on
entry and state changes. Scale applies around the node's center to its subtree;
rendering, clipping and hit testing use the transformed geometry, while layout
bounds stay unchanged. Transition ticks advance without recomposition or
relayout. Other observed state changes currently recompose and lay out the root.
UI scale and animation scale support deterministic tests and accessibility behavior.

A scene that already has an active color pass can call `UiG2DRenderer.renderInto(root, pass)`
after `root.update(delta)`. The caller owns the pass and restores its drawing state,
including the viewport and scissor, before drawing additional scene content.

UI rendering uses common graphics/g2d and does not import provider or backend
classes. Batches, vertex data, glyph layout, hit-test storage, and event objects
are reused in steady state. Idle update/layout paths reuse cached geometry;
changing geometry, composing new content and user-created modifiers may allocate.
Measure dynamic screens before relying on an allocation budget.

## Validation

Test a focused widget or layout first and inspect a rendered frame. Shared
renderer, font, clipping, or input changes require validation on each affected
provider or platform under the same layout, assets, input, timing, and frame
conditions.

Use stable `validationId` values when authoring reusable flows with the
[scenario validator](../libfdx/extensions/scenario_validator/README.md#ui-selection).

The repository `UiKitTest` exposes every built-in widget in its section list. Its
automation covers constrained bounds, control activation, loading-indicator
sizes, collapse composition, theme changes, Unicode editing, and an emoji
clipboard round trip, disabled focus, modal keyboard containment, virtual-list
scrolling and transition captures. The same screen includes Graphite, Porcelain, Cobalt,
Aubergine, and High Contrast theme previews plus inline-style examples.
