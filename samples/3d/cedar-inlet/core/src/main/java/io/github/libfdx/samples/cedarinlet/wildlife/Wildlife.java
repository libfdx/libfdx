package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.world.AlpineShore;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.CedarModels;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;

import java.util.Random;

/**
 * Local animal communities persist in world space. Empty insect habitats stay empty over open
 * water.
 */
public final class Wildlife implements Disposable {
    public enum Kind {
        TROUT("trout"),
        SWALLOW(null),
        BUTTERFLY("butterfly"),
        MOSQUITO("mosquito");

        final String model;

        Kind(String model) {
            this.model = model;
        }

    }

    public static final int FISH_PASS = 7;
    private static final Kind[] KINDS = Kind.values();
    // Two steep shelves at the launch and two deeper feeding lanes
    // east of the pier. Keep each resident school in its own reach.
    private static final double[] TROUT_X = {9.8, 9.6, 13.3, 14.9};
    private static final double[] TROUT_Z = {-3.2, 10.2, 4.9, 13.1};
    private static final int[] POPULATION = {32, 12, 18, 56};
    private static final float[] LOD_SPACING = {.032f, .022f, .0035f, .00075f};
    private static final double TAU = 2 * Math.PI;

    public static final class Animal {
        public double x, y, z, vx, vz, phase, size, bearing;
        double detour, turnTime, turnRate, pitch, bank, fold, beat, windBend;
        int birdLevel=2;
        boolean distant, avoidingShallows;
    }

    private static final class Habitat {
        double x, y, z, age, opacity;
        boolean settled, active;
    }

    private final Animal[][] animals = new Animal[KINDS.length][];
    private final Habitat[][] habitats = new Habitat[KINDS.length][];
    private final AnimalInstances[] models = new AnimalInstances[KINDS.length];
    private final BirdFlight[] flights = new BirdFlight[POPULATION[Kind.SWALLOW.ordinal()]];
    private BirdRenderer birds;
    private int prepared;
    private double sceneTime;
    private final Random rng = new Random(713411);
    public boolean airborne = true, fish = true;
    private boolean disposed;

    public Wildlife() {
        for(int i=0;i<flights.length;i++) flights[i]=new BirdFlight(i);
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

    /** Build one animal or one bird detail level at a time on the device thread. */
    public boolean prepareNext(GraphicsDevice device, SceneryMesh mesh, CedarModels library) {
        if (prepared == KINDS.length) return true;
        int k = prepared;
        Kind kind = KINDS[k];
        if (kind == Kind.SWALLOW) {
            if (birds == null) birds = new BirdRenderer();
            if (!birds.prepareNext(device, mesh, library, flights.length)) return false;
        } else {
            int first = mesh.count();
            library.append(mesh, kind.model);
            models[k] = new AnimalInstances(device, mesh.distanceModel(device, first, LOD_SPACING[k], 1.7f), kind.name(), POPULATION[k]);
        }
        return ++prepared == KINDS.length;
    }

    public void reset() {
        for (BirdFlight flight : flights)
            flight.release();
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
                    x = TROUT_X[group];
                    z = TROUT_Z[group];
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
            if (kind == Kind.TROUT && (lake.height(x, z) > -.95 || Landing.hitsPile(x, z, .44))) continue;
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
            if (kind == Kind.SWALLOW) {
                flights[i].settle(a, site.x, site.z, lake);
                continue;
            }
            double jitter = kind == Kind.MOSQUITO ? .39 : 1.45;
            a.x = site.x + jitter * (rng.nextDouble() - .5);
            a.z = site.z + jitter * (rng.nextDouble() - .5);
            if (kind == Kind.TROUT && (lake.height(a.x, a.z) > -.75 || Landing.hitsPile(a.x, a.z, .35 * a.size))) {
                a.x = site.x;
                a.z = site.z;
            }
            a.bearing = rng.nextDouble() * TAU;
            if (kind == Kind.TROUT) {
                a.pitch = 0;
                double course = schoolCourse(sceneTime, group, i / habitats[k].length);
                a.bearing = Math.atan2(2.8 * Math.cos(course), -2.2 * Math.sin(course));
            }
            a.y =
                    kind == Kind.TROUT
                            ? -.48
                            : site.y + (kind == Kind.BUTTERFLY ? .65 : .88);
            a.vx = a.vz = 0;
            a.turnTime = a.turnRate = 0;
        }
    }

