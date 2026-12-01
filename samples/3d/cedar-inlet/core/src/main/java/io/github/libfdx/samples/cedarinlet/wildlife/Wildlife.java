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
 * Local animal communities persist in world space. Empty insect habitats stay empty over open
 * water.
 */
public final class Wildlife implements Disposable {
    public enum Kind {
        TROUT,
        SWALLOW,
        BUTTERFLY,
        MOSQUITO
    }

    public static final int FISH_PASS = 7;
    static final int FIRST_MATERIAL = 40;
    private static final Kind[] KINDS = Kind.values();
    private static final int[] POPULATION = {32, 12, 18, 56};
    private static final double TAU = 2 * Math.PI;

    public static final class Animal {
        public double x, y, z, vx, vz, phase, size, bearing;
        double detour, turnTime;
    }

    private static final class Habitat {
        double x, y, z, age, opacity;
        boolean settled, active;
    }

    private final Animal[][] animals = new Animal[KINDS.length][];
    private final Habitat[][] habitats = new Habitat[KINDS.length][];
    private final Buffer[] buffers = new Buffer[KINDS.length];
    private final ByteBuffer[] staging = new ByteBuffer[KINDS.length];
    private final int[] first = new int[KINDS.length],
            count = new int[KINDS.length],
            visible = new int[KINDS.length];
    private final Random rng = new Random(713411);
    public boolean airborne = true, fish = true;
    private boolean disposed;

    public Wildlife() {
        for (Kind kind : KINDS) {
            int k = kind.ordinal();
            animals[k] = new Animal[POPULATION[k]];
            habitats[k] = new Habitat[kind == Kind.TROUT || kind == Kind.MOSQUITO ? 4 : 3];
            for (int i = 0; i < habitats[k].length; i++) habitats[k][i] = new Habitat();
            for (int i = 0; i < animals[k].length; i++) {
                Animal a = animals[k][i] = new Animal();
                a.size = .75 + .50 * rng.nextDouble();
                a.phase = rng.nextDouble() * TAU;
            }
        }
    }

    public void prepare(GraphicsDevice device, SceneryMesh mesh) {
        for (Kind kind : KINDS) {
            int k = kind.ordinal();
            first[k] = mesh.count();
            new WildlifeModels(mesh, FIRST_MATERIAL + k).build(kind);
            count[k] = mesh.count() - first[k];
            staging[k] =
                    ByteBuffer.allocateDirect(24 * POPULATION[k]).order(ByteOrder.nativeOrder());
            buffers[k] =
                    device.createBuffer(
                            BufferDescriptor.vertex(kind.name(), staging[k].capacity()));
        }
    }

    public void reset() {
        for (Habitat[] sites : habitats) for (Habitat h : sites) h.settled = false;
    }

