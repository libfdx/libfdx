package io.github.libfdx.graphics.g3d.impostor;

import java.util.Objects;

/**
 * Immutable directions and addressing for paired albedo/coverage and object-normal/depth atlases.
 * Y is up. Azimuth turns from +Z toward +X. Elevation is signed radians above the horizon.
 * The last tile column holds a single bottom and top capture per model, so crossing the pole
 * does not switch between unrelated silhouettes. The layout is independent of texture ownership,
 * tile resolution, world position and the mesh used to display it.
 */
public final class ImpostorAtlas {
    /** Capture order and tile address for offline renderers. Rows start at the top of the image. */
    public record Capture(int column, int row, double azimuth, double elevation) {
    }

    private final int models, groups, azimuths, elevations, columns, rows, captures;
    private final double[] pitches;
    private final double poleEnd;

    /**
     * @param models number of distinct meshes
     * @param modelsPerRow model groups before wrapping
     * @param azimuths number of equally spaced azimuths
     * @param poleEnd positive pitch where the polar view takes over entirely, at most pi/2
     * @param positivePitches increasing positive elevations below poleEnd, mirrored below the horizon
     */
    public ImpostorAtlas(int models, int modelsPerRow, int azimuths, double poleEnd, double... positivePitches) {
        if (models < 1 || modelsPerRow < 1 || modelsPerRow > models || azimuths < 1
                || positivePitches.length == 0 || !(poleEnd > 0 && poleEnd <= Math.PI / 2)) {
            throw new IllegalArgumentException("Invalid atlas dimensions or pole transition");
        }
        pitches = positivePitches.clone();
        double previous = 0;
        for (double pitch : pitches) {
            if (!(pitch > previous && pitch < poleEnd) || (float) pitch == (float) previous
                    || (float) pitch == (float) poleEnd) {
                throw new IllegalArgumentException("Expected distinct pitches between the horizon and pole transition");
            }
            previous = pitch;
        }
        this.models = models;
        this.poleEnd = poleEnd;
        this.azimuths = azimuths;
        groups = modelsPerRow;
        elevations = Math.addExact(Math.multiplyExact(2, pitches.length), 1);
        columns = Math.addExact(Math.multiplyExact(groups, azimuths), 1);
        rows = Math.max(Math.multiplyExact(2, models), Math.multiplyExact(1 + (models - 1) / groups, elevations));
        captures = Math.addExact(Math.multiplyExact(elevations, azimuths), 2);
    }

    public int columns() {
        return columns;
    }

    public int rows() {
        return rows;
    }

    public int capturesPerModel() {
        return captures;
    }

    public int elevations() {
        return elevations;
    }

    public double elevation(int row) {
        int offset = Objects.checkIndex(row, elevations) - pitches.length;
        return offset == 0 ? 0 : Math.copySign(pitches[Math.abs(offset) - 1], offset);
    }

    public Capture capture(int model, int index) {
        Objects.checkIndex(model, models);
        Objects.checkIndex(index, captures);
        if (index >= captures - 2) {
            int pole = index - (captures - 2);
            return new Capture(columns - 1, 2 * model + pole, 0, pole == 0 ? -Math.PI / 2 : Math.PI / 2);
        }
        int angle = index % azimuths, row = index / azimuths;
        return new Capture(model % groups * azimuths + angle, model / groups * elevations + row,
                angle * 2 * Math.PI / azimuths, elevation(row));
    }

    /** Fractional row within a model, clamped to the last non-polar row at either end. */
    public double row(double elevation) {
        double position = 0, start = 0;
        for (double pitch : pitches) {
            position += Math.clamp((Math.abs(elevation) - start) / (pitch - start), 0., 1.);
            start = pitch;
        }
        return pitches.length + Math.copySign(position, elevation);
    }

    public double poleWeight(double elevation) {
        double start = pitches[pitches.length - 1];
        double t = Math.clamp((Math.abs(elevation) - start) / (poleEnd - start), 0., 1.);
        return t * t * (3 - 2 * t);
    }

