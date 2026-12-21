package io.github.libfdx.ui;

import io.github.libfdx.ui.layout.UiRect;
import java.util.Objects;

/**
 * Application-owned stick. Use one per widget on the UI thread. The first pointer owns the
 * gesture until release, even outside the activation area. Each axis ranges from -1 to 1.
 * Positive X points right and positive Y points up. Only square gates can exceed unit length.
 */
public final class UiJoystickState {
    final UiJoystickConfig config;
    private final UiFloatAnimatable extension = new UiFloatAnimatable(0);
    private boolean down;
    private float x, y;
    private float originX, originY;
    private float handleX, handleY;

    /** Uses the default fixed circular stick. */
    public UiJoystickState() {
        this(UiJoystickConfig.defaults());
    }

    /** Sets a radial dead zone as a fraction of travel in [0, 1). */
    public UiJoystickState(float deadZone) {
        this(UiJoystickConfig.defaults().deadZone(deadZone));
    }

    /** Creates independent gesture state using a shared immutable configuration. */
    public UiJoystickState(UiJoystickConfig config) {
        this.config = Objects.requireNonNull(config);
    }

    /** True while a pointer holds the stick, including inside the dead zone. */
    public boolean down() {
        return down;
    }

    /** Horizontal gameplay input. Always zero after release. */
    public float x() {
        return x;
    }

    /** Vertical gameplay input. Always zero after release. */
    public float y() {
        return y;
    }

    /** Visual base displacement from the activation area center in UI units, positive to the right. */
    public float baseOffsetX() {
        return originX * extension.get();
    }

    /** Visual base displacement in UI units, positive down. */
    public float baseOffsetY() {
        return originY * extension.get();
    }

    /** Visual handle displacement from the base in UI units, positive to the right. */
    public float handleOffsetX() {
        return handleX * extension.get();
    }

    /** Visual handle displacement from the base in UI units, positive down. */
    public float handleOffsetY() {
        return handleY * extension.get();
    }

    void move(UiNode node, float px, float py) {
        UiRect bounds = node.bounds();
        float relativeX = px - (bounds.x() + bounds.width() * 0.5f);
        float relativeY = py - (bounds.y() + bounds.height() * 0.5f);
        if (!down) {
            down = true;
            extension.snapTo(1);
            boolean fixed = config.mode == UiJoystickConfig.Mode.FIXED;
            originX = fixed ? 0 : relativeX;
            originY = fixed ? 0 : relativeY;
        }
        float dx = relativeX - originX;
        float dy = relativeY - originY;
        float travel = UiJoystickStyle.of(node).travel(bounds, config);
        float distance = config.gate == UiJoystickConfig.Gate.SQUARE
                ? Math.max(Math.abs(dx), Math.abs(dy)) : (float) Math.sqrt(dx * dx + dy * dy);
        if (travel <= 0 || !Float.isFinite(distance) || distance == 0) {
            x = y = handleX = handleY = 0;
            return;
        }
        float ux = dx / distance, uy = dy / distance;
        // Follow the raw drag before snapping. Otherwise a diagonal drag walks the base sideways.
        if (config.mode == UiJoystickConfig.Mode.DYNAMIC && distance > travel) {
            originX = relativeX - ux * travel;
            originY = relativeY - uy * travel;
        }
        if (config.gate == UiJoystickConfig.Gate.FOUR_WAY || config.gate == UiJoystickConfig.Gate.EIGHT_WAY) {
            float ax = Math.abs(dx), ay = Math.abs(dy);
            // tan(22.5 degrees) separates the cardinal and diagonal sectors.
            if (config.gate == UiJoystickConfig.Gate.EIGHT_WAY && Math.min(ax, ay) >= Math.max(ax, ay) * 0.41421356f) {
                ux = Math.signum(dx) * 0.70710678f;
                uy = Math.signum(dy) * 0.70710678f;
            } else {
                ux = ax >= ay ? Math.signum(dx) : 0;
                uy = ay > ax ? Math.signum(dy) : 0;
            }
        }
        float displacement = Math.min(travel, distance);
        handleX = ux * displacement;
        handleY = uy * displacement;
        float strength = Math.max(0, (displacement / travel - config.deadZone) / (1 - config.deadZone));
        if (config.exponent != 1) strength = (float) Math.pow(strength, config.exponent);
        strength = Math.min(1, strength * config.sensitivity);
        x = strength == 0 ? 0 : ux * strength;
        y = strength == 0 ? 0 : -uy * strength;
    }

    void release(boolean animate) {
        down = false;
        x = y = 0;
        if (animate && config.spring.durationMillis() > 0) extension.animateTo(0, config.spring);
        else extension.snapTo(0);
    }

    void update(float delta) {
        extension.update(delta);
    }

}
