package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.VegetationWind;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;

/** Short-lived, world-space water impacts. The field and instance buffer are reused every frame. */
public final class WaterContacts implements Disposable {
    public static final int RIPPLES = 8;
    public final float[] ripples = new float[RIPPLES * 4];
    private static final int BREAKERS_PER_SECOND = 495;
    private static final int CAPACITY = 1664, STRIDE = 9;
    // x, y, z, vx, vy, vz, radius, age, lifetime
    private final float[] drops = new float[CAPACITY * STRIDE];
    private final ByteBuffer instances =
            ByteBuffer.allocateDirect(CAPACITY * 24).order(ByteOrder.nativeOrder());
    private final Random random = new Random(9107);
    private Buffer buffer;
    private int first, rippleCursor;
    int dropCount;
    public boolean bankSpray = true;
    private boolean disposed, tracked;
    private double previousImmersion, previousX, previousZ, paddleClock, bowBudget, breakerBudget;
    private int patchX = Integer.MIN_VALUE, patchZ, sites;
    private static final int BANK_GRID = 48;
    private static final double BANK_SPACING = 64.0 / BANK_GRID;
    private final float[] banks = new float[BANK_GRID * BANK_GRID * 4];
    private final float[] bankLevels = new float[BANK_GRID * BANK_GRID];

    public void prepare(GraphicsDevice device, SceneryMesh mesh) {
        first = mesh.count();
        mesh.quad(p(-1, -1, 0), p(1, -1, 0), p(1, 1, 0), p(-1, 1, 0), 34, WHITE, 1, 1);
        buffer =
                device.createBuffer(
                        BufferDescriptor.vertex("Cedar Inlet spray", instances.capacity()));
    }

    public void reset() {
        dropCount = rippleCursor = 0;
        tracked = false;
        paddleClock = bowBudget = breakerBudget = 0;
        patchX = Integer.MIN_VALUE;
        Arrays.fill(ripples, 0);
    }

    public void update(
            double time,
            float dt,
            Canoe boat,
            PaddlePose paddle,
            boolean boarded,
            LakeTerrain lake,
            float eyeX,
            float eyeY,
            float eyeZ) {
        if (dt <= 0) return;
        age(dt, time, boat.wake, lake);
        for (int i = 0; i < RIPPLES; i++) ripples[i * 4 + 2] += dt;
        if (boarded) {
            bow(dt, time, boat, lake);
            stroke(time, dt, boat, paddle, lake);
        }
        if (!bankSpray || Math.abs(eyeY) >= 47) {
            patchX = Integer.MIN_VALUE;
            return;
        }
        int x = (int) Math.floor(eyeX / 8), z = (int) Math.floor(eyeZ / 8);
        boolean newSites = x != patchX || z != patchZ;
        if (newSites) survey(x, z, lake);
        for (int i = 0; i < sites; i++) {
            int k = i * 4;
            double bx = banks[k], bz = banks[k + 1];
            double threshold = .045 + .022 * Math.sin(bx * .83 + bz * 2.32);
            double wake = boat.wake.height(bx, bz);
            double level = LakeWaves.height(bx, bz, time, lake) + wake;
            double previous = newSites ? level : bankLevels[i];
            bankLevels[i] = (float) level;
            int rise = runUpBand(level, threshold) - runUpBand(previous, threshold);
            if (rise > 0) {
                double strength = .80 + .80 * Math.min(.90, (level - previous) / dt);
                // A rock turns the incoming sheet upward. The shallow sandy strand
                // generates a thin wash instead of a row of miniature fountains.
                double coast = BeachSurf.weight(bx, bz);
                if (coast > .5) {
                    double up = lake.height(bx + .42 * banks[k + 2], bz + .42 * banks[k + 3]);
                    if (up < .115) continue;
                    strength *= 1.5;
                }
                double dx = -banks[k + 2], dz = -banks[k + 3];
                if (coast < .5 && lake.distanceToBank(bx, bz) < 3) {
                    // Spread a splash across the impact face and throw mist above the larger hits.
                    double ex = bx - eyeX, ez = bz - eyeZ;
                    double detail = 1 - BeachSurf.ramp(81, 625, ex * ex + eyeY * eyeY + ez * ez);
                    if (detail <= 0) continue;
                    double offset = (random.nextDouble() - .5) * .68;
                    double x0 = bx + offset * dz + .06 * dx;
                    double z0 = bz - offset * dx + .06 * dz;
                    int firstDrop = dropCount;
                    int count = (int) Math.round((6 + 4 * rise) * detail);
                    burst(x0, level + .045, z0, dx, dz, strength * 1.45, count, 0, 0, .1);
                    if (dropCount > firstDrop && strength > 1.08) {
                        int k0 = firstDrop * STRIDE;
                        drops[k0 + 6] = (float) (.12 + .085 * detail);
                        drops[k0 + 4] = (float) (strength * 1.72);
                    }
                } else {
                    burst(bx, level, bz, dx, dz, strength, 3 + 2 * rise, 0, 0, .1);
                }
            }
        }
        if (eyeX > -40 && eyeX < 134 && eyeZ > -255 && eyeZ < -104) {
            spilling(time, dt, eyeX, eyeY, eyeZ, lake);
        }
    }

