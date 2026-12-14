package io.github.libfdx.samples.cedarinlet.world;

import java.util.Arrays;

/** Navigable water uses the same terrain triangles, dock and boulders that are rendered. */
public final class LakeTerrain {
    public final BirdPerches perches = new BirdPerches();
    private static final int N = MountainBasin.SAMPLES;
    private final float[] elevation = new float[N * N];
    private BasinRidges ridges;
    private ShoreDistance banks;

    private SoilSurface islandSoil, pointSoil, basinSoil;
    private byte[] canopy;
    private MeadowPatches grassStands;
    BasinTalus talus;
    private final Grid landing = new Grid(-144, -92, 230, 186, .25f);
    private final Grid headland = new Grid(-140, NorthShore.NORTH - 10, 572, -125 - NorthShore.NORTH, .5f);

    // Reuse the prototype's measured upper surface in local space for each shoreline obstacle.
    private final Grid[] shapes = new Grid[ForestStands.Cover.values().length];
    private final SceneryMesh.Point[] stoneSeats = new SceneryMesh.Point[shapes.length];
    private final Footprint[] footprints = new Footprint[shapes.length];
    private double floorStoneRadius = 1.6;

    private record Obstacle(
            Grid shape, Footprint footprint, SceneryMesh.Point root, float scale, float cs, float sn,
            float gx, float gz, float top, boolean waterContact, Obstacle next) {}

    private final Obstacle[] buckets = new Obstacle[16384];
    // Littoral gravel is dense and typically much smaller than a metre. The wake
    // samples a 32 cm grid, so keep its height queries local to a few rocks.
    private static final int OBSTACLE_CELL = 4;

    void prototype(ForestStands.Cover cover, float[] data, int first, int end) {
        Grid shape = new Grid(-3, -3, 6, 6, .05f);
        for (int i = first; i < end; i += 3)
            shape.triangle(data, i * SceneryMesh.FLOATS, SceneryMesh.FLOATS);
        shapes[cover.ordinal()] = shape;
        if (cover.ordinal() >= BasinFloor.FIRST_STONE) stoneSeats[cover.ordinal()] = stoneSeat(shape);
        includeFootprint(cover, data, first, end);
    }

    // Each node is the uppermost rendered triangle at that point. Check a whole footprint so
    // opposite slopes on either side of a sharp crest cannot cancel into a misleading flat grade.
    private static SceneryMesh.Point stoneSeat(Grid shape) {
        SceneryMesh.Point best = null;
        for (int row = -3; row <= 3; row++) {
            for (int col = -3; col <= 3; col++) {
                double x = .10 * col, z = .10 * row, y = shape.height(x, z);
                if (y <= 0 || best != null && y <= best.y()) continue;
                double relief = 0;
                for (int dz = -1; dz <= 1; dz++)
                    for (int dx = -1; dx <= 1; dx++)
                        relief = Math.max(relief, Math.abs(shape.height(x + .05 * dx, z + .05 * dz) - y));
                if (relief < .011) best = SceneryMesh.p(x, y, z);
            }
        }
        return best;
    }

    void includeFootprint(ForestStands.Cover cover, float[] data, int first, int end) {
        int type = cover.ordinal();
        if (footprints[type] == null) footprints[type] = new Footprint();
        for (int i = first * SceneryMesh.FLOATS; i < end * SceneryMesh.FLOATS; i += SceneryMesh.FLOATS)
            footprints[type].include(data[i], data[i + 1], data[i + 2]);
        if (type >= BasinFloor.FIRST_STONE) floorStoneRadius = Math.max(floorStoneRadius, footprints[type].radius);
    }

    // Four pairs of supporting planes enclose the actual outline at every mesh LOD.
    private static final class Footprint {
        double x0 = Double.POSITIVE_INFINITY, z0 = x0, sum0 = x0, diff0 = x0;
        double x1 = -x0, z1 = -x0, sum1 = -x0, diff1 = -x0, bottom = x0, top = -x0, radius;

