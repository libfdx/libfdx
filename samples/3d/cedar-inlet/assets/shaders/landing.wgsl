struct Landing { projection: mat4x4f, eye: vec4f, waves: array<vec4f,9>, scans: vec4f, layers: vec4f };
@group(0) @binding(0) var<uniform> landing: Landing;
@group(1) @binding(0) var sky: texture_2d<f32>;
@group(1) @binding(1) var skySampler: sampler;
@group(1) @binding(2) var timber: texture_2d<f32>;
@group(1) @binding(3) var timberSampler: sampler;
@group(1) @binding(4) var ground: texture_2d<f32>;
@group(1) @binding(5) var groundSampler: sampler;
@group(1) @binding(6) var mountain: texture_2d<f32>;
@group(1) @binding(7) var mountainSampler: sampler;
struct Input { @location(0) position:vec3f, @location(1) encodedNormal:vec4f, @location(2) uv:vec2f, @location(3) paint:vec4f };
struct Surface { @builtin(position) clip:vec4f, @location(0) world:vec3f, @location(1) color:vec3f, @location(2) @interpolate(flat) material:u32, @location(3) uv:vec2f, @location(4) light:f32 };
@vertex fn vertexMain(v:Input)->Surface {
    var s:Surface;
    s.material=u32(round(v.paint.w*255.));
    s.uv=v.uv;
    s.world=v.position;
    if(s.material==5u){s.world+=landing.eye.xyz;}
    s.clip=landing.projection*vec4f(s.world,1.);
    let xy=(v.encodedNormal.xz*65280.+v.encodedNormal.yw*255.)*(2./65535.)-1.;
    var n=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
    if(n.z<0.){n=vec3f((1.-abs(n.yx))*sign(n.xy),n.z);}
    var albedo=v.paint.rgb;
    if(s.material==2u || s.material==17u){albedo=mix(vec3f(.29,.32,.18),vec3f(.47,.39,.29),v.paint.r);}
    if(s.material==12u){albedo=mix(vec3f(.27,.32,.28),vec3f(.52,.52,.49),smoothstep(100.,800.,s.world.y));}
    s.light=.58+landing.layers.z*.62*max(0.,dot(normalize(n),vec3f(.57,.315,-.759)));
    s.color=albedo;
    return s;
}
fn panorama(ray:vec3f)->vec3f {
    if(landing.layers.x<.5){return vec3f(.018,.025,.03);}
    let uv=vec2f(fract(atan2(ray.x,-ray.z)/6.283185+.326),.5-asin(clamp(ray.y,-1.,1.))/3.141593);
    return textureSampleLevel(sky,skySampler,uv,0.).rgb;
}
@fragment fn fragmentMain(s:Surface)->@location(0) vec4f {
    let dx=dpdx(s.uv);let dy=dpdy(s.uv);
    let tx=dpdx(s.world.xz);let ty=dpdy(s.world.xz);
    if(s.material!=5u){
        if(s.world.y<0. || s.material==21u){discard;}
        var base=s.color;
        if(landing.scans.x>0. && (s.material==0u || s.material==1u || s.material==10u || s.material==15u || s.material==18u)){
            let lane=floor(s.uv.y)%4.;
            let chart=vec2f(s.uv.x,select(0.,.5,s.material==15u || s.material==1u)+(.007+lane+.986*fract(s.uv.y))*.125);
            let wood=textureSampleGrad(timber,timberSampler,chart,dx*vec2f(1.,.12325),dy*vec2f(1.,.12325)).rgb;
            let value=dot(wood,vec3f(.30,.49,.21));
            base=select(wood*(.64+.48*base),base*(.36+.86*value),s.material==1u || s.material==18u);
        }
        if(landing.scans.y>0. && (s.material==2u || s.material==17u)){
            let chart=fract(s.world.xz*.13)*vec2f(.499,.998)+vec2f(.0005,.001);
            base=textureSampleGrad(ground,groundSampler,chart,tx*vec2f(.06487,.12974),ty*vec2f(.06487,.12974)).rgb;
        }
        if(landing.scans.z>0. && s.material==12u){
            base=textureSampleGrad(mountain,mountainSampler,s.uv,dx,dy).rgb;
        }
        return vec4f(base*s.light,1.);
    }
    let ray=normalize(s.world-landing.eye.xyz);
    if(ray.y>=0.){return vec4f(panorama(ray),1.);}
    if(landing.layers.y<.5){return vec4f(.018,.025,.03,1.);}
    let dist=-landing.eye.y/min(-.0001,ray.y);
    let surface=landing.eye.xz+dist*ray.xz;
    var slope=vec2f(0.);
    for(var i=0u;i<9u;i++){let wave=landing.waves[i];slope+=wave.xy*wave.z*cos(dot(surface,wave.xy)-wave.w*landing.eye.w+f32(i)*(2.40+.47*f32(i)));}
    let n=normalize(vec3f(-slope.x,1.,-slope.y));let reflected=reflect(ray,n);
    let f=.04+.96*pow(1.-max(0.,dot(-ray,n)),5.);
    return vec4f(mix(vec3f(.105,.205,.205),panorama(reflected),f),1.);
}
