package io.github.libfdx.samples.cedarinlet.boating;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import io.github.libfdx.samples.cedarinlet.world.ForestStands;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.math.Vector3;
import org.junit.jupiter.api.Test;

final class WaterContactsTest {
    @Test
    void fingersWrapAroundTheGripOnBothHands() throws java.io.IOException {
        SceneryMesh mesh = new SceneryMesh();
        try (var stream = getClass().getResourceAsStream("/canoe/paddler.glb")) {
            assertNotNull(stream);
            Paddler.build(mesh, stream.readAllBytes());
        }
        float[] skin = mesh.copyVertices();
        for (int side : new int[]{-1, 1}) {
            var wrist = Vector3.of(side * .58765f, .66057f, -1.18911f);
            var span = Vector3.of(-side * .00144f, .00854f, .06472f).normalize();
            var hand = Vector3.of(side * .054f, -.071f, .022f);
            var palm = hand.subtract(span.scale(hand.dot(span))).normalize();
            var normal = span.cross(palm);
            int contactSectors = 0;
            for (int i = 0; i < skin.length; i += SceneryMesh.FLOATS) {
                if (skin[i] * side < 0 || skin[i + 11] < .965f) continue;
                var offset = Vector3.of(skin[i], skin[i + 1], skin[i + 2]).subtract(wrist);
                double length = offset.dot(palm) - PaddlePose.PALM_LENGTH;
                double depth = -side * offset.dot(normal) - PaddlePose.PALM_DEPTH;
                double gap = Math.hypot(length, depth) - PaddlePose.GRIP_RADIUS;
                assertTrue(gap >= -.0015, "Finger penetrates the wood by " + -gap + " m");
                double along = offset.dot(span) - PaddlePose.PALM_SPAN;
                for (int step = 0; step <= 16; step++) {
                    double angle = PaddlePose.MIN_CAP_ANGLE + step / 16. * (PaddlePose.MAX_CAP_ANGLE - PaddlePose.MIN_CAP_ANGLE);
                    double belowCap = depth * Math.cos(angle) - length * Math.sin(angle);
                    if (belowCap < 0) continue;
                    double across = length * Math.cos(angle) + depth * Math.sin(angle);
                    double neckRadius = .0115 + .006 * Math.min(1., belowCap / .09);
                    assertTrue(Math.hypot(along, across) >= neckRadius, "Paddle neck intersects the hand");
                }
                if (gap < .0025) {
                    int sector = (int)((Math.atan2(length, depth) + Math.PI) * 4 / Math.PI);
                    contactSectors |= 1 << (sector % 8);
                }
            }
            assertTrue(Integer.bitCount(contactSectors) >= 6, "Fingers must close around the handle");
        }
    }

