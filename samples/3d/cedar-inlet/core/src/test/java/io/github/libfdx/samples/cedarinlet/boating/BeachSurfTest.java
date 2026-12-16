package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BeachSurfTest {
    @Test
    void sandIsDrawnBeforeTheSheetUntilTheLastVisibleWaveFadesOut() {
        double range = BeachSurf.SHEET_RANGE - .01;
        for (int x = -10; x <= 105; x++) {
            for (int z = -225; z <= -120; z++) {
                if (BeachSurf.weight(x, z) == 0) continue;
                assertTrue(BeachSurf.nearSand(x - range, 0, z));
                assertTrue(BeachSurf.nearSand(x + range, 0, z));
                assertTrue(BeachSurf.nearSand(x, 0, z - range));
                assertTrue(BeachSurf.nearSand(x, 0, z + range));
                assertTrue(BeachSurf.nearSand(x, LakeWaves.SURFACE_BOUND + range, z));
            }
        }
        assertFalse(BeachSurf.nearSand(0, 1.65, 0));
        assertFalse(BeachSurf.nearSand(38, 100, BeachSurf.tideLine(38)));
    }

    @Test
    void sprayTracksTheAdvancingFaceAndStaysInsideTheWaveEnvelope() {
        for (int x = 15; x < 76; x += 3) {
            double shore = BeachSurf.tideLine(x);
            for (int n = 0; n < 600; ++n) {
                double t = n / 60.;
                double d = BeachSurf.breaker(x, t);
                double phase = BeachSurf.travel(d) + BeachSurf.arrival(x, t);
                assertEquals(0., Math.sin(phase + .18), .0001);
                assertTrue(d >= 2.99 && d < 18);
                double level = LakeWaves.height(x, shore + d, t);
                assertTrue(level > 0 && level + 1 < LakeWaves.SURFACE_BOUND);
                if (d > 4) {
                    assertTrue(BeachSurf.breaker(x, t + .01) < d);
                    assertTrue(LakeWaves.height(x, shore + d, t + .01) > level);
                }
            }
        }
    }

    @Test
    void launchDirectionAgreesWithLocalCrestMotionAcrossTheStrand() {
        double step = .01;
        int changes = 0;
        for (int x = 10; x <= 80; x += 2) {
            for (int n = 0; n < 360; n++) {
                double t = n / 12.;
                double d = BeachSurf.breaker(x, t);
                double slope = BeachSurf.frontSlope(x, d, t);
                double speed = BeachSurf.frontSpeed(x, d, t, slope);
                assertTrue(speed > 0 && speed < 6);
                assertTrue(Math.abs(slope) < 3);
                double left = BeachSurf.breaker(x - step, t), right = BeachSurf.breaker(x + step, t);
                double before = BeachSurf.breaker(x, t - step), after = BeachSurf.breaker(x, t + step);
                if (Math.abs(right - left) > 1 || Math.abs(before - after) > 1) {
                    // When the old front expires a different wave is selected.
                    changes++;
                    continue;
                }
                double gradient = (BeachSurf.tideLine(x + step) + right
                        - BeachSurf.tideLine(x - step) - left) / (2 * step);
                assertEquals(gradient, slope, .01);
                assertEquals((before - after) / (2 * step * Math.hypot(1, gradient)), speed, .015);
            }
        }
        assertTrue(changes > 0);
    }

    @Test
    void setsChangeTheSpacingAndHeightOfWavesWithoutReversingTheFront() {
        double last = BeachSurf.arrival(38, 0);
        double fastest = 0, slowest = 10, weakest = 10, strongest = 0;
        for (int i = 1; i < 60 * 240; i++) {
            double t = i / 60.;
            double arrival = BeachSurf.arrival(38, t);
            double speed = (arrival - last) * 60;
            assertTrue(speed > 0 && speed < 2.5);
            last = arrival;
            fastest = Math.max(fastest, speed);
            slowest = Math.min(slowest, speed);
            double strength = BeachSurf.strength(38, t);
            strongest = Math.max(strongest, strength);
            weakest = Math.min(weakest, strength);
        }
        assertTrue(fastest - slowest > 1.);
        assertTrue(strongest - weakest > .55);
        for (int i = -80; i <= 80; i++) {
            for (int lane : new int[]{0, 16}) {
                double knot = LakeWaves.packet(i, lane);
                assertTrue(Math.abs(knot) <= 1);
                assertEquals(knot, LakeWaves.packet(i - .00001, lane), 1e-8);
                assertEquals(knot, LakeWaves.packet(i + .00001, lane), 1e-8);
            }
        }
    }

    @Test
    void continuousSwashAdvancesAndRetreatsOnTheSand() {
        for (int x = 20; x <= 70; x += 2) {
            double shore = BeachSurf.tideLine(x);
            double low = 1, high = -1;
            double previous = LakeWaves.height(x, shore, 0);
            for (int n = 1; n <= 600; ++n) {
                double t = n / 60.;
                double h = LakeWaves.height(x, shore, t);
                assertTrue(Math.abs(h - previous) < .01);
                previous = h;
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
            assertTrue(low < -.09 && high > .17);
        }
    }

    @Test
    void breakingCrestsEmitWithoutPaddlingAndRespectTheSpraySwitch() {
        var lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, -10);
        var boat = new Canoe();
        var paddle = new PaddlePose();
        var contacts = new WaterContacts();
        for (int frame = 0; frame < 90; frame++) {
            contacts.update(frame / 60., 1f / 60, boat, paddle, false, lake, 37, 1, -192);
        }
        assertTrue(contacts.dropCount > 0);
        contacts.bankSpray = false;
        for (int frame = 90; frame < 240; frame++) {
            contacts.update(frame / 60., 1f / 60, boat, paddle, false, lake, 37, 1, -192);
        }
        assertEquals(0, contacts.dropCount);
        contacts.bankSpray = true;
        for (int frame = 240; frame < 330; frame++) {
            contacts.update(frame / 60., 1f / 60, boat, paddle, false, lake, 37, 50, -192);
        }
        assertEquals(0, contacts.dropCount);
    }

}
