package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;

/** Metre-scale canoe motion. The centre, bow, stern and hull shoulders must clear the bed. */
public final class Canoe {
    public static final float DOCK_X = (float)(Landing.PIER_X+Landing.PIER_WIDTH+.88), DOCK_Z = 2.05f, DOCK_YAW = 3.04f;
    public float x, z, yaw, speed, turn, stroke, effort;
    private float vx, vz;
    private static final float[] STATIONS = {-2.48f, -1.80f, -.90f, 0, .90f, 1.80f, 2.48f};
    private static final float[] BEAM = {.06f, .30f, .43f, .49f, .43f, .30f, .06f};
    public boolean simulateWake = true;
    public final CanoeWake wake = new CanoeWake();

    public void reset() {
        x = DOCK_X;
        z = DOCK_Z;
        yaw = DOCK_YAW;
        speed = turn = vx = vz = stroke = effort = 0;
        wake.reset();
    }

    /** Conservative clearance in metres from the moving hull and its fittings for near-plane selection. */
    public float cameraClearance(float eyeX, float eyeY, float eyeZ, LakeWaves.Hull hull) {
        float dx = eyeX - x, dz = eyeZ - z;
        if (dx * dx + dz * dz >= 16) return Float.POSITIVE_INFINITY;
        float sn = (float) Math.sin(yaw), cs = (float) Math.cos(yaw);
        float across = dx * cs - dz * sn, along = dx * sn + dz * cs;
        float up = eyeY - hull.heave - across * hull.heel - along * hull.trim;
        // Enclose the tilted rails, high stems and painter eyes without testing each triangle.
        float side = Math.abs(across) - .64f - Math.abs(hull.heel);
        float end = Math.abs(along) - 2.55f - Math.abs(hull.trim);
        return Math.max(Math.max(side, end), Math.max(up - .82f, -.18f - up));
    }

    public void update(float dt, float drive, float rudder, boolean sprint, LakeTerrain lake) {
        float oldX = x, oldZ = z, oldYaw = yaw;
        int steps = Math.max(1, (int) Math.ceil(dt * 60));
        float step = dt / steps;
        for (int i = 0; i < steps; i++) advance(step, drive, rudder, sprint, lake);
        if (simulateWake) wake.update(dt, oldX, oldZ, oldYaw, x, z, yaw, lake);
    }

    private void advance(float dt, float drive, float rudder, boolean sprint, LakeTerrain lake) {
        float target = drive * (drive < 0 ? 1.9f : sprint ? 5.5f : 3.7f);
        float acceleration = drive == 0 ? .44f + .09f * speed * speed : 1.55f;
        speed += Math.clamp(target - speed, -acceleration * dt, acceleration * dt);
        float desired = rudder * (.77f + .085f * Math.abs(speed));
        turn += (desired - turn) * (1 - (float) Math.exp(-4 * dt));
        float nextYaw = yaw + turn * dt;
        float sn = (float) Math.sin(nextYaw), cs = (float) Math.cos(nextYaw);
        float follow = 1 - (float) Math.exp(-3.0f * dt);
        vx += (sn * speed - vx) * follow;
        vz += (cs * speed - vz) * follow;
        float nx = x + vx * dt, nz = z + vz * dt;
        if (clear(lake, nx, nz, sn, cs)) {
            x = nx;
            z = nz;
            yaw = nextYaw;
        } else {
            // A glancing contact can still slide along the bank or pivot the stern free.
            sn = (float) Math.sin(yaw);
            cs = (float) Math.cos(yaw);
            boolean slideX = clear(lake, nx, z, sn, cs);
            if (slideX) x = nx;
            else vx = 0;
            boolean slideZ = clear(lake, x, nz, sn, cs);
            if (slideZ) z = nz;
            else vz = 0;
            if (clear(lake, x, z, (float) Math.sin(nextYaw), (float) Math.cos(nextYaw)))
                yaw = nextYaw;
            if (!slideX || !slideZ) speed = vx * sn + vz * cs;
        }
        effort +=
                (Math.max(Math.abs(drive), Math.abs(rudder)) - effort)
                        * (1 - (float) Math.exp(-5 * dt));
        stroke += dt * effort * (drive < 0 ? -4.1f : sprint ? 5.3f : 4.1f);
    }

    public static boolean clear(LakeTerrain lake, float x, float z, float sn, float cs) {
        if (Math.abs(x - Landing.PIER_X) < 9 && Math.abs(z - Landing.WALK_Z) < 12) {
            // The hull is solid. The paddle articulates independently around nearby obstacles.
            if (Landing.hitsTimber(x, z, sn, cs, 0, 0, .62, 1.65)
                    || Landing.hitsTimber(x, z, sn, cs, 0, -2.10, .43, .51)
                    || Landing.hitsTimber(x, z, sn, cs, 0, 2.10, .43, .51)) return false;
        }
        for (int i = 0; i < STATIONS.length; i++) {
            float cx = x + STATIONS[i] * sn, cz = z + STATIONS[i] * cs, w = BEAM[i];
            if (lake.height(cx, cz) > -.22f
                    || lake.height(cx + w * cs, cz - w * sn) > -.22f
                    || lake.height(cx - w * cs, cz + w * sn) > -.22f) return false;
        }
        return true;
    }

}