    private void spilling(double time, float dt, float eyeX, float eyeY, float eyeZ, LakeTerrain lake) {
        // A fixed emission budget in seconds keeps the density independent of
        // frame rate. Reserve headroom for paddle strokes and impacts on rocks.
        breakerBudget += BREAKERS_PER_SECOND * (double) dt;
        int events = (int) breakerBudget;
        breakerBudget -= events;
        for (int i = 0; i < events && dropCount < CAPACITY - 192; i++) {
            double x = 10 + 71 * random.nextDouble();
            if (Math.abs(x - eyeX) > 47) continue;
            // Integrate each launch from its own crossing of the emission clock.
            float lag = (float) ((events - 1 - i + breakerBudget) / BREAKERS_PER_SECOND);
            double launch = time - lag;
            double d = BeachSurf.breaker(x, launch);
            double z = BeachSurf.tideLine(x) + d;
            double range = (x - eyeX) * (x - eyeX) + eyeY * eyeY + (z - eyeZ) * (z - eyeZ);
            double power = BeachSurf.strength(x, launch) * BeachSurf.ramp(3, 6, d) * (1 - BeachSurf.ramp(14, 18, d))
                    * (1 - BeachSurf.ramp(30 * 30, 47 * 47, range));
            if (random.nextDouble() >= power) continue;
            double y = BeachSurf.height(x, z, launch);
            if (lake.height(x, z) > y) continue;
            double slope = BeachSurf.frontSlope(x, d, launch);
            double scale = 1 / Math.sqrt(1 + slope * slope);
            double carry = .78 * BeachSurf.frontSpeed(x, d, launch, slope) * scale;
            int start = dropCount;
            burst(x, y, z, slope * scale, -scale, .74 + 1.09 * power, 7, carry * slope, -carry, .53 + .61 * power);
            for (int j = start; j < dropCount; j++) {
                int k = j * STRIDE;
                // Each drop leaves the local lip, including its short wind chop.
                drops[k + 1] = (float) (BeachSurf.height(drops[k], drops[k + 2], launch) + .012);
                if (j == start || j == start + 1 && power > .56) {
                    // A small wind-driven fringe peels away from the densest part of the lip.
                    boolean fringe = j != start;
                    drops[k + 6] = fringe ? .048f + .046f * (float) power : .093f + .082f * (float) power;
                    double breeze = .42 + .69 * VegetationWind.pressure(x, z, launch);
                    drops[k + 3] += (float) (breeze * VegetationWind.EAST);
                    drops[k + 5] += (float) (breeze * VegetationWind.NORTH);
                    if (fringe) drops[k + 4] *= 1.12f;
                } else {
                    drops[k + 6] = Math.min(.024f, drops[k + 6] * 1.35f);
                }
                advance(k, lag);
            }
        }
    }

