package io.github.libfdx.ui.text;

/**
 * Stores option values for an ui text area.
 *
 * @author xpenatan
 */
public final class UiTextAreaOptions {
    private static final UiTextAreaOptions DEFAULTS = new UiTextAreaOptions(false, false, false, 96.0f, Float.NaN);

    private final boolean autoGrow;
    private final boolean readOnly;
    private final boolean selectAllOnTripleClick;
    private final float minHeight;
    private final float maxHeight;

    private UiTextAreaOptions(boolean autoGrow, boolean readOnly, boolean selectAllOnTripleClick,
            float minHeight, float maxHeight) {
        this.autoGrow = autoGrow;
        this.readOnly = readOnly;
        this.selectAllOnTripleClick = selectAllOnTripleClick;
        this.minHeight = minHeight > 0.0f ? minHeight : 96.0f;
        this.maxHeight = maxHeight > 0.0f ? maxHeight : Float.NaN;
    }

    /**
     * Creates an UI text area options.
     *
     * @return a new UI text area options
     */
    public static UiTextAreaOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Sets the auto grow and returns this UI text area options.
     *
     * @param autoGrow the auto grow
     * @return this UI text area options for chaining
     */
    public UiTextAreaOptions autoGrow(boolean autoGrow) {
        return new UiTextAreaOptions(autoGrow, readOnly, selectAllOnTripleClick, minHeight, maxHeight);
    }

    /**
     * Sets whether the text area is read only and returns these options.
     *
     * <p>Read-only text areas remain scrollable and selectable for copying, but
     * do not open a platform editor, accept text changes, or render an insertion
     * caret.</p>
     *
     * @param readOnly whether editing is disabled
     * @return these UI text area options for chaining
     */
    public UiTextAreaOptions readOnly(boolean readOnly) {
        return new UiTextAreaOptions(autoGrow, readOnly, selectAllOnTripleClick, minHeight, maxHeight);
    }

    /**
     * Chooses whether a primary triple-click or touch triple-tap selects the entire text.
     *
     * @param selectAllOnTripleClick true to enable whole-text selection on the third click or tap
     * @return the updated options
     */
    public UiTextAreaOptions selectAllOnTripleClick(boolean selectAllOnTripleClick) {
        return new UiTextAreaOptions(autoGrow, readOnly, selectAllOnTripleClick, minHeight, maxHeight);
    }

    /** Returns whether a triple-click or triple-tap selects the full contents. */
    public boolean selectAllOnTripleClick() {
        return selectAllOnTripleClick;
    }

    /**
     * Sets the min height and returns this UI text area options.
     *
     * @param minHeight the min height
     * @return this UI text area options for chaining
     */
    public UiTextAreaOptions minHeight(float minHeight) {
        return new UiTextAreaOptions(autoGrow, readOnly, selectAllOnTripleClick, minHeight, maxHeight);
    }

    /**
     * Sets the max height and returns this UI text area options.
     *
     * @param maxHeight the max height
     * @return this UI text area options for chaining
     */
    public UiTextAreaOptions maxHeight(float maxHeight) {
        return new UiTextAreaOptions(autoGrow, readOnly, selectAllOnTripleClick, minHeight, maxHeight);
    }

    /**
     * Returns the auto grow.
     *
     * @return true if auto grow succeeds or is active; false otherwise
     */
    public boolean autoGrow() {
        return autoGrow;
    }

    /**
     * Returns whether the text area is read only.
     *
     * @return true when editing is disabled; false otherwise
     */
    public boolean readOnly() {
        return readOnly;
    }

    /**
     * Returns the min height.
     *
     * @return the min height
     */
    public float minHeight() {
        return minHeight;
    }

    /**
     * Returns the max height.
     *
     * @return the max height
     */
    public float maxHeight() {
        return maxHeight;
    }
}
