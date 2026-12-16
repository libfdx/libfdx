package io.github.libfdx.samples.cedarinlet.wildlife;

import static org.junit.jupiter.api.Assertions.*;

import io.github.libfdx.graphics.g3d.GlbGeometry;
import io.github.libfdx.samples.cedarinlet.boating.Canoe;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.ModelGeometry;
import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.BitSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class MammalGaitTest {
    @Test
    void wolfKeepsItsProportionsAndGroundContactInBothClips() throws IOException {
        try (var mesh = getClass().getResourceAsStream("/wildlife/shore-mammals.glb");
                var texture = getClass().getResourceAsStream("/wildlife/mammal-gaits.png")) {
            var model = new ModelGeometry(new GlbGeometry(mesh.readAllBytes()), "grey-wolf");
            var atlas = ImageIO.read(texture);
            var gait = model.triangles.attribute("_GAIT", 1);
            BitSet poseVertices = new BitSet();
            for (int i = 0; i < model.triangles.cornerCount(); i++)
                poseVertices.set((int) gait.get(model.triangles.index(i), 0));
            assertFalse(poseVertices.isEmpty());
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

    @Test
    void lowDryGroundDoesNotQuenchThirstOrRedirectADistantPack() {
        var lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++) lake.surveyPoint(i, .44f);
        var boat = new Canoe();
        boat.x = boat.z = 300;
        var control = new ShoreMammals();
        var herd = new ShoreMammals();
        control.update(0, boat, lake);
        herd.update(0, boat, lake);
        var thirsty = herd.animals[0];
        var distant = herd.animals[5];
        assertTrue(thirsty.placed && distant.placed);
        thirsty.thirst = .97;
        thirsty.activity = ShoreMammals.Activity.WATER;
        for (int i = 0; i < 600; i++) {
            control.update(1. / 60, boat, lake);
            herd.update(1. / 60, boat, lake);
            assertTrue(thirsty.thirst >= .97);
            assertEquals(control.animals[5].x, distant.x);
            assertEquals(control.animals[5].z, distant.z);
        }
    }

    @Test
    void aBriefHaltWhileTurningDoesNotTriggerTheWolfsLyingDownClip() {
        var wolf = new ShoreMammals().animals[4];
        wolf.activity = ShoreMammals.Activity.FLEE;
        wolf.speed = 0;
        wolf.gait = 1;
        double before = wolf.phase;
        for (int i = 0; i < 36; i++) ShoreMammals.advanceGait(wolf, -2.6 / 60, 1. / 60);
        assertNotEquals(before, wolf.phase);
        assertTrue(wolf.pivot < -.75);
        assertEquals(0, MammalFooting.idle(wolf, 41));
        wolf.activity = ShoreMammals.Activity.REST;
        for (int i = 0; i < 120; i++) ShoreMammals.advanceGait(wolf, 0, 1. / 60);
        assertEquals(0, wolf.pivot, .001);
        assertTrue(MammalFooting.idle(wolf, 43) > .12);
        wolf.activity = ShoreMammals.Activity.TRAVEL;
        wolf.speed = 1.16;
        for (int i = 0; i < 60; i++) ShoreMammals.advanceGait(wolf, 0, 1. / 60);
        assertEquals(0, wolf.rest);
        assertTrue(wolf.gait > .99);
    }

    @Test
    void stridesScaleWithBodySizeAndStayIndependentOfUpdateRate() {
        var animals = new ShoreMammals().animals;
        for (int first : new int[] {0, 2}) {
            var small = animals[first];
            var large = animals[first + 1];
            small.size = .90;
            large.size = 1.08;
            small.speed = .90;
            large.speed = 1.08;
            small.phase = large.phase = .04;
            for (int i = 0; i < 30; i++) ShoreMammals.advanceGait(small, 0, 1. / 60);
            for (int i = 0; i < 60; i++) ShoreMammals.advanceGait(large, 0, 1. / 120);
            assertEquals(small.phase, large.phase, 1e-6);
            assertTrue(small.phase > .2);
        }
    }

    @Test
    void correctVisiblePawsBeforeFadingSupportAtLongRange() {
        assertEquals(1f, MammalFooting.supportWeight(28));
        float weight = MammalFooting.supportWeight(0);
        for (int i = 1; i <= 240; i++) {
            float next = MammalFooting.supportWeight(i * .25);
            assertTrue(next >= 0 && next <= weight && weight - next < .03f);
            weight = next;
        }
        assertEquals(0f, weight);
    }

    @Test
    void loadedPadsKeepTheirVertexIdentifierAndRollThroughAPlantedStep() throws IOException {
        try (var mesh = getClass().getResourceAsStream("/wildlife/shore-mammals.glb");
                var image = getClass().getResourceAsStream("/wildlife/mammal-gaits.png")) {
            var scene = new GlbGeometry(mesh.readAllBytes());
            var atlas = ImageIO.read(image);
            var rgba = ByteBuffer.allocate(atlas.getWidth() * atlas.getHeight() * 4);
            for (int y = 0; y < atlas.getHeight(); y++) {
                for (int x = 0; x < atlas.getWidth(); x++) {
                    rgba.putInt(Integer.rotateLeft(atlas.getRGB(x, y), 8));
                }
            }
            rgba.flip();
            var contacts = new MammalFooting();
            for (int species = 0; species < 2; species++) {
                var model = new ModelGeometry(scene, species == 0 ? "brown-bear" : "grey-wolf");
                var weights = contacts.prepare(species, model, rgba);
                var animal = new ShoreMammals().animals[species * 2];
                animal.phase = 0;
                animal.speed = 1;
                ShoreMammals.advanceGait(animal, 0, 1. / 60);
                double travel = animal.speed / (60 * animal.phase * animal.size * 24);
                for (int foot = 0; foot < 4; foot++) {
                    checkPad(atlas, weights, foot, travel);
                }
            }
        }
    }

    private static void checkPad(BufferedImage atlas, int[] weights, int foot, double travel) {
        int contacts = 0;
        double slip = 0;
        for (int id = 0; id < weights.length; id++) {
            int bits = weights[id];
            if ((bits >>> 16) != (foot << 6 | 63)) continue;
            assertEquals(id, bits & 65535);
            for (int i = 0; i < 24; i++) {
                int next = (i + 1) % 24;
                if (coordinate(atlas, id, i, 8) > .012 || coordinate(atlas, id, next, 8) > .012) continue;
                double forward = coordinate(atlas, id, next, 0) - coordinate(atlas, id, i, 0);
                slip += Math.abs(forward + travel);
                contacts++;
            }
        }
        assertTrue(contacts > 50);
        assertTrue(slip / contacts < .01, "Mean forward drift per planted keyframe " + slip / contacts);
    }

    private static double coordinate(BufferedImage atlas, int id, int frame, int shift) {
        int x = 2 * id % atlas.getWidth(), y = frame * 6 + 2 * id / atlas.getWidth();
        int high = atlas.getRGB(x, y) >>> shift & 255;
        int low = atlas.getRGB(x + 1, y) >>> shift & 255;
        return ((high << 8) | low) / 16384. - 2;
    }

}
