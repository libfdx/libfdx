package io.github.libfdx.ui;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.input.Input;
import io.github.libfdx.input.Key;
import io.github.libfdx.ui.input.UiSurfaceInput;

/** Keyboard traversal, modal focus restoration and platform editor ownership for one root. */
final class UiFocusManager {
    private final UiRoot root;
    private final UiTapSequence textTaps;
    private final Array<UiNode> focusableNodes = new Array<UiNode>();
    private final Array<UiNode> modalStack = new Array<UiNode>();
    private final Array<UiNode> modalPreviousFocus = new Array<UiNode>();
    private UiNode activeModal;
    private UiNode activePopup;
    private UiNode focusedNode;

    UiFocusManager(UiRoot root, UiTapSequence textTaps) {
        this.root = root;
        this.textTaps = textTaps;
    }

    UiNode current() {
        return focusedNode;
    }

    boolean hasModal() {
        return activeModal != null;
    }

    UiNode popup() {
        return activePopup;
    }

    void refreshPopup() {
        activePopup = topOverlay(activeModal != null ? activeModal : root.composedRoot(), UiNodeType.POPUP);
    }

    void forget(UiNode node) {
        if (focusedNode == node) {
            Input input = root.input();
            if (input != null && requestsPlatformTextInput(focusedNode)) {
                input.hideTextInput();
            }
            notifySurfaceFocus(focusedNode, false);
            focusedNode.focused(false);
            focusedNode = null;
        }
    }

    void notifyFocusLost() {
        notifySurfaceFocus(focusedNode, false);
    }

    void clear() {
        modalStack.clear();
        modalPreviousFocus.clear();
        activeModal = null;
        activePopup = null;
        focusedNode = null;
    }

    static boolean blocksInput(UiNode node) {
        if (node == null) {
            return false;
        }
        if (node.type() == UiNodeType.MODAL) {
            return true;
        }
        return node.type() == UiNodeType.POPUP && node.descriptor() instanceof UiPopup
                && ((UiPopup) node.descriptor()).blockingInput();
    }

    boolean isFocusable(UiNode node) {
        return root.inputEligible(node) && node.modifier().focusable()
                && (activeModal == null || descendantOf(node, activeModal));
    }

    boolean allowsPointer(UiNode node) {
        return root.inputEligible(node) && (activeModal == null || descendantOf(node, activeModal));
    }

    private static boolean descendantOf(UiNode node, UiNode ancestor) {
        for (UiNode current = node; current != null; current = current.parent()) {
            if (current == ancestor) return true;
        }
        return false;
    }

    private UiNode topOverlay(UiNode node, UiNodeType type) {
        if (!root.inputEligible(node)) return null;
        ArrayView<UiNode> children = root.renderChildren(node);
        for (int i = children.size() - 1; i >= 0; i--) {
            UiNode modal = topOverlay(children.get(i), type);
            if (modal != null) return modal;
        }
        return node.type() == type ? node : null;
    }

    void reconcile(boolean feedbackOnly) {
        UiNode nextModal = topOverlay(root.composedRoot(), UiNodeType.MODAL);
        UiNode restore = null;
        int existing = nextModal != null ? modalStack.indexOf(nextModal) : -1;
        while (!modalStack.isEmpty()) {
            int last = modalStack.size() - 1;
            if (nextModal != null && ((existing >= 0 && last <= existing)
                    || (existing < 0 && root.inputEligible(modalStack.get(last))))) break;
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
            if (focusedNode == null && activeModal != null) move(1);
        } else if (!feedbackOnly && focusedNode != null && focusedNode.customContext() != null) {
            // A focused surface may have just composed an editor.
            setFocused(focusedNode);
        }
    }

    boolean handleRadioKey(UiNode node, Key key) {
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
            collectRadioGroup(activeModal != null ? activeModal : root.composedRoot(), group, focusableNodes);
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
        } finally {
            focusableNodes.clear();
        }
    }

    private void collectRadioGroup(UiNode node, UiRadioModel group, Array<UiNode> result) {
        if (!root.inputEligible(node)) {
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

    boolean move(int direction) {
        focusableNodes.clear();
        try {
            var scope = activePopup != null && blocksInput(activePopup) && descendantOf(focusedNode, activePopup)
                    ? activePopup : activeModal != null ? activeModal : root.composedRoot();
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
        } finally {
            focusableNodes.clear();
        }
    }

    private void collectFocusable(UiNode node, Array<UiNode> result) {
        if (!root.inputEligible(node)) {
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

    UiNode owner() {
        return focusOwner(focusedNode);
    }

    private UiNode focusOwner(UiNode node) {
        for (UiNode current = node; current != null; current = current.parent()) {
            if (UiPointerCapture.surfaceInput(current) != null) return current;
        }
        return node;
    }

    private void notifySurfaceFocus(UiNode node, boolean focused) {
        UiSurfaceInput surface = UiPointerCapture.surfaceInput(focusOwner(node));
        if (surface != null) {
            surface.focusChanged(focused);
        }
    }

    void setFocused(UiNode node) {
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
            UiTextFieldModel previousText = UiRoot.textModel(focusedNode);
            if (previousText != null) {
                // Only the insertion position survives a focus change.
                previousText.loseFocus();
            }
            if (ownerChanged) notifySurfaceFocus(focusedNode, false);
            focusedNode.focused(false);
        }
        focusedNode = node;
        if (focusedNode != null) {
            focusedNode.focused(true);
            if (selectText && UiRoot.textModel(focusedNode) != null) UiRoot.textModel(focusedNode).selectAll();
            if (ownerChanged) notifySurfaceFocus(focusedNode, true);
        }
        updatePlatformTextInput(previous, focusedNode);
    }

    private void updatePlatformTextInput(UiNode previous, UiNode next) {
        Input input = root.input();
        if (input == null) {
            return;
        }
        if (requestsPlatformTextInput(next)) {
            input.showTextInput(root.textInputRequest(next));
        } else if (requestsPlatformTextInput(previous)) {
            input.hideTextInput();
        }
    }

    void requestPlatformTextInput(UiNode node) {
        Input input = root.input();
        if (input != null && requestsPlatformTextInput(node)) {
            input.showTextInput(root.textInputRequest(node));
        }
    }

    void updatePlatformTextInput(UiNode node) {
        Input input = root.input();
        if (input != null && requestsPlatformTextInput(node)) {
            input.updateTextInput(root.textInputRequest(node));
        }
    }

    void hidePlatformTextInput(Input targetInput) {
        if (targetInput != null && requestsPlatformTextInput(focusedNode)) {
            targetInput.hideTextInput();
        }
    }

    private boolean requestsPlatformTextInput(UiNode node) {
        UiTextFieldModel model = UiRoot.textModel(node);
        return model != null && !model.readOnly();
    }

}
