package io.github.libfdx.validation.scenario.capture;

import io.github.libfdx.validation.scenario.Scenario;
import io.github.libfdx.validation.scenario.ScenarioCatalog;
import io.github.libfdx.validation.scenario.ScenarioHost;
import io.github.libfdx.validation.scenario.ScenarioValidationConfig;
import io.github.libfdx.validation.scenario.ScenarioValidationMode;
import io.github.libfdx.validation.scenario.ScenarioValidator;
import io.github.libfdx.validation.scenario.capture.VisualRegression.Image;
import io.github.libfdx.validation.scenario.capture.VisualRegression.Tolerance;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class VisualRegressionTest {
    @Test
    void lostTextureFailsEvenWithPermissiveColorBudgetButExpectedBlackStillPasses() {
        Image reference = new Image(4, 3, (x, y) -> x == 0 ? 0xff000000 : 0xff00ff00);
        Image actual = new Image(4, 3, (x, y) -> x == 0 || x >= 2 && y >= 1 ? 0xff000000 : 0xff00ff00);
        int[] diff = new int[12];
        var result = VisualRegression.compare(reference, actual, new Tolerance(255, 12, 3, true),
                (x, y, color) -> diff[y * 4 + x] = color);
        assertFalse(result.matched());
        assertEquals(4, result.unexpectedBlackPixels());
        assertEquals(0, result.differentPixels());
        assertEquals(255, result.maxChannelDelta());
        assertEquals(2, result.firstX());
        assertEquals(1, result.firstY());
        assertEquals(0xffff00ff, diff[6]);
        assertEquals(0xff000000, diff[0]);
        assertTrue(VisualRegression.compare(reference, actual, new Tolerance(0, 4, 4, true)).matched());
        assertTrue(VisualRegression.compare(reference, reference, Tolerance.EXACT).matched());

        ScenarioCapture capture = new ScenarioCapture("atlas", 2, 32, "actual.png").baseline("reference.png", result);
        assertTrue(capture.baselineRequired());
        assertFalse(capture.baselineMatched());
        assertTrue(capture.comparisonMessage().contains("unexpectedBlack=4"));
        assertThrows(IllegalArgumentException.class, () -> capture.baseline("  ", result));
        var scenario = Scenario.named("texture").capture("atlas").visualBaselineRequired();
        var host = ScenarioHost.create().captureDriver((name, context) -> capture);
        var report = ScenarioValidator.create(host, ScenarioCatalog.create().add(scenario))
                .config(ScenarioValidationConfig.defaults().mode(ScenarioValidationMode.VISUAL)).run();
        assertFalse(report.passed());
    }

    @Test
    void comparesEveryChannelWithInclusiveBudgetsAndOptionalAlpha() {
        Image reference = new Image(2, 1, (x, y) -> 0xff123456);
        Image actual = new Image(2, 1, (x, y) -> x == 0 ? 0x00143456 : 0xff123453);
        var result = VisualRegression.compare(reference, actual, new Tolerance(2, 1, 0, false));
        assertTrue(result.matched());
        assertEquals(1, result.differentPixels());
        assertEquals(3, result.maxChannelDelta());
        assertEquals(1, result.firstX());
        assertFalse(VisualRegression.compare(reference, actual, new Tolerance(2, 1, 0, true)).matched());
        assertFalse(VisualRegression.compare(reference, actual, new Tolerance(2, 0, 0, false)).matched());
        int[] diff = new int[2];
        assertEquals(2, VisualRegression.compare(reference, actual, Tolerance.EXACT,
                (x, y, argb) -> diff[x] = argb).differentPixels());
        assertEquals(0xffff0000, diff[0]);
    }

    @Test
    void readbackUsesOnlyRemainingBytesAndNormalizesRowsWithoutChangingBuffer() {
        ByteBuffer bytes = ByteBuffer.allocateDirect(16).order(ByteOrder.LITTLE_ENDIAN);
        bytes.putInt(4, 0xff0000ff).putInt(8, 0x80ffcc00).position(4).limit(12);
        Image reference = new Image(1, 2, (x, y) -> y == 0 ? 0x8000ccff : 0xffff0000);
        var result = VisualRegression.compare(reference, Image.rgba8(1, 2, bytes, true), Tolerance.EXACT);
        assertTrue(result.matched());
        assertEquals(-1, result.firstX());
        assertEquals(-1, result.firstY());
        assertEquals(2, VisualRegression.compare(reference, Image.rgba8(1, 2, bytes, false), Tolerance.EXACT).differentPixels());
        assertEquals(4, bytes.position());
        assertEquals(12, bytes.limit());
        assertEquals(ByteOrder.LITTLE_ENDIAN, bytes.order());
    }

    @Test
    void rejectsInvalidDimensionsBuffersAndBudgets() {
        Image frame = new Image(2, 2, (x, y) -> 0);
        assertThrows(IllegalArgumentException.class, () -> VisualRegression.compare(frame,
                new Image(4, 1, frame.pixels()), Tolerance.EXACT));
        assertThrows(IllegalArgumentException.class, () -> new Image(0, 0, frame.pixels()));
        assertThrows(IllegalArgumentException.class, () -> new Image(1 << 30, 4, frame.pixels()));
        assertThrows(IllegalArgumentException.class, () -> Image.rgba8(1, 1, ByteBuffer.allocate(3), true));
        assertThrows(IllegalArgumentException.class, () -> Image.rgba8(1, 1, ByteBuffer.allocate(5), false));
        assertThrows(IllegalArgumentException.class, () -> Image.rgba8(1 << 30, 1, ByteBuffer.allocate(0), true));
        assertThrows(IllegalArgumentException.class, () -> new Tolerance(256, 0, 0, true));
        assertThrows(IllegalArgumentException.class, () -> new Tolerance(0, -1, 0, true));
        assertThrows(IllegalArgumentException.class, () -> new Tolerance(0, 0, -1, true));
    }

}
