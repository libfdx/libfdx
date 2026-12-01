package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.world.AlpineShore;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

/**
 * Resident brown bears and grey wolves. Agents choose terrain and steering from local observations.
 */
public final class ShoreMammals implements Disposable {
    public enum Activity {
        FORAGE,
        WATER,
        REST,
        TRAVEL,
        FLEE
    }

    public static final class Animal {
        final boolean bear;
        final int family;
        public final double bodyRadius;
        public double x,
                z,
                y,
                slopeX,
                slopeZ,
                footY,
                heading,
                speed,
                phase,
                size,
                thirst,
                fatigue,
                hunger,
                alarm,
                decision,
                targetX,
                targetZ,
                detourHeading,
                detourTime,
                gait;
        public Activity activity = Activity.TRAVEL;
        public boolean placed;

        Animal(boolean bear, int family, Random rng) {
            this.bear = bear;
            this.family = family;
            size = .90 + .19 * rng.nextDouble();
            // Horizontal extent over all 48 baked poses, including the head and tail.
            bodyRadius = size * (bear ? 1.26 : .93);
            heading = rng.nextDouble() * Math.PI * 2;
            phase = rng.nextDouble();
            thirst = .2 + .65 * rng.nextDouble();
            hunger = .45 + .48 * rng.nextDouble();
            fatigue = .1 + .38 * rng.nextDouble();
        }
    }

    // Each site seeds one resident territory. Travel after settlement uses the current
    // surroundings.
    private static final double[][] HABITAT = {
        {-8, -24}, {110, -176}, {-16, 18}, {-19, 16}, {-17, 22}, {76, -173}, {72, -175}, {78, -179}
    };
    public static final int HABITAT_COUNT = HABITAT.length;
    public final Animal[] animals = new Animal[HABITAT_COUNT];
    private final Random rng = new Random(0x9ad34);
    private final int[] visible = new int[2];
    private final SceneryMesh.Indexed[] models = new SceneryMesh.Indexed[2];
    private final Buffer[] transforms = new Buffer[2];
    private final ByteBuffer staging =
            ByteBuffer.allocateDirect(24 * HABITAT.length).order(ByteOrder.nativeOrder());
    private boolean disposed;

    public ShoreMammals() {
        for (int i = 0; i < animals.length; i++)
            animals[i] = new Animal(i < 2, i < 2 ? -1 : i < 5 ? 0 : 1, rng);
    }

    public void prepare(GraphicsDevice device, SceneryMesh mesh, byte[] shapes) {
        ByteBuffer data = ByteBuffer.wrap(shapes).order(ByteOrder.LITTLE_ENDIAN);
        for (int k = 0; k < 2; k++) {
            int first = mesh.count();
            int count = data.getInt();
            for (int i = 0; i < count; i++) {
                var p =
                        SceneryMesh.p(
                                data.getShort() / 12000.,
                                data.getShort() / 12000.,
                                data.getShort() / 12000.);
                var n =
                        SceneryMesh.p(
                                data.getShort() / 32767.,
                                data.getShort() / 32767.,
                                data.getShort() / 32767.);
                mesh.vertex(
                        p,
                        n,
                        (data.getShort() & 65535) / 65535.,
                        (data.getShort() & 65535) / 65535.,
                        44 + k,
                        data.getShort() & 65535);
            }
            models[k] = mesh.extract(device, first);
            transforms[k] =
                    device.createBuffer(
                            BufferDescriptor.vertex(
                                    "Resident mammal transforms", staging.capacity()));
        }
    }

    private static boolean passable(
            LakeTerrain lake, double x, double z, double oldY, double step) {
        double ground = lake.pawGround(x, z);
        return ground > .11
                && ground < 1600
                && Math.abs(ground - oldY) < .25 + .60 * step
                && !lake.nearTrunk(x, z, .55)
                && lake.height(x, z) - ground < .28
                && !AlpineShore.inBuilding(x, z)
                && !Landing.reserved(x, z, .28);
    }