        void include(double x, double y, double z) {
            x0 = Math.min(x0, x); x1 = Math.max(x1, x);
            z0 = Math.min(z0, z); z1 = Math.max(z1, z);
            sum0 = Math.min(sum0, x + z); sum1 = Math.max(sum1, x + z);
            diff0 = Math.min(diff0, x - z); diff1 = Math.max(diff1, x - z);
            top = Math.max(top, y);
            bottom = Math.min(bottom, y);
            radius = Math.max(radius, Math.hypot(x, z));
        }

        boolean touches(double x, double z, double r) {
            double diagonal = r * Math.sqrt(2);
            return x >= x0 - r && x <= x1 + r && z >= z0 - r && z <= z1 + r
                    && x + z >= sum0 - diagonal && x + z <= sum1 + diagonal
                    && x - z >= diff0 - diagonal && x - z <= diff1 + diagonal;
        }

    }

    private int bucket(int x, int z) {
        return ((x * 73856093) ^ (z * 19349663)) & (buckets.length - 1);
    }

    public void obstacle(ForestStands.Cover cover, SceneryMesh.Point p, float scale, float cs, float sn) {
        obstacle(cover, p, scale, cs, sn, 0, 0, true);
    }

    void obstacle(ForestStands.Cover cover, SceneryMesh.Point p, float scale, float cs, float sn,
            float gx, float gz, boolean waterContact) {
        SceneryMesh.Point seat = stoneSeats[cover.ordinal()];
        if (seat != null && scale > .55 && p.y() < 12 && gx * gx + gz * gz < .09) {
            double dx = scale * (cs * seat.x() - sn * seat.z()), dz = scale * (sn * seat.x() + cs * seat.z());
            double y = p.y() + scale * seat.y() + gx * dx + gz * dz;
            if (y > .73) perches.add(BirdPerches.Kind.ROCK, SceneryMesh.p(p.x() + dx, y, p.z() + dz), cs, sn);
        }
        var outline = footprints[cover.ordinal()];
        float top = (float) (p.y() + scale * (outline.top + outline.radius * Math.hypot(gx, gz)));
        float radius = 3 * scale;
        for (int z = (int) Math.floor((p.z() - radius) / OBSTACLE_CELL);
                z <= Math.floor((p.z() + radius) / OBSTACLE_CELL);
                z++)
            for (int x = (int) Math.floor((p.x() - radius) / OBSTACLE_CELL);
                    x <= Math.floor((p.x() + radius) / OBSTACLE_CELL);
                    x++) {
                int i = bucket(x, z);
                buckets[i] = new Obstacle(shapes[cover.ordinal()], outline, p, scale, cs, sn, gx, gz, top, waterContact, buckets[i]);
            }
    }

    private record Trunk(double x, double z, double radius, double rootY, double height, Trunk next) {}

    // Unlike near-shore obstacles, these buckets cover the entire mountain survey.
    private final Trunk[] trunks = new Trunk[131072];

    private int trunkBucket(int x, int z) {
        return ((x * 73856093) ^ (z * 19349663)) & (trunks.length - 1);
    }

    public void trunk(SceneryMesh.Point root, double height) {
        double radius = .017 * height;
        int index = trunkBucket((int) Math.floor(root.x() / 16), (int) Math.floor(root.z() / 16));
        trunks[index] = new Trunk(root.x(), root.z(), radius, root.y(), height, trunks[index]);
    }

    /** Solid timber and the live crown above the bare lower branches of resident firs. */
    public boolean birdClear(double x, double y, double z, double padding) {
        if (height(x, z) > y + .025 || y < .18) return false;
        for (int iz = (int) Math.floor((z - 6) / 16); iz <= (int) Math.floor((z + 6) / 16); iz++)
            for (int ix = (int) Math.floor((x - 6) / 16); ix <= (int) Math.floor((x + 6) / 16); ix++)
                for (Trunk t = trunks[trunkBucket(ix, iz)]; t != null; t = t.next) {
                    double h = (y - t.rootY) / t.height;
                    if (h < 0 || h > 1) continue;
                    double r = t.radius * (1 - h) + padding;
                    if (h > .43) r += .15 * t.height * (1 - h);
                    double dx = x - t.x, dz = z - t.z;
                    if (dx * dx + dz * dz < r * r) return false;
                }
        return true;
    }

