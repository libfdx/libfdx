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
    let high=smoothstep(530.,2160.,eyeY);
    let mu=max(0.,dot(ray,sun));
    let height=max(.03,length(sun.xz));
    let bearing=.5+.5*dot(ray.xz,sun.xz)/height;
    let toward=direct*pow(max(0.,bearing),4.)*min(1.,2.*height);
    let angle=ray.y+.00056*sqrt(max(eyeY,0.));
    let alt=pow(clamp(angle,0.,1.),.51);
    // The atmosphere is warmest looking into the light over the valley.
    let opposite=select(vec3f(1.015,1.17,1.39),vec3f(1.04,1.40,1.77),morning);
    let lit=select(vec3f(2.44,1.81,1.36),vec3f(1.77,1.72,1.60),morning);
    let horizon=mix(mix(opposite,lit,toward),vec3f(.63,.91,1.32),high*(1.-.68*toward));
    let zenith=select(vec3f(.121,.227,.441),vec3f(.079,.28,.67),morning)*(1.-.35*high);
    // A narrow forward lobe sits inside the much broader glow of the lower sky.
    let forward=mu/(1.023-mu);
    let day=mix(horizon,zenith,alt)+direct*vec3f(.041,.028,.016)
            *(forward+5.7*pow(mu,4.))*exp(-max(0.,angle)*.95);
    let dusk=1.-smoothstep(.078,.324,sun.y);
    let upper=mix(vec3f(.172,.254,.494),vec3f(.014,.080,.247),smoothstep(.014,.54,angle));
    let band=exp(-max(0.,angle)*8.7);
    let exposed=smoothstep(-.018,.120,angle+.098*pow(mu,6.));
    let glow=direct*(vec3f(.52,.218,.089)*pow(mu,9.)+vec3f(.052,.019,.003)*forward+vec3f(3.18,1.31,.29)*pow(mu,1910.));
    let belt=mix(vec3f(1.173,.488,.451),vec3f(3.28,1.29,.210),pow(mu,7.));
    let horizonLight=mix(vec3f(.593,.657,.939),belt,exposed);
    return mix(day,mix(upper,horizonLight,band)+glow,dusk);
}
// Feather a clear cone around the solar disc. The same angular falloff
// controls the cloud shadow that reaches the ground.
fn cloudMask(mu:f32,radius:f32)->f32 {
    if(radius<=0.){return 1.;}
    return 1.-smoothstep(cos(radius*1.48+.038),cos(radius),mu);
}

// Look through a thin, wind-sheared ice layer above the cumulus. The path
// length includes curvature near the horizon. Drop detail before it aliases.
fn iceSlice(uv:vec2f,row:f32)->f32 {
    let st=vec2f(1.5+66.*row,1549.5)+64.*fract(uv);
    return textureSampleLevel(needles,leafSampler,st/vec2f(2064.,1746.),0.).r;
}
fn upperSky(air:vec3f,ray:vec3f,sun:vec3f,eye:vec3f,time:f32,cover:vec2f,direct:f32)->vec3f {
    let h=7400.-eye.y;
    if(cover.x<=0. || ray.y<=.014 || h<=0.){return air;}
    let path=2.*h/(sqrt(ray.y*ray.y+2.*h/6371000.)+ray.y);
    let p=eye.xz+ray.xz*path-vec2f(21.,8.4)*time;
    let q=vec2f(dot(p,vec2f(.9285,.3714)),dot(p,vec2f(-.3714,.9285)));
    let front=iceSlice(q*vec2f(.000019,.000013),18.)-.5;
    let drift=q.y+2430.*front;
    let coarse=iceSlice(vec2f(q.x,drift)*vec2f(.000022,.000034),7.)-.5;
    let swirls=iceSlice(vec2f(q.x,drift)*vec2f(.000047,.000068),23.)-.5;
    let shear=drift+1040.*coarse+540.*swirls;
    let cirrus=iceSlice(vec2f(q.x,shear)*vec2f(.000054,.000132),26.)-.5;
    let filaments=iceSlice(vec2f(q.x,shear)*vec2f(.000114,.000299),4.)-.5;
    let fine=1.-smoothstep(17000.,56000.,path);
    let density=.26*front+.35*coarse+.21*swirls+.26*cirrus+.18*fine*filaments;
    let mu=max(0.,dot(ray,sun));
    let opening=mix(.55,1.,cloudMask(mu,cover.y))*(1.-smoothstep(.989,.99998,mu));
    let amount=cover.x*opening*smoothstep(.014,.134,ray.y)*smoothstep(-.06,.295,density)*.51;
    let dusk=1.-smoothstep(.094,.324,sun.y);
    let skyLight=mix(vec3f(.65,.80,1.12),vec3f(.24,.23,.38),dusk);
    let sunlight=mix(vec3f(1.80,1.43,1.03),vec3f(2.62,.68,.31),dusk);
    let phase=.54+.83*pow(mu,8.);
    let light=skyLight+direct*phase*sunlight*(.84+.37*front+.71*pow(mu,15.));
    return mix(air,light,amount*smoothstep(0.,650.,h));
}

