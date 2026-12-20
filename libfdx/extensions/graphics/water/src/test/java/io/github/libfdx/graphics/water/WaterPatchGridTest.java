package io.github.libfdx.graphics.water;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class WaterPatchGridTest {
    private record Patch(float x, float z, float length, float altitude, float split) {
    }

    private static final class Pond implements WaterPatchGrid.Visitor {
        final ArrayList<Patch> patches = new ArrayList<>();
        boolean dry;

        @Override
        public int coverage(float x, float z, int level) {
            assertTrue(level >= 0);
            return dry ? WaterPatchGrid.DRY : WaterPatchGrid.BANK;
        }

        @Override
        public boolean visible(float x, float z, float size) {
            return true;
        }

        @Override
        public void patch(float x, float z, float spacing, float height, float split, int coverage, float distanceSquared) {
            assertEquals(WaterPatchGrid.BANK, coverage);
            patches.add(new Patch(x, z, 6 * spacing, height, split));
        }

    }

    @Test
    void coarseAndFineEdgesShareTheSameDisplacementLattice() {
        var grid = new WaterPatchGrid(6, 6, 3, .5f, 11, -25);
        var pond = new Pond();
        int seams = 0;
        for (float split : new float[]{1.8f, 3.2f}) {
            for (float eyeX : new float[]{10, 11.5f, 16, 27.2f, 40, 48}) {
                for (float y : new float[]{0, .17f, 1, 48, 512}) {
                    for (float near : new float[]{0, .24f, 1.2f}) {
                        pond.patches.clear();
                        grid.select(eyeX, -7, y, Math.max(y, near), split, pond);
                        assertTrue(pond.patches.size() <= grid.capacity(split));
                        double area = 0;
                        for (Patch a : pond.patches) {
                            area += a.length * a.length;
                            for (Patch b : pond.patches) {
                                if (b.length <= a.length) continue;
                                float x = Math.max(a.x, b.x), endX = Math.min(a.x + a.length, b.x + b.length);
                                float z = Math.max(a.z, b.z), endZ = Math.min(a.z + a.length, b.z + b.length);
                                assertFalse(endX > x && endZ > z);
                                if (!(endX > x && endZ == z || endZ > z && endX == x)) continue;
                                assertEquals(2 * a.length, b.length);
                                seams++;
                                // Even fine vertices coincide with the parent. Every odd vertex must
                                // finish the merge before its edge can border a coarser patch.
                                for (int i = 1; i < 6; i += 2) {
                                    double dx = x + i * (endX - x) / 6. - eyeX;
                                    double dz = z + i * (endZ - z) / 6. + 7;
                                    double d = Math.sqrt(dx * dx + dz * dz + a.altitude * a.altitude) / a.length;
                                    assertTrue(d + 1e-5 >= 2 * split);
                                }
                            }
                        }
                        assertEquals(32 * 32, area, 1e-5);
                    }
                }
            }
        }
        assertTrue(seams > 500);
        pond.patches.clear();
        pond.dry = true;
        grid.select(0, 0, 0, 0, 2, pond);
        assertTrue(pond.patches.isEmpty());
    }

    @Test
    void flatFanPreservesTheWholeBoundaryAndKeepsItsCenterFixed() {
        for (int side : new int[]{2, 6, 8, 32}) {
            var grid = new WaterPatchGrid(side, 3, 1, 1, 0, 0);
            int[] emitted = {0}, start = new int[2];
            boolean[][] visited = new boolean[side + 1][side + 1];
            int mid = side / 2;
            grid.flatTriangles((x, z, u, v) -> {
                int corner = emitted[0]++ % 3;
                if (corner == 0) {
                    assertEquals(mid, x);
                    assertEquals(mid, z);
                    assertEquals(0, u);
                    assertEquals(0, v);
                    return;
                }
                assertTrue(x == 0 || z == 0 || x == side || z == side);
                assertEquals(x & 1, u);
                assertEquals(z & 1, v);
                if (corner == 1) {
                    assertFalse(visited[x][z]);
                    visited[x][z] = true;
                    start[0] = x;
                    start[1] = z;
                } else {
                    assertEquals(1, Math.abs(x - start[0]) + Math.abs(z - start[1]));
                    assertEquals(-mid, (start[0] - mid) * (z - mid) - (start[1] - mid) * (x - mid));
                }
            });
            assertEquals(12 * side, emitted[0]);
            assertEquals(grid.flatVertexCount(), emitted[0]);
        }
    }

    @Test
    void triangleParityAndSplitGuards() {
        var grid = new WaterPatchGrid(6, 5, 1, 1, 0, 0);
        int[] count = {0};
        grid.triangles((x, z, u, v) -> {
            assertEquals(x & 1, u);
            assertEquals(z & 1, v);
            count[0]++;
        });
        assertEquals(216, grid.vertexCount());
        assertEquals(grid.vertexCount(), count[0]);
        assertThrows(IllegalArgumentException.class, () -> new WaterPatchGrid(65536, 1, 0, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> grid.select(0, 0, 1, 1, 1.4f, new Pond()));
        assertThrows(IllegalArgumentException.class, () -> new WaterPatchGrid(5, 3, 1, 1, 0, 0));
    }

}
