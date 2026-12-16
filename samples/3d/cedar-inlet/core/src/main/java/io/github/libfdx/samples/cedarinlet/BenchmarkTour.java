package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.samples.cedarinlet.boating.BeachSurf;
import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.wildlife.ShoreMammals;
import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.NorthShore;

/** A versioned camera rail and frame-interval recorder shared by all Cedar Inlet launchers. */
final class BenchmarkTour {
    static final String VERSION = "Inlet 3";
    static final int WARMUP = 3;
    // The low north-east sun shines through the long glazed wall. Keep a break in the
    // cloud field around the disc without switching off the volumetric cloud pass.
    static final float AZIMUTH = 52, ELEVATION = 20, CLOUD_COVER = .68f, CLEARING = 31;
    private static final long SECOND = 1_000_000_000L;

    // The moon uses the same direction as the night lighting. Keep headings unwrapped on departure.
    private static final double MOON = -180 - AZIMUTH;
    private static final int TORCH_ON = 236, TORCH_OFF = 265;

    // Metres, seconds and unwrapped degrees. Zero heading looks along +Z.
    private static final double[][] PATH = {
        {0, 3.3, 2.91, 16.75, 190, -2},
        {3, 6.9, 2.08, 8, 173, -13},
        {5, 9.4, 1.2, 3.4, 235, -15},
        {7, 10.3, .18, 1.8, 304, -13},
        {9, 11.3, -.72, 2.3, 363, -4},
        {12, 12, -.5, 6, 295, 9},
        {14, 9, 1.7, 7, 242, 1},
        {17, 1.2, 2.66, 4.94, 213, 0},
        {20, -1.5, 3.17, -3, 220, -3},
        cabin(22, -6.95, -1.7, 253, -4),
        cabin(24, -6.95, -4.25, 256, -6),
        cabin(26, -6.95, -6.35, 224, -13),
        cabin(29, -7.1, -7.2, 312, -14),
        cabin(32, -6.95, -6.1, 428, -10),
        cabin(34, -6.95, -3.4, 436, -5),
        cabin(36, -6.95, -1.3, 394, 0),
        {39, -3, 3.65, 2, 333, -6},
        {42, -9, 3.82, 9.5, 322, -4},
        {44, -13, 3.6, 12.6, 359, 2},
        {47, -13, 3.55, 20, 380, 7},
        {51, -13, 3.18, 32, 328, -4},
        {55, -13.25, 3.76, 36, 199, 6},
        {57, -13.8, 3.53, 34, 160, 5},
        {60, -14.1, 3.25, 31, 111, 8},
        {63, -13.45, 3.13, 28.5, 87, 12},
        {66, -12.6, 3.42, 26, 95, 4},
        {69, -12.8, 3.58, 24, 149, -6},
        {71, -13, 3.49, 22, 166, -5},
        {74, -13, 3.48, 12, 187, -1},
        {77, -7.3, 5.5, 6, 111, -19},
        {80, 9, 9, 3, 168, -21},
        {83, 18, 13, -17, 240, -16},
        {86, 22, 11, -58, 188, -12},
        {89, 12, 8, -126, 167, -9},
        beach(92, 19, 6, 15, 148, -23),
        beach(95, 27, 2.8, 8, 138, -18),
        beach(98, 33, 1.45, 2.4, 91, -9),
        beach(101, 38, 1.25, -1.8, 44, -7),
        beach(104, 44, 1.65, -1.4, 53, -12),
        beach(107, 52, 5.8, 3, 119, -47),
        beach(110, 63, 4.3, -4, 67, -12),
        {112, 74, 5.8, -178, 98, -14},
        {114, 83, 8.2, -171, 151, -28},
        {116, 96, 28, -158, 119, -35},
        {119, 144, 65, -144, 97, -22},
        {122, 208, 86, -142, 149, -42},
        river(124, -164, 94, 93, -50),
        river(126, -184, 79, 83, -52),
        river(128, -204, 56, 58, -55),
        river(130, -224, 33, 35, -52),
        river(132, -244, 21, 28, -44),
        river(133, -254, 14, 24, -36),
        river(134, -264, 9, 20, -26),
        river(135, -274, 6, 18, -18),
        river(136, -284, 4, 16, -13),
        river(137, -294, 3.5, 16, -11),
        river(138, -304, 4, 16, -15),
        river(139, -314, 5.5, 16, -17),
        river(140, -324, 6.5, 16, -20),
        river(141, -334, 8, 18, -24),
        river(142, -344, 12, 22, -29),
        river(144, -364, 28, 33, -41),
        river(146, -384, 86, 24, -40),
        {148, 281, 211, -370, 63, -29},
        {151, 307, 611, -185, 4, -13},
        {155, 296, 1300, 60, -57, -7},
        {159, 242, 2150, 420, -142, -42},
        {163, 95, 1760, 656, MOON + 14, -1},
        {167, 67, 730, 435, -192, -12},
        {170, 32, 168, 183, -170, -19},
        {172, 12, 37, 71, -164, -22},
        {175, 13, 5, 13, -138, -14},
        {177, 6.4, 3.42, 7, -116, -8},
        {179, 1.2, 2.66, 4.94, -147, 0},
        {182, -1.5, 3.17, -3, -140, -3},
        // Pass the open door before moving right towards the dining table.
        cabin(184, -6.95, -1.7, -107, -4),
        cabin(186, -6.95, -4.25, -119, -8),
        cabin(188, -6.68, -5.85, -148, -11),
        cabin(191, -6.10, 2.95, -7.16, -184, -22),
        cabin(193, -5.98, 2.84, -7.86, -194, -18),
        cabin(196, -6.04, 3.04, -8.81, -128, -8),
        cabin(199, -6.81, 3.04, -8.73, -84, -8),
        cabin(202, -7.27, -7.47, -8, -14),
        cabin(204, -6.98, -5.65, 65, -5),
        cabin(206, -6.95, -3.55, 77, 0),
        cabin(208, -6.95, -1.25, 35, 0),
        {211, -3, 3.65, 2, -27, -6},
        {214, -9, 3.82, 9.5, -38, -4},
        {216, -13, 3.6, 12.6, -5, 2},
        // Turn into dispatch and track along the lamp-lit workbench.
        {219, -13.6, 3.65, 18.7, -38, 4},
        {222, -18, 3.55, 20.55, -88, 0},
        {224, -22.8, 3.46, 20.6, -99, -6},
        {226, -25.3, 3.36, 19.6, -133, -9},
        {229, -26.25, 3.47, 18.47, -161, -8},
        {232, -28.45, 3.43, 18.28, -201, -9},
        {235, -30.65, 3.53, 19.52, -85, 1},
        {237, -32.45, 3.55, 20.6, -78, 0},
        {239, -34.5, 3.55, 20.57, -101, -3},
        // Go around the opaque return wall. Sweep the beam along the
        // switchboards, turn at the end of the aisle and retrace the bend.
        {241, -34.86, 3.52, 18.2, -162, -7},
        {243, -35.56, 3.51, 16.92, -93, -6},
        {245, -37.1, 3.44, 16.86, -70, 4},
        {247, -38.27, 3.41, 17.35, -41, -8},
        // Pass close enough for the beam to catch the maker's plate on F-06.
        {249.8, -38.38, 3.41, 19.72, -63, 6},
        {252.2, -39.03, 3.48, 21.87, -72, -7},
        {253.5, -39.21, 3.45, 22.26, -80, -8},
        {254.4, -39.14, 3.43, 22.43, -97, -9},
        {256.4, -38.25, 3.55, 21.88, -193, -4},
        {258.4, -37.8, 3.4, 19.64, -219, 5},
        {260, -37.65, 3.48, 17.2, -226, -9},
        {261.6, -35.12, 3.51, 16.84, -286, -6},
        {263.5, -34.66, 3.52, 19.72, -317, -3},
        {265, -32.43, 3.54, 20.56, -281, -4},
        // Continue past the pump room tanks through the second partition.
        {267, -28.9, 3.48, 20.3, -290, -4},
        {269, -27.5, 3.55, 22.6, -352, 1},
        {271, -27.4, 3.49, 26.2, -385, 7},
        {273, -27.42, 3.44, 29.3, -409, 4},
        {275, -27.36, 3.53, 33.1, -378, -3},
        // Establish the three windows, then track in towards the two gauges.
        {276.5, -27.36, 3.7, 35.83, -359, -9},
        {278, -27.1, 3.81, 37.3, -365, -10},
        {280, -28.48, 3.64, 39.66, -394, -9},
        {281.8, -30.12, 3.5, 41.12, -377, -13},
        {282.7, -30.48, 3.44, 41.4, -367, -12},
        // Back away from the bench and leave through 03 Service. Clear the
        // drums at the third gate before turning through the loading doors.
        {284.3, -28.6, 3.62, 39.66, -302, -4},
        {285.5, -24.9, 3.63, 38.31, -261, 0},
        {286.5, -21.2, 3.62, 38.18, -270, 2},
        {287.5, -16.52, 3.62, 38.09, -285, 3},
        {288.5, -13.43, 3.88, 40.3, -345, 1},
        {289.5, -13, 4.1, 47, -345, 3},
        {291, -11, 5, 55, -286, 12},
        {293, -5, 5.5, 59, MOON - 19, ELEVATION + 1},
        {296, 4, 5.3, 59, MOON, ELEVATION + 11},
        {298, 9, 5.1, 57, MOON + 19, ELEVATION + 10},
        {300, 12, 5, 55, MOON + 35, ELEVATION + 4}
    };
    static final int DURATION = (int) PATH[PATH.length - 1][0];
    final Section[] sections = {
        new Section("Boat", 7), new Section("Trout", 14), new Section("Dock", 22),
        new Section("Cabin", 36), new Section("Woodland", 44), new Section("Warehouse", 57),
        new Section("Window rays", 69), new Section("Hall exit", 74), new Section("Shore flight", 89),
        new Section("Breakers", 98), new Section("Wave wash", 110), new Section("Wildlife", 116),
        new Section("First snow", 124), new Section("Snow river", 133), new Section("River bends", 146),
        new Section("Ascent", 151), new Section("Clouds", 159), new Section("Sunset", 172),
        new Section("Night dock", 186),
        new Section("Dining table", 194), new Section("Kitchen", 201), new Section("Cabin exit", 208),
        new Section("Night woods", 216), new Section("Night hall", 224), new Section("Dispatch", TORCH_ON),
        new Section("Dark room", 243), new Section("Flashlight", TORCH_OFF),
        new Section("Pump room", 276), new Section("Service bay", 286),
        new Section("Rear doors", 290), new Section("Moon & stars", DURATION)
    };
    final Section overall = new Section("All", DURATION);
    private long previous;
    private long time = -WARMUP * SECOND;
    private long frameStep;
    private BenchmarkHerd animals;
    private int section;
    private boolean started;
    private boolean reviewing, paused, seekPending;

