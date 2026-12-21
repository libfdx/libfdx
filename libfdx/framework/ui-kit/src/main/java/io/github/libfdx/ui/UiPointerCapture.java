package io.github.libfdx.ui;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.display.Display;
import io.github.libfdx.input.MouseButton;
import io.github.libfdx.input.PointerType;
import io.github.libfdx.input.event.PointerEvent;
import io.github.libfdx.ui.input.UiPointerPhase;
import io.github.libfdx.ui.input.UiPointerResult;
import io.github.libfdx.ui.input.UiSurfaceInput;

/** Tracks per-pointer holds and the custom surface that owns pointer delivery. */
final class UiPointerCapture {
    static final Object TAP = new Object();
    private final UiRoot root;
    private final UiPointerEvent surfaceEvent = new UiPointerEvent();
    private final Array<HeldPointer> heldPointers = new Array<>();
    private UiNode capturedNode;
    private int pointerId;
    private PointerType pointerType = PointerType.MOUSE;
    private MouseButton button = MouseButton.UNKNOWN;
    private long timeNanos;
    private float lastX;
    private float lastY;

    private static final class HeldPointer {
        int id;
        PointerType type;
        UiNode node;
        Object state;
    }

    UiPointerCapture(UiRoot root) {
        this.root = root;
    }

    void forget(UiNode node) {
        if (capturedNode == node) {
            cancel();
        }
    }

    void reconcile(UiFocusManager focus) {
        for (int i = 0; i < heldPointers.size(); i++) {
            HeldPointer held = heldPointers.get(i);
            if (held.state == null) continue;
            if (held.node.descriptor() != held.state || !focus.allowsPointer(held.node)) releaseHold(held, false);
            else held.node.pressed(true);
        }
        if (capturedNode != null && !focus.allowsPointer(capturedNode)) {
            cancel();
        }
    }

    boolean releaseHold(PointerEvent event, float x, float y) {
        HeldPointer held = heldPointer(event);
        if (held == null || event.button() != MouseButton.LEFT) return false;
        UiNode target = held.state == TAP ? held.node : null;
        releaseHold(held, true);
        if (target != null && root.hitTest(x, y) == target) target.activate();
        return true;
    }

    void releaseHoldsIfUnfocused(Display display) {
        if (!heldPointers.isEmpty() && display != null && !display.focused()) releaseHolds();
    }

    private HeldPointer heldPointer(PointerEvent event) {
        for (int i = 0; i < heldPointers.size(); i++) {
            HeldPointer held = heldPointers.get(i);
            if (held.state != null && held.id == event.pointerId() && held.type == event.type()) return held;
        }
        return null;
    }

    boolean pressHold(UiNode node, PointerEvent event, float x, float y) {
        if (node == null || event.button() != MouseButton.LEFT) return false;
        Object state = node.descriptor();
        if (!(state == TAP || state instanceof UiHoldState || state instanceof UiJoystickState)) return false;
        HeldPointer held = heldPointer(event);
        if (held != null) releaseHold(held, false);
        if (state instanceof UiJoystickState stick && stick.down()) return true;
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
        if (state instanceof UiHoldState button) button.press();
        else if (state instanceof UiJoystickState stick) stick.move(node, node.hitLocalX(x), node.hitLocalY(y));
        node.pressed(true);
        return true;
    }

    boolean moveHold(PointerEvent event, float x, float y) {
        HeldPointer held = heldPointer(event);
        if (held == null) return false;
        if (held.state instanceof UiJoystickState stick) {
            UiNode node = held.node;
            stick.move(node, node.hitLocalX(x), node.hitLocalY(y));
        }
        return true;
    }

    private void releaseHold(HeldPointer held, boolean animate) {
        if (held.state instanceof UiHoldState button) button.release();
        else if (held.state instanceof UiJoystickState stick) stick.release(animate);
        UiNode node = held.node;
        held.state = null;
        held.node = null;
        for (int i = 0; i < heldPointers.size(); i++) {
            if (heldPointers.get(i).node == node) return;
        }
        node.pressed(false);
    }