    public void update(double dt, Canoe boat, LakeTerrain lake) {
        for (int i = 0; i < animals.length; i++) {
            Animal a = animals[i];
            if (!a.placed) {
                for (int k = 0; k < 96; k++) {
                    double spread = k * .30;
                    double x = HABITAT[i][0] + (rng.nextDouble() - .5) * spread,
                            z = HABITAT[i][1] + (rng.nextDouble() - .5) * spread;
                    double y = lake.pawGround(x, z);
                    if (y < .35 || !passable(lake, x, z, y, 1) || occupied(a, x, z)) continue;
                    if (!footing(a, lake, x, z, a.heading, 0, true)) continue;
                    a.x = x;
                    a.y = y;
                    a.z = z;
                    a.targetX = x;
                    a.targetZ = z;
                    a.placed = true;
                    break;
                }
            }
            if (!a.placed || dt <= 0) continue;
            double bx = a.x - boat.x, bz = a.z - boat.z, dist = Math.hypot(bx, bz);
            double sight = (a.bear ? 14 : 21) + Math.abs(boat.speed) * 1.3;
            double danger = Math.max(0, 1 - dist / sight),
                    awayX = bx / Math.max(.1, dist) * danger,
                    awayZ = bz / Math.max(.1, dist) * danger;
            double packX = 0, packZ = 0;
            int pack = 0;
            for (Animal other : animals) {
                if (other == a || !other.placed) continue;
                double dx = other.x - a.x,
                        dz = other.z - a.z,
                        range = Math.max(.1, Math.hypot(dx, dz));
                if (!a.bear && other.bear && range < 17) {
                    double threat = 1 - range / 17;
                    danger = Math.max(danger, threat);
                    awayX -= dx * threat / range;
                    awayZ -= dz * threat / range;
                } else if (a.family >= 0 && other.family == a.family && range < 62) {
                    double attraction = Math.clamp((range - 4.0) / 8, -2., 1.);
                    packX += attraction * dx / range + .25 * Math.sin(other.heading);
                    packZ += attraction * dz / range + .25 * Math.cos(other.heading);
                    pack++;
                }
            }
            a.alarm = Math.max(danger, a.alarm * Math.exp(-dt * .63));
            a.thirst = Math.min(1, a.thirst + dt * (.003 + .0015 * a.speed));
            a.fatigue =
                    Math.clamp(
                            a.fatigue
                                    + dt
                                            * (a.activity == Activity.REST
                                                    ? -.095
                                                    : .0015 + .002 * a.speed),
                            0.,
                            1.);
            a.hunger = Math.min(1, a.hunger + dt * .004);
            if (a.activity == Activity.FORAGE && a.speed < .65)
                a.hunger = Math.max(0, a.hunger - dt * .032);
            if (a.activity == Activity.WATER && a.y < .8 && a.speed < .65)
                a.thirst = Math.max(0, a.thirst - dt * .13);
            a.decision -= dt;
            if (a.detourTime > 0) {
                a.detourTime -= dt;
                if (a.detourTime <= 0) {
                    a.targetX = a.x;
                    a.targetZ = a.z;
                    a.decision = 0;
                }
            }
            if (a.decision <= 0 || danger > .18 && a.activity != Activity.FLEE) {
                Activity previous = a.activity;
                a.activity =
                        a.alarm > .18
                                ? Activity.FLEE
                                : a.thirst > .72
                                        ? Activity.WATER
                                        : a.fatigue > .77
                                                ? Activity.REST
                                                : a.hunger > .5 ? Activity.FORAGE : Activity.TRAVEL;
                if (a.activity != previous
                        || Math.hypot(a.targetX - a.x, a.targetZ - a.z) < 1.
                        || a.activity == Activity.FLEE)
                    choose(
                            a,
                            lake,
                            awayX,
                            awayZ,
                            packX / Math.max(1, pack),
                            packZ / Math.max(1, pack));
                a.decision = .45 + rng.nextDouble() * .7;
            }
            double dx = a.targetX - a.x, dz = a.targetZ - a.z, d = Math.hypot(dx, dz);
            if (a.activity != Activity.FLEE && pack > 0) {
                dx += .72 * packX / pack;
                dz += .72 * packZ / pack;
            }
            double desired = Math.atan2(dx, dz);
            double speed =
                    switch (a.activity) {
                        case FLEE -> a.bear ? 2.6 : 3.1;
                        case REST -> 0;
                        case WATER -> a.y < .8 ? .07 : .85;
                        case FORAGE -> d < 1.5 ? .08 : .56;
                        case TRAVEL -> a.bear ? .73 : 1.16;
                    };
            double look = .55 + speed * .4;
            if (a.detourTime <= 0 && speed > .1 && !clearPath(a, lake, desired, look, true))
                detour(a, lake, desired, look);
            if (a.detourTime > 0) desired = a.detourHeading;
            double turn = Math.atan2(Math.sin(desired - a.heading), Math.cos(desired - a.heading));
            a.heading += Math.clamp(turn, -dt * 2.6, dt * 2.6);
            speed *= Math.max(0, Math.cos(desired - a.heading));
            a.speed += (speed - a.speed) * (1 - Math.exp(-3.5 * dt));
            double step = dt * a.speed;
            double x = a.x + Math.sin(a.heading) * step, z = a.z + Math.cos(a.heading) * step;
            if (clearPath(a, lake, a.heading, step, false) && footing(a, lake, x, z, a.heading, dt, true)) {
                a.x = x;
                a.z = z;
                a.y = lake.pawGround(x, z);
                a.phase = (a.phase + step / (a.bear ? 1.36 : 1.23)) % 1;
            } else {
                a.speed = 0;
                footing(a, lake, a.x, a.z, a.heading, dt, true);
                if (a.detourTime <= 0) detour(a, lake, desired, look);
            }
            a.gait += (Math.min(1, a.speed / .65) - a.gait) * (1 - Math.exp(-6 * dt));
        }
    }

