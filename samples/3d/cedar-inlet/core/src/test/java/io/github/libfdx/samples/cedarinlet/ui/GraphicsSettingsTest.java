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
