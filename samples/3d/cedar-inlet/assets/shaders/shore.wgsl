// All positions and wavelengths are in metres. One view of the same geometry supplies the lake reflection.
struct Scene {
    viewProjection : mat4x4f,
    eyeTime : vec4f,
    passInfo : vec4f,
    flue : vec4f,
    illumination : vec4f,
    sunDirection : vec4f,
    sunRadiance : vec4f,
    boatPose : vec4f,
    boatMotion : vec4f,
    surveyCenters : vec4f,
    wakeDomain : vec4f,
    swash : vec4f, // Contact field centre in metres, width and seconds since the last update.
    crew : vec4f, // Boarded, hull visible, mirror projection scale, reflection resolution.
    hullState : vec4f,
    paddleGrip : vec4f,
    paddleAngles : vec4f,
    paddleRipples : array<vec4f,8>,
    mammalSlopes : array<vec4f,4>,
    localMaps : vec4f,
    paddlerChest : vec4f,
    shaftWrist : vec4f,
    capWrist : vec4f,
    debugLight : vec4f, // Sky, cloud attenuation, shadows, light shafts.
    atmosphere : vec4f, // Low lake mist and diffuse bounce.
    cloudProjection : mat4x4f, // Capture axes, eye and time for the current cloud view.
    debugLake : vec4f,  // Fish, scene reflections, wake and spray, lakebed (2 when blending over live sand).
    surveyHeights : vec4f, // Near, basin and overhead ground elevations; trees enabled.
    shaftElbow : vec4f,
    capElbow : vec4f,
    bladeTwist : vec2f,
    // Field and map passes use xy for their dimensions. Scene draws use x for the ridge near plane,
    // negative y for Performance shading, z for material relief, and w for the ridge depth convention.
    surfaceRelief : vec4f,
    torch : vec4f, // Forward vector and flashlight state (off, on, on with local shadow map).
    exterior : vec4f, // Linear sky illumination multiplier and night flag.
    landscapeSun : vec4f, // Direction used to capture landscape shadows.
    captureX : vec4f, captureY : vec4f, captureW : vec4f,
    weather : vec4f, // Cloud coverage, clearing angle, wet floor reflection weight, SSAO.
    doorPose : vec4f, // World-space hinge XZ, cosine and sine.
    vegetation : vec4f, // Snow, branch LOD, immersion, squared wave range (-1 disables bed clipping).
    basinBedCenter : vec4f, // XZ origin of the independent 1280 metre lakebed survey.
};
@group(0) @binding(0) var<uniform> scene : Scene;
@group(1) @binding(0) var cedar : texture_2d<f32>;
@group(1) @binding(1) var woodSampler : sampler;
@group(1) @binding(2) var distantDepth : texture_2d<f32>;
@group(1) @binding(3) var distantSampler : sampler;
@group(1) @binding(4) var floorMap : texture_2d<f32>;
@group(1) @binding(5) var floorSampler : sampler;
@group(1) @binding(6) var geology : texture_2d<f32>;
@group(1) @binding(7) var stoneSampler : sampler;
@group(1) @binding(8) var needles : texture_2d<f32>;
@group(1) @binding(9) var leafSampler : sampler;
@group(1) @binding(10) var landscape : texture_2d<f32>;
@group(1) @binding(11) var skySampler : sampler;
@group(1) @binding(12) var bark : texture_2d<f32>;
@group(1) @binding(13) var barkSampler : sampler;
@group(1) @binding(14) var basin : texture_2d<f32>;
@group(1) @binding(15) var basinSampler : sampler;
@group(1) @binding(16) var reflection : texture_2d<f32>;
@group(1) @binding(17) var lakeSampler : sampler;
@group(1) @binding(18) var shadows : texture_2d<f32>;
@group(1) @binding(19) var shadowSampler : sampler;

@group(1) @binding(20) var stoneColor : texture_2d<f32>;
@group(1) @binding(21) var rockSampler : sampler;
@group(1) @binding(22) var detail : texture_2d<f32>;
@group(1) @binding(23) var detailSampler : sampler;
@group(1) @binding(24) var canopy : texture_2d<f32>;
@group(1) @binding(25) var canopySampler : sampler;

@group(1) @binding(26) var irradianceMap : texture_2d<f32>;
@group(1) @binding(27) var irradianceSampler : sampler;
@group(1) @binding(28) var specularMap : texture_2d<f32>;
@group(1) @binding(29) var specularSampler : sampler;
@group(1) @binding(30) var brdfMap : texture_2d<f32>;
@group(1) @binding(31) var brdfSampler : sampler;

// Packed scenery is already in world space. It has no instance stream.
struct WorldVertex {
    @location(0) position : vec3f,
    @location(1) packedNormal : vec4f,
    @location(2) uv : vec2f,
    @location(3) paint : vec4f,
};
struct Input {
    @location(0) position : vec3f,
    @location(1) packedNormal : vec4f,
    @location(2) uv : vec2f,
    @location(3) paint : vec4f,
    @location(4) placement : vec4f,
    @location(5) rotation : vec2f,
};
struct Surface {
    @builtin(position) clip : vec4f,
    @location(0) world : vec3f,
    @location(1) normal : vec3f,
    @location(2) uvMaterial : vec3f,
    @location(3) tint : vec3f,
    @location(4) lodPlane : vec3f,
    @location(5) tree : vec4f,
    @location(6) inclination : f32,
};

fn sunlight() -> vec3f { return normalize(scene.sunDirection.xyz); }
fn lightPosition(p : vec3f) -> vec3f {
    let dir = normalize(scene.landscapeSun.xyz);
    let right = normalize(cross(vec3f(0.,1.,0.),dir));
    let up = cross(dir,right);
    let center = vec3f(scene.surveyCenters.x,scene.surveyHeights.x+2.,scene.surveyCenters.y);
    let texel=46./2048.;
    let origin=round(vec2f(dot(center,right),dot(center,up))/texel)*texel;
    return vec3f((vec2f(dot(p,right),dot(p,up))-origin)/23.,.50-dot(p-center,dir)/88.);
}

fn valleyPosition(p:vec3f)->vec3f {
    let dir=normalize(scene.landscapeSun.xyz);let right=normalize(cross(vec3f(0.,1.,0.),dir));let up=cross(dir,right);
    let d=p-vec3f(0.,480.,0.);
    return vec3f(dot(d,right)/10500.,dot(d,up)/10500.,.5-dot(d,dir)/34000.);
}
// Orthographic depth measured from the sky. Retains the height of overhanging limbs and eaves.
fn skyPosition(p:vec3f)->vec3f {
    return vec3f((p.x-scene.localMaps.x)/35.,(p.z-scene.localMaps.y)/35.,(scene.surveyHeights.z+25.-p.y)/30.);
}
fn distantPosition(p:vec3f)->vec3f {
    let dir=normalize(scene.landscapeSun.xyz); let right=normalize(cross(vec3f(0.,1.,0.),dir)); let up=cross(dir,right);
    let d=p-vec3f(scene.surveyCenters.z,scene.surveyHeights.y+14.,scene.surveyCenters.w);
    return vec3f(dot(d,right)/380.,dot(d,up)/380.,.5-dot(d,dir)/1300.);
}
fn flashlightOffset()->vec3f {
    let side=cross(scene.torch.xyz,vec3f(0.,1.,0.));
    return .126*side-.109*cross(side,scene.torch.xyz);
}
// Perspective projection for a 25 metre spot light. Keep linear forward
// distance in the shadow texture for a consistent bias across graphics APIs.
fn beamSpace(p:vec3f)->vec3f {
    let hand=flashlightOffset();
    let f=normalize(scene.torch.xyz-hand*.25);
    let right=normalize(cross(f,vec3f(0.,1.,0.)));
    let delta=p-scene.eyeTime.xyz-hand;
    return vec3f(1.45*vec2f(dot(delta,right),dot(delta,cross(right,f))),dot(delta,f));
}
// One stationary projection covers the whole freight house, even when the
// observer crosses a terrain cascade boundary or looks in from the far bank.
fn freightPosition(p:vec3f)->vec3f {
    let sun=sunlight();
    let right=normalize(cross(vec3f(0.,1.,0.),sun));
    let up=cross(sun,right);
    let d=p-vec3f(-21.,6.,16.);
    return vec3f(dot(d,right)/36.,dot(d,up)/36.,.5-dot(d,sun)/96.);
}

fn depthPosition(p:vec3f)->vec3f {
    if(scene.passInfo.x==12.){return freightPosition(p);}
    if(scene.passInfo.x==8.){return valleyPosition(p);}
    if(scene.passInfo.x==9.){return lightPosition(p);}
    if(scene.passInfo.x==6.) {return vec3f((p.xz-scene.basinBedCenter.xy)/640.,.5-p.y/36.);}
    if(scene.passInfo.x==5.) {return distantPosition(p);}
    if(scene.passInfo.x>3.5) {return vec3f((p.x-scene.localMaps.z)/54.,(p.z-scene.localMaps.w)/54.,.5-p.y/36.);}
    if(scene.passInfo.x>2.5) { return skyPosition(p); }
    return lightPosition(p);
}

fn fromCanoe(v:vec3f)->vec3f {
    let axis=scene.boatPose.zw;
    return vec3f(axis.y*v.x+axis.x*v.z,v.y,-axis.x*v.x+axis.y*v.z);
}
fn canoeLocal(world:vec2f)->vec2f {
    let d=world-scene.boatPose.xy; let axis=scene.boatPose.zw;
    return vec2f(dot(d,vec2f(axis.y,-axis.x)),dot(d,axis));
}
fn hullWave(p:vec2f)->vec3f {
    let uv=(p-scene.wakeDomain.xy)*scene.wakeDomain.z;
    if(scene.wakeDomain.w<.5 || any(abs(uv-.5)>=vec2f(.5))){return vec3f(0.);}
    let halfTexel=vec2f(1.5,.5)/vec2f(textureDimensions(bark,0));
    let at=clamp(uv,halfTexel,1.-halfTexel)*vec2f(1./3.,1.);
    let field=mix(textureSampleLevel(bark,barkSampler,at,0.),
                  textureSampleLevel(bark,barkSampler,at+vec2f(1./3.,0.),0.),scene.wakeDomain.w-1.)*255.;
    return vec3f((256.*field.r+field.g)/32768.-1.,(field.ba-128.)/127.);
}
fn hullBasis()->mat3x3f {
    let side=normalize(vec3f(1.,scene.hullState.y,0.));
    let fore=vec3f(0.,scene.hullState.z,1.);
    let up=normalize(cross(fore,side));
    return mat3x3f(side,up,cross(side,up));
}
fn insideCanoe(world:vec3f)->bool {
    let d=world.xz-scene.boatPose.xy;
    if(scene.crew.y<.5 || dot(d,d)>7.){return false;}
    let flat=canoeLocal(world.xz);
    let p=transpose(hullBasis())*vec3f(flat.x,world.y-scene.hullState.x,flat.y);
    // Follow a section inside the 35 mm shell built by Boathouse.hull.
    let skin=.0175;
    let t=p.z/(5.05-2.*skin)+.5;
    if(t<=skin/5.05 || t>=1.-skin/5.05 || p.y<=-.17+skin){return false;}
    let sheer=.47+.25*pow(abs(2.*t-1.),3.);
    let a=pow(clamp((p.y+.17-skin)/(sheer+.17),0.,1.),1./1.68);
    let width=(.54-skin)*pow(sin(3.14159265*t),.77)*sin(a*1.57079633);
    return abs(p.x-.11*(t-.5))<width;
}
fn paddleRotation(v:vec3f)->vec3f {
    let a=scene.paddleAngles;
    let twist=scene.bladeTwist;
    let across=v.x*twist.y+v.z*twist.x;
    let along=v.z*twist.y-v.x*twist.x;
    let q=vec3f(across,v.y*a.y-along*a.x,v.y*a.x+along*a.y);
    return vec3f(q.x*a.w-q.y*a.z,q.x*a.z+q.y*a.w,q.z);
}

fn jointRotation(q:vec4f,v:vec3f)->vec3f {
    let t=2.*cross(q.xyz,v);
    return v+q.w*t+cross(q.xyz,t);
}

// Shortest-arc rotation between the authored bone and its posed direction.
fn boneRotation(a:vec3f,b:vec3f,v:vec3f)->vec3f {
    let rest=normalize(a);let posed=normalize(b);let axis=cross(rest,posed);
    return v+cross(axis,v)+cross(axis,cross(axis,v))/max(.0001,1.+dot(rest,posed));
}

fn boneFrame(axis:vec3f, across:vec3f)->mat3x3f {
    return mat3x3f(axis,across,cross(axis,across));
}

struct MammalPose { p:vec3f,n:vec3f };
fn jointPose(index:u32,frame:u32)->MammalPose{
    // Each of the 48 poses occupies six rows in the packed gait atlas.
    let pixel=index*2u;
    let pos=vec2i(i32(pixel&1023u),i32(frame*6u+(pixel>>10u)));
    let centre=(vec2f(pos)+.5)/vec2f(1024.,288.);
    let upper=textureSampleLevel(bark,barkSampler,centre,0.);
    let lower=textureSampleLevel(bark,barkSampler,centre+vec2f(1./1024.,0.),0.);
    let p=(upper.rgb*65280.+lower.rgb*255.)/16384.-2.;
    let xy=vec2f(upper.a,lower.a)*2.-1.;var n=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
    if(n.z<0.){n=vec3f((1.-abs(n.yx))*sign(n.xy),n.z);}
    return MammalPose(p,normalize(n));
}
fn sampleGait(index:u32,phase:f32,bank:u32)->MammalPose{
    let clock=fract(phase)*24.;let f=u32(floor(clock));
    let a=jointPose(index,bank+f);let b=jointPose(index,bank+u32((f32(f+1u))%24.));
    return MammalPose(mix(a.p,b.p,fract(clock)),normalize(mix(a.n,b.n,fract(clock))));
}
@vertex fn vertexMain(v:Input)->Surface {
    var o=transformSurface(v,true);
    if(scene.passInfo.x<-.5 && round(o.uvMaterial.z)==40.){
        let p=o.world;
        let t=scene.eyeTime.w;
        let bodyScale=v.placement.w-2.*floor(v.placement.w*.5);
        // Refract the whole animal through one swell tangent. Wavelengths shorter than
        // its body still scatter reflected light on the water without tearing its silhouette.
        let center=v.placement.xyz;
        let swell=windSurface(center.xz,t,fetchExposure(center.xz),.60*bodyScale,vec2f(0.),vec2f(0.));
        let wave=bankSurface(center.xz,t,.60*bodyScale,swell).wind;
        let up=normalize(vec3f(-wave.slope.x,1.,-wave.slope.y));
        let surface=vec3f(center.x,wave.height,center.z);
        let depth=max(.001,(wave.height-center.y)*up.y);
        let eye=scene.eyeTime.xyz-center;
        let along=dot(eye,up);let tangent=eye-along*up;let span2=dot(tangent,tangent);
        let air=max(0.,along-depth);
        var ratio=1./1.333;
        // Apparent depth / real depth = tan(theta_water) / tan(theta_air).
        for(var iter=0;iter<3;iter++){
            let height=air+depth*ratio;
            let cosine=height*inverseSqrt(max(.000001,span2+height*height));
            ratio=cosine*inverseSqrt(1.333*1.333-1.+cosine*cosine);
        }
        let refracted=p+up*(max(0.,dot(surface-p,up))*(1.-ratio));
        o.clip=scene.viewProjection*vec4f(refracted,1.);
    }
    return o;
}

// Use the spare vegetation channels for the receding water levels on
// shores and rocks. Vertex sampling leaves a fragment sampler available
// for the smaller WebGL profiles. Zero encodes a dry vertex.
fn swashAt(p:vec3f)->vec2f {
    if(scene.swash.z<=0. || p.y< -3. || p.y>3.){return vec2f(0.);}
    let uv=(p.xz-scene.swash.xy)/scene.swash.z+.5;
    if(any(abs(uv-.5)>=vec2f(.5))){return vec2f(0.);}
    var levels=washLevels(textureSampleLevel(irradianceMap,irradianceSampler,uv,0.))+1.;
    // In the cove the first pair records sand contact. Vertical rocks still
    // use the second pair's water height, with a narrower band of gloss.
    if(coveWater(p.xz)>0.){levels.x=levels.y-.065;}
    return levels;
}

fn withSwash(surface:Surface)->Surface {
    var o=surface;
    let mat=sceneryMaterial(round(o.uvMaterial.z));
    if(mat==2. || mat==3. || mat==12. || mat==16. || mat==17.){
        o.tree=vec4f(o.tree.x,swashAt(o.world),o.tree.w);
    }
    return o;
}

@vertex fn groundVertex(v:Input)->Surface { return withSwash(transformSurface(v,false)); }
@vertex fn worldGroundVertex(v:WorldVertex)->Surface { return withSwash(worldSurface(v)); }
@vertex fn worldCrownVertex(v:WorldVertex)->Surface { return worldSurface(v); }
@vertex fn sceneryVertex(v:Input)->Surface { return transformSurface(v, false); }
fn plantTexel(uv:vec2f,dx:vec2f,dy:vec2f)->vec4f {
    // Boughs, understory, individual sedge sprays, and grouped fans share one atlas.
    let understory=uv.x<-.5;let sedge=uv.x < -2.5;let grouped=uv.x < -4.5;
    let rows=select(select(768.,512.,sedge),256.,grouped);
    let top=select(select(select(0.,768.,understory),1536.,sedge),2048.,grouped);
    let u=select(select(select(0.,-1.,understory),-3.,sedge),-5.,grouped);
    let scale=vec2f(select(1.,-1.,understory),rows/2304.);
    let chart=uv*scale+vec2f(u,top/2304.);
    return textureSampleGrad(needles,leafSampler,chart,dx*scale,dy*scale);
}
fn fernChart(u:f32)->bool {
    return u>=-2. && u<=-1.5;
}
fn windVisibility(p:vec2f)->f32 {
    return 1.-smoothstep(70.,155.,distance(p,scene.eyeTime.xz));
}
struct PlantBend { delta:vec3f, tilt:vec2f };
fn vegetationPose(p:vec3f,uv:vec2f,mat:f32,wood:f32)->PlantBend {
    var pose=PlantBend(vec3f(0.),vec2f(0.));
    let needle=mat==4. || mat==31.;
    let leaf=mat==9. || ((mat==37. || mat==38.) && (uv.x < -2.5 || fernChart(uv.x)));
    if(!needle && !leaf && wood<=0.){return pose;}
    // The light and bed surveys retain a stable mean silhouette. The two eye views
    // evaluate the same world-space wind before reflection.
    let visibility=windVisibility(p.xz);
    if(visibility<=0. || scene.passInfo.x>=2.){return pose;}
    let t=scene.eyeTime.w;let pressure=windPressure(p.xz,t)*visibility;
    if(leaf){
        var flex=clamp(1.-uv.y,0.,1.);
        if(uv.x < -2.5 && uv.x > -4.5){flex=clamp((.988-fract(2.*uv.y))/.976,0.,1.);}
        let bow=flex*(.28+.72*flex);
        let breeze=WIND_AXIS*(.028*pressure*bow);
        pose.delta=vec3f(breeze.x,0.,breeze.y);
        pose.tilt=WIND_AXIS*(.31*pressure*flex);
    }else{
        let bend=WIND_AXIS*(wood*pressure);
        let flutter=select(0.,.065*visibility*uv.x*uv.x*(.34+.66*abs(pressure))
                *sin(3.85*t+dot(p,vec3f(.78,.81,-.40))),needle);
        pose.delta=vec3f(bend.x-.34*flutter,flutter*.63,bend.y+.94*flutter);
        pose.tilt=WIND_AXIS*(min(wood,.8)*.13*pressure)+vec2f(-.34,.94)*(flutter*2.);
    }
    return pose;
}
fn birdRotate(v:vec2f,a:f32)->vec2f {
    let c=cos(a);let s=sin(a);return vec2f(c*v.x-s*v.y,s*v.x+c*v.y);
}
struct BirdVertex { p:vec3f, n:vec3f, uv:vec2f, part:f32, opacity:f32 };
fn poseBird(v:Input, normal:vec3f)->BirdVertex {
    let code=vec2u(v.uv);
    let part=code.y>>20u;
    let uv=vec2f(code&vec2u(255u))/255.;
    let folded=vec3f(f32((code.x>>8u)&511u)*(2./511.)-1.,
        f32((code.x>>17u)|(((code.y>>18u)&3u)<<7u))/511.-.18,
        f32((code.y>>8u)&1023u)*(3./1023.)-1.5);
    let pose=vec2u(v.rotation);
    let poseBits=u32(floor(v.placement.w*.5));
    let scale=(v.placement.w-2.*f32(poseBits))*.125;
    let heading=f32(pose.x&4095u)*(6.2831853/4096.);
    let pitch=f32(pose.x>>12u)*(2.6/1023.)-1.3;
    let bank=f32(poseBits>>6u)*(2.4/255.)-1.2;
    let phase=f32(pose.y&1023u)*(6.2831853/1024.);
    let fold=f32((pose.y>>10u)&127u)/127.;
    let beat=f32(pose.y>>17u)/63.;
    var p=v.position;var n=normal;
    if(part==1u || part==7u){
        let side=sign(p.x);let span=max(0.,abs(p.x)-.11);
        let inner=side*(.10+beat*(.19+.85*sin(phase)))*(1.-fold);
        let outer=side*beat*(.13+.45*sin(phase-.92))*(1.-fold);
        // The wrist lags the powered inner wing; fold the primaries together along the flank.
        let wrist=vec2f(side*.62,.36);
        let weight=smoothstep(.32,.83,span);
        let hand=wrist+birdRotate(p.xy-wrist,outer*weight);
        let shoulder=vec2f(side*.11,.32);
        let flap=shoulder+birdRotate(hand-shoulder,inner);
        p=mix(vec3f(flap,p.z),folded,fold);
        let wingNormal=birdRotate(n.xy,inner+outer*weight-side*1.16*fold);
        n=vec3f(wingNormal,n.z);
    }else if(part==2u || part==5u){
        p=mix(p,folded,select(fold,smoothstep(.03,.35,fold),part==5u));
    }
    if(part!=5u && fold>0.){
        // Lift the breast around the hip, leaving the weight on the planted feet.
        let hip=vec2f(-.015,.163);
        let seated=hip+birdRotate(p.zy-hip,.34*fold);
        p=vec3f(p.x,seated.y,seated.x);
        let tilted=birdRotate(n.zy,.34*fold);
        n=vec3f(n.x,tilted.y,tilted.x);
        if(part==0u || part==3u || part==4u || part==6u){
            let watch=scene.eyeTime.w+dot(v.placement.xz,vec2f(.67,1.12));
            let neck=smoothstep(.14,.32,v.position.z);
            let angle=.18*fold*neck*(sin(.93*watch)+.41*sin(1.7*watch));
            let head=vec2f(0.,.22)+birdRotate(p.xz-vec2f(0.,.22),angle);
            let headNormal=birdRotate(n.xz,angle);
            p=vec3f(head.x,p.y,head.y);n=vec3f(headNormal.x,n.y,headNormal.y);
        }
    }
    let right=vec3f(cos(heading),0.,-sin(heading));
    let forward=vec3f(sin(heading)*cos(pitch),sin(pitch),cos(heading)*cos(pitch));
    let up=cross(forward,right);
    let basis=mat3x3f(right*cos(bank)+up*sin(bank),up*cos(bank)-right*sin(bank),forward);
    return BirdVertex(v.placement.xyz+basis*p*scale,basis*n,uv,f32(part),1.-f32(poseBits&63u)/63.);
}

fn surfaceNormal(encoded:vec4f)->vec3f {
    let xy=(encoded.xz*65280.+encoded.yw*255.)/65535.*2.-1.;
    var n=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
    if(n.z<0.){n=vec3f((1.-abs(xy.yx))*select(vec2f(-1.),vec2f(1.),xy>=vec2f(0.)),n.z);}
    return normalize(n);
}

fn swingDoor(v:vec3f,origin:vec2f)->vec3f {
    let t=v.xz-origin;
    let r=origin+scene.doorPose.z*t+scene.doorPose.w*vec2f(t.y,-t.x);
    return vec3f(r.x,v.y,r.y);
}

struct DecodedSurface { surface:Surface, bend:f32 };
fn decodeSurface(vertex:WorldVertex)->DecodedSurface {
    var v=vertex;
    var o : Surface;
    let surfaceCode=round(255.*v.paint.a);
    if(surfaceCode>=90. && surfaceCode<=92.){v.position=swingDoor(v.position,scene.doorPose.xy);}
    var uvMaterial=vec3f(v.uv,timberMaterial(surfaceCode));
    o.normal=surfaceNormal(v.packedNormal);
    let species=floor(uvMaterial.z+.5);
    var woodBend=0.;
    if((species==4. || species==13. || species==31. || species==32.) && uvMaterial.x>12.){
        let band=floor((uvMaterial.x+2.)/16.);
        woodBend=(band-1.)/128.;
        uvMaterial.x-=band*16.;
    }
    var tint=v.paint.rgb;
    o.inclination=2.;
    o.lodPlane=vec3f(0.,0.,1.);
    if(surfaceCode>=64. && surfaceCode<72.){
        let corner=(surfaceCode-64.)%4.;
        o.lodPlane=vec3f(corner%2.,floor(corner*.5),-1.);
    }else if(surfaceCode==72.){o.lodPlane.z=-2.;}
    if(species==12.){
        let soilAndShade=round(tint.b*255.);
        tint.b=floor(soilAndShade/8.)/31.;
        o.inclination=(soilAndShade%8.)/7.;
    }
    o.world=v.position;
    o.uvMaterial=uvMaterial;
    o.tint=tint;
    return DecodedSurface(o,woodBend);
}

// Ground, buildings and individually authored vegetation have no placement,
// scale or rig. Keep their positions independent of the prototype stream.
fn worldSurface(v:WorldVertex)->Surface {
    let data=decodeSurface(v);
    var o=data.surface;
    let wind=vegetationPose(o.world,o.uvMaterial.xy,o.uvMaterial.z,data.bend);
    o.world+=wind.delta;
    o.normal.y-=dot(o.normal.xz,wind.tilt);
    let renderY=select(o.world.y,-o.world.y,scene.passInfo.x==1.);
    o.clip=scene.viewProjection*vec4f(o.world.x,renderY,o.world.z,1.);
    return o;
}

@vertex fn worldSurveyVertex(v:WorldVertex)->Surface {
    var o=decodeSurface(v).surface;
    if(scene.passInfo.x==11.){
        let q=beamSpace(o.world);
        let z=scene.passInfo.z*q.z+(scene.passInfo.w-scene.passInfo.z)*(q.z-.04)*(25./24.96);
        o.clip=vec4f(q.xy,z,q.z);
    }else{
        let q=depthPosition(o.world);
        o.clip=vec4f(q.xy,mix(scene.passInfo.z,scene.passInfo.w,q.z),1.);
    }
    return o;
}

