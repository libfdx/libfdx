package io.github.libfdx.graphics.g2d;

import io.github.libfdx.core.FdxException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class ImageTransformTest {
    @Test
    void transformsMatchAllEightIndependentCornerPermutations() {
        int[][] expected = {{0,1,2,3}, {3,2,1,0}, {1,0,3,2}, {2,3,0,1},
                {2,1,0,3}, {1,2,3,0}, {3,0,1,2}, {0,3,2,1}};
        for (int flags = 0; flags < 8; flags++) {
            for (int corner = 0; corner < 4; corner++) {
                assertEquals(expected[flags][corner], ImageTransform.corner(corner, flags));
            }
        }
        assertThrows(FdxException.class, () -> ImageTransform.check(8));
    }

}
