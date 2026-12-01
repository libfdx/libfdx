package io.github.libfdx.samples.cedarinlet.render;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class ReflectionBudgetTest {
    @Test
    void sustainedPressureLowersTheReflectionGraduallyAndHeadroomRestoresIt() {
        var budget = new ReflectionBudget();
        for (int i = 0; i < 120; i++) assertEquals(1f, budget.update(1f / 60));
        float prev = 1;
        for (int i = 0; i < 260; i++) {
            float next = budget.update(.022f);
            assertTrue(next <= prev && prev - next < .011f);
            prev = next;
        }
        assertEquals(.55f, prev, 1e-5f);
        assertEquals(prev, budget.update(0));
        assertEquals(prev, budget.update(2));
        for (int i = 0; i < 1200; i++) prev = budget.update(1f / 60);
        assertEquals(1f, prev, 1e-5f);
    }

}