fn transformSurface(inputVertex:Input, animated:bool)->Surface {
    var v=inputVertex;
    let data=decodeSurface(WorldVertex(v.position,v.packedNormal,v.uv,v.paint));
    var o=data.surface;
    v.position=o.world;
    var authoredNormal=o.normal;
    var uvMaterial=o.uvMaterial;
    var woodBend=data.bend;
    let tint=o.tint;
    let species=floor(uvMaterial.z+.5);
    let fittedCover=species>=37. && species<=39. && v.rotation.y>2048.;
    let fittedStone=(species==35. || species==36.) && v.rotation.y>2048.;
    let shoreProp=(fittedStone || species==13. || species==16.) && v.rotation.y>2048. && v.rotation.x<0.;
    let looseStone=fittedStone && v.rotation.x>=8.;
    let beddedStone=fittedStone && !shoreProp && !looseStone;
    let fittedFern=fittedCover && fernChart(v.uv.x);
    let meadow=fittedCover && v.rotation.x>12.5;
    let floorInstance=looseStone || (fittedCover && v.rotation.x>4.);
    var rotation=select(v.rotation,normalize(v.rotation),animated && species>=40.);
    var grade=vec2f(0.);
    if(fittedCover || fittedStone || shoreProp){
        let angle=v.rotation.x-select(select(0.,-8.,shoreProp),select(8.,16.,meadow),floorInstance);
        rotation=vec2f(cos(angle),sin(angle));
        grade=(vec2f(v.rotation.y%2048.,floor(v.rotation.y/2048.))-1024.)/512.;
    }
    let firInstance=species>=30. && species<=32.;
    let form=select(0.,floor((rotation.x+1.5)*.25),firInstance);
    let c=rotation.x-4.*form; let s=rotation.y;
    let position=v.position;
    var stand=0.;var crownWidth=1.;
    if(firInstance){
        stand=.5+.5*sin(dot(v.placement.xz,vec2f(.012,.016))+.7*sin(v.placement.z*.027));
        crownWidth=.78+.27*stand+.17*c*c;
        if(species!=30.){
            authoredNormal=normalize(authoredNormal/vec3f(crownWidth,1.,crownWidth));
        }
    }
    let local=vec3f(c*position.x-s*position.z,position.y,s*position.x+c*position.z)*vec3f(crownWidth,1.,crownWidth);
    let wildlife=species>=40. && species<=43.;
    let hiddenSteps=select(0.,floor(v.placement.w*.5),wildlife);
    let bodyScale=v.placement.w-2.*hiddenSteps;
    var p = v.placement.xyz+local*bodyScale;
    var normal=vec3f(c*authoredNormal.x-s*authoredNormal.z,authoredNormal.y,s*authoredNormal.x+c*authoredNormal.z);
    if(beddedStone){
        o.inclination=-1.;
        let up=normalize(vec3f(-grade.x,1.,-grade.y));
        let axis=vec3f(up.z,0.,-up.x);
        p=v.placement.xyz+bodyScale*(local+cross(axis,local)+cross(axis,cross(axis,local))/(1.+up.y));
        normal+=cross(axis,normal)+cross(axis,cross(axis,normal))/(1.+up.y);
    }
    if(fittedCover || shoreProp || looseStone){
        if(fittedFern){
            // V follows the midrib from root to tip on both meshes. Change the arch
            // per placement while the stem stays rooted in the same soil plane.
            let arch=1.+.23*(c*c-s*s)*(1.-v.uv.y);
            p.y+=local.y*(arch-1.)*bodyScale;
            normal.y/=arch;
        }
        p.y+=dot(local.xz,grade)*bodyScale;
        normal=normalize(normal-vec3f(grade.x,0.,grade.y)*normal.y);
    }
    let mat = floor(uvMaterial.z+.5);
    let t = scene.eyeTime.w;
    let isCrew=mat>=24. && mat<=26.;
    let onBoat=animated && (mat==7 || mat==11 || mat==23 || isCrew);
    o.tree=vec4f(0.);
    if(floorInstance){
        let range=distance(v.placement.xyz,scene.eyeTime.xyz);
        o.tree.w=select(smoothstep(29.,43.,range),smoothstep(40.,62.,range),meadow);
    }
    if(animated && mat==34){
        let centre=v.placement.xyz;
        let eye=vec3f(scene.eyeTime.x,select(scene.eyeTime.y,-scene.eyeTime.y,scene.passInfo.x==1.),scene.eyeTime.z);
        let dir=normalize(eye-centre);
        let right=normalize(vec3f(dir.z+.00001,0.,-dir.x));
        let up=cross(dir,right);
        let pixels=scene.hullState.w/max(.2,distance(centre,eye));
        let puff=v.placement.w>.05;
        let age=floor(v.rotation.y/32.)/127.;
        let radius=max(v.placement.w*select(1.,.57+1.28*age,puff),.72/pixels);
        let speeds=vec2f(v.rotation.x%256.,floor(v.rotation.x/256.));
        let velocity=vec3f((speeds.x-128.)/12.,v.rotation.y%32.-16.,(speeds.y-128.)/12.);
        let travel=velocity-dir*dot(velocity,dir);
        let axis=normalize(travel+.0001*up);
        p=centre+cross(axis,dir)*radius*v.position.x+axis*(radius+min(.040,length(travel)*.0045))*v.position.y;
        o.tree=vec4f(age,min(1.,v.placement.w/radius),length(velocity),select(0.,1.,puff));
    }
    if(firInstance){
        let center=v.placement.xyz+vec3f(0.,8.*v.placement.w,0.);
        let treeEye=vec3f(scene.eyeTime.x,select(scene.eyeTime.y,-scene.eyeTime.y,scene.passInfo.x==1.),scene.eyeTime.z);
        let pixels=16.*v.placement.w*scene.hullState.w*scene.vegetation.y/max(1.,distance(treeEye,center));
        let staticCard=scene.passInfo.x==5. || scene.passInfo.x==8.;
        let fade=select(select(1.-smoothstep(FIR_BLEND.x,FIR_BLEND.y,pixels),0.,scene.passInfo.x>=2.),1.,staticCard);
        o.tree=vec4f(fade,0.,c,s);
        if(mat==30){
            if(scene.passInfo.x<1.5){o.tree.x*=smoothstep(FIR_FADE_START,4.6,pixels);}
            // Whole cards outside the fade need no rotation, atlas lookup or wind.
            if(o.tree.x<=0.){o.clip=vec4f(2.,2.,2.,1.);return o;}
            var ray=normalize(treeEye-center);
            if(scene.passInfo.x==2. || staticCard){ray=sunlight();}
            let face=normalize(ray.xz+vec2f(.00001,0.));
            let right=vec3f(face.y,0.,-face.x);
            let up=cross(ray,right);
            normal=ray*v.placement.w;
            let cardUv=firCardUv(v.uv,form);
            uvMaterial.x=cardUv.x;uvMaterial.y=cardUv.y;
            let frame=(cardUv-.5)*FIR_FRAME;
            p=center+v.placement.w*(right*(crownWidth*frame.x)+up*frame.y);
            o.inclination=clamp(2.+asin(clamp(ray.y,-1.,1.))/.65449847,0.,4.);
            let theta=atan2(face.x*c+face.y*s,-face.x*s+face.y*c);
            o.tree.y=(form+fract(theta/6.283185+1.))*FIR_ANGLES;
            let h=clamp((p.y-v.placement.y)/(16.*v.placement.w),0.,1.);
            woodBend=.704*h*h;
        }
        let lean=vec2f(.048*c+.018*stand,.040*s-.015*stand);
        p+=vec3f(lean.x,0.,lean.y)*(p.y-v.placement.y);
        if(mat!=30.){normal.y-=dot(normal.xz,lean);}
    }
    if(mat>=37 && mat<=39){
        let pixels=v.placement.w*scene.hullState.w/max(.05,distance(v.placement.xyz,scene.eyeTime.xyz));
        let detail=select(smoothstep(12.,25.,pixels),smoothstep(36.,66.,pixels),meadow);
        o.tree.x=select(detail,select(0.,1.,scene.passInfo.x==3. || scene.passInfo.x==9.),scene.passInfo.x>1.5);
    }
    if(mat==35 || mat==36){
        let projected=v.placement.w*scene.hullState.w/max(.05,distance(v.placement.xyz,scene.eyeTime.xyz));
        // The CPU submits exactly one rock mesh in a light or lake-bed projection.
        // Both the vertex and fragment coverage tests must accept that whole mesh.
        o.tree.x=select(smoothstep(46.,96.,projected),select(0.,1.,mat==35.),scene.passInfo.x>1.5);
    }
    // The static shadow and overhead maps use the reduced ground-cover meshes.
    if((floorInstance || beddedStone) && scene.passInfo.x>1.5){o.tree.x=0.;}
    // Coverage is constant across a placement at either end of the LOD blend.
    // Clip these triangles before the vertex projection and the alpha-tested fragment pass.
    if (((mat==31. || mat==32.) && o.tree.x>=1.)
        || ((mat==35. || mat==38. || mat==39.) && o.tree.x<=0.)
        || ((mat==36. || mat==37.) && o.tree.x>=1.)
        || (floorInstance && scene.passInfo.x<1.5 && o.tree.w>=1.)) {
        o.clip=vec4f(2.,2.,2.,1.);return o;
    }
    if(animated && mat==41.){
        let bird=poseBird(v,authoredNormal);
        p=bird.p;normal=bird.n;uvMaterial=vec3f(bird.uv,mat);
        o.tree=vec4f(bird.opacity,bird.part,0.,0.);
    }else if(animated && mat>=40 && mat<=43){
        let phase=(length(v.rotation)-2.)*6.283185;
        var body=v.position;var bn=authoredNormal;
        if(mat==40){
            let weight=smoothstep(.025,.32,-body.z);
            let bend=.32*sin(phase+body.z*6.5)*weight;
            let pivot=vec2f(0.,-.045);
            let tail=body.xz-pivot;
            body=vec3f(pivot.x+cos(bend)*tail.x+sin(bend)*tail.y,body.y,pivot.y-sin(bend)*tail.x+cos(bend)*tail.y);
            bn=vec3f(cos(bend)*bn.x+sin(bend)*bn.z,bn.y,-sin(bend)*bn.x+cos(bend)*bn.z);
        }else{
            let hinge=select(.0018,.0006,mat==43);
            let wing=max(0.,abs(body.x)-hinge);let side=sign(body.x);
            if(wing>0. && (mat!=43 || body.y>=.0004)){
                let angle=select(.68+.83*sin(phase),.21+.54*sin(phase),mat==43)*side;
                let dx=side*wing;
                body=vec3f(side*hinge+dx*cos(angle)-body.y*sin(angle),dx*sin(angle)+body.y*cos(angle),body.z);
                bn=vec3f(bn.x*cos(angle)-bn.y*sin(angle),bn.x*sin(angle)+bn.y*cos(angle),bn.z);
            }
        }
        p=v.placement.xyz+vec3f(c*body.x-s*body.z,body.y,s*body.x+c*body.z)*bodyScale;
        o.tree.x=1.-hiddenSteps/63.;
        normal=vec3f(c*bn.x-s*bn.z,bn.y,s*bn.x+c*bn.z);
    }
    if(animated && (mat==44. || mat==45.)){
        let id=u32(round(v.paint.rgb.b*255.))+256u*u32(round(v.paint.rgb.g*255.));
        let cycle=max(0.,length(v.rotation)-2.);let weight=clamp(floor(cycle+.00001)/31.,0.,1.);
        let animal=floor(v.placement.w*.5);let scale=v.placement.w-2.*animal;
        let walk=sampleGait(id,fract(cycle),0u);let idle=sampleGait(id,t*.26+scale,24u);
        let body=mix(idle.p,walk.p,weight);let bn=normalize(mix(idle.n,walk.n,weight));
        let pair=scene.mammalSlopes[u32(animal*.5)];
        var slope=pair.xy; if((u32(animal)&1u)!=0u){slope=pair.zw;}
        let up=normalize(vec3f(-slope.x,1.,-slope.y));
        let forward=normalize(vec3f(-s,dot(slope,vec2f(-s,c)),c));
        let basis=mat3x3f(cross(up,forward),up,forward);
        p=v.placement.xyz+basis*body*scale;normal=basis*bn;
    }
    if (onBoat) {
        if(mat==23){
            p=paddleRotation(p)+scene.paddleGrip.xyz;
            normal=paddleRotation(normal);
        } else if(mat>=24 && mat<=26){
            let hip=vec3f(0.,.51018,-1.27);
            let neck=vec3f(0.,1.13584,-1.28218);
            let spineWeight=smoothstep(.51,.98,p.y);
            let spine=normalize(mix(vec4f(0.,0.,0.,1.),scene.paddlerChest,spineWeight));
            let neckWeight=smoothstep(1.105,1.195,p.y);
            let gaze=neckWeight*scene.paddleGrip.w;
            let nod=neckWeight*(-.085*scene.boatMotion.w*cos(scene.boatMotion.z-.35)+.015*sin(t*1.51));
            let headRotation=mat3x3f(vec3f(cos(gaze),0.,-sin(gaze)),
                vec3f(sin(gaze)*sin(nod),cos(nod),cos(gaze)*sin(nod)),
                vec3f(sin(gaze)*cos(nod),-sin(nod),cos(gaze)*cos(nod)));
            let side=select(-1.,1.,p.x>0.);
            let workingSide=sign(scene.paddleAngles.z);
            let shaft=side==workingSide;
            let armElbow=select(scene.capElbow,scene.shaftElbow,shaft);
            let clavicle=vec3f(-.24*side,.12,1.)*armElbow.w;
            let collarWeight=smoothstep(.045,.21,abs(p.x))*smoothstep(.79,1.03,p.y)*(1.-smoothstep(1.08,1.14,p.y));
            let bodyPos=hip+jointRotation(spine,neck+headRotation*(p-neck)-hip+clavicle*collarWeight);
            let bodyNormal=jointRotation(spine,headRotation*normal);
            if(dot(v.paint.rgb,vec3f(1.))>.0001){
                let restShoulder=vec3f(side*.21037,1.04311,-1.29539);
                let shoulder=hip+jointRotation(scene.paddlerChest,restShoulder-hip+clavicle);
                let restElbow=vec3f(side*.41615,.84487,-1.28921);
                let restWrist=vec3f(side*.58765,.66057,-1.18911);
                let targetWrist=select(scene.capWrist,scene.shaftWrist,shaft);
                let wrist=targetWrist.xyz;
                let knuckles=paddleRotation(select(vec3f(workingSide,0.,0.),vec3f(0.,1.,0.),shaft));
                let splay=sin(targetWrist.w);
                let handDir=paddleRotation(vec3f(select(0.,-workingSide*splay,shaft),select(splay,0.,shaft),cos(targetWrist.w)));
                let palmNormal=cross(knuckles,handDir);
                let upper=restElbow-restShoulder;let fore=restWrist-restElbow;
                let elbow=armElbow.xyz;
                let restSpan=normalize(vec3f(-side*.00144,.00854,.06472));
                let restHand=vec3f(side*.054,-.071,.022);
                let restDir=normalize(restHand-restSpan*dot(restHand,restSpan));
                let handRotation=mat3x3f(knuckles,handDir,palmNormal)*
                    transpose(mat3x3f(restSpan,restDir,cross(restSpan,restDir)));
                let restHinge=normalize(cross(upper,fore));
                let hinge=normalize(cross(elbow-shoulder,wrist-elbow));
                let upperRotation=boneFrame(normalize(elbow-shoulder),hinge)*transpose(boneFrame(normalize(upper),restHinge));
                let foreAxis=normalize(wrist-elbow);
                // Forearm roll builds from the elbow to the cuff as the palm turns on the grip.
                let wristHinge=boneRotation(handRotation*fore,foreAxis,handRotation*restHinge);
                let roll=atan2(dot(cross(hinge,wristHinge),foreAxis),dot(hinge,wristHinge));
                let twist=roll*smoothstep(.08,.91,dot(p-restElbow,fore)/dot(fore,fore));
                let across=hinge*cos(twist)+cross(foreAxis,hinge)*sin(twist);
                let foreRotation=boneFrame(foreAxis,across)*transpose(boneFrame(normalize(fore),restHinge));
                let upperPos=shoulder+upperRotation*(p-restShoulder);
                let forePos=elbow+foreRotation*(p-restElbow);
                let palmPos=wrist+handRotation*(p-restWrist);
                let weights=v.paint.rgb/max(1.,dot(v.paint.rgb,vec3f(1.)));
                let torso=max(0.,1.-dot(weights,vec3f(1.)));
                p=bodyPos*torso+upperPos*weights.x+forePos*weights.y+palmPos*weights.z;
                normal=normalize(bodyNormal*torso+upperRotation*normal*weights.x
                        +foreRotation*normal*weights.y+(handRotation*normal)*weights.z);
            } else {
                p=bodyPos;
                normal=bodyNormal;
            }
        }
        let basis=hullBasis();
        normal=fromCanoe(basis*normal);
        p=fromCanoe(basis*p)+vec3f(scene.boatPose.x,scene.hullState.x,scene.boatPose.y);
    }
    let wind=vegetationPose(p,uvMaterial.xy,mat,woodBend*bodyScale);
    p+=wind.delta;
    if(fittedCover){p.y+=dot(grade,wind.delta.xz);}
    if(mat!=30.){normal.y-=dot(normal.xz,wind.tilt);}
    var renderPosition = p;
    if (scene.passInfo.x>.5 && scene.passInfo.x<1.5) { renderPosition.y = -p.y; }
    o.clip = scene.viewProjection * vec4f(renderPosition,1.);
    if(scene.passInfo.x>1.5) {
        let q=depthPosition(p);
        o.clip=vec4f(q.xy,mix(scene.passInfo.z,scene.passInfo.w,q.z),1.);
    }
    if(mat==21 && scene.illumination.w<.002) { o.clip=vec4f(2.,2.,2.,1.); }
    if((onBoat && (scene.passInfo.x>=3.)) ||
       (isCrew && scene.crew.x==0.)) {
        o.clip=vec4f(2.,2.,2.,1.); // Static canopy and far shadow maps exclude the moving hull.
    }
    if(mat==5) {o.clip=scene.viewProjection*vec4f(renderPosition+scene.eyeTime.xyz,1.);}
    let fir=firInstance;
    if((fir || (mat>=35. && mat<=39.)) && o.tree.x>0. && o.tree.x<1.){
        // A shared plane gives both meshes complementary coverage in object space.
        let centre=v.placement.xyz+vec3f(0.,select(0.,8.*v.placement.w,fir),0.);
        let toEye=eyePosition()-centre;
        let range=max(1.,length(toEye));let facing=toEye/range;
        let right=normalize(vec3f(facing.z+.00001,0.,-facing.x));
        let offset=p-centre;
        let xy=vec2f(dot(offset,right),dot(offset,cross(facing,right)));
        o.lodPlane=vec3f(xy*(select(32.,8.,fir)/v.placement.w),1.-dot(offset,facing)/range);
    }
    o.world=p; o.normal=normal; o.uvMaterial=uvMaterial; o.tint=tint;
    if(firInstance){
        let grove=.5+.5*sin(dot(v.placement.xz,vec2f(.239,.163))+v.placement.z*.013);
        let needlesTint=mix(vec3f(.548,.782,.739),vec3f(1.085,1.095,.678),.32*stand+.32*s*s+.36*grove);
        let height=clamp(v.position.y/16.,0.,1.);
        o.tint*=needlesTint*(.86+.14*smoothstep(.08,.85,height));
    }
    return o;
}

fn nativeUv(ndc : vec2f) -> vec2f {
    return vec2f(.5+.5*ndc.x,.5+.5*ndc.y*scene.passInfo.y);
}
// The panorama's alpha stores sunlight reaching the cloud base over a periodic 6.144 km tile.
fn cloudLight(p:vec3f)->f32 {
    if(scene.debugLight.y<.5 || scene.weather.x<=0.){return 1.;}
    let sun=scene.sunDirection.xyz;
    let base=p.xz+sun.xz*(max(0.,940.-p.y)/sun.y);
    let morning=scene.sunDirection.w>.25;
    let uv=fract((base*cloudScale(morning).xz+cloudOffset(scene.eyeTime.w,morning))/6144.);
    let light=textureSampleLevel(landscape,skySampler,uv,0.).a;
    var mask=1.;
    if(scene.weather.y>0.){
        let fromEye=vec3f(base.x,940.,base.y)-scene.eyeTime.xyz;
        mask=cloudMask(dot(normalize(fromEye),sun),scene.weather.y);
    }
    return mix(1.,light,mask*(1.-smoothstep(940.,cloudTop(morning),p.y)));
}

fn shadowTap(offset:vec2f, uv:vec2f, radius:f32, depth:f32)->f32 {
    let pair=textureSampleLevel(shadows,shadowSampler,uv+offset*radius,0.).rg;
    return smoothstep(depth-.0013,depth-.00032,pair.x+pair.y/255.);
}
fn terrainShadow(p : vec3f, n : vec3f) -> f32 {
    if(scene.debugLight.z<.5 || scene.sunRadiance.x==0.){return 1.;}
    let q=lightPosition(p+n*.015);
    let outer=distantPosition(p+n*.20);
    let midExtent=max(max(abs(outer.x),abs(outer.y)),abs(outer.z-.5)*2.);
    let valley=valleyPosition(p+n*1.2);
    var mountain=1.;
    if((midExtent>.75 || outer.z<.01 || outer.z>.99) && all(abs(valley.xy)<vec2f(.998))){
        let resolution=vec2f(textureDimensions(basin,0));let coord=nativeUv(valley.xy)*resolution-.5;let base=floor(coord);let f=fract(coord);
        var weighted=0.;
        for(var i=0;i<4;i++){let corner=vec2f(fract(f32(i)*.5)*2.,floor(f32(i)*.5));let weight=mix(1.-f,f,corner);
            let terrainDepth=textureSampleLevel(basin,basinSampler,(base+corner+.5)/resolution,0.).rg;
            weighted+=weight.x*weight.y*smoothstep(valley.z-.00025,valley.z-.00008,terrainDepth.x+terrainDepth.y/255.);
        }
        mountain=weighted;
    }
    var distant=mountain;
    if (max(max(abs(q.x),abs(q.y)),abs(q.z-.5)*2.)>.82 && all(abs(outer.xy)<vec2f(.996)) && outer.z>0. && outer.z<1.) {
        // Filter comparisons at the four surrounding texel centres, not
        // the packed depths. Equal weights leave moving half-metre steps.
        let texel=nativeUv(outer.xy)*2048.-.5;
        let anchor=floor(texel);
        let f=fract(texel);
        var lit=0.;
        for(var tap=0;tap<4;tap++) {
            let corner=vec2f(fract(f32(tap)*.5)*2.,floor(f32(tap)*.5));
            let depth=textureSampleLevel(distantDepth,distantSampler,(anchor+corner+.5)/vec2f(4096.,2048.),0.).rg;
            let weight=mix(1.-f,f,corner);
            lit+=weight.x*weight.y*smoothstep(outer.z-.00075,outer.z-.00023,depth.x+depth.y/255.);
        }
        distant=mix(lit,mountain,smoothstep(.76,.99,midExtent));
    }
    let extent=max(max(abs(q.x),abs(q.y)),abs(q.z-.5)*2.);
    if (extent>.993 || q.z<0. || q.z>1.) { return distant; }
    let uv=nativeUv(q.xy);
    let center=textureSampleLevel(shadows,shadowSampler,uv,0.).rg;
    let separation=max(0.,(q.z-center.x-center.y/255.)*88.);
    // The solar disk subtends about half a degree. Widen the filter away from contact.
    let radius=clamp(.021+separation*.00465,.028,.12)/46.;
    if(scene.surfaceRelief.y<0.){
        let visible=smoothstep(q.z-.0013,q.z-.00032,center.x+center.y/255.)
                +shadowTap(vec2f(.27,.66),uv,radius,q.z)+shadowTap(vec2f(-.66,.27),uv,radius,q.z)
                +shadowTap(vec2f(-.27,-.66),uv,radius,q.z)+shadowTap(vec2f(.66,-.27),uv,radius,q.z);
        return mix(visible*.2,distant,smoothstep(.85,.99,extent));
    }
    // Nine fixed golden-angle taps. Keep addresses independent for parallel texture fetches.
    let sum=shadowTap(vec2f(0.23570226, 0.00000000), uv, radius, q.z)
            + shadowTap(vec2f(-0.30102869, 0.27576873), uv, radius, q.z)
            + shadowTap(vec2f(0.04607401, -0.52502854), uv, radius, q.z)
            + shadowTap(vec2f(0.37943309, 0.49489334), uv, radius, q.z)
            + shadowTap(vec2f(-0.69629917, -0.12315624), uv, radius, q.z)
            + shadowTap(vec2f(0.65958708, -0.41959027), uv, radius, q.z)
            + shadowTap(vec2f(-0.22060533, 0.82070428), uv, radius, q.z)
            + shadowTap(vec2f(-0.42076694, -0.81011636), uv, radius, q.z)
            + shadowTap(vec2f(0.91286483, 0.33335004), uv, radius, q.z);
    return mix(sum/9.,distant,smoothstep(.85,.99,extent));
}

fn shadowAt(p:vec3f,n:vec3f)->f32 {return terrainShadow(p,n)*cloudLight(p);}

// Transform a material-space height gradient through the actual surface UV frame.
fn bump(n:vec3f, px:vec3f, py:vec3f, uvx:vec2f, uvy:vec2f, slope:vec2f)->vec3f {
    let bx=cross(py,n);
    let by=cross(n,px);
    let tangent=bx*uvx.x+by*uvy.x;
    let bitangent=bx*uvx.y+by*uvy.y;
    let scale=inverseSqrt(max(.000000001,max(dot(tangent,tangent),dot(bitangent,bitangent))));
    let handedness=sign(dot(cross(px,py),n));
    return normalize(n-(tangent*slope.x+bitangent*slope.y)*scale*handedness);
}
fn linear(rgb:vec3f)->vec3f {
    return select(rgb/12.92,pow((rgb+vec3f(.055))/1.055,vec3f(2.4)),rgb>vec3f(.04045));
}
fn skyUv(ray:vec3f)->vec2f {
    let meridian=select(-ray.z,1.,dot(ray.xz,ray.xz)<1e-10);
    return vec2f(fract(atan2(ray.x,meridian)/6.283185+.546+scene.sunDirection.w),clamp(.5-asin(clamp(ray.y,-1.,1.))/3.141593,.001,.999));
}
fn solarDisc(mu:f32)->f32 {
    let forward=max(mu,0.);
    return smoothstep(.999982,.999995,mu)+.052*pow(forward,872.)+.009*pow(forward,142.);
}
fn panorama(ray:vec3f,lod:f32)->vec3f {
    if(scene.debugLight.x<.5){return vec3f(.018,.025,.03);}
    let direction=skyUv(ray);
    let sample=textureSampleLevel(landscape,skySampler,vec2f(direction.x,clamp(2.*direction.y,.001,.999)),lod);
    let radiance=(exp2(sample.rgb*4.)-vec3f(1.))*scene.exterior.rgb;
    let mu=dot(ray,sunlight());
    // Resolve the solar disc at the output pixel, even when looking closely at the sky.
    if(mu<.94){return radiance*.96;}
    return radiance*.96+scene.sunRadiance.rgb*(3.25*solarDisc(mu)*cloudLight(scene.eyeTime.xyz));
}
// Visibility at a point in the air. One depth lookup suffices per integration sample.
fn airSun(p:vec3f)->f32 {
    let cloud=cloudLight(p);
    if(scene.debugLight.z<.5){return cloud;}
    let close=lightPosition(p);
    if(all(abs(close.xy)<vec2f(.96)) && abs(close.z-.5)<.49){
        let d=textureSampleLevel(shadows,shadowSampler,nativeUv(close.xy),0.).rg;
        return cloud*smoothstep(close.z-.004,close.z,d.r+d.g/255.);
    }
    let mid=distantPosition(p);
    if(all(abs(mid.xy)<vec2f(.98)) && abs(mid.z-.5)<.49){
        let d=textureSampleLevel(distantDepth,distantSampler,nativeUv(mid.xy)*vec2f(.5,1.),0.).rg;
        return cloud*smoothstep(mid.z-.002,mid.z,d.r+d.g/255.);
    }
    let far=valleyPosition(p);
    if(any(abs(far.xy)>vec2f(.99))){return cloud;}
    let d=textureSampleLevel(basin,basinSampler,nativeUv(far.xy),0.).rg;
    return cloud*smoothstep(far.z-.0005,far.z,d.r+d.g/255.);
}
const inletAxis=vec2f(1.,-.20);
const inletBend=11.5;
const inletWidth=35.;
const valleyStart=130.;

fn inletOffset(p:vec2f)->f32 {return dot(p,inletAxis)-88.;}

// Bake advected column density in world space. Each chart has a conservative open-water
// mask. Only the strands drift; the shoreline and the supply of moisture remain fixed.
fn mistColumn(uv:vec2f,local:bool)->vec2f {
    let habitat=textureSampleLevel(cedar,woodSampler,uv,0.);
    let water=select(habitat.a,habitat.b,local);
    if(water<=0.){return vec2f(0.);}
    let p=(uv-.5)*select(12000.,1024.,local);
    let wind=vec2f(dot(p,vec2f(.93,.37)),dot(p,vec2f(-.37,.93)))-vec2f(.65,.045)*scene.eyeTime.w;
    let bend=valueNoise(wind/vec2f(570.,320.));
    let folds=valueNoise(wind/vec2f(440.,124.)+vec2f(bend,1.9*bend));
    let lee=select(habitat.g,habitat.r,local);
    let valley=smoothstep(valleyStart,365.,length(p))*lee;
    let broad=.62*valley*(.12+.88*smoothstep(.24,.80,folds));
    var inlet=0.;
    if(local){
        // A ribbon follows the inlet's fetch offshore. Shorter wind streaks break up its edges.
        let curl=valueNoise(wind/vec2f(106.,61.));
        let threads=valueNoise(wind/vec2f(61.,13.)+vec2f(.7*folds,2.7*curl));
        let across=abs(inletOffset(p)-inletBend*(2.*curl-1.));
        let reach=smoothstep(-171.,-83.,p.y)*(1.-smoothstep(82.,183.,p.y));
        inlet=water*reach*(1.-smoothstep(6.,inletWidth,across))*
              (.035+.73*smoothstep(.25,.79,threads))*(.52+.48*curl);
    }
    return vec2f(broad+inlet,broad*smoothstep(.25,.78,folds)+inlet*.28);
}