    public boolean nearTrunk(double x, double z, double radius) {
        // The widest resident fir has a trunk radius below one metre.
        double margin = radius + 1;
        for (int iz = (int) Math.floor((z - margin) / 16);
                iz <= Math.floor((z + margin) / 16);
                iz++)
            for (int ix = (int) Math.floor((x - margin) / 16);
                    ix <= Math.floor((x + margin) / 16);
                    ix++)
                for (Trunk t = trunks[trunkBucket(ix, iz)]; t != null; t = t.next) {
                    double dx = t.x - x, dz = t.z - z, reach = radius + t.radius;
                    if (dx * dx + dz * dz < reach * reach) return true;
                }
        return false;
    }

    boolean blocksPlant(double x, double z, double radius) {
        return blocksPlant(x, z, radius, Double.NEGATIVE_INFINITY);
    }

    boolean blocksPlant(double x, double z, double radius, double low) {
        if (nearTrunk(x, z, radius) || talus != null && talus.overlaps(x, z, radius)) return true;
        for (int iz = (int) Math.floor((z - radius) / OBSTACLE_CELL); iz <= Math.floor((z + radius) / OBSTACLE_CELL); iz++) {
            for (int ix = (int) Math.floor((x - radius) / OBSTACLE_CELL); ix <= Math.floor((x + radius) / OBSTACLE_CELL); ix++) {
                for (Obstacle o = buckets[bucket(ix, iz)]; o != null; o = o.next) {
                    if (o.top + .004 < low) continue;
                    double dx = (x - o.root.x()) / o.scale, dz = (z - o.root.z()) / o.scale;
                    if (o.footprint.touches(o.cs * dx + o.sn * dz, o.cs * dz - o.sn * dx, radius / o.scale)) return true;
                }
            }
        }
        return false;
    }

    boolean touchesFloorStone(int kind, float[] instances, int at, double x, double z, double radius) {
        double scale = instances[at + 3], dx = (x - instances[at]) / scale, dz = (z - instances[at + 2]) / scale;
        double reach = floorStoneRadius + radius / scale;
        if (dx * dx + dz * dz > reach * reach) return false;
        double yaw = instances[at + 4] - 8;
        double cs = Math.cos(yaw), sn = Math.sin(yaw);
        var shape = footprints[kind];
        if (shape == null) return Math.hypot(dx, dz) <= 1.6 + radius / scale;
        return shape.touches(cs * dx + sn * dz, cs * dz - sn * dx, radius / scale);
    }

    double floorStoneRadius() {
        return floorStoneRadius;
    }

    double propRadius(ForestStands.Cover cover) {
        return footprints[cover.ordinal()].radius;
    }

    boolean supportsScenery(int material, double x, double z, double r, double low, double high) {
        // Sedge and brush are fitted across the whole littoral belt. Preserve it before
        // querying any spatial indices for individual roots.
        if (material != SceneryMesh.EARTH && high > .08 && low < 21) return true;
        if (talus != null && high > 0 && talus.overlaps(x, z, r)) return true;
        if (grassStands != null && high >= .3 && low < 820 && grassStands.supportsMeadow(x, z, r)) return true;
        if (high > 0 && nearTrunk(x, z, r)) return true;
        if (material == SceneryMesh.EARTH && nearGrassRoot(x, z, r)) return true;
        // Shoreline props are generated in the littoral belt. Most mountain triangles never query these buckets.
        if (low > 12 || high < -3) return false;
        for (int iz = (int) Math.floor((z - r) / OBSTACLE_CELL); iz <= Math.floor((z + r) / OBSTACLE_CELL); iz++) {
            for (int ix = (int) Math.floor((x - r) / OBSTACLE_CELL); ix <= Math.floor((x + r) / OBSTACLE_CELL); ix++) {
                for (Obstacle o = buckets[bucket(ix, iz)]; o != null; o = o.next) {
                    double dx = x - o.root.x(), dz = z - o.root.z(), reach = r + o.footprint.radius * o.scale;
                    if (dx * dx + dz * dz <= reach * reach) return true;
                }
            }
        }
        return false;
    }

    double propBase(ForestStands.Cover cover, double x, double z, float scale, double[] plane) {
        var footprint = footprints[cover.ordinal()];
        return rockBase(x, z, footprint.radius * scale, plane) - footprint.bottom * scale;
    }

