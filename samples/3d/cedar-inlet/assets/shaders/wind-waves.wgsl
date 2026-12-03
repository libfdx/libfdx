// x is exposure to the open basin, yz its spatial gradient at the edge of the cove.
fn fetchExposure(p:vec2f)->vec3f {
    let uv=p/COVE_EXTENT;
    let u=min(1.,dot(uv,uv));
    return vec3f(mix(LEE_SWELL,1.,u*u*(3.-2.*u)),(1.-LEE_SWELL)*12.*u*(1.-u)*uv/COVE_EXTENT);
}

struct WindSurface { height:f32, slope:vec2f, velocity:f32, variance:f32 };

// The mesh supplies its pitch; the fragment stage supplies the projected pixel axes.
// Filter the crest's second harmonic independently so its sharper edge cannot alias at a distance.
fn windSurface(p:vec2f,t:f32,fetch:vec3f,spacing:f32,dx:vec2f,dy:vec2f)->WindSurface {
    var wave:WindSurface;
    for(var i=0;i<WAVE_COUNT;i++){
        let band=WAVE_BANDS[i];
        let g=WAVE_GROUPS[i];
        let group=dot(g.xy,p)-g.z*t+g.w;
        let sg=sin(group);let cg=cos(group);
        let amplitude=band.z*(GROUP_MEAN+GROUP_CONTRAST*sg);
        let bend=CREST_BEND*sg;
        let k=band.xy-bend*g.xy;
        let span=max(spacing*length(k),max(abs(dot(k,dx)),abs(dot(k,dy))));
        let retained=1.-smoothstep(.70,3.0,span);
        let harmonic=1.-smoothstep(.70,3.0,2.*span);
        if(retained>0.){
            let phase=dot(band.xy,p)-band.w*t+f32(i)*(2.40+.47*f32(i))+CREST_BEND*cg;
            let s=sin(phase);
            let shape=retained*s+CREST_SHAPE*harmonic*(s*s-.5);
            let derivative=amplitude*cos(phase)*(retained+2.*CREST_SHAPE*harmonic*s);
            let envelopeSlope=band.z*GROUP_CONTRAST*cg*shape;
            wave.height+=amplitude*shape;
            wave.slope+=derivative*k+envelopeSlope*g.xy;
            wave.velocity-=derivative*(band.w-bend*g.z)+envelopeSlope*g.z;
        }
        wave.variance+=.5*amplitude*amplitude*dot(k,k)*((1.-retained*retained)+CREST_SHAPE*CREST_SHAPE*(1.-harmonic*harmonic));
    }
    wave.slope=wave.slope*fetch.x+wave.height*fetch.yz;
    wave.height*=fetch.x;
    wave.velocity*=fetch.x;
    wave.variance*=fetch.x*fetch.x;
    return wave;
}
