package io.github.libfdx.samples.cedarinlet.ui;

import io.github.libfdx.Fdx;
import io.github.libfdx.samples.cedarinlet.sky.CloudSky;
import io.github.libfdx.storage.KeyValueStore;
import io.github.libfdx.ui.*;

/** Display pixels and scene detail are independent choices, shared by all three renderers. */
public final class GraphicsSettings {
    public enum Quality {
        FULL("Full"), BALANCED("Balanced"), PERFORMANCE("Performance");

        final String label;

        Quality(String label) {
            this.label = label;
        }

    }

    public enum Feature {
        SKY("Sky"), CLOUDS("Volumetric clouds"), SUN("Sun"), SHADOWS("Shadows"),
        SHAFTS("Light shafts"), BLOOM("Bloom"), LAND("Shoreline"), MOUNTAINS("Mountains"),
        TREES("Trees"), BUILDINGS("Buildings and dock"), LAKE("Lake surface"), MIRROR("Lake reflections"),
        WAKE("Wake and spray"), SMOKE("Chimney smoke"), ANIMALS("Land animals"), AIR("Birds and insects"),
        FISH("Fish"), BOAT("Canoe & paddler"), LIGHTNING("Lightning"), BED("Lakebed"),
        FOG("Lake mist"), BOUNCE("Indirect bounce light");

        final String label;
        final int bit = 1 << ordinal();

        Feature(String label) {
            this.label = label;
        }

    }

    public enum Relief {
        CURRENT("Current (original)"), SCREEN("Screen-space displacement"), PARALLAX("Material parallax"),
        SILHOUETTE("Silhouette POM (pebble bank)");

        public final String label;

        Relief(String label) {
            this.label = label;
        }

    }

    private static final Feature[] FEATURES = Feature.values();
    private final UiBooleanState[] switches = new UiBooleanState[FEATURES.length];
    private final UiBooleanState debugPage = Ui.state(false);
    private final UiBooleanState skyPage = Ui.state(false);
    private final UiFloatState bearing = Ui.state(CloudSky.azimuth(false));
    private final UiFloatState altitude = Ui.state(CloudSky.elevation(false));
    private final UiFloatState coverage = Ui.state(1f);
    private final UiFloatState clearing = Ui.state(0f);
    private boolean morning;
    private final UiBooleanState wireframe = Ui.state(false);
    private boolean wireframeUnavailable;
    private static final String DIRECT_ONCE = "directSceneryOnce";
    private final UiBooleanState directNextLaunch = Ui.state(false);
    private boolean savedDirectRequest;
    private boolean directThisLaunch;
    private final UiState<String> fpsText = Ui.state("… FPS");
    private final UiState<String> frameTiming = Ui.state("");
    private long timingStart;
    private int measuredFrames;
    private int disabled;
    private static final Quality[] QUALITIES = Quality.values();
    private static final Relief[] RELIEF_MODES = Relief.values();
    private final UiIntState relief = Ui.state(Relief.SCREEN.ordinal());
    private final boolean[] unavailableRelief = new boolean[RELIEF_MODES.length];
    private static final int[] SCALES = {100, 75, 50};
    private final UiIntState resolution = Ui.state(100);
    private final UiIntState detail = Ui.state(0);
    private final Fdx fdx;
    private KeyValueStore store;
    private int savedScale;
    private Quality savedQuality;
    private Relief savedRelief;

    public GraphicsSettings(Fdx fdx) {
        this(fdx, true);
    }

    /** A reference run uses factory defaults without reading or changing player preferences. */
    public GraphicsSettings(Fdx fdx, boolean usePreferences) {
        this(fdx, usePreferences, Quality.FULL);
    }

    /** A saved quality selection takes precedence over the device's starting profile. */
    public GraphicsSettings(Fdx fdx, boolean usePreferences, Quality initialQuality) {
        this.fdx = fdx;
        detail.set(initialQuality.ordinal());
        for (Feature feature : FEATURES) switches[feature.ordinal()] = Ui.state(true);
        if (usePreferences) loadPreferences();
        savedScale = resolution.get();
        savedQuality = quality();
        savedRelief = relief();
    }

    /** A one-use request from the previous launch. The switch in the panel controls the next launch. */
    public boolean forceDirectScenery() {
        return directThisLaunch;
    }

