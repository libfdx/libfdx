package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.camera.Camera;

/** Grounded first-person travel. Support comes from the soil triangles, never the roof survey. */
public final class ShoreWalk {
    private static final double RADIUS = .26, EYE_HEIGHT = 1.65, MAX_STEP = .23;
    private final LakeTerrain lake;
    private final Warehouse warehouse;
    private double x, z, feet, eye, yaw, pitch;
    private double stride, motion;
    // The pin clears the inside face of the 124 mm stiles and their brass studs.
    private static final double JAMB = -7.44, PIN_OFFSET = .074;
    public static final SceneryMesh.Point HINGE = Boathouse.world(JAMB, Landing.PORCH_Y, -4 - PIN_OFFSET);
    private boolean opening;
    private double angle;

    public ShoreWalk(LakeTerrain lake, Warehouse warehouse) {
        this.lake = lake;
        this.warehouse = warehouse;
    }

    public enum Destination {
        BEACH, SNOW
    }

    /** Start on the same ground and with the same collision checks as a landing from flight. */
    public void visit(Camera camera, Destination place) {
        if (place == Destination.BEACH) camera.position(30, 4, -201).direction(.89f, -.14f, .43f).update();
        else camera.position(247, 6, -227).direction(-.27f, -.128f, -.98f).update();
        start(camera, true);
    }

    /** Land at the current flying position when possible, otherwise use the loading apron. */
    public void start(Camera camera, boolean landHere) {
        var position = camera.position();
        if (landHere && stand(position.x(), position.z())) {
            yaw = Math.atan2(camera.direction().x(), camera.direction().z());
            pitch = Math.asin(Math.clamp(camera.direction().y(), -.96, .96));
        } else {
            stand(Warehouse.X - .45, Warehouse.FRONT - 1.25);
            yaw = .03;
            pitch = .045;
        }
        eye = feet + EYE_HEIGHT;
        stride = motion = 0;
        apply(camera);
    }

    private boolean stand(double targetX, double targetZ) {
        double height = support(targetX, targetZ);
        if (!Double.isFinite(height)) return false;
        x = targetX;
        z = targetZ;
        feet = height;
        return true;
    }

    public void look(double horizontal, double vertical) {
        yaw -= horizontal;
        pitch = Math.clamp(pitch - vertical, -1.44, 1.44);
    }

    public boolean nearDoor() {
        return Math.abs(AlpineShore.cabinX(x, z) + 6.975) < 1.22 && Math.abs(AlpineShore.cabinZ(x, z) + 4) < 1.75;
    }

    public void toggleDoor() {
        if (nearDoor()) opening = !opening;
    }

    public double doorAngle() {
        return angle;
    }

    /** Advance the leaf in short steps. Stop before sweeping through the walker. */
    public boolean swing(float dt, boolean walking) {
        double target = opening ? Math.PI * .5 : 0;
        if (target == angle || dt <= 0) return false;
        double before = angle, step = Math.copySign(Math.min(Math.abs(target - angle), 3.4 * dt), target - angle);
        int count = (int) Math.ceil(Math.abs(step) / .06);
        for (int i = 1; i <= count; i++) {
            double next = Math.clamp(before + step * i / count, 0, Math.PI * .5);
            if (walking && hitsDoor(AlpineShore.cabinX(x, z), AlpineShore.cabinZ(x, z), next)) {
                opening = !opening;
                break;
            }
            angle = next;
        }
        return angle != before;
    }

    private static boolean hitsDoor(double x, double z, double angle) {
        double u = x - JAMB, v = -4 - PIN_OFFSET - z;
        double c = Math.cos(angle), s = Math.sin(angle);
        double t = Math.clamp(u * c + v * s, 0., .936);
        // Rotate the panel's centre line about the offset pin.
        return Math.hypot(u - c * t - s * PIN_OFFSET, v - s * t + c * PIN_OFFSET) < RADIUS + .067;
    }

