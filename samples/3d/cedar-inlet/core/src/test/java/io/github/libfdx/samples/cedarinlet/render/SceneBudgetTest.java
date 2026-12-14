package io.github.libfdx.samples.cedarinlet.render;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SceneBudgetTest {
    @Test
    void desktopUsesHeadroomWhileTheBrowserToleratesDisplayPacing() {
        var desktop = new SceneBudget(false);
        var browser = new SceneBudget(true);
        for (int i = 0; i < 60; i++) {
            desktop.scale(1280, 800, 1f / 90);
            browser.scale(1280, 800, 1f / 60);
        }
        assertEquals(11f / 12, desktop.scale(1280, 800, 0));
        assertEquals(1, browser.scale(1280, 800, 0));
    }

    @Test
    void sustainedPressureLowersResolutionAndIsolatedFastFramesDoNotRaiseIt() {
        var budget = new SceneBudget(true);
        float initial = budget.scale(1920, 1080, 0);
        float scale = initial;
        for (int i = 0; i < 60; i++) scale = budget.scale(1920, 1080, .024f);
        assertEquals(initial - 1f / 12, scale, 1e-6);
        for (int i = 0; i < 900; i++) scale = budget.scale(1920, 1080, .009f);
        assertEquals(initial - 1f / 12, scale, 1e-6);
        assertEquals(scale, budget.scale(1920, 1080, 0));
        for (int i = 0; i < 180; i++) scale = budget.scale(1920, 1080, .009f);
        assertEquals(initial, scale);
        assertEquals(1f, budget.scale(800, 600, 0));
    }

}
