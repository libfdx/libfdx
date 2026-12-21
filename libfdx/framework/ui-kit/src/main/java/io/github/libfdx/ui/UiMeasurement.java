package io.github.libfdx.ui;

import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.graphics.g2d.asset.BitmapFontGlyph;
import io.github.libfdx.graphics.g2d.asset.BitmapFontLayout;
import io.github.libfdx.ui.layout.UiInsets;
import io.github.libfdx.ui.layout.UiRect;
import io.github.libfdx.ui.layout.UiSize;
import io.github.libfdx.ui.style.UiStyle;
import io.github.libfdx.ui.style.UiTextStyle;
import io.github.libfdx.ui.text.UiTextAreaOptions;

/** Preferred sizes and text metrics for one root. Node caches are valid for one layout pass. */
final class UiMeasurement {
    private static final float CHECKBOX_SIZE = 20.0f;
    private static final float CHECKBOX_LABEL_GAP = 8.0f;
    private static final float SWITCH_WIDTH = 48.0f;
    private static final float SWITCH_HEIGHT = 28.0f;
    private static final float RADIO_SIZE = 28.0f;
    static final float COLLAPSE_HEADER_HEIGHT = 44.0f;
    private static final int SIZE_PREFERRED_BASE = 0;
    private static final int SIZE_PREFERRED_RESULT = 1;
    private static final int SIZE_TEXT = 2;
    private static final int SIZE_TEXT_AREA = 3;
    private static final int SIZE_COLUMN = 4;
    private static final int SIZE_ROW = 5;
    private static final int SIZE_TABS = 6;

    private final UiRoot root;
    private int layoutPass;

    UiMeasurement(UiRoot root) {
        this.root = root;
    }

    void beginPass() {
        layoutPass++;
    }

    static boolean isLayoutChild(UiNode child) {
        return child != null && child.visible() && !isOverlay(child);
    }

    static boolean isOverlay(UiNode node) {
        return node.type() == UiNodeType.MODAL || node.type() == UiNodeType.POPUP || node.type() == UiNodeType.TOOLTIP
                || node.type() == UiNodeType.WINDOW;
    }

