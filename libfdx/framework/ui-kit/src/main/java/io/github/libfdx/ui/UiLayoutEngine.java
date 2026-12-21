package io.github.libfdx.ui;

import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.ui.layout.UiAlign;
import io.github.libfdx.ui.layout.UiInsets;
import io.github.libfdx.ui.layout.UiRect;
import io.github.libfdx.ui.layout.UiSize;
import io.github.libfdx.ui.overlay.UiTooltip;

/** Places retained nodes using their reusable bounds and measured sizes. */
final class UiLayoutEngine {
    private static final int RECT_LAYOUT_AREA = 32;
    private static final int RECT_LAYOUT_TARGET = 33;
    private static final int RECT_LAYOUT_ANIMATED_SIZE = 34;
    private static final int RECT_LAYOUT_INNER = 35;
    private static final int RECT_LAYOUT_SCROLLED = 36;
    private static final int RECT_LAYOUT_CHILD_INPUT = 37;
    private static final int RECT_LAYOUT_WINDOW_AREA = 38;
    private static final int RECT_LAYOUT_WINDOW_TARGET = 39;
    private static final int RECT_LAYOUT_OVERLAY_TARGET = 40;
    private static final int SIZE_ANIMATION_TARGET = 7;
    private static final int KEY_CONTENT_SIZE_ANIMATION = 0;
    private static final int KEY_PLACEMENT_ANIMATION = 1;

    private final UiRoot root;
    private final UiMeasurement measurement;

    UiLayoutEngine(UiRoot root, UiMeasurement measurement) {
        this.root = root;
        this.measurement = measurement;
    }

    private void layoutNode(UiNode node, UiRect bounds) {
        layoutNode(node, bounds, false, false);
    }

    private void layoutNode(UiNode node, UiRect bounds, boolean allowWidthOverflow, boolean allowHeightOverflow) {
        UiModifier modifier = node.modifier();
        UiInsets margin = modifier.margin();
        UiRect area = node.rendererRect(RECT_LAYOUT_AREA, bounds.x() + margin.left(), bounds.y() + margin.top(),
                bounds.width() - margin.horizontal(), bounds.height() - margin.vertical());
        UiSize preferred = measurement.preferredSize(node, area.width(), area.height());
        float widthValue = chooseDimension(modifier.width(), modifier.isFillWidth(), preferred.width(), area.width(),
                measurement.minimumWidth(node), modifier.maxWidth(), allowWidthOverflow);
        float heightValue = chooseDimension(modifier.height(), modifier.isFillHeight(), preferred.height(), area.height(),
                measurement.minimumHeight(node), modifier.maxHeight(), allowHeightOverflow);
        float x = alignX(area, widthValue, modifier.align()) + modifier.offsetX();
        float y = area.y() + modifier.offsetY();
        UiRect targetBounds = node.rendererRect(RECT_LAYOUT_TARGET, x, y, widthValue, heightValue);
        UiRect actualBounds = animatedBounds(node, targetBounds);
        node.bounds(actualBounds);
        if (node.focused() && node.type() == UiNodeType.TEXT_FIELD && node.descriptor() instanceof UiTextFieldModel model) {
            if (model.readOnly()) {
                model.scrollFieldBy(0, measurement.textWidth(model.value(), root.textStyleFor(node)),
                        root.textInputBounds(node).width());
            } else {
                root.ensureTextCursorVisible(node);
            }
        }
        measurement.updateTextAreaMetrics(node);
        layoutChildren(node, actualBounds);
    }

    private UiRect animatedBounds(UiNode node, UiRect targetBounds) {
        UiModifier modifier = node.modifier();
        UiRect bounds = targetBounds;
        if (modifier.contentSizeAnimation() != null) {
            UiSize targetSize = node.layoutSize(SIZE_ANIMATION_TARGET,
                    targetBounds.width(), targetBounds.height());
            UiAnimatable<UiSize> size = root.animatable(node.derivedKey(KEY_CONTENT_SIZE_ANIMATION, ":content-size"),
                    targetSize);
            size.animateTo(targetSize, modifier.contentSizeAnimation());
            UiSize animated = size.get();
            bounds = node.rendererRect(RECT_LAYOUT_ANIMATED_SIZE, targetBounds.x(), targetBounds.y(),
                    animated.width(), animated.height());
        }
        if (modifier.placementAnimation() != null) {
            UiAnimatable<UiRect> placement = root.animatable(node.derivedKey(KEY_PLACEMENT_ANIMATION, ":placement"),
                    bounds);
            placement.animateTo(bounds, modifier.placementAnimation());
            bounds = placement.get();
        }
        return bounds;
    }