    private record GrassBed(double x, double z, double radius, GrassBed next) {}

    private final GrassBed[] beds = new GrassBed[16384];
    private double largestBed;

    void reserveGrass(double x, double z, double radius) {
        int key = bucket((int) Math.floor(x / OBSTACLE_CELL), (int) Math.floor(z / OBSTACLE_CELL));
        beds[key] = new GrassBed(x, z, radius, beds[key]);
        largestBed = Math.max(largestBed, radius);
    }

    boolean nearGrassRoot(double x, double z, double radius) {
        for (int iz = (int) Math.floor((z - radius) / OBSTACLE_CELL); iz <= Math.floor((z + radius) / OBSTACLE_CELL); iz++) {
            for (int ix = (int) Math.floor((x - radius) / OBSTACLE_CELL); ix <= Math.floor((x + radius) / OBSTACLE_CELL); ix++) {
                for (var bed = beds[bucket(ix, iz)]; bed != null; bed = bed.next) {
                    double dx = x - bed.x, dz = z - bed.z;
                    if (dx * dx + dz * dz <= radius * radius) return true;
                }
            }
        }
        return false;
    }

    boolean stoneTouchesGrass(int kind, double x, double z, double scale) {
        var shape = footprints[kind];
        double radius = (shape == null ? 1.6 : shape.radius) * scale;
        if (talus != null && talus.overlaps(x, z, radius)) return true;
        if (grassStands != null && grassStands.overlapsStone(x, z, radius)) return true;
        double reach = radius + largestBed;
        for (int iz = (int) Math.floor((z - reach) / OBSTACLE_CELL); iz <= Math.floor((z + reach) / OBSTACLE_CELL); iz++) {
            for (int ix = (int) Math.floor((x - reach) / OBSTACLE_CELL); ix <= Math.floor((x + reach) / OBSTACLE_CELL); ix++) {
                for (var bed = beds[bucket(ix, iz)]; bed != null; bed = bed.next) {
                    double dx = bed.x - x, dz = bed.z - z, gap = radius + bed.radius;
                    if (dx * dx + dz * dz <= gap * gap) return true;
                }
            }
        }
        return false;
    }

    /** Height of the uppermost soil triangle underneath a scenery placement. */
    public double plantingHeight(double x, double z) {
        double island = islandSoil == null ? -1000 : islandSoil.height(x, z);
        return Math.max(island, basinFloorHeight(x, z));
    }

    double basinFloorHeight(double x, double z) {
        double point = pointSoil == null ? headland.interpolated(x, z) : pointSoil.height(x, z);
        double mountain = basinSoil == null ? basinHeight(x, z, true) : basinSoil.height(x, z);
        return Math.max(point, mountain);
    }

    double grassPlane(double x, double z, double[] plane) {
        double y = basinSoil == null ? -1000 : basinSoil.height(x, z, plane);
        if (pointSoil != null && pointSoil.height(x, z) > y) y = pointSoil.height(x, z, plane);
        if (islandSoil != null && islandSoil.height(x, z) > y) y = islandSoil.height(x, z, plane);
        return y;
    }