    boolean flashlight() {
        return time >= TORCH_ON * SECOND && time < TORCH_OFF * SECOND;
    }

    // The weather follows tour time, including pauses and the travel limit after a stall.
    private float transition(int from, int to) {
        float t = (float) Math.clamp((time / 1e9 - from) / (to - from), 0., 1.);
        return t * t * (3 - 2 * t);
    }

    float snow() {
        return transition(116, 124) - transition(151, 159);
    }

    float nightfall() {
        return transition(159, 172);
    }

    private static double[] cabin(double time, double x, double z, double heading, double pitch) {
        return cabin(time, x, 3.17, z, heading, pitch);
    }

    private static double[] cabin(double time, double x, double height, double z, double heading, double pitch) {
        var eye = Boathouse.world(x, height, z);
        return new double[]{time, eye.x(), eye.y(), eye.z(), heading, pitch};
    }

    // Offsets follow the same shore and river as the terrain, in summer and winter.
    private static double[] beach(double time, double x, double height, double offshore, double yaw, double pitch) {
        return new double[]{time, x, height, BeachSurf.tideLine(x) + offshore, yaw, pitch};
    }

    private static double[] river(double time, double z, double height, double lookAhead, double pitch) {
        double x = NorthShore.channel(z);
        double heading = 180 - Math.toDegrees(Math.atan2(NorthShore.channel(z - lookAhead) - x, lookAhead));
        return new double[]{time, x, height, z, heading, pitch};
    }

