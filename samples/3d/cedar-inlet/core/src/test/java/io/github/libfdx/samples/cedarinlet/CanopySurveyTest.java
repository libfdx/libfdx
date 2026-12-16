package io.github.libfdx.samples.cedarinlet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CanopySurveyTest {
    @Test
    void walkDownTheWinterPathKeepsThePreviousSurveyForOneTransition() {
        var survey = new CanopySurvey();
        survey.capture(-16, 1.825f, 24);
        assertTrue(survey.ready);
        assertEquals(0, survey.previousWeight);
        assertEquals(2, survey.y);
        assertFalse(survey.pending(-16, 24));
        assertTrue(survey.pending(-8, 8));
        survey.capture(-8, 1.169f, 8);
        assertEquals(1, survey.page);
        assertEquals(1, survey.previousWeight);
        assertEquals(-16, survey.previousX);
        assertEquals(24, survey.previousZ);
        assertEquals(survey.y, survey.previousY);
        assertEquals(-8, survey.x);
        assertEquals(8, survey.z);
        for (int i = 0; i < 6; i++) survey.advance(1f / 30);
        assertEquals(.5f, survey.previousWeight, .00001f);
        survey.dirty = true;
        assertTrue(survey.pending(-8, 8));
        survey.capture(-8, 1.169f, 8);
        assertEquals(1, survey.page);
        assertEquals(.5f, survey.previousWeight, .00001f);
        assertFalse(survey.pending(-8, 8));
        survey.advance(.2f);
        assertEquals(0, survey.previousWeight, .00001f);
        survey.capture(8, 3.45f, 0);
        assertEquals(0, survey.page);
        assertEquals(2, survey.previousY);
        assertEquals(4, survey.y);
    }

    @Test
    void jumpOrSkyChangeCannotReintroduceAStaleVolume() {
        var survey = new CanopySurvey();
        survey.capture(16, 1, 24);
        survey.capture(240, .4f, -248);
        assertEquals(0, survey.previousWeight);
        survey.capture(232, 0, -264);
        assertEquals(1, survey.previousWeight);
        survey.invalidate();
        assertFalse(survey.ready);
        survey.advance(.01f);
        assertEquals(0, survey.previousWeight);
        survey.capture(240, 0, -280);
        assertEquals(0, survey.previousWeight);
        survey.advance(.02f);
        assertEquals(0, survey.previousWeight);
    }

}
