package io.github.libfdx.samples.cedarinlet.ui;

import io.github.libfdx.Fdx;
import io.github.libfdx.files.DefaultFileSystem;
import io.github.libfdx.storage.DefaultStorage;
import io.github.libfdx.storage.KeyValueStore;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class GraphicsSettingsTest {
    private Fdx fdx;
    private KeyValueStore preferences;

    @BeforeEach
    void setUp(@TempDir Path root) {
        var storage = new DefaultStorage(new DefaultFileSystem(root.resolve("local").toFile(),
                root.resolve("external").toFile(), root.resolve("cache").toFile()));
        preferences = storage.local("cedar-inlet-graphics");
        fdx = (Fdx) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Fdx.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("storage")) return storage;
                    throw new AssertionError(method);
                });
    }

    @Test
    void mobileDefaultLeavesExistingQualityAndDesktopDefaultsAlone() {
        var mobile = new GraphicsSettings(fdx, true, GraphicsSettings.Quality.PERFORMANCE);
        assertEquals(GraphicsSettings.Quality.PERFORMANCE, mobile.quality());
        mobile.saveChanges();
        assertEquals(GraphicsSettings.Quality.FULL, new GraphicsSettings(fdx).quality());
        preferences.putString("quality", "BALANCED").flush();
        assertEquals(GraphicsSettings.Quality.BALANCED,
                new GraphicsSettings(fdx, true, GraphicsSettings.Quality.PERFORMANCE).quality());
    }

    @Test
    void olderProfilesRegainTheFullSceneWithoutLosingDisplaySettings() {
        for (var feature : GraphicsSettings.Feature.values()) preferences.putInt(feature.name(), 0);
        preferences.putInt("directScenery", 1).putInt("resolution", 75)
                .putString("quality", "BALANCED").putString("relief", "CURRENT").flush();

        var settings = new GraphicsSettings(fdx);
        assertEquals(0, settings.disabledFeatures());
        assertFalse(settings.forceDirectScenery());
        assertEquals(750, settings.scenePixels(1000));
        assertEquals(GraphicsSettings.Quality.BALANCED, settings.quality());
        assertEquals(GraphicsSettings.Relief.CURRENT, settings.relief());
        settings.toggleWireframe();
        settings.cycleRelief();
        settings.saveChanges();

        preferences.load();
        for (var feature : GraphicsSettings.Feature.values()) assertFalse(preferences.contains(feature.name()));
        assertFalse(preferences.contains("directScenery"));
        var reopened = new GraphicsSettings(fdx);
        assertEquals(0, reopened.disabledFeatures());
        assertFalse(reopened.wireframe());
        assertEquals(GraphicsSettings.Relief.SCREEN, reopened.relief());
        assertEquals(GraphicsSettings.Quality.BALANCED, reopened.quality());
        assertEquals(750, reopened.scenePixels(1000));
    }

    @Test
    void failedOptionalPipelinesAreSkippedUntilReloadAndPersistOnlyWorkingSettings() {
        preferences.putString("relief", "PARALLAX").putInt("resolution", 75).flush();
        var settings = new GraphicsSettings(fdx);
        settings.disableRelief(GraphicsSettings.Relief.PARALLAX);
        assertEquals(GraphicsSettings.Relief.SCREEN, settings.relief());
        settings.saveChanges();
        assertEquals("SCREEN", preferences.load().getString("relief", ""));
        settings.cycleRelief();
        assertEquals(GraphicsSettings.Relief.SILHOUETTE, settings.relief());
        settings.disableRelief(GraphicsSettings.Relief.SILHOUETTE);
        settings.cycleRelief();
        assertEquals(GraphicsSettings.Relief.CURRENT, settings.relief());
        settings.toggleWireframe();
        assertTrue(settings.wireframe());
        settings.disableWireframe();
        settings.toggleWireframe();
        assertFalse(settings.wireframe());
        var reopened = new GraphicsSettings(fdx);
        assertEquals(750, reopened.scenePixels(1000));
        reopened.cycleRelief();
        assertEquals(GraphicsSettings.Relief.PARALLAX, reopened.relief());
        reopened.toggleWireframe();
        assertTrue(reopened.wireframe());
    }

    @Test
    void lateFailureCannotUndoANewerReliefChoice() {
        var settings = new GraphicsSettings(fdx);
        settings.cycleRelief();
        settings.cycleRelief();
        settings.disableRelief(GraphicsSettings.Relief.PARALLAX);
        assertEquals(GraphicsSettings.Relief.SILHOUETTE, settings.relief());
        settings.saveChanges();
        assertEquals("SILHOUETTE", preferences.load().getString("relief", ""));
        assertThrows(IllegalArgumentException.class, () -> settings.disableRelief(GraphicsSettings.Relief.SCREEN));
    }

    @Test
    void onlyTheNextNormalLaunchUsesTheDirectRequest() {
        preferences.putBoolean("directSceneryOnce", true).flush();
        assertFalse(new GraphicsSettings(fdx, false).forceDirectScenery());
        var settings = new GraphicsSettings(fdx);
        assertTrue(settings.forceDirectScenery());
        assertFalse(preferences.load().contains("directSceneryOnce"));
        settings.cycleRelief();
        settings.saveChanges();
        assertFalse(new GraphicsSettings(fdx).forceDirectScenery());
    }

}
