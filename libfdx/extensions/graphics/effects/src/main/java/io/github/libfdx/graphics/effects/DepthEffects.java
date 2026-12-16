package io.github.libfdx.graphics.effects;

/**
 * Independent WGSL functions for full-screen passes. Include only the required source in a shader.
 * The caller binds the input textures and samplers, supplies UVs in their texture origin, and
 * renders into a separate attachment. No scene bindings, depth-buffer convention or pass ordering
 * are assumed. Use linear RGB and unmodified numeric channels.
 */
public final class DepthEffects {
    /**
     * Contact shading from linear distance in the alpha channel. Sample at texel centres.
     * The distance in metres is {@code -alpha * distanceScale}. Use +1 for negative distances
     * in an HDR target, or a negative scale for positive distance encodings. Nonpositive decoded
     * distances mask pixels from receiving or casting shadows (e.g. sky or transparent objects).
     * Supply perspective focal length in pixels, radius in metres, ascending fade intervals in
     * metres for depth discontinuities and view distance, nonnegative gain and a cap in [0,1].
     * The kernel interpolates visibility at integer offsets within 24 pixels to avoid depth bleed.
     * {@code fdxContactOcclusion} returns shaded RGB. The caller chooses output alpha.
     */
    public static final String CONTACT_WGSL = """
            struct FdxContactSettings {
                distanceScale:f32,
                radius:f32,
                depthFade:vec2f,
                viewFade:vec2f,
                strength:f32,
                limit:f32,
            };

            // Opposing samples cancel a planar slope. Near the edge an unavailable
            // pair collapses to the centre instead of sampling a wrapped coordinate.
            fn fdxContactCross(image:texture_2d<f32>,state:sampler,settings:FdxContactSettings,
                    uv:vec2f,offset:vec2f,pixel:vec2f,limit:vec2f,z:f32,extent:f32)->f32 {
                let a=select(vec2f(0.),offset,all(offset<=limit))*pixel;
                let b=select(vec2f(0.),vec2f(-offset.y,offset.x),all(offset.yx<=limit))*pixel;
                let depth=settings.distanceScale*vec4f(textureSampleLevel(image,state,uv+a,0.).a,
                                textureSampleLevel(image,state,uv+b,0.).a,
                                textureSampleLevel(image,state,uv-a,0.).a,
                                textureSampleLevel(image,state,uv-b,0.).a);
                let step=depth+z;
                let weight=1.-smoothstep(vec2f(settings.depthFade.x),vec2f(settings.depthFade.y),max(abs(step.xy),abs(step.zw)));
                // Elevation sine distinguishes steep slopes even beyond 45 degrees.
                let slope=step*inverseSqrt(vec4f(max(.000036,extent*extent))+step*step);
                // A smooth plane can alternate between two half-float depth codes.
                let rounding=vec2f(.00105*z);
                let crease=smoothstep(rounding,2.*rounding+.13*extent,step.xy+step.zw);
                let valid=max(depth.xy,depth.zw)<vec2f(0.);
                let occ=weight*crease*max(vec2f(0.),slope.xy+slope.zw-.081);
                return dot(select(vec2f(0.),occ,valid),vec2f(1.));
            }

            fn fdxContactOcclusion(image:texture_2d<f32>,state:sampler,uv:vec2f,
                    focalPixels:f32,settings:FdxContactSettings)->vec3f {
                let size=vec2f(textureDimensions(image,0));
                let center=textureSampleLevel(image,state,uv,0.);
                let z=-center.a*settings.distanceScale;
                if(z<=0. || z>settings.viewFade.y){return center.rgb;}
                let pixel=1./size;
                let limit=min(uv,1.-uv)*size;
                let pitch=z/max(1.,focalPixels);
                let radius=clamp(settings.radius/pitch,2.,24.);
                var horizon=0.;
                // Interpolate visibility between neighbouring pixel offsets. Filtering
                // the depth itself produces a phantom ridge at the edge of a masked area.
                for(var i=0;i<2;i++){
                    let axis=vec2f(1.,f32(i));
                    let stride=select(1.,1.414214,i==1);
                    let span=max(1.,radius*select(.62,1.,i==1)/stride);
                    let lo=floor(span);
                    let near=fdxContactCross(image,state,settings,uv,axis*lo,pixel,limit,z,pitch*stride*lo);
                    let far=fdxContactCross(image,state,settings,uv,axis*(lo+1.),pixel,limit,z,pitch*stride*(lo+1.));
                    let adjacent=fdxContactCross(image,state,settings,uv,axis,pixel,limit,z,pitch*stride);
                    horizon+=.62*mix(near,far,fract(span))+.38*adjacent;
                }
                let occlusion=clamp(settings.strength*horizon,0.,settings.limit)*(1.-smoothstep(settings.viewFade.x,settings.viewFade.y,z));
                return center.rgb*(1.-occlusion);
            }
            """;