// The volume slices are perpendicular to sunlight. A shadow behind a branch
// stays in the same texel in successive slices, including at a grazing sun angle.
fn woodlandCell(q:vec3f)->vec2f {
    let layer=clamp(q.z*.5+.5,0.,1.)*15.;let lo=floor(layer);let hi=min(lo+1.,15.);
    let uv=(clamp(.5+.5*q.xy,vec2f(0.),vec2f(1.))*95.+.5)/96.;
    let a=(vec2f(lo%8.,4.+floor(lo/8.))+uv)/vec2f(8.,6.);
    let b=(vec2f(hi%8.,4.+floor(hi/8.))+uv)/vec2f(8.,6.);
    return mix(textureSampleLevel(canopy,canopySampler,a,0.).rg,
               textureSampleLevel(canopy,canopySampler,b,0.).rg,fract(layer));
}
fn woodlandAir(eye:vec3f,ray:vec3f,range:f32)->vec4f {
    if(scene.debugLight.z<.5){return vec4f(0.,0.,0.,1.);}
    let center=vec3f(scene.localMaps.x,scene.surveyHeights.z+10.,scene.localMaps.y);
    let halfSize=vec3f(35.,15.,35.);
    let safe=select(vec3f(.000001),ray,abs(ray)>vec3f(.000001));
    let a=(center-halfSize-eye)/safe;let b=(center+halfSize-eye)/safe;
    let enter=min(a,b);let leave=max(a,b);
    let start=max(0.,max(enter.x,max(enter.y,enter.z)));let end=min(range,min(leave.x,min(leave.y,leave.z)));
    if(end<=start){return vec4f(0.,0.,0.,1.);}
    let sun=sunlight();let right=normalize(cross(vec3f(0.,1.,0.),sun));let up=cross(sun,right);
    let mu=dot(ray,sun);let extent=vec3f(50.,32.,54.);
    let delta=eye-center;
    let origin=vec3f(dot(delta,right),dot(delta,up),dot(delta,sun))/extent;
    let direction=vec3f(dot(ray,right),dot(ray,up),mu)/extent;
    // Broad and forward aerosol lobes, normalized over solid angle (Henyey-Greenstein).
    let phase=.07958*(.55+.45*(1.-.42*.42)/pow(1.+.42*.42-.84*mu,1.5));
    let beam=scene.sunRadiance.rgb*phase*cloudLight(eye+ray*(.5*(start+end)));
    let fill=vec3f(.021,.028,.038)*scene.exterior.rgb;
    var light=vec3f(0.);var through=1.;var t=start;
    // Stable integration planes stay fixed in the forest when the canoe translates.
    let axis=abs(ray);var k=0u;if(axis.y>axis.x){k=1u;}if(axis.z>axis[k]){k=2u;}
    let interval=1.65/abs(ray[k]);let coord=(eye[k]*sign(ray[k])+t*abs(ray[k]))/1.65;
    var next=t+(1.-fract(coord))*interval;
    for(var i=0;i<46;i++){
        let stop=min(next,end);let medium=woodlandCell(origin+direction*((t+stop)*.5));
        let tau=.011*medium.x*(stop-t);let alpha=1.-exp(-tau);
        let visible=clamp(medium.y/max(.001,medium.x),0.,1.);
        light+=through*alpha*(fill+beam*visible*smoothstep(.02,.52,visible));
        through*=1.-alpha;t=stop;if(t>=end){break;}next+=interval;
    }
    return vec4f(light,through);
}
// Separate the thin valley atmosphere from bounded, shadowed forest air.
fn integrateAir(eye:vec3f,end:vec3f)->vec4f{
    if(scene.debugLight.w<.5){return vec4f(0.,0.,0.,1.);}
    let delta=end-eye;let range=min(length(delta),4700.);
    let ray=delta/max(.001,length(delta));
    let entry=select(0.,max(0.,-eye.y/max(.0001,ray.y)),eye.y<0.);
    if(range<=entry){return vec4f(0.,0.,0.,1.);}
    let origin=eye+ray*entry;
    var distance=range-entry;
    if(ray.y<-.0001){distance=min(distance,max(0.,origin.y/-ray.y));}
    let woods=woodlandAir(origin,ray,distance);
    let mu=max(0.,dot(ray,sunlight()));
    let evening=1.-smoothstep(.077,.32,sunlight().y);
    let phase=.026+.058*pow(mu,5.)+(.125+.071*evening)*pow(mu,34.);
    let daylight=scene.sunRadiance.rgb;
    let ambient=mix(vec3f(.219,.312,.471),vec3f(.118,.148,.284),evening)*scene.exterior.rgb;
    var light=vec3f(0.);var through=1.;var prev=0.;
    // On long rays concentrate shadow samples near the observer to resolve gaps
    // between the nearby trees.
    let steps=min(10,2+i32(ceil(distance/90.)));
    for(var i=1;i<=steps;i++){
        let u=f32(i)/f32(steps);let next=distance*u*u;
        let travel=next-prev;let p=origin+ray*(.5*(prev+next));prev=next;
        let altitude=max(0.,p.y);
        let haze=(.000089+.000059*evening)*exp(-altitude*.0012)+.000067*exp(-altitude*.007);
        let tau=min(12.,travel*haze);
        if(tau>.00001){
            let alpha=1.-exp(-tau);
            let sun=airSun(p);
            let inscatter=ambient+daylight*phase*sun;
            light+=through*alpha*inscatter;through*=1.-alpha;
        }
    }
    return vec4f(woods.rgb+woods.a*light,woods.a*through);
}
// Twelve logarithmic distance slices for each eye (direct and lake reflection). The gutters
// wrap azimuth, and the elevation grid favours shallow rays near the horizon.
fn airAtlasSize()->vec2f {
    return vec2f(max(1024.,CLOUD_TILES.x*scene.atmosphere.z),
                 512.+CLOUD_TILES.y*(scene.atmosphere.w+ceil(.5*scene.atmosphere.w)));
}
fn airTile(index:f32,st:vec2f)->vec2f {
    let tile=select(vec2f(128.,64.),vec2f(64.,32.),scene.surfaceRelief.y<0.);
    let corner=vec2f(index%8.,floor(index/8.))*tile;
    return (corner+vec2f(1.5,.5)+(tile-vec2f(2.,1.))*st)/airAtlasSize();
}
// Give narrow backlit shafts more azimuth samples in both eyes at the same atlas size.
// The inverse in airFragment also wraps the gutter texels across the rear meridian.
const AIR_AZIMUTH_SCALE=.46;
fn airAzimuth(ray:vec2f)->f32 {
    let sun=normalize(scene.sunDirection.xz);
    let side=dot(ray,vec2f(-sun.y,sun.x));
    let forward=select(dot(ray,sun),1.,dot(ray,ray)<1e-10);
    let angle=atan2(side,forward)/PI;
    return .5+.5*angle/(AIR_AZIMUTH_SCALE+(1.-AIR_AZIMUTH_SCALE)*abs(angle));
}
fn airHorizontal(u:f32)->vec2f {
    let chart=2.*fract(u)-1.;
    let angle=PI*AIR_AZIMUTH_SCALE*chart/(1.-(1.-AIR_AZIMUTH_SCALE)*abs(chart));
    let sun=normalize(scene.sunDirection.xz);
    return sun*cos(angle)+vec2f(-sun.y,sun.x)*sin(angle);
}
fn columnAt(p:vec2f,atlasSize:vec2f)->vec2f {
    let extent=max(abs(p.x),abs(p.y));
    if(extent>=6000.){return vec2f(0.);}
    var inlet=vec2f(0.);
    if(extent<508.){
        let uv=vec2f(256.,256.)+clamp((.5+p/1024.)*256.,vec2f(.5),vec2f(255.5));
        inlet=textureSampleLevel(brdfMap,brdfSampler,uv/atlasSize,0.).rg;
        if(extent<=420.){return inlet;}
    }
    let uv=vec2f(512.,256.)+clamp((.5+p/12000.)*256.,vec2f(.5),vec2f(255.5));
    let basin=textureSampleLevel(brdfMap,brdfSampler,uv/atlasSize,0.).rg;
    return mix(inlet,basin,smoothstep(420.,508.,extent));
}

// Mean quadratic density on the portion of a sightline between two heights. This
// integrates even a thin layer exactly in height, including when seen from above.
fn mistProfile(y0:f32,y1:f32)->vec2f {
    let top=vec2f(4.,12.);
    let a=max(vec2f(0.),1.-y0/top);let b=max(vec2f(0.),1.-y1/top);
    let fraction=clamp((top-min(y0,y1))/max(.00001,abs(y1-y0)),vec2f(0.),vec2f(1.));
    return fraction*(a*a+a*b+b*b)/3.;
}

// The central disk outside the winding inlet is clear, including the atlas filter radius.
const mistInner=valleyStart-6.;
const mistWidth=inletWidth+inletBend+6.;
fn lakeMist(eye:vec3f,ray:vec3f,range:f32)->f32 {
    let xz=select(vec2f(.0000001),ray.xz,abs(ray.xz)>vec2f(.0000001));
    let lo=(-6000.-eye.xz)/xz;let hi=(6000.-eye.xz)/xz;
    let near=min(lo,hi);let far=max(lo,hi);
    var entry=max(0.,max(near.x,near.y));var exit=min(range,min(far.x,far.y));
    if(abs(ray.y)>.000001){
        let water=-eye.y/ray.y;let ceiling=(12.-eye.y)/ray.y;
        entry=max(entry,min(water,ceiling));exit=min(exit,max(water,ceiling));
    }else if(eye.y<0. || eye.y>=12.){return 1.;}
    if(exit<=entry){return 1.;}
    let size=airAtlasSize();
    let start=eye+entry*ray;
    let reach=exit-entry;
    var travel=0.;var tau=0.;
    // Clip against the first possible source, leaving six metres for the 4 m texel's
    // filter footprint. This skips clear air around the dock for rays in either eye.
    let inside=mistInner*mistInner-dot(start.xz,start.xz);
    let offset=inletOffset(start.xz);
    let margin=abs(offset)-mistWidth;
    if(inside>0. && margin>0.){
        let b=dot(start.xz,ray.xz);
        let valleyEntry=inside/max(.000001,b+sqrt(b*b+dot(ray.xz,ray.xz)*inside));
        let inletEntry=margin/max(.000001,-sign(offset)*dot(ray.xz,inletAxis));
        travel=min(valleyEntry,inletEntry);
        if(travel>=reach){return 1.;}
    }
    // Intervals grow continuously outwards. A surface clips the last interval without
    // shifting the earlier samples when the camera pans across a depth discontinuity.
    for(var i=0;i<192;i++){
        let xzAt=start.xz+travel*ray.xz;
        // Resolve the narrow inlet strands even when the observer is across the lake.
        let scale=max(abs(xzAt.x),abs(xzAt.y));
        let stride=clamp(12.+.38*(scale-165.),12.,120.);
        let step=min(reach-travel,min(stride,9.+.43*travel));
        let p=start+(travel+.5*step)*ray;
        let y0=max(0.,start.y+travel*ray.y);let y1=max(0.,start.y+(travel+step)*ray.y);
        tau+=step*dot(columnAt(p.xz,size),vec2f(.030,.008)*mistProfile(y0,y1));
        travel+=step;
        if(travel>=reach || tau>6.){break;}
    }
    return exp(-tau);
}
fn mappedAir(end:vec3f)->vec4f {
    if(scene.debugLight.w<.5){return vec4f(0.,0.,0.,1.);}
    let delta=end-eyePosition();let distance=max(.001,length(delta));let ray=delta/distance;
    let pitch=asin(clamp(ray.y,-1.,1.))*(2./3.141593);
    let st=vec2f(airAzimuth(ray.xz),.5+.5*sign(pitch)*sqrt(abs(pitch)));
    let slice=min(11.,log2(1.+.5*distance)/1.12);let i=floor(slice);
    let offset=select(0.,12.,scene.passInfo.x==1.);
    let a=textureSampleLevel(brdfMap,brdfSampler,airTile(offset+i,st),0.);
    let b=textureSampleLevel(brdfMap,brdfSampler,airTile(offset+min(11.,i+1.),st),0.);
    return mix(a,b,fract(slice));
}
fn withLakeMist(air:vec4f,end:vec3f)->vec4f {
    if(scene.atmosphere.x<.5){return air;}
    let eye=eyePosition();
    if(min(eye.y,end.y)>=12. || max(eye.y,end.y)<=0.){return air;}
    // Each half of the dry disk is convex. Both endpoints on the same side
    // guarantee a clear segment, even for the reflected eye below the lake.
    let a=inletOffset(eye.xz);let b=inletOffset(end.xz);
    if(max(dot(eye.xz,eye.xz),dot(end.xz,end.xz))<mistInner*mistInner &&
        (max(a,b) < -mistWidth || min(a,b)>mistWidth)){return air;}
    let delta=end-eye;let distance=max(.001,length(delta));let ray=delta/distance;
    let through=lakeMist(eye,ray,distance);
    if(through==1.){return air;}
    let mu=max(0.,dot(ray,sunlight()));
    let mistLight=vec3f(.38,.47,.53)*scene.exterior.rgb+scene.sunRadiance.rgb*(.078+.13*pow(mu,6.));
    return vec4f(air.rgb*through+mistLight*(1.-through),air.a*through);
}
fn lakeAir(end:vec3f)->vec4f {
    return withLakeMist(mappedAir(end),end);
}
struct AirPixel { @builtin(position) clip:vec4f, @location(0) uv:vec2f };
@vertex fn airVertex(@builtin(vertex_index) id:u32)->AirPixel {
    var v:AirPixel;let p=vec2f(f32((id<<1u)&2u),f32(id&2u));
    v.clip=vec4f(p*2.-1.,0.,1.);v.uv=vec2f(p.x,select(1.-p.y,p.y,scene.passInfo.y>0.));return v;
}
@fragment fn airFragment(v:AirPixel)->@location(0) vec4f {
    let pixel=v.uv*vec2f(1024.,512.);
    // The directional slices end at row 192. Copy both static lighting
    // charts at native resolution to keep the main and building shaders
    // below 16 fragment samplers on ANGLE / D3D11.
    if(pixel.y>=192. && pixel.y<240. && pixel.x<480.){
        let row=select(select(0.,1.,scene.sunDirection.w>.25),2.,scene.exterior.w>.5);
        let uv=(pixel+vec2f(0.,row*48.-192.))/vec2f(480.,144.);
        return textureSampleLevel(bark,barkSampler,uv,0.);
    }
    // Repeat the 32 x 16 sky lobe into one gutter texel at either end.
    if(pixel.y>=192. && pixel.y<208. && pixel.x>=480. && pixel.x<514.){
        return textureSampleLevel(irradianceMap,irradianceSampler,(pixel-vec2f(481.,192.))/vec2f(32.,16.),0.);
    }
    if(pixel.y>=256. && pixel.x<256.){
        return textureSampleLevel(brdfMap,brdfSampler,(pixel-vec2f(0.,256.))/256.,0.);
    }
    if(pixel.y>=256. && pixel.x>=768.){
        return textureSampleLevel(floorMap,floorSampler,(pixel-vec2f(768.,256.))/256.,0.);
    }
    if(pixel.y>=256. && pixel.x>=256. && pixel.x<768. && scene.atmosphere.x>.5){
        let uv=vec2f(pixel.x%256.,pixel.y-256.)/256.;
        return vec4f(mistColumn(uv,pixel.x<512.),0.,1.);
    }
    let size=select(vec2f(128.,64.),vec2f(64.,32.),scene.surfaceRelief.y<0.);
    if(pixel.y>=3.*size.y || pixel.x>=8.*size.x){return vec4f(0.);}
    let tile=floor(pixel/size);let layer=tile.y*8.+tile.x;
    let st=pixel-tile*size;
    let horizontal=airHorizontal((st.x-1.5)/(size.x-2.));
    let t=2.*(st.y-.5)/(size.y-1.)-1.;let phi=t*abs(t)*1.570796;
    let ray=vec3f(horizontal.x*cos(phi),sin(phi),horizontal.y*cos(phi));
    let eye=vec3f(scene.eyeTime.x,select(scene.eyeTime.y,-scene.eyeTime.y,layer>=12.),scene.eyeTime.z);
    let range=2.*(exp2(1.12*(layer%12.))-1.);
    let end=eye+ray*range;
    return integrateAir(eye,end);
}
// Each tile contains the prefix up to its far face. Filter within the tile
// even on the guard band and at the boundary with the mirror's chart.
fn cloudSample(uv:vec2f,index:i32)->vec4f {
    if(index<0){return vec4f(0.,0.,0.,1.);}
    let mirrored=scene.passInfo.x==1.;
    let size=select(scene.atmosphere.zw,ceil(.5*scene.atmosphere.zw),mirrored);
    let origin=vec2f(0.,512.+select(0.,CLOUD_TILES.y*scene.atmosphere.w,mirrored));
    let tile=cloudTile(index);
    let pixel=origin+tile*size+clamp(uv*size,vec2f(.5),size-.5);
    let bank=textureSampleLevel(brdfMap,brdfSampler,pixel/airAtlasSize(),0.);
    return vec4f(4.*bank.rgb,bank.a);
}
fn cloudToSurface(ray:vec3f,range:f32,hit:vec2f)->vec4f {
    let cp=scene.cloudProjection;
    let morning=scene.sunDirection.w>.25;
    let capture=vec3f(cp[0].w,cp[1].w,cp[2].w);
    let wind=vec3f(8.,0.,3.2)/cloudScale(morning);
    let age=clamp(scene.eyeTime.w-cp[3].x,0.,.12);
    let exit=min(CLOUD_RANGE,hit.y);
    let depth=hit.x+clamp(.38*(min(range,exit)-hit.x),64.,850.);
    let direction=ray+(eyePosition()-capture-wind*age)/depth;
    let plane=vec2f(dot(direction,cp[0].xyz),scene.passInfo.y*dot(direction,cp[1].xyz));
    let uv=.5+.5*plane/max(.00001,dot(direction,cp[2].xyz));
    if(range>=exit){return cloudSample(uv,CLOUD_DEPTHS-1);}
    let spacing=cloudSpacing(ray.y,morning);
    let fraction=log2(1.+(range-hit.x)/spacing.x)/spacing.y;
    let index=min(CLOUD_DEPTHS-1,i32(fraction));
    let start=hit.x+cloudDepth(spacing,f32(index));
    let end=min(exit,hit.x+cloudDepth(spacing,f32(index+1)));
    let f=clamp((range-start)/max(.00001,end-start),0.,1.);
    let a=cloudSample(uv,index-1);let b=cloudSample(uv,index);
    // Only this segment intersects the terrain. Scale both extinction and
    // in-scatter by its visible fraction in optical depth.
    let ratio=clamp(b.a/max(.00001,a.a),.00001,1.);
    var weight=f;
    if(ratio<.995){weight=(1.-pow(ratio,f))/(1.-ratio);}
    return mix(a,b,weight);
}
fn withViewCloud(clear:vec3f,end:vec3f)->vec3f {
    let eye=eyePosition();let morning=scene.sunDirection.w>.25;
    if(scene.debugLight.y<.5 || scene.weather.x<=0. || max(eye.y,end.y)<=CLOUD_BASE || min(eye.y,end.y)>=cloudTop(morning)){return clear;}
    let delta=end-eye;let range=length(delta);let ray=delta/max(.00001,range);
    let hit=cloudInterval(eye.y,ray.y,morning);
    if(range<=hit.x || min(hit.y,CLOUD_RANGE)<=hit.x){return clear;}
    let cloud=cloudToSurface(ray,range,hit);
    if(cloud.a>=1.){return clear;}
    var front=vec4f(0.,0.,0.,1.);
    if(hit.x>.01){front=lakeAir(eye+ray*hit.x);}
    return clear*cloud.a+front.rgb*(1.-cloud.a)+front.a*cloud.rgb*scene.exterior.rgb;
}
// Only the main eye crosses the surface. Shadow, reflection, fish and survey views stay in air.
fn immersion()->f32 {
    // The distant capture stays in air. Apply the current wave when reprojecting it.
    return select(0.,scene.vegetation.z,scene.passInfo.x==0. && scene.flue.w<.5);
}
fn waterSun()->vec3f {
    return refractedSun(sunlight().xz);
}
fn sunColumn(p:vec3f)->vec2f {
    return lightColumn(p,waterSun());
}
fn underwaterLight(ray:vec3f,range:f32)->vec3f {
    return waterScatter(ray,range,scene.eyeTime,waterSun(),scene.exterior.rgb,scene.sunRadiance.rgb,scene.debugLight.w>.5);
}
// Small drifting particles in a world-space grid. Project the nearest two
// layers onto the view ray and fade before changing cells, with no particle buffer.
fn siltLayer(ray:vec3f,path:f32,range:f32)->f32 {
    let t=scene.eyeTime.w;
    let pos=(scene.eyeTime.xyz+range*ray)*2.12+vec3f(-.062*t,.035*t,.093*t);
    let cell=floor(pos);
    let h=fract((cell.xyx+cell.zzx*vec3f(2.7,3.1,.54))*vec3f(.1031,.103,.0973));
    let q=h+dot(h,h.yzx+33.33);
    let seed=fract((q.xxy+q.yzz)*q.zyx);
    let to=seed*.6+.2-fract(pos);
    let along=dot(to,ray);
    let off=to-ray*along;
    let radius=.003+.006*seed.x;
    let edge=(1.-smoothstep(.03,.19,abs(along)))*smoothstep(range-.14,range+.06,path);
    return edge*max(0.,1.-dot(off,off)/(radius*radius))*(.18+.82*seed.y);
}
fn throughWater(color:vec3f,end:vec3f)->vec3f {
    let delta=end-scene.eyeTime.xyz;
    let path=max(length(delta),.001);
    let ray=delta/path;
    // Beer-Lambert transmission for the view path. Red disappears first.
    let transmission=exp(-path*vec3f(.293,.132,.111));
    let scatter=underwaterLight(ray,path);
    let motes=siltLayer(ray,path,1.36)+.56*siltLayer(ray,path,2.64);
    return mix(scatter,color,transmission)+motes*vec3f(.28,.41,.40)*scene.exterior.rgb;
}
fn aerial(color:vec3f,end:vec3f)->vec3f {
    let air=lakeAir(end);
    return withViewCloud(color*air.a+air.rgb,end);
}
fn waterline(ray:vec3f)->f32 {
    return waterlineBlend(ray,immersion());
}
fn indirect(n:vec3f,view:vec3f,albedo:vec3f,metallic:f32,rough:f32,fibres:f32)->vec3f {
    let reflected=reflect(-view,n);
    let ndv=clamp(dot(n,view),0.,1.);
    var diffuse:vec3f;
    var spec:vec3f;
    var brdf:vec2f;
    if(scene.sunRadiance.w < 0.) {
        diffuse=mix(vec3f(.085,.10,.067)*scene.exterior.rgb,panorama(n,6.),smoothstep(-.18,.32,n.y));
        spec=mix(panorama(reflected,rough*7.),diffuse,rough*rough);
        brdf=vec2f(1.-.5*rough,.025*pow(1.-ndv,5.));
    }else{
        let exposure=select(vec3f(.85,.83,.80),vec3f(.91),scene.sunDirection.w>.25)*scene.exterior.rgb;
        let sky=skyUv(n)*vec2f(32.,16.);
        let at=vec2f(481.+sky.x,192.+clamp(sky.y,.5,15.5))/airAtlasSize();
        diffuse=exposure*textureSampleLevel(brdfMap,brdfSampler,at,0.).rgb;
        spec=exposure*textureSampleLevel(specularMap,specularSampler,skyUv(reflected),rough*scene.sunRadiance.w).rgb;
        let uv=(vec2f(0.,256.)+clamp(vec2f(ndv,rough)*256.,vec2f(.5),vec2f(255.5)))/airAtlasSize();
        brdf=textureSampleLevel(brdfMap,brdfSampler,uv,0.).rg;
    }
    let surface=pbrEnvironmentContribution(ndv,albedo,metallic,diffuse,spec,brdf);
    return mix(surface,albedo*diffuse,fibres);
}
fn eyePosition()->vec3f {
    return vec3f(scene.eyeTime.x, select(scene.eyeTime.y,-scene.eyeTime.y,scene.passInfo.x>.5),scene.eyeTime.z);
}
// Right hand, aimed to converge on the centre of the view four metres away.
// Separate the reflector's hot spot, corona and broad spill. Soften the inverse
// square falloff at arm's length so labels remain legible at close range.
fn flashlight(p:vec3f,n:vec3f,view:vec3f,albedo:vec3f,metal:f32,rough:f32)->vec3f {
    if(scene.torch.w<.5){return vec3f(0.);}
    let f=scene.torch.xyz;
    let hand=flashlightOffset();
    let delta=eyePosition()+hand-p;
    let d2=dot(delta,delta);
    if(d2>625.){return vec3f(0.);}
    let l=delta*inverseSqrt(max(.0001,d2));
    let mu=dot(-l,normalize(f-hand*.25));
    if(mu<.833){return vec3f(0.);}
    let r2=max(0.,2.-2.*mu);
    let spill=(1.-smoothstep(.168,.334,r2))*(.16+.21*exp(-12.*r2));
    let corona=.48*exp(-34.*r2)+.075*exp(-2700.*(r2-.055)*(r2-.055));
    let focus=2.13*exp(-108.*r2);
    let cone=vec3f(.84,.92,1.)*spill+vec3f(1.,.96,.85)*(corona+focus);
    let power=cone*(31.*(1.-smoothstep(289.,625.,d2))/(4.4+d2));
    return pbrLightContribution(n,view,l,albedo,metal,rough,power);
}
// The overhead survey stores height in RG and sunlight reflected by each surface in BA.
fn reflectedFlux(s:vec2f)->vec3f {
    let bits=u32(round(255.*s.x))*256u+u32(round(255.*s.y));
    return vec3f(f32(bits>>11u)/31.,f32((bits>>5u)&63u)/63.,f32(bits&31u)/31.);
}
// Integrate the overhead capture once per survey. Separate upper and lower lobes
// keep a sunlit gravel bank from lighting a horizontal roof like a porch ceiling.
@fragment fn irradianceFragment(v:AirPixel)->@location(0) vec4f {
    let grid=v.uv*vec2f(8.,6.);
    let tile=floor(grid);
    let uv=(fract(grid)*96.-.5)/95.;
    if(tile.y>=4.){
        let z=(tile.x+(tile.y-4.)*8.)/15.;
        let dir=sunlight();let right=normalize(cross(vec3f(0.,1.,0.),dir));let up=cross(dir,right);
        let center=vec3f(scene.localMaps.x,scene.surveyHeights.z+10.,scene.localMaps.y);
        let p=center+right*((uv.x-.5)*100.)+up*((uv.y-.5)*64.)+dir*((z-.5)*108.);
        let xz=p.xz;let height=p.y-scene.surveyHeights.z;
        let overhead=skyPosition(p);let edge=max(abs(overhead.x),abs(overhead.y));
        if(edge>=1. || height<=-5. || height>=25.){return vec4f(0.);}
        let surveyUv=nativeUv(overhead.xy);
        var cover=0.;
        // Humidity extends into a clearing from the surrounding trees. The depth
        // map below supplies the individual silhouettes that interrupt its light.
        var shift=vec2f(.046,.046);
        for(var i=0;i<4;i++){
            let roof=textureSampleLevel(canopy,canopySampler,surveyUv+shift,0.).rg;
            cover+=smoothstep(2.5,9.,25.-30.*(roof.r+roof.g/255.));
            shift=vec2f(-shift.y,shift.x);
        }
        // Filter open-water coverage at ecosystem scale. Sunlit aerosol collects
        // below the tree crowns; the separate evaporation banks stay on the lake.
        let local=textureSampleLevel(cedar,woodSampler,clamp(.5+xz/1024.,vec2f(0.),vec2f(1.)),0.).b;
        let regional=textureSampleLevel(cedar,woodSampler,clamp(.5+xz/12000.,vec2f(0.),vec2f(1.)),0.).a;
        let dry=1.-mix(local,regional,smoothstep(430.,507.,max(abs(xz.x),abs(xz.y))));
        // Pockets of humid forest air vary across the ground and rise through
        // the boughs. Keep the distribution anchored as the shadow atlas moves.
        let humidity=valueNoise(p.xz*.085+vec2f(.042,-.034)*height);
        let stand=(.07+.93*.25*cover)*(.50+.78*smoothstep(.24,.78,humidity));
        // The forest volume is much coarser than a doorway. Exclude the
        // building and evaluate indoor scattering on the visible ray instead.
        let hall=abs(p-vec3f(-18.9,6.,29.4))/vec3f(15.,7.,15.5);
        let vault=abs(p-vec3f(-37.65,4.,19.14))/vec3f(4.05,3.,5.25);
        let box=min(max(hall.x,max(hall.y,hall.z)),max(vault.x,max(vault.y,vault.z)));
        let outside=select(1.,smoothstep(1.04,1.28,box),scene.illumination.y>0.);
        let density=dry*stand*outside*(1.-smoothstep(.70,.98,edge))*
            (1.-smoothstep(5.,21.,height))*smoothstep(-3.,1.,height);
        let q=lightPosition(p);let mid=distantPosition(p);
        let near=all(abs(q.xy)<vec2f(.98)) && abs(q.z-.5)<.49;
        let projected=select(mid,q,near);
        let chart=nativeUv(projected.xy)*vec2f(.5,1.)+vec2f(select(0.,.5,near),0.);
        let radius=select(.36/760.,.36/46.,near)*vec2f(.5,1.);
        var sun=0.;
        for(var i=0;i<8;i++){
            let angle=f32(i)*2.39996;let offset=vec2f(cos(angle),sin(angle))*sqrt((f32(i)+.5)/8.);
            let d=textureSampleLevel(distantDepth,distantSampler,chart+radius*offset,0.).rg;
            sun+=smoothstep(projected.z-.0014,projected.z,d.r+d.g/255.);
        }
        return vec4f(density,density*sun*.125,0.,1.);
    }
    let layer=(tile.x%4.+tile.y*4.)/15.;
    let pole=select(1.,-1.,tile.x>=4.);
    var flux=vec3f(0.);
    var blocked=0.;
    // Equal azimuth sectors at three radii resolve eaves, nearby tree crowns and
    // the wider forest floor. Rotate successive rings to avoid aligned samples.
    for(var ring=0;ring<3;ring++){
        let radius=select(select(.52,2.1,ring==1),5.4,ring==2);
        let a=f32(ring)*.387;
        var offset=vec2f(cos(a),sin(a));
        for(var i=0;i<8;i++){
            let sampleUv=uv+offset*radius/70.;
            let s=textureSampleLevel(canopy,canopySampler,clamp(sampleUv,vec2f(0.),vec2f(1.)),0.);
            if(s.r<1. && all(sampleUv>=vec2f(0.)) && all(sampleUv<=vec2f(1.))){
                let rise=(layer-s.r-s.g/255.)*30.;
                let vertical=rise*inverseSqrt(radius*radius+rise*rise);
                let facing=max(0.,.38+.62*pole*vertical);
                let light=reflectedFlux(s.ba);
                flux+=light*light*facing/(1.+.10*abs(rise));
                blocked+=smoothstep(.04,.86,vertical)*select(.58,1.,pole>0.);
            }
            offset=vec2f(offset.x-offset.y,offset.x+offset.y)*.70710678;
        }
    }
    return vec4f(sqrt(flux*(1.65/24.)),1.-.86*blocked/24.);
}
fn probeLayer(uv:vec2f,layer:f32,up:f32)->vec4f {
    let tile=vec2f(layer%4.,floor(layer*.25));
    let at=(tile+(uv*95.+.5)/96.)/vec2f(8.,6.);
    let top=textureSampleLevel(canopy,canopySampler,at,0.);
    let base=textureSampleLevel(canopy,canopySampler,at+vec2f(.5,0.),0.);
    return mix(base,top,up);
}
// Integrated crown cover stays registered to the stand when the local survey moves.
// Recover open sky through the crown height and across the edge of the mapped inlet.
fn standCover(p:vec3f)->f32 {
    let edge=max(abs(p.x),abs(p.z));
    if(edge>=512. || p.y>160.){return 0.;}
    let uv=vec2f(768.,256.)+clamp((.5+p.xz/1024.)*256.,vec2f(.5),vec2f(255.5));
    let stand=textureSampleLevel(brdfMap,brdfSampler,uv/airAtlasSize(),0.).rgb;
    let root=stand.g*128.-16.;let height=max(.1,stand.b*48.);
    return (1.-stand.r)*(1.-smoothstep(.20,.88,(p.y-root)/height))*(1.-smoothstep(480.,512.,edge));
}
fn localIrradiance(p:vec3f,n:vec3f,cover:f32)->vec4f {
    let standSky=1.-.86*cover*scene.surveyHeights.w*scene.debugLight.z;
    let open=vec4f(0.,0.,0.,standSky);
    if(scene.debugLight.z<.5 && scene.atmosphere.y<.5){return open;}
    let q=skyPosition(p+n*.08);
    let edge=max(abs(q.x),abs(q.y));
    if(edge>=.97 || q.z<=0. || q.z>=1.){return open;}
    let height=q.z*15.;let uv=nativeUv(q.xy);let up=.5+.5*n.y;
    let probe=mix(probeLayer(uv,floor(height),up),probeLayer(uv,ceil(height),up),fract(height));
    let local=(1.-smoothstep(.76,.97,edge))*smoothstep(0.,.06,q.z)*(1.-smoothstep(.96,1.,q.z));
    let localSky=1.-(1.-probe.a)*scene.debugLight.z*local;
    return vec4f(probe.rgb*probe.rgb*scene.atmosphere.y*local,min(standSky,localSky));
}
// GGX microfacets, Smith visibility and Schlick Fresnel; roughness is perceptual.
fn highlight(n:vec3f,v:vec3f,l:vec3f,rough:f32,f0:f32)->f32 {
    if(dot(n,v)<=0. || dot(n,l)<=0.) { return 0.; }
    let h=normalize(v+l);
    let nv=max(.001,dot(n,v)); let nl=max(.001,dot(n,l));
    let nh=max(0.,dot(n,h)); let vh=max(0.,dot(v,h));
    let a2=pow(rough,4.); let d=nh*nh*(a2-1.)+1.;
    let vis=.5/(nl*sqrt(nv*nv*(1.-a2)+a2)+nv*sqrt(nl*nl*(1.-a2)+a2));
    return a2/(3.14159*d*d)*vis*(f0+(1.-f0)*pow(1.-vh,5.))*nl;
}
// The local and basin surveys overlap. A one-metre dry margin also follows run-up above still water.
fn submerged(p:vec3f)->vec4f {
    if(scene.debugLake.w<.5){return vec4f(.15,.18,.17,1.);}
    let q=(p.xz-scene.localMaps.zw)/54.;
    let extent=max(abs(q.x),abs(q.y));
    if(extent<=.85){return textureSampleLevel(canopy,canopySampler,nativeUv(q),0.);}
    let farQ=(p.xz-scene.basinBedCenter.xy)/640.;
    var wide=vec4f(.15,.18,.17,1.);
    if(all(abs(farQ)<vec2f(1.))){
        let extent=max(abs(farQ.x),abs(farQ.y));
        wide=mix(textureSampleLevel(floorMap,floorSampler,nativeUv(farQ),0.),wide,smoothstep(.92,.998,extent));
    }
    if(extent>=1.){return wide;}
    return mix(textureSampleLevel(canopy,canopySampler,nativeUv(q),0.),wide,smoothstep(.85,.998,extent));
}
fn bedDepth(p:vec3f)->f32 {return submerged(p).a*17.-1.;}