    // Return the lowest safe contact plane for a flat-bottomed model, or omit a site that would
    // bridge a ledge. Use the grade the shader will actually receive, including quantization.
    double rockBase(double x, double z, double radius, double[] plane) {
        double y = grassPlane(x, z, plane);
        SoilSurface support = basinSoil;
        if (pointSoil != null && pointSoil.height(x, z) == y) support = pointSoil;
        if (islandSoil != null && islandSoil.height(x, z) == y) support = islandSoil;
        if (y <= -1000) {
            if (basinSoil != null) return Double.NaN;
            y = plantingHeight(x, z);
            if (y <= -1000) return Double.NaN;
            plane[0] = plantingHeight(x + .5, z) - plantingHeight(x - .5, z);
            plane[1] = plantingHeight(x, z + .5) - plantingHeight(x, z - .5);
            plane[2] = 0;
        }
        if (Math.hypot(plane[0], plane[1]) > 1.95) return Double.NaN;
        double gx = Math.rint(plane[0] * 512) / 512., gz = Math.rint(plane[1] * 512) / 512.;
        double rise = radius * Math.hypot(gx - plane[0], gz - plane[1]);
        double low = y - radius * (Math.abs(gx) + Math.abs(gz)) - .1;
        boolean onOneFace = plane[2] >= radius && support != islandSoil
                && (pointSoil == null || support == pointSoil || !pointSoil.reaches(x,z,radius,low))
                && (islandSoil == null || support == islandSoil || !islandSoil.reaches(x,z,radius,low))
                && (basinSoil == null || support == basinSoil || !basinSoil.reaches(x,z,radius,low));
        if (support != null && !onOneFace) {
            // Fit the whole base across adjoining triangles. A small facet at the centre
            // can face quite differently from the bank supporting both ends of a boulder.
            double east = plantingHeight(x + radius, z), west = plantingHeight(x - radius, z);
            double south = plantingHeight(x, z + radius), north = plantingHeight(x, z - radius);
            if (Math.min(Math.min(east, west), Math.min(north, south)) <= -1000) return Double.NaN;
            gx = Math.rint((east - west) / (2 * radius) * 512) / 512.;
            gz = Math.rint((south - north) / (2 * radius) * 512) / 512.;
            if (Math.hypot(gx, gz) > 1.95) return Double.NaN;
            rise = 0;
            if (islandSoil != null) rise = islandSoil.riseAbovePlane(x,z,y,gx,gz,radius);
            if (pointSoil != null) rise = Math.max(rise, pointSoil.riseAbovePlane(x,z,y,gx,gz,radius));
            if (basinSoil != null) rise = Math.max(rise, basinSoil.riseAbovePlane(x,z,y,gx,gz,radius));
            // Even a small loose pebble must meet the bank. A wide bounding box over a
            // hummock can otherwise lift the entire scanned outline into the air.
            double gap = Math.min(.006, .014 * radius) + .00025;
            if (rise > gap || !support.clearsPlane(x,z,y + rise - gap,gx,gz,radius,0,-1)) return Double.NaN;
        }
        plane[0] = gx;
        plane[1] = gz;
        return y + rise;
    }

    // Fixed outcrops can be partly buried. Keep their cut bases under every face
    // of the bank, including the downslope side, so no flat bottom is visible.
    boolean buriedOnPoint(double x, double z, double base, double gx, double gz, double radius) {
        return pointSoil != null && pointSoil.clearsPlane(x, z, base, gx, gz, radius, 0, -1);
    }

    static int packedGrade(double[] plane) {
        return (1024 + (int) Math.round(512 * plane[0])) + 2048 * (1024 + (int) Math.round(512 * plane[1]));
    }

    double contactHeight(SceneryMesh.Point a, SceneryMesh.Point b, SceneryMesh.Point c, double best,
            double[] poly, double[] scratch) {
        if (islandSoil != null) best = islandSoil.contactHeight(a, b, c, best, poly, scratch);
        if (pointSoil != null) best = pointSoil.contactHeight(a, b, c, best, poly, scratch);
        if (basinSoil != null) best = basinSoil.contactHeight(a, b, c, best, poly, scratch);
        return best;
    }

    boolean nearbyFloor(double x, double y, double z) {
        // Entries bound complete triangles. A cliff beside a high camera can
        // still contain a visible patch even if the ground directly below is far away.
        double reach = 70, low = Math.max(.08, y - reach);
        return islandSoil != null && islandSoil.reaches(x,z,reach,low)
                || pointSoil != null && pointSoil.reaches(x,z,reach,low)
                || basinSoil != null && basinSoil.reaches(x,z,reach,low);
    }

    MeadowPatches grassStands(byte[] catalog) {
        grassStands = new MeadowPatches(catalog, this);
        return grassStands;
    }

