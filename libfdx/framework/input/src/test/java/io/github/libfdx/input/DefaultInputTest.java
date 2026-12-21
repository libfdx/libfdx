package io.github.libfdx.input;

import io.github.libfdx.input.action.InputAction;
import io.github.libfdx.input.action.InputActions;
import io.github.libfdx.input.action.InputBinding;
import io.github.libfdx.input.event.KeyEvent;
import io.github.libfdx.input.event.PointerEvent;
import io.github.libfdx.input.event.TextInputEvent;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DefaultInputTest {
    @Test
    void selfRemovalDoesNotHideAHandledReleaseFromActions() {
        DefaultInput input = new DefaultInput();
        InputActions actions = new InputActions(input);
        InputAction jump = actions.define("jump");
        actions.bind(jump, InputBinding.key(Key.SPACE));
        input.addProcessor(new InputAdapter() {
            @Override
            public boolean keyUp(KeyEvent event) {
                input.removeProcessor(this);
                return true;
            }

        });
        input.addProcessor(actions);

        input.dispatchKeyDown(Key.SPACE);
        assertTrue(jump.down());
        assertTrue(input.dispatchKeyUp(Key.SPACE));
        assertFalse(input.isKeyPressed(Key.SPACE));
        assertFalse(jump.down());
        assertTrue(jump.consumeReleased());
        actions.dispose();
    }

    @Test
    void nestedBroadcastsSeeTheOriginalOrderUntilTheOutermostCallReturns() {
        DefaultInput input = new DefaultInput();
        List<String> calls = new ArrayList<>();
        InputProcessor added = new InputAdapter() {
            @Override
            public boolean textInput(TextInputEvent event) {
                calls.add("added");
                return false;
            }

        };
        InputProcessor last = new InputAdapter() {
            @Override
            public boolean textInput(TextInputEvent event) {
                calls.add("last");
                return true;
            }

        };
        input.addProcessor(new InputAdapter() {
            @Override
            public boolean keyDown(KeyEvent event) {
                input.removeProcessor(last);
                input.addProcessor(added);
                assertTrue(input.dispatchTextInput("first"));
                assertTrue(input.dispatchTextInput("second"));
                return false;
            }

            @Override
            public boolean textInput(TextInputEvent event) {
                calls.add("first");
                input.removeProcessor(this);
                input.addProcessor(added);
                input.addProcessor(last);
                return false;
            }

        });
        input.addProcessor(last);

        input.dispatchKeyDown(Key.A);
        assertEquals(List.of("first", "last", "first", "last"), calls);
        calls.clear();
        assertTrue(input.dispatchTextInput("after"));
        assertEquals(List.of("added", "last"), calls);
    }

    @Test
    void registrationChangesSurviveAThrowingCallback() {
        DefaultInput input = new DefaultInput();
        IllegalStateException failure = new IllegalStateException("processor");
        InputProcessor replacement = new InputAdapter() {
            @Override
            public boolean pointerMoved(PointerEvent event) {
                return true;
            }

        };
        input.addProcessor(new InputAdapter() {
            @Override
            public boolean pointerMoved(PointerEvent event) {
                input.removeProcessor(this);
                input.addProcessor(replacement);
                throw failure;
            }

        });

        assertSame(failure, assertThrows(IllegalStateException.class, () -> input.dispatchPointerMoved(1, 2)));
        assertTrue(input.dispatchPointerMoved(3, 4));
        input.removeProcessor(replacement);
        assertFalse(input.dispatchPointerMoved(5, 6));
    }

}
