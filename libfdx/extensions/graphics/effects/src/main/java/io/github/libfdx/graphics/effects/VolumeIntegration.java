package io.github.libfdx.graphics.effects;

/**
 * WGSL building blocks for front-to-back integration of clouds, fog and local participating media.
 * The application supplies rays, the distance to the opaque surface, density and lighting,
 * including any shadow lookups. These functions require no texture or uniform bindings.
 * <p>
 * Intervals are in ray parameter units. Use unit directions and a metric limit, or a segment
 * vector and limit 1. A nonpositive span is empty. For a layer, project position and direction
 * onto its unit normal. Pass positive extent, near scale and slice count to the logarithmic
 * spacing functions. Depth is relative to the ray entry, so successive segments use the same grid.
 * <p>
 * An accumulated sample stores premultiplied linear in-scatter in RGB and <em>transmittance</em>
 * in A. Begin with {@code vec4f(0.,0.,0.,1.)}. Integrate in increasing distance order with
 * nonnegative optical thickness (extinction times step length) and the local source radiance.
 * Composite the result over the background with {@code volume.rgb + volume.a * background}.
 * Interpolate cumulative samples within one slice using {@code fdxVolumeFraction}.
 */
public final class VolumeIntegration {
    public static final String WGSL = """
            fn fdxLayerInterval(position:f32,direction:f32,low:f32,high:f32,limit:f32)->vec2f {
                if(abs(direction)<.000001){
                    return select(vec2f(0.),vec2f(0.,limit),position>=low && position<=high);
                }
                let a=(low-position)/direction;
                let b=(high-position)/direction;
                return clamp(vec2f(min(a,b),max(a,b)),vec2f(0.),vec2f(limit));
            }

            fn fdxBoxInterval(origin:vec3f,direction:vec3f,low:vec3f,high:vec3f,limit:f32)->vec2f {
                let parallel=direction==vec3f(0.);
                if(any(parallel & ((origin<low) | (origin>high)))){return vec2f(0.);}
                let safe=select(direction,vec3f(1.),parallel);
                let a=(low-origin)/safe;
                let b=(high-origin)/safe;
                let lo=select(min(a,b),vec3f(0.),parallel);
                let hi=select(max(a,b),vec3f(limit),parallel);
                return vec2f(max(0.,max(lo.x,max(lo.y,lo.z))),min(limit,min(hi.x,min(hi.y,hi.z))));
            }

            fn fdxVolumeSpacing(span:f32,scale:f32,count:f32)->vec2f {
                return vec2f(scale,log2(1.+span/scale)/count);
            }

            fn fdxVolumeDepth(spacing:vec2f,index:f32)->f32 {
                return spacing.x*(exp2(index*spacing.y)-1.);
            }

            fn fdxVolumeIndex(spacing:vec2f,depth:f32)->f32 {
                return log2(1.+depth/spacing.x)/spacing.y;
            }

            fn fdxVolumeOpacity(opticalDepth:f32)->f32 {
                return 1.-exp(-opticalDepth);
            }

            fn fdxVolumeStep(front:vec4f,opticalDepth:f32,radiance:vec3f)->vec4f {
                let alpha=fdxVolumeOpacity(opticalDepth);
                return vec4f(front.rgb+front.a*alpha*radiance,front.a*(1.-alpha));
            }

            fn fdxVolumeOver(front:vec4f,back:vec4f)->vec4f {
                return vec4f(front.rgb+front.a*back.rgb,front.a*back.a);
            }

            fn fdxVolumeFraction(a:vec4f,b:vec4f,fraction:f32)->vec4f {
                let f=clamp(fraction,0.,1.);
                let ratio=clamp(b.a/max(.00001,a.a),.00001,1.);
                // The transparent limit avoids cancellation at the top of a thin layer.
                var weight=f;
                if(ratio<.995){weight=(1.-pow(ratio,f))/(1.-ratio);}
                return mix(a,b,weight);
            }
            """;

    private VolumeIntegration() {
    }

}