    public void update(Camera camera, float dt, float forward, float right, boolean hurry) {
        double startX = x, startZ = z;
        double speed = (hurry ? 5.6 : 2.9) / Math.max(1, Math.sqrt(forward * forward + right * right));
        // Resolve sliding in the doorway's own axes. Splitting motion
        // along world X and Z pushes a walker sideways into the open
        // leaf after pressing straight against the closed door.
        double basis = nearDoor() ? Boathouse.YAW : 0;
        double sn = Math.sin(yaw - basis), cs = Math.cos(yaw - basis);
        double dx = (forward * sn - right * cs) * speed * dt;
        double dz = (forward * cs + right * sn) * speed * dt;
        if (dx != 0 || dz != 0) {
            // Limit each swept step independently of the display rate and slide along walls.
            int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dz)) / .09));
            double s = Math.sin(basis) / steps, c = Math.cos(basis) / steps;
            for (int i = 0; i < steps; i++) {
                if (dx != 0) move(x + c * dx, z - s * dx);
                if (dz != 0) move(x + s * dz, z + c * dz);
            }
        }
        // Keep head motion tied to actual travel. Walking against a wall and
        // stopping both settle to the original level view without drifting aim.
        double distance = Math.hypot(x - startX, z - startZ);
        stride += distance * Math.PI / (hurry ? 1.32 : 1.08);
        double pace = dt > 0 ? Math.min(1.4, distance / (dt * 2.9)) : 0;
        motion += (pace - motion) * (1 - Math.exp(-12 * dt));
        double target = feet + EYE_HEIGHT;
        eye += (target - eye) * (1 - Math.exp(-19 * dt));
        eye = Math.clamp(eye, target - .14, target + .14);
        apply(camera);
    }

    private void apply(Camera camera) {
        double tilt = pitch + .003 * motion * Math.sin(2 * stride);
        double roll = .008 * motion * Math.sin(stride);
        double cp = Math.cos(tilt), sn = Math.sin(yaw), cs = Math.cos(yaw);
        camera.position((float) x, (float) eye, (float) z).up((float) (cs * roll), 1, (float) (-sn * roll))
                .direction((float) (sn * cp), (float) Math.sin(tilt), (float) (cs * cp))
                .update();
    }

    private void move(double nextX, double nextZ) {
        double height = support(nextX, nextZ);
        if (Math.abs(height - feet) <= MAX_STEP) {
            feet = height;
            x = nextX;
            z = nextZ;
        }
    }

    private double support(double x, double z) {
        if (warehouse.blocked(x, z, RADIUS)) return Double.NaN;
        if (Warehouse.onSlab(x, z)) return Warehouse.FLOOR;
        if (x > -16 && x < 0 && z > -14 && z < 0) {
            double u = AlpineShore.cabinX(x, z), v = AlpineShore.cabinZ(x, z);
            if (u >= -10.37 && u <= -3.63 && v > -10.77 && v < Landing.PORCH_Z) {
                if (u < -9.63 || u > -4.37 || v < -10.03) return Double.NaN;
                if (Math.abs(v + 4) < .40 && (u < -7.45 + RADIUS || u > -6.50 - RADIUS)) return Double.NaN;
                if (v > Landing.PORCH_Z - .34 && (u < -7.61 || u > -6.54)) return Double.NaN;
                if (hitsDoor(u, v, angle) || warehouse.cabinFurniture(u, v, RADIUS)) return Double.NaN;
                return Landing.PORCH_Y;
            }
            double stair = Landing.stairTop(u, v);
            if (Double.isFinite(stair)) return stair;
        }
        if (x >= Landing.PIER_X && x <= Landing.PIER_X + Landing.PIER_WIDTH
                && z >= Landing.PIER_Z && z <= Landing.PIER_Z + Landing.PIER_LENGTH) {
            // At the joint the uphill part of the gangway overlaps our footprint.
            // Only the posts rise more than ten centimetres above the deck.
            if (Landing.timberTop(x, z, RADIUS) > Landing.DECK + .10) return Double.NaN;
            return Landing.DECK;
        }
        if (x >= Landing.BANK_X && x <= Landing.PIER_X
                && Math.abs(z - Landing.WALK_Z) <= Landing.WALK_WIDTH * .5) return Landing.gangwayY(x);
        double y = lake.plantingHeight(x, z);
        if (y < .12 || lake.blocksPlant(x, z, RADIUS, y + MAX_STEP)) return Double.NaN;
        return y;
    }

}
