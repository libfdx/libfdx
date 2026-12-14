// x is exposure to the open basin, yz its spatial gradient at the edge of the cove.
fn fetchExposure(p:vec2f)->vec3f {
    let uv=p/COVE_EXTENT;
    let u=min(1.,dot(uv,uv));
    return vec3f(mix(LEE_SWELL,1.,u*u*(3.-2.*u)),(1.-LEE_SWELL)*12.*u*(1.-u)*uv/COVE_EXTENT);
}

struct WindSurface { height:f32, slope:vec2f, velocity:f32, variance:f32, surf:vec4f };

// The mesh supplies its pitch; the fragment stage supplies the projected pixel axes.
// Filter the crest's second harmonic independently so its sharper edge cannot alias at a distance.
fn openWater(p:vec2f,t:f32,fetch:vec3f,spacing:f32,dx:vec2f,dy:vec2f)->WindSurface {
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

// Same integer knots as LakeWaves.packet, so spray, buoyancy, swash and
// the rendered mesh agree regardless of frame rate. Return the phase and
// energy deviations followed by their derivatives with respect to u.
fn packetKnot(i:i32)->vec2f {
    var h=u32(i)*0x9e3779b9u+0x6d2b79f5u;
    h=(h^(h>>16u))*0x7feb352du;
    h=h^(h>>15u);
    return vec2f(f32(h&65535u),f32(h>>16u))*(2./65535.)-1.;
}

fn wavePacket(u:f32)->vec4f {
    let i=i32(floor(u));
    let f=fract(u);
    let a=packetKnot(i);
    let d=packetKnot(i+1)-a;
    return vec4f(a+d*(f*f*(3.-2.*f)),d*(6.*f*(1.-f)));
}

// Shore-normal distance, incoming phase and wave groups match BeachSurf on the CPU.
// The offshore spectrum dies out before reaching the strand, where sending
// unrelated waves through the run-up would leave detached pools on dry sand.
fn windSurface(p:vec2f,t:f32,fetch:vec3f,spacing:f32,dx:vec2f,dy:vec2f)->WindSurface {
    if(p.x<=-6. || p.x>=100. || p.y<=-219. || p.y>=-128.){
        return openWater(p,t,fetch,spacing,dx,dy);
    }
    let x=p.x;
    let bank=(x-38.)*.054;
    let d=p.y+184.+10.*cos(bank)-2.1*sin(.152*x)-.64*sin(.39*x);
    let weight=smoothstep(-6.,14.,x)*(1.-smoothstep(76.,100.,x))
        *smoothstep(-18.,-6.,d)*(1.-smoothstep(21.,40.,d));
    if(weight<=0.){return openWater(p,t,fetch,spacing,dx,dy);}
    let slopeD=vec2f(-.54*sin(bank)-.3192*cos(.152*x)-.2496*cos(.39*x),1.);
    let lobes=vec3f(.178,.39,.81)*x+vec3f(-.31,.43,-.54)*t;
    let scallop=1.69*x+1.22*t;
    let packet=wavePacket(.161*t+.009*x);
    let a=SURF_FREQUENCY*t+1.24*packet.x+dot(sin(lobes),vec3f(.49,.26,.11))+.065*sin(scallop);
    let speed=SURF_FREQUENCY+1.24*.161*packet.z+dot(cos(lobes),vec3f(-.1519,.1118,-.0594))+.0793*cos(scallop);
    let slopeA=vec2f(dot(cos(lobes),vec3f(.08722,.1014,.0891))+.10985*cos(scallop)+1.24*.009*packet.z,0.);
    let group=vec2f(.23*x-.46*t,.56*x+.37*t);
    let strength=.80+.19*packet.y+.16*sin(group.x)+.09*cos(group.y);
    let energyX=.19*.009*packet.w+.0368*cos(group.x)-.0504*sin(group.y);
    let energyT=.19*.161*packet.w-.0736*cos(group.x)-.0333*sin(group.y);
    let phase=a+.417*d+1.04*atan(.28*d);
    let slopeP=slopeA+slopeD*(.417+.2912/(1.+.0784*d*d));
    let s=sin(phase);let c=cos(phase);
    let breaker=1.-smoothstep(13.,25.,d);
    let front=phase+breaker*(.57*s-.31*(1.-c));
    let lip=.5+.5*cos(front);
    // Short crossing ripples break the lip unevenly along the beach.
    let fine=1.-smoothstep(.22,.72,max(spacing,max(length(dx),length(dy))));
    let cap=vec2f(3.42,7.35)*x+vec2f(.71,-1.18)*d+vec2f(2.47,-3.57)*t;
    let chop=sin(cap)*vec2f(.085,.051)*fine;
    let capGrad=cos(cap)*vec2f(.085,.051)*fine;
    let tilt=vec2f(dot(capGrad,vec2f(3.42,7.35)),0.)+slopeD*dot(capGrad,vec2f(.71,-1.18));
    let peak=.33+(.39+chop.x+chop.y)*breaker;
    let rise=-(.155*s+2.*peak*lip*lip*lip*sin(front)*(1.+breaker*(.57*c-.31*s)))*strength;
    let shape=.155*c-.111+peak*lip*lip*lip*lip;
    let swell=strength*shape;
    let amp=.104+.116*strength;
    let retreat=a+.105*d;
    let wash=.038+amp*cos(retreat)+.026*sin(.93*x+.94*t);
    let flow=-amp*sin(retreat);
    let grad=flow*(slopeA+.105*slopeD)+vec2f(.02418*cos(.93*x+.94*t)+.116*energyX*cos(retreat),0.);
    let washSpeed=flow*speed+.116*energyT*cos(retreat)+.02444*cos(.93*x+.94*t);
    let k=clamp((d-1.2)/7.4,0.,1.);
    let run=k*k*(3.-2.*k);
    var wave:WindSurface;
    if(weight<1.){wave=openWater(p,t,fetch,spacing,dx,dy);}
    let cutoff=1.-smoothstep(.86,3.3,spacing);
    wave.height=mix(wave.height,mix(wash,swell,run)*cutoff,weight);
    let steep=strength*breaker*lip*lip*lip*lip;
    let crestSlope=slopeP*rise+tilt*steep+vec2f(energyX*shape,0.);
    let crestSpeed=speed*rise+energyT*shape+dot(capGrad,vec2f(2.47,-3.57))*steep;
    wave.slope=mix(wave.slope,(mix(grad,crestSlope,run)+slopeD*((swell-wash)*6./7.4*k*(1.-k)))*cutoff,weight);
    wave.velocity=mix(wave.velocity,mix(washSpeed,crestSpeed,run)*cutoff,weight);
    wave.variance*=1.-weight;
    wave.surf=vec4f(d,s,c,weight);
    return wave;
}