    boolean supportsGrassPatch(double x, double z, double y, double gx, double gz, double radius) {
        double top = y + .008;
        if (islandSoil != null && !islandSoil.clearsPlane(x, z, top, gx, gz, radius, 0, 1)
                || pointSoil != null && !pointSoil.clearsPlane(x, z, top, gx, gz, radius, 0, 1)
                || basinSoil != null && !basinSoil.clearsPlane(x, z, top, gx, gz, radius, 0, 1)) return false;
        SoilSurface ground = basinSoil;
        if (pointSoil != null && Math.abs(pointSoil.height(x, z) - y) < .0001) ground = pointSoil;
        if (islandSoil != null && Math.abs(islandSoil.height(x, z) - y) < .0001) ground = islandSoil;
        return ground != null && ground.clearsPlane(x, z, y - .008, gx, gz, radius, 0, -1);
    }

    boolean clearsCrown(double x, double z, double y, double gx, double gz, double r) {
        double rise = .105;
        return (islandSoil == null || islandSoil.clearsCrown(x, z, y, gx, gz, r, rise))
                && (pointSoil == null || pointSoil.clearsCrown(x, z, y, gx, gz, r, rise))
                && (basinSoil == null || basinSoil.clearsCrown(x, z, y, gx, gz, r, rise));
    }

    boolean onStartingIsland(double x, double z) {
        return islandSoil != null && islandSoil.height(x, z) > .08;
    }

    boolean coveredByLanding(double x, double z, double y) {
        return landing.interpolated(x, z) > y + .025;
    }

    void banks(ShoreDistance banks) {
        this.banks = banks;
    }

    /** Signed metres offshore. Return the deep-water limit outside the local surveys or before loading. */
    public double distanceToBank(double x, double z) {
        return banks == null ? 12 : banks.metres(x, z);
    }

    public void surveyPoint(int index, float y) {
        elevation[index] = y;
    }

    void basinSurface(BasinRidges ridges, byte[] canopy) {
        this.ridges = ridges;
        this.canopy = canopy;
    }

    double canopy(double x, double z) {
        if (headland.height(x, z) > 0) return .84;
        double col = (x * MountainBasin.COS - z * MountainBasin.SIN) / MountainBasin.SPACING + (N - 1) * .5;
        double row = (x * MountainBasin.SIN + z * MountainBasin.COS) / MountainBasin.SPACING + (N - 1) * .5;
        return MountainBasin.canopyCover(canopy, col, row);
    }

    // The aerial survey distinguishes green upland benches from bare scree or snow at the
    // same grade and elevation. Lowland openings and both hand-built shores have their own soil.
    double meadowSoil(double x, double z, double height) {
        if (NorthShore.contains(x, z)) return NorthShore.growth(x, z, height);
        if (height <= 120 || canopy == null || canopy.length == 0) return 1;
        return MountainBasin.meadowSoil(canopy(x, z), height);
    }

    /** True near the north shore where small rocks and logs benefit from contact shading. */
    public boolean nearNorthShore(double x, double y, double z) {
        return NorthShore.contains(x, z) && y < 24 + Math.max(0, headland.interpolated(x, z));
    }

    /** Ground under the camera, including the joined bed once the shoreline survey is ready. */
    // The fitted soil already holds the exact triangles. Re-evaluating the procedural
    // coastline for every point of every frond is particularly expensive in JavaScript.
    double islandHeight(double x, double z) {
        if (islandSoil != null) {
            double y = islandSoil.height(x, z);
            if (y > -999) return y;
        }
        return AlpineShore.surfaceHeight(x, z);
    }

    public double floorHeight(double x, double z) {
        if (basinSoil != null && islandSoil != null) return plantingHeight(x, z);
        return Math.max(headland.interpolated(x, z), basinHeight(x, z, true));
    }

    void bake(float[] data, int first, int end, boolean local, OpeningBudget budget) {
        if (!local) basinSoil = SoilSurface.from(data, first, end, MountainBasin.MATERIAL, MountainBasin.SPACING);
        var soil = SoilSurface.from(data, first, end, local ? SceneryMesh.EARTH : SceneryMesh.FOREST_SOIL, local ? .65 : 2);
        if (soil != null) {
            if (local) islandSoil = soil;
            else pointSoil = soil;
        }
        Grid grid = local ? landing : headland;
        int stride = SceneryMesh.FLOATS;
        for (int i = first * stride; i < end * stride; i += stride * 3) {
            if ((i & 16383) == 0) budget.checkpoint();
            int mat = (int) data[i + 8];
            if (mat == MountainBasin.MATERIAL
                    || mat == SceneryMesh.GRASS
                    || mat == SceneryMesh.PINE
                    || mat == 13
                    || mat == 21) continue;
            grid.triangle(data, i, stride);
        }
    }