// ShoreDistance writes signed metres in RG and the direction out from the
// nearest dry bank in BA. Sampling once per vertex keeps the contour fixed
// when the camera crosses a lakebed capture boundary.
fn bankContour(p:vec2f)->vec3f {
    var uv:vec2f;
    if(all(p>=vec2f(-128.,-96.)) && all(p<vec2f(112.,96.))){
        uv=p+vec2f(752.5,752.5);
    }else if(all(p>=vec2f(-148.,-432.)) && all(p<vec2f(444.,-136.))){
        uv=p+vec2f(148.5,1088.5);
    }else{return vec3f(12.,0.,0.);}
    let sample=textureSampleLevel(stoneColor,rockSampler,uv/1024.,0.);
    return vec3f(dot(sample.rg,vec2f(65280.,255.))/1024.-32.,(sample.ba*255.-128.)/120.);
}

struct BankSurface {wind:WindSurface, breaker:vec4f, direction:vec2f};

// Match LakeWaves.height, with the gradient of the steep face for lighting.
// Carry the incoming phase as sine/cosine so interpolation cannot wrap.
fn bankSurface(p:vec2f,t:f32,spacing:f32,wind:WindSurface)->BankSurface {
    var result:BankSurface;
    result.wind=wind;
    result.breaker.x=12.;
    if(spacing>=2.2 || wind.surf.w>=1.){return result;}
    let bank=bankContour(p);
    let d=bank.x;
    result.breaker.x=d;
    if(d>=8. || d<=-2.){return result;}
    let shelter=.32+.68*smoothstep(9.,121.,dot(p,p));
    let weight=(1.-wind.surf.w)*shelter*smoothstep(-2.,-.45,d)*(1.-smoothstep(3.3,8.,d));
    let lobes=vec2f(dot(p,vec2f(.36,.42))-.69*t,dot(p,vec2f(.87,-.58))+.73*t);
    let drift=vec2f(-.009,.014);
    let setWave=wavePacket(.213*t+dot(p,drift));
    let phase=1.93*t+1.19*setWave.x+.91*d+.42*atan(.92*d)+dot(sin(lobes),vec2f(.58,.22));
    let s=sin(phase);let c=cos(phase);
    let front=phase+.42*s-.24*(1.-c);
    let lip=.5+.5*cos(front);
    let packet=dot(p,vec2f(.26,-.38))+.91*t;
    let group=.716+.197*cos(packet)+.152*setWave.y;
    let small=dot(p,vec2f(2.81,3.73))+2.46*t;
    let chop=(1.-smoothstep(.34,.75,spacing))*.053;
    let scale=.287+.113*smoothstep(.05,1.7,d)+chop*sin(small);
    let amp=group*scale;
    let back=1.7*d-2.16*t+.31*p.y;
    let h=.106*c-.069+amp*lip*lip*lip*lip+.03*sin(back);
    let rise=-.106*s-2.*amp*lip*lip*lip*sin(front)*(1.+.42*c-.24*s);
    let dp=1.19*setWave.z*drift+bank.yz*(.91+.3864/(1.+.8464*d*d))+vec2f(.2088,.2436)*cos(lobes.x)
            +vec2f(.1914,-.1276)*cos(lobes.y);
    let gain=weight*(1.-smoothstep(.49,2.2,spacing));
    let lip4=lip*lip*lip*lip;
    let chopGrad=lip4*group*chop*cos(small);
    let packetGrad=-lip4*scale*.197*sin(packet);
    let energy=lip4*scale*.152*setWave.w;
    let slope=rise*dp+.03*cos(back)*(1.7*bank.yz+vec2f(0.,.31))
            +chopGrad*vec2f(2.81,3.73)+packetGrad*vec2f(.26,-.38)+energy*drift;
    let speed=1.93+1.19*.213*setWave.z+dot(cos(lobes),vec2f(-.4002,.1606));
    let velocity=speed*rise-.0648*cos(back)+chopGrad*2.46+packetGrad*.91+energy*.213;
    result.wind.height+=gain*(h-.45*wind.height);
    result.wind.slope+=gain*(slope-.45*wind.slope);
    result.wind.velocity+=gain*(velocity-.45*wind.velocity);
    result.direction=bank.yz;
    result.breaker=vec4f(d,s,c,gain);
    return result;
}

struct WaterSurface {
    @builtin(position) clip:vec4f, @location(0) world:vec3f, @location(1) normal:vec3f,
    @location(2) tint:vec3f, @location(3) motion:vec4f, @location(4) inclination:f32,
    @location(5) @interpolate(flat) bank:f32,
    @location(6) surf:vec4f, @location(7) bankWave:vec4f,
};
// Intersect the perturbed ray with depth from the mirrored camera. Sky rays sample the
// environment directly, including rays leaving the mirror's field of view.
fn mirrorRay(v:WaterSurface, p:vec3f, ray:vec3f, footprint:f32, slopeVariance:f32)->vec3f {
    let mirrorEye=vec3f(scene.captureX.w,scene.captureY.w,scene.captureW.w);
    let offset=p-mirrorEye;
    let start=vec4f(dot(scene.captureX.xyz,offset),dot(scene.captureY.xyz,offset),0.,dot(scene.captureW.xyz,offset));
    let direction=vec4f(dot(scene.captureX.xyz,ray),dot(scene.captureY.xyz,ray),0.,dot(scene.captureW.xyz,ray));
    let skyLod=clamp(.48+1.65*log2(1.+footprint),.48,4.5);
    if(scene.debugLake.y<=0.){return panorama(ray,skyLod);}
    let size=vec2f(textureDimensions(reflection,0));let pixel=1./size;
    let extent=max(vec2f(1.),floor(size*scene.crew.w+.5))*pixel;
    let lo=.5*pixel;let hi=extent-lo;
    // For a unit ray the squared radial distance is a quadratic in the march distance.
    let delta=p-mirrorEye;let originSquared=dot(delta,delta);let twiceProjection=2.*dot(delta,ray);
    var left=0.;var right=.23;var found=false;
    // The reduced reflection has fewer independent depth samples. Keep
    // the full search distance and refine only to the available precision.
    let reduced=scene.surfaceRelief.y<0.;
    let growth=select(2.12,3.05,reduced);
    for(var i=0;i<16;i++){
        if(reduced && i==11){break;}
        let clip=start+right*direction;
        if(clip.w<=.03){break;}
        let uv=nativeUv(clip.xy/clip.w);
        if(any(uv<vec2f(0.)) || any(uv>vec2f(1.))){break;}
        let depth=textureSampleLevel(reflection,lakeSampler,clamp(uv*extent,lo,hi),0.).a;
        let radial=depth*depth*32768.;
        if(depth<.999 && originSquared+right*(twiceProjection+right)>radial*radial){found=true;break;}
        left=right;right=right*growth+.20;
    }
    if(!found){
        if(direction.w<=.001){return panorama(ray,skyLod);}
        let screen=nativeUv(direction.xy/direction.w);
        if(any(screen<=vec2f(0.)) || any(screen>=vec2f(1.))){return panorama(ray,skyLod);}
        let sample=textureSampleLevel(reflection,lakeSampler,clamp(screen*extent,lo,hi),0.);
        let edge=min(min(screen.x,screen.y),min(1.-screen.x,1.-screen.y));
        let coverage=smoothstep(.997,1.,sample.a)*smoothstep(.004,.04,edge);
        if(coverage>=1.){return sample.rgb;}
        return mix(panorama(ray,skyLod),sample.rgb,coverage);
    }
    for(var j=0;j<5;j++){
        if(reduced && j==3){break;}
        let mid=(left+right)*.5;
        let clip=start+mid*direction;
        let depth=textureSampleLevel(reflection,lakeSampler,clamp(nativeUv(clip.xy/clip.w)*extent,lo,hi),0.).a;
        let radial=depth*depth*32768.;
        if(originSquared+mid*(twiceProjection+mid)>radial*radial){right=mid;}else{left=mid;}
    }
    let clip=start+right*direction;
    let screen=nativeUv(clip.xy/clip.w);
    let uv=clamp(screen*extent,lo,hi);
    let angularBlur=sqrt(slopeVariance)*right/max(1.,distance(mirrorEye,p)+right);
    let spread=pixel*clamp(.65+log2(1.+right*.085)*.52+footprint*1.3+angularBlur*size.y*.35,.65,12.);
    var light=.28*textureSampleLevel(reflection,lakeSampler,uv,0.).rgb;
    light+=.18*(textureSampleLevel(reflection,lakeSampler,clamp(uv+spread*vec2f(.89,.45),lo,hi),0.).rgb+
                textureSampleLevel(reflection,lakeSampler,clamp(uv-spread*vec2f(.89,.45),lo,hi),0.).rgb+
                textureSampleLevel(reflection,lakeSampler,clamp(uv+spread*vec2f(-.45,.89),lo,hi),0.).rgb+
                textureSampleLevel(reflection,lakeSampler,clamp(uv-spread*vec2f(-.45,.89),lo,hi),0.).rgb);
    let edge=min(min(screen.x,screen.y),min(1.-screen.x,1.-screen.y));
    // Interior hits are entirely reflected geometry. Only the mirror border
    // needs a second radiance lookup from the sky.
    if(edge>=.045){return light;}
    return mix(panorama(ray,skyLod),light,smoothstep(.002,.045,edge));
}
fn snowLine(p:vec3f,normal:vec3f,relief:f32)->f32 {
    // Cold gullies keep snow below the sun-facing ridges. The snowline
    // retreats above the forest in summer and reaches the shore in winter.
    let line=563.+168.*normal.z+117.*(relief-.52)+48.*sin(.008*p.x+.0031*p.z);
    let temperature=max(scene.vegetation.x,smoothstep(line-64.,line+169.,p.y));
    return temperature*smoothstep(.39,.79,normal.y+.32*(relief-.5))*smoothstep(.015,.48,p.y);
}
fn coveWater(p:vec2f)->f32 {
    let window=vec2f(1.)-smoothstep(vec2f(55.,28.),vec2f(82.,60.),abs(p-vec2f(43.,-185.)));
    return window.x*window.y;
}
// Binding 8 is the repeating deposit map for terrain and water. Only foliage
// passes read boughs from this binding. Mip gradients stay in metres per pixel.
fn sedimentTint(p:vec3f)->vec3f {
    let seam=.57*valueNoise(p.xz*.13)+.43*valueNoise(p.xz*.52);
    return mix(vec3f(.53,.425,.318),vec3f(.90,.805,.63),.33+.65*seam);
}
fn snowOnFir(p:vec3f,n:vec3f,leaf:vec3f)->f32 {
    let winter=scene.vegetation.x;
    if(winter<.01){return 0.;}
    // Pockets of exposed needles, weighted towards the upper face of each spray.
    let clump=valueNoise(p.xz*1.78+vec2f(.64,-.89)*p.y);
    let mass=.42*clump+.335*n.y+.32*smoothstep(.009,.142,leaf.g);
    return winter*smoothstep(.267,.602,mass);
}