    UiSize preferredSize(UiNode node, float availableWidth, float availableHeight) {
        UiModifier modifier = node.modifier();
        if (!Float.isNaN(modifier.width())) {
            availableWidth = Math.min(availableWidth, modifier.width());
        }
        if (!Float.isNaN(modifier.maxWidth())) {
            availableWidth = Math.min(availableWidth, modifier.maxWidth());
        }
        UiSize cached = node.cachedPreferredSize(layoutPass, availableWidth, availableHeight);
        if (cached != null) {
            return cached;
        }
        if (!Float.isNaN(modifier.width()) && !Float.isNaN(modifier.height())) {
            UiSize explicit = node.layoutSize(SIZE_PREFERRED_RESULT,
                    Math.max(minimumWidth(node), modifier.width()),
                    Math.max(minimumHeight(node), modifier.height()));
            node.cachePreferredSize(layoutPass, availableWidth, availableHeight, explicit);
            return explicit;
        }
        UiInsets padding = root.effectivePadding(node);
        UiSize size;
        if (node.descriptor() instanceof UiVirtualListModel) {
            UiVirtualListModel model = (UiVirtualListModel)node.descriptor();
            size = node.layoutSize(SIZE_PREFERRED_BASE, availableWidth,
                    model.preferredHeight() + padding.vertical());
        } else if (UiRoot.isTextInput(node) && node.text() != null) {
            size = textSize(node, node.text(), padding, 0);
        } else if (node.type() == UiNodeType.TEXT) {
            size = textSize(node, node.text(), padding, availableWidth);
        } else if (node.type() == UiNodeType.BUTTON) {
            UiSize text = node.children().isEmpty()
                    ? textSize(node, node.text(), padding, availableWidth)
                    : preferredRowSize(node, availableWidth, availableHeight, padding);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    Math.max(72.0f, text.width() + 16.0f), Math.max(32.0f, text.height() + 6.0f));
        } else if (node.type() == UiNodeType.CHECKBOX) {
            if (!node.checkboxLabel()) {
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        CHECKBOX_SIZE + padding.horizontal(), CHECKBOX_SIZE + padding.vertical());
            } else {
                UiSize text = textSize(node, node.text(), padding, availableWidth);
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        text.width() + CHECKBOX_SIZE + CHECKBOX_LABEL_GAP,
                        Math.max(CHECKBOX_SIZE + padding.vertical(), text.height()));
            }
        } else if (node.type() == UiNodeType.SWITCH) {
            if (!node.checkboxLabel()) {
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        SWITCH_WIDTH + padding.horizontal(), SWITCH_HEIGHT + padding.vertical());
            } else {
                UiSize text = textSize(node, node.text(), padding, availableWidth);
                size = node.layoutSize(SIZE_PREFERRED_BASE,
                        text.width() + SWITCH_WIDTH + CHECKBOX_LABEL_GAP,
                        Math.max(SWITCH_HEIGHT + padding.vertical(), text.height()));
            }
        } else if (node.type() == UiNodeType.RADIO_BUTTON) {
            UiSize text = textSize(node, node.text(), padding, availableWidth);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    node.checkboxLabel()
                            ? text.width() + RADIO_SIZE + CHECKBOX_LABEL_GAP
                            : RADIO_SIZE + padding.horizontal(),
                    Math.max(RADIO_SIZE + padding.vertical(), text.height()));
        } else if (node.type() == UiNodeType.JOYSTICK) {
            UiSize base = UiJoystickStyle.of(node).base;
            size = base != null ? base : node.layoutSize(SIZE_PREFERRED_BASE, 112, 112);
        } else if (node.type() == UiNodeType.SLIDER) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    160.0f + padding.horizontal(), 24.0f + padding.vertical());
        } else if (node.type() == UiNodeType.PROGRESS_BAR) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    160.0f + padding.horizontal(), 16.0f + padding.vertical());
        } else if (node.type() == UiNodeType.LOADING_BAR) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    160.0f + padding.horizontal(), 12.0f + padding.vertical());
        } else if (node.type() == UiNodeType.LOADING_SPINNER) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    28.0f + padding.horizontal(), 28.0f + padding.vertical());
        } else if (node.type() == UiNodeType.DIVIDER) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    64.0f + padding.horizontal(), 1.0f + padding.vertical());
        } else if (node.type() == UiNodeType.COLLAPSE_BAR) {
            UiSize text = textSize(node, node.text(), padding, availableWidth);
            UiSize content = preferredColumnSize(node, availableWidth, availableHeight, padding);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    Math.max(text.width() + 56.0f, content.width()),
                    COLLAPSE_HEADER_HEIGHT + content.height());
        } else if (node.type() == UiNodeType.TABS) {
            size = tabsSize(node, padding);
        } else if (node.type() == UiNodeType.TEXT_FIELD) {
            UiSize text = textSize(node, nodeTextValue(node), padding, availableWidth);
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    Math.max(180.0f + padding.horizontal(), text.width() + 12.0f),
                    Math.max(28.0f, text.height() + 2.0f));
        } else if (node.type() == UiNodeType.TEXT_AREA) {
            size = textAreaSize(node, padding, availableWidth);
        } else if (node.type() == UiNodeType.IMAGE && node.image() != null) {
            size = node.layoutSize(SIZE_PREFERRED_BASE,
                    node.image().width() + padding.horizontal(), node.image().height() + padding.vertical());
        } else if (node.type() == UiNodeType.CUSTOM && node.customContext() != null
                && node.customContext().measureFunction() != null) {
            size = node.customContext().measureFunction().measure(
                    node.layoutConstraints(0.0f, 0.0f, availableWidth, availableHeight));
        } else if (node.children().isEmpty()) {
            size = node.layoutSize(SIZE_PREFERRED_BASE, padding.horizontal(), padding.vertical());
        } else if (node.type() == UiNodeType.ROW) {
            size = preferredRowSize(node, availableWidth, availableHeight, padding);
        } else if (node.type() == UiNodeType.GRID) {
            size = preferredGridSize(node, availableWidth, availableHeight, padding);
        } else {
            size = preferredColumnSize(node, availableWidth, availableHeight, padding);
        }
        UiSize result = applyExplicitPreferredSize(node, modifier, size);
        node.cachePreferredSize(layoutPass, availableWidth, availableHeight, result);
        return result;
    }

    private UiSize applyExplicitPreferredSize(UiNode node, UiModifier modifier, UiSize size) {
        float widthValue = !Float.isNaN(modifier.width()) ? modifier.width() : size.width();
        float heightValue = !Float.isNaN(modifier.height()) ? modifier.height() : size.height();
        return node.layoutSize(SIZE_PREFERRED_RESULT,
                Math.max(minimumWidth(node), widthValue),
                Math.max(minimumHeight(node), heightValue));
    }

    static boolean isColumnContainer(UiNodeType type) {
        return type == UiNodeType.COLUMN
                || type == UiNodeType.ROOT
                || type == UiNodeType.PANEL
                || type == UiNodeType.SCROLL
                || type == UiNodeType.ITEM
                || type == UiNodeType.ANIMATED_VISIBILITY
                || type == UiNodeType.COLLAPSE_BAR
                || type == UiNodeType.WINDOW
                || type == UiNodeType.MODAL
                || type == UiNodeType.POPUP
                || type == UiNodeType.TOOLTIP;
    }

    private UiSize preferredColumnSize(UiNode node, float availableWidth, float availableHeight, UiInsets padding) {
        availableWidth = Math.max(0.0f, availableWidth - padding.horizontal());
        availableHeight = Math.max(0.0f, availableHeight - padding.vertical());
        float widthValue = padding.horizontal();
        float heightValue = padding.vertical();
        float gap = node.modifier().gap();
        int count = 0;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize childSize = preferredSize(child, availableWidth, availableHeight);
            widthValue = Math.max(widthValue, childSize.width() + padding.horizontal());
            heightValue += childSize.height();
            count++;
        }
        heightValue += gap * Math.max(0, count - 1);
        return node.layoutSize(SIZE_COLUMN, widthValue, heightValue);
    }

    private UiSize preferredRowSize(UiNode node, float availableWidth, float availableHeight, UiInsets padding) {
        availableWidth = Math.max(0.0f, availableWidth - padding.horizontal());
        availableHeight = Math.max(0.0f, availableHeight - padding.vertical());
        float widthValue = padding.horizontal();
        float heightValue = padding.vertical();
        float gap = node.modifier().gap();
        int count = 0;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize childSize = preferredSize(child, availableWidth, availableHeight);
            widthValue += childSize.width();
            heightValue = Math.max(heightValue, childSize.height() + padding.vertical());
            count++;
        }
        widthValue += gap * Math.max(0, count - 1);
        return node.layoutSize(SIZE_ROW, widthValue, heightValue);
    }

    private UiSize preferredGridSize(UiNode node, float availableWidth, float availableHeight, UiInsets padding) {
        int columns = Math.max(1, node.intValue());
        float gap = node.modifier().gap();
        float innerAvailableWidth = Math.max(0.0f, availableWidth - padding.horizontal());
        float cellAvailableWidth = Math.max(0.0f,
                (innerAvailableWidth - gap * Math.max(0, columns - 1)) / columns);
        float maxCellWidth = 0.0f;
        float rowHeight = 0.0f;
        float rowsHeight = 0.0f;
        int count = 0;
        ArrayView<UiNode> children = node.children();
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            if (!isLayoutChild(child)) {
                continue;
            }
            UiSize childSize = preferredSize(child, cellAvailableWidth, availableHeight);
            maxCellWidth = Math.max(maxCellWidth, childSize.width());
            rowHeight = Math.max(rowHeight, childSize.height());
            count++;
            if (count % columns == 0) {
                rowsHeight += rowHeight;
                rowHeight = 0.0f;
            }
        }
        if (count % columns != 0) {
            rowsHeight += rowHeight;
        }
        int rows = count == 0 ? 0 : (count + columns - 1) / columns;
        int usedColumns = Math.min(columns, count);
        float widthValue = padding.horizontal() + maxCellWidth * usedColumns
                + gap * Math.max(0, usedColumns - 1);
        float heightValue = padding.vertical() + rowsHeight + gap * Math.max(0, rows - 1);
        return node.layoutSize(SIZE_COLUMN, widthValue, heightValue);
    }

    private UiSize textSize(UiNode node, String text, UiInsets padding, float availableWidth) {
        int fallbackLength = text != null ? text.codePointCount(0, text.length()) : 0;
        UiTextStyle textStyle = root.textStyleFor(node);
        float maxWidth = textStyle.wrap() || textStyle.ellipsis()
                ? Math.max(0.0f, availableWidth - padding.horizontal()) : 0.0f;
        BitmapFontLayout layout = root.textLayout(text, textStyle, maxWidth);
        node.cacheTextLayout(layoutPass, text, textStyle, maxWidth, layout);
        if (layout != null) {
            // Keep the width that produced wrapped lines. Shrinking to the longest
            // trimmed line can change the word breaks when the renderer lays it out again.
            float textWidth = textStyle.wrap() && maxWidth > 0.0f && layout.lines().size() > 1
                    ? maxWidth : (float)Math.ceil(layout.width());
            return node.layoutSize(SIZE_TEXT,
                    textWidth + padding.horizontal(), layout.height() + padding.vertical());
        }
        return node.layoutSize(SIZE_TEXT,
                fallbackLength * 8.0f + padding.horizontal(), 20.0f + padding.vertical());
    }

    private UiSize textAreaSize(UiNode node, UiInsets padding, float availableWidth) {
        UiTextFieldModel model = UiRoot.textModel(node);
        UiTextAreaOptions options = model != null ? model.textAreaOptions() : UiTextAreaOptions.defaults();
        UiSize text = textSize(node, nodeTextValue(node), padding, Math.max(0.0f, availableWidth - padding.horizontal()));
        float height = Math.max(options.minHeight(), text.height() + 2.0f);
        if (options.autoGrow() && !Float.isNaN(options.maxHeight())) {
            height = Math.min(height, options.maxHeight());
        } else if (!options.autoGrow()) {
            height = options.minHeight();
        }
        return node.layoutSize(SIZE_TEXT_AREA,
                Math.max(220.0f + padding.horizontal(), Math.min(availableWidth, text.width() + 12.0f)), height);
    }

    private UiSize tabsSize(UiNode node, UiInsets padding) {
        UiTabsModel model = root.tabsModel(node);
        int count = model != null ? model.count() : 0;
        UiTextStyle style = root.textStyleFor(node);
        float width = padding.horizontal();
        float height = Math.max(32.0f, textLineHeight(style) + 12.0f) + padding.vertical();
        for (int i = 0; i < count; i++) {
            width += Math.max(68.0f, textWidth(model.label(i), style) + 28.0f);
        }
        return node.layoutSize(SIZE_TABS, width, height);
    }

    void updateTextAreaMetrics(UiNode node) {
        if (node == null || node.type() != UiNodeType.TEXT_AREA || !(node.descriptor() instanceof UiTextFieldModel)) {
            return;
        }
        UiTextFieldModel model = (UiTextFieldModel) node.descriptor();
        UiScrollState state = model.scrollState();
        if (state == null) {
            return;
        }
        UiRect viewport = root.textInputBounds(node);
        UiTextStyle style = root.textStyleFor(node);
        float lineHeight = textLineHeight(style);
        String value = model.value();
        int lineCount = textLineCount(value);
        float contentHeight = Math.max(viewport.height(), lineCount * lineHeight);
        float contentWidth = Math.max(viewport.width(), maxTextLineWidth(value, style));
        state.updateMetrics(viewport.width(), viewport.height(), contentWidth, contentHeight);
    }

    private String nodeTextValue(UiNode node) {
        if (UiRoot.isTextInput(node) && node.descriptor() instanceof UiTextFieldModel) {
            return ((UiTextFieldModel) node.descriptor()).value();
        }
        return node.text();
    }

    float minimumWidth(UiNode node) {
        float modifierMinimum = node != null ? node.modifier().minWidth() : Float.NaN;
        UiStyle style = node != null ? root.styleFor(node) : null;
        float styleMinimum = style != null ? style.minimumSize().width() : 0.0f;
        return Math.max(styleMinimum, Float.isNaN(modifierMinimum) ? 0.0f : modifierMinimum);
    }

    float minimumHeight(UiNode node) {
        float modifierMinimum = node != null ? node.modifier().minHeight() : Float.NaN;
        UiStyle style = node != null ? root.styleFor(node) : null;
        float styleMinimum = style != null ? style.minimumSize().height() : 0.0f;
        return Math.max(styleMinimum, Float.isNaN(modifierMinimum) ? 0.0f : modifierMinimum);
    }

    BitmapFontLayout textLayout(UiNode node, String text, UiTextStyle style, float maxWidth) {
        if (node == null) {
            return root.textLayout(text, style, maxWidth);
        }
        BitmapFontLayout cached = node.cachedTextLayout(layoutPass, text, style, maxWidth);
        if (cached != null) {
            return cached;
        }
        BitmapFontLayout layout = root.textLayout(text, style, maxWidth);
        node.cacheTextLayout(layoutPass, text, style, maxWidth, layout);
        return layout;
    }

    float textLineHeight(UiTextStyle style) {
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        BitmapFontLayout layout = root.textLayout("M", actual, 0.0f);
        if (layout != null) {
            return Math.max(actual.lineHeight(), layout.lineHeight());
        }
        return Math.max(10.0f, actual.lineHeight());
    }

    int textLineCount(String value) {
        String text = value != null ? value : "";
        int count = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }

    private float maxTextLineWidth(String value, UiTextStyle style) {
        String text = value != null ? value : "";
        float width = 0.0f;
        int start = 0;
        for (int i = 0; i <= text.length(); i++) {
            if (i == text.length() || text.charAt(i) == '\n') {
                width = Math.max(width, textWidth(text, start, i, style));
                start = i + 1;
            }
        }
        return width;
    }

    float textWidth(String text, UiTextStyle style) {
        return textWidth(text, 0, text != null ? text.length() : 0, style);
    }

    float textWidth(String text, int start, int end, UiTextStyle style) {
        UiTextStyle actual = style != null ? style : UiTextStyle.text();
        int safeStart = text != null ? Math.max(0, Math.min(start, text.length())) : 0;
        int safeEnd = text != null ? Math.max(safeStart, Math.min(end, text.length())) : 0;
        BitmapFont font = root.textFont(actual);
        if (font != null) {
            float scale = font.scale(actual.size());
            float width = 0.0f;
            int previous = -1;
            for (int i = safeStart; i < safeEnd;) {
                int codePoint = text.codePointAt(i);
                BitmapFontGlyph glyph = font.glyph(codePoint);
                if (glyph == null) {
                    width += actual.size() * 0.5f;
                    previous = -1;
                    i += Character.charCount(codePoint);
                    continue;
                }
                if (previous >= 0) {
                    width += font.kerning(previous, codePoint) * scale;
                }
                width += glyph.xAdvance() * scale;
                previous = codePoint;
                i += Character.charCount(codePoint);
            }
            return width;
        }
        return text.codePointCount(safeStart, safeEnd) * 8.0f;
    }

}
