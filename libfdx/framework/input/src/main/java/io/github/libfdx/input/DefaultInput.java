package io.github.libfdx.input;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.input.clipboard.Clipboard;
import io.github.libfdx.input.clipboard.MemoryClipboard;
import io.github.libfdx.input.cursor.Cursor;
import io.github.libfdx.input.cursor.DefaultCursor;
import io.github.libfdx.input.event.InputEvent;
import io.github.libfdx.input.event.KeyEvent;
import io.github.libfdx.input.event.PointerEvent;
import io.github.libfdx.input.event.TextInputEvent;
import io.github.libfdx.input.event.TouchEvent;
import io.github.libfdx.input.event.TouchPoint;
import io.github.libfdx.input.gamepad.DefaultGamepads;
import io.github.libfdx.input.gamepad.Gamepads;
import io.github.libfdx.input.text.TextInputController;
import io.github.libfdx.input.text.TextInputRequest;
import java.util.function.BiPredicate;

/**
 * Tracks input state and broadcasts events synchronously on the calling thread.
 * Register and dispatch on the same thread. All processors see the event in registration
 * order even when one handles it. A thrown exception stops delivery and propagates.
 * Changes to registration take effect after the outermost broadcast exits, including
 * when a callback throws. Nested broadcasts use the original processor list.
 *
 * @author xpenatan
 */
public final class DefaultInput implements Input {
    private final ProviderId providerId;
    private final InputCapabilities capabilities;
    private final Cursor cursor;
    private final Gamepads gamepads;
    private final TextInputController textInputController;
    private final Clipboard clipboard;
    private Array<InputProcessor> processors = new Array<>();
    private Array<InputProcessor> nextProcessors = new Array<>();
    private int dispatchDepth;
    private boolean registrationsChanged;
    private final boolean[] keys = new boolean[Key.values().length];
    private final boolean[] buttons = new boolean[MouseButton.values().length];
    private int pointerX;
    private int pointerY;
    private int pointerScreenX;
    private int pointerScreenY;
    private int activeTouches;

    /**
     * Creates a default input.
     */
    public DefaultInput() {
        this(ProviderId.of("default_input"), DefaultInputCapabilities.desktop(), new DefaultCursor(),
                new DefaultGamepads());
    }

    /**
     * Creates a default input.
     *
     * @param providerId the provider ID
     * @param capabilities the capabilities
     * @param cursor the cursor
     * @param gamepads the gamepads
     */
    public DefaultInput(ProviderId providerId, InputCapabilities capabilities, Cursor cursor, Gamepads gamepads) {
        this(providerId, capabilities, cursor, gamepads, null);
    }

    /**
     * Creates a default input.
     *
     * @param providerId the provider ID
     * @param capabilities the capabilities
     * @param cursor the cursor
     * @param gamepads the gamepads
     * @param textInputController the text input controller
     */
    public DefaultInput(ProviderId providerId, InputCapabilities capabilities, Cursor cursor, Gamepads gamepads,
            TextInputController textInputController) {
        this(providerId, capabilities, cursor, gamepads, textInputController, new MemoryClipboard());
    }

    /**
     * Creates a default input.
     *
     * @param providerId the provider ID
     * @param capabilities the capabilities
     * @param cursor the cursor
     * @param gamepads the gamepads
     * @param textInputController the text input controller
     * @param clipboard the text clipboard
     */
    public DefaultInput(ProviderId providerId, InputCapabilities capabilities, Cursor cursor, Gamepads gamepads,
            TextInputController textInputController, Clipboard clipboard) {
        this.providerId = providerId != null ? providerId : ProviderId.of("default_input");
        this.capabilities = capabilities != null ? capabilities : DefaultInputCapabilities.none();
        this.cursor = cursor;
        this.gamepads = gamepads;
        this.textInputController = textInputController != null ? textInputController : TextInputController.NONE;
        this.clipboard = clipboard != null ? clipboard : new MemoryClipboard();
    }

    @Override
    public InputCapabilities capabilities() {
        return capabilities;
    }

    @Override
    public void addProcessor(InputProcessor processor) {
        if (processor == null) return;
        Array<InputProcessor> target = editableProcessors();
        if (!target.contains(processor)) target.add(processor);
    }

    @Override
    public void removeProcessor(InputProcessor processor) {
        if (processor != null) editableProcessors().removeValue(processor);
    }

    private Array<InputProcessor> editableProcessors() {
        if (dispatchDepth == 0) return processors;
        // Copy only on the first edit. Reuse the two lists across broadcasts.
        if (!registrationsChanged) {
            nextProcessors.addAll(processors);
            registrationsChanged = true;
        }
        return nextProcessors;
    }