    private boolean clearPath(Animal a, LakeTerrain lake, double heading, double reach, boolean checkPaws) {
        double sn = Math.sin(heading), cs = Math.cos(heading), oldY = a.y;
        // Start at paw distance. A long probe can see a walkable spot beyond the lip of a rock
        // even when the animal cannot take its first step in that direction.
        double travelled = 0;
        double stride = .0125;
        while (travelled < reach) {
            double next = Math.min(reach, travelled + stride);
            double x = a.x + sn * next, z = a.z + cs * next;
            if (!passable(lake, x, z, oldY, next - travelled) || occupied(a, x, z)) return false;
            if (checkPaws && !footing(a, lake, x, z, heading, 0, false)) return false;
            oldY = lake.pawGround(x, z);
            travelled = next;
            stride = Math.min(.30, stride * 2);
        }
        return true;
    }

    private void detour(Animal a, LakeTerrain lake, double desired, double look) {
        a.detourHeading = a.heading;
        a.detourTime = .55;
        int side = Math.sin(desired - a.heading) >= 0 ? 1 : -1;
        for (double reach = look; reach >= .25; reach *= .5) {
            for (int probe = 1; probe <= 11; probe++) {
                int offset = (probe + 1) / 2 * ((probe & 1) == 0 ? -side : side);
                double heading = desired + offset * Math.PI / 6;
                if (clearPath(a, lake, heading, reach, true)) {
                    a.detourHeading = heading;
                    double turn = Math.atan2(Math.sin(heading - a.heading), Math.cos(heading - a.heading));
                    a.detourTime = Math.min(1.15, reach) + Math.abs(turn) / 2.6;
                    return;
                }
            }
        }
    }

