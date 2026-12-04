package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GroundBlockIndexTest {
    @Test
    void everyVisibleChildSurvivesAcrossSectorBoundariesAndLatePlanting() {
        var index = new GroundBlockIndex(16);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE).viewport(960, 540)
                .fieldOfView(62).nearFar(.1f, 5000);
        var frustum = new FrustumCuller3D();
        var boxes = new BoundingBox[1024];
        for (int i = 0; i < boxes.length; i++) {
            // Revisit sectors in catalogue order, including after the first view.
            int site = (i * 291) % boxes.length;
            int col = site % 32 - 16, row = site / 32 - 16;
            float x = 24 * col, z = 24 * row, y = (col * col + row * row) * .16f;
            boxes[i] = BoundingBox.of(Vector3.of(x - 6, y - 3, z - 6), Vector3.of(x + 30, y + 18, z + 30));
            index.add(col, row, boxes[i], 1 + i % 3, i % 5);
            if (i == 423 || i == boxes.length - 1) {
                for (float eyeY : new float[]{18, -18, 110}) {
                    camera.position(13, eyeY, 21).direction(-.81f, .16f, -.61f).update();
                    frustum.update(camera);
                    int ends = index.select(frustum, 13, eyeY, 21, 115);
                    int span = 0, accepted = 0;
                    for (int child = 0; child <= i; child++) {
                        while (span < ends && child >= index.ranges[span + 1]) span += 2;
                        boolean selected = span < ends && index.ranges[span] <= child;
                        var lo = boxes[child].min();
                        var hi = boxes[child].max();
                        double dx = Math.max(0, Math.max(lo.x() - 13, 13 - hi.x()));
                        double dy = Math.max(0, Math.max(lo.y() - eyeY, eyeY - hi.y()));
                        double dz = Math.max(0, Math.max(lo.z() - 21, 21 - hi.z()));
                        double reach = 115 * (1 + child % 3) + child % 5;
                        if (dx*dx + dy*dy + dz*dz <= reach*reach && frustum.isVisible(boxes[child], null)) {
                            assertTrue(selected, "Visible block " + child + " was excluded");
                            accepted++;
                        }
                    }
                    assertTrue(accepted > 0 && ends > 0);
                    for (int j = 0; j < ends; j += 2) {
                        assertTrue(index.ranges[j] < index.ranges[j + 1]);
                        assertTrue(j == 0 || index.ranges[j] > index.ranges[j - 1]);
                    }
                }
            }
        }
    }

}
