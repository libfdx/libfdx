package io.github.libfdx.samples.cedarinlet.render;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WebSceneBudgetTest {
    @Test
    void sustainedPressureLowersResolutionAndIsolatedFastFramesDoNotRaiseIt() {
        var budget = new WebSceneBudget();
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
