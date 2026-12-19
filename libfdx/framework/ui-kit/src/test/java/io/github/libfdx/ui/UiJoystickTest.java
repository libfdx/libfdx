package io.github.libfdx.ui;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.input.DefaultInput;
import io.github.libfdx.input.MouseButton;
import org.junit.jupiter.api.Test;

final class UiJoystickTest {
    @Test
    void twoSticksAndAButtonKeepTheirPointersOutsideTheirBounds() {
        var input = new DefaultInput();
        var root = new UiRoot(null, null, null, null).allowFontFallback(true).input(input);
        var left = new UiJoystickState();
        var right = new UiJoystickState(0);
        var jump = new UiHoldState();
        try {
            root.resize(400, 200);
            root.setContent(ui -> ui.stack(Ui.modifier().fill(), panel -> {
                panel.joystick(Ui.modifier().offset(10, 30).size(100, 100), left);
                panel.joystick(Ui.modifier().offset(260, 30).size(100, 100), right);
                panel.holdButton("Jump", Ui.modifier().offset(150, 30).size(90, 50).style("virtual-button"), jump);
            }));
            root.update(0);
            assertFalse(root.handlesPointerAt(11, 31));
            assertTrue(root.handlesPointerAt(60, 80));
            assertFalse(root.handlesPointerAt(152, 32));
            assertTrue(root.handlesPointerAt(195, 55));
            input.dispatchTouchDown(12, 62, 81, 1);
            assertTrue(left.down());
            assertEquals(0, left.x());
            assertEquals(0, left.y());
            input.dispatchTouchDown(13, 310, 64, 1);
            assertEquals(0.5f, right.y(), 0.001f);
            input.dispatchTouchDown(14, 195, 55, 1);
            input.dispatchTouchDown(15, 44, 79, 1);
            input.dispatchTouchMoved(15, 60, 120, 1);
            input.dispatchTouchUp(15, 60, 120, 0);
            assertTrue(jump.down());
            assertEquals(0, left.y());
            input.dispatchTouchMoved(12, 360, -320, 1);
            assertEquals(0.6f, left.x(), 0.001f);
            assertEquals(0.8f, left.y(), 0.001f);
            input.dispatchTouchUp(13, 100, 22, 0);
            assertFalse(right.down());
            assertEquals(0, right.y());
            assertTrue(left.down());
            input.dispatchTouchUp(14, 20, 20, 0);
            assertFalse(jump.down());
            assertTrue(jump.consumePressed());
            root.releaseHolds();
            assertFalse(left.down());
            assertEquals(0, left.x());
            assertEquals(0, left.y());
        } finally {
            root.dispose();
        }
    }

    @Test
    void scaledMouseAndTouchResetOnDisableAndDetach() {
        var input = new DefaultInput();
        var root = new UiRoot(null, null, null, null).allowFontFallback(true).input(input);
        var stick = new UiJoystickState(0);
        var enabled = Ui.state(true);
        try {
            root.resize(400, 300);
            root.uiScale(2);
            root.setContent(ui -> ui.joystick(Ui.modifier().size(100, 100).enabled(enabled.get()), stick));
            root.update(0);
            input.dispatchPointerDown(MouseButton.LEFT, 68, 100);
            assertEquals(-0.5f, stick.x(), 0.001f);
            input.dispatchPointerMoved(100, 280);
            assertEquals(-1, stick.y());
            enabled.set(false);
            root.update(0);
            assertFalse(stick.down());
            enabled.set(true);
            root.update(0);
            input.dispatchTouchDown(0, 100, 100, 1);
            assertTrue(stick.down());
            root.input(null);
            assertFalse(stick.down());
        } finally {
            root.dispose();
        }
        for (float invalid : new float[]{-1, 1, Float.NaN})
            assertThrows(IllegalArgumentException.class, () -> new UiJoystickState(invalid));
    }

}
