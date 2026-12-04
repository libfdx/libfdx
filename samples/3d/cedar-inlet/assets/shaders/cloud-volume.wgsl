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
fn cloudEddy(p:vec3f)->f32 {
    let q=fract(p/349.);
    let uv=1.5+q.xz*64.;let s=q.y*64.;let a=floor(s);let b=(a+1.)%64.;
    let texels=vec2f(2064.,1746.);
    let x=vec2f((a%30.)*66.,1548.+floor(a/30.)*66.)+uv;
    let z=vec2f((b%30.)*66.,1548.+floor(b/30.)*66.)+uv;
    return mix(textureSampleLevel(needles,leafSampler,x/texels,0.).r,
               textureSampleLevel(needles,leafSampler,z/texels,0.).r,fract(s));
}
fn cloudOffset(time:f32,morning:bool)->vec2f {
    return select(vec2f(1834.,-1326.),vec2f(270.,-110.),morning)-vec2f(8.,3.2)*time;
}
fn cloudScale(morning:bool)->vec3f {
    return select(vec3f(.72,1./.64,1.),vec3f(1.),morning);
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
const CLOUD_DEPTHS=16.;
// A ray crossing the whole layer resolves its upper, middle and lower altitudes.
// A nearly horizontal ray from inside concentrates its first samples near the eye.
fn cloudDepthScale(span:f32,rayY:f32)->f32 {return min(160.+1.3*span*abs(rayY),1.5*span+1.);}
fn cloudDepth(span:f32,rayY:f32,fraction:f32)->f32 {
    let scale=cloudDepthScale(span,rayY);
    return scale*(exp2(fraction*log2(1.+span/scale))-1.);
}
fn cloudDepthFraction(span:f32,rayY:f32,travel:f32)->f32 {
    let scale=cloudDepthScale(span,rayY);
    return log2(1.+travel/scale)/log2(1.+span/scale);
}
fn cloudSliceSize(size:vec2f)->vec2f {return vec2f(ceil(size.x/3.),floor(size.y/3.));}
fn cloudChartWidth(size:vec2f)->f32 {return size.x+5.*cloudSliceSize(size).x;}
fn clearAtmosphere(ray:vec3f,sun:vec3f,morning:bool,direct:f32)->vec3f {
    let alt=pow(max(0.,ray.y),.48);
    let horizon=select(vec3f(1.72,1.30,.99),vec3f(1.09,1.40,1.77),morning);
    let zenith=select(vec3f(.14,.22,.40),vec3f(.079,.28,.67),morning);
    let mu=max(0.,dot(ray,sun));
    return mix(horizon,zenith,alt)+direct*vec3f(.80,.54,.31)*pow(mu,16.)*exp(-max(0.,ray.y)*1.6);
}
// RGB is in-scattered radiance, A is the remaining transmittance to the endpoint.
fn traceCloud(eye:vec3f,ray:vec3f,limit:f32,time:f32,sun:vec3f,morning:bool,direct:f32)->vec4f {
    let interval=cloudInterval(eye.y,ray.y,morning);
    let lo=interval.x;let hi=min(limit,interval.y);
    if(lo>=hi){return vec4f(0.,0.,0.,1.);}
    let scale=cloudScale(morning);
    let drift=cloudOffset(time,morning);
    let eyeLocal=(eye-vec3f(0.,CLOUD_BASE,0.))*scale+vec3f(drift.x,0.,drift.y);
    let volumeRay=ray*scale;let inverseSpeed=1./length(volumeRay);
    let maxStride=max(30.*inverseSpeed,(interval.y-lo)/116.);
    let mu=dot(sun,ray);
    let phase=.37+.25*pow(max(0.,(mu+.25)/1.25),4.)+.62*pow(max(0.,mu),24.);
    let beam=direct*phase*select(vec3f(5.55,4.98,4.20),vec3f(4.90,5.03,5.13),morning);
    var t=lo;var light=vec3f(0.);var through=1.;
    for(var i=0;i<176;i++){
        if(t>=hi || through<.006){break;}
        // A clipped surface keeps every preceding sample. Distant steps grow gradually.
        let stride=min(maxStride,max(14.*inverseSpeed,.055*(t-lo)+.0008*lo));
        let p=eyeLocal+volumeRay*t;
        let empty=cloudClearance(p,morning)*inverseSpeed;
        if(empty>stride){t+=empty;continue;}
        let step=min(stride,hi-t);
        let q=p+volumeRay*(step*.5);
        let field=cloudField(q);
        // Thin evening banks let the warm horizon show through. Skip erosion and
        // the light march wherever even the un-eroded density cannot scatter.
        let threshold=select(.30,.01,morning);
        if(field.r>threshold){
            // Erode water content in three dimensions. The advecting small eddies deform
            // the cloud boundary independently of the bulk wind and cast their own short shadows.
            let small=q+vec3f(.44*time,1.3*time,-.73*time);
            let eddy=cloudEddy(small);
            let billow=cloudEddy(.47*small+vec3f(11.,43.,127.));
            let density=smoothstep(threshold,threshold+.60,field.r-.57*(1.-(.64*eddy+.36*billow)));
            if(density<=0.){t+=step;continue;}
            let optical=density*step*.0092;
            let alpha=1.-exp(-optical);
            let path=select(field.g,field.b,morning);
            let fineSun=cloudEddy(small+sun*scale*29.);
            let front=cloudField(q+sun*scale*56.);
            let shade=exp(-.95*max(0.,fineSun-eddy)-1.1*max(0.,front.r-field.r));
            let single=pow(path,4.05)*shade;
            let multiple=.25*pow(path,1.28)+.07*path;
            let height=clamp(q.y/1150.,0.,1.);
            let ambient=mix(vec3f(.135,.19,.255),vec3f(.40,.53,.70),smoothstep(.06,.81,height));
            let source=ambient*(.48+.52*path)+beam*(single+multiple)*(.88+.12*billow);
            light+=through*alpha*source;through*=1.-alpha;
        }
        t+=step;
    }
    // Aerial extinction between the eye and the bank softens the remote horizon.
    let visible=exp(-lo*.000079);
    return vec4f(light*visible,mix(1.,through,visible));
}
