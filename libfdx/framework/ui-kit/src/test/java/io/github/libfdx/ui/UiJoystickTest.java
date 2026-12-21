package io.github.libfdx.ui;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.input.DefaultInput;
import io.github.libfdx.input.MouseButton;
import io.github.libfdx.ui.UiJoystickConfig.Gate;
import io.github.libfdx.ui.UiJoystickConfig.Mode;
import io.github.libfdx.ui.layout.UiRect;
import io.github.libfdx.ui.style.UiDrawable;
import io.github.libfdx.ui.style.UiStyle;
import java.lang.reflect.Proxy;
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

    @Test
    void floatingAndDynamicUseLocalPressOriginAndOnlyDynamicFollowsExcessDrag() {
        for (Mode mode : new Mode[] {Mode.FLOATING, Mode.DYNAMIC}) {
            var input = new DefaultInput();
            var root = new UiRoot(null, null, null, null).allowFontFallback(true).input(input);
            var stick = new UiJoystickState(UiJoystickConfig.defaults().mode(mode).deadZone(0).travelRadius(20));
            try {
                root.resize(600, 400);
                root.uiScale(2);
                root.setContent(ui -> ui.stack(Ui.modifier().fill(), panel ->
                        panel.joystick(Ui.modifier().offset(40, 20).size(200, 120), stick)));
                root.update(0);
                input.dispatchTouchDown(3, 100, 60, 1);
                assertTrue(stick.down());
                assertEquals(-90, stick.baseOffsetX());
                assertEquals(-50, stick.baseOffsetY());
                assertEquals(0, stick.x());
                input.dispatchTouchMoved(3, 220, 60, 1);
                assertEquals(1, stick.x());
                assertEquals(20, stick.handleOffsetX());
                assertEquals(mode == Mode.DYNAMIC ? -50 : -90, stick.baseOffsetX());
                root.requestCompose();
                root.update(0);
                input.dispatchTouchMoved(3, 160, 60, 1);
                assertEquals(mode == Mode.DYNAMIC ? -0.5f : 1, stick.x());
                input.dispatchTouchUp(3, 160, 60, 0);
                assertEquals(0, stick.x());
                assertEquals(0, stick.baseOffsetX(), 0.001f);
            } finally {
                root.dispose();
            }
        }
    }

    @Test
    void customTravelAndResponseDoNotMoveArtworkAwayFromTheFinger() {
        var config = UiJoystickConfig.defaults().travelRadius(40).deadZone(.25f).sensitivity(2).responseExponent(2);
        var stick = new UiJoystickState(config);
        var node = new UiNode(UiNodeType.JOYSTICK, "stick");
        node.bounds(0, 0, 100, 100);
        stick.move(node, 60, 50);
        assertEquals(0, stick.x());
        assertEquals(10, stick.handleOffsetX());
        stick.move(node, 50, 25);
        assertEquals(.5f, stick.y(), .0001f);
        assertEquals(-25, stick.handleOffsetY());
        stick.move(node, -100, 50);
        assertEquals(-1, stick.x());
        assertEquals(-40, stick.handleOffsetX());
        for (float invalid : new float[] {Float.NaN, Float.POSITIVE_INFINITY, -1}) {
            assertThrows(IllegalArgumentException.class, () -> config.travelRadius(invalid));
            assertThrows(IllegalArgumentException.class, () -> config.sensitivity(invalid));
            assertThrows(IllegalArgumentException.class, () -> config.responseExponent(invalid));
            assertThrows(IllegalArgumentException.class, () -> UiJoystickStyle.create(null, null).baseSize(20, invalid));
        }
        assertThrows(IllegalArgumentException.class, () -> config.returnMillis(-1));
        assertThrows(IllegalArgumentException.class, () -> config.responseExponent(0));
        assertThrows(IllegalArgumentException.class, () -> config.sensitivity(0));
    }

    @Test
    void squareAndSnappedGatesKeepAnalogStrength() {
        var config = UiJoystickConfig.defaults().deadZone(0).travelRadius(50);
        var node = new UiNode(UiNodeType.JOYSTICK, "stick");
        node.bounds(0, 0, 100, 100);
        var square = new UiJoystickState(config.gate(Gate.SQUARE));
        square.move(node, 100, 0);
        assertEquals(1, square.x());
        assertEquals(1, square.y());
        var cardinal = new UiJoystickState(config.gate(Gate.FOUR_WAY));
        cardinal.move(node, 35, 70);
        assertEquals(0, cardinal.x());
        assertEquals(-.5f, cardinal.y());
        var octagonal = new UiJoystickState(config.gate(Gate.EIGHT_WAY));
        octagonal.move(node, 35, 70);
        assertEquals(-.3535534f, octagonal.x(), .0001f);
        assertEquals(octagonal.x(), octagonal.y());
        octagonal.move(node, 80, 40);
        assertEquals(0, octagonal.y(), .0001f);
        assertEquals(Math.sqrt(1000) / 50, octagonal.x(), .0001f);
        var circular = new UiJoystickState(config);
        circular.move(node, 35, 70);
        assertEquals(-.3f, circular.x(), .0001f);
        assertEquals(-.4f, circular.y(), .0001f);
    }

    @Test
    void springReturnsArtworkOnlyAndCanBeInterruptedOrCancelled() {
        var input = new DefaultInput();
        var root = new UiRoot(null, null, null, null).allowFontFallback(true).input(input);
        var stick = new UiJoystickState(UiJoystickConfig.defaults().mode(Mode.FLOATING).returnMillis(200));
        try {
            root.resize(200, 100);
            root.setContent(ui -> ui.joystick(Ui.modifier().size(200, 100), stick));
            root.update(0);
            input.dispatchTouchDown(8, 130, 50, 1);
            input.dispatchTouchMoved(8, 160, 50, 1);
            input.dispatchTouchUp(8, 160, 50, 0);
            assertFalse(stick.down());
            assertEquals(0, stick.x());
            assertEquals(30, stick.handleOffsetX());
            root.update(.1f);
            assertEquals(3.75f, stick.handleOffsetX(), .001f);
            assertEquals(3.75f, stick.baseOffsetX(), .001f);
            input.dispatchTouchDown(7, 90, 50, 1);
            assertEquals(-10, stick.baseOffsetX());
            assertEquals(0, stick.handleOffsetX());
            input.dispatchTouchUp(7, 90, 50, 0);
            root.update(.2f);
            assertEquals(0, stick.baseOffsetX(), .001f);
            input.dispatchTouchDown(5, 120, 50, 1);
            root.releaseHolds();
            assertEquals(0, stick.baseOffsetX());
        } finally {
            root.dispose();
        }
    }

    @Test
    void stateTexturesAndAutomaticTravelUseTheSkinInsideAnIndependentHitArea() {
        var input = new DefaultInput();
        var root = new UiRoot(null, null, null, null).allowFontFallback(true).input(input);
        var stick = new UiJoystickState(0);
        var enabled = Ui.state(true);
        var texture = (Texture) Proxy.newProxyInstance(Texture.class.getClassLoader(),
                new Class<?>[] {Texture.class}, (proxy, method, args) -> 256);
        var idle = UiDrawable.texture(new TextureRegion(texture, 0, 0, 64, 64));
        var held = UiDrawable.texture(new TextureRegion(texture, 64, 0, 64, 64));
        var disabled = UiDrawable.texture(new TextureRegion(texture, 128, 0, 64, 64));
        var style = UiJoystickStyle.create(idle, held).pressed(held, idle).disabled(disabled, UiDrawable.none())
                .baseSize(90, 80).handleSize(30, 40).shapes(UiShape.rectangle(), UiShape.rounded(4))
                .hitShape(UiShape.circle());
        try {
            root.resize(320, 150);
            root.setContent(ui -> ui.stack(Ui.modifier().fill(), panel -> {
                panel.joystick(Ui.modifier().size(150, 100).enabled(enabled.get()), stick, style);
                panel.virtualButton("", Ui.modifier().offset(10, 10).size(80, 50).mirrorX(320)
                        .style(UiStyle.virtualButton(null, idle, held, disabled).shape(UiShape.rectangle()))
                        .semanticLabel("Jump").enabled(enabled.get()), () -> {});
            }));
            root.update(0);
            assertFalse(root.handlesPointerAt(1, 1));
            var stickNode = root.hitTest(75, 50);
            var button = root.hitTest(231, 11);
            assertSame(idle, root.styleFor(stickNode).background());
            assertSame(idle, root.styleFor(button).background());
            input.dispatchTouchDown(3, 85, 50, 1);
            assertEquals(.5f, stick.x());
            input.dispatchTouchDown(4, 240, 20, 1);
            assertSame(idle, UiRoot.stateStyle(stickNode, root.styleFor(stickNode)).thumb());
            assertSame(held, UiRoot.stateStyle(button, root.styleFor(button)).background());
            enabled.set(false);
            root.update(0);
            assertFalse(stick.down());
            assertFalse(button.pressed());
            assertSame(disabled, UiRoot.stateStyle(stickNode, root.styleFor(stickNode)).background());
            assertSame(disabled, UiRoot.stateStyle(button, root.styleFor(button)).background());
            assertThrows(IllegalArgumentException.class, () -> Ui.modifier().mirrorX(320));
        } finally {
            root.dispose();
        }
    }

    @Test
    void virtualTapsWithCustomContentAndHoldsReleaseIndependently() {
        var input = new DefaultInput();
        var root = new UiRoot(null, null, null, null).allowFontFallback(true).input(input);
        var hold = new UiHoldState();
        int[] taps = {0, 0};
        try {
            root.resize(300, 100);
            root.setContent(ui -> ui.row(Ui.modifier().fill(), panel -> {
                var button = Ui.modifier().size(100, 100);
                panel.virtualButton("A", button, () -> taps[0]++);
                panel.virtualButton(button, () -> taps[1]++, content -> content.text("B"));
                panel.holdButton(button, hold, content -> content.text("Run"));
            }));
            root.update(0);
            input.dispatchTouchDown(1, 50, 50, 1);
            input.dispatchTouchDown(2, 150, 50, 1);
            input.dispatchTouchDown(3, 250, 50, 1);
            root.requestCompose();
            root.update(0);
            input.dispatchTouchUp(1, 50, 50, 0);
            input.dispatchTouchUp(2, 150, 50, 0);
            assertArrayEquals(new int[] {1, 1}, taps);
            assertTrue(hold.down());
            input.dispatchTouchDown(1, 50, 50, 1);
            input.dispatchTouchUp(1, 150, 50, 0);
            input.dispatchTouchDown(2, 150, 50, 1);
            root.releaseHolds();
            input.dispatchTouchUp(2, 150, 50, 0);
            assertArrayEquals(new int[] {1, 1}, taps);
            assertFalse(hold.down());
        } finally {
            root.dispose();
        }
    }

    @Test
    void translatingCircularArtworkPreservesItsClip() {
        var clip = new UiSurfaceClip();
        clip.surface(UiShape.circle(), new UiRect(-10, -10, 20, 20), 75, 60);
        clip.span(66);
        assertEquals(67, clip.left);
        assertEquals(83, clip.right);
        clip.span(71);
        assertEquals(clip.left, clip.right);
        clip.surface(UiShape.circle(), new UiRect(0, 0, 20, 20));
        clip.span(10);
        assertEquals(0, clip.left);
        assertEquals(20, clip.right);
    }

}
