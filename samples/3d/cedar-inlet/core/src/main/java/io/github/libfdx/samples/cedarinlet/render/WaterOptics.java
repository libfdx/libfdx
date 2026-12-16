package io.github.libfdx.samples.cedarinlet.render;

/** The current view and reprojected distant shore share the same waterline and in-scattering. */
final class WaterOptics {
    private WaterOptics() {
    }

    static final String WGSL = """
            // Both neighbours must get the same value at a shared lattice corner.
            // Different rounding of (cell+1)*k in a float hash cut the foam into strips.
            fn cellHash(p:vec2f)->u32 {
                let key=vec2u(vec2i(p));
                var h=(key.x*0x9e3779b9u)^(key.y*0x85ebca6bu)^0xd1b54a35u;
                h=(h^(h>>16u))*0x7feb352du;
                h=(h^(h>>15u))*0x846ca68bu;
                return h^(h>>16u);
            }
            fn valueHash(p:vec2f)->f32 {
                return f32(cellHash(p)>>8u)*(1./16777216.);
            }
            fn valueNoise(p:vec2f)->f32 {
                let cell=floor(p);let f=fract(p);let u=f*f*(3.-2.*f);
                return mix(mix(valueHash(cell),valueHash(cell+vec2f(1.,0.)),u.x),
                           mix(valueHash(cell+vec2f(0.,1.)),valueHash(cell+vec2f(1.)),u.x),u.y);
            }
            // Refract the direction to the sun through the mean surface. Light arriving along
            // the same underwater column drives both the suspended scatter and the bed.
            fn refractedSun(xz:vec2f)->vec3f {
                let s=xz*.7502;
                return vec3f(s.x,sqrt(1.-dot(s,s)),s.y);
            }
            fn lightColumn(p:vec3f,s:vec3f)->vec2f {
                return p.xz-s.xz*(p.y/s.y);
            }
            fn waterScatter(ray:vec3f,range:f32,eyeTime:vec4f,sun:vec3f,sky:vec3f,light:vec3f,shafts:bool)->vec3f {
                let eye=eyeTime.xyz;
                let depth=max(0.,-eye.y);
                let facing=clamp(dot(ray,sun),0.,1.);
                let daylight=sky*vec3f(.007,.147,.198);
                let forward=vec3f(.018,.054,.053)*light/4.;
                var scatter=daylight*(1.+.63*ray.y)+forward*(.34+1.8*pow(facing,6.));
                if(shafts && facing>.02){
                    // Two samples along the view ray soften the projected moving bands at distance.
                    let p=lightColumn(eye,sun);
                    let d=lightColumn(ray,sun)*min(range,12.);
                    let t=eyeTime.w;
                    let a=valueNoise((p+.22*d)*vec2f(1.1,.52)+vec2f(.14*t,0.));
                    let b=valueNoise((p+.65*d)*vec2f(.61,1.72)-vec2f(.18*t,.1*t));
                    scatter+=forward*(a*.73+b-.77)*facing*facing*3.2;
                }
                return max(scatter,vec3f(0.))*exp(-depth*vec3f(.23,.088,.065));
            }
            // While a wave crosses the near plane, the downward rays enter water first.
            fn waterlineBlend(ray:vec3f,depth:f32)->f32 {
                let split=depth-ray.y*(2.4*depth*(1.-depth));
                return smoothstep(.07,.93,split);
            }
            """;
}
