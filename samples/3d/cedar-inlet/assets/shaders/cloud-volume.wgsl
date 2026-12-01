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
fn cloudClearance(p:vec3f)->f32 {
    let row=clamp(floor(p.y*(47./4600.)),0.,11.);
    let uv=vec2f((4.+row)*66.,1680.)+1.5+floor(fract(p.xz/6144.)*64.);
    let ring=textureSampleLevel(needles,leafSampler,uv/vec2f(2064.,1746.),0.).r*(255./16.);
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
    return select(vec3f(.58,1./.28,1.),vec3f(1.),morning);
}
fn cloudTop(morning:bool)->f32 {return 940.+1150./cloudScale(morning).y;}
fn clearAtmosphere(ray:vec3f,sun:vec3f,morning:bool,direct:f32)->vec3f {
    let alt=pow(max(0.,ray.y),.48);
    let horizon=select(vec3f(1.72,1.30,.99),vec3f(1.09,1.40,1.77),morning);
    let zenith=select(vec3f(.14,.22,.40),vec3f(.079,.28,.67),morning);
    let mu=max(0.,dot(ray,sun));
    return mix(horizon,zenith,alt)+direct*vec3f(.80,.54,.31)*pow(mu,16.)*exp(-max(0.,ray.y)*1.6);
}
// RGB is in-scattered radiance, A is the remaining transmittance to the endpoint.
fn traceCloud(eye:vec3f,ray:vec3f,limit:f32,time:f32,sun:vec3f,morning:bool,direct:f32)->vec4f {
    var lo=0.;var hi=min(limit,32000.);
    let scale=cloudScale(morning);let top=cloudTop(morning);
    if(abs(ray.y)>.00001){
        let a=(940.-eye.y)/ray.y;let b=(top-eye.y)/ray.y;
        lo=max(0.,min(a,b));hi=min(hi,max(a,b));
    }else if(eye.y<940. || eye.y>top){return vec4f(0.,0.,0.,1.);}
    if(lo>=hi){return vec4f(0.,0.,0.,1.);}
    let drift=cloudOffset(time,morning);
    let eyeLocal=(eye-vec3f(0.,940.,0.))*scale+vec3f(drift.x,0.,drift.y);
    let volumeRay=ray*scale;let inverseSpeed=1./length(volumeRay);
    let stride=max(14.*inverseSpeed,(hi-lo)/100.);
    let mu=dot(sun,ray);
    let phase=.37+.25*pow(max(0.,(mu+.25)/1.25),4.)+.62*pow(max(0.,mu),24.);
    let beam=direct*phase*select(vec3f(4.65,4.20,3.68),vec3f(4.05,4.23,4.43),morning);
    var t=lo;var light=vec3f(0.);var through=1.;
    for(var i=0;i<104;i++){
        if(t>=hi || through<.006){break;}
        let p=eyeLocal+volumeRay*t;
        let empty=cloudClearance(p)*inverseSpeed;
        if(empty>stride){t+=empty;continue;}
        let step=min(stride,hi-t);
        let q=p+volumeRay*(step*.5);
        let field=cloudField(q);
        // Thin evening banks let the warm horizon show through. Skip erosion and
        // the light march wherever even the un-eroded density cannot scatter.
        let threshold=select(.35,.01,morning);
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
