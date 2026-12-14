package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class FirCrownTest {
    @Test
    void sunlitNeedlesFitThePackedColorChannels() {
        for (FirCrown form : FirCrown.values()) {
            var mesh = new SceneryMesh();
            MODELS.append(mesh, form.model);
            float[] data = mesh.copyVertices();
            for (int i = 0; i < data.length; i += SceneryMesh.FLOATS) {
                for (int c = 9; c <= 11; c++)
                    assertTrue(data[i + c] >= 0 && data[i + c] <= 1, form::name);
            }
        }
    }

    @Test
    void billboardEnclosesEveryCrownProfileEvenWhenSeenFromAboveOrBelow() throws IOException {
        var chart = ImageIO.read(getClass().getResource("/forest/fir-crowns.png"));
        var normals = ImageIO.read(getClass().getResource("/forest/fir-crown-normals.png"));
        int columns = FirCrown.ATLAS_COLUMNS * FirCrown.AZIMUTHS;
        int rows = FirCrown.ELEVATIONS * ((FirCrown.FORMS.length + FirCrown.ATLAS_COLUMNS - 1) / FirCrown.ATLAS_COLUMNS);
        int width = chart.getWidth() / columns, height = chart.getHeight() / rows;
        assertEquals(chart.getWidth(), normals.getWidth());
        assertEquals(chart.getHeight(), normals.getHeight());
        assertEquals(2 * height, 3 * width);
        Area[] outlines = new Area[FirCrown.FORMS.length];
        for (var form : FirCrown.FORMS) outlines[form.ordinal()] = outline(form, width, height);
        long[] levelCoverage = new long[outlines.length];
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int form = row / FirCrown.ELEVATIONS * FirCrown.ATLAS_COLUMNS + column / FirCrown.AZIMUTHS;
                long coverage = 0;
                for (int y = 0; y < height; y++) {
                    int left = width, right = -1;
                    for (int x = 0; x < width; x++) {
                        int opacity = chart.getRGB(column * width + x, row * height + y) >>> 24;
                        if (opacity == 0) continue;
                        assertTrue(x > 0 && y > 0 && x < width - 1 && y < height - 1,
                                "Capture touches its neighbour at tile " + column + ", " + row);
                        coverage += opacity;
                        left = Math.min(left, x);
                        right = x;
                    }
                    if (right >= left) {
                        assertTrue(outlines[form].contains(left - 1., y - 1., right - left + 3., 3.),
                                "Clipped crown in capture " + column + ", " + row + " at scanline " + y);
                    }
                }
                assertTrue(coverage > 0);
                if (row % FirCrown.ELEVATIONS == FirCrown.ELEVATIONS / 2) levelCoverage[form] += coverage;
            }
        }
        assertTrue(levelCoverage[FirCrown.BROAD.ordinal()] > 1.3 * levelCoverage[FirCrown.SLENDER.ordinal()]);
    }

    private static Area outline(FirCrown form, int width, int height) {
        var mesh = new SceneryMesh();
        form.billboard(mesh);
        assertEquals(9, mesh.count());
        var vertices = mesh.copyVertices();
        var outline = new Area();
        for (int i = 0; i < vertices.length; i += 36) {
            var face = new Path2D.Double();
            face.moveTo(vertices[i + 6] * width, (1 - vertices[i + 7]) * height);
            face.lineTo(vertices[i + 18] * width, (1 - vertices[i + 19]) * height);
            face.lineTo(vertices[i + 30] * width, (1 - vertices[i + 31]) * height);
            face.closePath();
            outline.add(new Area(face));
        }
        return outline;
    }

    @Test
    void oneSidedBarkFacesOutwardAndNeverIncludesNeedleFans() {
        int stride = SceneryMesh.FLOATS;
        for (var form : FirCrown.FORMS) {
            var mesh = new SceneryMesh();
            MODELS.append(mesh, form.model);
            int firstNeedle = mesh.partitionNeedles(0);
            assertTrue(firstNeedle > 0 && firstNeedle < mesh.count());
            var vertices = mesh.copyVertices();
            for (int i = 0; i < mesh.count(); i++) {
                int material = i < firstNeedle ? SceneryMesh.BARK : SceneryMesh.PINE;
                assertEquals((float) material, vertices[i * stride + 8], form.model);
            }
            for (int i = 0; i < firstNeedle * stride; i += 3 * stride) {
                var a = point(vertices, i);
                var b = point(vertices, i + stride);
                var c = point(vertices, i + 2 * stride);
                var face = b.minus(a).cross(c.minus(a));
                var normal = point(vertices, i + 3).add(point(vertices, i + stride + 3))
                        .add(point(vertices, i + 2 * stride + 3));
                assertTrue(face.x() * normal.x() + face.y() * normal.y() + face.z() * normal.z() > 0, form.model);
            }
        }
    }

    private static SceneryMesh.Point point(float[] vertices, int offset) {
        return SceneryMesh.p(vertices[offset], vertices[offset + 1], vertices[offset + 2]);
    }

    @Test
    void rigPreservesEveryFormsBarkAndNeedleCoordinatesAndPinsItsRoot() {
        var root = SceneryMesh.p(0, 0, 0);
        var geometries = new java.util.HashSet<Long>();
        for (var form : FirCrown.FORMS) {
            var mesh = new SceneryMesh();
            MODELS.append(mesh, form.model);
            var rest = mesh.copyVertices();
            mesh.rigTree(0, root, 16);
            var rig = mesh.copyVertices();
            boolean rootFound = false, leaderFound = false;
            long geometry = 1;
            for (int i = 0; i < rig.length; i += SceneryMesh.FLOATS) {
                for (int j = 0; j < 3; j++) geometry = 31 * geometry + Float.floatToIntBits(rest[i + j]);
                int band = (int) Math.floor((rig[i + 6] + 2.) / 16.);
                double bend = (band - 1) / 128.;
                assertEquals(rest[i + 6], rig[i + 6] - band * 16, .00013);
                assertEquals(VegetationWind.bend(16, rest[i + 1], Math.hypot(rest[i], rest[i + 2])), bend);
                if (rest[i + 1] == 0) {
                    assertEquals(0., bend);
                    rootFound = true;
                }
                if (rest[i + 1] >= 16 && bend >= .69) leaderFound = true;
            }
            assertTrue(rootFound && leaderFound);
            geometries.add(geometry);
        }
        assertEquals(FirCrown.FORMS.length, geometries.size());
    }

}