fn lake(v:WaterSurface,px:vec3f,py:vec3f,shoreY:f32)->vec3f {
    let p=v.world;let t=scene.eyeTime.w;
    let view=normalize(scene.eyeTime.xyz-p);
    let footprint=max(length(px.xz),length(py.xz));
    let boatWave=hullWave(p.xz);
    let fetch=fetchExposure(p.xz);
    var surf=v.surf;
    var bankWave=v.bankWave;
    var swellSlope=-v.normal.xz;
    var windHeight=v.motion.y;
    var offshore=v.motion.zw;
    var swellVariance=0.;
    let pitch=v.normal.y;
    if(pitch>.54){
        // Beyond the fine mesh, resolve crests against the pixel footprint instead of the
        // triangle size. Energy too fine for the pixel goes into the reflection lobe.
        let swell=windSurface(p.xz,t,fetch,0.,px.xz,py.xz);
        let sampled=bankSurface(p.xz,t,footprint,swell);
        let resolved=sampled.wind;
        let blend=smoothstep(.54,1.65,pitch);
        swellVariance=resolved.variance*blend;
        swellSlope=mix(swellSlope,resolved.slope,blend);
        windHeight=mix(windHeight,resolved.height,blend);
        surf=mix(surf,resolved.surf,blend);
        bankWave=mix(bankWave,sampled.breaker,blend);
        offshore=mix(offshore,sampled.direction,blend);
    }
    var slope=swellSlope+boatWave.yz;
    // Two independently advected scales break up crests in gusts. Mips average both slopes
    // and their squared length so unresolved detail widens the reflected sun at the horizon.
    let turn=mat2x2f(vec2f(.80,-.60),vec2f(.60,.80));
    let gust=.5+.5*sin(dot(p.xz,vec2f(.041,-.064))-.27*t+.55*sin(.091*p.z));
    // Wind blowing across the cove raises short ripples even where the headland shelters the swell.
    let rippleExposure=sqrt(mix(.24,1.,fetch.x));
    let wind=mix(select(.18,.42,scene.sunDirection.w>.25),select(.48,.97,scene.sunDirection.w>.25),gust)*rippleExposure;
    let warp=.19*p.y*vec2f(.8,-.45);
    let broad=textureSampleGrad(geology,stoneSampler,(p.xz+warp-vec2f(.83,.28)*t)/10.7,px.xz/10.7,py.xz/10.7);
    let fine=textureSampleGrad(geology,stoneSampler,(turn*p.xz-warp-vec2f(.42,.13)*t)/4.3,
                               turn*px.xz/4.3,turn*py.xz/4.3);
    let longSlope=(broad.rg*255.-128.)/360.;
    let shortSlope=(fine.rg*255.-128.)/360.;
    let agitation=smoothstep(.035,.42,length(boatWave.yz));
    let capillary=.48*wind+.42*agitation;
    slope+=wind*longSlope+capillary*transpose(turn)*shortSlope;
    let variance=swellVariance+wind*wind*max(0.,broad.b*.102-dot(longSlope,longSlope))
                 +capillary*capillary*max(0.,fine.b*.102-dot(shortSlope,shortSlope));
    let wake=smoothstep(.032,.29,length(boatWave.yz));
    var bubbles=0.;
    let fieldUv=(p.xz-scene.wakeDomain.xy)*scene.wakeDomain.z;
    if(scene.wakeDomain.w>=1. && all(abs(fieldUv-.5)<vec2f(.495))){
        bubbles=textureSampleLevel(bark,barkSampler,vec2f((fieldUv.x+2.)/3.,fieldUv.y),0.).r;
    }
    var disturbed=0.;
    let boatRange=distance(p.xz,scene.boatPose.xy);
    if(scene.debugLake.z>.5 && boatRange<15.){
        for(var i=0;i<8;i++){
            let impact=scene.paddleRipples[i];let age=impact.z;
            let offset=p.xz-impact.xy;let r=length(offset);
            let crest=r-.08-age*.78;
            let ring=exp(-crest*crest/(.011+age*.022)-age*1.65)*impact.w;
            slope+=offset/max(.035,r)*cos(crest*16.)*ring*.16;
            disturbed+=ring*.76+impact.w*exp(-r*r/(.022+.16*age)-age*3.2);
        }
        let local=canoeLocal(p.xz);
        let station=local.y*sign(scene.boatMotion.x);
        let lead=clamp((2.45-station)/4.3,0.,1.);
        let flare=.16+lead*.83;
        let edge=abs(local.x)-flare;
        let bowWave=exp(-edge*edge/(.014+.095*lead))*smoothstep(-2.,.0,station)*(1.-smoothstep(2.15,2.53,station))*
                    smoothstep(.3,3.3,abs(scene.boatMotion.x));
        disturbed+=bowWave*.94;
        let across=vec2f(scene.boatPose.w,-scene.boatPose.z);
        slope+=across*sign(local.x)*bowWave*.12;
    }
    let n=normalize(vec3f(-slope.x,1.,-slope.y));
    let reflectedRay=reflect(-view,n);
    // At grazing incidence a facet can face the sky yet reflect into the next
    // crest. Below that horizon the return is lake radiance, not the sky probe.
    let horizon=smoothstep(-.035,.055,reflectedRay.y);
    var reflectedColor=vec3f(.009,.039,.045);
    if(horizon>0.){
        var light=mirrorRay(v,p,reflectedRay,footprint,variance);
        if(scene.debugLake.y>0. && scene.debugLake.y<1.){
            light=mix(panorama(reflectedRay,clamp(.48+1.65*log2(1.+footprint),.48,4.5)),light,scene.debugLake.y);
        }
        reflectedColor=mix(reflectedColor,light,horizon);
    }
    let ray=refract(-view,n,1./1.333);
    // Fade to the world-anchored height chart before the moving bed maps
    // end. From high flight the entire lake uses the same survey and no
    // per-pixel search through the local textures is needed.
    let detail=1.-smoothstep(.55*BED_RANGE,BED_RANGE,distance(p,scene.eyeTime.xyz));
    let mapped=scene.debugLake.w>.5 && detail>0.;
    var surveyDepth=16.;
    if(detail<1. && scene.debugLake.w>.5){
        // Open patches skip the bank clip, but their shading needs the same
        // survey as their neighbours as the patch hierarchy changes.
        surveyDepth=clamp(-shoreY,0.,16.);
        if(v.bank<.5){surveyDepth=clamp(-shoreline(p.xz),0.,16.);}
    }
    var depth=surveyDepth+p.y;
    if(mapped){
        depth=mix(bedDepth(p)+p.y,p.y-shoreY,surf.w*(1.-smoothstep(.12,.55,abs(shoreY))));
    }
    var far=17.;
    if(mapped && scene.surfaceRelief.y<0. && (depth>2.5 || (view.y>.65 && scene.eyeTime.y>15.))){
        // Away from the steep bank, project the local bed depth along the
        // refracted ray and correct for the slope at the predicted hit.
        let vertical=max(.5,-ray.y);
        far=depth/vertical;
        far=max(.08,(p.y+bedDepth(p+ray*far))/vertical);
    }else if(mapped && scene.surfaceRelief.y<0. && (surf.w>.99 || bankWave.w>.01)){
        // Use the shallow bank's local slope to predict the intersection.
        // A second depth sample corrects for a rock or a change of slope.
        let vertical=max(.5,-ray.y);
        let guess=max(.02,depth/vertical);
        let delta=p.y+bedDepth(p+ray*guess)-depth;
        let adjusted=guess*clamp(depth/max(.01,depth-delta),.5,1.6);
        let residual=p.y+bedDepth(p+ray*adjusted)-adjusted*vertical;
        let slope=select(vertical,clamp((depth-residual)/adjusted,.45,1.8),bankWave.w>.01);
        far=max(.02,adjusted+clamp(residual/slope,-.5*adjusted,.5*adjusted));
    }else if(mapped){
        // Bracket the first bed crossing, then refine its local linear segment.
        var near=0.; var above=max(0.,depth);
        var below=0.; far=.08;
        for(var i=0;i<9;i++){
            let samplePos=p+ray*far;
            below=samplePos.y+bedDepth(samplePos);
            if(below<=0.) {break;}
            near=far; above=below; far*=2.15;
        }
        if(below>0.){let end=p+ray*far;below=end.y+bedDepth(end);}
        for(var i=0;i<7;i++){
            let fraction=select(.5,clamp(above/max(.00001,above-below),.001,.999),i==0);
            let mid=mix(near,far,fraction); let samplePos=p+ray*mid;
            let error=samplePos.y+bedDepth(samplePos);
            if(abs(error)<.003){far=mid;break;}
            if(error>0.){near=mid;above=error;}else{far=mid;below=error;}
        }
    }
    var bedSample=vec4f(.32,.31,.28,(1.+surveyDepth)/17.);
    if(scene.debugLake.w<.5){bedSample=vec4f(.15,.18,.17,1.);}
    if(mapped){bedSample=mix(bedSample,submerged(p+ray*far),detail);}
    if(detail<1. && scene.debugLake.w>.5){
        let height=max(.02,surveyDepth+p.y);
        depth=mix(height,depth,detail);
        far=mix(height/max(.5,-ray.y),far,detail);
    }
    let hit=p+ray*far;
    let transmission=exp(-far*vec3f(.69,.29,.19));
    let bottomLight=panorama(vec3f(0.,1.,0.),6.);
    // The ray search estimates the horizontal hit. Test shadows at the measured
    // bed, offset by half a depth step so rounded-down RGBA8 heights don't
    // self-shadow in rows on a smooth slope.
    let receiver=vec3f(hit.x,1.-17.*bedSample.a+.5*17./255.,hit.z);
    let bottomSun=scene.sunRadiance.rgb*sunlight().y*shadowAt(receiver,vec3f(0.,1.,0.))/PI;
    let bedLighting=bottomLight*.50+bottomSun*exp(-max(0.,bedSample.a*17.-1.)*vec3f(.50,.22,.15));
    let cove=coveWater(p.xz)*(1.-scene.vegetation.x);
    // Let the blue meltwater disperse into the lake before the edge of the local survey.
    let melt=scene.vegetation.x*smoothstep(-421.,-375.,p.z)*(1.-smoothstep(-183.,-146.,p.z))
        *smoothstep(163.,216.,p.x)*(1.-smoothstep(304.,367.,p.x));
    let deep=mix(vec3f(.006,.028,.044),vec3f(.003,.083,.109),cove)*scene.exterior.rgb;
    var water=mix(deep,linear(bedSample.rgb)*bedLighting,transmission);
    if(cove>.001){
        // The mineral shelf reflects the sun back through the water. Two drifting
        // projected ray fields focus it at the refracted hit, never on the surface.
        let shallow=1.-smoothstep(1.91,11.,far);
        let bedUv=hit.xz+sunlight().xz*hit.y*.52;
        var focus=0.;
        if(shallow>0. && footprint<.35){
            let lod=max(0.,log2(max(1.,footprint*72.)));
            let lobe=textureSampleLevel(needles,leafSampler,(bedUv+warp)*.087+vec2f(.042,.016)*t,lod).a;
            let crossing=textureSampleLevel(needles,leafSampler,turn*(bedUv*.14)-vec2f(.018,.053)*t,lod+.5).a;
            focus=(max(lobe,crossing)-.53)*1.36*shallow*smoothstep(.05,.5,far);
        }
        // Pigment changes in refracted bed space. Dark rock interrupts the
        // pale sand, with the transition to marine blue following depth.
        let bar=.64*valueNoise(hit.xz*.344)+.36*valueNoise(hit.xz*1.27);
        let reef=smoothstep(.55,.81,bar)*smoothstep(.53,1.28,far);
        let aqua=vec3f(.006,.271,.239)*(.38*scene.exterior.rgb+.39*bottomLight+.59*bottomSun);
        let through=exp(-far*vec3f(1.15,.48,.33));
        let litBed=linear(bedSample.rgb)*(bedLighting+bottomSun*focus*.48);
        let lagoon=mix(mix(deep,aqua,shallow),litBed,through)*(1.-.57*reef);
        water=mix(water,lagoon,cove);
    }
    if(melt>0.){
        let stream=p.xz+vec2f(.25,-1.6)*t;
        let braid=valueNoise(stream*.63)+.38*valueNoise(stream*2.7+.23*t);
        let foam=smoothstep(.855,1.29,braid)*(1.-smoothstep(.78,2.36,depth));
        let meltWater=vec3f(.008,.043,.087)+foam*vec3f(.204,.28,.37);
        water=mix(water,meltWater*(.58*scene.exterior.rgb+.42*bottomLight+.45*bottomSun)+.27*water,melt);
    }
    if(scene.debugLake.x>.5 && distance(p.xz,scene.eyeTime.xz)<100.){
        let guide=scene.viewProjection*vec4f(p,1.);
        let sampleUv=nativeUv(guide.xy/guide.w);
        if(all(sampleUv>vec2f(0.)) && all(sampleUv<vec2f(1.))){
            let fish=textureSampleLevel(cedar,woodSampler,sampleUv,0.);
            if(fish.a>0.){
                // A cleared texel contributes neither depth nor colour. Reconstruct its
                // bilinear coverage before using the filtered depth at a fin or body edge.
                let size=vec2i(textureDimensions(cedar,0));
                let texel=clamp(sampleUv*vec2f(size)-.5,vec2f(0.),vec2f(size-1));
                let lo=vec2i(floor(texel));let hi=min(lo+1,size-1);let f=fract(texel);
                let depths=vec4f(textureLoad(cedar,lo,0).a,textureLoad(cedar,vec2i(hi.x,lo.y),0).a,
                                 textureLoad(cedar,vec2i(lo.x,hi.y),0).a,textureLoad(cedar,hi,0).a);
                let weights=vec4f(1.-f.x,f.x,1.-f.x,f.x)*vec4f(1.-f.y,1.-f.y,f.y,f.y);
                let coverage=dot(weights,select(vec4f(0.),vec4f(1.),depths>vec4f(0.)));
                let inv=1./max(.0001,coverage);
                let fishRay=refract(-view,normalize(vec3f(-swellSlope.x,1.,-swellSlope.y)),1./1.333);
                let travel=max(0.,(p.y+fish.a*inv*3.)/max(.15,-fishRay.y));
                let lit=mix(deep,fish.rgb*inv,exp(-travel*vec3f(.69,.29,.19)));
                water=mix(water,lit,coverage*smoothstep(travel-.045,travel+.045,far));
            }
        }
    }
    let f=.0204+.9796*pow(1.-clamp(dot(n,view),0.,1.),5.);
    let rough=clamp(pow(.0013+variance*.54,.25),.19,.43);
    let sparkle=min(3.,highlight(n,view,sunlight(),rough,.0204));
    var sun=scene.sunRadiance.rgb*sparkle;
    if(sparkle>.001){sun*=shadowAt(p,vec3f(0.,1.,0.));}
    var surface=mix(water,reflectedColor,f)+sun+flashlight(p,n,view,vec3f(.009,.039,.045),0.,rough);
    // Only the high, steep downwind faces in exposed gusts begin to break.
    let windCrest=smoothstep(.13,.36,windHeight)*smoothstep(.035,.15,-dot(swellSlope,vec2f(.62,.78)))
                 *smoothstep(.42,.88,fetch.x)*smoothstep(.43,.85,gust)*(1.-smoothstep(.55,3.2,footprint));
    // The foam front rides the deformed wave. Its leading edge is compact,
    // then the spent roller leaves strands which drift back out to sea.
    if(surf.w>.001 && surf.x<24. && depth>-.17){
        let flow=clamp(.5+.5*surf.z-.14*surf.y,0.,1.);
        let advect=vec2f(.19*sin(.52*p.x+.7*t),.68*t+.47*surf.y);
        let curl=vec2f(longSlope.y,-longSlope.x)+.4*shortSlope;
        let wash=textureSampleGrad(geology,stoneSampler,(p.xz+advect+.53*curl)*.185,px.xz*.185,py.xz*.185).a;
        let lace=textureSampleGrad(geology,stoneSampler,turn*(p.xz+.31*advect-.48*curl)*.59,
                 turn*px.xz*.59,turn*py.xz*.59).a;
        let mass=.60*wash+.40*lace;
        let split=valueNoise(p.xz*.59+vec2f(.02,.36)*t);
        let edge=.47*(split-.5)+.28*(mass-.5);
        let front=surf.z-.13*surf.y+edge;
        let roll=surf.z*.72+surf.y*.694+edge;
        let boiling=smoothstep(.6,.99,front);
        let trailing=smoothstep(.15,.95,roll)*(.17+.83*smoothstep(.32,.75,mass));
        let energy=smoothstep(1.1,6.,surf.x)*(1.-smoothstep(13.+4.*split,20.+3.*split,surf.x));
        let jet=energy*(boiling*(.35+.81*mass)+.67*trailing);
        let backwash=1.-smoothstep(.20,1.06,depth+edge);
        let run=1.-smoothstep(2.,9.,surf.x);
        let streaks=smoothstep(.29,.79,mass+.16*split);
        // The spent roller breaks into streaks and drains before the clear
        // forward sheet. Don't trace the intersection with a ring of foam.
        let spent=run*(.19+.81*backwash)*(.28*flow+.58*streaks);
        let turbulence=jet+spent;
        let density=smoothstep(.39,.84,mass+.25*turbulence+.25*edge);
        let fade=surf.w*(1.-smoothstep(.16,1.57,footprint))*smoothstep(.028,.22,depth+.20*edge);
        let chalk=clamp(turbulence*(.19+.86*density),0.,.996)*fade;
        // Light shines through the face just ahead of the tumbling white edge.
        let face=smoothstep(.0,.38,swellSlope.y)*energy*fade;
        let shadow=energy*smoothstep(.44,.95,-surf.y)*.255;
        surface=surface*(1.-fade*shadow)+face*vec3f(.013,.123,.105)*(bottomSun+bottomLight);
        let frothLight=(.37*scene.exterior.rgb+.39*bottomLight+.86*bottomSun);
        let foamColor=vec3f(.74,.83,.88)*frothLight*(.54+.71*mass+.13*boiling);
        surface=mix(surface,foamColor,chalk);
    }
    // Short, steep gravel shores. The front shears into ribbons behind the
    // lip. Foam pools between impacts and wraps the refracted rock silhouettes.
    if(bankWave.w>.001 && depth>-.12){
        let range=bankWave.x;
        let waveSin=bankWave.y;let waveCos=bankWave.z;
        let turb=vec2f(longSlope.y,-longSlope.x)+.47*shortSlope;
        // Water moves landward under the lip and back out in the trough.
        // Reverse that orbital displacement when sampling the foam.
        let orbit=offshore*(.56*waveSin-.17*waveCos);
        let offset=vec2f(.13,-.09)*t+orbit;
        let flakes=textureSampleGrad(geology,stoneSampler,(p.xz+offset+.62*turb)*.26,px.xz*.26,py.xz*.26).a;
        let veins=textureSampleGrad(geology,stoneSampler,turn*(p.xz+1.13*orbit-.38*offset-.39*turb)*.87,
                turn*px.xz*.87,turn*py.xz*.87).a;
        let mass=.56*flakes+.44*veins;
        let islands=valueNoise(p.xz*.96+.47*orbit+vec2f(.15,-.14)*t);
        let edge=.52*(islands-.5)+.38*(mass-.5);
        let lift=waveCos-.17*waveSin+edge;
        let impact=smoothstep(.38,.94,waveCos+.55*waveSin+edge);
        let crest=smoothstep(.66,1.03,lift)*(1.-smoothstep(1.85+islands,4.9+islands,range));
        let aftermath=smoothstep(.23,.95,.47*waveCos+.88*waveSin+edge);
        let shallows=1.-smoothstep(.10,.98,depth+edge);
        let contact=(1.-smoothstep(.02,.25,depth+.21*edge))*smoothstep(-.07,.04,depth);
        let wash=shallows*(.25+.39*impact+.21*waveSin)+contact*(.19+.43*islands);
        let patches=smoothstep(.24,.73,mass+.27*edge);
        let froth=min(1.15,wash+.90*crest+.71*aftermath*patches*(1.-smoothstep(1.,4.,range)));
        let fade=bankWave.w*(1.-smoothstep(.11,.85,footprint))*smoothstep(-.09,.025,depth);
        let lace=smoothstep(.39,.81,mass+.19*froth+.21*edge);
        let density=fade*min(.98,froth*(.12+.98*lace));
        let skylight=scene.exterior.rgb*.49+bottomLight*.53;
        let radiance=skylight+(.52+.42*max(0.,dot(n,sunlight().xyz)))*bottomSun;
        let face=smoothstep(.08,.53,length(swellSlope))*(1.-smoothstep(3.,6.,range));
        let aeration=fade*(.19+.58*face+.21*aftermath)*smoothstep(.05,.70,depth);
        // The thin edge is transparent over submerged cobbles. The trough just
        // in front of the advancing foam is shaded by the raised lip.
        let film=fade*(1.-smoothstep(.01,.14,depth));
        let trough=smoothstep(.34,.97,-waveSin)*face;
        surface=mix(surface,linear(bedSample.rgb)*bedLighting*.62,.69*film);
        surface=surface*(1.-.32*fade*trough)+vec3f(.008,.161,.158)*radiance*aeration;
        let milk=vec3f(.77,.86,.88)*radiance*(.37+.84*mass+.14*crest);
        surface=mix(surface,milk,density);
    }
    let shoal=max(cove,melt);
    if((depth>=.61+.93*melt || depth<=-.085) && wake==0. && bubbles==0. && disturbed==0. && windCrest==0.){return surface;}
    let rising=smoothstep(-.10,.44,v.motion.x);
    let shallows=(1.-smoothstep(.025,.61,max(0.,depth)))*smoothstep(-.085,.035,depth);
    let breaker=shallows*(.26+.74*rising)*(.38+.62*smoothstep(-.14,.15,p.y))*(1.-surf.w)*(1.-bankWave.w);
    var surge=0.;
    if(melt>.001){
        let ripple=valueNoise(p.xz*.52+vec2f(.01,.07)*t);
        let run=.5+.5*cos(8.1*(depth-p.y*.73)+2.34*t+.72*sin(.47*p.x)+1.9*ripple);
        let ragged=.48*valueNoise(p.xz*1.79+warp)+.52*ripple;
        let whitecap=smoothstep(.17,.73,ragged+.22*(rising-.5));
        let eddies=melt*smoothstep(.18,.73,run)*smoothstep(.22,.76,ripple)*(1.-smoothstep(.54,1.39,depth));
        surge=eddies*(.13+1.09*whitecap)*smoothstep(-.075,.02,depth);
    }
    let activity=clamp(disturbed+.95*bubbles+min(.34,.19*wake)+breaker*1.35+.54*windCrest+surge,0.,1.);
    if(activity<=0.){return surface;}
    let drift=p.xz+vec2f(.065,-.04)*t;
    let clumps=valueNoise(drift*4.7+vec2f(.13,-.19)*t);
    let filaments=valueNoise(drift*19.+vec2f(clumps*2.4));
    let flecks=valueNoise(drift*57.);
    let lace=smoothstep(.59-activity*.19,.72-activity*.19,.55*clumps+.32*filaments+.13*flecks);
    let cell=abs(.55*clumps+.45*filaments-.52);
    let rims=1.-smoothstep(.025,.105,cell);
    let foam=activity*mix(.55*lace+.45*rims,.475,smoothstep(.028,.27,footprint));
    let whitewater=vec3f(.60,.71,.74)*(.45*scene.exterior.rgb+bottomLight*.41+bottomSun*.55);
    let froth=clamp(foam*(.84+.53*cove-.26*melt)+surge*(.12+.29*clumps),0.,.96);
    return mix(surface,whitewater*(1.+.43*shoal),froth);

}
// Integrated density across a finite three-dimensional volume. Wind shears older smoke downwind.
fn plumeDensity(local:vec3f)->f32 {
    let h=local.y/4.4;
    let age=scene.eyeTime.w*.46-local.y;
    let center=vec2f(.10*local.y*local.y+.17*sin(age*2.7)*h,.23*sin(age*2.1+1.)*h);
    let w=.09+.56*h;
    let radial=(local.xz-center)/w;
    let turbulence=.70+.21*sin(2.8*age+radial.x*2.+sin(radial.y*2.3))+.09*sin(8.2*age+radial.y*3.8);
    return exp(-dot(radial,radial)*1.85)*turbulence*(1.-smoothstep(.42,1.,h));
}
fn smoke(v:Surface)->vec4f {
    let origin=eyePosition()-scene.flue.xyz;
    let ray=normalize(v.world-eyePosition());
    let nearBox=vec3f(-1.1,0.,-1.25); let farBox=vec3f(3.4,4.4,1.25);
    let inside=all(origin>=nearBox) && all(origin<=farBox);
    if((dot(v.normal,ray)>0.) != inside) { discard; }
    let inv=vec3f(1.)/select(vec3f(.00001),ray,abs(ray)>vec3f(.00001));
    let lo=(nearBox-origin)*inv; let hi=(farBox-origin)*inv;
    let enter=min(lo,hi); let leave=max(lo,hi);
    let a=max(0.,max(enter.x,max(enter.y,enter.z)));
    let b=min(leave.x,min(leave.y,leave.z));
    let step=max(0.,b-a)/32.;
    var density=0.;
    for(var i=0;i<32;i++) { density+=plumeDensity(origin+ray*(a+(f32(i)+.5)*step))*step; }
    let opacity=1.-exp(-density*.86);
    if(opacity<.003) { discard; }
    let center=eyePosition()+ray*(.5*(a+b));
    return vec4f(aerial(vec3f(.34,.32,.30)*scene.exterior.rgb+vec3f(.26,.32,.45)*scene.illumination.w,center),opacity);
}
// Four wrapped scans share a colour atlas and matched normal/roughness/AO tiles.
fn geoUv(uv:vec2f,tile:vec2f)->vec2f {
    return .5*(tile+(vec2f(4.)+fract(uv)*1016.)/1024.);
}
// Preserve grain and pebble detail at a grazing angle on backends with isotropic samplers.
// Tint's Vulkan combined descriptors need an explicit texture/sampler pair at each tap.
struct GrainFilter { axis:vec2f, dx:vec2f, dy:vec2f, single:bool }
fn grainFilter(size:vec2u,dx:vec2f,dy:vec2f)->GrainFilter {
    let x=length(dx*vec2f(size));let y=length(dy*vec2f(size));
    return GrainFilter(select(dy,dx,x>=y),select(dx,dx*.25,x>=y),select(dy*.25,dy,x>=y),
                       max(x,y)<2.*max(1.,min(x,y)));
}
fn geologyGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(geology,0),dx,dy);
    if(f.single){return textureSampleGrad(geology,stoneSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleGrad(geology,stoneSampler,uv-.375*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(geology,stoneSampler,uv-.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(geology,stoneSampler,uv+.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(geology,stoneSampler,uv+.375*f.axis,f.dx,f.dy).rgb);
}
fn floorMapGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(floorMap,0),dx,dy);
    if(f.single){return textureSampleGrad(floorMap,floorSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleGrad(floorMap,floorSampler,uv-.375*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(floorMap,floorSampler,uv-.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(floorMap,floorSampler,uv+.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(floorMap,floorSampler,uv+.375*f.axis,f.dx,f.dy).rgb);
}
fn cedarGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(cedar,0),dx,dy);
    if(f.single){return textureSampleGrad(cedar,woodSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleGrad(cedar,woodSampler,uv-.375*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(cedar,woodSampler,uv-.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(cedar,woodSampler,uv+.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(cedar,woodSampler,uv+.375*f.axis,f.dx,f.dy).rgb);
}
fn stoneColorGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(stoneColor,0),dx,dy);
    if(f.single){return textureSampleGrad(stoneColor,rockSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleGrad(stoneColor,rockSampler,uv-.375*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(stoneColor,rockSampler,uv-.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(stoneColor,rockSampler,uv+.125*f.axis,f.dx,f.dy).rgb+
                textureSampleGrad(stoneColor,rockSampler,uv+.375*f.axis,f.dx,f.dy).rgb);
}
fn geoColor(uv:vec2f,tile:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    return geologyGrain(geoUv(uv,tile),dx*.496,dy*.496);
}
// The meadow and path scans share an atlas with unrelated neighbours. Wrap the
// filter footprint inside its own panel, including where both axes wrap at once.
fn floorPanelTap(st:vec2f,dx:vec2f,dy:vec2f,panel:f32,surface:bool)->vec4f {
    let scale=vec2f(.5,1.);
    let at=(st+vec2f(panel,0.))*scale;
    if(surface){return textureSampleGrad(detail,detailSampler,at*.5,dx*scale*.5,dy*scale*.5);}
    return vec4f(floorMapGrain(at,dx*scale,dy*scale),1.);
}
fn floorPanel(uv:vec2f,dx:vec2f,dy:vec2f,panel:f32,surface:bool)->vec4f {
    let st=fract(uv);
    let radius=clamp(1.5*max(length(dx),length(dy)),select(.5/2048.,.5/1024.,surface),.25);
    let a=clamp(st,vec2f(radius),vec2f(1.-radius));
    var sample=floorPanelTap(a,dx,dy,panel,surface);
    if(all(st==a)){return sample;}
    let b=select(vec2f(radius),vec2f(1.-radius),st<vec2f(.5));
    let weight=abs(st-a)*(.5/radius);
    if(weight.x>0.){sample=mix(sample,floorPanelTap(vec2f(b.x,a.y),dx,dy,panel,surface),weight.x);}
    if(weight.y>0.){
        var other=floorPanelTap(vec2f(a.x,b.y),dx,dy,panel,surface);
        if(weight.x>0.){other=mix(other,floorPanelTap(b,dx,dy,panel,surface),weight.x);}
        sample=mix(sample,other,weight.y);
    }
    return sample;
}
struct GroundSample { base:vec3f, normal:vec3f, rough:f32, ao:f32, sun:f32 };
fn scannedGround(n:vec3f,px:vec3f,py:vec3f,uv:vec2f,tile:vec2f,dx:vec2f,dy:vec2f)->GroundSample {
    let coord=geoUv(uv,tile);
    let m=textureSampleGrad(detail,detailSampler,vec2f(.5+coord.x*.5,coord.y),
            dx*vec2f(.248,.496),dy*vec2f(.248,.496));
    let xy=(m.rg*2.-1.)*vec2f(-1.,1.);
    return GroundSample(geoColor(uv,tile,dx,dy),bump(n,px,py,dx,dy,xy/max(.46,sqrt(max(.01,1.-dot(xy,xy))))),
        clamp(m.b,.16,.98),mix(.27,1.,m.a),1.);
}
fn blendGround(a:GroundSample,b:GroundSample,t:f32)->GroundSample {
    return GroundSample(mix(a.base,b.base,t),normalize(mix(a.normal,b.normal,t)),mix(a.rough,b.rough,t),
                       mix(a.ao,b.ao,t),mix(a.sun,b.sun,t));
}
// Resolve fractures and grit on the existing surface. Dividing by the low-pass
// sample removes the scan's own colour and illumination at landscape scales.
fn mineralGrain(ground:GroundSample,p:vec3f,n:vec3f,px:vec3f,py:vec3f,exposed:f32)->GroundSample {
    let shear=vec2f(.43,-.61);
    let uv=(p.xz+shear*p.y)*.47;
    let dx=(px.xz+shear*px.y)*.47;let dy=(py.xz+shear*py.y)*.47;
    let detailWeight=1.-smoothstep(.045,.36,max(length(dx),length(dy)));
    if(detailWeight<=0.){return ground;}
    let chart=vec2f(0.,select(1.,0.,exposed>.5));
    let scan=scannedGround(n,px,py,uv,chart,dx,dy);
    let weights=vec3f(.25,.55,.20);
    let average=textureSampleLevel(geology,stoneSampler,geoUv(uv,chart),6.).rgb;
    let grain=clamp((dot(scan.base,weights)+.025)/(dot(average,weights)+.025),.52,1.62);
    var out=ground;
    out.base*=mix(1.,grain,.93*detailWeight);
    out.normal=normalize(ground.normal+.86*detailWeight*(scan.normal-n));
    out.rough=mix(ground.rough,scan.rough,.27*detailWeight);
    return out;
}
// One packed texture contains slope in RG and rock lightness in B. Project the same
// bedding elevation on both sides of a buttress and use a top projection on the scree.
fn headwallMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f)->GroundSample {
    let phase=dot(p.xz,vec2f(.0043,.0061));
    let dip=vec2f(.107,-.081)+9.*cos(phase)*vec2f(.0043,.0061);
    let down=-vec3f(dip.x,1.,dip.y);
    let bed=-(p.y+dot(p.xz,vec2f(.107,-.081))+9.*sin(phase));
    let gx=dot(px,down);let gy=dot(py,down);
    let sides=vec2f(1./163.,1./118.);
    let sideX=textureSampleGrad(bark,barkSampler,vec2f(p.z,bed)*sides,
            vec2f(px.z,gx)*sides,vec2f(py.z,gy)*sides).rgb;
    let sideZ=textureSampleGrad(bark,barkSampler,vec2f(p.x,bed)*sides+vec2f(.31,.08),
            vec2f(px.x,gx)*sides,vec2f(py.x,gy)*sides).rgb;
    let cap=textureSampleGrad(bark,barkSampler,(p.xz+vec2f(.22,-.38)*p.y)/137.,
            (px.xz+vec2f(.22,-.38)*px.y)/137.,(py.xz+vec2f(.22,-.38)*py.y)/137.).rgb;
    let weights=pow(abs(n),vec3f(4.));let w=weights/dot(weights,vec3f(1.));
    let x=sideX.rg*2.-1.;let z=sideZ.rg*2.-1.;let top=cap.rg*2.-1.;
    let gradient=w.x*(vec3f(0.,0.,.73*x.x)+down*x.y)+w.z*(vec3f(.73*z.x,0.,0.)+down*z.y)
            +w.y*vec3f(top.x,.22*top.x-.38*top.y,top.y);
    let detailNormal=normalize(n-1.65*(gradient-n*dot(n,gradient)));
    let value=dot(vec3f(sideX.b,cap.b,sideZ.b),w);
    // A second, larger outcrop breaks up repetition across long faces. Its colour
    // and cavity survive after the fine bedding becomes smaller than a pixel.
    let along=vec3f(.59,0.,.81);
    let ledges=textureSampleGrad(bark,barkSampler,vec2f(dot(p,along),bed)*vec2f(.0023,.0030)+vec2f(.27,.53),
            vec2f(dot(px,along)*.0023,gx*.0030),vec2f(dot(py,along)*.0023,gy*.0030)).rgb;
    let ledgeSlope=(ledges.r-.5)*along+(ledges.g-.5)*down;
    var faceNormal=normalize(detailNormal-.85*(ledgeSlope-n*dot(n,ledgeSlope)));
    var rock=clamp(.408+1.32*(value-.43)+.55*(ledges.b-.43),.135,.72);
    // Smaller joints dip through the same beds. Their relief carries the eye from
    // a buttress tens of metres across to the fractures within arm's reach.
    let resolved=1.-smoothstep(.24,1.15,max(length(px),length(py)));
    if(resolved>0.){
        let strike=vec3f(.79,.08,-.61);
        let joints=textureSampleGrad(bark,barkSampler,vec2f(dot(p,strike)*.061,bed*.099)+vec2f(.41,.72),
                vec2f(dot(px,strike)*.061,gx*.099),vec2f(dot(py,strike)*.061,gy*.099)).rgb;
        let seams=(joints.r-.5)*strike+1.28*(joints.g-.5)*down;
        faceNormal=normalize(faceNormal-1.28*resolved*(seams-n*dot(n,seams)));
        rock*=1.+resolved*clamp(1.34*(joints.b-.45),-.37,.39);
    }
    return GroundSample(vec3f(1.025,1.,.975)*rock,faceNormal,.89,
            mix(.47,1.,smoothstep(.15,.55,value)) * mix(.81,1.,smoothstep(.15,.48,ledges.b)),1.);
}
// Decorrelate repeated scans with overlapping triangular patches. Use the same
// chart and gradients for the colour and material channels at each vertex.
fn tileOffset(cell:vec2f)->vec2f {
    let q=fract(vec3f(cell.xyx)*vec3f(.1031,.1030,.0973));
    let r=q+dot(q,q.yzx+33.33);
    return fract((r.xx+r.yz)*r.zy);
}
fn litterValue(uv:vec2f,dx:vec2f,dy:vec2f,cell:vec2f)->f32 {
    let offset=tileOffset(cell);
    let axis=normalize(offset-vec2f(.499,.501));
    let spin=mat2x2f(axis,vec2f(-axis.y,axis.x));
    // Only luminance is used in these three rotated patches. Mirroring each repeat
    // keeps the filtered edge continuous with one lookup per patch on distant terrain.
    let local=1.-abs(2.*fract((spin*uv+offset)*.5)-1.);
    let inset=clamp(1.5*max(length(dx),length(dy)),.5/2048.,.25);
    let atlas=vec2f(.5,1.);
    let st=clamp(local,vec2f(inset),vec2f(1.-inset))*atlas;
    return dot(textureSampleGrad(floorMap,floorSampler,st,(spin*dx)*atlas,(spin*dy)*atlas).rgb,vec3f(.23,.62,.15));
}
// Forest litter and open meadow soil have the same underlying scan. Overlapping
// rotated patches break the regular repetition that reads as a grid across a valley.
fn basinLitter(p:vec3f,px:vec3f,py:vec3f)->f32 {
    let uv=p.xz*.12; let dx=px.xz*.12;let dy=py.xz*.12;
    let grid=.69*vec2f(uv.x-.57735*uv.y,1.1547*uv.y);
    let cell=floor(grid);let f=fract(grid);
    let upper=f.x+f.y>1.;
    let bary=select(vec3f(1.-f.x-f.y,f.x,f.y),vec3f(f.x+f.y-1.,1.-f.y,1.-f.x),upper);
    let w=bary*bary;
    let values=vec3f(litterValue(uv,dx,dy,select(cell,cell+1.,upper)),
        litterValue(uv,dx,dy,cell+vec2f(1.,0.)),litterValue(uv,dx,dy,cell+vec2f(0.,1.)));
    return clamp((dot(w,values)/dot(w,vec3f(1.))+.08)/.452,.63,1.43);
}
struct GroundTiles { a:vec2f, b:vec2f, c:vec2f, weights:vec3f };
fn groundTiles(uv:vec2f)->GroundTiles {
    let grid=vec2f(uv.x-.57735*uv.y,1.1547*uv.y)*.63;
    let cell=floor(grid);let f=fract(grid);
    let upper=f.x+f.y>1.;
    let corner=select(cell,cell+1.,upper);
    let bary=select(vec3f(1.-f.x-f.y,f.x,f.y),vec3f(f.x+f.y-1.,1.-f.y,1.-f.x),upper);
    let weights=pow(max(bary,vec3f(0.)),vec3f(2.6));
    return GroundTiles(tileOffset(corner),tileOffset(cell+vec2f(1.,0.)),tileOffset(cell+vec2f(0.,1.)),weights);
}
fn groundScan(p:vec3f,n:vec3f,px:vec3f,py:vec3f,tile:vec2f,metres:f32)->GroundSample {
    let uv=p.xz/metres;let dx=px.xz/metres;let dy=py.xz/metres;
    let blend=groundTiles(uv);let weights=blend.weights;
    let a=scannedGround(n,px,py,uv+blend.a,tile,dx,dy);
    let b=scannedGround(n,px,py,uv+blend.b,tile,dx,dy);
    let c=scannedGround(n,px,py,uv+blend.c,tile,dx,dy);
    return blendGround(blendGround(a,b,weights.y/max(.00001,weights.x+weights.y)),c,
                       weights.z/max(.00001,weights.x+weights.y+weights.z));
}
fn meadowWeight(p:vec3f,canopyCover:f32)->f32 {
    let clearings=.54+.24*sin(dot(p.xz,vec2f(.18,.11))+.86*sin(p.z*.31))+.20*sin(p.x*.61-p.z*.45);
    return (1.-.62*canopyCover)*smoothstep(.05,.64,clearings)*smoothstep(.28,1.65,p.y+.36*sin(p.x*.4));
}
fn meadowUv(p:vec3f)->vec2f {return p.xz*.13+vec2f(.04*sin(p.z*.31),.035*sin(p.x*.27));}
fn upland(p:vec3f,n:vec3f,px:vec3f,py:vec3f,metres:f32,canopyCover:f32)->GroundSample {
    let weight=meadowWeight(p,canopyCover);
    var soil:GroundSample;
    if(weight<1.){soil=groundScan(p,n,px,py,vec2f(0.,1.),metres);}
    if(weight<=0.){return soil;}
    let uv=meadowUv(p);
    let dx=px.xz*.13+vec2f(.0124*cos(p.z*.31)*px.z,.00945*cos(p.x*.27)*px.x);
    let dy=py.xz*.13+vec2f(.0124*cos(p.z*.31)*py.z,.00945*cos(p.x*.27)*py.x);
    let albedo=floorPanel(uv,dx,dy,0.,false).rgb;
    let m=floorPanel(uv,dx,dy,0.,true);
    let meadow=GroundSample(albedo,bump(n,px,py,dx,dy,(m.rg*2.-1.)*vec2f(-1.,1.)),m.b,mix(.3,1.,m.a),1.);
    if(weight>=1.){return meadow;}
    return blendGround(soil,meadow,weight);
}
fn shoreBands(p:vec3f)->f32 {return .47*sin(p.z*.31+p.x*.17)+.29*sin(p.x*.73-p.z*.64);}
fn basinExposure(p:vec3f,n:vec3f,soil:f32,chlorophyll:f32)->f32 {
    let slope=1.-smoothstep(.55,.94,n.y);
    let alpine=smoothstep(115.,450.,p.y);
    return clamp(max(slope*(1.-.55*chlorophyll),alpine*(1.-.87*soil)),0.,1.);
}
fn groundMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f,cover:f32)->GroundSample {
    let bands=shoreBands(p);
    let soil=smoothstep(.18,1.40,p.y+bands);
    let submerged=1.-smoothstep(-1.3,.16,p.y+bands*.36);
    var cobbles:GroundSample;
    if(soil<1. && submerged<1.){
        let strength=scene.surfaceRelief.z*smoothstep(.65,2.5,projectedRelief(PEBBLE_DEPTH,distance(eyePosition(),p)));
        if(strength>0.){cobbles=pebbleGround(p,n,px,py,strength);}
        else{cobbles=groundScan(p,n,px,py,vec2f(1.,0.),PEBBLE_PERIOD);}
    }
    if(submerged>0.){
        let bed=groundScan(p,n,px,py,vec2f(1.,1.),2.56);
        if(submerged>=1.){return bed;}
        return blendGround(cobbles,bed,submerged);
    }
    if(soil<=0.){return cobbles;}
    let turf=upland(p,n,px,py,2.38,cover);
    if(soil>=1.){return turf;}
    return blendGround(cobbles,turf,soil);
}
fn cliffMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f)->GroundSample {
    let w=pow(abs(n),vec3f(4.));let weights=w/max(.0001,w.x+w.y+w.z);
    let x=scannedGround(n,px,py,p.zy*.22,vec2f(0.),px.zy*.22,py.zy*.22);
    let y=scannedGround(n,px,py,p.xz*.22,vec2f(0.),px.xz*.22,py.xz*.22);
    let z=scannedGround(n,px,py,p.xy*.22,vec2f(0.),px.xy*.22,py.xy*.22);
    return blendGround(blendGround(x,y,weights.y/max(.0001,weights.x+weights.y)),z,weights.z);
}

// Keep broad ripples visible after the individual grains have fallen below a pixel.
struct Deposit { surface:GroundSample, coverage:f32 };
fn pointMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f,cover:f32,habitat:vec3f)->Deposit {
    let frost=scene.vegetation.x;
    let strand=habitat.r*(1.-smoothstep(1.02,1.74,p.y+.23*shoreBands(p)));
    if(max(strand,frost)<.003){return Deposit();}
    let turn=mat2x2f(vec2f(.80,.60),vec2f(-.60,.80));
    let scale=mix(.61,.39,frost);
    let uv=p.xz*scale;
    let grain=textureSampleGrad(needles,leafSampler,uv,px.xz*scale,py.xz*scale);
    let warp=vec2f(.024*sin(.67*p.x+.81*p.z),.02*sin(1.4*p.z-.79*p.x));
    let wind=textureSampleGrad(needles,leafSampler,turn*(p.xz*.15+warp),turn*px.xz*.15,turn*py.xz*.15);
    let patches=.61*valueNoise(p.xz*.51)+.39*valueNoise(p.xz*1.8);
    let drift=n.y+.33*(patches-.5)+.15*(wind.b-.5);
    let powder=smoothstep(.41,.68,drift)*smoothstep(.018,.29,p.y+.32*(patches-.5));
    let deposit=mix(strand,frost*powder,smoothstep(.01,.10,frost));
    let grit=grain.b-.50;
    let slopes=(grain.rg*2.-1.)*mix(.49,.27,frost)+transpose(turn)*(wind.rg*2.-1.)*.36;
    let normal=normalize(n+vec3f(slopes.x,0.,slopes.y)*n.y);
    let quartz=sedimentTint(p)*(1.+.65*grit+.22*(wind.b-.50));
    let flecks=smoothstep(.72,.91,grain.b);
    let salt=mix(vec3f(.69,.78,.88),vec3f(.97,.98,1.),.19+.67*patches)*(1.+.22*grit+.06*flecks);
    var result=GroundSample(mix(quartz,salt,frost),normal,mix(.73,.87,frost)-.16*grit,
        habitat.b*(1.-cover*.14)*(.94+.12*wind.b),1.);
    if(deposit>=.997){return Deposit(result,1.);}
    if(frost>.62){
        // Carve a dark, fractured face into the exposed side of the drift.
        var under=headwallMaterial(p*4.,n,px*4.,py*4.);
        under.base*=vec3f(.59,.67,.76);
        under.ao*=.84;
        let split=smoothstep(.13,.46,under.base.r+.22*patches);
        let cliff=blendGround(under,result,smoothstep(.09,.85,deposit+.43*(split-.52)));
        if(frost>=.94){return Deposit(cliff,1.);}
        // Expose rock continuously while snow accumulates along the river.
        let face=smoothstep(.62,.94,frost);
        let coverage=mix(deposit,1.,face);
        return Deposit(blendGround(result,cliff,face/max(.0001,coverage)),coverage);
    }
    return Deposit(result,deposit);
}

struct Crown { leaf:vec4f, normal:vec3f, world:vec3f };
fn sampleCrown(v:Surface,uv:vec2f,dx:vec2f,dy:vec2f)->Crown{
    let index=floor(v.tree.y);let group=floor(index/FIR_ANGLES)*FIR_ANGLES;
    let next=group+(index-group+1.)%FIR_ANGLES;
    let tile=FIR_TILE;
    let st=clamp(vec2f(uv.x,1.-uv.y),vec2f(.0015),vec2f(.9985));
    // Once a crown is only a few pixels wide, small changes in elevation are unresolved.
    // Retain continuous angular blends as a camera passes from one captured row to the next.
    let footprint=max(length(dx),length(dy));
    let distant=smoothstep(.033,.14,footprint);
    // Keep both captured directions across a smooth transition. A subpixel
    // branch fan needs only one directional sample for most viewing angles.
    // Keep intermediate angles on the close silhouette. At small sizes
    // avoid fetching four directions when a single view already resolves it.
    let economical=scene.vegetation.y<.9;
    let transition=select(distant,smoothstep(.006,.046,footprint),economical);
    let azimuthDead=.39*transition;
    let t=clamp((fract(v.tree.y)-azimuthDead)/(1.-2.*azimuthDead),0.,1.);
    let blendAzimuth=t>0. && t<1.;
    let dead=select(.27,.385,economical)*transition;
    let elevation=clamp((fract(v.inclination)-dead)/(1.-2.*dead),0.,1.);
    let row=min(4.,floor(v.inclination)+select(0.,1.,elevation>=1.));
    let blend=elevation>0. && elevation<1. && row<4.;
    let profile=floor(index/FIR_ANGLES);
    let atlasRow=floor(profile/FIR_COLUMNS)*FIR_ROWS+row;
    let atlasCol=(profile%FIR_COLUMNS)*FIR_ANGLES;
    let a=(vec2f(atlasCol+select(index,next,t>=1.)-group,atlasRow)+st)*tile;
    let b=(vec2f(atlasCol+next-group,atlasRow)+st)*tile;
    let perView=tile*vec2f(1.,-1.)*min(1.,.16/max(.001,footprint));
    let gx=dx*perView;let gy=dy*perView;
    let c0=textureSampleGrad(cedar,woodSampler,a,gx,gy);
    var base=vec4f(c0.rgb*c0.a,c0.a);
    if(blendAzimuth){let c1=textureSampleGrad(cedar,woodSampler,b,gx,gy);base=mix(base,vec4f(c1.rgb*c1.a,c1.a),t);}
    let up=vec2f(0.,tile.y);
    if(blend){
        let c2=textureSampleGrad(cedar,woodSampler,a+up,gx,gy);
        var upper=vec4f(c2.rgb*c2.a,c2.a);
        if(blendAzimuth){let c3=textureSampleGrad(cedar,woodSampler,b+up,gx,gy);upper=mix(upper,vec4f(c3.rgb*c3.a,c3.a),t);}
        base=mix(base,upper,elevation);
    }
    // Discard demotes the invocation. Return explicitly so masked pixels skip
    // the normal atlas and lighting after translation to browser shaders.
    if(base.a<mix(.25,.37,distant)){return Crown();}
    var surface=textureSampleGrad(reflection,lakeSampler,a,gx,gy);
    if(blendAzimuth){surface=mix(surface,textureSampleGrad(reflection,lakeSampler,b,gx,gy),t);}
    if(blend){
        var upper=textureSampleGrad(reflection,lakeSampler,a+up,gx,gy);
        if(blendAzimuth){upper=mix(upper,textureSampleGrad(reflection,lakeSampler,b+up,gx,gy),t);}
        surface=mix(surface,upper,elevation);
    }
    surface/=base.a;
    let local=surface.rgb*2.-1.;
    let normal=normalize(vec3f(v.tree.z*local.x-v.tree.w*local.z,local.y,v.tree.w*local.x+v.tree.z*local.z));
    return Crown(vec4f(base.rgb/base.a,base.a),normal,v.world+v.normal*((surface.a-.5)*20.));
}
struct CloudRay { @builtin(position) clip:vec4f, @location(0) ray:vec3f };
@vertex fn skyVertex(v:WorldVertex)->CloudRay {
    var out:CloudRay;out.ray=v.position;
    let dir=vec3f(v.position.x,select(v.position.y,-v.position.y,scene.passInfo.x==1.),v.position.z);
    out.clip=scene.viewProjection*vec4f(scene.eyeTime.xyz+dir,1.);
    if(immersion()==1.){out.clip.z=out.clip.w*mix(scene.passInfo.w,scene.passInfo.z,.00001);}
    return out;
}
fn nightSky(ray:vec3f,mu:f32,direct:f32)->vec3f {
    let horizon=1.-smoothstep(.0,.68,ray.y);
    let sky=mix(vec3f(.0007,.0016,.005),vec3f(.006,.012,.024),horizon*horizon);
    let uv=ray.xz*(132./(1.+max(0.,ray.y)));
    let cell=floor(uv);
    let d=fract(uv)-.15-.70*vec2f(valueHash(cell),valueHash(cell+47.));
    let stars=pow(valueHash(cell-83.),22.)*exp(-128.*dot(d,d))*smoothstep(.025,.35,ray.y);
    let moon=2.6*smoothstep(.999935,.999961,mu)+.09*pow(max(0.,mu),780.)+.018*pow(max(0.,mu),24.);
    return sky+vec3f(.75,.86,1.)*(.45*stars+moon*direct);
}
@fragment fn skyFragment(v:CloudRay)->@location(0) vec4f {
    let eye=eyePosition();let ray=normalize(v.ray);let sun=sunlight();
    if(immersion()==1.){return vec4f(underwaterLight(ray,96.),1.);}
    let morning=scene.sunDirection.w>.25;let direct=select(0.,1.,scene.sunRadiance.r>0.);
    let mu=dot(ray,sun);
    var sky:vec3f;
    let night=scene.exterior.w;
    if(night>=1.){sky=nightSky(ray,mu,direct);}
    else if(night<=0.){sky=clearAtmosphere(ray,sun,morning,direct,eye.y)+3.25*solarDisc(mu)*scene.sunRadiance.rgb;}
    else{
        // Sweep the disc below the horizon while the last light fades. The
        // moon stays fixed in the direction of the cached night shadows.
        let setting=normalize(vec3f(sun.x,sun.y-.59*night,sun.z));
        let day=1.-night;
        let glow=clearAtmosphere(ray,setting,morning,direct,eye.y)*(day*day*day);
        let disc=solarDisc(dot(ray,setting))*scene.sunRadiance.rgb*(3.25*(1.-smoothstep(.46,.6,night)));
        sky=glow+disc+nightSky(ray,mu,direct)*smoothstep(.55,1.,night);
    }
    let flash=vec3f(.65,.81,1.1)*scene.illumination.w*pow(max(0.,dot(ray,normalize(vec3f(.03,.23,-1.)))),9.);
    let daylight=aerial(sky+flash,eye+ray*CLOUD_REACH);
    if(immersion()==0.){return vec4f(daylight,1.);}
    return vec4f(mix(daylight,underwaterLight(ray,96.),waterline(ray)),1.);
}
fn foliageIrradiance(world:vec3f,normal:vec3f,cover:f32)->vec3f{
    let sun=sunlight();let visibility=terrainShadow(world,normal);
    let up=.5+.5*normal.y;
    let skyIrr=mix(select(vec3f(.49,.64,.82),vec3f(.59,.71,.91),scene.sunDirection.w>.25),
                   vec3f(.22,.39,.663),scene.vegetation.x);
    let canopyFill=mix(vec3f(.36,.40,.30),skyIrr,.28+.72*up);
    let ndl=dot(sun,normal);
    let transmitted=max(0.,-ndl)*(.26+.24*pow(max(0.,dot(sun,normalize(world-eyePosition()))),3.));
    let scatter=.055+.74*max(0.,ndl)+transmitted;
    let probe=localIrradiance(world,normal,cover);
    return canopyFill*probe.a*scene.exterior.rgb+scene.sunRadiance.rgb*cloudLight(world)*(scatter*visibility+probe.rgb)
        +flashlight(world,normal,normalize(eyePosition()-world),vec3f(1.),0.,.91);
}
fn foliageAir(world:vec3f,lit:vec3f)->vec3f{
    let haze=1.-exp(-length(eyePosition()-world)*.000125);
    return aerial(mix(lit,vec3f(.24,.30,.34)*scene.exterior.rgb,haze*.42),world);
}
// Mips combine many small shoots. Keep gaps open at medium range before
// compensating for the lost subpixel silhouette in the far field.
fn needleCutoff(p:vec3f)->f32{
    return mix(.36,.18,smoothstep(27.,97.,distance(eyePosition(),p)));
}
fn foliageLight(world:vec3f,normal:vec3f,albedo:vec3f,cover:f32)->vec4f{
    let snow=snowOnFir(world,normal,albedo);
    var spray=albedo*mix(vec3f(.90,1.08,.92),vec3f(.52,.557,.686),scene.vegetation.x);
    // The same metre-scale pockets that catch snow separate the cooler inner
    // needles from exposed yellow-green shoots. Fade before the detail aliases.
    if(scene.vegetation.x<.01){
        let reach=1.-smoothstep(58.,175.,distance(eyePosition(),world));
        if(reach>0.){
            let growth=valueNoise(world.xz*1.78+vec2f(.64,-.89)*world.y);
            let tips=smoothstep(.26,.84,growth+.12*normal.y);
            let shoot=mix(vec3f(.28,.43,.58),vec3f(1.48,1.31,.86),tips);
            spray*=mix(vec3f(1.),shoot,reach);
        }
    }
    let surface=mix(spray,vec3f(.397,.489,.612)*(.64+min(.53,albedo.g*3.4)),snow);
    let facing=normalize(normal+vec3f(0.,.78*snow,0.));
    let skylight=foliageIrradiance(world,facing,cover);
    return vec4f(foliageAir(world,surface*skylight),1.);
}

struct GrassSurface {
    @builtin(position) clip:vec4f,
    @location(0) world:vec3f,
    @location(1) normal:vec3f,
    @location(2) pigment:vec3f,
};
@vertex fn grassVertex(v:Input)->GrassSurface { return grassSurface(v); }
fn grassSurface(v:Input)->GrassSurface {
    var o:GrassSurface;
    let cs=cos(v.rotation.x);let sn=sin(v.rotation.x);
    let rot=mat2x2f(cs,sn,-sn,cs);
    let grade=(vec2f(v.rotation.y%2048.,floor(v.rotation.y/2048.))-1024.)/512.;
    let flex=v.position.y*v.position.y;
    // Fade the last subpixel fans into the supporting triangle before the
    // visibility cutoff in ForestStands. Collapse the footprint as well so a
    // flattened fan cannot flicker against the soil at grazing angles.
    let range=distance(eyePosition(),v.placement.xyz);
    let reach=select(2.,1.52,scene.passInfo.x==1.)*scene.hullState.w*(.88+.038*v.rotation.x);
    let height=1.-smoothstep(.71*reach,reach,range);
    let rest=rot*v.position.xz*v.placement.w;
    let visibility=windVisibility(v.placement.xz);
    var pressure=0.;
    if(visibility>0.){pressure=windPressure(v.placement.xz+rest,scene.eyeTime.w)*visibility;}
    let xz=(rest+WIND_AXIS*(pressure*min(.039,.24*flex*v.placement.w)))*smoothstep(0.,.5,height);
    o.world=v.placement.xyz+vec3f(xz.x,v.position.y*v.placement.w*height+dot(grade,xz),xz.y);
    let renderY=select(o.world.y,-o.world.y,scene.passInfo.x==1.);
    o.clip=scene.viewProjection*vec4f(o.world.x,renderY,o.world.z,1.);
    let xy=(v.packedNormal.xz*65280.+v.packedNormal.yw*255.)/65535.*2.-1.;
    var n=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
    if(n.z<0.){n=vec3f((1.-abs(n.yx))*select(vec2f(-1.),vec2f(1.),n.xy>=vec2f(0.)),n.z);}
    let nxz=rot*n.xz-n.y*grade+WIND_AXIS*(.55*v.position.y*n.y*pressure);
    o.normal=normalize(vec3f(nxz.x,n.y,nxz.y));
    let dry=.5+.5*cs;
    o.pigment=linear(v.paint.rgb*mix(vec3f(.82,.97,.82),vec3f(1.09,1.02,.91),dry));
    return o;
}
@fragment fn grassFragment(v:GrassSurface)->@location(0) vec4f {
    let range=distance(eyePosition(),v.world);let n=normalize(v.normal);
    let detailLight=1.-smoothstep(115.,180.,range);
    var light=vec3f(0.);
    if(detailLight<1.){
        let uv=.5+vec2f(.104528*v.world.x+.994522*v.world.z,-.994522*v.world.x+.104528*v.world.z)/18000.;
        let closure=select(0.,textureSampleLevel(reflection,lakeSampler,uv,0.).a,scene.surveyHeights.w>.5);
        var visibility=1.;
        if(scene.debugLight.z>.5){
            let q=valleyPosition(v.world+vec3f(0.,1.2,0.));
            let terrain=textureSampleLevel(basin,basinSampler,nativeUv(q.xy),0.).rg;
            visibility=smoothstep(q.z-.00030,q.z-.00008,terrain.x+terrain.y/255.);
        }
        let ndl=dot(n,sunlight());
        let sky=mix(vec3f(.43,.48,.39),vec3f(.64,.72,.81),.5+.5*n.y)*(1.-.58*closure);
        light=sky*scene.exterior.rgb+scene.sunRadiance.rgb*cloudLight(v.world)*visibility*(1.-.72*closure)*(.07+.72*max(0.,ndl)+.23*max(0.,-ndl));
    }
    if(detailLight>0.){light=mix(light,foliageIrradiance(v.world,n,standCover(v.world)),detailLight);}
    let color=foliageAir(v.world,v.pigment*light);
    if(scene.flue.w>.5 || scene.passInfo.x==1.){return vec4f(color,min(1.,sqrt(range/32768.)));}
    return vec4f(color,1.);
}

const SEDGE_OPAQUE:f32=.92;
const SEDGE_DISTANT:f32=.29;
fn sedgeEdgeWeight(world:vec3f)->f32 {
    return 1.-smoothstep(3.,6.,distance(world,scene.eyeTime.xyz));
}
@vertex fn sedgeVertex(v:Input)->Surface { return sedgeLight(transformSurface(v,false),v.uv.x); }
@vertex fn worldSedgeVertex(v:WorldVertex)->Surface { return sedgeLight(worldSurface(v),v.uv.x); }
fn sedgeLight(surface:Surface,u:f32)->Surface {
    var o=surface;
    // Broad fans share incoming light across each curved section. The individual
    // leaf textures and their fractional coverage are still resolved per pixel.
    if(u < -4.5){o.lodPlane=foliageIrradiance(o.world,o.normal,standCover(o.world));}
    return o;
}
fn fernPigment(leaf:vec3f)->vec3f {
    return mix(vec3f(dot(leaf,vec3f(.27,.62,.11))),leaf,.67);
}
fn sedgeColor(v:Surface,leaf:vec3f)->vec3f {
    var light=v.lodPlane;
    if(v.uvMaterial.x > -4.5){light=foliageIrradiance(v.world,normalize(v.normal),standCover(v.world));}
    var pigment=leaf;
    if(fernChart(v.uvMaterial.x)){pigment=fernPigment(leaf);}
    return foliageAir(v.world,linear(v.tint*pigment)*light);
}
@fragment fn sedgeFragment(v:Surface)->@location(0) vec4f {
    let uv=v.uvMaterial.xy;let leaf=plantTexel(uv,dpdx(uv),dpdy(uv));
    let mirror=scene.passInfo.x==1.;
    let weight=select(sedgeEdgeWeight(v.world),0.,mirror);
    if(leaf.a<mix(SEDGE_DISTANT,SEDGE_OPAQUE,weight) || (mirror && v.world.y < -.015)){discard;return vec4f(0.);}
    let color=sedgeColor(v,leaf.rgb);
    if(mirror || scene.flue.w>.5){return vec4f(color,min(1.,sqrt(distance(eyePosition(),v.world)/32768.)));}
    return vec4f(color,1.);
}
@fragment fn sedgeEdgeFragment(v:Surface)->@location(0) vec4f {
    let uv=v.uvMaterial.xy;
    let leaf=plantTexel(uv,dpdx(uv),dpdy(uv));
    let weight=sedgeEdgeWeight(v.world);
    let cutoff=mix(SEDGE_DISTANT,SEDGE_OPAQUE,weight);
    if(weight<=0. || leaf.a<=.035 || leaf.a>=cutoff || (v.uvMaterial.z==38. && v.tree.x<1.)){discard;return vec4f(0.);}
    return vec4f(sedgeColor(v,leaf.rgb),weight*(leaf.a-.035)/(cutoff-.035));
}
// Keep the transition mask attached to the object as the camera moves.
fn lodPattern(v:Surface)->f32 {
    let cell=floor(v.lodPlane.xy/max(.001,v.lodPlane.z));
    return fract(52.9829189*fract(dot(cell,vec2f(.06711056,.00583715))));
}

fn insideCabin(p:vec3f)->bool {
    if(p.y>4.5 || p.z> -3. || p.z< -12.){return false;}
    let d=p.xz+vec2f(9.,7.30);
    return abs(dot(d,vec2f(.248175,-.968715)))<2.99 && abs(dot(d,vec2f(.968715,.248175)))<3.19;
}
@fragment fn crownFragment(v:Surface)->@location(0) vec4f {
    let uv=v.uvMaterial.xy;let dx=dpdx(uv);let dy=dpdy(uv);
    if(insideCabin(v.world)){discard;return vec4f(0.);}
    let noise=lodPattern(v);
    let raw=floor(v.uvMaterial.z+.5);
    if((raw==30. && noise>=v.tree.x) || (raw==31. && noise<v.tree.x) || (scene.passInfo.x==1. && v.world.y < -.015)){discard;return vec4f(0.);}
    var world=v.world;var normal:vec3f;var pigment:vec3f;
    if(raw==30.){
        let crown=sampleCrown(v,uv,dx,dy);
        if(crown.leaf.a==0.){discard;return vec4f(0.);}
        world=crown.world;
        normal=crown.normal;pigment=crown.leaf.rgb*v.tint;
    }else{
        let leaf=plantTexel(uv,dx,dy);
        if(leaf.a<needleCutoff(v.world)){discard;return vec4f(0.);}
        normal=normalize(v.normal);pigment=v.tint*leaf.rgb*vec3f(.90,.96,.90);
    }
    // Share one lighting and mist evaluation across the mesh and the directional card.
    let color=foliageLight(world,normal,linear(pigment),0.);
    if(scene.flue.w>.5 || scene.passInfo.x==1.) {return vec4f(color.rgb,min(1.,sqrt(distance(eyePosition(),world)/32768.)));}
    return color;
}

fn wildlifeCoverage(v:Surface,mat:f32){
    if(mat>=40. && mat<=43. && v.tree.x<1.){
        let cell=floor(v.uvMaterial.xy*select(210.,1500.,mat>=42.));
        let coverage=fract(52.9829189*fract(dot(cell,vec2f(.06711056,.00583715))));
        if(coverage>=v.tree.x){discard;}
    }
}
fn propLodVisible(v:Surface,raw:f32)->bool {
    if(v.tree.w>0.){
        let grain=floor(v.uvMaterial.xy*256.);
        let coverage=fract(52.9829189*fract(dot(grain,vec2f(.06711056,.00583715))));
        if(coverage<v.tree.w){return false;}
    }
    let detailed=raw==35. || raw==38. || raw==39.;
    let pattern=lodPattern(v);
    return (detailed && pattern<v.tree.x)||(!detailed && pattern>=v.tree.x);
}
fn sceneryMaterial(raw:f32)->f32 {
    if(raw==31.){return 4.;}
    if(raw==32. || raw==39.){return 13.;}
    if(raw==35. || raw==36.){return 16.;}
    if(raw==37. || raw==38.){return 9.;}
    return raw;
}

fn sceneryNormal(v:Surface,mat:f32)->vec3f {
    let n=normalize(v.normal);
    return select(n,-n,(mat==1. || mat==18.) && n.y<0.);
}

// The same two projected ray fields that light the refracted bed from above.
// Warp the projection before sampling so the caustics evolve as the waves move.
fn caustics(p:vec3f,footprint:f32)->f32 {
    let t=scene.eyeTime.w;
    let column=sunColumn(p);
    let drift=.092*sin(column.yx*1.66+vec2f(.92,-.73)*t)+.045*cos(column*3.44+.78*t);
    let lod=clamp(log2(max(1.,footprint*79.)),0.,6.);
    let turn=mat2x2f(vec2f(.80,-.60),vec2f(.60,.80));
    let a=textureSampleLevel(needles,leafSampler,(column+drift)*.087+vec2f(.028,.014)*t,lod).a;
    let b=textureSampleLevel(needles,leafSampler,turn*(column-drift)*.14-vec2f(.012,.031)*t,lod+.5).a;
    return (max(a,b)-.49)*2.28;
}
fn diveFloor(v:Surface,px:vec3f,py:vec3f,mat:f32)->vec3f {
    let p=v.world;
    let n=normalize(v.normal);
    let depth=max(0.,-p.y);
    let footprint=max(length(px),length(py));
    let reach=distance(p,scene.eyeTime.xyz);
    if(reach>55.){return underwaterLight((p-scene.eyeTime.xyz)/reach,reach);}
    let scan=groundScan(p,n,px,py,vec2f(1.),2.56);
    let silt=valueNoise(p.xz*.48)*.66+.34*valueNoise(p.xz*1.37);
    let sand=select(0.,v.tint.r,mat==17.)*(1.-smoothstep(1.,6.,depth));
    let base=mix(scan.base,sedimentTint(p),sand*.74);
    let albedo=linear(base)*mix(vec3f(.69,.75,.65),vec3f(1.27,1.12,.91),silt);
    let light=waterSun();
    let direct=scene.sunRadiance.rgb*max(dot(scan.normal,light),0.)*shadowAt(p,n)/PI;
    let sky=vec3f(.28,.43,.51)*scene.exterior.rgb*(.62+.38*scan.normal.y);
    let focus=caustics(p,footprint)*(1.-smoothstep(5.,15.,depth));
    let down=exp(-depth*vec3f(.205,.072,.053)/light.y);
    return throughWater(albedo*scan.ao*(sky+direct*(1.+focus))*down,p);
}
fn shoreMaterial(v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f,mat:f32)->GroundSample {
    let n=sceneryNormal(v,mat);
    let cover=standCover(v.world);
    let materialPoint=v.world+shift.world;
    var material:GroundSample;
    let rockWeight=select(select(0.,1.-smoothstep(.46,.87,n.y),mat==2.),1.,mat==3.);
    if(rockWeight<1.){
        var drift:Deposit;
        if(mat==17.){drift=pointMaterial(materialPoint,n,px,py,cover,v.tint);}
        // One call site keeps drivers from expanding the entire pebble and meadow
        // filter in each branch, even where sand or snow covers only part of a texel.
        if(drift.coverage>=1.){material=drift.surface;}
        else{
            material=groundMaterial(materialPoint,n,px,py,cover);
            if(drift.coverage>0.){material=blendGround(material,drift.surface,drift.coverage);}
        }
    }
    if(rockWeight>0.){
        let cliff=cliffMaterial(materialPoint,n,px,py);
        if(rockWeight>=1.){material=cliff;}else{material=blendGround(material,cliff,rockWeight);}
    }
    if(dot(shift.ridgeFace,shift.ridgeFace)>1e-6){
        let weight=length(shift.ridgeFace);
        let face=shift.ridgeFace/weight;
        material.normal=normalize(mix(material.normal,face,.73*weight));
        let side=(1.-smoothstep(.42,.86,dot(n,face)))*weight;
        if(side>.005){
            // A top scan stretches down a steep cobble wall. Give the exposed
            // sides mineral detail in their own plane at the hit's real height.
            let axes=face.xz*face.xz;
            let order=axes.x/max(.001,axes.x+axes.y);
            let grainScale=2.4;
            let sideX=geoUv(v.world.zy*grainScale,vec2f(0.));
            let sideZ=geoUv(v.world.xy*grainScale,vec2f(0.));
            let lod=clamp(log2(max(1.,max(length(px),length(py))*1016.*grainScale)),0.,5.);
            let sx=textureSampleLevel(geology,stoneSampler,sideX,lod).rgb;
            let sz=textureSampleLevel(geology,stoneSampler,sideZ,lod).rgb;
            let stone=mix(sz,sx,order);
            let mean=mix(textureSampleLevel(geology,stoneSampler,sideZ,6.).rgb,
                         textureSampleLevel(geology,stoneSampler,sideX,6.).rgb,order);
            let luma=vec3f(.25,.55,.20);
            let grain=clamp((.04+dot(stone,luma))/(.04+dot(mean,luma)),.60,1.45);
            material.base*=mix(1.,grain,.82*side);
        }
    }
    if(mat==2 && v.tint.r>.001) {
        let trailUv=materialPoint.xz/1.40;
        let tx=px.xz/1.40;let ty=py.xz/1.40;
        let gravel=floorPanel(trailUv,tx,ty,1.,false).rgb;
        let m=floorPanel(trailUv,tx,ty,1.,true);
        let path=GroundSample(gravel,bump(n,px,py,tx,ty,(m.rg*2.-1.)*vec2f(-1.,1.)),m.b,mix(.3,1.,m.a),1.);
        material=blendGround(material,path,v.tint.r*smoothstep(.64,.92,n.y));
    }
    return material;
}

// Keep wetting, frost, probes and the lighting model shared across solid surfaces.
fn lightSurface(v:Surface,mat:f32,sample:GroundSample,metal:f32,unfinishedWood:bool,floorLight:vec3f)->vec4f {
    var base=sample.base;var n=sample.normal;var rough=sample.rough;
    let occlusion=sample.ao;let forestSun=sample.sun;
    let bottom=mat==2. || mat==12. || mat==17.;
    var frost=0.;
    if(mat==12.){frost=snowLine(v.world,n,.5);}
    if(mat==17.){frost=scene.vegetation.x*smoothstep(.41,.73,n.y)*smoothstep(.04,.36,v.world.y);}
    if(mat==16. || mat==13. || mat==2. || mat==3.){
        let winter=scene.vegetation.x;
        if(winter>.01){
            let cap=(valueNoise(v.world.xz*1.4+v.world.y)-.5)*.281;
            frost=winter*smoothstep(.23,.67,normalize(v.normal).y+cap)*smoothstep(.03,.24,v.world.y+cap);
            base=mix(base,vec3f(.88,.93,.98)+.26*cap,frost);
            n=normalize(mix(n,normalize(v.normal),.74*frost));
            rough=mix(rough,.86,frost);
        }
    }
    let light=sunlight();
    let view=normalize(eyePosition()-v.world);
    if((mat==26 || mat>=40) && dot(n,view)<0.) {n=-n;}
    let hemi=clamp(n.y*.5+.5,0.,1.);
    // Damp gravel and rock retain the scanned surface normal and roughness.
    // Darken the diffuse response and narrow its existing specular lobe at the waterline.
    let shore=mat==2 || mat==3 || mat==12 || mat==16 || mat==17;
    // Porous dock piles wick moisture above the wave crests.
    // A little permanent discoloration remains on tidal rock. The wet
    // film and the slower capillary stain follow actual wave and wake hits.
    let stain=select(0.,.20+.08*n.y,mat==2 || mat==16);
    var wet=select(select(0.,1.-smoothstep(.02,.32+.12*rough,v.world.y),mat==15),
            1.-smoothstep(-.08+.61*stain,.17+.20*rough+stain,v.world.y),shore);
    let sand=select(0.,v.tint.r*(1.-scene.vegetation.x),mat==17.);
    wet*=1.-sand;
    var sheen=0.;
    var saturation=0.;
    if(shore && scene.swash.z>0. && v.world.y>-.65 && v.world.y<1.5){
        let uv=(v.world.xz-scene.swash.xy)/scene.swash.z;
        let extent=max(abs(uv.x),abs(uv.y));
        if(extent<.5){
            let edge=(1.-smoothstep(.34,.5,extent))*smoothstep(-.65,-.32,v.world.y);
            let levels=v.tree.yz-1.-scene.swash.w*DRAINAGE;
            let grain=.061*(rough-.6)+.031*(n.y-.63)+.022*(occlusion-.75);
            let y=v.world.y+grain;
            let soaked=smoothstep(-.065,.045,levels.y-y);
            saturation=edge*soaked;
            sheen=edge*smoothstep(-.054,.016,levels.x-y);
            wet=mix(wet,max(.14*wet,soaked),edge);
            if(sand>.001){
                let history=washLevels(textureSampleLevel(stoneColor,rockSampler,uv+.5,0.));
                let remaining=clamp(1.+history.x-scene.swash.w/SAND_DRY_SECONDS,0.,1.);
                // The reflective film drains first, then the grains lighten.
                let damp=edge*remaining*mix(.59,1.,remaining);
                wet=mix(wet,damp,sand);
                saturation=mix(saturation,damp,sand);
                sheen=mix(sheen,edge*smoothstep(.76,.99,remaining-grain),sand);
            }
            n=normalize(mix(n,normalize(v.normal),.38*sheen));
        }
    }
    let coat=select(0.,.85,mat==7 || mat==23 || mat==11);
    let top=normalize(v.normal);
    var visibility=0.;
    if(dot(n,light)>0. || (coat>.001 && dot(top,light)>0.)){
        visibility=shadowAt(v.world,n);
    }
    let dampRough=min(rough,max(.34,.80*rough));
    // Raised fibres on dry, unsealed wood scatter both sunlight and skylight.
    // Saturated piles expose the smoother wet surface at the waterline.
    let fibres=select(0.,.68*(1.-wet),unfinishedWood);
    if(unfinishedWood){rough=clamp(rough+.32,.70,.97);}
    rough=mix(mix(rough,dampRough,wet),.23+.09*rough,sheen);
    let albedo=linear(base)*(1.-.36*wet-.26*saturation-.10*sheen);
    let surfaceSun=pbrLightContribution(n,view,light,albedo,metal,rough,scene.sunRadiance.rgb);
    let diffuseSun=albedo*(max(dot(n,light),0.)/PI)*scene.sunRadiance.rgb;
    let direct=mix(surfaceSun,diffuseSun,fibres);
    let irradiance=localIrradiance(v.world,n,standCover(v.world));
    let skyLight=irradiance.a;
    let bounce=albedo*(1.-metal)*irradiance.rgb*scene.sunRadiance.rgb*cloudLight(v.world);
    let ambient=(indirect(n,view,albedo,metal,rough,fibres)*skyLight+bounce)*occlusion;
    let lamp=scene.illumination.xyz-v.world;
    let lampDist=max(.03,dot(lamp,lamp));
    let lamplight=vec3f(1.25,.52,.14)*max(0.,dot(n,normalize(lamp)))/(1.+lampDist*2.)
            *(1.-smoothstep(4.,9.,lampDist));
    let flash=scene.illumination.w*vec3f(.46,.62,.87)*(.3+.7*hemi);
    // A separate varnish layer covers the painted hull, woodwork and paddle.
    let coatRough=select(.105,.17,mat==11 || mat==23);
    var coating=vec3f(0.);
    if(coat>.001){
        coating=indirect(top,view,vec3f(0.),0.,coatRough,0.)*skyLight
           +pbrLightContribution(top,view,light,vec3f(0.),0.,coatRough,scene.sunRadiance.rgb)*visibility;
    }
    // A sun below the local horizon cannot block illumination from the rest of the sky.
    // Average Schlick reflectance over a cosine-weighted hemisphere is F0 + (1-F0)/21.
    let fresnelView=.04+.96*pow(1.-clamp(abs(dot(top,view)),0.,1.),5.);
    let fresnelSun=.04+.96*pow(1.-clamp(dot(top,light),0.,1.),5.);
    let skylit=ambient*(1.-coat*(.04+.96/21.))*mix(vec3f(1.),vec3f(.368,.633,1.091),frost);
    let sunlit=direct*visibility*forestSun*(1.-coat*fresnelSun);
    let color=(skylit+sunlit+albedo*(lamplight+flash))*(1.-coat*fresnelView)+coat*coating
        +flashlight(v.world,n,view,albedo,metal,rough);
    let haze=1.-exp(-length(eyePosition()-v.world)*.000125);
    let contact=scene.weather.w>.5 && (mat==17. || mat==16. || mat==13.);
    let alpha=select(1.,-distance(eyePosition(),v.world),contact);
    var result=floorLight;
    if(immersion()>0. && !bottom){result=throughWater(color,v.world);}
    if(immersion()<1.){
        let clear=aerial(mix(color,vec3f(.24,.30,.34)*scene.exterior.rgb,haze*.42),v.world);
        result=mix(clear,result,waterline(-view));
    }
    return vec4f(result,alpha);
}

// Terrain has no alpha-tested leaves, hulls or hardware. Keep these paths
// outside its fragment stage, including on drivers that inline every branch.
fn terrainColor(v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f,mat:f32,dx:vec2f,dy:vec2f)->vec4f {
    if(scene.passInfo.x>.5 && v.world.y<-.015){discard;return vec4f(0.);}
    // Ground needs one continuous sediment material across all three survey regions.
    let bottom=mat==2. || mat==12. || mat==17.;
    var floorLight=vec3f(0.);
    if(immersion()>0. && bottom){
        floorLight=diveFloor(v,px,py,mat);
        if(immersion()==1.){return vec4f(floorLight,1.);}
    }
    var n=sceneryNormal(v,mat);
    let materialPoint=v.world+shift.world;
    let uv=v.uvMaterial.xy+shift.uv;
    var base=v.tint;var rough=.79;var occlusion=1.;var forestSun=1.;
    if(mat==12){
        let relief=textureSampleGrad(reflection,lakeSampler,uv,dx,dy);
        let slopeXZ=relief.rg*2.-1.;
        let surveyed=normalize(vec3f(slopeXZ.x,sqrt(max(.002,1.-dot(slopeXZ,slopeXZ))),slopeXZ.y));
        let broad=textureSampleLevel(reflection,lakeSampler,uv,3.).rg*2.-1.;
        let folds=clamp(slopeXZ-broad,vec2f(-.25),vec2f(.25));
        let measured=normalize(surveyed+vec3f(folds.x,0.,folds.y)*.57);
        let surveyNormal=normalize(mix(n,measured,smoothstep(540.,1000.,length(v.world.xz))));
        // RG carries the change in world-space grade of the sculpted ridge. The survey
        // still supplies its smaller folds. The blue channel is the soil used by grass planting.
        let change=(v.tint.rg*255.-128.)/32.;
        let landscapeNormal=normalize(surveyNormal-vec3f(change.x,0.,change.y)*surveyNormal.y);
        // The overhead survey locates habitats and snow. Its aerial shadows and canopy
        // colours do not belong on the rock when the camera flies into the mountains.
        let habitat=textureSampleLevel(cedar,woodSampler,uv,2.).rgb;
        let regional=textureSampleLevel(cedar,woodSampler,uv,4.).rgb;
        let weights=vec3f(.23,.62,.15);
        let mean=dot(regional,weights);
        let chlorophyll=smoothstep(.005,.12,min(regional.g-regional.r,regional.g-regional.b)/(regional.g+.047));
        let slope=1.-smoothstep(.55,.94,landscapeNormal.y);
        let exposed=basinExposure(v.world,landscapeNormal,v.tint.b,chlorophyll);
        let neutral=1.-smoothstep(.065,.16,max(habitat.r,max(habitat.g,habitat.b))-min(habitat.r,min(habitat.g,habitat.b)));
        let ice=neutral*smoothstep(.62,.86,min(habitat.r,min(habitat.g,habitat.b)))*smoothstep(320.,690.,v.world.y);
        let snow=max(ice,snowLine(v.world,landscapeNormal,relief.b));
        let meadow=v.tint.b*(1.-slope);
        let swath=.5+.27*sin(dot(v.world.xz,vec2f(.079,.043))+1.7*sin(.021*v.world.z))+.20*cos(dot(v.world.xz,vec2f(-.036,.042)));
        let soil=mix(vec3f(.41,.35,.265),vec3f(.35,.34,.212),meadow*(.55+.45*swath));
        let undergrowth=mix(vec3f(.135,.219,.151),vec3f(.278,.333,.167),swath);
        let floorColor=mix(soil,undergrowth,clamp(.83*chlorophyll+.53*relief.a,0.,1.));
        var ground=GroundSample(floorColor*mix(.85,1.12,smoothstep(.08,.57,mean)),landscapeNormal,.92,1.,1.);
        if(exposed<.999){
            ground.base*=basinLitter(materialPoint,px,py);
        }
        if(exposed>.001){
            var face=headwallMaterial(materialPoint,landscapeNormal,px,py);
            let cleft=smoothstep(.27,.65,relief.b+.48*(mean-.46));
            let strata=.5+.5*sin(.188*v.world.y+.023*v.world.z+4.*folds.x+1.1*sin(.032*v.world.x));
            face.base*=mix(vec3f(.41,.47,.52),vec3f(.936,.919,.847),cleft)*(.862+.195*strata);
            face.ao*=.69+.31*cleft;
            ground=blendGround(ground,face,exposed);
        }
        ground=mineralGrain(ground,materialPoint,landscapeNormal,px,py,exposed);
        base=mix(ground.base,vec3f(.80,.84,.86),snow);
        n=normalize(mix(ground.normal,landscapeNormal,.70*snow));
        rough=mix(ground.rough,.88,snow);
        occlusion=mix(ground.ao*mix(.77,1.,smoothstep(.15,.64,relief.b)),1.,snow)*(1.-.68*v.inclination);
        let canopyRange=smoothstep(32.,145.,distance(v.world,eyePosition()));
        if(scene.surveyHeights.w>.5 && canopyRange>0.){
            // The alpha channel follows actual tree roots on this survey grid. Oblique sun
            // crosses an adjacent crown while overhead sky is blocked directly above the soil.
            let sun=sunlight();
            let clearance=max(.22,dot(sun,landscapeNormal)/max(.30,landscapeNormal.y));
            let toSun=vec2f(.104528*sun.x+.994522*sun.z,-.994522*sun.x+.104528*sun.z);
            let shaded=textureSampleGrad(reflection,lakeSampler,uv+toSun*(8./18000.)/clearance,dx,dy).a;
            let local=(1.-.47*snow)*canopyRange*(.39+.61*chlorophyll)*smoothstep(.30,.71,landscapeNormal.y);
            occlusion*=1.-local*.48*relief.a;
            forestSun=1.-local*.55*max(shaded,.39*relief.a);
            base*=mix(vec3f(1.),vec3f(.79,.83,.78),local*relief.a);
        }
    }else{
        let material=shoreMaterial(v,shift,px,py,mat);
        base=material.base;n=material.normal;rough=material.rough;occlusion=material.ao;forestSun=material.sun;
        if(mat==2 && v.tint.g<.998){
            // Fallen and flattened leaves meet the gravel on the ground's own surface.
            let tile=vec2f(.5,512./2304.);
            let matUV=fract(v.world.xz*vec2f(1.,.84))*tile+vec2f(.5,1536./2304.);
            let grad=vec2f(1.,.84)*tile;
            let litter=textureSampleGrad(needles,leafSampler,matUV,px.xz*grad,py.xz*grad);
            let weight=min(1.,1.6*(1.-v.tint.g))*litter.a;
            base=mix(base,litter.rgb*vec3f(.66,.64,.59),weight);
            occlusion*=v.tint.g;
        }
        if(mat==3){base*=v.tint;}
    }
    return lightSurface(v,mat,GroundSample(base,n,rough,occlusion,forestSun),0.,false,floorLight);
}

fn shade(raw:f32,v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f,gx:vec4f,gy:vec4f)->vec4f {
    wildlifeCoverage(v,raw);
    let mat=sceneryMaterial(raw);
    var uv=v.uvMaterial.xy;
    let dx=gx.xy;let dy=gy.xy;
    let plankDx=gx.zw;let plankDy=gy.zw;
    if(raw>=35. && raw<=39. && !propLodVisible(v,raw)){discard;return vec4f(0.);}
    let du=vec2f(max(.002,min(.016,abs(dx.x)+abs(dy.x))),0.);
    let dv=vec2f(0.,max(.002,min(.016,abs(dx.y)+abs(dy.y))));
    let luminance=vec3f(.30,.49,.21);
    var leaf=vec4f(0.);var crownNormal=vec3f(0.,1.,0.);var canopyWorld=v.world;
    if(raw>=30 && raw<=32){
        let noise=lodPattern(v);
        if((raw==30 && noise>=v.tree.x) || (raw!=30 && noise<v.tree.x)){discard;return vec4f(0.);}
        if(raw==30){
            let crown=sampleCrown(v,uv,dx,dy);
            if(crown.leaf.a==0.){discard;return vec4f(0.);}
            leaf=crown.leaf;crownNormal=crown.normal;canopyWorld=crown.world;
        }
    }
    let photographedFloor=mat==9. && uv.x<-.5;
    if(mat==4 || photographedFloor) {
        if(insideCabin(v.world)){discard;return vec4f(0.);}
        leaf=plantTexel(uv,dx,dy);
        var cutoff=select(.16,SEDGE_DISTANT,uv.x < -2.5 || fernChart(uv.x));
        if(mat==4.){cutoff=needleCutoff(v.world);}
        if(raw==38. && (uv.x < -4.5 || fernChart(uv.x)) && v.tree.x>=1. && scene.passInfo.x==0.){
            cutoff=mix(SEDGE_DISTANT,SEDGE_OPAQUE,sedgeEdgeWeight(v.world));
        }
        if(leaf.a<cutoff){discard;return vec4f(0.);}
    }
    if(mat==26 && textureSampleGrad(detail,detailSampler,uv,dx,dy).a<.5) {discard;return vec4f(0.);}
    if(scene.passInfo.x>.5 && v.world.y < select(-.015,-.30,mat==7 || mat==11 || mat==23) && mat!=5) { discard;return vec4f(0.); }
    if(mat==21) { return vec4f(vec3f(8.,10.,14.)*scene.illumination.w,1.); }
    if(raw==30. || mat==9. || mat==4.){
        let blade=mat==9.;let normal=select(normalize(v.normal),crownNormal,raw==30.);
        var pigment=leaf.rgb;
        if(photographedFloor && fernChart(uv.x)){pigment=fernPigment(pigment);}
        let tint=v.tint*pigment*select(vec3f(1.),vec3f(.90,.96,.90),mat==4.);
        var albedo=linear(select(tint,v.tint,blade && !photographedFloor));
        if(raw==30. || raw==31.){
            // Fine shaded needles and sunlit shoots average together within a distant crown.
            let value=dot(albedo,vec3f(.22,.66,.12));
            albedo=mix(albedo,vec3f(value),.32)*vec3f(.91,.95,1.12);
        }
        var cover=0.;
        if(blade){cover=standCover(v.world);}
        return foliageLight(canopyWorld,normal,albedo,cover);
    }
    if(mat==14) { return vec4f(aerial(linear(v.tint)*4.8,v.world),1.); }

    var n=sceneryNormal(v,mat);

    var base=v.tint;
    uv+=shift.uv;
    var occlusion=1.;
    var forestSun=1.;
    var rough=.79;
    var metal=0.;
    var unfinishedWood=false;
    if(mat==41.){
        let part=v.tree.y;
        if(part<2.5 || part>5.5){
            let vane=part>.5 && part<6.5;
            // Contour feathers cover the body and wing roots. Each long vane has its own shaft.
            let contourRepeat=select(vec2f(5.,4.),vec2f(3.2,1.1),part>6.5);
            let repeat=select(contourRepeat,vec2f(1.),vane);
            let local=select(1.-abs(fract(uv*repeat*.5)*2.-1.),uv,vane);
            let chart=vec2f(select(0.,.5,vane)+.004+.492*local.x,.006+.988*local.y);
            let direction=select(sign(1.-2.*fract(uv*repeat*.5)),vec2f(1.),vane);
            let uvScale=repeat*direction*vec2f(.492,.988);
            let gx=dx*uvScale;let gy=dy*uvScale;
            let grain=textureSampleGrad(cedar,woodSampler,chart,gx,gy).r;
            base*=.46+1.21*grain;
            if(max(length(gx),length(gy))<.036){
                let sx=textureSampleGrad(cedar,woodSampler,chart+vec2f(.002,0.),gx,gy).r-grain;
                let sy=textureSampleGrad(cedar,woodSampler,chart+vec2f(0.,.002),gx,gy).r-grain;
                n=bump(n,px,py,gx,gy,vec2f(sx,sy)*.70);
            }
            rough=select(.86,.69,vane);
        }else if(part<3.5){
            let glint=uv-vec2f(.40,.66);
            base+=vec3f(.63,.66,.66)*exp(-115.*dot(glint,glint));rough=.17;
        }else if(part<4.5){rough=.52;}
    }
    if(mat==44 || mat==45){
        let coatUv=vec2f((uv.x+mat-44.)*.5,uv.y);
        base=textureSampleGrad(cedar,woodSampler,coatUv,dx*vec2f(.5,1.),dy*vec2f(.5,1.)).rgb;rough=.91;
    }
    if(mat==22) { metal=.93; rough=.32; }
    if(raw==30){base=leaf.rgb;n=crownNormal;}
    if(mat==40){
        let flank=v.uvMaterial.xy;
        let scale=vec2f(92.,61.);
        let marks=flank*scale;let cell=floor(marks);
        let center=.25+.50*vec2f(valueHash(cell),valueHash(cell+17.));
        let footprint=max(length(dx*scale),length(dy*scale));
        let blur=clamp(.5*footprint,.035,.22);
        let spot=1.-smoothstep(.21-blur,.21+blur,length(fract(marks)-center));
        let stripe=(1.-smoothstep(.12,.58,abs(n.y)))*smoothstep(.03,.052,abs(flank.x));
        base=mix(base,vec3f(.72,.49,.45),stripe*.46);
        let spots=mix(spot,.139,smoothstep(.36,1.,footprint));
        base*=1.-.40*spots*smoothstep(-.1,.6,n.y);
        rough=.44;metal=.05;
    }
    if(mat==42 && abs(uv.x)>.006){
        let h=abs(uv.x);let border=smoothstep(.022,.033,h);
        let vein=smoothstep(.82,1.,cos(atan2(uv.y+.006,h)*26.+h*75.));
        base=mix(base,vec3f(.11,.12,.10),max(border*.94,vein*.8));
        let spots=smoothstep(.80,.99,sin(uv.y*1330.+h*147.))*smoothstep(.026,.029,h);
        base=mix(base,vec3f(.96,.87,.58),spots*.76);
    }
    if(mat>=24 && mat<=26) {
        base=textureSampleGrad(cedar,woodSampler,uv,dx,dy).rgb;
        let skin=textureSampleGrad(detail,detailSampler,uv,dx,dy);
        n=bump(n,px,py,dx,dy,(skin.rg*2.-1.)*vec2f(-1.,1.));
        rough=clamp(skin.b,.20,.94);
    } else if(scene.surfaceRelief.z>0. && isCutTimber(v,mat)){
        let face=n;let phase=cutPhase(v,face);let st=cutMapUv(uv,phase);
        let pixel=max(length(dx),length(dy));
        let lod=clamp(log2(max(1.,252.*pixel)),0.,5.);
        base=cutColor(st,lod,mat,v.tint);rough=.80;unfinishedWood=true;
        let depth=surfaceDepth(v,mat);
        let strength=smoothstep(.6,2.1,projectedRelief(depth,distance(eyePosition(),v.world)));
        if(strength>0.){
            let frame=timberFrame(face,px,py,dx,dy);
            let e=clamp(pixel,.004,.025);let h=cutHeight(st,lod);
            let du=cutHeight(cutMapUv(uv+vec2f(e,0.),phase),lod)-h;
            let dv=cutHeight(cutMapUv(uv+vec2f(0.,e),phase),lod)-h;
            n=normalize(face-(frame.u*du+frame.v*dv)*depth*strength/e);
        }
    } else if(mat==0 || mat==1 || mat==7 || mat==10 || mat==11 || mat==15 || mat==18 || mat==23) {
        let chart=timberChart(uv,mat,v.tint);
        let gx=dx*TIMBER_UV_SCALE;let gy=dy*TIMBER_UV_SCALE;
        let tex=cedarGrain(chart,gx,gy);
        let grain=textureSampleGrad(reflection,lakeSampler,chart,gx,gy);
        let l=dot(tex,luminance);
        base=timberColor(tex,mat,v.tint);
        if(mat==11 || mat==23){base=mix(tex,vec3f(l),.32)*(.54+.38*v.tint);}
        if(mat==7){base=v.tint*(.77+.21*l);}
        if(mat==10){base*=(.87+.11*cos(length(fract(uv)-.5)*89.));}
        let face=n;
        n=bump(face,px,py,dx,dy,(grain.rg*2.-1.)*vec2f(-1.,1.)*select(.73,.19,mat==7));
        rough=clamp(grain.b,.22,.97);
        if(mat==7){rough=.17+.14*rough;}
        else if(mat==11 || mat==23){rough=.26+.28*rough;}
        else{
            unfinishedWood=true;
            let depth=reliefDepth(mat,v.world);
            let strength=scene.surfaceRelief.z*smoothstep(.6,2.1,projectedRelief(depth,distance(eyePosition(),v.world)));
            if(strength>0.){
                let frame=timberFrame(face,px,py,dx,dy);
                let foot=max(abs(dx),abs(dy));
                let lod=clamp(log2(max(1.,timberFootprint(foot*TIMBER_UV_SCALE))),0.,5.);
                let light=timberLight(chart,frame,face,grain.rg*2.-1.,depth,lod);
                n=normalize(mix(n,light.normal,strength));
                forestSun=mix(1.,light.sun,strength);
                occlusion=mix(1.,light.sky,strength);
                // Sun and traffic bleach exposed fibres. Sheltered checks retain the darker wood.
                let fibre=smoothstep(.43,.77,light.height);
                let gray=dot(base,vec3f(.30,.49,.21));
                base=mix(base,mix(base,vec3f(gray*1.045,gray*1.025,gray*.99),.22*fibre)
                        *(.84+.20*fibre),strength);
                if(v.lodPlane.z<-.5){
                    let axes=timberFrame(face,px,py,plankDx,plankDy);
                    let top=plankFinish(v.lodPlane.xy,axes,v.uvMaterial.xy,max(length(px),length(py)),mat==15.);
                    n=normalize(n+top.bevel*strength);
                    base*=1.+strength*(.10*top.lip-.26*top.seat);
                    base=mix(base,vec3f(.245,.219,.181),strength*top.head*.92);
                    occlusion*=1.-.18*strength*top.seat;
                }
            }
        }
    } else if(mat==13) {
        let tex=textureSampleGrad(bark,barkSampler,uv,dx,dy).rgb;
        base*=tex*1.12;
    } else if(mat==16) {
        let stone=stoneColorGrain(uv,dx,dy);
        let value=dot(stone,vec3f(.23,.56,.21));
        base=mix(vec3f(value),stone,.60)*vec3f(.92,.94,.97);
        if(v.inclination<0.){
            let dry=vec3f(1.01,1.015,1.02)*(.067+.95*value);
            base=mix(base,dry,.69+.22*smoothstep(145.,610.,v.world.y));
        }
    }
    if(mat==16 || mat==13) {
        var offset=vec2f(0.);
        if(mat==16){offset.y=.5;}
        if(mat==13){offset=vec2f(.5); }
        let chart=offset+clamp(fract(uv),vec2f(.001),vec2f(.999))*.5;
        let tex=textureSampleGrad(detail,detailSampler,chart*vec2f(.5,1.),dx*vec2f(.25,.5),dy*vec2f(.25,.5));
        let xy=(tex.rg*2.-vec2f(1.))*vec2f(-1.,1.);
        n=bump(n,px,py,dx,dy,xy*.80);
        if(mat==16){
            // Mineral grain uses a metre-based chart even when one scanned boulder spans several metres.
            let axis=abs(v.normal);var plane=v.world.xz;var gx=px.xz;var gy=py.xz;
            if(axis.x>axis.y && axis.x>axis.z){plane=v.world.zy;gx=px.zy;gy=py.zy;}
            else if(axis.z>axis.y){plane=v.world.xy;gx=px.xy;gy=py.xy;}
            let fine=geoColor(plane*2.8,vec2f(0.),gx*2.8,gy*2.8);
            base*=clamp((fine+.12)/vec3f(.56,.55,.53),vec3f(.64),vec3f(1.35));
            let grain=textureSampleGrad(detail,detailSampler,vec2f(.5,0.)+geoUv(plane*2.8,vec2f(0.))*vec2f(.5,1.),gx*vec2f(.7,1.4),gy*vec2f(.7,1.4)).rg*2.-1.;
            n=bump(n,px,py,gx,gy,grain*.34);
        }
        rough=clamp(tex.b,.13,.97);
        occlusion=mix(.35,1.,tex.a);


    }
    return lightSurface(v,mat,GroundSample(base,n,rough,occlusion,forestSun),metal,unfinishedWood,vec3f(0.));
}

@fragment fn surveyFragment(v:Surface)->@location(0) vec4f {
    let raw=round(v.uvMaterial.z);let mat=select(raw,16.,raw==35. || raw==36.);
    wildlifeCoverage(v,raw);
    let uv=v.uvMaterial.xy;let dx=dpdx(uv);let dy=dpdy(uv);
    let px=dpdx(v.world);let py=dpdy(v.world);
    if(raw>=30. && raw<=39.){
        let noise=fract(52.9829189*fract(dot(floor(v.clip.xy),vec2f(.06711056,.00583715))));
        let first=raw==30. || raw==35. || raw==38. || raw==39.;
        if((first && noise>=v.tree.x)||(!first && noise<v.tree.x)){discard;return vec4f(0.);}
    }
    var crownColor=vec3f(0.);
    var caster=v.world;
    if(raw==30.){
        let crown=sampleCrown(v,uv,dx,dy);
        if(crown.leaf.a==0.){discard;return vec4f(0.);}
        crownColor=crown.leaf.rgb;caster=crown.world;
    }
    let maskedPlant=raw==4. || raw==31. || ((raw==9. || raw==37. || raw==38.) && uv.x<-.5);
    var plantColor=vec4f(1.);
    if(maskedPlant){plantColor=plantTexel(uv,dx,dy);if(insideCabin(v.world) || plantColor.a<select(.16,.36,uv.x < -2.5)){discard;return vec4f(0.);}}
    if(mat==26. && textureSampleGrad(detail,detailSampler,uv,dx,dy).a<.5){discard;return vec4f(0.);}
    if(scene.passInfo.x==4. || scene.passInfo.x==6.) {
        if(mat!=2 && mat!=3 && mat!=16 && mat!=17 && mat!=12) {discard;return vec4f(0.);}
        var bedColor=geoColor(v.world.xz*.39,vec2f(1.,1.),px.xz*.39,py.xz*.39);
        if(mat==16) {bedColor=textureSampleGrad(stoneColor,rockSampler,uv,dx,dy).rgb;}
        if(mat==17.){bedColor=mix(bedColor,sedimentTint(v.world),v.tint.r);}

        return vec4f(bedColor,clamp((1.-v.world.y)/17.,0.,1.));
    }
    if(scene.passInfo.x==11.){
        let depth=clamp(beamSpace(caster).z/25.,0.,.9999);
        return vec4f(floor(depth*255.)/255.,fract(depth*255.),0.,0.);
    }
    let projected=depthPosition(caster);var z=clamp(projected.z,0.,.9999);
    if(scene.passInfo.x==2.){
        let at=nativeUv(projected.xy)*vec2f(.5,1.)+vec2f(.5,0.);
        let fixed=textureSampleLevel(distantDepth,distantSampler,at,0.).rg;
        z=min(z,fixed.r+fixed.g/255.);
    }
    var flux=vec2f(0.);
    if(scene.passInfo.x==3. && scene.atmosphere.y>.5){
        var albedo=linear(clamp(v.tint,vec3f(0.),vec3f(1.)));
        if(maskedPlant){albedo=linear(plantColor.rgb*v.tint);}
        if(raw==30.){albedo=linear(crownColor);}
        if(mat==2. || mat==3. || mat==17.){albedo=linear(geoColor(v.world.xz*.39,vec2f(1.),px.xz*.39,py.xz*.39));}
        if(mat==12.){
            let exposed=max(1.-smoothstep(.55,.94,normalize(v.normal).y),smoothstep(115.,450.,v.world.y)*(1.-.87*v.tint.b));
            albedo=linear(mix(vec3f(.33,.32,.21),vec3f(.407,.398,.388),exposed));
        }
        if(scene.surfaceRelief.z>0. && isCutTimber(v,mat)){
            let cut=cutMapUv(uv,cutPhase(v,normalize(v.normal)));
            let lod=clamp(log2(max(1.,252.*max(length(dx),length(dy)))),0.,5.);
            albedo=linear(cutColor(cut,lod,mat,v.tint));
        }else if(mat==0. || mat==1. || mat==10. || mat==15. || mat==18.){
            let grain=timberChart(uv,mat,v.tint);
            let tex=textureSampleGrad(cedar,woodSampler,grain,dx*TIMBER_UV_SCALE,dy*TIMBER_UV_SCALE).rgb;
            albedo=linear(timberColor(tex,mat,v.tint));
        }
        if(mat==16.){albedo=linear(textureSampleGrad(stoneColor,rockSampler,uv,dx,dy).rgb);}
        if(mat==17.){
            albedo=mix(albedo,linear(sedimentTint(v.world)),v.tint.r*(1.-smoothstep(1.,1.7,v.world.y)));
        }
        if(mat==2. || mat==3. || mat==12. || mat==13. || mat==16. || mat==17.){
            albedo=mix(albedo,vec3f(.68,.78,.90),snowLine(v.world,normalize(v.normal),.5));
        }
        if(raw==30. || raw==31.){albedo=mix(albedo,vec3f(.51,.64,.82),snowOnFir(caster,v.normal,albedo));}
        let mid=distantPosition(v.world);
        var sun=1.;
        if(scene.debugLight.z>.5 && all(abs(mid.xy)<vec2f(.99))){
            let depth=textureSampleLevel(distantDepth,distantSampler,nativeUv(mid.xy)*vec2f(.5,1.),0.).rg;
            sun=smoothstep(mid.z-.0017,mid.z-.0007,depth.x+depth.y/255.);
        }
        let color=sqrt(clamp(albedo*(max(0.,dot(normalize(v.normal),sunlight()))*sun),vec3f(0.),vec3f(1.)));
        let bits=(u32(round(color.r*31.))<<11u)|(u32(round(color.g*63.))<<5u)|u32(round(color.b*31.));
        flux=vec2f(f32(bits>>8u),f32(bits&255u))/255.;
    }
    return vec4f(floor(z*255.)/255.,fract(z*255.),flux);

}
@fragment fn mistFragment(v:Surface)->@location(0) vec4f {
    let mat=round(v.uvMaterial.z);let uv=v.uvMaterial.xy;
    if(scene.passInfo.x==1. && v.world.y < -.015){discard;}
    if(mat==34){
        let disk=uv*2.-1.;
        let d=dot(disk,disk);
        if(d>=1. || insideCanoe(v.world)){discard;}
        if(v.tree.w>.5){
            // Fine spray expands and thins while its ballistic centre falls back.
            let grain=valueNoise(disk*5.+v.world.xz*3.7);
            let density=(1.-smoothstep(.06,1.,d))*(.16+.84*grain)*pow(1.-v.tree.x,1.55);
            let lit=panorama(vec3f(0.,1.,0.),4.)+.21*scene.sunRadiance.rgb*max(.0,sunlight().y);
            return vec4f(aerial(lit*vec3f(.74,.87,.91),v.world),density*.84);
        }
        let facing=sqrt(max(0.,1.-d));
        let eye=normalize(eyePosition()-v.world);
        let side=normalize(vec3f(eye.z+.00001,0.,-eye.x));
        let dome=side*disk.x+cross(eye,side)*disk.y+eye*facing;
        let ray=reflect(-eye,dome);
        let fresnel=.0204+.9796*pow(1.-facing,5.);
        let sky=panorama(ray,2.);
        let glint=pow(max(0.,dot(ray,sunlight())),32.);
        let color=mix(vec3f(.37,.49,.53)*scene.exterior.rgb,sky,.42+.49*fresnel)+glint*scene.sunRadiance.rgb;
        let opacity=(.57+.21*fresnel+.21*glint)*(1.-smoothstep(.48,1.,d))*sqrt(v.tree.y)*(1.-smoothstep(.65,1.,v.tree.x));
        return vec4f(aerial(color,v.world),opacity);
    }
    if(mat==20) { return smoke(v); }
    return vec4f(0.);
}

fn submergedSurface(v:Surface)->bool {
    return scene.passInfo.x==0. && scene.vegetation.w>=0. && v.world.y<0. && v.uvMaterial.z!=5.;
}

fn hiddenBed(v:Surface)->bool {
    // Distant water is level. Resolve the bank in world space before either
    // projected depth or the cached half-float range can round the bed above
    // the lake. Near waves need the full trough. Refraction surveys keep the bed.
    let delta=v.world.xz-scene.eyeTime.xz;
    return dot(delta,delta)>=scene.vegetation.w || (scene.flue.w>.5 && v.world.y < -WATER_HEIGHT_BOUND);
}

fn encodeSurface(v:Surface,color:vec4f,underwaterGround:bool)->vec4f {
    if(scene.passInfo.x<-.5){return vec4f(color.rgb,clamp(-v.world.y/3.,.016,.99));}
    if(scene.passInfo.x==1. && v.uvMaterial.z==5.) {return vec4f(color.rgb,1.);}
    if((scene.flue.w>.5 || scene.passInfo.x==1.) && v.uvMaterial.z!=20. && v.uvMaterial.z!=34.) {
        // The bed inside the wave range must remain visible through troughs.
        // Leave two half-float rounding steps for filtering and reprojection.
        let range=sqrt(distance(eyePosition(),v.world)/32768.);
        return vec4f(color.rgb,min(1.,range*select(1.,1.002,underwaterGround)));
    }
    return color;
}

// Bark is split from two-sided needles at upload. The static shore trees have
// zero LOD fade and use the same bark material as instanced trees (32).
@fragment fn trunkFragment(v:Surface,@builtin(front_facing) front:bool)->@location(0) vec4f {
    let uv=vec4f(v.uvMaterial.xy,v.lodPlane.xy);
    let gx=dpdx(uv);let gy=dpdy(uv);let px=dpdx(v.world);let py=dpdy(v.world);
    // WebGL's portable raster state keeps both faces. Stop the back faces here.
    if(!front){discard;return vec4f(0.);}
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    return encodeSurface(v,shade(32.,v,MaterialOffset(),px,py,gx,gy),underwater);
}

// Instanced props and moving objects never draw the terrain materials. Keep
// the large shoreline graph out of these programs, including parallax.
fn objectColor(v:Surface,shift:MaterialOffset)->vec4f {
    let uv=vec4f(v.uvMaterial.xy,v.lodPlane.xy);
    let gx=dpdx(uv);let gy=dpdy(uv);let px=dpdx(v.world);let py=dpdy(v.world);
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    return encodeSurface(v,shade(floor(v.uvMaterial.z+.5),v,shift,px,py,gx,gy),underwater);
}

@fragment fn movingFragment(v:Surface)->@location(0) vec4f {
    return objectColor(v,MaterialOffset());
}

fn sceneColorAt(v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f)->vec4f {
    // Capture gradients before divergent exits. Do not run sediment, cliff or
    // pebble filtering on the clipped bed of either the mirror or the main view.
    let uv=vec4f(v.uvMaterial.xy,v.lodPlane.xy);
    let gx=dpdx(uv);let gy=dpdy(uv);
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    let raw=floor(v.uvMaterial.z+.5);
    if(raw==2. || raw==3. || raw==12. || raw==17.){
        return encodeSurface(v,terrainColor(v,shift,px,py,raw,gx.xy,gy.xy),underwater);
    }
    return encodeSurface(v,shade(raw,v,shift,px,py,gx,gy),underwater);
}

@fragment fn terrainFragment(v:Surface)->@location(0) vec4f {
    let px=dpdx(v.world);let py=dpdy(v.world);
    let dx=dpdx(v.uvMaterial.xy);let dy=dpdy(v.uvMaterial.xy);
    let mat=floor(v.uvMaterial.z+.5);
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    if(scene.surfaceRelief.w>0. && mat==2. && ridgeWindow(v.world.xz)>0.
        && ridgeDistance(distance(eyePosition(),v.world))>0.){discard;return vec4f(0.);}
    return encodeSurface(v,terrainColor(v,MaterialOffset(),px,py,mat,dx,dy),underwater);
}

fn sceneColor(v:Surface,shift:MaterialOffset)->vec4f {
    return sceneColorAt(v,shift,dpdx(v.world),dpdy(v.world));
}

@fragment fn fragmentMain(v:Surface)->@location(0) vec4f {
    if(scene.surfaceRelief.w>0. && round(v.uvMaterial.z)==2. && ridgeWindow(v.world.xz)>0.
        && ridgeDistance(distance(eyePosition(),v.world))>0.){discard;}
    return sceneColor(v,MaterialOffset());
}
fn parallaxShift(v:Surface)->MaterialOffset {
    let mat=sceneryMaterial(round(v.uvMaterial.z));
    return materialOffset(v,mat,sceneryNormal(v,mat),dpdx(v.world),dpdy(v.world),
            dpdx(v.uvMaterial.xy),dpdy(v.uvMaterial.xy));
}
@fragment fn parallaxFragment(v:Surface)->@location(0) vec4f {
    return sceneColor(v,parallaxShift(v));
}
@fragment fn propParallaxFragment(v:Surface)->@location(0) vec4f {
    return objectColor(v,parallaxShift(v));
}

@vertex fn waterVertex(@location(0) position:vec3f, @location(2) uv:vec2f,
        @location(4) patchInfo:vec4f, @location(5) lod:vec2f)->WaterSurface {
    var o=waveSurface(position,uv,patchInfo,lod);
    if(immersion()==1.){return o;}
    let air=lakeAir(o.world);
    o.tint=air.rgb;o.inclination=air.a;
    return o;
}
fn waveSurface(position:vec3f,odd:vec2f,patchInfo:vec4f,lod:vec2f)->WaterSurface {
    var o:WaterSurface;
    let origin=patchInfo.xz;
    let stepM=patchInfo.y;
    let pos=origin+stepM*position.xz;
    // Parent and children use the same diagonal. Snap the odd rows to the
    // parent lattice by its split distance. No shared coarse vertex may
    // move within one patch diagonal of a neighbour that is still split.
    let d=length(vec3f(pos-scene.eyeTime.xz,patchInfo.w))/(8.*stepM);
    let merge=smoothstep(lod.x+1.415,2.*lod.x,d);
    let xz=pos-stepM*odd*merge;
    let spacing=stepM*(1.+merge);
    let swell=windSurface(xz,scene.eyeTime.w,fetchExposure(xz),spacing,vec2f(0.),vec2f(0.));
    let sampled=bankSurface(xz,scene.eyeTime.w,spacing,swell);
    let waves=sampled.wind;
    let height=waves.height+hullWave(xz).x*(1.-smoothstep(.55,1.8,spacing));
    o.world=vec3f(xz.x,height,xz.y);
    // Carry the actual world-space sampling pitch, including the merge interval.
    o.normal=vec3f(-waves.slope.x,spacing,-waves.slope.y);
    o.motion=vec4f(waves.velocity,waves.height,sampled.direction);
    o.bank=lod.y;
    o.surf=waves.surf;
    o.bankWave=sampled.breaker;
    o.clip=scene.viewProjection*vec4f(o.world,1.);
    return o;
}

struct WirePixel {
    @builtin(position) clip:vec4f,
    @location(0) color:vec3f,
    @location(1) corner:vec3f,
};

// Wireframe reuses the otherwise idle relief parameters for the vertex path,
// the submitted mesh level and the fill/edge phase, respectively.
@vertex fn wireVertex(v:Input,@builtin(vertex_index) id:u32)->WirePixel {
    var o:WirePixel;
    o.corner=vec3f(0.);
    let path=scene.surfaceRelief.x;
    var ink=vec3f(.68,.84,.94);
    if(path==4.){
        // Direct triangle lists always start at a multiple of three, including LOD subranges.
        o.clip=worldSurface(WorldVertex(v.position,v.packedNormal,v.uv,v.paint)).clip;
        // Pages have at most 65535 vertices. Float modulo is exact here and avoids
        // the integer mix helper emitted for unsigned remainder on GLSL ES 3.00.
        let i=f32(id)%3.;
        if(i<1.){o.corner.x=1.;}
        else if(i<2.){o.corner.y=1.;}
        else{o.corner.z=1.;}
    }else if(path==3.){
        o.clip=waveSurface(v.position,v.uv,v.placement,v.rotation).clip;
        ink=mix(vec3f(.015,.84,1.23),vec3f(.035,.14,.90),smoothstep(-1.,5.,log2(v.placement.y)));
    }else if(path==2.){
        o.clip=grassSurface(v).clip;
        ink=vec3f(.105,.51,.16);
    }else{
        let surface=transformSurface(v,path==1.);
        o.clip=surface.clip;
        let mat=round(surface.uvMaterial.z);
        if(mat==4. || mat==9. || mat==31. || mat==32.){ink=vec3f(.105,.51,.16);}
    }
    if(scene.surfaceRelief.y>.5){
        ink=vec3f(1.37,.34,.028);
        if(scene.surfaceRelief.y>1.5){ink=mix(vec3f(1.13,.16,.022),vec3f(.7,.035,.012),(scene.surfaceRelief.y-2.)*.5);}
    }
    if(path==4.){
        o.color=ink*mix(1.,.28,smoothstep(10.,160.,o.clip.w));
    }else if(scene.surfaceRelief.z>.5){
        // Constant clip-space bias decays with distance after division by w.
        o.clip.z+=(scene.passInfo.z-scene.passInfo.w)*select(.00035,.00085,path==3.);
        o.color=ink*mix(1.,.28,smoothstep(10.,160.,o.clip.w));
    }else{
        o.color=vec3f(.005,.009,.014);
    }
    return o;
}

@fragment fn wireFragment(v:WirePixel)->@location(0) vec4f {
    let width=max(fwidth(v.corner),vec3f(.000001));
    if(scene.surfaceRelief.x==4.){
        let face=smoothstep(vec3f(.1),vec3f(.95),v.corner/width);
        return vec4f(mix(v.color,vec3f(.005,.009,.014),min(face.x,min(face.y,face.z))),1.);
    }
    return vec4f(v.color,1.);
}

// A fixed survey, independent of the moving refraction maps. Local heights
// are signed millimetre-scale pairs. In the outer basin interpolate the
// original survey triangle on its actual diagonal, even in steep cells.
fn basinLevel(rg:vec2f)->f32{
    return dot(rg,vec2f(65280.,255.))/32.-128.;
}
fn shoreline(p:vec2f)->f32{
    if(all(p>=vec2f(-160.,-448.)) && all(p<vec2f(448.,128.))){
        let ba=textureSampleLevel(stoneColor,rockSampler,(p+512.5)/1024.,0.).ba;
        return dot(ba,vec2f(65280.,255.))/1024.-32.;
    }
    let st=vec2f(dot(p,vec2f(.10452846,.9945219)),dot(p,vec2f(-.9945219,.10452846)))/56.25+160.;
    if(any(st<vec2f(0.)) || any(st>=vec2f(320.))){return 10000.;}
    let i=vec2i(st);let uv=fract(st);
    // The NW sample also tells us which two corners share the diagonal.
    let nw=textureLoad(stoneColor,i,0);
    if(nw.b>.5){
        let ne=basinLevel(textureLoad(stoneColor,i+vec2i(1,0),0).rg);
        let sw=basinLevel(textureLoad(stoneColor,i+vec2i(0,1),0).rg);
        let side=uv.x+uv.y-1.;
        if(side<=0.){return ne*uv.x+sw*uv.y-basinLevel(nw.rg)*side;}
        return ne*(1.-uv.y)+sw*(1.-uv.x)+basinLevel(textureLoad(stoneColor,i+vec2i(1),0).rg)*side;
    }
    // GLSL ES 3.00 has no integer-vector mix overload.
    var edge=vec2i(0,1);
    if(uv.x>uv.y){edge=vec2i(1,0);}
    let mid=basinLevel(textureLoad(stoneColor,i+edge,0).rg);
    let se=basinLevel(textureLoad(stoneColor,i+vec2i(1),0).rg);
    return basinLevel(nw.rg)*(1.-max(uv.x,uv.y))+mid*abs(uv.x-uv.y)+se*min(uv.x,uv.y);
}

// Metres per second lost from the surface film and the absorbed stain.
const DRAINAGE=vec2f(.178,.068);

// Keep two receding water levels in metres. In the sandy cove RG stores
// the remaining fraction of the drying time instead of the fast level.
// Fractional bytes let slow drainage accumulate even at high frame rates.
// Both parts can be linearly filtered before reconstruction.
fn washLevels(sample:vec4f)->vec2f {
    return (sample.rb+sample.ga/255.)*3.-1.;
}

@fragment fn swashFragment(v:ReliefPixel)->@location(0) vec4f {
    let span=scene.swash.z;
    let p=scene.eyeTime.xz+(v.uv-.5)*span;
    // Reuse the water mesh survey. Avoid evaluating the spectrum on deep
    // water and high ground, leaving room for rocks rising out of the bed.
    let ground=shoreline(p);
    if(ground< -3. || ground>1.65){return vec4f(0.);}
    let t=scene.eyeTime.w;
    let wind=windSurface(p,t,fetchExposure(p),.25,vec2f(0.),vec2f(0.));
    let surface=bankSurface(p,t,.25,wind);
    let height=surface.wind.height+hullWave(p).x;
    var levels=vec2f(height);
    var loss=DRAINAGE;
    if(coveWater(p)>0.){
        // Ramp up absorption across a few cells as the clear sheet advances.
        // No moisture is deposited on cells above the displaced surface.
        levels.x=smoothstep(0.,.06,height-ground)-1.;
        loss.x=1./SAND_DRY_SECONDS;
    }
    let uv=(p-scene.swash.xy)/span+.5;
    if(scene.swash.w>=0. && all(abs(uv-.5)<vec2f(.5))){
        let prior=washLevels(textureSampleLevel(reflection,lakeSampler,uv,0.));
        levels=max(levels,prior-scene.swash.w*loss);
    }
    let encoded=clamp((levels+1.)/3.,vec2f(0.),vec2f(1.))*255.;
    return vec4f(floor(encoded.x)/255.,fract(encoded.x),floor(encoded.y)/255.,fract(encoded.y));
}

// The moving surface as seen from water. Snell's window closes at the critical
// angle. Outside it the ripples reflect the local submerged bank and lakebed.
fn underside(v:WaterSurface,px:vec3f,py:vec3f)->vec3f {
    let p=v.world;
    let ray=normalize(p-scene.eyeTime.xyz);
    let t=scene.eyeTime.w;
    let wind=textureSampleGrad(geology,stoneSampler,(p.xz-vec2f(.83,.28)*t)/10.7,px.xz/10.7,py.xz/10.7);
    let wave=-v.normal.xz+hullWave(p.xz).yz+(wind.rg*255.-128.)*.0014;
    let n=normalize(vec3f(-wave.x,1.,-wave.y));
    let cosine=clamp(dot(n,ray),0.,1.);
    let k=1.-1.777*(1.-cosine*cosine);
    let intoAir=1.333*(ray-cosine*n)+sqrt(max(.00001,k))*n;
    let bounce=reflect(ray,n);
    let depth=max(.02,bedDepth(p)+p.y);
    let span=clamp(depth/max(.045,-bounce.y),.01,38.);
    let probe=p+span*bounce;
    // If the trial point is inside a rising bank, intersect the slope between
    // the two depth samples. Projecting a dry texel directly can return zero.
    let error=probe.y+bedDepth(probe);
    let dist=clamp(span*depth/max(.01,depth-error),.01,38.);
    let floorPoint=p+bounce*dist;
    let lit=vec3f(.33,.55,.64)*scene.exterior.rgb+.19*scene.sunRadiance.rgb*shadowAt(floorPoint,vec3f(0.,1.,0.));
    let bed=linear(submerged(floorPoint).rgb)*lit*(1.+.56*caustics(floorPoint,.006*dist));
    let haze=vec3f(.006,.111,.135)*scene.exterior.rgb;
    let mirror=mix(haze,bed,exp(-dist*vec3f(.37,.175,.16)));
    var surface=mirror;
    if(k>0.){
        let sky=panorama(intoAir,.7);
        let fresnel=.021+.979*pow(1.-sqrt(k),5.);
        surface=mix(sky,mirror,fresnel);
    }
    return throughWater(surface,p);
}
@fragment fn waterFragment(v:WaterSurface)->@location(0) vec4f {
    let px=dpdx(v.world);let py=dpdy(v.world);
    if(insideCanoe(v.world)){discard;return vec4f(0.);}
    var shoreY=-17.;
    if(v.bank>.5){
        shoreY=shoreline(v.world.xz);
        // Cover the edge texel of the lower-resolution terrain capture.
        // Dry ground still wins its own depth test.
        let margin=select(.09,clamp(max(length(px.xz),length(py.xz)),.09,6.),scene.vegetation.w==0.);
        if(shoreY>v.world.y+margin){discard;return vec4f(0.);}
    }
    var dive=immersion();
    // Let the lit, damp grains show through the last centimetres. Only the
    // close view draws sand first and can use this coverage.
    var sheet=0.;
    if(scene.debugLake.w>1.5 && v.surf.w>0.){
        let nearby=1.-smoothstep(.5*SHEET_RANGE,SHEET_RANGE,distance(v.world,scene.eyeTime.xyz));
        sheet=v.surf.w*nearby*(1.-dive)*(1.-smoothstep(.008,.155,v.world.y-shoreY));
        if(sheet>=1.){discard;return vec4f(0.);}
    }
    var below=vec3f(0.);
    if(dive>0.){
        if(dive<1.){
            // A nearby crest can show its underside to the upper part of the view.
            let ray=normalize(v.world-scene.eyeTime.xyz);
            dive=smoothstep(.08,.92,dive+dot(ray,vec3f(v.normal.x,1.,v.normal.z))*2.4*dive*(1.-dive));
        }
        below=underside(v,px,py);
        if(dive==1.){return vec4f(below,1.);}
    }
    var air=vec4f(v.tint,v.inclination);
    // At lake level the fine nearby patches resolve the short paths, and grazing paths
    // average many columns. From above, a far triangle can span an entire wisp.
    let resolve=smoothstep(5.,20.,scene.eyeTime.y)*smoothstep(60.,125.,length(v.world.xz-scene.eyeTime.xz));
    if(resolve>0. && scene.atmosphere.x>.5){air=mix(air,lakeAir(v.world),resolve);}
    let surface=withViewCloud(lake(v,px,py,shoreY)*air.a+air.rgb,v.world);
    return vec4f(mix(surface,below,dive),1.-sheet);
}