    private void loadPreferences() {
        try {
            store = fdx.storage().local("cedar-inlet-graphics").load();
            int scale = store.getInt("resolution", 100);
            for (int choice : SCALES) {
                if (choice == scale) resolution.set(scale);
            }
            String name = store.getString("quality", quality().name());
            String surface = store.getString("relief", Relief.SCREEN.name());
            for (Relief choice : RELIEF_MODES) {
                if (choice.name().equals(surface)) relief.set(choice.ordinal());
            }
            for (Quality choice : QUALITIES) {
                if (choice.name().equals(name)) detail.set(choice.ordinal());
            }
            // Older builds persisted hidden layers across restarts and web renderer changes.
            for (Feature feature : FEATURES) store.remove(feature.name());
            store.remove("directScenery");
            boolean requested = store.getBoolean(DIRECT_ONCE, false);
            store.remove(DIRECT_ONCE);
            if (store.dirty()) store.flush();
            directThisLaunch = requested;
        } catch (RuntimeException failure) {
            store = null;
            fdx.logger().warn("Could not read Cedar Inlet graphics settings: " + failure.getMessage());
        }
    }

    public Relief relief() {
        return RELIEF_MODES[relief.get()];
    }

    public void cycleRelief() {
        int next = relief.get();
        do {
            next = (next + 1) % RELIEF_MODES.length;
        } while (unavailableRelief[next]);
        relief.set(next);
    }

    /** Retire just the failed optional mode for this session, preserving a newer selection. */
    public void disableRelief(Relief mode) {
        if (mode != Relief.PARALLAX && mode != Relief.SILHOUETTE)
            throw new IllegalArgumentException("Only optional relief modes can be disabled");
        unavailableRelief[mode.ordinal()] = true;
        if (relief() == mode) relief.set(Relief.SCREEN.ordinal());
    }

    public Quality quality() {
        return QUALITIES[detail.get()];
    }

    public int scenePixels(int outputPixels) {
        return Math.max(1, Math.round(outputPixels * (resolution.get() / 100f)));
    }

    public void saveChanges() {
        int next = 0;
        for (Feature feature : FEATURES) {
            if (!switches[feature.ordinal()].get()) next |= feature.bit;
        }
        boolean displayChanged = savedScale != resolution.get() || savedQuality != quality() || savedRelief != relief();
        boolean requestChanged = savedDirectRequest != directNextLaunch.get();
        if (disabled == next && !displayChanged && !requestChanged) return;
        disabled = next;
        timingStart = 0;
        if (!displayChanged && !requestChanged) return;
        savedDirectRequest = directNextLaunch.get();
        savedScale = resolution.get();
        savedQuality = quality();
        savedRelief = relief();
        if (store != null) {
            try {
                if (displayChanged) {
                    store.putInt("resolution", savedScale).putString("quality", savedQuality.name())
                            .putString("relief", savedRelief.name());
                }
                if (requestChanged) {
                    if (savedDirectRequest) store.putBoolean(DIRECT_ONCE, true);
                    else store.remove(DIRECT_ONCE);
                }
                store.flush();
            } catch (RuntimeException failure) {
                fdx.logger().warn("Could not save Cedar Inlet graphics settings: " + failure.getMessage());
            }
        }
    }

    public boolean enabled(Feature feature) {
        return (disabled & feature.bit) == 0;
    }

    public int disabledFeatures() {
        return disabled;
    }

    public void showGraphics() {
        debugPage.set(false);
        skyPage.set(false);
    }

    /** Give the shoreline a break in the cloud layer only if the opening sky is still untouched. */
    public boolean tryClearMorning() {
        if (azimuth() != CloudSky.azimuth(false) || elevation() != CloudSky.elevation(false)
                || cloudCover() != 1 || sunClearing() != 0) return false;
        coverage.set(.35f);
        clearing.set(29);
        return true;
    }

    public void resetSun(boolean morning) {
        this.morning = morning;
        bearing.set(CloudSky.azimuth(morning));
        altitude.set(CloudSky.elevation(morning));
    }

    public float azimuth() {
        return bearing.get();
    }

    public float elevation() {
        return altitude.get();
    }

    public float cloudCover() {
        return coverage.get();
    }

    public float sunClearing() {
        return clearing.get();
    }

    public boolean wireframe() {
        return wireframe.get();
    }

    public void toggleWireframe() {
        if (!wireframeUnavailable) wireframe.set(!wireframe.get());
    }

    public void disableWireframe() {
        wireframeUnavailable = true;
        wireframe.set(false);
    }

    public String fpsText() {
        return fpsText.get();
    }

    public void measureFrame() {
        long now = System.nanoTime();
        if (timingStart == 0) {
            timingStart = now;
            measuredFrames = 0;
            frameTiming.set("");
            return;
        }
        measuredFrames++;
        long interval = now - timingStart;
        if (interval < 1_000_000_000L) return;
        int tenths = Math.round(interval / (100_000f * measuredFrames));
        int fps = Math.round(measuredFrames * 1_000_000_000f / interval);
        String label = fps + " FPS";
        fpsText.set(label);
        frameTiming.set(label + "  ·  " + tenths / 10 + "." + tenths % 10 + " ms");
        timingStart = now;
        measuredFrames = 0;
    }