    static final class Section {
        final String name;
        final int end;
        private int frames;
        private long total, shortest = Long.MAX_VALUE, longest;
        // Quarter-millisecond buckets keep storage bounded even for uncapped desktop runs.
        private final int[] histogram = new int[4001];

        Section(String name, int end) {
            this.name = name;
            this.end = end;
        }

        void record(long nanos) {
            if (nanos <= 0) return;
            frames++;
            total += nanos;
            shortest = Math.min(shortest, nanos);
            longest = Math.max(longest, nanos);
            histogram[(int) Math.min(histogram.length - 1, nanos / 250_000)]++;
        }

        double minFps() {
            return frames == 0 ? 0 : (double) SECOND / longest;
        }

        double maxFps() {
            return frames == 0 ? 0 : (double) SECOND / shortest;
        }

        double averageFps() {
            return frames == 0 ? 0 : (double) SECOND * frames / total;
        }

        double p99Millis() {
            if (frames == 0) return 0;
            int count = frames - frames / 100;
            for (int i = 0; i < histogram.length; i++) {
                count -= histogram[i];
                if (count <= 0) return i * .25;
            }
            return 0;
        }

        String report() {
            return name + "  frames=" + frames + "  minFPS=" + tenth(minFps()) + "  avgFPS=" + tenth(averageFps())
                    + "  maxFPS=" + tenth(maxFps()) + "  p99ms=" + p99Millis() + "  worstMs=" + tenth(longest / 1e6);
        }

