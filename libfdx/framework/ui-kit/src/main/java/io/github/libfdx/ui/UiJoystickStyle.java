package io.github.libfdx.ui;

import io.github.libfdx.ui.layout.UiRect;
import io.github.libfdx.ui.layout.UiSize;
import io.github.libfdx.ui.style.UiDrawable;
import io.github.libfdx.ui.style.UiStyle;
import java.util.Objects;

/**
 * Immutable artwork and geometry for {@link UiScope#joystick(UiModifier, UiJoystickState, UiJoystickStyle)}.
 * Drawables are borrowed. Keep their textures alive while the control is in use.
 * The modifier sizes the activation area independently of the artwork.
 */
public final class UiJoystickStyle {
    static final UiJoystickStyle DEFAULT = new UiJoystickStyle(null, null, null, null,
            UiShape.circle(), null, null);
    final UiStyle skin;
    final UiDrawable markers;
    final UiSize base;
    private final UiSize handle;
    private final UiShape handleShape;
    private final UiShape baseShape;
    private final UiShape hitShape;

    private UiJoystickStyle(UiStyle skin, UiDrawable markers, UiSize base, UiSize handle,
            UiShape handleShape, UiShape baseShape, UiShape hitShape) {
        this.skin = skin;
        this.markers = markers;
        this.base = base;
        this.handle = handle;
        this.handleShape = handleShape;
        this.baseShape = baseShape;
        this.hitShape = hitShape;
    }

    /** Uses the idle pair for all states until overridden. Use UiDrawable.none() for transparent parts. */
    public static UiJoystickStyle create(UiDrawable base, UiDrawable handle) {
        return DEFAULT.skin(pair(base, handle));
    }

    private static UiStyle pair(UiDrawable base, UiDrawable handle) {
        return UiStyle.style().background(base).thumb(handle);
    }

    private UiJoystickStyle skin(UiStyle value) {
        return new UiJoystickStyle(value, markers, base, handle, handleShape, baseShape, hitShape);
    }

    /** Sets the pair displayed while held, including inside the dead zone. */
    public UiJoystickStyle pressed(UiDrawable base, UiDrawable handle) {
        return skin(skin.pressed(pair(base, handle)));
    }

    /** Sets the pair displayed when the widget's modifier disables input. */
    public UiJoystickStyle disabled(UiDrawable base, UiDrawable handle) {
        return skin(skin.disabled(pair(base, handle)));
    }

    /** Optional four direction marks shared across states. Omitted by default. */
    public UiJoystickStyle markers(UiDrawable drawable) {
        return new UiJoystickStyle(skin, drawable, base, handle, handleShape, baseShape, hitShape);
    }

    /** Base dimensions in UI units. Defaults to the shorter side of the activation area. */
    public UiJoystickStyle baseSize(float width, float height) {
        return new UiJoystickStyle(skin, markers, size(width, height), handle, handleShape, baseShape, hitShape);
    }

    /** Handle dimensions in UI units. Defaults to 36% of the shorter side of the base. */
    public UiJoystickStyle handleSize(float width, float height) {
        return new UiJoystickStyle(skin, markers, base, size(width, height), handleShape, baseShape, hitShape);
    }

    private static UiSize size(float width, float height) {
        if (!(width > 0 && height > 0 && Float.isFinite(width) && Float.isFinite(height)))
            throw new IllegalArgumentException("Joystick dimensions must be finite and positive");
        return new UiSize(width, height);
    }

    /** Sets clipping independently for each image. Use rectangles to preserve the full texture. */
    public UiJoystickStyle shapes(UiShape baseShape, UiShape handleShape) {
        return new UiJoystickStyle(skin, markers, base, handle, Objects.requireNonNull(handleShape),
                Objects.requireNonNull(baseShape), hitShape);
    }

    /** Overrides the initial hit shape within the modifier bounds. Captured drags can leave this area. */
    public UiJoystickStyle hitShape(UiShape shape) {
        return new UiJoystickStyle(skin, markers, base, handle, handleShape, baseShape, Objects.requireNonNull(shape));
    }

    static UiJoystickStyle of(UiNode node) {
        return node.value() instanceof UiJoystickStyle style ? style : DEFAULT;
    }

    UiShape baseShape(UiJoystickConfig config) {
        if (baseShape != null) return baseShape;
        return config.gate == UiJoystickConfig.Gate.SQUARE ? UiShape.rectangle() : UiShape.circle();
    }

    UiShape hitShape(UiJoystickConfig config) {
        if (hitShape != null) return hitShape;
        return config.mode == UiJoystickConfig.Mode.FIXED ? baseShape(config) : UiShape.rectangle();
    }

    UiShape handleShape() {
        return handleShape;
    }

    float baseWidth(UiRect area) {
        return base != null ? base.width() : Math.min(area.width(), area.height());
    }

    float baseHeight(UiRect area) {
        return base != null ? base.height() : Math.min(area.width(), area.height());
    }

    float handleWidth(UiRect area) {
        return handle != null ? handle.width() : Math.min(baseWidth(area), baseHeight(area)) * 0.36f;
    }

    float handleHeight(UiRect area) {
        return handle != null ? handle.height() : handleWidth(area);
    }

    float travel(UiRect area, UiJoystickConfig config) {
        if (config.travel > 0) return config.travel;
        return Math.max(0, Math.min(baseWidth(area) - handleWidth(area), baseHeight(area) - handleHeight(area)) * 0.5f);
    }

}
