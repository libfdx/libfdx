package io.github.libfdx.samples.cedarinlet.wildlife;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.BitSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class MammalGaitTest {
    @Test
    void wolfKeepsItsProportionsAndGroundContactInBothClips() throws IOException {
        try (var mesh = getClass().getResourceAsStream("/wildlife/shore-mammals.bin");
                var texture = getClass().getResourceAsStream("/wildlife/mammal-gaits.png")) {
            var data = ByteBuffer.wrap(mesh.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            var atlas = ImageIO.read(texture);
            int bearVertices = data.getInt();
            data.position(4 + bearVertices * 18);
            int wolfVertices = data.getInt();
            BitSet poseVertices = new BitSet();
            for (int i = 0; i < wolfVertices; i++) {
                data.position(data.position() + 16);
                poseVertices.set(Short.toUnsignedInt(data.getShort()));
            }
            assertFalse(data.hasRemaining());
            assertEquals(1024, atlas.getWidth());
            assertEquals(288, atlas.getHeight());
            int rows = atlas.getHeight() / 48;
            assertTrue(poseVertices.length() * 2 <= rows * atlas.getWidth());
            for (int frame = 0; frame < 48; frame++) {
                double floor = 2, top = -2, nose = -2, tail = 2;
                for (int id = poseVertices.nextSetBit(0); id >= 0; id = poseVertices.nextSetBit(id + 1)) {
                    int x = id * 2 % atlas.getWidth();
                    int y = frame * rows + id * 2 / atlas.getWidth();
                    int high = atlas.getRGB(x, y), low = atlas.getRGB(x + 1, y);
                    double height = (((high & 0xff00) | ((low >> 8) & 255)) / 16384.) - 2;
                    double along = (((high & 255) * 256 + (low & 255)) / 16384.) - 2;
                    floor = Math.min(floor, height);
                    top = Math.max(top, height);
                    nose = Math.max(nose, along);
                    tail = Math.min(tail, along);
                }
                assertTrue(Math.abs(floor) < .05, "Paw height at frame " + frame);
                assertTrue(top > .4 && top < 1., "Ear height at frame " + frame);
                assertTrue(nose - tail > 1.25 && nose - tail < 1.55, "Body length at frame " + frame);
            }
        }
    }

}
