package io.github.libfdx.samples.cedarinlet.wildlife;

import io.github.libfdx.samples.cedarinlet.world.BirdPerches;
import io.github.libfdx.samples.cedarinlet.world.BirdPerches.Site;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import static java.lang.Math.*;

/** A bird leaves a support, banks around a feeding circuit, flares and settles on a free support. */
final class BirdFlight {
    enum Stage { CRUISE, LAND, REST, LAUNCH }
    private static final double TAU = 2 * PI;
    private static final BirdPerches.Kind[] KINDS = BirdPerches.Kind.values();
    private final int index;
    private final double radius, width, gate, height, omega;
    private final Sample point = new Sample(), gatePoint = new Sample(), arrivalGate = new Sample();
    private final Leg landing = new Leg(), launch = new Leg();
    Stage stage = Stage.CRUISE;
    Site home, destination;
    private double cx, cy, cz, nx, nz, rightX, rightZ;
    private double age, duration, restHeading, launchHeading, clock, flushStart = -1, flushHeading;
    private int circuit, layout;

    BirdFlight(int index) {
        this.index = index;
        radius = 5.2 + (index * 7 % 11) * .56;
        width = radius * (.74 + .045 * (index % 4));
        gate = radius + 4.1;
        height = 3.1 + (index % 4) * .63;
        omega = (4.4 + (index * 3 % 7) * .29) / radius;
    }

    private static final class Sample {
        double x, y, z, vx, vy, vz, ax, ay, az;

        void still(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            vx = vy = vz = ax = ay = az = 0;
        }
    }

    // Quintic Hermite segments match the position, velocity and acceleration of the feeding circuit.
    private static final class Leg {
        final double[][] c = new double[3][6];
        double seconds;

        void join(Sample a, Sample b, double seconds) {
            this.seconds = seconds;
            axis(c[0], a.x, b.x, a.vx, b.vx, a.ax, b.ax);
            axis(c[1], a.y, b.y, a.vy, b.vy, a.ay, b.ay);
            axis(c[2], a.z, b.z, a.vz, b.vz, a.az, b.az);
        }

        private void axis(double[] c, double a, double b, double va, double vb, double aa, double ab) {
            c[0] = a;
            c[1] = seconds * va;
            c[2] = .5 * seconds * seconds * aa;
            double d = b - a - c[1] - c[2], v = seconds * vb - c[1] - 2 * c[2],
                   j = seconds * seconds * ab - 2 * c[2];
            c[3] = 10 * d - 4 * v + .5 * j;
            c[4] = -15 * d + 7 * v - j;
            c[5] = 6 * d - 3 * v + .5 * j;
        }

        private static double pos(double[] c, double t) {
            return c[0] + t * (c[1] + t * (c[2] + t * (c[3] + t * (c[4] + t * c[5]))));
        }

        private double speed(double[] c, double t) {
            return (c[1] + t * (2 * c[2] + t * (3 * c[3] + t * (4 * c[4] + 5 * t * c[5])))) / seconds;
        }

        private double accel(double[] c, double t) {
            return (2 * c[2] + t * (6 * c[3] + t * (12 * c[4] + 20 * t * c[5]))) / (seconds * seconds);
        }

        void at(double t, Sample p) {
            p.x = pos(c[0], t);
            p.y = pos(c[1], t);
            p.z = pos(c[2], t);
            p.vx = speed(c[0], t);
            p.vy = speed(c[1], t);
            p.vz = speed(c[2], t);
            p.ax = accel(c[0], t);
            p.ay = accel(c[1], t);
            p.az = accel(c[2], t);
        }

    }

    void release() {
        if (home != null) home.release(index);
        if (destination != null) destination.release(index);
        home = destination = null;
    }

    void settle(Wildlife.Animal a, double x, double z, LakeTerrain lake) {
        release();
        circuit = 0;
        clock = index * .83;
        flushStart = -1;
        Site best = null;
        int bestLayout = 0;
        double score = Double.POSITIVE_INFINITY;
        for (int n = 0; n < lake.perches.size(); n++) {
            Site s = lake.perches.get(n);
            double r = hypot(s.x - x, s.z - z);
            if (!s.available(index) || r > 108) continue;
            double value = r + (s.kind == KINDS[index % KINDS.length] ? 0 : 60) + 12 * hash(n, index);
            if (value >= score) continue;
            int route = clearLayout(s, lake);
            if (route < 0) continue;
            best = s;
            bestLayout = route;
            score = value;
        }
        if (best != null) {
            home = destination = best;
            best.occupy(index);
            configure(home, bestLayout);
            landingAt(home);
            departure();
        } else {
            double theta = index * 2.40;
            setOffshoreFrame(x + 8 * sin(theta), 1.5, z + 8 * cos(theta));
            for (int n = 0; n < 48; n++) {
                orbit(TAU * n / 48., point);
                cy = max(cy, lake.height(point.x, point.z) + 1.);
            }
            while (!clearOrbit(lake))
                cy += 1.;
        }
        stage = Stage.CRUISE;
        duration = cruiseTime();
        age = duration * (.08 + .80 * hash(index, 7));
        if (home != null && index % 4 == 1) {
            stage = Stage.REST;
            duration = restTime();
            age = .29 * duration;
        }
        pose(a, 0);
    }