    private void settle(Kind kind, int group, Habitat site, Canoe boat, LakeTerrain lake) {
        double radius = kind == Kind.SWALLOW ? 95 : kind == Kind.TROUT ? 23 : 32;
        boolean initial = !site.settled;
        site.active = false;
        for (int i = 0; i < 120; i++) {
            double angle = rng.nextDouble() * TAU, r = radius * Math.sqrt(rng.nextDouble());
            double x = boat.x + r * Math.cos(angle), z = boat.z + r * Math.sin(angle);
            // Resident groups at the cabin beside the launch, in their actual habitats.
            if (i == 0 && Math.hypot(boat.x - Canoe.DOCK_X, boat.z - Canoe.DOCK_Z) < 18) {
                if (kind == Kind.TROUT) {
                    x = 8.3 + 2.5 * group;
                    z = .5 + 2.2 * group;
                }
                if (kind == Kind.SWALLOW) {
                    x = -6 + 8 * group;
                    z = -25 - 18 * group;
                }
                if (kind == Kind.BUTTERFLY) {
                    z = 7 + 4 * group;
                    x = AlpineShore.coast(z) - 2.4;
                }
                if (kind == Kind.MOSQUITO) {
                    z = 3.8 + 2 * group;
                    x = AlpineShore.coast(z) - .18;
                }
            }
            double ground = lake.ground(x, z);
            if (kind == Kind.TROUT && lake.height(x, z) > -.95) continue;
            if (kind == Kind.BUTTERFLY
                    && (ground < .15 || ground > 6 || Landing.reserved(x, z, .15))) continue;
            if (kind == Kind.MOSQUITO
                    && (ground < -.65 || ground > 1.55 || Landing.reserved(x, z, .1))) continue;
            site.x = x;
            site.z = z;
            site.y = ground;
            site.active = true;
            break;
        }
        site.settled = true;
        site.age = initial && site.active ? 1 : 0;
        site.opacity = site.age;
        if (!site.active) {
            site.x = boat.x;
            site.z = boat.z;
            return;
        }
        int k = kind.ordinal();
        for (int i = group; i < animals[k].length; i += habitats[k].length) {
            Animal a = animals[k][i];
            double jitter = kind == Kind.SWALLOW ? 4.5 : kind == Kind.MOSQUITO ? .39 : 1.45;
            a.x = site.x + jitter * (rng.nextDouble() - .5);
            a.z = site.z + jitter * (rng.nextDouble() - .5);
            if (kind == Kind.TROUT && lake.height(a.x, a.z) > -.75) {
                a.x = site.x;
                a.z = site.z;
            }
            a.bearing = rng.nextDouble() * TAU;
            a.y =
                    kind == Kind.TROUT
                            ? -.48
                            : site.y
                                    + (kind == Kind.SWALLOW
                                            ? 9
                                            : kind == Kind.BUTTERFLY ? .65 : .88);
            a.vx = a.vz = 0;
            a.turnTime = 0;
        }
    }

    public void update(double time, double dt, Canoe boat, LakeTerrain lake) {
        for (Kind kind : KINDS) {
            if (!(kind == Kind.TROUT ? fish : airborne)) continue;
            int k = kind.ordinal();
            int groups = habitats[k].length;
            for (int group = 0; group < groups; group++) {
                Habitat h = habitats[k][group];
                double range = kind == Kind.SWALLOW ? 260 : kind == Kind.TROUT ? 90 : 57;
                h.age += dt;
                double traveled = Math.hypot(h.x - boat.x, h.z - boat.z);
                if (!h.settled || dt > 0 && (traveled > range || !h.active && h.age > 3 && traveled > 2)) {
                    settle(kind, group, h, boat, lake);
                    traveled = Math.hypot(h.x - boat.x, h.z - boat.z);
                }
                double visibility = Math.clamp((range - traveled) / (.25 * range), 0., 1.);
                visibility = Math.min(visibility, h.age);
                h.opacity = h.active ? visibility * visibility * (3 - 2 * visibility) : 0;
                if (!h.active || dt == 0) continue;
                for (int i = group; i < animals[k].length; i += groups) {
                    Animal a = animals[k][i];
                    if (kind == Kind.TROUT || kind == Kind.SWALLOW)
                        flock(kind, a, i, group, time, dt, h, boat, lake);
                    else insect(kind, a, i, time, dt, h, lake);
                }
            }
        }
    }