    @Test
    void stowedPaddleRestsOnTheSternSeatAndCentreThwart() {
        SceneryMesh mesh = new SceneryMesh();
        MODELS.canoe(mesh);
        float[] vertices = mesh.copyVertices();
        PaddlePose pose = new PaddlePose();
        pose.update(new Canoe(), new LakeWaves.Hull(), 0, false);
        Vector3 p = new Vector3();
        for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
            if (vertices[i + 8] != SceneryMesh.PADDLE) continue;
            paddleVertex(pose, vertices, i, p);
            vertices[i] = p.x();
            vertices[i + 1] = p.y();
            vertices[i + 2] = p.z();
        }
        assertSupported(vertices, .12, -1.369);
        assertSupported(vertices, .10, -.043);
    }

    // Vertical line through each bearing. Interpolate both surfaces, including the sloping yoke.
    private static void assertSupported(float[] v, double x, double z) {
        double top = Double.NEGATIVE_INFINITY, underside = Double.POSITIVE_INFINITY;
        for (int i = 0; i < v.length; i += 3 * SceneryMesh.FLOATS) {
            int j = i + SceneryMesh.FLOATS, k = j + SceneryMesh.FLOATS;
            double bx = v[j] - v[i], bz = v[j + 2] - v[i + 2];
            double cx = v[k] - v[i], cz = v[k + 2] - v[i + 2];
            double area = bx * cz - bz * cx;
            if (Math.abs(area) < 1e-12) continue;
            double b = ((x - v[i]) * cz - (z - v[i + 2]) * cx) / area;
            double c = ((z - v[i + 2]) * bx - (x - v[i]) * bz) / area;
            if (b < 0 || c < 0 || b + c > 1) continue;
            double y = (1 - b - c) * v[i + 1] + b * v[j + 1] + c * v[k + 1];
            if (v[i + 8] == SceneryMesh.CANOE_WOOD) top = Math.max(top, y);
            if (v[i + 8] == SceneryMesh.PADDLE) underside = Math.min(underside, y);
        }
        assertTrue(underside >= top && underside - top < .0005, "Gap in metres at z=" + z + " was " + (underside - top));
    }

    @Test
    void wholePaddleClearsTheGunwaleDuringCatchPullAndRecovery() {
        SceneryMesh mesh = new SceneryMesh();
        MODELS.canoe(mesh);
        float[] vertices = mesh.copyVertices();
        Canoe boat = new Canoe();
        PaddlePose paddle = new PaddlePose();
        LakeWaves.Hull hull = new LakeWaves.Hull();
        Vector3 vertex = new Vector3();
        double min = 10;
        for (int effort = 0; effort <= 4; effort++) {
            boat.effort = effort / 4f;
            for (int angle = 0; angle < 360; angle++) {
                boat.stroke = (float) Math.toRadians(angle);
                paddle.update(boat, hull, 0, true);
                // Timber only has end rings. Check the whole shaft where it passes the rail.
                for (int n = 0; n <= 250; n++) {
                    double along = n * .005;
                    min =
                            Math.min(
                                    min,
                                    clearance(
                                            paddle.localX(along),
                                            paddle.localY(along),
                                            paddle.localZ(along),
                                            .022));
                }
                for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
                    if (vertices[i + 8] != SceneryMesh.PADDLE) continue;
                    paddleVertex(paddle, vertices, i, vertex);
                    min = Math.min(min, clearance(vertex.x(), vertex.y(), vertex.z(), 0));
                }
            }
        }
        assertTrue(min > .025 && min < 1, "Minimum outboard clearance in metres " + min);
    }

    private static void paddleVertex(PaddlePose pose, float[] vertices, int i, Vector3 out) {
        double u = vertices[i], v = vertices[i + 1], w = vertices[i + 2];
        double x = u * pose.bladeTwist[1] + w * pose.bladeTwist[0];
        double z = w * pose.bladeTwist[1] - u * pose.bladeTwist[0];
        double q = v * pose.angles[1] - z * pose.angles[0];
        out.set((float)(pose.grip[0] + x * pose.angles[3] - q * pose.angles[2]),
                (float)(pose.grip[1] + x * pose.angles[2] + q * pose.angles[3]),
                (float)(pose.grip[2] + v * pose.angles[0] + z * pose.angles[1]));
    }

    private static double clearance(double x, double y, double z, double radius) {
        double t = .5 + z / 5.05;
        if (t < 0 || t > 1 || y - radius > .47 + .25 * Math.pow(Math.abs(2 * t - 1), 3) + .05)
            return Double.POSITIVE_INFINITY;
        double rail = .54 * Math.pow(Math.max(.001, Math.sin(Math.PI * t)), .77) + .036;
        return Math.abs(x - .11 * (t - .5)) - radius - rail;
    }

    @Test
    void tiltedPaddleMeshClearsTimberEvenWhenStrokingOnTheDockSide() {
        SceneryMesh mesh = new SceneryMesh();
        MODELS.canoe(mesh);
        float[] vertices = mesh.copyVertices();
        Canoe boat = new Canoe();
        boat.reset();
        PaddlePose pose = new PaddlePose();
        Vector3 vertex = new Vector3();
        LakeWaves.Hull hull = new LakeWaves.Hull();
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        for (int tilt = 0; tilt < 4; tilt++) {
            hull.heel = tilt % 2 == 0 ? .28f : -.28f;
            hull.trim = tilt < 2 ? .23f : -.23f;
            double side = 1 / Math.hypot(1, hull.heel);
            double up = 1 / Math.hypot(1 / side, hull.trim);
            for (int effort = 0; effort <= 4; effort++) {
                boat.effort = effort / 4f;
                for (int degrees = 0; degrees < 360; degrees += 5) {
                    boat.stroke = (float)Math.toRadians(degrees);
                    pose.update(boat, hull, degrees / 60., true, lake);
                    for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
                        if (vertices[i + 8] != SceneryMesh.PADDLE) continue;
                        paddleVertex(pose, vertices, i, vertex);
                        double x = vertex.x(), y = vertex.y(), z = vertex.z();
                        double across = side*x - up*hull.heel*y - side*up*hull.heel*hull.trim*z;
                        double along = -up*hull.trim*y + up/side*z;
                        double worldX = boat.x + across*Math.cos(boat.yaw) + along*Math.sin(boat.yaw);
                        double worldZ = boat.z - across*Math.sin(boat.yaw) + along*Math.cos(boat.yaw);
                        double worldY = hull.heave + side*hull.heel*x + up*y + side*up*hull.trim*z;
                        assertTrue(worldY > Landing.timberTop(worldX, worldZ, 0));
                        if (-vertices[i + 1] >= PaddlePose.BLADE_START)
                            assertTrue(Landing.timberTop(worldX, worldZ, 0) < -.24);
                        assertTrue(clearance(x, y, z, 0) > 0);
                    }
                }
            }
        }
    }

    @Test
    void narrowShoreObstaclesCauseEitherHandToCarryTheBladeThenResumeInClearWater() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -8);
        SceneryMesh timber = new SceneryMesh();
        timber.box(-.11, -.65, -1.95, .22, .99, 3.9, SceneryMesh.CEDAR, SceneryMesh.WHITE);
        var snag = ForestStands.Cover.SNAG;
        timber.surveyObstacle(lake, snag, 0);
        lake.obstacle(snag, SceneryMesh.p(40, 0, 32), 1, 1, 0);
        LakeWaves.Hull hull = new LakeWaves.Hull();
        for (int side : new int[]{-1,1}) {
            PaddlePose blade = new PaddlePose(side);
            Canoe boat = new Canoe();
            boat.x = 40 - side * 1.1f;
            boat.z = 32;
            boat.effort = 1;
            boolean returnedToWater = false;
            for (int i = 0; i < 480; i++) {
                boat.stroke = i / 60f * 4.1f;
                if (i >= 240) boat.z += .05f;
                hull.update(i / 60., 1. / 60, boat);
                blade.update(boat, hull, i / 60., true, lake);
                if (i < 240) assertTrue(Math.abs(blade.tipX - 40) > .11 || Math.abs(blade.tipZ - 32) > 1.95);
                if (i > 360 && blade.immersion > .10) returnedToWater = true;
            }
            assertTrue(returnedToWater);
        }
    }

    @Test
    void bothWristsReachTheirRigidGripsAtEveryPhaseIncludingSteeringAndSwell() {
        verifyGrip(-1);
        verifyGrip(1);
    }

    @Test
    void topHandPushesWhileShaftHandPullsWithBothWristsAligned() {
        for (int side : new int[]{-1, 1}) {
            PaddlePose pose = new PaddlePose(side);
            Canoe boat = new Canoe();
            LakeWaves.Hull hull = new LakeWaves.Hull();
            for (float effort : new float[]{0, .25f, .5f, .75f, 1}) {
                boat.effort = effort;
                float capCatch = 0, shaftCatch = 0;
                for (int degrees = 0; degrees < 360; degrees++) {
                    boat.stroke = (float)Math.toRadians(degrees);
                    pose.update(boat, hull, degrees / 240., true);
                    assertWristAlignment(pose, side, true);
                    assertWristAlignment(pose, side, false);
                    if (degrees == 0) {
                        capCatch = pose.capWrist[2];
                        shaftCatch = pose.shaftWrist[2];
                        if (effort == 0) assertTrue(pose.grip[1] < .95, "Rest the paddle below the chest");
                    }
                    if (degrees == 180 && effort == 1) {
                        assertTrue(pose.capWrist[2] - capCatch > .08, "Top hand must drive forward");
                        assertTrue(shaftCatch - pose.shaftWrist[2] > .18, "Shaft hand must draw back");
                    }
                }
            }
        }
    }

    private static void assertWristAlignment(PaddlePose pose, int side, boolean shaft) {
        float[] wrist = shaft ? pose.shaftWrist : pose.capWrist, elbow = shaft ? pose.shaftElbow : pose.capElbow;
        double x = wrist[0]-elbow[0], y = wrist[1]-elbow[1], z = wrist[2]-elbow[2];
        double q = y*pose.angles[3]-x*pose.angles[2], across = x*pose.angles[3]+y*pose.angles[2];
        double along = z*pose.angles[1]-q*pose.angles[0], py = q*pose.angles[1]+z*pose.angles[0];
        double px = across*pose.bladeTwist[1]-along*pose.bladeTwist[0];
        double pz = along*pose.bladeTwist[1]+across*pose.bladeTwist[0];
        double c = Math.cos(wrist[3]), s = Math.sin(wrist[3]);
        double span = shaft ? py : side*px;
        double palm = (shaft ? -side*px : py)*s + pz*c;
        double normal = shaft ? side*px*c + pz*s : -py*c + pz*s;
        // Direction of the authored forearm in the bind-pose hand frame.
        double cosine = (.26328*span + .96111*palm + (shaft ? .08334 : -.08334)*normal) / Math.sqrt(x*x+y*y+z*z);
        assertTrue(cosine > Math.cos(Math.toRadians(48)), "Wrist bend in degrees " + Math.toDegrees(Math.acos(cosine)));
    }

    private static void verifyGrip(int workingSide) {
        PaddlePose pose = new PaddlePose(workingSide);
        Canoe boat = new Canoe();
        LakeWaves.Hull hull = new LakeWaves.Hull();
        Vector3 shoulder = new Vector3();
        for (int i = 0; i <= 4; i++) {
            boat.effort = i / 4f;
            for (int tick = 0; tick < 720; tick++) {
                double phase = Math.toRadians(tick);
                boat.stroke = (float)(tick < 360 ? phase : -phase);
                boat.turn = (float)Math.sin(phase);
                hull.trim = (float)(.16 * Math.cos(phase * 3));
                hull.heel = (float)(.20 * Math.sin(phase * 3));
                pose.update(boat, hull, tick / 60., true);
                for (int side : new int[]{-1,1}) {
                    boolean shaft = side == workingSide;
                    float[] wrist = shaft ? pose.shaftWrist : pose.capWrist;
                    pose.shoulder(side, shoulder);
                    double reach = Math.hypot(Math.hypot(wrist[0]-shoulder.x(), wrist[1]-shoulder.y()), wrist[2]-shoulder.z());
                    assertTrue(reach < .528 && reach > .10, "Wrist outside arm reach " + reach);
                    // Transform the measured centre of the curled fingers back to paddle space.
                    double x = wrist[0]-pose.grip[0], y = wrist[1]-pose.grip[1], z = wrist[2]-pose.grip[2];
                    double across = x*pose.angles[3]+y*pose.angles[2], q = y*pose.angles[3]-x*pose.angles[2];
                    double py = q*pose.angles[1]+z*pose.angles[0], along = z*pose.angles[1]-q*pose.angles[0];
                    double px = across*pose.bladeTwist[1]-along*pose.bladeTwist[0];
                    double pz = along*pose.bladeTwist[1]+across*pose.bladeTwist[0];
                    double s = Math.sin(wrist[3]), c = Math.cos(wrist[3]);
                    double depth = -side*.036;
                    double palmX = shaft ? -.083*workingSide*s + depth*c : workingSide*.014472;
                    double palmY = shaft ? .014472 : .083*s - depth*workingSide*c;
                    double palmZ = .083*c + depth*workingSide*s;
                    assertEquals(0, px + palmX, .0001);
                    assertEquals(shaft ? PaddlePose.SHAFT_GRIP : .015, py + palmY, .0001);
                    assertEquals(0, pz + palmZ, .0001);
                }
            }
        }
    }

    @Test
    void sprayAndRippleSourcesRespondToActualContacts() {
        Canoe boat = new Canoe();
        boat.reset();
        boat.x = 0;
        boat.z = 0;
        PaddlePose blade = new PaddlePose();
        WaterContacts water = new WaterContacts();
        LakeWaves.Hull hull = new LakeWaves.Hull();
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++)
            lake.surveyPoint(i, -8);
        for (int i = 0; i < 120; i++) {
            blade.update(boat, hull, i / 60., true);
            water.update(i / 60., 1f / 60, boat, blade, true, lake, 0, 1, 0);
            assertEquals(0, water.dropCount);
        }
        boat.speed = 3.7f;
        water.update(2, 1f / 30, boat, blade, true, lake, 0, 1, 0);
        assertTrue(water.dropCount > 0);
        water.reset();
        boat.speed = 0;
        boat.effort = 1;
        boolean enters = false, clears = false, madeRing = false;
        for (int i = 0; i < 180; i++) {
            double t = i / 60.;
            boat.stroke = (float) (t * 4.1);
            hull.update(t, 1. / 60, boat);
            blade.update(boat, hull, t, true);
            enters |= blade.immersion > .12;
            clears |= blade.immersion < -.12;
            water.update(t, 1f / 60, boat, blade, true, lake, 0, 1, 0);
            for (int k = 0; k < water.ripples.length; k += 4) {
                if (water.ripples[k + 3] > 0 && water.ripples[k + 2] == 0) {
                    madeRing = true;
                    assertEquals(blade.contactX, water.ripples[k], .0001);
                    assertEquals(blade.contactZ, water.ripples[k + 1], .0001);
                }
            }
        }
        assertTrue(enters && clears && madeRing);
        water.reset();
        SceneryMesh bank = new SceneryMesh();
        bank.box(-20, -3, -20, 19, 3.35, 40, SceneryMesh.EARTH, SceneryMesh.WHITE);
        bank.survey(lake, 0, true);
        int shoreDrops = 0;
        for (int i = 0; i < 360; i++) {
            water.update(i / 60., 1f / 60, boat, blade, false, lake, 0, 1, 0);
            shoreDrops = Math.max(shoreDrops, water.dropCount);
        }
        assertTrue(shoreDrops > 0);
        water.reset();
        water.update(6, 0, boat, blade, false, lake, 0, 1, 0);
        assertEquals(0, water.dropCount);
    }

}