    private static boolean footing(Animal a, LakeTerrain lake, double x, double z, double heading, double dt, boolean applyPose) {
        double length = a.size * (a.bear ? .60 : .38), width = a.size * (a.bear ? .21 : .095);
        double s = Math.sin(heading), c = Math.cos(heading);
        double fx = s * length, fz = c * length, rx = c * width, rz = -s * width;
        double fl = lake.pawGround(x + fx - rx, z + fz - rz);
        double fr = lake.pawGround(x + fx + rx, z + fz + rz);
        double bl = lake.pawGround(x - fx - rx, z - fz - rz);
        double br = lake.pawGround(x - fx + rx, z - fz + rz);
        double low = Math.min(Math.min(fl, fr), Math.min(bl, br));
        double high = Math.max(Math.max(fl, fr), Math.max(bl, br));
        if (low < .05 || high - low > 1.6 * length) return false;
        if (!applyPose) return true;
        double pitch = (fl + fr - bl - br) / (4 * length);
        double roll = (fr + br - fl - bl) / (4 * width);
        double follow = dt == 0 ? 1 : 1 - Math.exp(-16 * dt);
        a.slopeX += (Math.clamp(s*pitch + c*roll, -.80, .80) - a.slopeX) * follow;
        a.slopeZ += (Math.clamp(c*pitch - s*roll, -.80, .80) - a.slopeZ) * follow;
        a.footY += ((fl + fr + bl + br) * .25 - a.footY) * follow;
        return true;
    }

    private boolean occupied(Animal a, double x, double z) {
        for (Animal other : animals) {
            if (other == a || !other.placed) continue;
            double dx = x - other.x, dz = z - other.z;
            double clearance = a.bodyRadius + other.bodyRadius;
            if (dx * dx + dz * dz < clearance * clearance) return true;
        }
        return false;
    }

    private void choose(
            Animal a, LakeTerrain lake, double awayX, double awayZ, double packX, double packZ) {
        double best = -1e7;
        for (int i = 0; i < 18; i++) {
            double angle = rng.nextDouble() * Math.PI * 2,
                    dx = Math.sin(angle),
                    dz = Math.cos(angle);
            double reach = 2.2 + rng.nextDouble() * 6,
                    x = a.x + dx * reach,
                    z = a.z + dz * reach,
                    y = lake.ground(x, z);
            if (!clearPath(a, lake, angle, reach, true)) continue;
            double score =
                    rng.nextDouble() * .65
                            + .33 * Math.cos(angle - a.heading)
                            - .14 * Math.abs(y - a.y);
            if (a.activity == Activity.FLEE) score += 7 * (dx * awayX + dz * awayZ);
            else if (a.activity == Activity.WATER) score -= 1.2 * Math.abs(y - .4);
            else if (a.activity == Activity.FORAGE)
                score += 1.1 * Math.sin(x * .38 + z * .12) * Math.cos(z * .26);
            score += .7 * (dx * packX + dz * packZ);
            if (score > best) {
                best = score;
                a.targetX = x;
                a.targetZ = z;
            }
        }
    }

    public void upload(GraphicsDevice device) {
        for (int k = 0; k < 2; k++) {
            staging.clear();
            for (int i = 0; i < animals.length; i++) {
                Animal a = animals[i];
                if (!a.placed || a.bear != (k == 0)) continue;
                double gait = Math.round(31 * a.gait);
                double phase = 2 + gait + a.phase;
                staging.putFloat((float) a.x)
                        .putFloat((float) a.footY)
                        .putFloat((float) a.z)
                        .putFloat((float) (2 * i + a.size))
                        .putFloat((float) (phase * Math.cos(a.heading)))
                        .putFloat((float) (-phase * Math.sin(a.heading)));
            }
            visible[k] = staging.position() / 24;
            if (visible[k] > 0) {
                staging.flip();
                device.writeBuffer(transforms[k], staging);
            }
        }
    }

    public void draw(RenderPass pass) {
        for (int k = 0; k < 2; k++)
            if (visible[k] > 0) {
                models[k].draw(pass, transforms[k], visible[k]);
            }
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        for (SceneryMesh.Indexed model : models) if (model != null) model.dispose();
        for (Buffer b : transforms) if (b != null) b.dispose();
        disposed = true;
    }

}