    private static double hash(int n, int seed) {
        int h = (n + 1) * 0x45d9f3b ^ (seed + 13) * 0x27d4eb2d;
        h ^= h >>> 16;
        return (h & 65535) / 65536.;
    }

    private int clearLayout(Site site, LakeTerrain lake) {
        for (int option = 0; option < 6; option++) {
            configure(site, option);
            if (!clearOrbit(lake)) continue;
            landingAt(site);
            departure();
            if (clear(landing, site, lake) && clear(launch, site, lake)) return option;
        }
        return -1;
    }

    private boolean clearOrbit(LakeTerrain lake) {
        for (int j = 0; j < 64; j++) {
            orbit(TAU * j / 64., point);
            if (!lake.birdClear(point.x, point.y, point.z, .24)) return false;
        }
        return true;
    }

    private void setOffshoreFrame(double x, double y, double z) {
        cx = x;
        cy = y;
        cz = z;
        double angle = index * 2.40;
        nx = sin(angle);
        nz = cos(angle);
        rightX = nz;
        rightZ = -nx;
    }

    private void configure(Site site, int option) {
        layout = option;
        cx = site.x;
        cy = site.y;
        cz = site.z;
        double turn = option < 2 ? 0 : option < 4 ? .70 : -.70;
        nx = site.outX * cos(turn) - site.outZ * sin(turn);
        nz = site.outX * sin(turn) + site.outZ * cos(turn);
        int side = ((option + index) & 1) == 0 ? 1 : -1;
        rightX = side * nz;
        rightZ = -side * nx;
    }

    private void orbit(double angle, Sample p) {
        double s = sin(angle), c = cos(angle), u = gate + radius * s, v = width * (1 - c);
        p.x = cx + u * nx + v * rightX;
        p.z = cz + u * nz + v * rightZ;
        p.y = cy + height + .68 * s * s * s * s;
        p.vx = omega * (radius * c * nx + width * s * rightX);
        p.vz = omega * (radius * c * nz + width * s * rightZ);
        p.vy = 2.72 * omega * s * s * s * c;
        p.ax = omega * omega * (-radius * s * nx + width * c * rightX);
        p.az = omega * omega * (-radius * s * nz + width * c * rightZ);
        p.ay = 2.72 * omega * omega * s * s * (3 * c * c - s * s);
    }

    private void departure() {
        point.still(cx, cy, cz);
        orbit(0, gatePoint);
        launch.join(point, gatePoint, gate / (radius * omega) * 1.36);
        launch.at(.015, point);
        launchHeading = atan2(point.vx, point.vz);
    }

    private void landingAt(Site site) {
        orbit(PI, gatePoint);
        landingFrom(gatePoint, site);
    }

    private void landingFrom(Sample gate, Site site) {
        point.still(site.x, site.y, site.z);
        double distance = hypot(gate.x - site.x, gate.z - site.z);
        landing.join(gate, point, clamp(1.35 * distance / (radius * omega), 1.8, 7.));
        landing.at(.985, point);
        restHeading = atan2(point.vx, point.vz);
    }

    private boolean clear(Leg leg, Site site, LakeTerrain lake) {
        int samples = (int) ceil(leg.seconds * 14);
        for (int i = 0; i <= samples; i++) {
            leg.at(i / (double) samples, point);
            double r = hypot(point.x - site.x, point.z - site.z);
            if (r > .16 && !lake.birdClear(point.x, point.y + .045, point.z, min(.22, .05 + r * .15))) return false;
            if (r < .8 && point.y < site.y - .015) return false;
            double speed2 = point.vx * point.vx + point.vz * point.vz;
            if (speed2 > .64 && abs(point.vx * point.az - point.vz * point.ax) > 1.55 * speed2) return false;
        }
        return true;
    }

    private double cruiseTime() {
        return (home == null ? TAU : (1.5 + (index + circuit) % 2) * TAU) / omega;
    }

    private double restTime() {
        return 5. + (3 * index + 7 * circuit) % 12;
    }

