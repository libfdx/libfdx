package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;

import io.github.libfdx.math.Vector3;

/** The same rigid blade frame supplies the drawn paddle, both hand grips and the water contact. */
public final class PaddlePose {
    public static final double GRIP_RADIUS = .0175, PALM_LENGTH = .083, PALM_DEPTH = .036, PALM_SPAN = .014472;
    public static final double BLADE_START = 1.18, BLADE_LENGTH = .55;
    static final double SHAFT_GRIP = -.39;
    static final double MIN_CAP_ANGLE = -.075, MAX_CAP_ANGLE = 1.045;
    private final int shaftSide;
    private double feather, lastTime;
    private double startX, startY, startZ, dx, dy, dz;
    public final float[] grip = new float[4], angles = new float[4];
    public final float[] bladeTwist = new float[2];
    public final float[] chest = new float[4], shaftWrist = new float[4], capWrist = new float[4];
    public final float[] shaftElbow = new float[4], capElbow = new float[4];
    private final Vector3 shaftShoulder = new Vector3(), capShoulder = new Vector3();
    private final Vector3 shaftOutside = new Vector3(), capOutside = new Vector3();
    double tipX, tipY, tipZ, contactX, contactZ, immersion;

    public PaddlePose() {
        this(1);
    }

    PaddlePose(int shaftSide) {
        this.shaftSide = shaftSide;
    }

    void update(Canoe boat, LakeWaves.Hull hull, double time, boolean boarded) {
        update(boat, hull, time, boarded, null);
    }

    public void update(Canoe boat, LakeWaves.Hull hull, double time, boolean boarded, LakeTerrain lake) {
        double dt = Math.clamp(time - lastTime, 0., .15);
        lastTime = time;
        feather = boarded ? Math.max(0., feather - dt * 1.4) : 0.;
        fit(boat, hull, time, boarded, feather);
        if (boarded && lake != null && obstructed(lake, .12)) {
            // Sweep from the requested stroke toward a horizontal carry over the open cockpit.
            // Leave a buffer on entry and lower the blade gradually once the obstruction passes.
            double low = feather, high = feather;
            do {
                low = high;
                high = Math.min(1., high + .2);
                fit(boat, hull, time, true, high);
            } while (high < 1 && obstructed(lake, .12));
            for (int i = 0; i < 5; i++) {
                double mid = (low + high) * .5;
                fit(boat, hull, time, true, mid);
                if (obstructed(lake, .12)) low = mid;
                else high = mid;
            }
            feather = high;
            fit(boat, hull, time, true, feather);
        }
        double length = BLADE_START + BLADE_LENGTH;
        tipX = startX + dx * length;
        tipY = startY + dy * length;
        tipZ = startZ + dz * length;
        immersion = LakeWaves.height(tipX, tipZ, time, lake) + boat.wake.height(tipX, tipZ) - tipY;
        double distance = Math.clamp(immersion / Math.max(.15, -dy), 0., BLADE_LENGTH + .3);
        contactX = tipX - dx * distance;
        contactZ = tipZ - dz * distance;
    }

    private boolean obstructed(LakeTerrain lake, double margin) {
        // Overlapping swept sections cover the T-grip, shaft and the full blade (including its edges).
        double step = (BLADE_START + BLADE_LENGTH) / 16;
        double pad = .5 * step * Math.hypot(dx, dz);
        for (int i = 0; i <= 16; i++) {
            double d = i * step;
            double r = i == 0 ? .062 : d + step >= BLADE_START ? .122 : .022;
            double x = localX(d), y = localY(d), t = .5 + localZ(d) / 5.05;
            if (Math.abs(x) < .73 && y < .82 && t >= 0 && t <= 1
                    && y - r < Boathouse.sheer(t) + .045
                    && Math.abs(x - .11 * (t - .5)) < .54 * Boathouse.breadth(t) + .06 + r)
                return true;
            double top = lake.paddleSurface(startX + dx*d, startZ + dz*d, r + pad + margin);
            // A recoverable stroke needs a column of water under the blade. Carry it inside
            // the rail when alongside a deck or a log, even while the blade is in the air.
            if (d >= BLADE_START && top > -.24) return true;
            if (startY + dy*d - r - .5 * step * Math.abs(dy) < top + margin) return true;
        }
        return false;
    }