    public void compose(UiScope ui, float availableWidth, float availableHeight, int outputWidth, int outputHeight,
                        Runnable inspectPebbles, Runnable inspectDock, Runnable close) {
        if (skyPage.get()) {
            composeSky(ui, availableWidth, availableHeight);
            return;
        }
        if (debugPage.get()) {
            composeDebug(ui, availableWidth, availableHeight);
            return;
        }
        float width = Math.min(420, availableWidth - 12);
        float margin = width < 340 ? 8 : 18;
        float inner = width - 2 * margin;
        boolean vertical = inner < 280;
        int qualityRows = vertical ? 3 : inner < 370 ? 2 : 1;
        float qualityY = vertical ? 134 : 70;
        float reliefY = qualityY + 33 + 32 * qualityRows;
        float inspectY = reliefY + 25 + 32 * RELIEF_MODES.length;
        boolean stackInspections = inner < 356;
        float inspectionWidth = stackInspections ? inner : (inner - 8) / 2;
        float dimensionsY = inspectY + (stackInspections ? 86 : 46);
        float contentHeight = dimensionsY + 54;
        float height = Math.min(availableHeight - 12, contentHeight + 99);
        ui.modal(Ui.modal("graphics").dismissOnEscape(false), modal ->
                modal.stack(Ui.modifier().size(width, height), panel -> {
                    panel.panel(Ui.modifier().size(width, height).style("settingsPanel"), null);
                    panel.text("Graphics", Ui.modifier().offset(margin, 10).size(inner, 32).style("settingsTitle"));
                    panel.scroll(Ui.modifier().offset(margin, 48).size(inner, Math.max(1, height - 99)), scroll ->
                            scroll.stack(Ui.modifier().size(inner, contentHeight), options -> {
                                options.text("Render resolution", Ui.modifier().size(inner, 22).style("canoeText"));
                                for (int i = 0; i < SCALES.length; i++) {
                                    int percent = SCALES[i];
                                    float cell = vertical ? inner : inner / 3;
                                    options.radioButton(percent == 100 ? "Native" : percent + "%",
                                            Ui.modifier().offset(vertical ? 0 : i * cell, 25 + (vertical ? i * 32 : 0))
                                                    .size(cell, 32), resolution, percent);
                                }
                                options.text("Scene quality", Ui.modifier().offset(0, qualityY).size(inner, 22).style("canoeText"));
                                for (Quality choice : QUALITIES) {
                                    int i = choice.ordinal();
                                    float x = 0, y = qualityY + 23, span = inner;
                                    if (qualityRows == 3) y += i * 32;
                                    else if (qualityRows == 2) {
                                        x = i % 2 * inner / 2;
                                        y += i / 2 * 32;
                                        if (i < 2) span = inner / 2;
                                    } else {
                                        x = inner * (i == 0 ? 0 : i == 1 ? .24f : .57f);
                                        span = inner * (i == 0 ? .24f : i == 1 ? .33f : .43f);
                                    }
                                    options.radioButton(choice.label, Ui.modifier().offset(x, y).size(span, 32), detail, i);
                                }
                                options.text("Surface relief (V)", Ui.modifier().offset(0, reliefY).size(inner, 22).style("canoeText"));
                                for (Relief choice : RELIEF_MODES) {
                                    int i = choice.ordinal();
                                    options.radioButton(choice.label, Ui.modifier().offset(0, reliefY + 23 + 32 * i)
                                            .size(inner, 32).enabled(!unavailableRelief[i]), relief, i);
                                }
                                options.button("Inspect pebble bank", Ui.modifier().offset(0, inspectY).size(inspectionWidth, 36)
                                        .style("inletSettings"), inspectPebbles);
                                options.button("Inspect dock wood", Ui.modifier()
                                        .offset(stackInspections ? 0 : inspectionWidth + 8, inspectY + (stackInspections ? 40 : 0))
                                        .size(inspectionWidth, 36).style("inletSettings"), inspectDock);
                                dimensions(options, 0, dimensionsY, "Output", outputWidth + " × " + outputHeight);
                                dimensions(options, 0, dimensionsY + 24, "3D scene",
                                        scenePixels(outputWidth) + " × " + scenePixels(outputHeight));
                            }));
                    float cell = Math.min(140, (inner - 78) * .5f);
                    panel.button(cell < 120 ? "Debug" : "Scene debug", Ui.modifier().offset(margin, height - 48).size(cell, 36)
                            .style("inletSettings"), () -> debugPage.set(true));
                    panel.button(cell < 120 ? "Sky" : "Sun & clouds", Ui.modifier().offset(margin + cell + 8, height - 48)
                            .size(cell, 36).style("inletSettings"), () -> skyPage.set(true));
                    panel.button("Done", Ui.modifier().offset(width - margin - 62, height - 48).size(62, 36), close);
                }));
    }

