package io.github.libfdx.input;

import io.github.libfdx.input.event.KeyEvent;
import io.github.libfdx.input.event.PointerEvent;
import io.github.libfdx.input.event.TextInputEvent;
import io.github.libfdx.input.event.TouchEvent;

/**
 * Receives input callbacks. Returning true marks an event handled.
 * {@link DefaultInput} continues broadcasting to other direct processors.
 * An {@link InputRouter} stops at the first handler except on releases,
 * which reach all children so they can clear held state.
 *
 * @author xpenatan
 */
public interface InputProcessor {
    /**
     * A key was pressed. Check {@link KeyEvent#repeat()} to distinguish a repeat.
     *
     * @param event the key and repeat flag
     * @return true if this processor handled the event
     */
    boolean keyDown(KeyEvent event);

    /**
     * A key was released. Clear held state even if another processor handled the press.
     *
     * @param event the released key
     * @return true if this processor handled the event
     */
    boolean keyUp(KeyEvent event);

    /**
     * A pointer button was pressed.
     *
     * @param event the button and press position
     * @return true if this processor handled the event
     */
    boolean pointerDown(PointerEvent event);

    /**
     * A pointer button was released. Clear any matching held state.
     *
     * @param event the button and release position
     * @return true if this processor handled the event
     */
    boolean pointerUp(PointerEvent event);

    /**
     * The pointer moved, including movement with a button held.
     *
     * @param event the new pointer position
     * @return true if this processor handled the event
     */
    boolean pointerMoved(PointerEvent event);

    /**
     * A scroll gesture or wheel movement occurred.
     *
     * @param event the pointer position and horizontal and vertical scroll amounts
     * @return true if this processor handled the event
     */
    boolean scrolled(PointerEvent event);

    /**
     * A new touch began. Track its identifier to follow the same contact.
     *
     * @param event the initial contact
     * @return true if this processor handled the event
     */
    boolean touchDown(TouchEvent event);

    /**
     * A touch ended. Release any state associated with this contact.
     *
     * @param event the final contact position and identifier
     * @return true if this processor handled the event
     */
    boolean touchUp(TouchEvent event);

    /**
     * An active touch moved.
     *
     * @param event the updated contact position and pressure
     * @return true if this processor handled the event
     */
    boolean touchMoved(TouchEvent event);

    /**
     * Text input arrived. Use {@link TextInputEvent#composition()} to identify text still being composed.
     *
     * @param event the text and composition flag
     * @return true if this processor handled the event
     */
    boolean textInput(TextInputEvent event);
}
