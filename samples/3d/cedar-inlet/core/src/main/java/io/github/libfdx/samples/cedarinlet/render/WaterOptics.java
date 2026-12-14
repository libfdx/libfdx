package io.github.libfdx.samples.cedarinlet.render;

/** The current view and reprojected distant shore share the same waterline and in-scattering. */
final class WaterOptics {
    private WaterOptics() {
    }

    static final String WGSL = """
            fn valueHash(p:vec2f)->f32 {
                let h=fract(vec3f(p.xyx)*vec3f(.1031,.1030,.0973));
                let q=h+dot(h,h.yzx+33.33);
                return fract((q.x+q.y)*q.z);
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
