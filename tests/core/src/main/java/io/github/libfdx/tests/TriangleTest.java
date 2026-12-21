package io.github.libfdx.tests;

import io.github.libfdx.graphics.drawing.ShapeRenderer;
import io.github.libfdx.tests.utils.shared.ShapeRenderTest;

/**
 * Runs the triangle test scenario.
 *
 * @author xpenatan
 */
public final class TriangleTest extends ShapeRenderTest {
    /**
     * Creates a triangle test.
     */
    public TriangleTest() {
        this(0L);
    }

    /**
     * Creates a triangle test.
     *
     * @param exitAfterFrames the exit after frames
     */
    public TriangleTest(long exitAfterFrames) {
        super("triangle", exitAfterFrames);
    }

    @Override
    protected void renderShape(ShapeRenderer shapes) {
        shapes.filledTriangle(0.0f, 0.65f, -0.65f, -0.55f, 0.65f, -0.55f,
                0.95f, 0.76f, 0.28f, 1.0f);
    }
}