    void layoutChildren(UiNode node, UiRect bounds) {
        if (!node.visible()) {
            return;
        }
        UiInsets padding = root.effectivePadding(node);
        UiRect inner = node.rendererRect(RECT_LAYOUT_INNER, bounds.x() + padding.left(), bounds.y() + padding.top(),
                Math.max(0.0f, bounds.width() - padding.horizontal()),
                Math.max(0.0f, bounds.height() - padding.vertical()));
        if (node.type() == UiNodeType.COLLAPSE_BAR) {
            float headerHeight = Math.min(UiMeasurement.COLLAPSE_HEADER_HEIGHT, inner.height());
            inner = node.rendererRect(RECT_LAYOUT_INNER, inner.x(), inner.y() + headerHeight,
                    inner.width(), Math.max(0.0f, inner.height() - headerHeight));
        }
        if (node.type() == UiNodeType.SCROLL && node.scrollState() != null) {
            if (node.descriptor() instanceof UiVirtualListModel) layoutVirtualList(node, inner);
            else layoutScroll(node, inner);
            layoutOverlayChildren(node, bounds);
            return;
        }
        layoutContainerChildren(node, inner);
        layoutOverlayChildren(node, bounds);
    }

    private void layoutContainerChildren(UiNode node, UiRect inner) {
        UiCustomContext custom = node.customContext();
        if (custom != null) {
            for (int i = 0; i < node.children().size(); i++) {
                UiNode child = node.children().get(i);
                if (UiMeasurement.isLayoutChild(child)) {
                    layoutNode(child, child == custom.overlayNode() ? custom.overlayBounds(inner) : inner);
                }
            }
        } else if (node.type() == UiNodeType.MODAL || node.type() == UiNodeType.POPUP
                || node.type() == UiNodeType.TOOLTIP) {
            layoutOverlay(node, inner);
        } else if (UiMeasurement.isColumnContainer(node.type())) {
            layoutColumn(node, inner);
        } else if (node.type() == UiNodeType.ROW || node.type() == UiNodeType.BUTTON) {
            layoutRow(node, inner);
        } else if (node.type() == UiNodeType.GRID) {
            layoutGrid(node, inner);
        } else {
            ArrayView<UiNode> children = node.children();
            for (int i = 0; i < children.size(); i++) {
                UiNode child = children.get(i);
                if (UiMeasurement.isLayoutChild(child)) layoutNode(child, inner);
            }
        }
    }

    private void layoutScroll(UiNode node, UiRect viewport) {
        UiScrollState state = node.scrollState();
        UiRect scrolled = scrolledViewport(node, viewport, state);
        layoutContainerChildren(node, scrolled);
        boolean changed = updateScrollMetrics(node, viewport, scrolled);
        if (node.descriptor() instanceof UiTreeState tree) {
            changed |= tree.revealSelection(UiTreeView.ROW_HEIGHT, node.modifier().gap());
        }
        if (changed) {
            scrolled = scrolledViewport(node, viewport, state);
            layoutContainerChildren(node, scrolled);
            updateScrollMetrics(node, viewport, scrolled);
        }
    }