    private static int runUpBand(double height, double threshold) {
        return Math.clamp((int) Math.floor((height - threshold) / .035) + 1, 0, 4);
    }

    private void bow(double dt, double time, Canoe boat, LakeTerrain lake) {
        double speed = Math.abs(boat.speed);
        if (speed < .45) {
            bowBudget = 0;
            return;
        }
        bowBudget += dt * (speed - .45) * 13;
        double sn = Math.sin(boat.yaw), cs = Math.cos(boat.yaw), sign = Math.signum(boat.speed);
        while (bowBudget >= 1) {
            bowBudget--;
            double side = random.nextBoolean() ? 1 : -1, station = 1.86 + random.nextDouble() * .43;
            double beam = side * (.16 + .34 * (2.3 - station));
            double x = boat.x + sign * station * sn + beam * cs,
                    z = boat.z + sign * station * cs - beam * sn;
            boat.wake.aerate(x, z, .48, .16 + .028 * speed);
            burst(
                    x,
                    LakeWaves.height(x, z, time, lake) + boat.wake.height(x, z),
                    z,
                    cs * side + .24 * sn * sign,
                    -sn * side + .24 * cs * sign,
                    .45 + .24 * speed,
                    5, .58 * boat.speed * sn, .58 * boat.speed * cs, .1);
        }
    }

    private void stroke(double time, float dt, Canoe boat, PaddlePose blade, LakeTerrain lake) {
        if (tracked && boat.effort > .10) {
            double vx = (blade.contactX - previousX) / dt, vz = (blade.contactZ - previousZ) / dt;
            double speed = Math.hypot(vx, vz), immersed = blade.immersion;
            boolean edge = (immersed > 0) != (previousImmersion > 0);
            paddleClock += dt;
            if (edge || (immersed > 0 && speed > .25 && paddleClock > .095)) {
                double x = blade.contactX, z = blade.contactZ;
                double strength =
                        Math.clamp(
                                .35 * speed + .3 * Math.abs(immersed - previousImmersion) / dt,
                                .3,
                                2.4);
                int k = 4 * rippleCursor;
                rippleCursor = (rippleCursor + 1) % RIPPLES;
                ripples[k] = (float) x;
                ripples[k + 1] = (float) z;
                ripples[k + 2] = 0;
                ripples[k + 3] = (float) Math.min(1, strength * (edge ? .71 : .40));
                boat.wake.aerate(x, z, .35 + .095 * strength, edge ? .80 : .42);
                double side = edge ? 1 : -.6;
                double norm = Math.max(.25, speed);
                burst(
                        x,
                        LakeWaves.height(x, z, time, lake) + boat.wake.height(x, z),
                        z,
                        side * vx / norm,
                        side * vz / norm,
                        strength,
                        edge ? 22 : 6, .18 * vx, .18 * vz, .1);
                paddleClock = 0;
            }
        }
        tracked = true;
        previousImmersion = blade.immersion;
        previousX = blade.contactX;
        previousZ = blade.contactZ;
    }

    // Follow actual land/water crossings on a fixed world grid. Give each breaking patch a
    // stable location as the camera moves, and emit only on the rising face of a crest.
    private void survey(int cellX, int cellZ, LakeTerrain lake) {
        patchX = cellX;
        patchZ = cellZ;
        sites = 0;
        for (int j = 1 - BANK_GRID / 2; j <= BANK_GRID / 2; j++)
            for (int i = 1 - BANK_GRID / 2; i <= BANK_GRID / 2; i++) {
                double x = 8 * cellX + BANK_SPACING * i, z = 8 * cellZ + BANK_SPACING * j;
                float h = lake.height(x, z),
                        east = lake.height(x + BANK_SPACING, z),
                        south = lake.height(x, z + BANK_SPACING);
                boolean crossX = (h > 0) != (east > 0);
                if (!crossX && (h > 0) == (south > 0)) continue;
                // The deck is above the water and only its piles interrupt the surface.
                if (Landing.reserved(x, z, .3)) continue;
                double low = 0, high = 1;
                for (int k = 0; k < 5; k++) {
                    double mid = (low + high) * .5;
                    float height =
                            lake.height(
                                    x + (crossX ? BANK_SPACING * mid : 0),
                                    z + (crossX ? 0 : BANK_SPACING * mid));
                    if ((height > 0) == (h > 0)) low = mid;
                    else high = mid;
                }
                double t = .5 * (low + high);
                double dx = east - h, dz = south - h, n = Math.max(.001, Math.hypot(dx, dz));
                int k = 4 * sites++;
                banks[k] = (float) (x + (crossX ? BANK_SPACING * t : 0));
                banks[k + 1] = (float) (z + (crossX ? 0 : BANK_SPACING * t));
                banks[k + 2] = (float) (dx / n);
                banks[k + 3] = (float) (dz / n);
            }
    }

