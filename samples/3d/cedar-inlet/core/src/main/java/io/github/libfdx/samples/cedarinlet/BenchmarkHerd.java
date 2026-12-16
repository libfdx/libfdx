package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;

/** The docked canoe and fixed terrain give the benchmark one repeatable herd trajectory. */
final class BenchmarkHerd {
    static final int RATE = 60;
    private static final int STRIDE = 10 * ShoreMammals.HABITAT_COUNT;
    // Store only the fields consumed by the renderer. The entire five-minute
    // recording fits in 5.5 MiB, allocated once during warm-up with animals enabled.
    private final float[] poses = new float[(BenchmarkTour.DURATION * RATE + 1) * STRIDE];
    private final ShoreMammals simulation = new ShoreMammals();
    private final ShoreMammals replay = new ShoreMammals();
    private int recorded;
    private boolean seeking;

    boolean seeking() {
        return seeking;
    }

    ShoreMammals at(double tick, Canoe boat, LakeTerrain lake) {
        // Limit work on first visiting a distant part of the timeline. Never
        // show intervening poses racing through a paused camera view.
        int lower = (int) tick, upper = (int) Math.ceil(tick);
        int limit = Math.min(upper + 1, recorded + RATE);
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
                poses[i++] = (float) a.pivot;
                poses[i++] = (float) a.rest;
                poses[i++] = (float) a.slopeX;
                poses[i++] = (float) a.slopeZ;
            }
        }
        seeking = upper >= recorded;
        if (seeking) {
            for (var a : replay.animals) a.placed = false;
            return replay;
        }
        // Use the same precision on the first visit as on a scrub. The camera
        // clock can run much faster than the fixed simulation and between ticks.
        double alpha = tick - lower;
        int i = lower * STRIDE;
        for (var a : replay.animals) {
            int j = i + (upper - lower) * STRIDE;
            if (Float.isNaN(poses[j])) j = i;
            a.placed = !Float.isNaN(poses[i]);
            a.x = mix(i++, j++, alpha);
            a.footY = mix(i++, j++, alpha);
            a.z = mix(i++, j++, alpha);
            // Steering accumulates heading continuously. Only the gait wraps.
            a.heading = mix(i++, j++, alpha);
            double phase = poses[i++], step = poses[j++] - phase;
            a.phase = (phase + (step < 0 ? step + 1 : step) * alpha) % 1;
            a.gait = mix(i++, j++, alpha);
            a.pivot = mix(i++, j++, alpha);
            a.rest = mix(i++, j++, alpha);
            a.slopeX = mix(i++, j++, alpha);
            a.slopeZ = mix(i++, j++, alpha);
        }
        return replay;
    }

    private double mix(int i, int j, double alpha) {
        double from = poses[i];
        return from + (poses[j] - from) * alpha;
    }

}
