package io.github.libfdx.ui;

/**
 * Application-owned analog stick. Give each joystick its own state and read it on the UI thread.
 * The first pointer owns the stick until release, even outside its bounds. The output is a unit
 * disk with positive X to the right and positive Y up. Release returns both axes to zero.
 */
public final class UiJoystickState {
    static final float THUMB_FRACTION = 0.36f;
    private final float deadZone;
    private boolean down;
    private float x, y;

    /** Uses a 12 percent radial dead zone. */
    public UiJoystickState() {
        this(0.12f);
    }

    /** The dead zone is a fraction of thumb travel in [0, 1). Remaining travel maps to [0, 1]. */
    public UiJoystickState(float deadZone) {
        if (!(deadZone >= 0 && deadZone < 1)) throw new IllegalArgumentException("Invalid joystick dead zone");
        this.deadZone = deadZone;
    }

    /** True while a pointer holds the stick, including inside the dead zone. */
    public boolean down() {
        return down;
    }

    /** Horizontal deflection from -1 to 1. */
    public float x() {
        return x;
    }

    /** Vertical deflection from -1 to 1. */
    public float y() {
        return y;
    }

    void move(UiRect bounds, float px, float py) {
        down = true;
        float dx = px - (bounds.x() + bounds.width() * 0.5f);
        float dy = bounds.y() + bounds.height() * 0.5f - py;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        float travel = Math.min(bounds.width(), bounds.height()) * 0.5f * (1 - THUMB_FRACTION);
        if (travel <= 0 || !Float.isFinite(distance) || distance <= travel * deadZone) {
            x = y = 0;
            return;
        }
        float magnitude = Math.min(1, (distance / travel - deadZone) / (1 - deadZone));
        x = dx / distance * magnitude;
        y = dy / distance * magnitude;
    }

    void release() {
        down = false;
        x = y = 0;
    }

}