    float basinSample(int column, int row) {
        return elevation[row * N + column];
    }

    // Where a steep slope meets the level bed, cutting every square down
    // the slope makes a sawtooth bank. Prefer a diagonal along the contour.
    boolean alternateBankDiagonal(int i) {
        float a = elevation[i], b = elevation[i + 1], c = elevation[i + N + 1], d = elevation[i + N];
        // A saddle has two opposite wet corners. Join those corners so a
        // diagonal land bridge cannot cut a one-cell channel into ponds.
        if ((a > 0) == (c > 0)) return a > 0 && b <= 0 && d <= 0;
        return (b > 0) == (d > 0) || Math.abs(b - d) < Math.abs(a - c);
    }

    static double triangleHeight(double a, double b, double c, double d, double u, double v, boolean alternate) {
        if (alternate) {
            return u + v <= 1 ? a + u * (b - a) + v * (d - a)
                    : c + (1 - u) * (d - c) + (1 - v) * (b - c);
        }
        return u > v ? a + u * (b - a) + v * (c - b) : a + v * (d - a) + u * (c - d);
    }

    float basinHeight(double x, double z) {
        return basinHeight(x, z, false);
    }

    private float basinHeight(double x, double z, boolean detailed) {
        double col =
                (x * MountainBasin.COS - z * MountainBasin.SIN) / MountainBasin.SPACING
                        + (N - 1) * .5;
        double row =
                (x * MountainBasin.SIN + z * MountainBasin.COS) / MountainBasin.SPACING
                        + (N - 1) * .5;
        if (col < 0 || row < 0 || col >= N - 1 || row >= N - 1) return detailed ? -1000 : 10000;
        int c = (int) col, r = (int) row, i = r * N + c;
        double u = col - c, v = row - r;
        double height = triangleHeight(elevation[i], elevation[i + 1], elevation[i + N + 1], elevation[i + N],
                u, v, alternateBankDiagonal(i));
        if (detailed && ridges != null) height = ridges.height(r * (N - 1) + c, col * 8, row * 8, height);
        return (float) height;
    }

    public float height(double x, double z) {
        float y = ground(x, z);
        for (Obstacle o = buckets[bucket((int) Math.floor(x / OBSTACLE_CELL), (int) Math.floor(z / OBSTACLE_CELL))];
                o != null;
                o = o.next) {
            if (!o.waterContact) continue;
            double dx = (x - o.root.x()) / o.scale, dz = (z - o.root.z()) / o.scale;
            if (Math.abs(dx) > 3 || Math.abs(dz) > 3) continue;
            float upper = o.shape.height(o.cs * dx + o.sn * dz, o.cs * dz - o.sn * dx);
            if (upper > -1000) y = Math.max(y, (float) (o.root.y() + o.scale * (upper + o.gx * dx + o.gz * dz)));
        }
        return y;
    }

    public float ground(double x, double z) {
        return Math.max(basinHeight(x, z), Math.max(landing.height(x, z), headland.height(x, z)));
    }

    public double pawGround(double x, double z) {
        return Math.max(basinHeight(x, z), Math.max(landing.interpolated(x, z), headland.interpolated(x, z)));
    }

    /** Highest surveyed solid under a paddle section, including obstacle buckets across cell edges. */
    public double paddleSurface(double x, double z, double radius) {
        double top = Math.max(Landing.timberTop(x, z, radius), basinHeight(x, z));
        top = Math.max(top, Math.max(landing.highest(x, z, radius), headland.highest(x, z, radius)));
        for (int iz = (int)Math.floor((z - radius) / OBSTACLE_CELL); iz <= Math.floor((z + radius) / OBSTACLE_CELL); iz++) {
            for (int ix = (int)Math.floor((x - radius) / OBSTACLE_CELL); ix <= Math.floor((x + radius) / OBSTACLE_CELL); ix++) {
                for (Obstacle o = buckets[bucket(ix, iz)]; o != null; o = o.next) {
                    if (!o.waterContact) continue;
                    double dx = (x - o.root.x()) / o.scale, dz = (z - o.root.z()) / o.scale;
                    double r = radius / o.scale;
                    if (Math.abs(dx) > 3 + r || Math.abs(dz) > 3 + r) continue;
                    float y = o.shape.highest(o.cs * dx + o.sn * dz, o.cs * dz - o.sn * dx, r);
                    if (y > -1000) top = Math.max(top, o.root.y() + o.scale * (y + o.gx * dx + o.gz * dz)
                            + radius * (Math.abs(o.gx) + Math.abs(o.gz)) + .036 * o.scale * Math.hypot(o.gx, o.gz));
                }
            }
        }
        return top;
    }

