package io.github.libfdx.tests;

import io.github.libfdx.graphics.drawing.ShapeRenderer;
import io.github.libfdx.tests.utils.shared.ShapeRenderTest;

/**
 * Runs the circle test scenario.
 *
 * @author xpenatan
 */
public final class CircleTest extends ShapeRenderTest {
    /**
     * Creates a circle test.
     */
    public CircleTest() {
        this(0L);
    }

    /**
     * Creates a circle test.
     *
     * @param exitAfterFrames the exit after frames
     */
    public CircleTest(long exitAfterFrames) {
        super("circle", exitAfterFrames);
    }

    @Override
    protected void renderShape(ShapeRenderer shapes) {
        shapes.filledCircle(0.0f, 0.0f, 0.62f, 64, 0.32f, 0.60f, 0.95f, 1.0f);
    }
}
