package io.github.libfdx.samples.cedarinlet.world;

/** Crown shapes shared by the instanced branch mesh and its directional captures. */
public enum FirCrown {
    SLENDER(.85, .15, .88, -.34, .15, 0xa0b2a9, "fir-slender", .10, .29, .49, .29, .94),
    BROAD(1.21, .087, .683, -.163, .129, 0xc0ca98, "fir-broad", 0., .42, .47, .42, .98),
    OPEN_PINE(1.24, .388, .365, .126, .18, 0xe1e7a9, "open-pine", .10, .33, .74, .56, 1.12),
    WIND_PRUNED(1.055, .262, .63, -.135, .45, 0xacc697, "fir-wind-pruned", .10, .26, .48, .56, 1.02);

    // Height in projected pixels. The atlas has 40 views per species, so it can
    // take over before a distant mesh turns into mostly subpixel twigs.
    static final float CARD_FADE_START = 1.6f;
    static final int CARD_HEIGHT = 190, MESH_HEIGHT = 320;

    public static final int AZIMUTHS = 8, ELEVATIONS = 5, ATLAS_COLUMNS = 2;
    public static final double CAPTURE_WIDTH = 14, CAPTURE_HEIGHT = 21;
    static final FirCrown[] FORMS = values();
    final double width, crownBase, taper, droop, asymmetry;
    final int pigment;
    public final String model;
    // UV silhouette enclosing the eight azimuths and five elevations, including a filtering gutter.
    private final double foot, footWidth, shoulder, shoulderWidth, peak;

    FirCrown(double width, double crownBase, double taper, double droop, double asymmetry, int pigment, String model,
             double foot, double footWidth, double shoulder, double shoulderWidth, double peak) {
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

    // Each form has the same leader height. The stand width and lean are applied after yaw.
    static SceneryMesh.Point leader(SceneryMesh.Point root, double scale, double c, double s, double stand, double width) {
        return SceneryMesh.p(root.x() + scale * (width * (.12 * c + .11 * s) + 16 * (.048 * c + .018 * stand)),
                root.y() + 16 * scale,
                root.z() + scale * (width * (.12 * s - .11 * c) + 16 * (.040 * s - .015 * stand)));
    }

    public static String shaderConstants() {
        StringBuilder shape = new StringBuilder("fn firCardUv(uv:vec2f,form:f32)->vec2f {\n");
        for (FirCrown f : FORMS) {
            if (f.ordinal() < FORMS.length - 1) shape.append("if(form<").append(f.ordinal() + .5).append("){");
            shape.append("let low=uv.y<.2;return vec2f(.5+sign(uv.x-.5)*select(")
                    .append(f.shoulderWidth).append(',').append(f.footWidth).append(",low),select(select(")
                    .append(f.shoulder).append(',').append(f.foot).append(",low),").append(f.peak).append(",uv.x==.5));");
            if (f.ordinal() < FORMS.length - 1) shape.append('}');
        }
        return shape.append("}\n").toString() + "const FIR_ANGLES=" + AZIMUTHS + ".;\n"
                + "const FIR_FADE_START=" + CARD_FADE_START + ";\n"
                + "const FIR_BLEND=vec2f(" + CARD_HEIGHT + ".," + MESH_HEIGHT + ".);\n"
                + "const FIR_FRAME=vec2f(" + CAPTURE_WIDTH + "," + CAPTURE_HEIGHT + ");\n"
                + "const FIR_TILE=vec2f(1./" + (ATLAS_COLUMNS * AZIMUTHS) + ".,1./"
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