    private static final class Grid {
        final int width, height;
        final float x0, z0, step;
        final float[] bed;

        Grid(float x0, float z0, int metresX, int metresZ, float step) {
            this.x0 = x0;
            this.z0 = z0;
            this.step = step;
            width = (int) (metresX / step) + 1;
            height = (int) (metresZ / step) + 1;
            bed = new float[width * height];
            Arrays.fill(bed, -1000);
        }

        void triangle(float[] a, int i, int stride) {
            float x = (a[i] - x0) / step, z = (a[i + 2] - z0) / step, y = a[i + 1];
            float ux = (a[i + stride] - a[i]) / step,
                    uz = (a[i + stride + 2] - a[i + 2]) / step,
                    uy = a[i + stride + 1] - y;
            float vx = (a[i + 2 * stride] - a[i]) / step,
                    vz = (a[i + 2 * stride + 2] - a[i + 2]) / step,
                    vy = a[i + 2 * stride + 1] - y;
            float det = ux * vz - uz * vx;
            if (Math.abs(det) < .00001f) return;
            int left = Math.max(0, (int) Math.ceil(x + Math.min(0, Math.min(ux, vx))));
            int right = Math.min(width - 1, (int) Math.floor(x + Math.max(0, Math.max(ux, vx))));
            int top = Math.max(0, (int) Math.ceil(z + Math.min(0, Math.min(uz, vz))));
            int bottom = Math.min(height - 1, (int) Math.floor(z + Math.max(0, Math.max(uz, vz))));
            for (int row = top; row <= bottom; row++)
                for (int col = left; col <= right; col++) {
                    float u = ((col - x) * vz - (row - z) * vx) / det,
                            v = (ux * (row - z) - uz * (col - x)) / det;
                    if (u >= -.0001f && v >= -.0001f && u + v <= 1.0001f) {
                        int cell = row * width + col;
                        bed[cell] = Math.max(bed[cell], y + u * uy + v * vy);
                    }
                }
        }

        float height(double x, double z) {
            int col = (int) Math.floor((x - x0) / step + .5),
                    row = (int) Math.floor((z - z0) / step + .5);
            return col >= 0 && col < width && row >= 0 && row < height
                    ? bed[row * width + col]
                    : -1000;
        }

        float highest(double x, double z, double radius) {
            int left = Math.max(0, (int)Math.floor((x - radius - x0) / step + .5));
            int right = Math.min(width - 1, (int)Math.floor((x + radius - x0) / step + .5));
            int near = Math.max(0, (int)Math.floor((z - radius - z0) / step + .5));
            int far = Math.min(height - 1, (int)Math.floor((z + radius - z0) / step + .5));
            float top = -1000;
            for (int row = near; row <= far; row++)
                for (int col = left; col <= right; col++) top = Math.max(top, bed[row * width + col]);
            return top;
        }

        double interpolated(double x, double z) {
            double u = (x - x0) / step, v = (z - z0) / step;
            int col = (int)Math.floor(u), row = (int)Math.floor(v);
            if (col < 0 || row < 0 || col >= width - 1 || row >= height - 1) return height(x, z);
            int i = row * width + col;
            float a = bed[i], b = bed[i + 1], c = bed[i + width], d = bed[i + width + 1];
            if (Math.min(Math.min(a, b), Math.min(c, d)) <= -1000) return height(x, z);
            u -= col;
            v -= row;
            return (1 - v) * (a + u * (b - a)) + v * (c + u * (d - c));
        }
    }

}