    public void update(double time, double dt, Canoe boat, LakeTerrain lake) {
        sceneTime = time;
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
                if (kind == Kind.TROUT) {
                    // Keep obstacle and neighbour steering responsive through a slow render frame.
                    int steps = Math.max(1, (int) Math.ceil(dt * 30 - 1e-6));
                    double step = dt / steps;
                    for (int n = 0; n < steps; n++)
                        for (int i = group; i < animals[k].length; i += groups)
                            school(animals[k][i], i, group, time - (steps - n - 1) * step, step, h, boat, lake);
                    continue;
                }
                for (int i = group; i < animals[k].length; i += groups) {
                    Animal a = animals[k][i];
                    if (kind == Kind.SWALLOW)
                        flights[i].update(a, dt, lake, boat);
                    else insect(kind, a, i, time, dt, h, lake);
                }
            }
        }
    }

    private static double schoolCourse(double time, int group, int slot) {
        return time * .22 + group * 2.21 + (slot - 3.5) * .16;
    }

    private void school(
            Animal a,
            int i,
            int group,
            double t,
            double dt,
            Habitat h,
            Canoe boat,
            LakeTerrain lake) {
        int k = Kind.TROUT.ordinal();
        int slot = i / habitats[k].length;
        double course = schoolCourse(t, group, slot), sn = Math.sin(course), cs = Math.cos(course);
        double lane = ((slot % 3) - 1) * .46;
        // Follow a tangent around the habitat. Each trout has room alongside its neighbours.
        double dx = h.x + (2.8 + lane) * sn + 1.55 * cs - a.x;
        double dz = h.z + (2.2 + lane) * cs - 1.22 * sn - a.z;
        // Attraction to the group, alignment and short-range separation.
        double vx = 0, vz = 0, groupX = 0, groupZ = 0;
        int neighbors = 0;
        double clearance = 0;
        for (int n = 0; n < animals[k].length; n++) {
            if (n == i || !habitats[k][n % habitats[k].length].active) continue;
            Animal b = animals[k][n];
            double x = b.x - a.x, z = b.z - a.z, r = x * x + z * z;
            if (r > 9) continue;
            // Leave vertical clearance at closest approach, even across schools.
            if (r < 2.25) {
                double u = b.vx - a.vx, v = b.vz - a.vz;
                double lead = Math.clamp(-(x * u + z * v) / (.001 + u * u + v * v), 0., .58);
                double lx = x + lead * u, lz = z + lead * v;
                double spread = Math.max(0., 1 - (lx * lx + lz * lz) / .41);
                double dy = a.y - b.y;
                double vertical = Math.max(0., .31 - Math.abs(dy));
                clearance += (dy > 0 || dy == 0 && i > n ? 1 : -1) * spread * vertical;
            }
            if (n % habitats[k].length != group) continue;
            vx += b.vx;
            vz += b.vz;
            groupX += x;
            groupZ += z;
            neighbors++;
            if (r < 1.) {
                double separation = 1.4 * (1 - r) * (1 - r) / Math.max(.12, r);
                dx -= x * separation;
                dz -= z * separation;
            }
        }
        if (neighbors > 0) {
            dx += (.45 * vx + .25 * groupX) / neighbors;
            dz += (.45 * vz + .25 * groupZ) / neighbors;
        }
        double bx = a.x - boat.x, bz = a.z - boat.z, d = Math.hypot(bx, bz);
        double scare = 4.8 + .42 * Math.abs(boat.speed);
        double alarm = Math.clamp(1 - d / scare, 0., 1.);
        dx += alarm * bx * 5;
        dz += alarm * bz * 5;
        swim(a, i, dx, dz, .61 + .08 * a.size + 1.95 * alarm, dt, lake);
        // Lift ahead of a steep bank while both ends of the body are still clear.
        double nose = .34 * a.size;
        double fx = nose * Math.sin(a.bearing), fz = nose * Math.cos(a.bearing);
        double bed = Math.max(lake.height(a.x, a.z), Math.max(lake.height(a.x + fx, a.z + fz), lake.height(a.x - fx, a.z - fz)));
        // Fish working a drop-off range deeper than those grazing a shallow shelf.
        double reach = Math.clamp((-.9 - bed) * .31, 0., 1.54);
        double foraging = .50 + .28 * Math.sin(.26 * t + 2.94 * group) + .12 * Math.sin(.46 * t + i);
        double level = -.45 - .079 * ((slot * 3 + group) % 8) - reach * foraging
                - .10 * Math.sin(t * .64 + i) - .54 * alarm;
        double depth = level + Math.clamp(clearance * 2.8, -.36, .36);
        double y = Math.min(-.33, Math.max(bed + .20, depth));
        double rise = Math.clamp(y - a.y, -.65, 1.06);
        double speed = Math.hypot(a.vx, a.vz);
        // The pectoral fins lift the body without pointing the whole fish into the flow.
        double pitch = Math.clamp(Math.atan2(1.32 * rise, Math.max(.5, speed)), -.33, .33);
        a.pitch += (pitch - a.pitch) * (1 - Math.exp(-4 * dt));
        a.y += rise * (1 - Math.exp(-2 * dt));
        a.phase = (a.phase + dt * (3.8 + 4.1 * speed)) % TAU;
    }

    private static double turnToward(double heading, double target, double limit) {
        double delta = target - heading;
        return heading + Math.clamp(Math.atan2(Math.sin(delta), Math.cos(delta)), -limit, limit);
    }

    private static boolean swimClear(Animal a, LakeTerrain lake, double heading, double distance) {
        int steps = Math.max(1, (int) Math.ceil(distance / .16));
        double dx = Math.sin(heading) * distance / steps, dz = Math.cos(heading) * distance / steps;
        double bottom = Math.min(-.65, a.y - .23);
        // The turning envelope contains the tail at full stroke and the spread of the paired fins.
        for (int i = 1; i <= steps; i++) {
            double x = a.x + i * dx, z = a.z + i * dz;
            if (Landing.hitsPile(x, z, .35 * a.size) || lake.height(x, z) >= bottom) return false;
        }
        return true;
    }

    private static double clearCourse(Animal a, int index, LakeTerrain lake, double desired, double look) {
        int side = Math.abs(a.turnRate) > .18 ? (int) Math.signum(a.turnRate) : 1 - 2 * (index & 1);
        // A confined pool may only have room for a short first leg.
        for (double reach = look; reach >= .16; reach *= .5) {
            for (int probe = 0; probe <= 12; probe++) {
                int offset = (probe + 1) / 2 * ((probe & 1) == 0 ? -side : side);
                double heading = desired + offset * Math.PI / 6;
                if (swimClear(a, lake, heading, reach)) return heading;
            }
        }
        return a.bearing;
    }

    private static void swim(Animal a, int index, double dx, double dz, double speed, double dt, LakeTerrain lake) {
        double desired = dx * dx + dz * dz > .01 ? Math.atan2(dx, dz) : a.bearing;
        a.turnTime -= dt;
        if (a.turnTime <= 0) {
            double look = .50 + .64 * speed;
            a.avoidingShallows = !swimClear(a, lake, desired, look) || !swimClear(a, lake, a.bearing, look * .75);
            if (a.avoidingShallows) a.detour = clearCourse(a, index, lake, desired, look);
            // Hold the escape course through the turn. Stagger the longer terrain checks in clear water.
            a.turnTime = a.avoidingShallows ? 1.2 : .12 + (index & 3) * .017;
        }
        if (a.avoidingShallows) desired = a.detour;
        double error = Math.atan2(Math.sin(desired - a.bearing), Math.cos(desired - a.bearing));
        // Finish an established turn when the target passes directly behind the fish.
        if (Math.abs(error) > 2.75 && Math.abs(a.turnRate) > .24) error = Math.copySign(Math.abs(error), a.turnRate);
        double limit = .83 + .34 * speed, acceleration = 1.9 + .60 * speed;
        double wanted = Math.clamp(1.65 * error, -limit, limit), previous = a.turnRate;
        a.turnRate += Math.clamp(wanted - previous, -acceleration * dt, acceleration * dt);
        a.bearing += .5 * (previous + a.turnRate) * dt;
        speed *= .60 + .40 * Math.max(0, Math.cos(error));
        double actual = Math.hypot(a.vx, a.vz);
        if (!swimClear(a, lake, a.bearing, .24 + .45 * actual)) speed *= .28;
        actual += (speed - actual) * (1 - Math.exp(-2.6 * dt));
        double travel = actual * dt;
        if (!swimClear(a, lake, a.bearing, .16 + travel)) actual = 0;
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

    public void upload(GraphicsDevice device, Camera camera, float focal) {
        for (Kind kind : KINDS) {
            int k = kind.ordinal();
            if (kind == Kind.SWALLOW) {
                if (airborne)
                    for (int i = 0; i < flights.length; i++) {
                        double alpha = visibility(kind, i);
                        if (alpha > 0) birds.put(camera, focal, i, animals[k][i], alpha, sceneTime);
                    }
                birds.upload(device);
                continue;
            }
            if (!(kind == Kind.TROUT ? fish : airborne)) {
                models[k].upload(device);
                continue;
            }
            for (int i = 0; i < animals[k].length; i++) {
                double opacity = visibility(kind, i);
                if (opacity <= 0) continue;
                Animal a = animals[k][i];
                // The rotation's length stores a swim cycle in [2, 3). Space tilt
                // codes four units apart to leave room for float rounding.
                double phase = 2 + a.phase / TAU;
                if (kind == Kind.TROUT) phase += 4 * (128 + Math.round(256 * a.pitch));
                a.distant = models[k].model.distant(camera, focal, a.x, a.y, a.z, a.size, a.distant);
                models[k].put(a.distant, a.x, a.y, a.z, a.size + 2 * Math.round(63 * (1 - opacity)),
                        phase * Math.cos(a.bearing), -phase * Math.sin(a.bearing));
            }
            models[k].upload(device);
        }
    }

    public void draw(RenderPass pass, boolean underwater) {
        for (int k = 0; k < KINDS.length; k++) {
            if (models[k]!=null && (k == Kind.TROUT.ordinal()) == underwater) models[k].draw(pass);
        }
        if (!underwater) birds.draw(pass);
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
        if (birds != null) birds.dispose();
        for (var model : models) if (model != null) model.dispose();
        disposed = true;
    }

}
