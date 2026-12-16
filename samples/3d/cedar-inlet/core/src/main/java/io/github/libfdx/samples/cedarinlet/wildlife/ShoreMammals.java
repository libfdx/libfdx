package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.GlbGeometry;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.world.AlpineShore;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.ModelGeometry;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.nio.ByteBuffer;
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
        private double homeX, homeZ, waterTime, waterX, waterZ, bankHeading, nextSearch;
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
                gait,
                pivot,
                rest;
        public Activity activity = Activity.TRAVEL;
        public boolean placed;
        private boolean distant, approaching;
        private final Random decisions;

        Animal(boolean bear, int family, Random rng, int index) {
            // A detour in one territory must not reroll the behaviour of a distant pack.
            decisions = new Random(0x9ad34L + index);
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

    // Seed territories on surveyed land. Placement still checks obstacles, other
    // residents and paw support before accepting a home.
    private static final double[][] HABITAT = {
        {-8, -24}, {110, -176}, {-11.4, 8.4}, {-19.4, 10.1}, {-17.1, 9.8},
        {80.7, -178}, {75.2, -182.3}, {78, -179}
    };
    public static final int HABITAT_COUNT = HABITAT.length;
    public final Animal[] animals = new Animal[HABITAT_COUNT];
    private final Random rng = new Random(0x9ad34);
    private final AnimalInstances[] models = new AnimalInstances[2];
    private MammalFooting pads;
    private boolean disposed;

    public ShoreMammals() {
        for (int i = 0; i < animals.length; i++)
            animals[i] = new Animal(i < 2, i < 2 ? -1 : i < 5 ? 0 : 1, rng, i);
    }

    public void bind(ShaderParameterLayout layout) {
        pads.bind(layout);
    }

    public void writePoses(ShaderParameterBlock block, ShoreMammals herd, Camera camera, LakeTerrain lake, float time) {
        pads.update(block, herd, camera, lake, time);
    }

    public void prepare(GraphicsDevice device, SceneryMesh mesh, byte[] shapes, ByteBuffer gaits) {
        pads = new MammalFooting();
        var scene = new GlbGeometry(shapes);
        for (int k = 0; k < 2; k++) {
            int first = mesh.count();
            var model = new ModelGeometry(scene, k == 0 ? "brown-bear" : "grey-wolf");
            var weights = pads.prepare(k, model, gaits);
            var gait = model.triangles.attribute("_GAIT", 1);
            for (int i = 0; i < model.triangles.cornerCount(); i++) {
                int id = model.triangles.index(i);
                mesh.vertex(model.position(id), model.normal(id), model.uv.get(id, 0), model.uv.get(id, 1),
                        44 + k, weights[(int) gait.get(id, 0)]);
            }
            models[k] = new AnimalInstances(device, mesh.distanceModel(device, first, .075f, 2.5f),
                    "Resident mammal transforms", HABITAT.length);
        }
    }

    private static boolean passable(
            Animal a, LakeTerrain lake, double x, double z, double oldY, double step) {
        double ground = lake.pawGround(x, z);
        return ground > .11
                && ground < 1600
                && Math.abs(ground - oldY) < .25 + .60 * step
                && !lake.nearTrunk(x, z, .55)
                && lake.height(x, z) - ground < .28
                && !AlpineShore.inBuilding(x, z, a.bodyRadius)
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
                    if (y < .35 || !passable(a, lake, x, z, y, 1) || occupied(a, x, z)) continue;
                    if (!footing(a, lake, x, z, a.heading, 0, true)) continue;
                    a.homeX = x;
                    a.homeZ = z;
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
                    // Give littermates room to turn at close quarters. Regroup
                    // more strongly after an obstacle separates the pack.
                    double attraction = Math.clamp((range - 3.25) / 3, -2., 2.);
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
            boolean drinking = a.activity == Activity.WATER && a.speed < .28
                    && reachesWater(a, lake, a.x, a.z, a.heading);
            if (a.nextSearch > 0) a.nextSearch -= dt;
            if (a.waterTime > 0) a.waterTime -= dt;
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
                                : a.thirst > .72 || a.waterTime > 0 && a.thirst > .30
                                        ? Activity.WATER
                                        : a.fatigue > .77
                                                ? Activity.REST
                                                : a.hunger > .5 ? Activity.FORAGE : Activity.TRAVEL;
                if (a.activity != Activity.WATER) a.waterTime = 0;
                if (a.activity == Activity.WATER && a.thirst > .81 && a.waterTime <= 0 && a.nextSearch <= 0)
                    seekBank(a, lake, boat);
                boolean wasApproaching = a.approaching;
                a.approaching = a.activity == Activity.WATER && (drinking || lineUp(a, lake));
                if (!a.approaching && (wasApproaching || a.activity != previous
                        || Math.hypot(a.targetX - a.x, a.targetZ - a.z) < 1.
                        || a.activity == Activity.FLEE))
                    choose(
                            a,
                            lake,
                            awayX,
                            awayZ,
                            packX / Math.max(1, pack),
                            packZ / Math.max(1, pack));
                a.decision = .45 + a.decisions.nextDouble() * .7;
            }
            double dx = a.targetX - a.x, dz = a.targetZ - a.z, d = Math.hypot(dx, dz);
            if (a.activity != Activity.FLEE && pack > 0 && a.waterTime <= 0 && !a.approaching) {
                dx += .72 * packX / pack;
                dz += .72 * packZ / pack;
            }
            double desired = Math.atan2(dx, dz);
            double speed =
                    switch (a.activity) {
                        case FLEE -> a.bear ? 2.6 : 3.1;
                        case REST -> 0;
                        case WATER -> drinking ? 0 : a.approaching ? Math.min(.80, d * 2.8) : .85;
                        case FORAGE -> d < 1.5 ? .08 : .56;
                        case TRAVEL -> a.bear ? .73 : 1.16;
                    };
            if (a.activity == Activity.WATER && drinking) desired = a.heading;
            else if (a.approaching && d < .12) desired = a.bankHeading;
            double look = .55 + speed * .4;
            if (a.approaching) look = Math.min(look, d);
            if (a.detourTime <= 0 && speed > .1 && !clearPath(a, lake, desired, look, true))
                detour(a, lake, desired, look);
            if (a.detourTime > 0) desired = a.detourHeading;
            double turn = Math.atan2(Math.sin(desired - a.heading), Math.cos(desired - a.heading));
            double rotation = Math.clamp(turn, -dt * 2.6, dt * 2.6);
            a.heading += rotation;
            speed *= Math.max(0, Math.cos(desired - a.heading));
            a.speed += (speed - a.speed) * (1 - Math.exp(-3.5 * dt));
            double step = dt * a.speed;
            double x = a.x + Math.sin(a.heading) * step, z = a.z + Math.cos(a.heading) * step;
            if (clearPath(a, lake, a.heading, step, false) && footing(a, lake, x, z, a.heading, dt, true)) {
                a.x = x;
                a.z = z;
                a.y = lake.pawGround(x, z);
            } else {
                a.speed = 0;
                footing(a, lake, a.x, a.z, a.heading, dt, true);
                if (a.detourTime <= 0) detour(a, lake, desired, look);
            }
            // Brake on reaching the edge. Only a settled animal can drink,
            // and a turn or an obstacle can leave the muzzle over dry ground.
            if (drinking && a.activity == Activity.WATER && a.speed < .05
                    && reachesWater(a, lake, a.x, a.z, a.heading))
                a.thirst = Math.max(0, a.thirst - dt * .13);
            advanceGait(a, rotation, dt);
        }
    }

    static void advanceGait(Animal a, double rotation, double dt) {
        // An animal changing direction can turn through 150 degrees per second with
        // almost no forward motion. Keep stepping and reserve lying down for rest.
        if (dt <= 0) return;
        double stride = (a.bear ? 2.02 : .932) * a.size;
        double turnRate = rotation / dt;
        double cadence = Math.max(a.speed / stride, Math.abs(turnRate) * 1.05);
        if (cadence > 0) {
            cadence = Math.max(.50 / stride, cadence);
            a.phase = (a.phase + dt * cadence) % 1;
        }
        double follow = 1 - Math.exp(-6 * dt);
        double translation = cadence > 0 ? a.speed / (cadence * stride) : 0;
        a.gait += (Math.min(1, translation) - a.gait) * follow;
        double pivot = (1 - a.gait) * turnRate / Math.max(.55, cadence);
        a.pivot += (pivot - a.pivot) * (1 - Math.exp(-13 * dt));
        boolean settled = a.activity == Activity.REST && a.speed < .03 && Math.abs(turnRate) < .07;
        a.rest = Math.clamp(a.rest + dt * (settled ? .8 : -2.5), 0, 1);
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
            if (!passable(a, lake, x, z, oldY, next - travelled) || occupied(a, x, z)) return false;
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
        // Translate the old support plane with the body before damping changes of
        // slope. Otherwise a downhill run can use up the entire paw correction.
        a.footY += a.slopeX * (x - a.x) + a.slopeZ * (z - a.z);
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

    // Test the ground and obstacles below the muzzle, with the paws still on land.
    private static boolean reachesWater(Animal a, LakeTerrain lake, double x, double z, double angle) {
        double reach = a.size * (a.bear ? 1.15 : .82);
        return lake.pawGround(x, z) < .68
                && lake.height(x + Math.sin(angle) * reach, z + Math.cos(angle) * reach) <= 0;
    }

    private boolean lineUp(Animal a, LakeTerrain lake) {
        if (Math.abs(lake.distanceToBank(a.x, a.z)) > 5.6) return false;
        double best = 4.3;
        boolean found = false;
        // A route to the centre alone could put the front paws in the lake.
        // Approach along a clear line that fits the animal facing the water.
        for (int i = 0; i < 24; i++) {
            double angle = a.heading + i * Math.PI / 12;
            double sn = Math.sin(angle), cs = Math.cos(angle);
            double penalty = .25 * (1 - Math.cos(angle - a.heading));
            for (double d = 0; d + penalty < best; d += .10) {
                double x = a.x + sn * d, z = a.z + cs * d;
                if (!reachesWater(a, lake, x, z, angle)) continue;
                if (!footing(a, lake, x, z, angle, 0, false) || !clearPath(a, lake, angle, d, true)) break;
                a.targetX = x;
                a.targetZ = z;
                a.bankHeading = angle;
                best = d + penalty;
                found = true;
                break;
            }
        }
        if (found) {
            a.waterX = a.targetX;
            a.waterZ = a.targetZ;
            a.waterTime = 10;
        }
        return found;
    }

    // After a prolonged local search, look for a safe stretch of bank in
    // several directions. Keep using normal short-range obstacle avoidance.
    private static void seekBank(Animal a, LakeTerrain lake, Canoe boat) {
        double sight = (a.bear ? 14 : 21) + Math.abs(boat.speed) * 1.3;
        double best = Double.POSITIVE_INFINITY;
        a.waterTime = 0;
        a.nextSearch = 4;
        for (int i = 0; i < 32; i++) {
            double angle = i * (Math.PI / 16) + a.heading;
            double sn = Math.sin(angle), cs = Math.cos(angle);
            for (double d = 1; d < 52 && d < best; d += .75) {
                double x = a.x + sn * d, z = a.z + cs * d;
                double bank = lake.distanceToBank(x, z);
                if (bank > 0) break;
                if (bank < -1.15 || Math.hypot(boat.x - x, boat.z - z) < sight) continue;
                double y = lake.pawGround(x, z);
                if (y >= .69 || !passable(a, lake, x, z, y, 0)) continue;
                double cost = d + 2 * Math.abs(y - .36) + .64 * Math.abs(bank + .6);
                if (cost < best) {
                    best = cost;
                    a.waterX = x;
                    a.waterZ = z;
                    a.waterTime = 18;
                }
                break;
            }
        }
    }

    private void choose(
            Animal a, LakeTerrain lake, double awayX, double awayZ, double packX, double packZ) {
        // Outside the local territory, prefer a heading back toward familiar
        // cover. A frightened or thirsty animal is still free to leave.
        double home = Math.hypot(a.x - a.homeX, a.z - a.homeZ);
        double returnBias = a.family < 0 || a.activity == Activity.FLEE || a.waterTime > 0
                ? 0 : .24 * Math.clamp((home - 12) / 5, 0., 1.);
        double best = -1e7;
        for (int i = 0; i < 18; i++) {
            double angle = a.decisions.nextDouble() * Math.PI * 2,
                    dx = Math.sin(angle),
                    dz = Math.cos(angle);
            double reach = 2.2 + a.decisions.nextDouble() * 6,
                    x = a.x + dx * reach,
                    z = a.z + dz * reach,
                    y = lake.ground(x, z);
            if (!clearPath(a, lake, angle, reach, true)) continue;
            double score =
                    a.decisions.nextDouble() * .65
                            + .33 * Math.cos(angle - a.heading)
                            - .14 * Math.abs(y - a.y);
            if (a.activity == Activity.FLEE) score += 7 * (dx * awayX + dz * awayZ);
            else if (a.activity == Activity.WATER) {
                score -= 1.2 * Math.abs(y - .4);
                if (a.waterTime > 0) score -= .6 * Math.hypot(x - a.waterX, z - a.waterZ);
            } else if (a.activity == Activity.FORAGE)
                score += 1.1 * Math.sin(x * .38 + z * .12) * Math.cos(z * .26);
            if (returnBias > 0) score -= returnBias * Math.hypot(x - a.homeX, z - a.homeZ);
            if (a.waterTime <= 0) score += .7 * (dx * packX + dz * packZ);
            if (score > best) {
                best = score;
                a.targetX = x;
                a.targetZ = z;
            }
        }
    }

    public void upload(GraphicsDevice device, Camera camera, float focal) {
        upload(device, camera, focal, this);
    }

    /** Borrow the supplied simulation's poses for this frame, using this renderer's existing models. */
    public void upload(GraphicsDevice device, Camera camera, float focal, ShoreMammals simulation) {
        Animal[] animals = simulation.animals;
        for (int i = 0; i < animals.length; i++) {
            Animal a = animals[i];
            if (!a.placed) continue;
            AnimalInstances batch = models[a.bear ? 0 : 1];
            a.distant = batch.model.distant(camera, focal, a.x, a.footY, a.z, a.size, a.distant);
            batch.put(a.distant, a.x, a.footY, a.z, 2 * i + a.size, Math.cos(a.heading), -Math.sin(a.heading));
        }
        for (var model : models) model.upload(device);
    }

    public void draw(RenderPass pass) {
        for (var model : models) model.draw(pass);
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        for (var model : models) if (model != null) model.dispose();
        disposed = true;
    }

}