    void releaseHolds() {
        for (int i = 0; i < heldPointers.size(); i++) {
            HeldPointer held = heldPointers.get(i);
            if (held.state != null) releaseHold(held, false);
        }
    }

    void move(PointerEvent event, float x, float y) {
        UiPointerResult result = dispatch(capturedNode, UiPointerPhase.MOVE, event, x, y);
        applyResult(capturedNode, event, x, y, result);
    }

    void up(PointerEvent event, float x, float y) {
        UiNode captured = capturedNode;
        dispatch(captured, UiPointerPhase.UP, event, x, y);
        release(captured);
    }

    static UiSurfaceInput surfaceInput(UiNode node) {
        if (node == null || node.type() != UiNodeType.CUSTOM || node.customContext() == null) {
            return null;
        }
        return node.customContext().surfaceInput();
    }

    UiPointerResult dispatch(UiNode node, UiPointerPhase phase, PointerEvent event,
            float x, float y) {
        UiSurfaceInput surface = surfaceInput(node);
        if (surface == null || event == null) {
            return UiPointerResult.IGNORED;
        }
        boolean captured = capturedNode == node
                && pointerId == event.pointerId()
                && pointerType == event.type();
        UiPointerResult result = surface.pointer(surfaceEvent.configure(
                phase, event.timeNanos(), event.pointerId(), event.type(), event.button(),
                node.hitLocalX(x), node.hitLocalY(y), event.scrollX(), event.scrollY(),
                node.bounds(), captured, node.focused()));
        if (captured) {
            remember(event, x, y);
        }
        return result != null ? result : UiPointerResult.IGNORED;
    }

    void applyResult(UiNode node, PointerEvent event, float x, float y,
            UiPointerResult result) {
        UiPointerResult actual = result != null ? result : UiPointerResult.IGNORED;
        if (actual == UiPointerResult.CAPTURE) {
            capture(node, event, x, y);
        } else if (actual == UiPointerResult.RELEASE) {
            release(node);
        }
    }

    private void capture(UiNode node, PointerEvent event, float x, float y) {
        if (node == null || event == null || surfaceInput(node) == null) {
            return;
        }
        if (capturedNode != null && capturedNode != node) {
            cancel();
        }
        capturedNode = node;
        pointerId = event.pointerId();
        pointerType = event.type();
        remember(event, x, y);
    }

    private void remember(PointerEvent event, float x, float y) {
        timeNanos = event.timeNanos();
        button = event.button();
        lastX = x;
        lastY = y;
    }

    boolean owns(PointerEvent event) {
        if (capturedNode == null || event == null) {
            return false;
        }
        if (surfaceInput(capturedNode) == null || !capturedNode.modifier().enabled()) {
            cancel();
            return false;
        }
        return pointerId == event.pointerId() && pointerType == event.type();
    }

    void release(UiNode node) {
        if (capturedNode != node) {
            return;
        }
        capturedNode = null;
        pointerId = 0;
        pointerType = PointerType.MOUSE;
        button = MouseButton.UNKNOWN;
        timeNanos = 0L;
        lastX = 0.0f;
        lastY = 0.0f;
    }

    void cancel() {
        UiNode captured = capturedNode;
        if (captured == null) {
            return;
        }
        UiSurfaceInput surface = surfaceInput(captured);
        try {
            if (surface != null) {
                surface.pointer(surfaceEvent.configure(
                        UiPointerPhase.CANCEL, timeNanos, pointerId,
                        pointerType, button,
                        captured.hitLocalX(lastX), captured.hitLocalY(lastY),
                        0.0f, 0.0f, captured.bounds(), true, captured.focused()));
            }
        } finally {
            root.clearPress(captured);
            release(captured);
        }
    }

}
