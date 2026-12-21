package io.github.libfdx.input.text;

import io.github.libfdx.input.Input;

/**
 * Backend bridge for platform text entry. Applications should request changes
 * through {@link Input}. Backends without a platform editor use {@link #NONE}.
 *
 * @author xpenatan
 */
public interface TextInputController {
    TextInputController NONE = new TextInputController() {
        @Override
        public void showTextInput(TextInputRequest request) {
        }

        @Override
        public void updateTextInput(TextInputRequest request) {
        }

        @Override
        public void hideTextInput() {
        }
    };

    /**
     * Requests a platform editor for the focused control.
     *
     * @param request the text, selection and editor settings supplied by the control
     */
    void showTextInput(TextInputRequest request);

    /**
     * Synchronizes the platform editor with the control's latest state.
     *
     * @param request the current text, selection, settings and bounds
     */
    void updateTextInput(TextInputRequest request);

    /**
     * Dismisses the platform editor when editing ends.
     */
    void hideTextInput();
}