    private void fit(Canoe boat, LakeWaves.Hull hull, double time, boolean boarded, double lift) {
        double push = boat.effort * (1 - lift);
        double sweep = Math.cos(boat.stroke), drive = Math.sin(boat.stroke);
        // Bring the hands forward off the lap before planting the blade.
        double entry = 4 * push * (1 - push) * (1 - lift);
        double recovery = Math.max(0, -drive);
        // Stow the handle on the stern seat and the blade on the higher centre thwart.
        double pitch = boarded ? .30 * (1 - push) + (.065 - .43 * sweep) * push + .14 * entry : -1.6081;
        double roll = boarded ? 1.58 + push * (-.885 - .035 * Math.max(0, drive) + .39 * recovery) : 0;
        double raised = Math.min(1, 2 * lift), forward = Math.max(0, 2 * lift - 1);
        // Keep the blade above the gunwale while sweeping it over the cockpit.
        roll = shaftSide * (roll + (1.68 - .92 * forward * forward * forward - roll) * raised);
        pitch += (-1.30 - pitch) * forward;
        // Turn the blade edge-on for the return and open its face for the loaded pull.
        double twist = boarded ? shaftSide * (-.86 * (1 - push) + push * (.43 + .18 * sweep + .42 * recovery)
                + .30 * entry - .54 * raised + 2.48 * forward) : 0;
        bladeTwist[0] = (float)Math.sin(twist);
        bladeTwist[1] = (float)Math.cos(twist);
        grip[0] = boarded ? (float)(shaftSide * (-.17 + push * (.30 + .035 * drive) - .055 * entry - .20 * forward)) : .10f;
        grip[1] =
                boarded
                        ? (float) (.86 + push * (.32 + .016 * sweep - .055 * Math.max(0, drive) - .09 * recovery)
                                + .22 * forward)
                        : .40374f;
        grip[2] = boarded ? (float) (-.83 + push * (.185 - .075 * sweep + .03 * drive) + .10 * entry + .18 * forward) : -1.355f;
        angles[0] = (float) Math.sin(pitch);
        angles[1] = (float) Math.cos(pitch);
        angles[2] = (float) Math.sin(roll);
        angles[3] = (float) Math.cos(roll);
        if (boarded) fitCrew(boat, hull, time, sweep, drive, push);

        // Orthonormal roll/pitch basis, identical to hullBasis in the vertex shader.
        double norm = Math.sqrt(1 + hull.heel * hull.heel);
        double sideX = 1 / norm, sideY = hull.heel / norm;
        double upNorm = Math.sqrt(1 + hull.heel * hull.heel + hull.trim * hull.trim);
        double upX = -hull.heel / upNorm, upY = 1 / upNorm, upZ = -hull.trim / upNorm;
        double foreX = sideY * upZ, foreY = -sideX * upZ, foreZ = sideX * upY - sideY * upX;
        double sn = Math.sin(boat.yaw), cs = Math.cos(boat.yaw);
        double x = grip[0], y = grip[1], z = grip[2];
        double across = sideX * x + upX * y + foreX * z, along = upZ * y + foreZ * z;
        startX = boat.x + cs*across + sn*along;
        startY = hull.heave + sideY*x + upY*y + foreY*z;
        startZ = boat.z - sn*across + cs*along;
        x = angles[1] * angles[2];
        y = -angles[1] * angles[3];
        z = -angles[0];
        across = sideX*x + upX*y + foreX*z;
        along = upZ*y + foreZ*z;
        dx = cs*across + sn*along;
        dy = sideY*x + upY*y + foreY*z;
        dz = -sn*across + cs*along;
    }