    /**
     * Encode a bounded parallax field and resolve it against a color texture of the same size
     * and orientation. Use a positive pixel span in both calls. Travel is the signed full
     * tangent-plane excursion in texture pixels, with the original surface at height 0.5.
     * Supply a normalized height and a positive depth code in [1/255,1]. Zero depth marks
     * uncovered pixels. Set tolerance in the same encoded depth units (linear or logarithmic).
     * The field fits an RGBA8 UNORM texture. The resolve preserves the centre alpha and falls
     * back to the original color when the ray leaves the screen, crosses a depth edge or hits
     * an uncovered pixel. Samples are at mip zero. Use clamp-to-edge for filtered inputs.
     */
    public static final String DISPLACEMENT_WGSL = """
            fn fdxDisplacementField(travelPixels:vec2f,span:f32,height:f32,depthCode:f32)->vec4f {
                let encoded=travelPixels*(120./max(span,length(travelPixels)));
                return vec4f((encoded+128.)/255.,height,depthCode);
            }

            fn fdxResolveDisplacement(colorMap:texture_2d<f32>,colorState:sampler,
                    fieldMap:texture_2d<f32>,fieldState:sampler,uv0:vec2f,span:f32,tolerance:f32)->vec4f {
                let original=textureSampleLevel(colorMap,colorState,uv0,0.);
                let field=textureSampleLevel(fieldMap,fieldState,uv0,0.);
                if(field.a==0.){return original;}
                let pixels=(field.rg*255.-128.)*(span/120.);
                let direction=pixels/vec2f(textureDimensions(colorMap,0));
                let count=clamp(ceil(length(pixels)*.55),2.,9.);
                let stride=1./count;var t=.5;
                var previous=0.;var last=t;
                for(var i=0;i<10;i++){
                    let uv=uv0-direction*t;
                    if(any(uv<vec2f(0.)) || any(uv>vec2f(1.))){return original;}
                    let candidate=textureSampleLevel(fieldMap,fieldState,uv,0.);
                    // Reject a disocclusion before fetching color on the opposite side of the edge.
                    if(candidate.a<=0. || abs(candidate.a-field.a)>tolerance){return original;}
                    var error=t+.5-candidate.b;
                    if(error<=0. || i==i32(count)){
                        if(i>0 && length(pixels)*stride>.7){
                            for(var j=0;j<3;j++){
                                let mid=.5*(last+t);
                                let sample=textureSampleLevel(fieldMap,fieldState,uv0-direction*mid,0.);
                                if(sample.a<=0. || abs(sample.a-field.a)>tolerance){return original;}
                                let e=mid+.5-sample.b;
                                if(e>0.){last=mid;previous=e;}else{t=mid;error=e;}
                            }
                        }
                        let hit=mix(last,t,clamp(previous/max(.00001,previous-error),0.,1.));
                        let source=uv0-direction*hit;
                        let displaced=textureSampleLevel(colorMap,colorState,source,0.);
                        return vec4f(displaced.rgb,original.a);
                    }
                    previous=error;last=t;t-=stride;
                }
                return original;
            }
            """;

    private DepthEffects() {
    }

}