    /**
     * WGSL helpers for this layout. Encode a view as model index times IMPOSTOR_ANGLES plus
     * fractional azimuth in [0, IMPOSTOR_ANGLES). Pass the signed pitch and optional dead zones
     * (each in [0,0.5)) to impostorViews. Supply bottom-up UVs for the current, adjacent and
     * polar frames to impostorFilter. A vertical offset of one selects the next row with the same
     * UV. Gradients are in single-tile UV units with a common LOD scale (one for unscaled).
     * Use sampleImpostorColor and sampleImpostorSurface with the same filter on both linear
     * UNORM maps. Reject uncovered fragments before dividing each value by coverage.
     */
    public String wgsl() {
        var s = new StringBuilder("const IMPOSTOR_ANGLES=").append(azimuths).append(".;\n")
                .append("const IMPOSTOR_GROUPS=").append(groups).append(".;\n")
                .append("const IMPOSTOR_ROWS=").append(elevations).append(".;\n")
                .append("const IMPOSTOR_TILE=vec2f(1./").append(columns).append(".,1./").append(rows).append(".);\n")
                .append("fn impostorPoleWeight(pitch:f32)->f32 {return smoothstep(")
                .append((float) pitches[pitches.length - 1]).append(',').append((float) poleEnd).append(",abs(pitch));}\n")
                .append("fn impostorRow(pitch:f32)->f32 {\n    let p=abs(pitch);var r=0.;\n");
        // Integrate complete pitch intervals in parallel for the common two to four rings.
        if (pitches.length >= 2 && pitches.length <= 4) {
            String vector = "vec" + pitches.length + "f";
            s.append("    let end=").append(vector).append('(');
            for (int i = 0; i < pitches.length; i++) {
                if (i > 0) s.append(',');
                s.append((float) pitches[i]);
            }
            s.append(");\n    let start=").append(vector).append("(0.,end.")
                    .append("xyz", 0, pitches.length - 1).append(");\n")
                    .append("    let weights=clamp((p-start)/(end-start),").append(vector).append("(0.),")
                    .append(vector).append("(1.));\n    r=dot(weights,").append(vector).append("(1.));\n");
        } else {
            float start = 0;
            for (double pitch : pitches) {
                float end = (float) pitch;
                s.append("    r+=clamp((p-").append(start).append("f)/(").append(end).append("f-")
                        .append(start).append("f),0.,1.);\n");
                start = end;
            }
        }
        return s.append("    return ").append(pitches.length).append(".+sign(pitch)*r;\n}\n")
                .append(SAMPLING)
                // Keep a distinct texture/sampler pair per call graph on combined-sampler targets.
                .append(READ.replace("sampleImpostor", "sampleImpostorColor"))
                .append(READ.replace("sampleImpostor", "sampleImpostorSurface")).toString();
    }

    private static final String SAMPLING = """
            struct ImpostorViews {
                first:vec2f, second:vec2f, pole:vec2f, weights:vec3f
            };
            struct ImpostorFilter {
                a:vec2f, b:vec2f, polar:vec2f, up:vec2f, gx:vec2f, gy:vec2f, weights:vec3f
            };
            fn impostorViews(encoded:f32,pitch:f32,dead:vec2f)->ImpostorViews {
                let index=floor(encoded);
                let model=floor(index/IMPOSTOR_ANGLES);
                let group=model*IMPOSTOR_ANGLES;
                let next=group+(index-group+1.)%IMPOSTOR_ANGLES;
                let inclination=impostorRow(pitch);
                let blend=clamp((fract(vec2f(encoded,inclination))-dead)/(1.-2.*dead),vec2f(0.),vec2f(1.));
                let row=min(IMPOSTOR_ROWS-1.,floor(inclination)+select(0.,1.,blend.y>=1.));
                let y=floor(model/IMPOSTOR_GROUPS)*IMPOSTOR_ROWS+row;
                let x=(model%IMPOSTOR_GROUPS)*IMPOSTOR_ANGLES;
                let polar=vec2f(IMPOSTOR_GROUPS*IMPOSTOR_ANGLES,2.*model+select(0.,1.,pitch>0.));
                let a=vec2f(x+select(index,next,blend.x>=1.)-group,y);
                return ImpostorViews(a,vec2f(x+next-group,y),polar,vec3f(blend,impostorPoleWeight(pitch)));
            }
            fn impostorSt(uv:vec2f,inset:f32)->vec2f {
                return clamp(vec2f(uv.x,1.-uv.y),vec2f(inset),vec2f(1.-inset));
            }
            fn impostorFilter(v:ImpostorViews,uv:vec2f,adjacent:vec2f,polar:vec2f,deltaY:f32,
                              dx:vec2f,dy:vec2f,lodScale:f32,inset:f32)->ImpostorFilter {
                let tile=IMPOSTOR_TILE;
                let vertical=(v.pole+impostorSt(polar,inset))*tile;
                let primary=(v.first+impostorSt(select(uv,adjacent,v.weights.x>=1.),inset))*tile;
                let a=select(primary,vertical,v.weights.z>=1.);
                let b=(v.second+impostorSt(adjacent,inset))*tile;
                let perView=tile*vec2f(1.,-1.)*lodScale;
                return ImpostorFilter(a,b,vertical,vec2f(0.,tile.y*deltaY),dx*perView,dy*perView,v.weights);
            }
            """;

    private static final String READ = """
            fn sampleImpostor(atlas:texture_2d<f32>,linearFilter:sampler,v:ImpostorFilter)->vec4f {
                let t=v.weights.x;
                let elevation=v.weights.y;
                let pole=v.weights.z;
                let blendAzimuth=t>0. && t<1. && pole<1.;
                var base=textureSampleGrad(atlas,linearFilter,v.a,v.gx,v.gy);
                if(blendAzimuth){base=mix(base,textureSampleGrad(atlas,linearFilter,v.b,v.gx,v.gy),t);}
                if(elevation>0. && elevation<1. && pole<1.){
                    var upper=textureSampleGrad(atlas,linearFilter,v.a+v.up,v.gx,v.gy);
                    if(blendAzimuth){upper=mix(upper,textureSampleGrad(atlas,linearFilter,v.b+v.up,v.gx,v.gy),t);}
                    base=mix(base,upper,elevation);
                }
                if(pole>0. && pole<1.){
                    let top=textureSampleGrad(atlas,linearFilter,v.polar,v.gx,v.gy);
                    base=mix(base,top,pole);
                }
                return base;
            }
            """;
}
