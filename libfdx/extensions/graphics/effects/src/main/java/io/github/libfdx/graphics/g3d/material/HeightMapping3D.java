package io.github.libfdx.graphics.g3d.material;

/**
 * Optional WGSL for parallax on a height-mapped material. The host owns the height sampler,
 * texture scale, grazing fade and silhouette treatment. No particular vertex format or UV
 * orientation is required.
 * <p>
 * Compute world position and UV derivatives before non-uniform flow. Call {@code fdxHeightRay}
 * with the unit direction to the eye, the unit geometric normal, both world derivatives, both
 * UV derivatives, full relief depth in world units, a positive minimum cosine, and a positive
 * screen travel limit in pixels. A degenerate face or back face gives zero travel.
 * <p>
 * Start {@code fdxHeightSearch} with pixel travel, a positive integer step count, a nonnegative
 * refinement count and the subpixel bracket tolerance. While {@code !search.done}, sample the
 * normalized height at {@code uv + ray.uv * search.t} and replace the state with
 * {@code fdxHeightStep(search, height)}. Allow at most steps + refinements + 2 iterations.
 * The final signed fraction runs from -0.5 to +0.5, with zero on the source mesh.
 * Use the same fraction for world and texture offsets. Use explicit texture gradients or LOD
 * inside the loop. This permits one texture sampling site even with layered materials.
 */
public final class HeightMapping3D {
    public static final String WGSL = """
            struct FdxHeightRay {
                world: vec3f,
                screen: vec2f,
                uv: vec2f,
            };

            fn fdxHeightRay(eye:vec3f,normal:vec3f,px:vec3f,py:vec3f,dx:vec2f,dy:vec2f,
                    depth:f32,minCosine:f32,maxPixels:f32)->FdxHeightRay {
                var ray:FdxHeightRay;
                let incidence=dot(eye,normal);
                if(incidence<=0. || depth<=0.){return ray;}
                let face=cross(px,py);
                let area2=dot(face,face);
                if(area2<=0.){return ray;}
                let tangent=(eye-normal*incidence)*(depth/max(minCosine,incidence));
                let inverse=face/max(1e-20,area2);
                let pixels=vec2f(dot(cross(tangent,py),inverse),dot(cross(px,tangent),inverse));
                let limit=min(1.,maxPixels/max(1.,length(pixels)));
                ray.screen=pixels*limit;
                ray.world=tangent*limit;
                ray.uv=dx*ray.screen.x+dy*ray.screen.y;
                return ray;
            }

            struct FdxHeightSearch {
                t:f32,
                stride:f32,
                pixels:f32,
                tolerance:f32,
                upper:f32,
                lower:f32,
                upperError:f32,
                lowerError:f32,
                refinements:i32,
                bracketed:bool,
                done:bool,
            };

            fn fdxHeightSearch(pixels:f32,steps:f32,refinements:i32,tolerance:f32)->FdxHeightSearch {
                return FdxHeightSearch(.5,1./steps,pixels,tolerance,.5,.5,0.,0.,refinements,false,false);
            }

            fn fdxHeightStep(state:FdxHeightSearch,height:f32)->FdxHeightSearch {
                var s=state;
                let error=s.t+.5-height;
                if(error>0.){
                    s.upper=s.t;
                    s.upperError=error;
                }else{
                    s.lower=s.t;
                    s.lowerError=error;
                    s.bracketed=true;
                }
                if(!s.bracketed){
                    s.t=max(-.5,s.t-s.stride);
                }else if(s.refinements<=0 || (s.upper-s.lower)*s.pixels<s.tolerance || s.upper==s.lower){
                    let weight=clamp(s.upperError/max(.00001,s.upperError-s.lowerError),0.,1.);
                    s.t=mix(s.upper,s.lower,weight);
                    s.done=true;
                }else{
                    s.t=.5*(s.upper+s.lower);
                    s.refinements--;
                }
                return s;
            }
            """;

    private HeightMapping3D() {
    }

}