    private void fitCrew(Canoe boat, LakeWaves.Hull hull, double time, double sweep, double drive, double effort) {
        double breath = Math.sin(time * 1.51);
        double twist = -shaftSide * (.16 + effort * (.36 * sweep + .10 * drive));
        double hinge = .17 + effort * (.16 * sweep + .05 * drive) + .014 * breath - hull.trim * .28;
        double lean = -shaftSide * (.075 + effort * (.095 * drive + .055 * sweep)) - hull.heel * .34;
        // Yaw, hip hinge, then lateral weight transfer. One rotation fits the jacket and both sockets.
        double sy = Math.sin(twist * .5), cy = Math.cos(twist * .5);
        double sx = Math.sin(hinge * .5), cx = Math.cos(hinge * .5);
        double sz = Math.sin(lean * .5), cz = Math.cos(lean * .5);
        chest[0] = (float)(cy * sx * cz + sy * cx * sz);
        chest[1] = (float)(sy * cx * cz - cy * sx * sz);
        chest[2] = (float)(cy * cx * sz - sy * sx * cz);
        chest[3] = (float)(cy * cx * cz + sy * sx * sz);
        // The eyes anticipate the catch and look into a turn while the shoulders wind back.
        grip[3] = (float)(-.68 * twist + .38 * boat.turn + shaftSide * .14 * effort * drive
                + .065 * Math.sin(time * .69) * (1 - effort));
        // Forward travel of each clavicle in chest space, in metres.
        shaftElbow[3] = (float)(.035 + effort*(.025 + .045*sweep));
        capElbow[3] = (float)(.045 + effort*(.035 + .025*drive));
        shoulder(shaftSide, shaftShoulder);
        shoulder(-shaftSide, capShoulder);
        rotateChest(.98 * shaftSide, 0., .20, shaftOutside);
        rotateChest(-.69 * shaftSide, 0., .724, capOutside);
        double shaftAngle = -.25, capAngle = .25;
        for (int pass = 0; pass < 3; pass++) {
            wristOffset(true, shaftAngle, shaftWrist);
            wristOffset(false, capAngle, capWrist);
            for (int i = 0; i < 8; i++) {
                boolean moved = limitReach(shaftWrist, shaftShoulder);
                if (!limitReach(capWrist, capShoulder) && !moved) break;
            }
            elbow(shaftShoulder, shaftWrist, shaftElbow, shaftSide, true);
            elbow(capShoulder, capWrist, capElbow, -shaftSide, false);
            if (pass < 2) {
                shaftAngle = gripAngle(shaftElbow, true);
                // Beyond these angles the T's upright enters the web of the thumb.
                capAngle = Math.clamp(gripAngle(capElbow, false), MIN_CAP_ANGLE, MAX_CAP_ANGLE);
            }
        }
        for (int i = 0; i < 3; i++) {
            shaftWrist[i] += grip[i];
            capWrist[i] += grip[i];
        }
    }

    private void elbow(Vector3 shoulder, float[] wristOffset, float[] out, int side, boolean shaft) {
        double x = grip[0] + wristOffset[0] - shoulder.x();
        double y = grip[1] + wristOffset[1] - shoulder.y();
        double z = grip[2] + wristOffset[2] - shoulder.z();
        double reach = Math.sqrt(x*x + y*y + z*z);
        x /= reach;
        y /= reach;
        z /= reach;
        // The elbow hangs below the shoulder. Leave the lower elbow room to pass the ribs
        // as the blade travels aft, and the upper elbow room to open as the top hand pushes.
        double px = side * (shaft ? .42 : .85), py = -.82, pz = shaft ? -.85 : .44;
        double parallel = px*x + py*y + pz*z;
        px -= parallel*x;
        py -= parallel*y;
        pz -= parallel*z;
        double upperSq = .20578*.20578 + .19824*.19824 + .00618*.00618;
        double foreSq = .17150*.17150 + .18430*.18430 + .10010*.10010;
        double along = (upperSq - foreSq + reach*reach) / (2*reach);
        double radius = Math.sqrt(Math.max(0., upperSq - along*along));
        double poleLength = Math.sqrt(Math.max(.000001, px*px + py*py + pz*pz));
        px /= poleLength;
        py /= poleLength;
        pz /= poleLength;
        // Swivel the elbow about the shoulder-to-wrist axis so the forearm approaches
        // the grip across the palm. The pole favours the same side of the ribs throughout.
        double kx = shaft ? -angles[1]*angles[2] : shaftSide*(bladeTwist[1]*angles[3] - bladeTwist[0]*angles[0]*angles[2]);
        double ky = shaft ? angles[1]*angles[3] : shaftSide*(bladeTwist[1]*angles[2] + bladeTwist[0]*angles[0]*angles[3]);
        double kz = shaft ? angles[0] : -shaftSide*bladeTwist[0]*angles[1];
        double axisGrip = x*kx + y*ky + z*kz;
        double ex = kx - x*axisGrip, ey = ky - y*axisGrip, ez = kz - z*axisGrip;
        double poleGrip = px*ex + py*ey + pz*ez;
        double error = (reach - along)*axisGrip - radius*poleGrip - .055;
        double correction = Math.clamp(error * 17., -2., 2.);
        px += correction*(ex - poleGrip*px);
        py += correction*(ey - poleGrip*py);
        pz += correction*(ez - poleGrip*pz);
        double length = Math.sqrt(px*px + py*py + pz*pz);
        px /= length;
        py /= length;
        pz /= length;
        // The elbow can swivel on a circle, but the sleeve must pass outside the jacket.
        Vector3 outside = shaft ? shaftOutside : capOutside;
        double axial = outside.x()*x + outside.y()*y + outside.z()*z;
        double nx = outside.x()-axial*x, ny = outside.y()-axial*y, nz = outside.z()-axial*z;
        double lateral = Math.sqrt(nx*nx + ny*ny + nz*nz);
        double outward = px*nx + py*ny + pz*nz;
        double clearance = shaft ? .056 : .045;
        if (along*axial + radius*outward < clearance && lateral > .0001 && radius > .0001) {
            nx /= lateral;
            ny /= lateral;
            nz /= lateral;
            outward /= lateral;
            // Retain the bend direction even when the tangent plane barely touches the circle.
            double target = Math.max(outward, Math.min(.96, (clearance-along*axial)/(radius*lateral)));
            double tangent = Math.sqrt((1.-target*target)/Math.max(.000001, 1.-outward*outward));
            px = target*nx + tangent*(px-outward*nx);
            py = target*ny + tangent*(py-outward*ny);
            pz = target*nz + tangent*(pz-outward*nz);
        }
        out[0] = (float)(shoulder.x() + along*x + radius*px);
        out[1] = (float)(shoulder.y() + along*y + radius*py);
        out[2] = (float)(shoulder.z() + along*z + radius*pz);
    }

