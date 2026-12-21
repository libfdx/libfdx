package io.github.libfdx.input;

import io.github.libfdx.core.FdxService;
import io.github.libfdx.core.ProviderHandle;
import io.github.libfdx.input.clipboard.Clipboard;
import io.github.libfdx.input.cursor.Cursor;
import io.github.libfdx.input.gamepad.Gamepads;
import io.github.libfdx.input.text.TextInputRequest;

/**
 * Exposes current input state and delivers events on the application thread.
 * Direct processors receive broadcasts in registration order. Use an
 * {@link InputRouter} for ordered consumption within a group of processors.
 *
 * @author xpenatan
 */
public interface Input extends FdxService, ProviderHandle {
    /**
     * Returns the capabilities.
     *
     * @return the capabilities
     */
    InputCapabilities capabilities();

    /**
     * Registers a borrowed processor. During a broadcast, additions and removals
     * take effect in call order after the outermost broadcast exits. Even nested
     * events use the original list. Registering a processor twice has no effect.
     *
     * @param processor the processor to append, or null to ignore
     */
    void addProcessor(InputProcessor processor);

    /**
     * Unregisters a processor without disposing it. During a broadcast the processor
     * remains eligible for the current and nested events until the outermost call
     * exits. See {@link #addProcessor(InputProcessor)}.
     *
     * @param processor the processor to remove, ignored if null or absent
     */
    void removeProcessor(InputProcessor processor);

    /**
     * Requests platform text entry for the focused control. Availability and
     * keyboard visibility depend on the backend.
     *
     * @param request the current text, selection and editor settings, or null for defaults
     */
    void showTextInput(TextInputRequest request);

    /**
     * Synchronizes the platform editor after the focused control changes its
     * text, selection or bounds.
     *
     * @param request the updated editor state, or null for defaults
     */
    void updateTextInput(TextInputRequest request);

    /**
     * Requests dismissal of the platform text editor when the control loses focus.
     */
    void hideTextInput();

    /**
     * Returns the text clipboard used by this input backend.
     *
     * @return the clipboard
     */
    Clipboard clipboard();

    /**
     * Checks the current key state independently of whether a processor handled the event.
     *
     * @param key the key to query
     * @return true while the key is held, or false for null
     */
    boolean isKeyPressed(Key key);

    /**
     * Checks the current button state. {@link DefaultInput} also treats an active
     * touch as a held left mouse button.
     *
     * @param button the button to query
     * @return true while held, or false for null
     */
    boolean isMouseButtonPressed(MouseButton button);

    /**
     * Returns the last pointer or touch position relative to the window.
     *
     * @return the window x coordinate
     */
    int pointerX();

    /**
     * Returns the last pointer or touch position relative to the window.
     *
     * @return the window y coordinate
     */
    int pointerY();

    /**
     * Returns the pointer x position in screen coordinates.
     *
     * @return the screen x position
     */
    default int pointerScreenX() {
        return pointerX();
    }

    /**
     * Returns the pointer y position in screen coordinates.
     *
     * @return the screen y position
     */
    default int pointerScreenY() {
        return pointerY();
    }

    /**
     * Returns the cursor.
     *
     * @return the cursor
     */
    Cursor cursor();

    /**
     * Returns the gamepads.
     *
     * @return the gamepads
     */
    Gamepads gamepads();
}