    private boolean chooseLanding(LakeTerrain lake) {
        Site best = home;
        int bestLayout = layout;
        double startX = cx, startY = cy, startZ = cz;
        orbit(home == null ? TAU : PI, arrivalGate);
        double bestScore = Double.POSITIVE_INFINITY;
        for (int n = 0; n < lake.perches.size(); n++) {
            Site s = lake.perches.get(n);
            double distance = hypot(s.x - startX, s.z - startZ);
            if (s == home || !s.available(index) || distance > 26 || abs(s.y - startY) > 5.5) continue;
            double score = 17 * hash(n, index + 17 * circuit) + .35 * distance
                    + (home != null && s.kind == home.kind ? 6 : 0);
            if (score >= bestScore) continue;
            landingFrom(arrivalGate, s);
            if (!clear(landing, s, lake)) continue;
            int option = clearLayout(s, lake);
            if (option >= 0) {
                best = s;
                bestScore = score;
                bestLayout = option;
            }
        }
        if (best == null) {
            setOffshoreFrame(startX, startY, startZ);
            return false;
        }
        if (best != home) {
            best.occupy(index);
            if (home != null) home.release(index);
        }
        destination = best;
        layout = bestLayout;
        landingFrom(arrivalGate, best);
        return true;
    }

    void update(Wildlife.Animal a, double dt, LakeTerrain lake, Canoe boat) {
        if (dt <= 0) return;
        if (stage == Stage.REST && flushStart < 0 && age > .45 && abs(boat.speed) > .7
                && hypot(a.x - boat.x, a.z - boat.z) < 7. + .6 * abs(boat.speed) && a.y < 5) {
            double turn = atan2(sin(launchHeading - a.bearing), cos(launchHeading - a.bearing));
            double remaining = max(.85, 1.1 * abs(turn));
            if (age + remaining < duration) {
                flushStart = age;
                flushHeading = a.bearing;
                duration = age + remaining;
            }
        }
        clock += dt;
        age += dt;
        while (age >= duration) {
            age -= duration;
            switch (stage) {
                case CRUISE -> {
                    if (chooseLanding(lake)) {
                        stage = Stage.LAND;
                        duration = landing.seconds;
                    } else
                        duration = cruiseTime();
                }
                case LAND -> {
                    home = destination;
                    flushStart = -1;
                    configure(home, layout);
                    departure();
                    stage = Stage.REST;
                    duration = restTime();
                }
                case REST -> {
                    stage = Stage.LAUNCH;
                    duration = launch.seconds;
                }
                case LAUNCH -> {
                    circuit++;
                    stage = Stage.CRUISE;
                    duration = cruiseTime();
                }
            }
        }
        pose(a, dt);
    }

    private void pose(Wildlife.Animal a, double dt) {
        double t = age / duration;
        double flare = 0;
        a.windBend = 0;
        switch (stage) {
            case CRUISE -> {
                orbit(age * omega, point);
                a.fold = 0;
                a.beat = .15 + .85 * smooth(.20, .78, .5 + .5 * sin(clock * (.99 + .06 * (index % 3)) + index));
            }
            case LAND -> {
                landing.at(t, point);
                a.windBend = destination.windBend * smooth(.52, .97, t);
                a.fold = .35 * smooth(.62, 1., t);
                flare = .32 * smooth(.48, .80, t) * (1 - smooth(.86, 1., t));
                a.beat = .40 + .60 * smooth(.40, .77, t);
            }
            case REST -> {
                point.still(home.x, home.y, home.z);
                a.windBend = home.windBend;
                a.fold = .35 + .65 * smooth(0, .42, age);
                a.beat = 1 - smooth(0, .3, age);
                double from = flushStart < 0 ? restHeading : flushHeading;
                double turn = flushStart < 0 ? smooth(.24, .84, t) : smooth(flushStart, duration, age);
                double delta = atan2(sin(launchHeading - from), cos(launchHeading - from));
                a.bearing = from + delta * turn;
            }
            case LAUNCH -> {
                launch.at(t, point);
                a.windBend = home.windBend * (1 - smooth(0, .33, t));
                a.fold = 1 - smooth(0, .25, t);
                a.beat = 1;
            }
        }
        a.x = point.x;
        a.y = point.y;
        a.z = point.z;
        a.vx = point.vx;
        a.vz = point.vz;
        double speed = hypot(point.vx, point.vz);
        if (speed > .00005) a.bearing = atan2(point.vx, point.vz);
        double flying = smooth(.02, 1.15, speed);
        a.pitch = flying * clamp(atan2(point.vy, max(.0001, speed)), -.87, .87) + flare;
        a.bank = flying
                * clamp(atan2(point.vx * point.az - point.vz * point.ax, 9.81 * max(.0001, speed)), -.96, .96);
        double hz = switch (BirdSpecies.member(index)) {
            case BARN_SWALLOW -> 5.4;
            case BELTED_KINGFISHER -> 4.1;
            case BLACK_CAPPED_CHICKADEE -> 7.3;
        };
        a.phase = (a.phase + dt * TAU * hz * (.32 + .68 * a.beat)) % TAU;
    }

    private static double smooth(double lo, double hi, double v) {
        double t = clamp((v - lo) / (hi - lo), 0., 1.);
        return t * t * t * (10 + t * (-15 + 6 * t));
    }

}