    private void burst(
            double x, double y, double z, double dx, double dz, double energy, int number,
            double carryX, double carryZ, double width) {
        double fan = .72 + .44 * random.nextDouble();
        for (int i = 0; i < number && dropCount < CAPACITY; i++) {
            int k = dropCount++ * STRIDE;
            double across = random.nextDouble() - .5,
                    push = (.30 + .65 * random.nextDouble()) * fan * energy;
            drops[k] = (float) (x + across * width * dz);
            drops[k + 1] = (float) (y + .018);
            drops[k + 2] = (float) (z - across * width * dx);
            drops[k + 3] = (float) (carryX + dx * push + dz * across * energy * .62);
            drops[k + 4] = (float) ((.56 + random.nextDouble() * 1.08) * energy * fan);
            drops[k + 5] = (float) (carryZ + dz * push - dx * across * energy * .62);
            drops[k + 6] = (float) (.0024 + Math.pow(random.nextDouble(), 2.1) * .0095 * energy);
            drops[k + 7] = 0;
            drops[k + 8] = (float) (.28 + .35 * energy);
        }
    }

    private void advance(int k, float dt) {
        drops[k] += drops[k + 3] * dt;
        drops[k + 1] += (drops[k + 4] - 4.905f * dt) * dt;
        drops[k + 2] += drops[k + 5] * dt;
        drops[k + 4] -= 9.81f * dt;
        drops[k + 7] += dt;
    }

    private void age(float dt, double time, CanoeWake wake, LakeTerrain lake) {
        for (int i = dropCount - 1; i >= 0; i--) {
            int k = i * STRIDE;
            advance(k, dt);
            boolean landed = drops[k + 4] < 0 && drops[k + 1] <
                    LakeWaves.height(drops[k], drops[k + 2], time, lake) + wake.height(drops[k], drops[k + 2]);
            if (landed || drops[k + 7] >= drops[k + 8]) {
                if (landed) wake.aerate(drops[k], drops[k + 2], .27, Math.min(.15, 5 * drops[k + 6]));
                dropCount--;
                System.arraycopy(drops, dropCount * STRIDE, drops, k, STRIDE);
            }
        }
    }

    public void upload(GraphicsDevice device) {
        instances.clear();
        for (int i = 0; i < dropCount; i++) {
            int k = i * STRIDE;
            instances
                    .putFloat(drops[k])
                    .putFloat(drops[k + 1])
                    .putFloat(drops[k + 2])
                    .putFloat(drops[k + 6]);
            int vx = Math.clamp(Math.round(drops[k + 3] * 12) + 128, 0, 255);
            int vz = Math.clamp(Math.round(drops[k + 5] * 12) + 128, 0, 255);
            int age = Math.clamp(Math.round(127 * drops[k + 7] / drops[k + 8]), 0, 127);
            instances.putFloat(vx + 256 * vz).putFloat(32 * age + Math.clamp(drops[k + 4] + 16, 0, 31.99f));
        }
        if (dropCount > 0) {
            instances.flip();
            device.writeBuffer(buffer, instances);
        }
    }

    public void draw(RenderPass pass) {
        if (dropCount == 0) return;
        pass.setVertexBuffer(1, buffer);
        pass.draw(6, dropCount, first, 0);
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        if (buffer != null) buffer.dispose();
        disposed = true;
    }

}
