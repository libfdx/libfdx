// x is exposure to the open basin, yz its spatial gradient at the edge of the cove.
fn fetchExposure(p:vec2f)->vec3f {
    let uv=p/COVE_EXTENT;
    let u=min(1.,dot(uv,uv));
    return vec3f(mix(LEE_SWELL,1.,u*u*(3.-2.*u)),(1.-LEE_SWELL)*12.*u*(1.-u)*uv/COVE_EXTENT);
}

// Symmetric matrix of the unresolved slopes, ordered xx, xz, zz.
fn waveMoment(k:vec2f)->vec3f {return k.xxy*k.xyy;}
struct WindSurface { height:f32, slope:vec2f, velocity:f32, variance:vec3f, surf:vec4f, current:f32 };

// The mesh supplies its pitch; the fragment stage supplies the projected pixel axes.
// Filter the crest's second harmonic independently so its sharper edge cannot alias at a distance.
fn openWater(p:vec2f,t:f32,fetch:vec3f,spacing:f32,dx:vec2f,dy:vec2f)->WindSurface {
    var wave:WindSurface;
    for(var i=0;i<WAVE_COUNT;i++){
        let band=WAVE_BANDS[i];
        let g=WAVE_GROUPS[i];
        let group=dot(g.xy,p)-g.z*t+g.w;
        // The group can cross the long axis of a grazing pixel even
        // when the crest itself still runs along that axis.
        let groupSpan=length(vec2f(dot(g.xy,dx),dot(g.xy,dy)));
        let resolve=1.-smoothstep(0.54,2.56,groupSpan);
        let sg=sin(group)*resolve;let cg=cos(group)*resolve;
        let amplitude=band.z*(GROUP_MEAN+GROUP_CONTRAST*sg);
        let bend=CREST_BEND*sg;
        let k=band.xy-bend*g.xy;
        let span=max(spacing*length(k),length(vec2f(dot(k,dx),dot(k,dy))));
        let retained=(1.-smoothstep(.70,3.0,span))*mix(GROUP_COHERENCE,1.,resolve);
        let harmonic=(1.-smoothstep(.70,3.0,2.*span))*resolve;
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
        // A subpixel envelope still carries energy, but unresolved
        // amplitude and crest direction must average out together.
        let mean=GROUP_POWER*band.z*band.z*waveMoment(band.xy);
        let power=mix(mean,amplitude*amplitude*waveMoment(k),resolve);
        wave.variance+=.5*power*((1.-retained*retained)+CREST_SHAPE*CREST_SHAPE*(1.-harmonic*harmonic));
    }
    wave.slope=wave.slope*fetch.x+wave.height*fetch.yz;
    wave.height*=fetch.x;
    wave.velocity*=fetch.x;
    wave.variance*=fetch.x*fetch.x;
    return wave;
}

// Distances across the channel and down its length. Carry the spatial
// derivatives into the normal calculation, including the bends and shear.
struct RiverFlow {
    uv:vec2f, du:vec2f, ds:vec2f, speed:f32, weight:f32, gradient:vec2f
};
fn riverFlow(p:vec2f,t:f32)->RiverFlow {
    var flow:RiverFlow;
    if(p.x<=202. || p.x>=290. || p.y<=-407. || p.y>=-151.){return flow;}
    let bends=vec3f(.067*(p.y+244.),.133*p.y,.32*p.y);
    let u=p.x-246.-dot(sin(bends),vec3f(13.,4.3,1.2));
    if(abs(u)>=24.){return flow;}
    let du=vec2f(1.,-dot(cos(bends),vec3f(.871,.5719,.384)));
    let fades=clamp(vec3f(p.y+407.,-151.-p.y,24.-abs(u))/vec3f(33.,31.,11.),vec3f(0.),vec3f(1.));
    let weight=fades*fades*(3.-2.*fades);
    let slope=6.*fades*(1.-fades)*vec3f(1./33.,-1./31.,-sign(u)/11.);
    flow.weight=weight.x*weight.y*weight.z;
    flow.gradient=vec2f(0.,(slope.x*weight.y+slope.y*weight.x)*weight.z)+du*(slope.z*weight.x*weight.y);
    let pulse=p.y*vec2f(.131,.29);
    let path=p.y+dot(sin(pulse),vec2f(.72,.36))+.017*u*u;
    let along=vec2f(0.,1.+dot(cos(pulse),vec2f(.09432,.1044)))+.034*u*du;
    let a=.87*u+.53*path-.64*t;
    let b=1.21*u-.79*path+.89*t;
    let shear=vec2f(.21*cos(a),-.14*sin(b));
    flow.uv=vec2f(u,path+.21*sin(a)+.14*cos(b));
    flow.du=du;
    flow.ds=along+shear.x*(.87*du+.53*along)+shear.y*(1.21*du-.79*along);
    flow.speed=dot(shear,vec2f(-.64,.89));
    return flow;
}