    private void flock(
            Kind kind,
            Animal a,
            int i,
            int group,
            double t,
            double dt,
            Habitat h,
            Canoe boat,
            LakeTerrain lake) {
        boolean fish = kind == Kind.TROUT;
        int k = kind.ordinal();
        double beat = t * (fish ? .32 : .12) + group * 2.21;
        double gx = h.x + (fish ? 2.8 : 21) * Math.sin(beat),
                gz = h.z + (fish ? 2.1 : 13) * Math.sin(beat * 1.35 + .81);
        double dx = gx - a.x, dz = gz - a.z;
        // Attraction to the group, alignment and short-range separation.
        double vx = 0, vz = 0, groupX = 0, groupZ = 0;
        int neighbors = 0;
        for (int n = group; n < animals[k].length; n += habitats[k].length) {
            if (n == i) continue;
            Animal b = animals[k][n];
            double x = b.x - a.x, z = b.z - a.z, r = x * x + z * z;
            if (r > (fish ? 9 : 144)) continue;
            vx += b.vx;
            vz += b.vz;
            groupX += x;
            groupZ += z;
            neighbors++;
            if (r < (fish ? .60 : 3.3)) {
                dx -= x * (fish ? 1.8 : 3.0) / Math.max(.045, r);
                dz -= z * (fish ? 1.8 : 3.0) / Math.max(.045, r);
            }
        }
        if (neighbors > 0) {
            dx += (.45 * vx + .25 * groupX) / neighbors;
            dz += (.45 * vz + .25 * groupZ) / neighbors;
        }
        double bx = a.x - boat.x, bz = a.z - boat.z, d = Math.hypot(bx, bz);
        double scare = (fish ? 4.8 : 11) + .42 * Math.abs(boat.speed);
        double alarm = Math.clamp(1 - d / scare, 0., 1.);
        dx += alarm * bx * 5;
        dz += alarm * bz * 5;
        double len = Math.max(.15, Math.hypot(dx, dz)),
                speed = fish ? .52 + 2.3 * alarm : 4.2 + alarm * 2;
        double response = 1 - Math.exp(-(fish ? 3. : 1.8) * dt);
        if (fish) {
            swim(a, i, dx, dz, speed, dt, lake);
        } else {
            a.vx += (speed * dx / len - a.vx) * response;
            a.vz += (speed * dz / len - a.vz) * response;
            a.x += a.vx * dt;
            a.z += a.vz * dt;
            a.bearing = turnToward(a.bearing, Math.atan2(a.vx, a.vz), 3.5 * dt);
        }
        double y =
                fish
                        ? Math.max(
                                lake.height(a.x, a.z) + .20,
                                -.39 - .14 * (1 + Math.sin(t * .64 + i)) - .58 * alarm)
                        : Math.max(
                                lake.ground(a.x, a.z) + 2.8,
                                Math.max(0, h.y) + 6.8 + 3 * Math.sin(beat + i * .35) + alarm * 3);
        a.y += (y - a.y) * (1 - Math.exp(-dt * (fish ? 2 : 3)));
        a.phase =
                (a.phase + dt * (fish ? 7 + 10 * alarm : 23 * (.55 + .45 * Math.cos(t * 1.1 + i))))
                        % TAU;
    }

    private static double turnToward(double heading, double target, double limit) {
        double delta = target - heading;
        return heading + Math.clamp(Math.atan2(Math.sin(delta), Math.cos(delta)), -limit, limit);
    }

    private static boolean swimClear(Animal a, LakeTerrain lake, double heading, double distance) {
        int steps = Math.max(1, (int) Math.ceil(distance / .16));
        double dx = Math.sin(heading) * distance / steps, dz = Math.cos(heading) * distance / steps;
        double bottom = Math.min(-.65, a.y - .12);
        for (int i = 1; i <= steps; i++)
            if (lake.height(a.x + i * dx, a.z + i * dz) >= bottom) return false;
        return true;
    }

    private static void swim(Animal a, int index, double dx, double dz, double speed, double dt, LakeTerrain lake) {
        double desired = Math.atan2(dx, dz);
        double look = .35 + .42 * speed;
        a.turnTime -= dt;
        if (a.turnTime <= 0 && !swimClear(a, lake, desired, look)) {
            // Keep a chosen side long enough to round a bank or a rock before seeking the school again.
            a.detour = a.bearing;
            int side = (index & 1) == 0 ? 1 : -1;
            boolean found = false;
            // A confined pool may only have room for a short first leg.
            for (double reach = look; !found && reach >= .16; reach *= .5) {
                for (int probe = 1; probe <= 11; probe++) {
                    int offset = (probe + 1) / 2 * ((probe & 1) == 0 ? -side : side);
                    double heading = desired + offset * Math.PI / 6;
                    if (swimClear(a, lake, heading, reach)) {
                        a.detour = heading;
                        found = true;
                        break;
                    }
                }
            }
            a.turnTime = .85;
        }
        if (a.turnTime > 0) desired = a.detour;
        a.bearing = turnToward(a.bearing, desired, dt * 3.2);
        speed *= Math.max(0, Math.cos(desired - a.bearing));
        double actual = Math.hypot(a.vx, a.vz);
        actual += (speed - actual) * (1 - Math.exp(-3 * dt));
        double travel = actual * dt;
        if (!swimClear(a, lake, a.bearing, travel) || !swimClear(a, lake, a.bearing, .16 + travel)) actual = 0;
        a.vx = actual * Math.sin(a.bearing);
        a.vz = actual * Math.cos(a.bearing);
        a.x += a.vx * dt;
        a.z += a.vz * dt;
    }