    private <E extends InputEvent> boolean broadcast(E event, BiPredicate<InputProcessor, E> deliver) {
        dispatchDepth++;
        try {
            boolean handled = false;
            for (int i = 0; i < processors.size(); i++) {
                handled |= deliver.test(processors.get(i), event);
            }
            return handled;
        } finally {
            dispatchDepth--;
            if (dispatchDepth == 0 && registrationsChanged) {
                Array<InputProcessor> previous = processors;
                processors = nextProcessors;
                nextProcessors = previous;
                nextProcessors.clear();
                registrationsChanged = false;
            }
        }
    }

    @Override
    public void showTextInput(TextInputRequest request) {
        textInputController.showTextInput(request != null ? request : TextInputRequest.builder().build());
    }

    @Override
    public void updateTextInput(TextInputRequest request) {
        textInputController.updateTextInput(request != null ? request : TextInputRequest.builder().build());
    }

    @Override
    public void hideTextInput() {
        textInputController.hideTextInput();
    }

    @Override
    public Clipboard clipboard() {
        return clipboard;
    }

    @Override
    public boolean isKeyPressed(Key key) {
        return key != null && keys[key.ordinal()];
    }

    @Override
    public boolean isMouseButtonPressed(MouseButton button) {
        if (button == MouseButton.LEFT && activeTouches > 0) {
            return true;
        }
        return button != null && buttons[button.ordinal()];
    }

    @Override
    public int pointerX() {
        return pointerX;
    }

    @Override
    public int pointerY() {
        return pointerY;
    }

    @Override
    public int pointerScreenX() {
        return pointerScreenX;
    }

    @Override
    public int pointerScreenY() {
        return pointerScreenY;
    }

    @Override
    public Cursor cursor() {
        return cursor;
    }

    @Override
    public Gamepads gamepads() {
        return gamepads;
    }

    /**
     * Marks the key pressed before broadcasting. A second press while held sets
     * {@link KeyEvent#repeat()}.
     *
     * @param key the pressed key, or null for {@link Key#UNKNOWN}
     * @return true if any processor handled the event
     */
    public boolean dispatchKeyDown(Key key) {
        KeyEvent event = new KeyEvent(System.nanoTime(), key, isKeyPressed(key));
        if (event.key() != null) {
            keys[event.key().ordinal()] = true;
        }
        return broadcast(event, InputProcessor::keyDown);
    }

    /**
     * Clears the pressed state before broadcasting a key release.
     *
     * @param key the released key, or null for {@link Key#UNKNOWN}
     * @return true if any processor handled the event
     */
    public boolean dispatchKeyUp(Key key) {
        KeyEvent event = new KeyEvent(System.nanoTime(), key, false);
        if (event.key() != null) {
            keys[event.key().ordinal()] = false;
        }
        return broadcast(event, InputProcessor::keyUp);
    }

    /**
     * Broadcasts a button press using the window position as the screen position.
     *
     * @param button the mouse button, or null for {@link MouseButton#UNKNOWN}
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @return true if any processor handled the event
     */
    public boolean dispatchPointerDown(MouseButton button, int x, int y) {
        return dispatchPointerDown(button, x, y, x, y);
    }

    /**
     * Updates window and screen coordinates and the button state before broadcasting a button press.
     *
     * @param button the mouse button, or null for {@link MouseButton#UNKNOWN}
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param screenX the screen x coordinate
     * @param screenY the screen y coordinate
     * @return true if any processor handled the event
     */
    public boolean dispatchPointerDown(MouseButton button, int x, int y, int screenX, int screenY) {
        pointerX = x;
        pointerY = y;
        pointerScreenX = screenX;
        pointerScreenY = screenY;
        PointerEvent event = PointerEvent.button(System.nanoTime(), button, x, y);
        if (event.button() != null) {
            buttons[event.button().ordinal()] = true;
        }
        return broadcast(event, InputProcessor::pointerDown);
    }

    /**
     * Broadcasts a button release using the window position as the screen position.
     *
     * @param button the mouse button, or null for {@link MouseButton#UNKNOWN}
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @return true if any processor handled the event
     */
    public boolean dispatchPointerUp(MouseButton button, int x, int y) {
        return dispatchPointerUp(button, x, y, x, y);
    }

