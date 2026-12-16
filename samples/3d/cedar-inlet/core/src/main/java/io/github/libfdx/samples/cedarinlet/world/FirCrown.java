package io.github.libfdx.samples.cedarinlet.world;

/** Crown shapes shared by the instanced branch mesh and its directional captures. */
public enum FirCrown {
    SLENDER(.85, .15, .88, -.34, .15, 0xa0b2a9, "fir-slender", .065, .31, .49, .31, .94, 6.3),
    BROAD(1.21, .087, .683, -.163, .129, 0xc0ca98, "fir-broad", 0., .42, .47, .44, .98, 8.5),
    OPEN_PINE(1.24, .388, .365, .126, .18, 0xe1e7a9, "open-pine", .065, .33, .74, .56, 1.14, 7.6),
    WIND_PRUNED(1.055, .262, .63, -.135, .45, 0xacc697, "fir-wind-pruned", .065, .26, .48, .56, 1.02, 7.1);

    // Height in projected pixels. Fade before distant twigs become subpixel.
    static final float CARD_FADE_START = 1.6f;
    static final int CARD_HEIGHT = 190, MESH_HEIGHT = 320;
    // Sine of the angle above a stand. A view down into the boughs reveals
    // gaps between tiers that a single projected silhouette cannot reproduce.
    private static final double OVERHEAD_START = .43, OVERHEAD_END = .83, OVERHEAD_GAIN = .82;
    // A reflected batch can survive up to 2.5 m of travel and a 1.2% focal change.
    private static final double TRAVEL = 2.5, ZOOM = 1.013;

    // The extra row on either side of the horizon keeps leaders and thin
    // boughs aligned when looking up at the crest from the water.
    private static final int[] PITCHES = {14, 35, 70};
    public static final int AZIMUTHS = 16, ELEVATIONS = PITCHES.length * 2 + 1, ATLAS_COLUMNS = 2;
    // A single extra column holds the two views along the trunk of each tree.
    public static final int POLE_COLUMN = ATLAS_COLUMNS * AZIMUTHS;
    public static final double CAPTURE_WIDTH = 14, CAPTURE_HEIGHT = 21;
    // Constant UVs on individual needle triangles, outside the projected bough.
    public static final float NEEDLE_U = 1f / 64, NEEDLE_V = 29f / 64;
    // Radius in model metres. Enclose both of the outer rows and the polar
    // views when rolled to any bearing, with room for texture filtering.
    final double polarRadius;
    static final FirCrown[] FORMS = values();
    final double width, crownBase, taper, droop, asymmetry;
    final int pigment;
    public final String model;
    // UV silhouette enclosing the directional views, including a filtering gutter.
    private final double foot, footWidth, shoulder, shoulderWidth, peak;

    FirCrown(double width, double crownBase, double taper, double droop, double asymmetry, int pigment, String model,
             double foot, double footWidth, double shoulder, double shoulderWidth, double peak, double polarRadius) {
        this.width = width;
        this.crownBase = crownBase;
        this.taper = taper;
        this.droop = droop;
        this.asymmetry = asymmetry;
        this.pigment = pigment;
        this.model = model;
        this.foot = foot;
        this.footWidth = footWidth;
        this.shoulder = shoulder;
        this.shoulderWidth = shoulderWidth;
        this.peak = peak;
        this.polarRadius = polarRadius;
    }

    /** Append the same grounded prototype for the branch renderer and the atlas bake. */
    public void appendTo(SceneryMesh mesh, CedarModels models) {
        int start = mesh.count();
        models.append(mesh, model);
        mesh.extendFirBase(start, SceneryMesh.p(0, 0, 0), 16);
    }

    static FirCrown at(SceneryMesh.Point root) {
        int h = Math.round(root.x() * 13) * 73856093 ^ Math.round(root.z() * 17) * 19349663;
        h ^= h >>> 16;
        if (root.x() < 114 && NorthShore.contains(root.x(), root.z()) && root.z() > -239 && (h & 7) < 5)
            return OPEN_PINE;
        if (root.x() > 190 && NorthShore.contains(root.x(), root.z()) && (h & 7) != 7)
            return (h & 1) == 0 ? SLENDER : BROAD;
        return FORMS[h & 3];
    }

    // Match the standing width and lean applied to both meshes and cards in transformSurface.
    static double stand(SceneryMesh.Point root) {
        return .5 + .5 * Math.sin(.012 * root.x() + .016 * root.z() + .7 * Math.sin(.027 * root.z()));
    }

    static double spread(double stand, double c) {
        return .78 + .27 * stand + .17 * c * c;
    }

    static double leanX(double stand, double c) {
        return .048 * c + .018 * stand;
    }

    static double leanZ(double stand, double s) {
        return .040 * s - .015 * stand;
    }