        private void appendRow(StringBuilder out) {
            out.append('\n').append(name).append('\t').append(tenth(minFps())).append('\t').append(tenth(averageFps()))
                    .append('\t').append(tenth(maxFps())).append('\t').append(p99Millis())
                    .append('\t').append(frames).append('\t').append(tenth(longest / 1e6));
        }

    }

    /** Build the complete table on demand, independently of the scroll window and compact layout. */
    String reportText(String header) {
        var out = new StringBuilder(2048).append(header)
                .append("\nLocation\tMin FPS\tAvg FPS\tMax FPS\tP99 ms\tFrames\tWorst ms");
        overall.appendRow(out);
        for (var section : sections) section.appendRow(out);
        return out.toString();
    }

    static String tenth(double n) {
        long value = Math.round(n * 10);
        return value / 10 + "." + value % 10;
    }

    /** Attribute the interval to the pose that was just presented. Keep stalls in the timing data. */
    void advance(long now) {
        frameStep = 0;
        if (paused || finished()) return;
        if (started) {
            long interval = now - previous;
            if (interval <= 0) return;
            if (time >= 0 && !reviewing) {
                overall.record(interval);
                sections[section].record(interval);
            }
            // Limit travel after a stall so a slow machine still traverses every segment.
            long step = Math.min(SECOND / 10, interval);
            frameStep = Math.min(time < 0 ? -time : DURATION * SECOND - time, step);
            time += frameStep;
            if (time >= sections[section].end * SECOND) section++;
            if (reviewing && finished()) paused = true;
        }
        started = true;
        previous = now;
    }

    // A lifecycle suspension only drops the wall-clock interval. A user edit
    // leaves timed mode for the rest of this run, even after pressing Play.
    void pause() {
        started = false;
    }

