package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.boating.BeachSurf;
import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ShoreDistanceTest {
    private static final LakeTerrain lake = new LakeTerrain();
    private static final ByteBuffer atlas = ByteBuffer.allocate(LakeFootprint.SIZE * LakeFootprint.SIZE * 4);

    @BeforeAll
    static void survey() {
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; ++i) lake.surveyPoint(i, -15);
        var island = new SceneryMesh();
        new AlpineShore(island, null).groundSurface();
        island.survey(lake, 0, true);
        var north = new SceneryMesh();
        NorthShore.surface(north);
        north.survey(lake, 0, false);
        new LakeFootprint(lake, atlas);
    }

    @Test
    void drinkingRequiresAReachableBankAndSupportedPaws() {
        var boat = new Canoe();
        boat.x = boat.z = 300;
        var herd = new ShoreMammals();
        herd.update(0, boat, lake);
        for (var a : herd.animals) a.thirst = .95;
        int drinks = 0;
        double[] previous = new double[herd.animals.length];
        for (int step = 0; step < 30 * 60; step++) {
            herd.update(1. / 60, boat, lake);
            for (int i = 0; i < herd.animals.length; i++) {
                var a = herd.animals[i];
                if (a.thirst < previous[i]) {
                    assertTrue(a.placed && a.speed < .05);
                    assertEquals(ShoreMammals.Activity.WATER, a.activity);
                    assertTrue(lake.pawGround(a.x, a.z) > .11);
                    double reach = (i < 2 ? 1.15 : .82) * a.size;
                    assertTrue(lake.height(a.x + reach * Math.sin(a.heading), a.z + reach * Math.cos(a.heading)) <= 0);
                    drinks++;
                }
                previous[i] = a.thirst;
            }
        }
        assertTrue(drinks > 60);
    }

    @Test
    void aClearCentreCanStillLeaveTheWolfsShoulderInsideTheCabin() {
        var point = Boathouse.world(-11.1, 0, -6);
        assertFalse(AlpineShore.inBuilding(point.x(), point.z()));
        assertTrue(AlpineShore.inBuilding(point.x(), point.z(), .85));
    }

    @Test
    void packedContoursMatchTheSimulationAndFaceOutFromTheRocks() {
        for (int z : new int[] {-36, -12, 16, 31, 36}) {
            int x = (int) Math.round(AlpineShore.coast(z));
            assertTrue(lake.distanceToBank(x - 2, z) < 0);
            assertTrue(lake.distanceToBank(x + 2, z) > 0);
            int index = 4 * ((z + 752) * LakeFootprint.SIZE + x + 752);
            assertEquals(lake.distanceToBank(x, z), Short.toUnsignedInt(atlas.getShort(index)) / 1024. - 32.);
            assertTrue(Byte.toUnsignedInt(atlas.get(index + 2)) > 128);
        }
        int x = (int) NorthShore.channel(-250);
        int index = 4 * ((1088 - 250) * LakeFootprint.SIZE + x + 148);
        assertEquals(lake.distanceToBank(x, -250), Short.toUnsignedInt(atlas.getShort(index)) / 1024. - 32.);
        assertTrue(lake.distanceToBank(x, -250) > 1);
        assertTrue(lake.distanceToBank(x + 16, -250) < 0);
    }

    @Test
    void refinedLandingChartKeepsTheThinWaterFilmInContactWithTheGround() {
        int count = 0;
        for (int z = -68; z < 72; z++) {
            for (int x = -72; x < 24; x++) {
                if (Math.abs(lake.distanceToBank(x, z)) > 4) continue;
                for (int i = 0; i < 4; i++) {
                    for (int j = 0; j < 4; j++) {
                        double ground = lake.plantingHeight(x + .25 * i + .125, z + .25 * j + .125);
                        if (Math.abs(ground) > .5) continue;
                        int u = 512 + 4 * (x + 72) + i, v = 4 * (z + 68) + j;
                        double mean = .25 * (level(u, v, 0) + level(u + 1, v, 0)
                                + level(u, v + 1, 0) + level(u + 1, v + 1, 0));
                        assertEquals(ground, mean, .09);
                        count++;
                    }
                }
            }
        }
        assertTrue(count > 8000);
    }

    @Test
    void northChartMatchesBothTrianglesAtTheRiverBanks() {
        int count = 0;
        for (int z = -375; z < -184; z++) {
            int centre = (int) NorthShore.channel(z);
            for (int x = centre - 16; x <= centre + 16; x++) {
                int u = x + 512, v = z + 512;
                double ends = .25 * (level(u, v, 2) + level(u + 1, v + 1, 2));
                for (int side = 0; side < 2; side++) {
                    double ground = lake.plantingHeight(x + .25 + .5 * side, z + .75 - .5 * side);
                    if (Math.abs(ground) > .5) continue;
                    assertEquals(ground, ends + .5 * level(u + side, v + 1 - side, 2), .00051);
                    count++;
                }
            }
        }
        assertTrue(count > 1000);
    }

    private static double level(int u, int v, int channel) {
        int texel = v * LakeFootprint.SIZE + u;
        return Short.toUnsignedInt(atlas.getShort(4 * texel + channel)) / 1024. - 32.;
    }

    @Test
    void waveDepthMatchesTheFilteredHeightTextureOnBothBanks() {
        for (int z : new int[] {-370, -260, -192, -62, 0, 30, 56}) {
            int centre = (int) (z < -120 ? NorthShore.channel(z) : AlpineShore.coast(z));
            for (int x = centre - 13; x <= centre + 13; ++x) {
                int u = x + 512, v = z + 512;
                double first = level(u, v, 2) * .63 + level(u + 1, v, 2) * .37;
                double second = level(u, v + 1, 2) * .63 + level(u + 1, v + 1, 2) * .37;
                assertEquals(-(.27 * first + .73 * second), lake.waveDepth(x + .37, z + .73), 1e-7);
            }
        }
        assertEquals(12, lake.waveDepth(-300, -150));
        assertEquals(12, new LakeTerrain().waveDepth(0, 0));
    }

    @Test
    void deepWaterBesideASteepShelfKeepsItsIncidentSwell() {
        int count = 0;
        for (int z = -40; z <= 40; ++z) {
            for (double offset = 3; offset < 8; offset += .5) {
                double x = AlpineShore.coast(z) + offset;
                double d = lake.distanceToBank(x, z);
                if (d < .5 || d >= 7.5 || lake.waveDepth(x, z) <= 3.7) continue;
                assertEquals(LakeWaves.height(x, z, 2.4), LakeWaves.height(x, z, 2.4, lake), 1e-7);
                count++;
            }
        }
        assertTrue(count > 0);
        // Partly sheltered water beside the landing. A passing trough stays a trough.
        double open = LakeWaves.height(7.8, 7.625, 3);
        assertTrue(open < -.10);
        assertEquals(open, LakeWaves.height(7.8, 7.625, 3, lake), .04);
    }

    @Test
    void crestsTravelTowardsTheBankAndStayWithinTheCullingEnvelope() {
        double x = AlpineShore.coast(36);
        int offshore = crestTime(x + 2.3), near = crestTime(x + .55);
        assertTrue(near > offshore && near - offshore < 120, "Crests should arrive offshore first");
        for (int n = 0; n < 600; n++) {
            double t = n / 60.;
            for (double d = -1; d <= 9; d += .25) {
                double height = LakeWaves.height(x + d, 36, t, lake);
                assertTrue(Math.abs(height) + 1 < LakeWaves.SURFACE_BOUND);
                assertTrue(Math.abs(height - LakeWaves.height(x + d, 36, t + .01, lake)) < .04);
            }
            assertEquals(LakeWaves.height(33, -188, t), LakeWaves.height(33, -188, t, lake));
            assertEquals(LakeWaves.height(80, 12, t), LakeWaves.height(80, 12, t, lake));
        }
    }

    @Test
    void crestsAreLocalToEachStretchOfShore() {
        double[][] gravel = new double[11][], sand = new double[11][];
        for (int i = 0; i < gravel.length; i++) {
            double z = -25 + 5 * i, x = 15 + 6 * i;
            gravel[i] = levels(AlpineShore.coast(z) + .7, z);
            sand[i] = levels(x, BeachSurf.tideLine(x) + .7);
        }
        for (double[][] bank : new double[][][] {gravel, sand}) {
            int simultaneous = 0;
            for (int i = 0; i < bank.length; i++) {
                for (int j = i + 3; j < bank.length; j++) {
                    double correlation = 0;
                    for (int k = 0; k < bank[i].length; k++) correlation += bank[i][k] * bank[j][k];
                    if (correlation > .5) simultaneous++;
                }
            }
            assertTrue(simultaneous < 10, simultaneous + " of 36 distant pairs move together");
        }
    }

    // Normalise each series so a shared phase still fails when amplitudes differ.
    private static double[] levels(double x, double z) {
        double[] series = new double[600];
        double sum = 0, variance = 0;
        for (int i = 0; i < series.length; i++) {
            series[i] = LakeWaves.height(x, z, i * .1, lake);
            sum += series[i];
        }
        for (int i = 0; i < series.length; i++) {
            series[i] -= sum / series.length;
            variance += series[i] * series[i];
        }
        assertTrue(variance > .1);
        double scale = 1 / Math.sqrt(variance);
        for (int i = 0; i < series.length; i++) series[i] *= scale;
        return series;
    }

    @Test
    void ripplesFollowBothSidesOfTheBendsTowardsTheLanding() {
        // Compare the same crest downstream and upstream, following the
        // centreline through each bend instead of testing a world-space axis.
        for (int z = -368; z <= -184; z += 4) {
            for (double offset : new double[] {-3, 0, 3}) {
                double upstream = 0, downstream = 0, energy = 0;
                for (int frame = 0; frame < 90; frame++) {
                    double time = 130 + frame * .13;
                    double height = atStation(offset, z, time);
                    double ahead = height - atStation(offset, z + .16, time + .12);
                    double behind = height - atStation(offset, z - .16, time + .12);
                    energy += height * height;
                    downstream += ahead * ahead;
                    upstream += behind * behind;
                }
                assertTrue(energy > .01, "Missing surface motion at " + z);
                assertTrue(downstream < upstream * .30, "Upstream crests at " + z + ", offset " + offset);
            }
        }
    }

    @Test
    void bothRiverMouthsJoinTheLakeContinuously() {
        for (double z : new double[] {-407, -374, -182, -151}) {
            for (double offset : new double[] {-6, 0, 6}) {
                for (double time = 0; time < 18; time += .25) {
                    double height = atStation(offset, z, time);
                    assertEquals(height, atStation(offset, z - .001, time), .002);
                    assertEquals(height, atStation(offset, z + .001, time), .002);
                    assertTrue(Math.abs(height) + 1 < LakeWaves.SURFACE_BOUND);
                }
            }
        }
    }

    private static double atStation(double offset, double z, double time) {
        return LakeWaves.height(NorthShore.channel(z) + offset, z, time, lake);
    }

    private static int crestTime(double x) {
        int peak = 0;
        double height = -1;
        for (int n = 0; n < 200; n++) {
            double wave = LakeWaves.height(x, 36, n / 60., lake);
            if (wave > height) {
                height = wave;
                peak = n;
            }
        }
        assertTrue(height > .14, "Expected a distinct crest");
        return peak;
    }

}
