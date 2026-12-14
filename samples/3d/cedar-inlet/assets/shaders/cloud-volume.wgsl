// Periodic 6.144 km volume. Each altitude slice has a one-texel wrap gutter.
fn cloudField(p:vec3f)->vec3f {
    let y=clamp(p.y*(47./1150.),0.,47.);
    let lo=floor(y);let hi=min(47.,lo+1.);
    let uv=1.5+fract(p.xz/6144.)*256.;
    let a=vec2f(lo%8.,floor(lo/8.))*258.+uv;
    let b=vec2f(hi%8.,floor(hi/8.))*258.+uv;
    return mix(textureSampleLevel(needles,leafSampler,a/vec2f(2064.,1746.),0.).rgb,
               textureSampleLevel(needles,leafSampler,b/vec2f(2064.,1746.),0.).rgb,fract(y));
}
fn cloudClearance(p:vec3f,morning:bool)->f32 {
    let row=clamp(floor(p.y*(47./4600.)),0.,11.);
    let uv=vec2f((4.+row)*66.,1680.)+1.5+floor(fract(p.xz/6144.)*64.);
    let clearance=textureSampleLevel(needles,leafSampler,uv/vec2f(2064.,1746.),0.).rg;
    let ring=select(clearance.g,clearance.r,morning)*(255./16.);
    // Leave a brick plus a voxel for the footprint of the interpolated density.
    return max(0.,ring*96.-128.);
}
fn cloudEddy(p:vec3f)->vec3f {
    let q=fract(p/349.);
    let uv=1.5+q.xz*64.;let s=q.y*64.;let a=floor(s);let b=(a+1.)%64.;
    let texels=vec2f(2064.,1746.);
    let x=vec2f((a%30.)*66.,1548.+floor(a/30.)*66.)+uv;
    let z=vec2f((b%30.)*66.,1548.+floor(b/30.)*66.)+uv;
    return mix(textureSampleLevel(needles,leafSampler,x/texels,0.).rgb,
               textureSampleLevel(needles,leafSampler,z/texels,0.).rgb,fract(s));
}
fn cloudOffset(time:f32,morning:bool)->vec2f {
    return select(vec2f(1834.,-1326.),vec2f(270.,-110.),morning)-vec2f(8.,3.2)*time;
}
fn cloudScale(morning:bool)->vec3f {
    return select(vec3f(.72,1./.81,1.),vec3f(1.),morning);
}
const CLOUD_BASE=940.;
const CLOUD_REACH=32000.;
fn cloudTop(morning:bool)->f32 {return CLOUD_BASE+1150./cloudScale(morning).y;}

// Actual entry and exit distances along the ray, including horizontal rays from inside.
fn cloudInterval(eyeY:f32,rayY:f32,morning:bool)->vec2f {
    let top=cloudTop(morning);
    if(abs(rayY)<.000001){
        return select(vec2f(0.),vec2f(0.,CLOUD_REACH),eyeY>=CLOUD_BASE && eyeY<=top);
    }
    let a=(CLOUD_BASE-eyeY)/rayY;let b=(top-eyeY)/rayY;
    return clamp(vec2f(min(a,b),max(a,b)),vec2f(0.),vec2f(CLOUD_REACH));
}
// The eight segments share the same angular grid. Keep their boundaries
// independent of the visible surface and of the exit plane near grazing angles.
// A geometric progression resolves the first few hundred metres from inside.
const CLOUD_TILES=vec2f(4.,2.);
const CLOUD_DEPTHS=8;
const CLOUD_RANGE=18000.;
fn cloudTile(index:i32)->vec2f {
    let y=floor(f32(index)/CLOUD_TILES.x);
    return vec2f(f32(index)-y*CLOUD_TILES.x,y);
}
fn cloudSpacing(rayY:f32,morning:bool)->vec2f {
    let thickness=cloudTop(morning)-CLOUD_BASE;
    let span=min(CLOUD_RANGE,thickness/max(abs(rayY),.001));
    let scale=320.+thickness*abs(rayY);
    return vec2f(scale,log2(1.+span/scale)/f32(CLOUD_DEPTHS));
}
fn cloudDepth(spacing:vec2f,index:f32)->f32 {
    return spacing.x*(exp2(index*spacing.y)-1.);
}
fn clearAtmosphere(ray:vec3f,sun:vec3f,morning:bool,direct:f32,eyeY:f32)->vec3f {
    let alt=pow(max(0.,ray.y),.48);
    let mu=max(0.,dot(ray,sun));
    // Above the inversion, the warm valley haze only remains towards the sun.
    let high=smoothstep(530.,2160.,eyeY);
    let low=select(vec3f(1.72,1.30,.99),vec3f(1.09,1.40,1.77),morning);
    let horizon=mix(low,vec3f(.63,.91,1.32),high*(1.-.82*pow(mu,5.)));
    let zenith=select(vec3f(.14,.22,.40),vec3f(.079,.28,.67),morning)*(1.-.35*high);
    let day=mix(horizon,zenith,alt)+direct*vec3f(.80,.54,.31)*pow(mu,16.)*exp(-max(0.,ray.y)*1.6);
    let dusk=1.-smoothstep(.081,.32,sun.y);
    let band=exp(-max(0.,ray.y)*9.8);
    let upper=mix(vec3f(.148,.236,.459),vec3f(.014,.093,.283),smoothstep(.036,.53,ray.y));
    let belt=mix(vec3f(1.48,.295,.26),vec3f(3.42,1.07,.107),pow(mu,7.));
    let glow=direct*(vec3f(.46,.141,.055)*pow(mu,10.)+vec3f(1.77,.721,.078)*pow(mu,193.));
    return mix(day,mix(upper,belt,band)+glow,dusk);
}
// RGB is in-scattered radiance, A is the remaining transmittance to the endpoint.
// Feather a clear cone around the solar disc. The same angular falloff
// controls the cloud shadow that reaches the ground.
fn cloudMask(mu:f32,radius:f32)->f32 {
    if(radius<=0.){return 1.;}
    return 1.-smoothstep(cos(radius*1.48+.038),cos(radius),mu);
}

