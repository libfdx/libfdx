package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.samples.cedarinlet.boating.BeachSurf;
import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import io.github.libfdx.samples.cedarinlet.world.NorthShore;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.ShoreWalk;
import io.github.libfdx.samples.cedarinlet.world.Warehouse;
import java.io.IOException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BenchmarkTourTest {
    @Test
    void copiesEveryLocationAndAllMetricsInDisplayOrder() {
        var tour = new BenchmarkTour();
        tour.overall.record(12_750_000);
        for (var section : tour.sections) section.record(20_000_000);
        String header = "Cedar Inlet benchmark " + BenchmarkTour.VERSION + "   webgl   FULL   2546 × 1349";
        String[] lines = tour.reportText(header).split("\n");
        assertEquals(header, lines[0]);
        assertEquals("Location\tMin FPS\tAvg FPS\tMax FPS\tP99 ms\tFrames\tWorst ms", lines[1]);
        assertEquals("All\t78.4\t78.4\t78.4\t12.75\t1\t12.8", lines[2]);
        assertEquals(tour.sections.length + 3, lines.length);
        for (int i = 0; i < tour.sections.length; i++) {
            assertEquals(tour.sections[i].name + "\t50.0\t50.0\t50.0\t20.0\t1\t20.0", lines[i + 3]);
        }
        assertTrue(lines[lines.length - 1].startsWith("Moon & stars\t"));
    }

    @Test
    void reportsElapsedTimeWeightedRateAndIncludesOutliers() {
        var section = new BenchmarkTour.Section("test", 10);
        assertEquals(0, section.averageFps());
        section.record(0);
        section.record(10_000_000);
        section.record(40_000_000);
        assertEquals(25, section.minFps());
        assertEquals(100, section.maxFps());
        assertEquals(40, section.averageFps());
        for (int i = 0; i < 98; i++) section.record(15_000_000);
        assertEquals(15, section.p99Millis());
    }

    @Test
    void startupAndPauseDoNotCountButAStallIsNeverDiscarded() {
        var tour = new BenchmarkTour();
        long now = 0;
        tour.advance(now);
        for (int i = 0; i < BenchmarkTour.WARMUP * 10; i++) tour.advance(now += 100_000_000);
        assertEquals("Boat", tour.label());
        assertEquals(0, tour.overall.averageFps());
        tour.pause();
        tour.advance(now += 8_000_000_000L);
        tour.advance(now += 2_000_000_000L);
        assertEquals(.5, tour.overall.minFps());
        assertEquals(0, tour.second());
        int frames = BenchmarkTour.DURATION * 10;
        for (int i = 1; i < frames; i++) tour.advance(now += 100_000_000);
        assertTrue(tour.finished());
        assertEquals(BenchmarkTour.DURATION, tour.second());
        assertTrue(tour.results());
        assertEquals(frames / (BenchmarkTour.DURATION + 1.9), tour.overall.averageFps(), .000001);
        for (var section : tour.sections) assertEquals(10, section.maxFps());
        assertEquals(10, tour.sections[1].averageFps());
        tour.advance(now + 9_000_000_000L);
        assertEquals(.5, tour.overall.minFps());
    }

    @Test
    void sprayHullAndWildlifeAdvanceOnlyWithTheSceneClock() {
        var tour = new BenchmarkTour();
        long now = 0;
        tour.advance(now);
        assertEquals(0, tour.sceneStep());
        for (int i = 0; i < 29; i++) tour.advance(now += 100_000_000);
        tour.advance(now += 83_000_000);
        tour.advance(now += 50_000_000);
        assertEquals(3, tour.sceneTime());
        assertEquals(.017, tour.sceneStep(), 1e-7);
        tour.advance(now += 500_000_000);
        assertEquals(.1, tour.sceneStep(), 1e-7);
        assertEquals(2, tour.overall.averageFps());
        tour.advance(now);
        assertEquals(0, tour.sceneStep());
        tour.advance(now += 24_000_000);
        assertEquals(.024, tour.sceneStep(), 1e-7);
        tour.pause();
        assertEquals(0, tour.sceneStep());
        tour.advance(now += 5_000_000_000L);
        assertEquals(0, tour.sceneStep());
        tour.seek(299_990);
        tour.togglePlayback();
        tour.advance(now += 10_000_000);
        assertEquals(0, tour.sceneStep());
        tour.advance(now += 30_000_000);
        assertEquals(.01, tour.sceneStep(), 1e-7);
        tour.advance(now += 10_000_000);
        assertEquals(0, tour.sceneStep());
    }

    @Test
    void cloudAndWaveClockStartsAtTheSamePhaseAfterLoadingOrRestarting() {
        var fast = new BenchmarkTour();
        var slow = new BenchmarkTour();
        long later = 1_234_000_000_000L;
        assertEquals(0, fast.sceneTime());
        for (int i = 0; i <= 480; i++) fast.advance(10_000_000L * i);
        for (int i = 0; i <= 64; i++) slow.advance(later + 75_000_000L * i);
        assertEquals(4.8, fast.sceneTime(), .000001);
        assertEquals(fast.sceneTime(), slow.sceneTime());
        fast.pause();
        fast.advance(later);
        assertEquals(fast.sceneTime(), slow.sceneTime());
        var again = new BenchmarkTour();
        again.advance(later);
        for (int i = 1; i <= 30; i++) again.advance(later + i * 100_000_000L);
        assertEquals("Boat", again.label());
        assertEquals(3, again.sceneTime());
    }

    @Test
    void scrubbingRestoresTheSamePoseAndClockAcrossWeatherAndLightingBoundaries() {
        var tour = new BenchmarkTour();
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1280, 800).nearFar(.18f, 22000);
        tour.seek(102_007);
        assertEquals("1:42.007", tour.timestamp());
        assertEquals("Wave wash", tour.label());
        assertEquals(105.007, tour.sceneTime(), 1e-6);
        tour.position(camera);
        double x = camera.position().x(), y = camera.position().y(), z = camera.position().z();
        double dx = camera.direction().x(), dy = camera.direction().y(), dz = camera.direction().z();
        tour.seek(236_000);
        assertEquals("Dark room", tour.label());
        tour.position(camera);
        assertTrue(camera.position().x() > -33.7 && camera.direction().x() < -.6);
        assertTrue(tour.flashlight());
        assertEquals(1, tour.nightfall());
        tour.step(-1);
        assertFalse(tour.flashlight());
        assertEquals("Dispatch", tour.label());
        tour.seek(253_500);
        assertEquals("Flashlight", tour.label());
        assertTrue(tour.flashlight());
        tour.position(camera);
        assertNear(camera, new SceneryMesh.Point(-40.342f, 3.267f, 22.574f));
        tour.seek(132_500);
        assertEquals(1, tour.snow());
        assertEquals(0, tour.nightfall());
        tour.seek(102_007);
        assertTrue(tour.consumeSeek());
        assertFalse(tour.consumeSeek());
        assertEquals(0, tour.snow());
        tour.position(camera);
        assertEquals(x, camera.position().x());
        assertEquals(y, camera.position().y());
        assertEquals(z, camera.position().z());
        assertEquals(dx, camera.direction().x());
        assertEquals(dy, camera.direction().y());
        assertEquals(dz, camera.direction().z());
    }

    @Test
    void changesToPlaybackNeverEnterTimingStatisticsOrCountTheWaitOnResume() {
        var tour = new BenchmarkTour();
        for (long now = 0; now <= 3_100_000_000L; now += 100_000_000) tour.advance(now);
        assertEquals(10, tour.overall.averageFps());
        tour.togglePlayback();
        tour.advance(20_000_000_000L);
        assertTrue(tour.reviewing());
        assertTrue(tour.paused());
        assertEquals(100, tour.millis());
        tour.togglePlayback();
        tour.advance(30_000_000_000L);
        assertEquals(100, tour.millis());
        tour.advance(30_017_000_000L);
        assertEquals(117, tour.millis());
        tour.seek(299_950);
        tour.togglePlayback();
        tour.advance(31_000_000_000L);
        tour.advance(31_076_000_000L);
        assertTrue(tour.finished());
        assertFalse(tour.results());
        assertTrue(tour.paused());
        assertEquals("Moon & stars", tour.label());
        assertEquals("5:00.000", tour.timestamp());
        assertEquals(10, tour.overall.averageFps());
        assertEquals(0, tour.sections[tour.sections.length - 1].maxFps());
        tour.step(-10);
        assertEquals(299990, tour.millis());
        assertFalse(tour.finished());
        tour.step(Integer.MAX_VALUE);
        assertTrue(tour.finished());
        tour.togglePlayback();
        assertEquals("Boat", tour.label());
        assertFalse(tour.paused());
        tour.step(Integer.MIN_VALUE);
        assertEquals("0:00.000", tour.timestamp());
        assertTrue(tour.paused());
    }

    private static LakeTerrain levelHabitat() {
        var lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, 1);
        return lake;
    }

    @Test
    void fractionalPlaybackUsesTheSameMidpointOnFirstVisitAndRewind() {
        var tour = new BenchmarkTour();
        var lake = levelHabitat();
        var canoe = new Canoe();
        canoe.reset();
        var direct = new ShoreMammals();
        direct.update(1. / BenchmarkHerd.RATE, canoe, lake);
        direct.update(1. / BenchmarkHerd.RATE, canoe, lake);
        var wolf = direct.animals[5];
        double x = (float) wolf.x, z = (float) wolf.z, heading = (float) wolf.heading;
        direct.update(1. / BenchmarkHerd.RATE, canoe, lake);
        tour.seek(25); // Halfway between ticks 1 and 2.
        var first = tour.herd(canoe, lake).animals[5];
        assertTrue(first.placed);
        assertEquals((x + (float) wolf.x) * .5, first.x);
        assertEquals((z + (float) wolf.z) * .5, first.z);
        assertEquals((heading + (float) wolf.heading) * .5, first.heading);
        double phase = first.phase;
        tour.seek(500);
        tour.herd(canoe, lake);
        tour.seek(25);
        var again = tour.herd(canoe, lake).animals[5];
        assertEquals((x + (float) wolf.x) * .5, again.x);
        assertEquals((z + (float) wolf.z) * .5, again.z);
        assertEquals(phase, again.phase);
    }

    @Test
    void anInterpolatedStrideRunsForwardThroughTheEndOfItsClip() {
        var lake = levelHabitat();
        var canoe = new Canoe();
        canoe.reset();
        var recording = new BenchmarkHerd();
        double previous = recording.at(0, canoe, lake).animals[5].phase;
        int wraps = 0;
        for (int i = 1; i <= 240; i++) {
            double current = recording.at(i * .5, canoe, lake).animals[5].phase;
            if (current < previous) wraps++;
            assertTrue(current >= 0 && current < 1);
            assertTrue((current - previous + 1) % 1 < .032);
            previous = current;
        }
        assertTrue(wraps > 0);
    }

    @Test
    void aFirstJumpHasBoundedWorkAndSubsequentScrubsRestoreTheRecordedHerdImmediately() {
        var tour = new BenchmarkTour();
        var lake = levelHabitat();
        var canoe = new Canoe();
        canoe.reset();
        tour.seek(2500);
        var loading = tour.herd(canoe, lake);
        assertTrue(tour.seekingHerd());
        for (var animal : loading.animals) assertFalse(animal.placed);
        tour.herd(canoe, lake);
        var herd = tour.herd(canoe, lake);
        assertFalse(tour.seekingHerd());
        var wolf = herd.animals[5];
        assertTrue(wolf.placed);
        float x = (float) wolf.x, z = (float) wolf.z, heading = (float) wolf.heading, phase = (float) wolf.phase;
        float gait = (float) wolf.gait, rest = (float) wolf.rest, pivot = (float) wolf.pivot;
        tour.step(500);
        tour.herd(canoe, lake);
        tour.seek(0);
        tour.herd(canoe, lake);
        tour.seek(2500);
        var restored = tour.herd(canoe, lake).animals[5];
        assertFalse(tour.seekingHerd());
        assertTrue(restored.placed);
        assertEquals(x, restored.x);
        assertEquals(z, restored.z);
        assertEquals(heading, restored.heading);
        assertEquals(phase, restored.phase);
        assertEquals(gait, restored.gait);
        assertEquals(rest, restored.rest);
        assertEquals(pivot, restored.pivot);
    }

    @Test
    void routeFacesTheGlazedWallCrossesTheWashAndFollowsTheChannel() {
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1280, 800).nearFar(.18f, 22000);
        BenchmarkTour.sample(camera, 63);
        var look = camera.direction();
        double a = Math.toRadians(BenchmarkTour.AZIMUTH), h = Math.toRadians(BenchmarkTour.ELEVATION);
        double facing = Math.cos(h) * (look.x() * Math.sin(a) - look.z() * Math.cos(a)) + look.y() * Math.sin(h);
        // Frame the sun off-axis so the bright window and the beams against the dark wall are both visible.
        assertTrue(look.x() > .95 && look.y() > .1);
        double side = Math.cos(h) * (look.z() * Math.sin(a) + look.x() * Math.cos(a))
                / Math.hypot(look.x(), look.z());
        double horizontalExtent = facing * Math.tan(Math.toRadians(34)) * 1280 / 800;
        assertTrue(side > horizontalExtent / 3 && side < horizontalExtent);
        BenchmarkTour.sample(camera, 95);
        var p = camera.position();
        assertEquals(8, p.z() - BeachSurf.tideLine(p.x()), .001);
        BenchmarkTour.sample(camera, 101);
        assertTrue(camera.position().y() < 1.5);
        assertEquals(-1.8, camera.position().z() - BeachSurf.tideLine(camera.position().x()), .001);
        for (int i = 124 * 60; i <= 146 * 60; i++) {
            BenchmarkTour.sample(camera, i / 60.);
            double z = camera.position().z();
            assertEquals(NorthShore.channel(z), camera.position().x(), 4);
            assertTrue(camera.position().y() >= 3 && camera.direction().y() < 0);
        }
    }

    @Test
    void oneRunCoversSnowSunsetAndBothNightInteriors() {
        var tour = new BenchmarkTour();
        long now = 0;
        tour.advance(now);
        float lastNight = 0, lastSnow = 0;
        for (int i = -BenchmarkTour.WARMUP * 10; i < BenchmarkTour.DURATION * 10; i++) {
            float snow = tour.snow(), night = tour.nightfall();
            assertTrue(Math.abs(snow - lastSnow) < .02);
            assertTrue(night >= lastNight && night - lastNight < .012);
            if (i <= 1160 || i >= 1590) assertEquals(0, snow);
            if (i >= 1240 && i <= 1510) assertEquals(1, snow);
            if (i <= 1590) assertEquals(0, night);
            if (i >= 1720) assertEquals(1, night);
            if (i >= 2900) assertEquals("Moon & stars", tour.label());
            if (i == 1910) assertEquals("Dining table", tour.label());
            if (i == 1980) assertEquals("Kitchen", tour.label());
            if (i == 2300) assertEquals("Dispatch", tour.label());
            assertEquals(i >= 2360 && i < 2650, tour.flashlight());
            lastSnow = snow;
            lastNight = night;
            tour.advance(now += 100_000_000);
        }
        assertTrue(tour.finished());
    }

    @Test
    void finaleFramesTheMoonAboveTheLakeAfterTheRearDoors() {
        var night = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1280, 800).nearFar(.18f, 22000);
        double a = Math.toRadians(BenchmarkTour.AZIMUTH), h = Math.toRadians(BenchmarkTour.ELEVATION);
        BenchmarkTour.sample(night, 289.2);
        assertEquals(Warehouse.X, night.position().x(), .2);
        assertEquals(Warehouse.BACK, night.position().z(), .5);
        for (int i = 293 * 60; i <= BenchmarkTour.DURATION * 60; i++) {
            BenchmarkTour.sample(night, i / 60.);
            var d = night.direction();
            double facing = Math.cos(h) * (d.x() * Math.sin(a) - d.z() * Math.cos(a)) + d.y() * Math.sin(h);
            assertTrue(night.position().z() > Warehouse.BACK + 8);
            assertTrue(facing > Math.cos(Math.toRadians(i <= 298 * 60 ? 21 : 34)));
        }
    }

    @Test
    void nightTourClearsTheFurnitureDoorwaysAndLightBaffle() throws IOException {
        Warehouse warehouse;
        try (var data = getClass().getResourceAsStream("/structures/warehouse.glb")) {
            assertNotNull(data);
            warehouse = new Warehouse(data.readAllBytes(), new SceneryMesh());
        }
        var walk = new ShoreWalk(new LakeTerrain(), warehouse);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1280, 800).nearFar(.18f, 22000);
        var porch = Boathouse.world(-7, 3, -3.4);
        camera.position(porch.x(), porch.y(), porch.z()).direction(-1, 0, 0).update();
        walk.start(camera, true);
        walk.toggleDoor();
        walk.swing(1, false);
        // Use the same standing clearance as normal play. An obstructed
        // landing would move the eye back to the loading apron.
        for (int i = 185 * 60; i <= 289 * 60; i++) {
            if (i > 206 * 60 && i < 217 * 60) continue;
            BenchmarkTour.sample(camera, i / 60.);
            var p = camera.position();
            float x = p.x(), z = p.z();
            if (i == 191 * 60) assertNear(camera, Boathouse.world(-5.31, 2.56, -7.5));
            if (i == 197 * 60) assertNear(camera, Boathouse.world(-6, 2.57, -9.45));
            if (i == 230 * 60) assertTrue(Math.hypot(x + 27, z - 17.5) < 1.2);
            if (i == 251 * 60) assertTrue(Warehouse.behindBaffle(x, p.y(), z));
            if (i == 275 * 60) assertTrue(Warehouse.inPumpRoom(x, p.y(), z));
            if (i == 278 * 60) assertTrue(z > 37 && x < -26 && camera.direction().z() > .95);
            if (i == 282 * 60) assertTrue(z > 41 && x < -30 && camera.direction().z() > .9);
            walk.start(camera, true);
            assertEquals(x, p.x(), .001, "Obstruction at frame " + i);
            assertEquals(z, p.z(), .001, "Obstruction at frame " + i);
        }
    }

    private static void assertNear(Camera camera, SceneryMesh.Point target) {
        var eye = camera.position();
        double dx = target.x() - eye.x(), dy = target.y() - eye.y(), dz = target.z() - eye.z();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        var look = camera.direction();
        assertTrue(distance < 1.3);
        assertTrue((dx * look.x() + dy * look.y() + dz * look.z()) / distance > .85);
    }

    @Test
    void railIsContinuousFromTheDocksThroughBothBuildingsAndAboveTheClouds() {
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(1280, 800).nearFar(.18f, 22000);
        BenchmarkTour.sample(camera, 0);
        for (int i = 1; i <= BenchmarkTour.DURATION * 60; i++) {
            var p = camera.position();
            var d = camera.direction();
            float x = p.x(), y = p.y(), z = p.z(), dx = d.x(), dy = d.y(), dz = d.z();
            BenchmarkTour.sample(camera, i / 60.);
            assertTrue(Math.hypot(Math.hypot(p.x() - x, p.y() - y), p.z() - z) < 6);
            assertTrue(d.x() * dx + d.y() * dy + d.z() * dz > .999);
        }
        BenchmarkTour.sample(camera, 9);
        assertTrue(camera.position().y() < 0);
        BenchmarkTour.sample(camera, 29);
        var cabin = Boathouse.world(-7.1, 3.17, -7.2);
        assertEquals(cabin.x(), camera.position().x(), .001);
        assertEquals(cabin.z(), camera.position().z(), .001);
        BenchmarkTour.sample(camera, 51);
        assertEquals(-13, camera.position().x());
        assertEquals(32, camera.position().z());
        BenchmarkTour.sample(camera, 159);
        assertTrue(camera.position().y() > 2000);
    }

}
