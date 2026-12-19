package io.github.libfdx.samples.cedarinlet.ui;

import io.github.libfdx.Fdx;
import io.github.libfdx.storage.KeyValueStore;
import io.github.libfdx.ui.*;
import io.github.libfdx.ui.UiJoystickConfig.Mode;

/** Cedar's touch preferences and responsive HUD placement. UI Kit owns gestures and drawing. */
public final class TouchControls {
    private static final UiJoystickStyle STICK = UiJoystickStyle.create(fill(0x0d211fa3), fill(0xf3d6a4d0))
            .pressed(fill(0x102523c4), fill(0xffe0acff))
            .markers(fill(0xfff0ccd6));
    private final Fdx fdx;
    private KeyValueStore preferences;
    private Mode mode = Mode.FIXED;
    private boolean mirrored;
    private UiJoystickState movement;
    private UiJoystickStyle stick;
    private float stickSize;

    public TouchControls(Fdx fdx, boolean usePreferences) {
        this.fdx = fdx;
        if (usePreferences) {
            try {
                preferences = fdx.storage().local("cedar-inlet-controls").load();
                mirrored = preferences.getBoolean("stickRight", false);
                String saved = preferences.getString("mode", "");
                for (Mode choice : Mode.values()) if (choice.name().equals(saved)) mode = choice;
            } catch (RuntimeException failure) {
                preferences = null;
                fdx.logger().warn("Could not read touch controls: " + failure.getMessage());
            }
        }
        movement = newStick();
    }

    private UiJoystickState newStick() {
        return new UiJoystickState(UiJoystickConfig.defaults().mode(mode).deadZone(0.12f)
                .responseExponent(1.2f).returnMillis(160));
    }

    public UiJoystickState movement() {
        return movement;
    }

    public void options(UiScope ui, UiRoot root, float x, float y, float width, float height, float gap) {
        ui.button(mirrored ? "Stick on right" : "Stick on left",
                Ui.modifier().offset(x, y).size(width, height).style("inletSettings"), () -> {
                    mirrored = !mirrored;
                    save(root);
                });
        String label = switch (mode) {
            case FIXED -> "Fixed";
            case FLOATING -> "Floating";
            case DYNAMIC -> "Dynamic";
        };
        ui.button(label + " stick", Ui.modifier().offset(x + width + gap, y).size(width, height)
                .style("inletSettings"), () -> {
                    mode = switch (mode) {
                        case FIXED -> Mode.FLOATING;
                        case FLOATING -> Mode.DYNAMIC;
                        case DYNAMIC -> Mode.FIXED;
                    };
                    movement = newStick();
                    save(root);
                });
    }

    private void save(UiRoot root) {
        root.requestCompose();
        if (preferences == null) return;
        try {
            preferences.putBoolean("stickRight", mirrored).putString("mode", mode.name()).flush();
        } catch (RuntimeException failure) {
            fdx.logger().warn("Could not save touch controls: " + failure.getMessage());
        }
    }

    public void stick(UiScope ui, float width, float height, String label) {
        float size = Math.clamp(Math.min(width, height) * .31f, 100, 132);
        if (stickSize != size) {
            stickSize = size;
            stick = STICK.baseSize(size, size).handleSize(size * .38f, size * .38f);
        }
        // Leave the center free for looking around and the top clear for the menu.
        boolean fixed = mode == Mode.FIXED;
        float areaWidth = fixed ? size : Math.min(size * 1.7f, width * .5f - 28);
        float areaHeight = fixed ? size : Math.min(size * 1.45f, height - 100);
        UiModifier area = Ui.modifier().offset(20, height - 26 - areaHeight).size(areaWidth, areaHeight);
        ui.joystick(place(area, width).semanticLabel(label), movement, stick);
    }

    public UiModifier action(float width, float x, float y, float diameter, boolean active) {
        return place(Ui.modifier().offset(x, y).size(diameter, diameter), width)
                .style(active ? "touchActive" : "touchAction");
    }

    private UiModifier place(UiModifier control, float width) {
        return mirrored ? control.mirrorX(width) : control;
    }

    public static UiStyle button(int background, int ink, int pressed) {
        var text = UiTextStyle.text().font(UiFonts.defaultFont(14)).size(14).color(UiColor.rgba8888(ink));
        return UiStyle.virtualButton(text, fill(background), fill(pressed), fill(0x24363074))
                .pressAnimation(UiPressAnimation.create().scale(.92f).brightness(1));
    }

    private static UiDrawable fill(int color) {
        return UiDrawable.color(UiColor.rgba8888(color));
    }

}
