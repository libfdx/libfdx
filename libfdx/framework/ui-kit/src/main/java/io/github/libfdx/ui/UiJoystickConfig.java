package io.github.libfdx.ui;

import io.github.libfdx.ui.animation.UiAnimationSpec;
import java.util.Objects;

/**
 * Immutable stick behavior, shareable across controls. Distances are in logical UI units.
 * Each fluent method returns a new configuration.
 */
public final class UiJoystickConfig {
    /** Fixed uses the widget center. Floating starts at the press. Dynamic also follows excess drag. */
    public enum Mode { FIXED, FLOATING, DYNAMIC }

    /** Square allows both axes to reach one. Directional gates snap the angle and retain analog strength. */
    public enum Gate { CIRCLE, SQUARE, FOUR_WAY, EIGHT_WAY }

    private static final UiJoystickConfig DEFAULT = new UiJoystickConfig(Mode.FIXED, Gate.CIRCLE,
            0, 0.12f, 1, 1, Ui.animation().durationMillis(0));

    final Mode mode;
    final Gate gate;
    final float travel;
    final float deadZone;
    final float sensitivity;
    final float exponent;
    final UiAnimationSpec spring;

    private UiJoystickConfig(Mode mode, Gate gate, float travel, float deadZone,
            float sensitivity, float exponent, UiAnimationSpec spring) {
        this.mode = mode;
        this.gate = gate;
        this.travel = travel;
        this.deadZone = deadZone;
        this.sensitivity = sensitivity;
        this.exponent = exponent;
        this.spring = spring;
    }

    /** Fixed circular stick with automatic travel, a 12% dead zone, linear response and instant release. */
    public static UiJoystickConfig defaults() {
        return DEFAULT;
    }

    /** Selects when and where the center of the stick moves during a gesture. */
    public UiJoystickConfig mode(Mode mode) {
        return new UiJoystickConfig(Objects.requireNonNull(mode), gate, travel, deadZone, sensitivity, exponent, spring);
    }

    /** Constrains direction and range independently of the activation area. */
    public UiJoystickConfig gate(Gate gate) {
        return new UiJoystickConfig(mode, Objects.requireNonNull(gate), travel, deadZone, sensitivity, exponent, spring);
    }

    /** Maximum handle displacement. Zero fits the handle inside the base. */
    public UiJoystickConfig travelRadius(float radius) {
        if (!(radius >= 0 && Float.isFinite(radius))) throw new IllegalArgumentException("Invalid travel radius");
        return new UiJoystickConfig(mode, gate, radius, deadZone, sensitivity, exponent, spring);
    }

    /** Fraction of travel in [0, 1) to ignore. The remaining range is rescaled to [0, 1]. */
    public UiJoystickConfig deadZone(float fraction) {
        if (!(fraction >= 0 && fraction < 1)) throw new IllegalArgumentException("Invalid joystick dead zone");
        return new UiJoystickConfig(mode, gate, travel, fraction, sensitivity, exponent, spring);
    }

    /** Positive output gain after the response curve. Output saturates at full strength. */
    public UiJoystickConfig sensitivity(float gain) {
        if (!(gain > 0 && Float.isFinite(gain))) throw new IllegalArgumentException("Invalid joystick sensitivity");
        return new UiJoystickConfig(mode, gate, travel, deadZone, gain, exponent, spring);
    }

    /** Positive power applied to strength. Use values above one for finer control near the center. */
    public UiJoystickConfig responseExponent(float power) {
        if (!(power > 0 && Float.isFinite(power))) throw new IllegalArgumentException("Invalid response exponent");
        return new UiJoystickConfig(mode, gate, travel, deadZone, sensitivity, power, spring);
    }

    /** Animates the artwork home on release using the root's animation clock. Input stops immediately. */
    public UiJoystickConfig returnMillis(int millis) {
        if (millis < 0) throw new IllegalArgumentException("Invalid return duration");
        return new UiJoystickConfig(mode, gate, travel, deadZone, sensitivity, exponent, spring.durationMillis(millis));
    }

}