    private double gripAngle(float[] elbow, boolean shaft) {
        // Rotate the palm around its own handle. Project the forearm approach into the
        // grip's cross-section; the thumb stays towards the cap throughout the stroke.
        double dx = grip[0] - elbow[0], dy = grip[1] - elbow[1], dz = grip[2] - elbow[2];
        double across = dx * angles[3] + dy * angles[2];
        double q = dy * angles[3] - dx * angles[2];
        double vertical = q * angles[1] + dz * angles[0];
        double along = dz * angles[1] - q * angles[0];
        double lateral = across * bladeTwist[1] - along * bladeTwist[0];
        double forward = across * bladeTwist[0] + along * bladeTwist[1];
        return Math.atan2(shaft ? -shaftSide*lateral : vertical,
                Math.max(.035, forward)) + (shaft ? -.12 : .12);
    }

    void shoulder(int side, Vector3 out) {
        double reach = side == shaftSide ? shaftElbow[3] : capElbow[3];
        rotateChest(side * (.21037 - .24 * reach), 1.04311 - .51018 + .12 * reach,
                -1.29539 + 1.27 + reach, out);
        out.set(out.x(), out.y() + .51018f, out.z() - 1.27f);
    }

    private void rotateChest(double x, double y, double z, Vector3 out) {
        double tx = 2 * (chest[1] * z - chest[2] * y);
        double ty = 2 * (chest[2] * x - chest[0] * z);
        double tz = 2 * (chest[0] * y - chest[1] * x);
        out.set((float)(x + chest[3] * tx + chest[1] * tz - chest[2] * ty),
                (float)(y + chest[3] * ty + chest[2] * tx - chest[0] * tz),
                (float)(z + chest[3] * tz + chest[0] * ty - chest[1] * tx));
    }

    private void wristOffset(boolean shaft, double angle, float[] out) {
        // Centre of the space enclosed by the baked curled fingers, expressed in the
        // knuckle-span, palm-length and palm-normal axes of shaders/shore.wgsl's hand frame.
        double span = PALM_SPAN, length = PALM_LENGTH, depth = shaft ? PALM_DEPTH : -PALM_DEPTH;
        double s = Math.sin(angle), c = Math.cos(angle);
        double x = -shaftSide * (shaft ? -length * s - depth * c : span);
        double y = shaft ? SHAFT_GRIP - span : .015 - length * s - depth * c;
        double z = -length * c + depth * s;
        double across = x * bladeTwist[1] + z * bladeTwist[0];
        double along = z * bladeTwist[1] - x * bladeTwist[0];
        double q = y * angles[1] - along * angles[0];
        out[0] = (float)(across * angles[3] - q * angles[2]);
        out[1] = (float)(across * angles[2] + q * angles[3]);
        out[2] = (float)(y * angles[0] + along * angles[1]);
        out[3] = (float)angle;
    }

    private boolean limitReach(float[] offset, Vector3 socket) {
        double dx = grip[0] + offset[0] - socket.x(), dy = grip[1] + offset[1] - socket.y();
        double dz = grip[2] + offset[2] - socket.z(), distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= .527) return false;
        double correction = (.527 - distance) / distance;
        grip[0] += (float)(dx * correction);
        grip[1] += (float)(dy * correction);
        grip[2] += (float)(dz * correction);
        return true;
    }

    double localX(double along) {
        return grip[0] + along * angles[1] * angles[2];
    }

    double localY(double along) {
        return grip[1] - along * angles[1] * angles[3];
    }

    double localZ(double along) {
        return grip[2] - along * angles[0];
    }

}