// RGB is in-scattered radiance, A is the remaining transmittance to the endpoint.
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
        // The near filter reaches a further 32 metres into the neighbouring
        // altitude slices, including when its centre lies in an empty brick.
        let clearance=cloudClearance(p,morning)-select(0.,32.,t<286.);
        let empty=clearance*inverseSpeed;
        if(empty>=dt){t+=floor(empty/dt)*dt;continue;}
        let step=min(dt,hi-t);
        let dist=t+.5*step;
        let q=p+volumeRay*(step*.5);
        t+=step;
        let field=cloudField(q);
        var edges=vec2f(0.);
        if(dist<286.){
            let h=vec3f(0.,32.,0.);
            edges=vec2f(cloudField(q-h).r,cloudField(q+h).r);
        }
        if(max(field.r,max(edges.x,edges.y))<=threshold){continue;}
        // The G and B channels of the small turbulence volume encode relief
        // towards the two suns. Both scales advect independently of the bank.
        let small=q+turbulence;
        var eddy=vec3f(.48,.5,.5);
        if(fine>0.){eddy=cloudEddy(small);}
        let billow=cloudEddy(.425*q+.21*turbulence+vec3f(11.,43.,127.));
        // The observer moves through the nearest eddies. Integrate across the
        // distribution of those droplets as well as through the resolved cloud.
        let near=(1.-smoothstep(49.,286.,dist))*smoothstep(0.,32.,min(q.y,1150.-q.y));
        let visible=1.-.78*near;
        let shape=.48+visible*(.65*fine*(eddy.r-.48)+.35*(billow.r-.48));
        let water=field.r-.68*(1.-shape);
        let spread=near*.12;
        var density=smoothstep(threshold-spread,threshold+.48+spread,water);
        if(near>0.){
            let edge=edges-.68*(1.-shape);
            let sides=smoothstep(vec2f(threshold-spread),vec2f(threshold+.48+spread),edge);
            density+=.26*near*(sides.x+sides.y-2.*density);
        }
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
        // Within a dense bank the dominant light comes from neighbouring droplets.
        // Soften the direct-beam contrast over roughly one local scattering depth.
        let diffuse=near*.89*(1.-exp(-2.87*cover*field.r));
        let skyOpen=1.-cover*mix(.61,.35,smoothstep(.12,.82,q.y/1150.));
        path=mix(path,skyOpen,diffuse);
        let rim=clamp((relief-.5)*fine*visible,-.5,.5);
        let shade=exp(-1.4*max(0.,front.r-field.r)*(1.-diffuse));
        let single=pow(path,5.20)*shade*max(0.,1.+1.54*rim);
        let multiple=.19*pow(path,1.65)+.06*path;
        let height=clamp(q.y/1150.,0.,1.);
        let ambient=mix(vec3f(.105,.155,.215),vec3f(.31,.445,.655),smoothstep(.05,.87,height));
        let fill=mix(ambient,vec3f(.036,.044,.092)+height*vec3f(.10,.079,.185),dusk);
        let source=fill*(.39+.61*path)+beam*(single+multiple)*(1.+.49*visible*(billow.r-.53));
        // Extinction towards the horizon depends on the scattering point, not
        // the height of the entering ray. Keep an opaque cloud opaque.
        let haze=1.-exp(-.000068*dist);
        let radiance=mix(source,farLight,haze);
        light+=through*alpha*radiance;
        through*=1.-alpha;
    }
    return vec4f(light,through);
}