fn riverSurface(flow:RiverFlow,t:f32,spacing:f32,dx:vec2f,dy:vec2f)->WindSurface {
    var wave:WindSurface;
    for(var i=0;i<RIVER_COUNT;i++){
        let band=RIVER_BANDS[i];
        let k=band.x*flow.du+band.y*flow.ds;
        let span=max(spacing*length(k),max(abs(dot(k,dx)),abs(dot(k,dy))));
        let resolved=1.-smoothstep(.70,3.,span);
        if(resolved>0.){
            let phase=dot(band.xy,flow.uv)-band.w*t+2.39*f32(i);
            let amplitude=band.z*resolved;
            let slope=amplitude*cos(phase);
            wave.height+=amplitude*sin(phase);
            wave.slope+=slope*k;
            wave.velocity+=slope*(band.y*flow.speed-band.w);
        }
        wave.variance+=.5*band.z*band.z*waveMoment(k)*(1.-resolved*resolved);
    }
    wave.current=flow.weight;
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
    let flow=riverFlow(p,t);
    if(flow.weight>0.){
        var stream=riverSurface(flow,t,spacing,dx,dy);
        if(flow.weight<1.){
            let lake=openWater(p,t,fetch,spacing,dx,dy);
            stream.slope=mix(lake.slope,stream.slope,flow.weight)+flow.gradient*(stream.height-lake.height);
            stream.height=mix(lake.height,stream.height,flow.weight);
            stream.velocity=mix(lake.velocity,stream.velocity,flow.weight);
            stream.variance=mix(lake.variance,stream.variance,flow.weight);
        }
        return stream;
    }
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
    let packet=wavePacket(.161*t-.041*x+1.90);
    let a=SURF_FREQUENCY*t-.117*(x-38.)+1.24*packet.x+dot(sin(lobes),vec3f(.49,.26,.11))+.065*sin(scallop);
    let speed=SURF_FREQUENCY+1.24*.161*packet.z+dot(cos(lobes),vec3f(-.1519,.1118,-.0594))+.0793*cos(scallop);
    let slopeA=vec2f(dot(cos(lobes),vec3f(.08722,.1014,.0891))+.10985*cos(scallop)-.117-1.24*.041*packet.z,0.);
    let group=vec2f(.23*x-.46*t,.56*x+.37*t);
    let strength=.80+.19*packet.y+.16*sin(group.x)+.09*cos(group.y);
    let energyX=-.19*.041*packet.w+.0368*cos(group.x)-.0504*sin(group.y);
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
    let washSlope=-amp*sin(retreat);
    let grad=washSlope*(slopeA+.105*slopeD)+vec2f(.02418*cos(.93*x+.94*t)+.116*energyX*cos(retreat),0.);
    let washSpeed=washSlope*speed+.116*energyT*cos(retreat)+.02444*cos(.93*x+.94*t);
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