    private void layoutVirtualList(UiNode node, UiRect viewport) {
        UiVirtualListModel model = (UiVirtualListModel)node.descriptor();
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            model.measuredHeight(model.firstComposed + i,
                    measurement.preferredSize(children.get(i), viewport.width(), Float.MAX_VALUE).height());
        }
        if (model.updateEstimate(children.size())) root.requestCompose();
        if (model.updateMetrics(viewport.width(), viewport.height())) root.requestCompose();
        if (children.size() != model.endComposed() - model.firstComposed) root.requestCompose();
        float y = viewport.y() + model.top(model.firstComposed) - model.scroll.y();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            float height = model.height(model.firstComposed + i);
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT,
                    viewport.x(), y, viewport.width(), height), false, true);
            y += height;
        }
    }

    private UiRect scrolledViewport(UiNode node, UiRect viewport, UiScrollState state) {
        return node.rendererRect(RECT_LAYOUT_SCROLLED,
                viewport.x() - state.x(), viewport.y() - state.y(), viewport.width(), viewport.height());
    }

    private boolean updateScrollMetrics(UiNode node, UiRect viewport, UiRect scrolled) {
        float contentRight = scrolled.right();
        float contentBottom = scrolled.bottom();
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!UiMeasurement.isLayoutChild(child)) {
                continue;
            }
            UiRect childBounds = child.bounds();
            contentRight = Math.max(contentRight, childBounds.right());
            contentBottom = Math.max(contentBottom, childBounds.bottom());
        }
        // Comparing edges first avoids a phantom scrollbar when (origin + size) - origin rounds up.
        float contentWidth = contentRight > scrolled.right() ? contentRight - scrolled.x() : viewport.width();
        float contentHeight = contentBottom > scrolled.bottom() ? contentBottom - scrolled.y() : viewport.height();
        return node.scrollState().updateMetrics(viewport.width(), viewport.height(), contentWidth, contentHeight);
    }

    private void layoutColumn(UiNode node, UiRect inner) {
        ArrayView<UiNode> children = node.children();
        int childCount = layoutChildCount(children);
        float gap = node.modifier().gap();
        float availableHeight = Math.max(0.0f, inner.height() - gap * Math.max(0, childCount - 1));
        boolean allowOverflow = node.type() == UiNodeType.SCROLL;
        float fixedPreferred = 0.0f;
        float fixedMinimum = 0.0f;
        float weightedMinimum = 0.0f;
        float weight = 0.0f;
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!UiMeasurement.isLayoutChild(child)) {
                continue;
            }
            if (child.modifier().weight() > 0.0f) {
                weight += child.modifier().weight();
                weightedMinimum += measurement.minimumHeight(child);
            } else if (child.modifier().isFillHeight()) {
                weight += 1.0f;
                weightedMinimum += measurement.minimumHeight(child);
            } else {
                fixedPreferred += measurement.preferredSize(child, inner.width(), availableHeight).height();
                fixedMinimum += measurement.minimumHeight(child);
            }
        }
        float minimumTotal = fixedMinimum + weightedMinimum;
        float minimumScale = minimumTotal > 0.0f
                ? Math.min(1.0f, availableHeight / minimumTotal)
                : 1.0f;
        float fixedAllocated = fixedPreferred;
        if (!allowOverflow && minimumScale >= 1.0f && fixedPreferred > fixedMinimum) {
            float fixedRoom = Math.max(fixedMinimum, availableHeight - weightedMinimum);
            float fixedRatio = clamp((fixedRoom - fixedMinimum) / (fixedPreferred - fixedMinimum), 0.0f, 1.0f);
            fixedAllocated = fixedMinimum + (fixedPreferred - fixedMinimum) * fixedRatio;
        } else if (!allowOverflow && minimumScale < 1.0f) {
            fixedAllocated = fixedMinimum * minimumScale;
        }
        float weightedAllocated = allowOverflow
                ? Math.max(0.0f, availableHeight - fixedPreferred)
                : Math.max(0.0f, availableHeight - fixedAllocated);
        float y = inner.y();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!UiMeasurement.isLayoutChild(child)) {
                continue;
            }
            float heightValue;
            float childWeight = child.modifier().weight() > 0.0f
                    ? child.modifier().weight()
                    : child.modifier().isFillHeight() ? 1.0f : 0.0f;
            if (childWeight > 0.0f && weight > 0.0f) {
                if (allowOverflow) {
                    heightValue = weightedAllocated * childWeight / weight;
                } else if (minimumScale < 1.0f) {
                    heightValue = measurement.minimumHeight(child) * minimumScale;
                } else {
                    float minimum = measurement.minimumHeight(child);
                    float extra = Math.max(0.0f, weightedAllocated - weightedMinimum);
                    heightValue = minimum + extra * childWeight / weight;
                }
            } else {
                float preferred = measurement.preferredSize(child, inner.width(), availableHeight).height();
                if (allowOverflow) {
                    heightValue = preferred;
                } else if (minimumScale < 1.0f) {
                    heightValue = measurement.minimumHeight(child) * minimumScale;
                } else if (fixedPreferred > fixedMinimum) {
                    float ratio = (fixedAllocated - fixedMinimum) / (fixedPreferred - fixedMinimum);
                    heightValue = measurement.minimumHeight(child)
                            + Math.max(0.0f, preferred - measurement.minimumHeight(child)) * ratio;
                } else {
                    heightValue = measurement.minimumHeight(child);
                }
            }
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT,
                    inner.x(), y, inner.width(), heightValue), allowOverflow, allowOverflow);
            y += heightValue + gap;
        }
    }

    private void layoutRow(UiNode node, UiRect inner) {
        ArrayView<UiNode> children = node.children();
        int childCount = layoutChildCount(children);
        float gap = node.modifier().gap();
        float availableWidth = Math.max(0.0f, inner.width() - gap * Math.max(0, childCount - 1));
        float fixedPreferred = 0.0f;
        float fixedMinimum = 0.0f;
        float weightedMinimum = 0.0f;
        float weight = 0.0f;
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!UiMeasurement.isLayoutChild(child)) {
                continue;
            }
            if (child.modifier().weight() > 0.0f) {
                weight += child.modifier().weight();
                weightedMinimum += measurement.minimumWidth(child);
            } else if (child.modifier().isFillWidth()) {
                weight += 1.0f;
                weightedMinimum += measurement.minimumWidth(child);
            } else {
                fixedPreferred += measurement.preferredSize(child, availableWidth, inner.height()).width();
                fixedMinimum += measurement.minimumWidth(child);
            }
        }
        float minimumTotal = fixedMinimum + weightedMinimum;
        float minimumScale = minimumTotal > 0.0f
                ? Math.min(1.0f, availableWidth / minimumTotal)
                : 1.0f;
        float fixedAllocated = fixedPreferred;
        if (minimumScale >= 1.0f && fixedPreferred > fixedMinimum) {
            float fixedRoom = Math.max(fixedMinimum, availableWidth - weightedMinimum);
            float fixedRatio = clamp((fixedRoom - fixedMinimum) / (fixedPreferred - fixedMinimum), 0.0f, 1.0f);
            fixedAllocated = fixedMinimum + (fixedPreferred - fixedMinimum) * fixedRatio;
        } else if (minimumScale < 1.0f) {
            fixedAllocated = fixedMinimum * minimumScale;
        }
        float weightedAllocated = Math.max(0.0f, availableWidth - fixedAllocated);
        float x = inner.x();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!UiMeasurement.isLayoutChild(child)) {
                continue;
            }
            UiSize preferred = measurement.preferredSize(child, availableWidth, inner.height());
            float widthValue;
            float childWeight = child.modifier().weight() > 0.0f
                    ? child.modifier().weight()
                    : child.modifier().isFillWidth() ? 1.0f : 0.0f;
            if (childWeight > 0.0f && weight > 0.0f) {
                if (minimumScale < 1.0f) {
                    widthValue = measurement.minimumWidth(child) * minimumScale;
                } else {
                    float minimum = measurement.minimumWidth(child);
                    float extra = Math.max(0.0f, weightedAllocated - weightedMinimum);
                    widthValue = minimum + extra * childWeight / weight;
                }
            } else {
                if (minimumScale < 1.0f) {
                    widthValue = measurement.minimumWidth(child) * minimumScale;
                } else if (fixedPreferred > fixedMinimum) {
                    float ratio = (fixedAllocated - fixedMinimum) / (fixedPreferred - fixedMinimum);
                    widthValue = measurement.minimumWidth(child)
                            + Math.max(0.0f, preferred.width() - measurement.minimumWidth(child)) * ratio;
                } else {
                    widthValue = measurement.minimumWidth(child);
                }
            }
            UiModifier childModifier = child.modifier();
            float heightValue = chooseDimension(childModifier.height(), childModifier.isFillHeight(),
                    preferred.height(), inner.height(), measurement.minimumHeight(child), childModifier.maxHeight(), false);
            float y = inner.y() + Math.max(0.0f, inner.height() - heightValue) * 0.5f;
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT, x, y, widthValue, heightValue));
            x += widthValue + gap;
        }
    }

    private void layoutGrid(UiNode node, UiRect inner) {
        ArrayView<UiNode> children = node.children();
        int columns = Math.max(1, node.intValue());
        float gap = node.modifier().gap();
        float cellWidth = Math.max(0.0f,
                (inner.width() - gap * Math.max(0, columns - 1)) / columns);
        float y = inner.y();
        float rowHeight = 0.0f;
        int layoutIndex = 0;
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!UiMeasurement.isLayoutChild(child)) {
                continue;
            }
            int column = layoutIndex % columns;
            if (column == 0 && layoutIndex > 0) {
                y += rowHeight + gap;
                rowHeight = 0.0f;
            }
            UiSize preferred = measurement.preferredSize(child, cellWidth, inner.height());
            float availableHeight = Math.max(0.0f, inner.bottom() - y);
            float childHeight = Math.min(preferred.height(), availableHeight);
            rowHeight = Math.max(rowHeight, childHeight);
            float x = inner.x() + column * (cellWidth + gap);
            layoutNode(child, child.rendererRect(RECT_LAYOUT_CHILD_INPUT, x, y, cellWidth, childHeight));
            layoutIndex++;
        }
    }

    private int layoutChildCount(ArrayView<UiNode> children) {
        int count = 0;
        for (int i = 0; i < children.size(); i++) {
            if (UiMeasurement.isLayoutChild(children.get(i))) {
                count++;
            }
        }
        return count;
    }

    private void layoutOverlayChildren(UiNode node, UiRect bounds) {
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (child.visible() && UiMeasurement.isOverlay(child)) {
                if (child.type() == UiNodeType.WINDOW) {
                    layoutWindow(child, bounds);
                } else {
                    child.bounds(bounds);
                    layoutChildren(child, bounds);
                }
            }
        }
    }

    private void layoutWindow(UiNode node, UiRect bounds) {
        if (!(node.descriptor() instanceof UiWindowModel)) {
            return;
        }
        UiRect area = visibleWindowArea(node, bounds);
        UiWindowModel model = (UiWindowModel) node.descriptor();
        UiWindowState state = model.state();
        root.ensureWindowZOrder(state);
        model.layoutArea(area);
        state.clamp(area);
        UiRect target = node.rendererRect(RECT_LAYOUT_WINDOW_TARGET,
                state.x(), state.y(), state.width(), state.height());
        UiRect actualBounds = animatedBounds(node, target);
        node.bounds(actualBounds);
        layoutChildren(node, actualBounds);
    }

    private UiRect visibleWindowArea(UiNode node, UiRect bounds) {
        UiNode rootNode = root.composedRoot();
        UiRect rootBounds = rootNode != null ? rootNode.bounds() : bounds;
        float x = Math.max(bounds.x(), rootBounds.x());
        float y = Math.max(bounds.y(), rootBounds.y());
        float right = Math.min(bounds.right(), rootBounds.right());
        float bottom = Math.min(bounds.bottom(), rootBounds.bottom());
        return node.rendererRect(RECT_LAYOUT_WINDOW_AREA, x, y, right - x, bottom - y);
    }

    private void layoutOverlay(UiNode node, UiRect inner) {
        UiTooltip tooltip = node.descriptor() instanceof UiTooltip ? (UiTooltip) node.descriptor() : null;
        UiRect tooltipAnchor = tooltip != null ? root.tooltipAnchorBounds(tooltip) : null;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!UiMeasurement.isLayoutChild(child)) {
                continue;
            }
            UiSize preferred = measurement.preferredSize(child, inner.width(), inner.height());
            float widthValue = chooseDimension(child.modifier().width(), child.modifier().isFillWidth(),
                    preferred.width(), inner.width(), measurement.minimumWidth(child), child.modifier().maxWidth(), false);
            float heightValue = chooseDimension(child.modifier().height(), child.modifier().isFillHeight(),
                    preferred.height(), inner.height(), measurement.minimumHeight(child), child.modifier().maxHeight(), false);
            float x;
            float y;
            if (tooltip != null) {
                if (tooltipAnchor == null) {
                    layoutChildren(child, child.bounds());
                    continue;
                }
                UiRect anchor = tooltipAnchor;
                x = clamp(anchor.x(), inner.x(), inner.right() - widthValue) + child.modifier().offsetX();
                float aboveY = anchor.y() - heightValue - 8.0f + child.modifier().offsetY();
                float belowY = anchor.bottom() + 8.0f + child.modifier().offsetY();
                y = belowY;
                if (y + heightValue > inner.bottom() && aboveY >= inner.y()) {
                    y = aboveY;
                }
                y = clamp(y, inner.y(), inner.bottom() - heightValue);
            } else if (node.descriptor() instanceof UiPopup popup && Float.isFinite(popup.anchorX())) {
                x = clamp(inner.x() + popup.anchorX(), inner.x(), Math.max(inner.x(), inner.right() - widthValue));
                y = clamp(inner.y() + popup.anchorY(), inner.y(), Math.max(inner.y(), inner.bottom() - heightValue));
            } else {
                x = alignOverlayX(inner, widthValue, overlayHorizontalAlign(node)) + child.modifier().offsetX();
                y = alignOverlayY(inner, heightValue, overlayVerticalAlign(node)) + child.modifier().offsetY();
            }
            UiRect target = child.rendererRect(RECT_LAYOUT_OVERLAY_TARGET, x, y, widthValue, heightValue);
            UiRect childBounds = animatedBounds(child, target);
            child.bounds(childBounds);
            layoutChildren(child, childBounds);
        }
    }

    private UiAlign overlayHorizontalAlign(UiNode node) {
        if (node.descriptor() instanceof UiPopup) {
            return ((UiPopup) node.descriptor()).horizontalAlign();
        }
        if (node.descriptor() instanceof UiTooltip) {
            return ((UiTooltip) node.descriptor()).align();
        }
        return UiAlign.CENTER;
    }

    private UiAlign overlayVerticalAlign(UiNode node) {
        if (node.descriptor() instanceof UiPopup) {
            return ((UiPopup) node.descriptor()).verticalAlign();
        }
        if (node.descriptor() instanceof UiTooltip) {
            return ((UiTooltip) node.descriptor()).align();
        }
        return UiAlign.CENTER;
    }

    private float alignOverlayX(UiRect area, float widthValue, UiAlign align) {
        if (align == UiAlign.START) {
            return area.x();
        }
        if (align == UiAlign.END) {
            return area.right() - widthValue;
        }
        return area.x() + (area.width() - widthValue) * 0.5f;
    }

    private float alignOverlayY(UiRect area, float heightValue, UiAlign align) {
        if (align == UiAlign.START) {
            return area.y();
        }
        if (align == UiAlign.END) {
            return area.bottom() - heightValue;
        }
        return area.y() + (area.height() - heightValue) * 0.5f;
    }

    private float chooseDimension(float explicit, boolean fill, float preferred, float available, float min, float max,
            boolean allowOverflow) {
        float value = !Float.isNaN(explicit) ? explicit : fill ? available : preferred;
        if (!Float.isNaN(min)) {
            value = Math.max(value, min);
        }
        if (!Float.isNaN(max)) {
            value = Math.min(value, max);
        }
        if (!allowOverflow) {
            value = Math.min(value, Math.max(0.0f, available));
        }
        return Math.max(0.0f, value);
    }

    private float alignX(UiRect area, float width, UiAlign align) {
        if (align == UiAlign.CENTER) {
            return area.x() + (area.width() - width) * 0.5f;
        }
        if (align == UiAlign.END) {
            return area.right() - width;
        }
        return area.x();
    }

    static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(value, maximum));
    }

}
