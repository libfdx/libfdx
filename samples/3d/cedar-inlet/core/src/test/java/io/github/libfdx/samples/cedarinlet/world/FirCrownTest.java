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
    void onlyTheFullMainViewExtendsMeshReachAboveABough() {
        double gain = FirCrown.overheadGain(false, 1.4f);
        assertTrue(gain > 0);
        assertEquals(0., FirCrown.overheadGain(true, 1.4f));
        assertEquals(0., FirCrown.overheadGain(false, 1));
        assertEquals(0., FirCrown.overheadGain(false, .64f));
        double size = 16 * 840;
        assertFalse(FirCrown.needsMesh(size, 100, 0, gain));
        assertFalse(FirCrown.needsMesh(size, 100, -90, gain));
        assertFalse(FirCrown.needsMesh(size, 100, 90, 0));
        assertTrue(FirCrown.needsMesh(size, 100, 90, gain));
        assertTrue(FirCrown.needsCard(size, 100));
        assertFalse(FirCrown.needsCard(size, 32));
    }

    @Test
    void reusedStandCoversAChangeInPitchDistanceAndZoomTogether() {
        double gain = FirCrown.overheadGain(false, 1.4f);
        for (double h : new double[]{4, 12, 22, 30}) {
            double size = h * 840;
            double limit = FirCrown.meshRange(h, 840, gain);
            for (double distance = 1; distance <= 260; distance += .45) {
                boolean card = FirCrown.needsCard(size, distance);
                if (size * .988 / (distance + 2.5) < FirCrown.MESH_HEIGHT) assertTrue(card);
                for (double y = -.1; y < 1.; y += .037) {
                    double above = distance * y;
                    boolean mesh = FirCrown.needsMesh(size, distance, above, gain);
                    assertTrue(card || mesh);
                    // Bound the steepest and closest possible position independently.
                    double next = Math.max(1, distance - 2.5);
                    double t = Math.clamp(((above + 2.5) / next - .43) / (.83 - .43), 0., 1.);
                    double pixels = size * 1.012 / next * (1 + gain * t * t * (3 - 2 * t));
                    if (pixels > FirCrown.CARD_HEIGHT) {
                        assertTrue(distance <= limit);
                        assertTrue(mesh);
                    }
                }
            }
        }
    }

    @Test
    void modeledNeedlesKeepAnOpaqueSampleOutsideTheBough() throws IOException {
        var chart = ImageIO.read(getClass().getResource("/forest/fir-needles.png"));
        int x = (int) (FirCrown.NEEDLE_U * chart.getWidth());
        int y = (int) (FirCrown.NEEDLE_V * 768);
        assertTrue(.5f - FirCrown.NEEDLE_V > .5f * FirCrown.NEEDLE_U / .46f);
        for (int j = y - 1; j <= y; j++) {
            for (int i = x - 1; i <= x; i++) assertEquals(255, chart.getRGB(i, j) >>> 24);
        }
        for (FirCrown form : FirCrown.values()) {
            var mesh = new SceneryMesh();
            form.appendTo(mesh, MODELS);
            float[] data = mesh.copyVertices();
            int count = 0, stride = SceneryMesh.FLOATS;
            for (int i = 0; i < data.length; i += 3 * stride) {
                if (data[i + 8] != SceneryMesh.PINE || data[i + 6] != data[i + stride + 6]
                        || data[i + 6] != data[i + 2 * stride + 6]) continue;
                for (int v = i; v < i + 3 * stride; v += stride) {
                    assertEquals(FirCrown.NEEDLE_U, data[v + 6]);
                    assertEquals(FirCrown.NEEDLE_V, data[v + 7]);
                }
                count++;
            }
            assertTrue(count > 0, form::name);
        }
    }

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
        int columns = FirCrown.POLE_COLUMN + 1;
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
                boolean pole = column == FirCrown.POLE_COLUMN;
                if (pole && row >= 2 * FirCrown.FORMS.length) continue;
                int form = pole ? row / 2 : row / FirCrown.ELEVATIONS * FirCrown.ATLAS_COLUMNS + column / FirCrown.AZIMUTHS;
                long coverage = 0;
                for (int y = 0; y < height; y++) {
                    int left = width, right = -1;
                    for (int x = 0; x < width; x++) {
                        int pixel = chart.getRGB(column * width + x, row * height + y);
                        int opacity = pixel >>> 24;
                        assertTrue((pixel & 255) <= opacity && (pixel >> 8 & 255) <= opacity && (pixel >> 16 & 255) <= opacity);
                        if (opacity == 0) continue;
                        assertTrue(x > 0 && y > 0 && x < width - 1 && y < height - 1,
                                "Capture touches its neighbour at tile " + column + ", " + row);
                        coverage += opacity;
                        left = Math.min(left, x);
                        right = x;
                    }
                    if (right >= left && !pole) {
                        assertTrue(outlines[form].contains(left - 1., y - 1., right - left + 3., 3.),
                                "Clipped crown in capture " + column + ", " + row + " at scanline " + y);
                    }
                    int elevation = row % FirCrown.ELEVATIONS;
                    if (right >= left && (pole || elevation == 0 || elevation == FirCrown.ELEVATIONS - 1)) {
                        // All intermediate camera bearings fit if the entire scanline,
                        // including its filtering gutter, stays inside the polar circle.
                        double dx = Math.max(width * .5 - left, right + 1 - width * .5) + 1;
                        double dy = Math.abs(height * .5 - y - .5) + 1.5;
                        double radius = Math.hypot(dx * FirCrown.CAPTURE_WIDTH / width, dy * FirCrown.CAPTURE_HEIGHT / height);
                        assertTrue(radius < FirCrown.FORMS[form].polarRadius,
                                "Clipped rotated crown in capture " + column + ", " + row + " at scanline " + y);
                    }
                }
                assertTrue(coverage > 0);
                if (!pole && row % FirCrown.ELEVATIONS == FirCrown.ELEVATIONS / 2) levelCoverage[form] += coverage;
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
            form.appendTo(mesh, MODELS);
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
    void shootBasesMeetTimberOrAnotherSpraysSpine() {
        int stride = SceneryMesh.FLOATS;
        for (var form : FirCrown.FORMS) {
            var mesh = new SceneryMesh();
            form.appendTo(mesh, MODELS);
            var v = mesh.copyVertices();
            var roots = new java.util.HashSet<SceneryMesh.Point>();
            for (int i = 0; i < v.length; i += stride) {
                if (v[i + 8] == SceneryMesh.PINE && v[i + 6] == 0 && v[i + 7] == .5f)
                    roots.add(point(v, i));
            }
            assertFalse(roots.isEmpty());
            for (var root : roots) assertTrue(supported(root, v), () -> form + " loose shoot at " + root);
        }
    }

    // Measure to the edges of woody triangles, allowing for their girth. Only the
    // centreline of a textured fan carries the stem. Its sides are mostly transparent.
    private static boolean supported(SceneryMesh.Point p, float[] v) {
        int stride = SceneryMesh.FLOATS;
        for (int t = 0; t < v.length; t += 3 * stride) {
            for (int k = 0; k < 3; ++k) {
                int a = t + stride * k, b = t + stride * ((k + 1) % 3);
                if (v[t + 8] == SceneryMesh.PINE) {
                    if (v[a + 7] != .5f || v[b + 7] != .5f) continue;
                    int start = v[a + 6] < v[b + 6] ? a : b;
                    if (v[start + 6] == 0 && v[start] == p.x() && v[start + 1] == p.y() && v[start + 2] == p.z())
                        continue;
                }
                double x = p.x() - v[a], y = p.y() - v[a + 1], z = p.z() - v[a + 2];
                double dx = v[b] - v[a], dy = v[b + 1] - v[a + 1], dz = v[b + 2] - v[a + 2];
                double length2 = dx * dx + dy * dy + dz * dz;
                if (length2 == 0) continue;
                double u = Math.clamp((x * dx + y * dy + z * dz) / length2, 0., 1.);
                x -= u * dx;
                y -= u * dy;
                z -= u * dz;
                if (x * x + y * y + z * z < .04 * .04) return true;
            }
        }
        return false;
    }

    @Test
    void everyFormHasRootFlaresAndKeepsItsNeedlesOffFlatSoil() {
        for (var form : FirCrown.FORMS) {
            var mesh = new SceneryMesh();
            form.appendTo(mesh, MODELS);
            float[] v = mesh.copyVertices();
            double low = Double.MAX_VALUE, narrow = Double.MAX_VALUE, wide = 0;
            for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
                if (v[i + 8] == SceneryMesh.PINE) low = Math.min(low, v[i + 1]);
                if (v[i + 8] != SceneryMesh.BARK || v[i + 1] <= 0 || v[i + 1] > .055) continue;
                double radius = Math.hypot(v[i], v[i + 2]);
                narrow = Math.min(narrow, radius);
                wide = Math.max(wide, radius);
            }
            assertTrue(low > .5, () -> form + " has a shoot below its root collar");
            assertTrue(wide > .34 && wide > 1.3 * narrow, () -> form + " has no spreading roots");
        }
    }

    @Test
    void trunkRimsContinueThroughTheDownhillSoilWithoutMovingBranches() {
        for (var form : FirCrown.FORMS) {
            var raw = new SceneryMesh();
            MODELS.append(raw, form.model);
            var seated = new SceneryMesh();
            form.appendTo(seated, MODELS);
            var before = raw.copyVertices();
            var after = seated.copyVertices();
            assertEquals(before.length, after.length);
            int rim = 0;
            for (int i = 0; i < before.length; i += SceneryMesh.FLOATS) {
                if (before[i + 1] == 0 && before[i + 8] == SceneryMesh.BARK) {
                    ++rim;
                    // Even the broadest stand scale on a 1:1 slope must hide the cut end.
                    assertTrue(after[i + 1] < -1.22 * Math.hypot(after[i], after[i + 2]));
                    assertEquals(after[i + 1] / 2.4, after[i + 6] - before[i + 6], .0001);
                    assertEquals(before[i + 7], after[i + 7]);
                } else {
                    for (int j = 0; j < SceneryMesh.FLOATS; j++) assertEquals(before[i + j], after[i + j]);
                }
            }
            assertTrue(rim > 0);
        }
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