    /**
     * Updates window and screen coordinates and the button state before broadcasting a button release.
     *
     * @param button the mouse button, or null for {@link MouseButton#UNKNOWN}
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param screenX the screen x coordinate
     * @param screenY the screen y coordinate
     * @return true if any processor handled the event
     */
    public boolean dispatchPointerUp(MouseButton button, int x, int y, int screenX, int screenY) {
        pointerX = x;
        pointerY = y;
        pointerScreenX = screenX;
        pointerScreenY = screenY;
        PointerEvent event = PointerEvent.button(System.nanoTime(), button, x, y);
        if (event.button() != null) {
            buttons[event.button().ordinal()] = false;
        }
        return broadcast(event, InputProcessor::pointerUp);
    }

    /**
     * Broadcasts a pointer movement using the window position as the screen position.
     *
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @return true if any processor handled the event
     */
    public boolean dispatchPointerMoved(int x, int y) {
        return dispatchPointerMoved(x, y, x, y);
    }

    /**
     * Updates window and screen coordinates before broadcasting a pointer movement.
     *
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param screenX the screen x coordinate
     * @param screenY the screen y coordinate
     * @return true if any processor handled the event
     */
    public boolean dispatchPointerMoved(int x, int y, int screenX, int screenY) {
        pointerX = x;
        pointerY = y;
        pointerScreenX = screenX;
        pointerScreenY = screenY;
        PointerEvent event = PointerEvent.pointer(System.nanoTime(), x, y);
        return broadcast(event, InputProcessor::pointerMoved);
    }

    /**
     * Broadcasts a scroll event using the window position as the screen position.
     *
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param scrollX the horizontal scroll amount
     * @param scrollY the vertical scroll amount
     * @return true if any processor handled the event
     */
    public boolean dispatchScrolled(int x, int y, float scrollX, float scrollY) {
        return dispatchScrolled(x, y, x, y, scrollX, scrollY);
    }

    /**
     * Updates window and screen coordinates before broadcasting a scroll event.
     *
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param screenX the screen x coordinate
     * @param screenY the screen y coordinate
     * @param scrollX the horizontal scroll amount
     * @param scrollY the vertical scroll amount
     * @return true if any processor handled the event
     */
    public boolean dispatchScrolled(int x, int y, int screenX, int screenY, float scrollX, float scrollY) {
        pointerX = x;
        pointerY = y;
        pointerScreenX = screenX;
        pointerScreenY = screenY;
        PointerEvent event = PointerEvent.scroll(System.nanoTime(), x, y, scrollX, scrollY);
        return broadcast(event, InputProcessor::scrolled);
    }

    /**
     * Begins a touch and marks the left button held before broadcasting.
     *
     * @param id the contact identifier
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param pressure the reported contact pressure
     * @return true if any processor handled the event
     */
    public boolean dispatchTouchDown(int id, int x, int y, float pressure) {
        pointerX = x;
        pointerY = y;
        activeTouches++;
        TouchEvent event = new TouchEvent(System.nanoTime(), new TouchPoint(id, x, y, pressure));
        return broadcast(event, InputProcessor::touchDown);
    }

    /**
     * Ends a touch before broadcasting. Other active touches keep the left button held.
     *
     * @param id the contact identifier
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param pressure the reported contact pressure
     * @return true if any processor handled the event
     */
    public boolean dispatchTouchUp(int id, int x, int y, float pressure) {
        pointerX = x;
        pointerY = y;
        if (activeTouches > 0) {
            activeTouches--;
        }
        TouchEvent event = new TouchEvent(System.nanoTime(), new TouchPoint(id, x, y, pressure));
        return broadcast(event, InputProcessor::touchUp);
    }

    /**
     * Updates the window pointer position and broadcasts the movement of an active touch.
     *
     * @param id the contact identifier
     * @param x the window x coordinate
     * @param y the window y coordinate
     * @param pressure the reported contact pressure
     * @return true if any processor handled the event
     */
    public boolean dispatchTouchMoved(int id, int x, int y, float pressure) {
        pointerX = x;
        pointerY = y;
        TouchEvent event = new TouchEvent(System.nanoTime(), new TouchPoint(id, x, y, pressure));
        return broadcast(event, InputProcessor::touchMoved);
    }

    /**
     * Broadcasts committed text with {@link TextInputEvent#composition()} set to false.
     *
     * @param text the committed text, or null for an empty string
     * @return true if any processor handled the event
     */
    public boolean dispatchTextInput(String text) {
        TextInputEvent event = new TextInputEvent(System.nanoTime(), text, false);
        return broadcast(event, InputProcessor::textInput);
    }

    /**
     * Returns the identifier of the provider backing this object.
     *
     * @return the provider ID
     */
    @Override
    public ProviderId providerId() {
        return providerId;
    }

    /**
     * Returns the provider-specific representation requested by the caller.
     *
     * @param <T> the value type
     * @return the as
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T) this;
    }
}
