package io.github.libfdx.samples.orbitscene;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.effect.BillboardRenderer3D;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;

/** A steady outflow sampled at staggered release times along ion and dust streamlines. */
final class Comet {
    private static final double TAU = 2 * Math.PI;
    private static final int PARCELS = 32;
    private final Vector3 right = new Vector3();
    private final Vector3 up = new Vector3();
    private final Vector3 lag = new Vector3();
    private final Vector3 crosswind = new Vector3();
    private final Vector3 wind = new Vector3();
    private float x, y, z;
    private double seconds;

    void update(double elapsed, Vector3 sunlight) {
        seconds = elapsed;
        double phase = 2.12 + TAU * ((elapsed % 900) / 900);
        float c = (float) Math.cos(phase), s = (float) Math.sin(phase);
        x = 6.25f * c;
        y = 2.18f * s + .4f * c;
        z = -5.5f * s + .22f * c;
        wind.set(sunlight);
        unit(lag, 6.25f * s, -2.18f * c + .4f * s, 5.5f * c + .22f * s);
        unit(crosswind, wind.y() * lag.z() - wind.z() * lag.y(), wind.z() * lag.x() - wind.x() * lag.z(),
                wind.x() * lag.y() - wind.y() * lag.x());
    }

    private static void unit(Vector3 out, float x, float y, float z) {
        float inverse = 1f / Math.max(.00001f, (float) Math.sqrt(x * x + y * y + z * z));
        out.set(x * inverse, y * inverse, z * inverse);
    }

    /** Split the outflow at the ring plane so translucent rings attenuate the distant particles. */
    void draw(Camera camera, BillboardRenderer3D batch, Texture glow, Vector3 pole, boolean farSide) {
        Matrix4 view = camera.view();
        right.set(view.get(0, 0), view.get(0, 1), view.get(0, 2));
        up.set(view.get(1, 0), view.get(1, 1), view.get(1, 2));
        float cameraSide = camera.position().dot(pole) < 0 ? -1 : 1;
        boolean tailTowardEye = camera.direction().dot(wind) < 0;
        drawTail(batch, glow, pole, cameraSide, farSide, camera, tailTowardEye, false);
        drawTail(batch, glow, pole, cameraSide, farSide, camera, tailTowardEye, true);
        if (((x * pole.x() + y * pole.y() + z * pole.z()) * cameraSide < 0) == farSide) {
            batch.color(.57f, .76f, .73f, .25f).draw(glow, camera, x, y, z, .32f, .32f);
            batch.color(.91f, .94f, .89f, .78f).draw(glow, camera, x, y, z, .095f, .095f);
            batch.color(1, .98f, .93f, .94f).draw(glow, camera, x, y, z, .033f, .033f);
        }
    }

    private void drawTail(BillboardRenderer3D batch, Texture glow, Vector3 pole, float cameraSide, boolean farSide,
                          Camera camera, boolean tailTowardEye, boolean ions) {
        int streams = ions ? 5 : 9;
        float length = ions ? 2.35f : 1.68f;
        double life = ions ? 16 : 46;
        for (int j = 0; j < streams; j++) {
            float fan = 2f * j / (streams - 1) - 1;
            double release = ((seconds % life) / life * PARCELS + j * .618) % 1;
            for (int k = 0; k < PARCELS; k++) {
                int index = tailTowardEye ? k : PARCELS - 1 - k;
                float age = (float) ((index + release) / PARCELS);
                float curve = ions ? .015f : .58f + fan * .20f;
                float bow = curve * age * age;
                float spread = (ions ? .036f : .145f) * fan * age;
                float ripple = ions ? .011f * age * (float) Math.sin(18 * age - seconds * .34 + j * .8) : 0;
                float across = spread + ripple;
                float px = x + length * (wind.x() * age + lag.x() * bow + crosswind.x() * across);
                float py = y + length * (wind.y() * age + lag.y() * bow + crosswind.y() * across);
                float pz = z + length * (wind.z() * age + lag.z() * bow + crosswind.z() * across);
                if (((px * pole.x() + py * pole.y() + pz * pole.z()) * cameraSide < 0) != farSide) continue;

                // Project the elongated dust or gas parcel. End-on particles keep their transverse diameter.
                float tx = wind.x() + 2 * curve * age * lag.x();
                float ty = wind.y() + 2 * curve * age * lag.y();
                float tz = wind.z() + 2 * curve * age * lag.z();
                float horizontal = tx * right.x() + ty * right.y() + tz * right.z();
                float vertical = tx * up.x() + ty * up.y() + tz * up.z();
                float width = ions ? .026f + .105f * age : .044f + .30f * age;
                float axial = length / PARCELS * 4.2f;
                float projectedLength = (float) Math.sqrt(width * width
                        + axial * axial * (horizontal * horizontal + vertical * vertical));
                float rotation = (float) Math.toDegrees(Math.atan2(vertical, horizontal));
                // Cross fade particles at emission and exhaustion to keep the outflow continuous.
                float fade = (1 - age) * (1 - age) * Math.min(1, age * 45);
                float alpha = (ions ? .15f : .090f) * fade * (1 - .45f * fan * fan);
                if (ions) batch.color(.50f, .70f, .93f, alpha);
                else batch.color(.92f, .86f, .75f, alpha);
                batch.draw(glow, camera, px, py, pz, projectedLength, width, rotation);
            }
        }
    }

}