    // Each form has the same leader height. The stand width and lean are applied after yaw.
    static SceneryMesh.Point leader(SceneryMesh.Point root, double scale, double c, double s, double stand, double width) {
        return SceneryMesh.p(root.x() + scale * (width * (.12 * c + .11 * s) + 16 * leanX(stand, c)),
                root.y() + 16 * scale,
                root.z() + scale * (width * (.12 * s - .11 * c) + 16 * leanZ(stand, s)));
    }

    /** Signed pitch in radians for one row of the crown atlas, excluding the polar column. */
    public static double elevation(int row) {
        int offset = row - PITCHES.length;
        return offset == 0 ? 0 : Math.copySign(Math.toRadians(PITCHES[Math.abs(offset) - 1]), offset);
    }

    static double overheadGain(boolean reflected, float branchScale) {
        return !reflected && branchScale > 1 ? OVERHEAD_GAIN : 0;
    }

    static double meshRange(double height, double focal, double overhead) {
        return height * focal * (1 + overhead) * ZOOM / CARD_HEIGHT + TRAVEL;
    }

    static boolean needsMesh(double heightTimesFocal, double distance, double eyeAbove, double overhead) {
        double size = heightTimesFocal * ZOOM;
        double required = CARD_HEIGHT * (distance - TRAVEL);
        if (size >= required) return true;
        if (size * (1 + overhead) < required) return false;
        // Bound both the projected height and the steepest view reachable
        // before the next batch rebuild. Only the transition needs this test.
        double slope = (eyeAbove + TRAVEL) / (distance - TRAVEL);
        double t = Math.clamp((slope - OVERHEAD_START) / (OVERHEAD_END - OVERHEAD_START), 0., 1.);
        return size * (1 + overhead * t * t * (3 - 2 * t)) >= required;
    }

    static boolean needsCard(double heightTimesFocal, double distance) {
        // Overhead views only extend mesh reach, so the level view is conservative.
        return heightTimesFocal <= MESH_HEIGHT * ZOOM * (distance + TRAVEL);
    }

    public static String shaderConstants() {
        StringBuilder shape = new StringBuilder("fn firCardProfile(uv:vec2f,form:f32)->vec3f {\n");
        for (FirCrown f : FORMS) {
            if (f.ordinal() < FORMS.length - 1) shape.append("if(form<").append(f.ordinal() + .5).append("){");
            shape.append("let low=uv.y<.2;return vec3f(.5+sign(uv.x-.5)*select(")
                    .append(f.shoulderWidth).append(',').append(f.footWidth).append(",low),select(select(")
                    .append(f.shoulder).append(',').append(f.foot).append(",low),").append(f.peak)
                    .append(",uv.x==.5),").append(f.polarRadius).append(");");
            if (f.ordinal() < FORMS.length - 1) shape.append('}');
        }
        shape.append("}\nconst FIR_PITCH=vec3f(");
        for (int i = 1; i <= PITCHES.length; i++) {
            if (i > 1) shape.append(',');
            shape.append(Math.round(elevation(PITCHES.length + i) * 1e7)).append("e-7");
        }
        return shape.append(");\n").toString() + "const FIR_ANGLES=" + AZIMUTHS + ".;\n"
                + "const FIR_FADE_START=" + CARD_FADE_START + ";\n"
                + "const FIR_BLEND=vec2f(" + CARD_HEIGHT + ".," + MESH_HEIGHT + ".);\n"
                + "const FIR_OVERHEAD=vec3f(" + OVERHEAD_START + "," + OVERHEAD_END + "," + OVERHEAD_GAIN + ");\n"
                + "const FIR_FRAME=vec2f(" + CAPTURE_WIDTH + "," + CAPTURE_HEIGHT + ");\n"
                + "const FIR_TILE=vec2f(1./" + (POLE_COLUMN + 1) + ".,1./"
                + ((FORMS.length + ATLAS_COLUMNS - 1) / ATLAS_COLUMNS * ELEVATIONS) + ".);\n"
                + "const FIR_COLUMNS=" + ATLAS_COLUMNS + ".;\nconst FIR_ROWS=" + ELEVATIONS + ".;\n";
    }

    void billboard(SceneryMesh mesh) {
        double[] u = {.5 - footWidth, .5 + footWidth, .5 + shoulderWidth, .5, .5 - shoulderWidth};
        double[] v = {foot, foot, shoulder, peak, shoulder};
        var normal = SceneryMesh.p(0, 0, 1);
        for (int k = 1; k + 1 < u.length; k++) {
            for (int point : new int[]{0, k, k + 1}) {
                mesh.vertex(SceneryMesh.p(CAPTURE_WIDTH * (u[point] - .5), 8 + CAPTURE_HEIGHT * (v[point] - .5), 0),
                        normal, u[point], v[point], 30, SceneryMesh.WHITE);
            }
        }
    }

}
