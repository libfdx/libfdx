package io.github.libfdx.samples.cedarinlet;

import io.github.libfdx.ui.*;

/** Compact HUD during playback and a scrollable per-location report when the route ends. */
final class BenchmarkOverlay {
    private static final String LENGTH = " / " + BenchmarkTour.clock(BenchmarkTour.DURATION);
    private final UiFloatState playhead = Ui.state(0f);
    private final UiState<String> copyLabel = Ui.state("Copy all");
    private int published;
    private boolean paused, seeking;

    void reset() {
        published = 0;
        playhead.set(0);
        copyLabel.set("Copy all");
        paused = seeking = false;
    }

    void readSlider(BenchmarkTour tour) {
        int requested = Math.round(playhead.get());
        if (requested != published) tour.seek(requested);
    }

    // Limit HUD rebuilds during playback. A paused view always displays its
    // exact millisecond, including single steps inside the same tenth.
    boolean refresh(BenchmarkTour tour) {
        int ms = tour.millis();
        if (paused == tour.paused() && seeking == tour.seekingHerd()
                && (paused ? ms == published : ms / 100 == published / 100)) return false;
        seeking = tour.seekingHerd();
        paused = tour.paused();
        published = ms;
        playhead.set(ms);
        return true;
    }

    void compose(UiScope ui, BenchmarkTour tour, float width, float height, String fps,
                 String device, Runnable stop, Runnable restart, Runnable copy) {
        if (!tour.results()) {
            float w = Math.min(558, width - 18);
            boolean narrow = w < 490;
            float h = narrow ? 158 : 86;
            ui.stack(Ui.modifier().offset(9, 9).size(w, h), panel -> {
                panel.panel(Ui.modifier().size(w, h).style("canoeHint"), null);
                text(panel, tour.seekingHerd() ? "Seeking" : tour.reviewing() ? "Review" : "Timing", 12, 10, 62);
                text(panel, tour.label(), 77, 10, narrow ? w - 156 : w - 420);
                text(panel, tour.timestamp() + LENGTH, narrow ? 12 : w - 339, narrow ? 44 : 10, 124);
                text(panel, fps, narrow ? w - 73 : w - 214, 10, 76);
                float y = narrow ? 38 : 5;
                panel.button(tour.paused() ? "Play" : "Pause",
                        Ui.modifier().offset(w - 142, y).size(70, 36).style("inletSettings"), tour::togglePlayback);
                panel.button("Stop", Ui.modifier().offset(w - 67, y).size(61, 36).style("inletSettings"), stop);
                panel.button("-0.1s", Ui.modifier().offset(6, h - 40).size(70, 34).style("inletSettings"), () -> tour.step(-100));
                panel.slider(Ui.modifier().offset(narrow ? 6 : 80, narrow ? h - 80 : h - 40)
                        .size(narrow ? w - 12 : w - 242, 34), playhead, 0, BenchmarkTour.DURATION * 1000);
                panel.button("+0.1s", Ui.modifier().offset(narrow ? 81 : w - 159, h - 40).size(70, 34).style("inletSettings"), () -> tour.step(100));
                panel.button("Restart", Ui.modifier().offset(w - 84, h - 40).size(78, 34).style("inletSettings"), restart);
            });
            return;
        }
        // The last shot places the moon on the right of the frame. Leave that
        // part of the lake visible while reading the results on a wide display.
        float w = Math.min(Math.clamp(width * .58f, 432f, 560f), width - 16);
        float inset = Math.max(8, (width - w) * .12f);
        float h = Math.min(526, height - 16);
        float inner = w - 32;
        ui.modal(Ui.modal("benchmark").dismissOnEscape(false).scrim(UiColor.rgba8888(0x0a171c26)), modal ->
                modal.stack(Ui.modifier().size(width - 2 * inset, h), card -> {
                    card.panel(Ui.modifier().size(w, h).style("settingsPanel"), null);
                    card.text(inner < 330 ? BenchmarkTour.VERSION : "Benchmark  /  " + BenchmarkTour.VERSION,
                            Ui.modifier().offset(16, 12).size(inner - 108, 31).style("loadingTitle"));
                    card.button(copyLabel.get(), Ui.modifier().offset(w - 116, 8).size(100, 36).style("inletSettings"), () -> {
                        copy.run();
                        copyLabel.set("Copied");
                    });
                    card.text(device, Ui.modifier().offset(16, 44).size(inner, 23).style("canoeText"));
                    row(card, 70, inner, null);
                    row(card, 99, inner, tour.overall);
                    card.panel(Ui.modifier().offset(16, 129).size(inner, 2).style("brass"), null);
                    card.scroll(Ui.modifier().offset(0, 135).size(w, Math.max(1, h - 201)), list ->
                            list.stack(Ui.modifier().size(w - 12, tour.sections.length * 27), body -> {
                                for (int i = 0; i < tour.sections.length; i++) row(body, 27 * i, inner, tour.sections[i]);
                            }));
                    float third = (inner - 12) / 3;
                    card.button("Menu", Ui.modifier().offset(16, h - 55).size(third, 40).style("inletSettings"), stop);
                    card.button("Review", Ui.modifier().offset(22 + third, h - 55).size(third, 40).style("inletSettings"),
                            () -> tour.seek(BenchmarkTour.DURATION * 1000L));
                    card.button("Run again", Ui.modifier().offset(28 + third * 2, h - 55).size(third, 40).style("launchButton"), restart);
                }));
    }

    private static void row(UiScope line, float y, float width, BenchmarkTour.Section section) {
        float name = Math.min(150, width * .32f);
        boolean compact = width < 397;
        float column = (width - name) / (compact ? 3 : 4);
        text(line, section == null ? "FPS" : section.name, 16, y, name);
        text(line, section == null ? "Min" : BenchmarkTour.tenth(section.minFps()), 16 + name, y, column);
        text(line, section == null ? "Avg" : BenchmarkTour.tenth(section.averageFps()), 16 + name + column, y, column);
        text(line, section == null ? "Max" : BenchmarkTour.tenth(section.maxFps()), 16 + name + column * 2, y, column);
        if (!compact) text(line, section == null ? "P99 ms" : BenchmarkTour.tenth(section.p99Millis()),
                16 + name + column * 3, y, column);
    }

    private static void text(UiScope line, String value, float x, float y, float width) {
        line.text(value, Ui.modifier().offset(x, y).size(width, 26).style("canoeText"));
    }

}
