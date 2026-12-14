struct Landing { projection: mat4x4f, eye: vec4f, scans: vec4f, layers: vec4f };
@group(0) @binding(0) var<uniform> landing: Landing;
@group(1) @binding(0) var sky: texture_2d<f32>;
@group(1) @binding(1) var skySampler: sampler;
@group(1) @binding(2) var timber: texture_2d<f32>;
@group(1) @binding(3) var timberSampler: sampler;
@group(1) @binding(4) var ground: texture_2d<f32>;
@group(1) @binding(5) var groundSampler: sampler;
@group(1) @binding(6) var mountain: texture_2d<f32>;
@group(1) @binding(7) var mountainSampler: sampler;
@group(1) @binding(8) var boughs: texture_2d<f32>;
@group(1) @binding(9) var boughSampler: sampler;
@group(1) @binding(10) var bark: texture_2d<f32>;
@group(1) @binding(11) var barkSampler: sampler;
struct Input { @location(0) position:vec3f, @location(1) encodedNormal:vec4f, @location(2) uv:vec2f, @location(3) paint:vec4f };
struct Surface { @builtin(position) clip:vec4f, @location(0) world:vec3f, @location(1) color:vec3f, @location(2) @interpolate(flat) material:u32, @location(3) uv:vec2f, @location(4) light:f32, @location(5) rock:f32 };
@vertex fn vertexMain(v:Input)->Surface {
    var s:Surface;
    s.material=u32(timberMaterial(round(v.paint.w*255.)));
    s.uv=v.uv;
    // Mature trees store their wind weights in whole 16-unit bands of U.
    if(s.material==4u || s.material==13u){s.uv.x-=16.*floor((s.uv.x+2.)/16.);}
    s.world=v.position;
    if(s.material==5u){s.world+=landing.eye.xyz;}
    s.clip=landing.projection*vec4f(s.world,1.);
    let xy=(v.encodedNormal.xz*65280.+v.encodedNormal.yw*255.)*(2./65535.)-1.;
    var n=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
    if(n.z<0.){n=vec3f((1.-abs(n.yx))*sign(n.xy),n.z);}
    var albedo=v.paint.rgb;
    if(s.material==2u || s.material==17u){albedo=mix(vec3f(.29,.32,.18),vec3f(.47,.39,.29),v.paint.r);}
    s.rock=0.;
    if(s.material==12u){
        let soil=floor(round(v.paint.b*255.)/8.)/31.;
        s.rock=max(1.-smoothstep(.55,.94,normalize(n).y),smoothstep(115.,450.,s.world.y)*(1.-.87*soil));
        albedo=mix(vec3f(.33,.32,.21),vec3f(.407,.398,.388),s.rock);
    }
    s.light=.51+landing.layers.z*.72*max(0.,dot(normalize(n),vec3f(.57,.315,-.759)));
    s.color=albedo;
    return s;
}
fn panorama(ray:vec3f)->vec3f {
    if(landing.layers.x<.5){return vec3f(.018,.025,.03);}
    let uv=vec2f(fract(atan2(ray.x,-ray.z)/6.283185+.326),.5-asin(clamp(ray.y,-1.,1.))/3.141593);
    return pow(textureSampleLevel(sky,skySampler,uv,0.).rgb,vec3f(.72));
}
@fragment fn fragmentMain(s:Surface)->@location(0) vec4f {
    let dx=dpdx(s.uv);let dy=dpdy(s.uv);
    let sx=dpdx(s.world);let sy=dpdy(s.world);
    if(s.material!=5u){
        if(s.world.y<0. || s.material==21u){discard;}
        var base=s.color;
        if(s.material==4u || s.material==31u){
            let scale=vec2f(1.,768./2304.);
            let leaf=textureSampleGrad(boughs,boughSampler,s.uv*scale,dx*scale,dy*scale);
            if(leaf.a<.42){discard;}
            base*=leaf.rgb;
        }
        if(s.material==13u || s.material==32u){
            base*=textureSampleGrad(bark,barkSampler,s.uv,dx,dy).rgb;
        }
        if(s.material==0u || s.material==1u || s.material==10u || s.material==15u || s.material==18u){
            let mat=f32(s.material);
            // Mean colour of each scan until its texture arrives.
            var wood=select(vec3f(.726,.417,.060),vec3f(.425,.393,.350),roughTimberScan(mat));
            if(landing.scans.x>0.){
                let chart=timberChart(s.uv,mat,s.color);
                wood=textureSampleGrad(timber,timberSampler,chart,dx*TIMBER_UV_SCALE,dy*TIMBER_UV_SCALE).rgb;
            }
            base=timberColor(wood,mat,s.color);
        }
        if(landing.scans.y>0. && (s.material==2u || s.material==17u)){
            let chart=fract(s.world.xz*.13)*vec2f(.499,.998)+vec2f(.0005,.001);
            base=textureSampleGrad(ground,groundSampler,chart,sx.xz*vec2f(.06487,.12974),sy.xz*vec2f(.06487,.12974)).rgb;
        }
        if(landing.scans.z>0. && s.material==12u){
            let dip=vec2f(.107,-.081);
            let phase=dot(s.world.xz,vec2f(.0043,.0061));
            let bed=-(s.world.y+dot(s.world.xz,dip)+9.*sin(phase));
            let slope=dip+9.*cos(phase)*vec2f(.0043,.0061);
            let along=vec2f(.59,.81);
            let chart=vec2f(dot(s.world.xz,along)*.0023,bed*.0030)+vec2f(.27,.53);
            let gx=vec2f(dot(sx.xz,along)*.0023,-(sx.y+dot(sx.xz,slope))*.0030);
            let gy=vec2f(dot(sy.xz,along)*.0023,-(sy.y+dot(sy.xz,slope))*.0030);
            let ledges=textureSampleGrad(mountain,mountainSampler,chart,gx,gy).b;
            base*=1.+s.rock*clamp(1.32*(ledges-.43),-.40,.42);
        }
        let range=distance(s.world,landing.eye.xyz);
        let haze=1.-exp(-range*.00020);
        return vec4f(mix(base*s.light,vec3f(.43,.52,.60),haze),1.);
    }
    let ray=normalize(s.world-landing.eye.xyz);
    if(ray.y>=0.){return vec4f(panorama(ray),1.);}
    if(landing.layers.y<.5){return vec4f(.018,.025,.03,1.);}
    let direction=s.world-landing.eye.xyz;
    let run=direction.xz/min(-.0001,direction.y);
    let surface=landing.eye.xz-landing.eye.y*run;
    let scale=-landing.eye.y/min(-.0001,direction.y);
    // Keep the preview independent of the full lake shader while that pipeline links.
    let footprint=scale*max(length(sx.xz-run*sx.y),length(sy.xz-run*sy.y));
    let t=landing.eye.w;
    let phase=vec3f(dot(surface,vec2f(1.4,3.6)),dot(surface,vec2f(-5.7,8.2)),dot(surface,vec2f(6.1,15.3)));
    let chop=cos(phase-t*vec3f(2.7,4.2,5.3))*exp(-footprint*vec3f(1.7,3.4,6.2));
    let slope=vec2f(.016,.041)*chop.x+vec2f(-.025,.036)*chop.y+vec2f(.015,.038)*chop.z;
    let n=normalize(vec3f(-slope.x,1.,-slope.y));let reflected=reflect(ray,n);
    let f=.04+.96*pow(1.-max(0.,dot(-ray,n)),5.);
    return vec4f(mix(vec3f(.105,.205,.205),panorama(reflected),f),1.);
}
