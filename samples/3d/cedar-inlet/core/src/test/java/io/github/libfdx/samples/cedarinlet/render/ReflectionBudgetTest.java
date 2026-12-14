package io.github.libfdx.samples.cedarinlet.render;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class ReflectionBudgetTest {
    @Test
    void bringsTheLakeForwardOnlyBeforeAnImminentRefresh() {
        assertEquals(.066, ReflectionBudget.lakeLifetime(.025f, 0));
        assertEquals(.066, ReflectionBudget.lakeLifetime(.025f, .05));
        assertEquals(.066, ReflectionBudget.lakeLifetime(0, .01));
        assertEquals(.066, ReflectionBudget.lakeLifetime(.025f, Double.NEGATIVE_INFINITY));
        assertEquals(.03675, ReflectionBudget.lakeLifetime(.025f, .024), .00001);
        assertEquals(.033, ReflectionBudget.lakeLifetime(.15f, .025));
    }

    @Test
    void onlyTheHighDownwardViewReleasesTheLakeCapture() {
        assertEquals(1, ReflectionBudget.lakeWeight(1.65f, -1));
        assertEquals(1, ReflectionBudget.lakeWeight(500, -.1f));
        assertEquals(0, ReflectionBudget.lakeWeight(45, -.85f));
        float previous = 1;
        for (int i = 0; i <= 1000; i++) {
            float weight = ReflectionBudget.lakeWeight(i * .05f, -i * .001f);
            assertTrue(weight >= 0 && weight <= previous && previous - weight < .01f);
            previous = weight;
        }
        assertEquals(0, previous);
    }

    @Test
    void sustainedPressureLowersTheReflectionGraduallyAndHeadroomRestoresIt() {
        var budget = new ReflectionBudget();
        var browser = new SceneBudget(true);
        for (int i = 0; i < 120; i++) assertEquals(1f, budget.update(1f / 60, browser));
        float prev = 1;
        for (int i = 0; i < 260; i++) {
            float next = budget.update(.022f, browser);
            assertTrue(next <= prev && prev - next < .011f);
            prev = next;
        }
        assertEquals(.55f, prev, 1e-5f);
        assertEquals(prev, budget.update(0, browser));
        assertEquals(prev, budget.update(2, browser));
        for (int i = 0; i < 1200; i++) prev = budget.update(1f / 60, browser);
        assertEquals(1f, prev, 1e-5f);
    }

    @Test
    void desktopProtectsTheMainViewWhenRunningBelowHighRefresh() {
        var desktop = new SceneBudget(false);
        var reflections = new ReflectionBudget();
        for (int i = 0; i < 90; i++) reflections.update(1f / 120, desktop);
        assertEquals(1f, reflections.update(0, desktop));
        // Each 30-frame window moves the target. The viewport follows it gradually.
        for (int i = 0; i < 150; i++) reflections.update(1f / 85, desktop);
        assertEquals(.55f, reflections.update(0, desktop), 1e-5f);
        for (int i = 0; i < 1200; i++) reflections.update(1f / 160, desktop);
        assertEquals(1f, reflections.update(0, desktop));
    }

}