    private void composeSky(UiScope ui, float availableWidth, float availableHeight) {
        float width = Math.min(384, availableWidth - 12), height = Math.min(368, availableHeight - 12);
        float inner = width - 32;
        ui.modal(Ui.modal("weather").dismissOnEscape(false), modal ->
                modal.stack(Ui.modifier().size(width, height), panel -> {
                    panel.panel(Ui.modifier().size(width, height).style("settingsPanel"), null);
                    panel.text("Sun & clouds", Ui.modifier().offset(16, 10).size(inner, 32).style("settingsTitle"));
                    panel.scroll(Ui.modifier().offset(16, 48).size(inner, Math.max(1, height - 105)), scroll ->
                            scroll.stack(Ui.modifier().size(inner, 256), options -> {
                                skySlider(options, 0, inner, "Sun azimuth", bearing, 0, 360);
                                skySlider(options, 64, inner, "Elevation", altitude, 5, 86);
                                skySlider(options, 128, inner, "Cloud cover", coverage, 0, 1);
                                skySlider(options, 192, inner, "Clear around sun", clearing, 0, 45);
                            }));
                    panel.button("Reset", Ui.modifier().offset(16, height - 48).size(96, 36).style("inletSettings"), () -> {
                        resetSun(morning);
                        coverage.set(1);
                        clearing.set(0);
                    });
                    panel.button("Back", Ui.modifier().offset(width - 92, height - 48).size(76, 36), this::showGraphics);
                }));
    }

    private void skySlider(UiScope options, float y, float width, String name, UiFloatState value, float min, float max) {
        String label = max == 1 ? Math.round(100 * value.get()) + "%" : Math.round(value.get()) + "°";
        options.text(name + "   " + label, Ui.modifier().offset(0, y).size(width, 24).style("canoeText"));
        options.slider(Ui.modifier().offset(0, y + 25).size(width - 8, 30), value, min, max);
    }

    private void composeDebug(UiScope ui, float availableWidth, float availableHeight) {
        float width = Math.min(500, availableWidth - 12);
        float inset = width < 300 ? 8 : 16;
        float inner = width - 2 * inset;
        int columns = width >= 440 ? 2 : 1;
        int controls = store != null ? 2 : 1;
        int rows = (controls + FEATURES.length + columns - 1) / columns;
        float listHeight = rows * 34;
        boolean stackedHeader = inner < 290;
        float listTop = stackedHeader ? 70 : 46;
        float height = Math.min(listHeight + listTop + 58, availableHeight - 12);
        float listWidth = height < listHeight + listTop + 58 ? inner - 8 : inner;
        float cell = listWidth / columns;
        ui.modal(Ui.modal("scene-debug").dismissOnEscape(false), modal ->
                modal.stack(Ui.modifier().size(width, height), panel -> {
                    panel.panel(Ui.modifier().size(width, height).style("settingsPanel"), null);
                    panel.text("Scene debug", Ui.modifier().offset(inset, 8).size(stackedHeader ? inner : inner - 144, 32).style("settingsTitle"));
                    panel.text(frameTiming.get(), Ui.modifier().offset(stackedHeader ? inset : width - 152, stackedHeader ? 38 : 12).size(140, 24).style("canoeText"));
                    panel.scroll(Ui.modifier().offset(inset, listTop).size(inner, Math.max(1, height - listTop - 58)), scroll ->
                            scroll.stack(Ui.modifier().size(listWidth, listHeight), grid -> {
                                grid.toggleSwitch("Wireframe (I)", Ui.modifier().size(cell, 32).enabled(!wireframeUnavailable), wireframe);
                                if (store != null) grid.toggleSwitch("Direct next launch",
                                        Ui.modifier().offset(columns == 2 ? cell : 0, columns == 2 ? 0 : 34).size(cell, 32), directNextLaunch);
                                for (Feature feature : FEATURES) {
                                    int i = feature.ordinal() + controls;
                                    grid.toggleSwitch(feature.label, Ui.modifier()
                                            .offset(i % columns * cell, (i / columns) * 34).size(cell, 32), switches[feature.ordinal()]);
                                }
                            }));
                    panel.button("Enable all", Ui.modifier().offset(inset, height - 48).size(Math.min(112, inner - 78), 36)
                            .style("inletSettings"), () -> {
                                for (UiBooleanState state : switches) state.set(true);
                                wireframe.set(false);
                                directNextLaunch.set(false);
                            });
                    panel.button("Back", Ui.modifier().offset(width - inset - 72, height - 48).size(72, 36), this::showGraphics);
                }));
    }

    private static void dimensions(UiScope panel, float x, float y, String label, String pixels) {
        panel.text(label, Ui.modifier().offset(x, y).size(72, 22).style("canoeText"));
        panel.text(pixels, Ui.modifier().offset(x + 74, y).size(120, 22).style("canoeText"));
    }

}
