package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;

/** The docked canoe and fixed terrain give the benchmark one repeatable herd trajectory. */
final class BenchmarkHerd {
    static final int RATE = 60;
    private static final int STRIDE = 8 * ShoreMammals.HABITAT_COUNT;
    // Store only the fields consumed by the renderer. The entire five-minute
    // recording fits in 4.4 MiB, allocated once during warm-up with animals enabled.
    private final float[] poses = new float[(BenchmarkTour.DURATION * RATE + 1) * STRIDE];
    private final ShoreMammals simulation = new ShoreMammals();
    private final ShoreMammals replay = new ShoreMammals();
    private int recorded;
    private boolean seeking;

    boolean seeking() {
        return seeking;
    }

    ShoreMammals at(int tick, Canoe boat, LakeTerrain lake) {
        // Limit work on first visiting a distant part of the timeline. Never
        // show intervening poses racing through a paused camera view.
        int limit = Math.min(tick + 1, recorded + RATE);
        while (recorded < limit) {
            simulation.update(1. / RATE, boat, lake);
            int i = recorded++ * STRIDE;
            for (var a : simulation.animals) {
                poses[i++] = a.placed ? (float) a.x : Float.NaN;
                poses[i++] = (float) a.footY;
                poses[i++] = (float) a.z;
                poses[i++] = (float) a.heading;
                poses[i++] = (float) a.phase;
                poses[i++] = (float) a.gait;
                poses[i++] = (float) a.slopeX;
                poses[i++] = (float) a.slopeZ;
            }
        }
        seeking = tick >= recorded;
        if (seeking) {
            for (var a : replay.animals) a.placed = false;
            return replay;
        }
        if (tick == recorded - 1) return simulation;
        int i = tick * STRIDE;
        for (var a : replay.animals) {
            a.x = poses[i++];
            a.placed = !Double.isNaN(a.x);
            a.footY = poses[i++];
            a.z = poses[i++];
            a.heading = poses[i++];
            a.phase = poses[i++];
            a.gait = poses[i++];
            a.slopeX = poses[i++];
            a.slopeZ = poses[i++];
        }
        return replay;
    }

}