    private void insect(
            Kind kind, Animal a, int i, double t, double dt, Habitat h, LakeTerrain lake) {
        boolean bug = kind == Kind.MOSQUITO;
        double s = t * (bug ? 2.7 : .74) + i * 1.71,
                radius = bug ? .33 + .01 * (i % 9) : .65 + .17 * (i % 10);
        double x = h.x + radius * (Math.cos(s) + .35 * Math.sin(s * 2.37)),
                z = h.z + radius * (Math.sin(s * .81) + .28 * Math.cos(s * 2.63));
        double land = lake.ground(x, z);
        if (!bug && land < .1) {
            x = h.x;
            z = h.z;
            land = h.y;
        }
        double visiting = bug ? 1 : Math.clamp((Math.sin(t * .41 + i) + .6) * 2, 0., 1.);
        double y =
                Math.max(0, land)
                        + (bug
                                ? .78 + .21 * Math.sin(s * 1.8)
                                : .18 + visiting * (.43 + .27 * Math.sin(s * 1.3)));
        double follow = 1 - Math.exp(-dt * (bug ? 6.5 : 2.3));
        if (Math.hypot(x - a.x, z - a.z) > .01)
            a.bearing = turnToward(a.bearing, Math.atan2(x - a.x, z - a.z), (bug ? 7 : 3.5) * dt);
        a.x += (x - a.x) * follow;
        a.z += (z - a.z) * follow;
        a.y += (y - a.y) * follow;
        a.phase = (a.phase + dt * (bug ? 96 : 4 + visiting * 37)) % TAU;
    }

    public void upload(GraphicsDevice device) {
        for (Kind kind : KINDS) {
            int k = kind.ordinal();
            if (!(kind == Kind.TROUT ? fish : airborne)) {
                visible[k] = 0;
                continue;
            }
            ByteBuffer out = staging[k];
            out.clear();
            for (int i = 0; i < animals[k].length; i++) {
                double opacity = visibility(kind, i);
                if (opacity <= 0) continue;
                Animal a = animals[k][i];
                double phase = 2 + a.phase / TAU;
                out.putFloat((float) a.x)
                        .putFloat((float) a.y)
                        .putFloat((float) a.z)
                        .putFloat((float) (a.size + 2 * Math.round(63 * (1 - opacity))))
                        .putFloat((float) (phase * Math.cos(a.bearing)))
                        .putFloat((float) (-phase * Math.sin(a.bearing)));
            }
            visible[k] = out.position() / 24;
            if (visible[k] > 0) {
                out.flip();
                device.writeBuffer(buffers[k], out);
            }
        }
    }

    public void draw(RenderPass pass, boolean underwater) {
        for (int k = 0; k < KINDS.length; k++) {
            if ((k == Kind.TROUT.ordinal()) != underwater || visible[k] == 0) continue;
            pass.setVertexBuffer(1, buffers[k]);
            pass.draw(count[k], visible[k], first[k], 0);
        }
    }

    public Animal animal(Kind kind, int i) {
        return animals[kind.ordinal()][i];
    }

    public double visibility(Kind kind, int i) {
        int k = kind.ordinal();
        return habitats[k][i % habitats[k].length].opacity;
    }

    public boolean present(Kind kind, int i) {
        int k = kind.ordinal();
        return habitats[k][i % habitats[k].length].active;
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        for (Buffer buffer : buffers) if (buffer != null) buffer.dispose();
        disposed = true;
    }

}