    boolean finished() {
        return section == sections.length;
    }

    boolean results() {
        return finished() && !reviewing;
    }

    boolean reviewing() {
        return reviewing;
    }

    boolean paused() {
        return paused;
    }

    int millis() {
        return (int) (Math.max(0, time) / 1_000_000);
    }

    static String clock(int seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    String timestamp() {
        int ms = millis();
        return clock(ms / 1000) + "." + Integer.toString(1000 + ms % 1000).substring(1);
    }

    void seek(long millis) {
        time = Math.clamp(millis, 0L, DURATION * 1000L) * 1_000_000;
        section = 0;
        while (section < sections.length && time >= sections[section].end * SECOND) section++;
        started = false;
        reviewing = paused = seekPending = true;
    }

    void step(int deltaMillis) {
        seek((long) millis() + deltaMillis);
    }

    void togglePlayback() {
        if (finished()) seek(0);
        else if (time < 0) {
            seek(0);
            return;
        }
        reviewing = true;
        paused = !paused;
        started = false;
    }

    // Coalesce pointer drag events into a single history reset at frame start.
    boolean consumeSeek() {
        boolean pending = seekPending;
        seekPending = false;
        return pending;
    }

    int second() {
        return (int) Math.floor(time / 1e9);
    }

    String label() {
        if (time < 0) return "Warm-up";
        if (results()) return "Complete";
        return sections[Math.min(section, sections.length - 1)].name;
    }

    // All time-dependent shaders, including cloud drift and the surf, use
    // this clock. The first measured pose always begins at the same phase.
    double sceneTime() {
        return WARMUP + time / 1e9;
    }

    // Integration must stop with the wave clock, even on a repeated frame
    // or a clipped interval at the end of warm-up. Keep timing statistics
    // on the original wall-clock interval above.
    float sceneStep() {
        return started ? (float) (frameStep / 1e9) : 0;
    }

    void position(Camera camera) {
        sample(camera, Math.max(0, time) / 1e9);
    }

    ShoreMammals herd(Canoe boat, LakeTerrain lake) {
        if (animals == null) animals = new BenchmarkHerd();
        return animals.at(Math.max(0, time) * BenchmarkHerd.RATE / (double) SECOND, boat, lake);
    }

    boolean seekingHerd() {
        return animals != null && animals.seeking();
    }

    static void sample(Camera camera, double time) {
        int i = 0;
        while (i + 2 < PATH.length && time > PATH[i + 1][0]) i++;
        double dt = PATH[i + 1][0] - PATH[i][0];
        double u = Math.clamp((time - PATH[i][0]) / dt, 0., 1.);
        double yaw = Math.toRadians(value(i, 4, u, dt)), pitch = Math.toRadians(value(i, 5, u, dt));
        double c = Math.cos(pitch);
        camera.up(0, 1, 0).position((float) value(i, 1, u, dt), (float) value(i, 2, u, dt), (float) value(i, 3, u, dt))
                .direction((float) (c * Math.sin(yaw)), (float) Math.sin(pitch), (float) (c * Math.cos(yaw))).update();
    }

    // Monotone Hermite interpolation. Shared tangents avoid corner snaps, and a
    // reversal comes to rest instead of overshooting a wall or diving below the bed.
    private static double tangent(int i, int axis) {
        if (i == 0 || i == PATH.length - 1) return 0;
        double[] a = PATH[i - 1], b = PATH[i], c = PATH[i + 1];
        double in = (b[axis] - a[axis]) / (b[0] - a[0]);
        double out = (c[axis] - b[axis]) / (c[0] - b[0]);
        return in * out <= 0 ? 0 : 2 * in * out / (in + out);
    }

    private static double value(int i, int axis, double u, double dt) {
        double a = PATH[i][axis], b = PATH[i + 1][axis];
        return a + (b - a) * u * u * (3 - 2 * u)
                + dt * u * (1 - u) * ((1 - u) * tangent(i, axis) - u * tangent(i + 1, axis));
    }

}