// Negative segment integrates the complete ray for the indirect environment.
fn traceCloud(eye:vec3f,ray:vec3f,segment:f32,time:f32,sun:vec3f,morning:bool,direct:f32,
              controls:vec3f,economical:bool)->vec4f {
    let clear=vec4f(0.,0.,0.,1.);
    let mu=dot(sun,ray);
    let cover=controls.x*cloudMask(mu,controls.y);
    if(cover<=0.){return clear;}
    let hit=cloudInterval(eye.y,ray.y,morning);
    var lo=hit.x;var hi=min(CLOUD_RANGE,hit.y);
    if(lo>=hi){return clear;}
    if(segment>=0.){
        let spacing=cloudSpacing(ray.y,morning);
        lo=hit.x+cloudDepth(spacing,segment);
        hi=min(hi,hit.x+cloudDepth(spacing,segment+1.));
        if(lo>=hi){return clear;}
    }
    let scale=cloudScale(morning);
    let drift=cloudOffset(time,morning);
    let eyeLocal=(eye-vec3f(0.,CLOUD_BASE,0.))*scale+vec3f(drift.x,0.,drift.y);
    let volumeRay=ray*scale;let inverseSpeed=1./length(volumeRay);
    let solarRay=sun*scale;
    let phase=.30+.25*pow(max(0.,(mu+.25)/1.25),4.)+.56*pow(max(0.,mu),24.);
    let dusk=1.-smoothstep(.075,.325,sun.y);
    let sunColor=select(vec3f(5.55,4.98,4.20),vec3f(4.90,5.03,5.13),morning);
    let beam=direct*phase*mix(sunColor,vec3f(4.82,1.893,.773),dusk);
    let threshold=select(.30,.01,morning)+.32*(1.-cover);
    let speed=select(1.,1.82,economical);
    let turbulence=vec3f(.44*time,1.3*time,-.73*time);
    var t=lo;var light=vec3f(0.);var through=1.;
    // Keep the lattice fixed when crossing an empty-space brick. A skip of an
    // arbitrary length changes the phase of every subsequent density sample.
    let stride=max(8.6*inverseSpeed,.0075*lo)*speed;
    // Filter the metre-scale ripples when the ray no longer resolves them.
    // Otherwise a distant summit or a turn near the horizon can reveal bands.
    let fine=1.-smoothstep(11.,39.,stride/inverseSpeed);
    let farLight=select(vec3f(.80,.91,1.14),vec3f(.77,1.01,1.39),morning)
            *(.25+.75*direct)*(1.-.56*dusk);
    for(var i=0;i<180;i++){
        if(t>=hi || through<.005){break;}
        var dt=stride;
        if(segment<0.){dt=max(stride,t*.031);}
        let p=eyeLocal+volumeRay*t;
        let empty=cloudClearance(p,morning)*inverseSpeed;
        if(empty>=dt){t+=floor(empty/dt)*dt;continue;}
        let step=min(dt,hi-t);
        let dist=t+.5*step;
        let q=p+volumeRay*(step*.5);
        t+=step;
        let field=cloudField(q);
        if(field.r<=threshold){continue;}
        // The G and B channels of the small turbulence volume encode relief
        // towards the two suns. Both scales advect independently of the bank.
        let small=q+turbulence;
        var eddy=vec3f(.48,.5,.5);
        if(fine>0.){eddy=cloudEddy(small);}
        let billow=cloudEddy(.425*q+.21*turbulence+vec3f(11.,43.,127.));
        let shape=mix(.48,eddy.r,.65*fine)+.35*(billow.r-.48);
        let water=field.r-.68*(1.-shape);
        let density=smoothstep(threshold,threshold+.48,water);
        if(density<=0.){continue;}
        let optical=density*step*.012*cover*(1.-smoothstep(9600.,CLOUD_RANGE,dist));
        let alpha=1.-exp(-optical);
        var path=select(field.g,field.b,morning);
        var relief=select(eddy.g,eddy.b,morning);
        let front=cloudField(q+solarRay*41.);
        if(controls.z>.5){
            let distant=cloudField(q+solarRay*197.);
            path=exp(-.96*(max(0.,front.r-threshold)+max(0.,distant.r-threshold)));
            relief=.5+eddy.r-cloudEddy(small+solarRay*12.).r;
        }
        path=mix(1.,path,cover);
        let rim=clamp((relief-.5)*fine,-.5,.5);
        let shade=exp(-1.4*max(0.,front.r-field.r));
        let single=pow(path,5.20)*shade*max(0.,1.+1.54*rim);
        let multiple=.19*pow(path,1.65)+.06*path;
        let height=clamp(q.y/1150.,0.,1.);
        let ambient=mix(vec3f(.105,.155,.215),vec3f(.31,.445,.655),smoothstep(.05,.87,height));
        let fill=mix(ambient,vec3f(.036,.044,.092)+height*vec3f(.10,.079,.185),dusk);
        let source=fill*(.39+.61*path)+beam*(single+multiple)*(.74+.49*billow.r);
        // Extinction towards the horizon depends on the scattering point, not
        // the height of the entering ray. Keep an opaque cloud opaque.
        let haze=1.-exp(-.000068*dist);
        let radiance=mix(source,farLight,haze);
        light+=through*alpha*radiance;
        through*=1.-alpha;
    }
    return vec4f(light,through);
}
