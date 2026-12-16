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
    hullRates : vec4f, // Vertical speed, rate of heel, rate of trim, reserved.
    paddleGrip : vec4f,
    paddleAngles : vec4f,
    paddleRipples : array<vec4f,8>,
    mammalSlopes : array<vec4f,4>,
    mammalMotion : array<vec4f,8>,
    mammalBounds : vec4f,
    mammalBodies : array<vec4f,8>,
    mammalPads : array<vec4f,32>,
    localMaps : vec4f,
    previousCanopy : vec4f, // Last probe volume origin and the weight still carried by it.
    canopyPage : f32, // Left or right half of the canopy atlas.
    paddlerChest : vec4f,
    shaftWrist : vec4f,
    capWrist : vec4f,
    debugLight : vec4f, // Sky, cloud attenuation, shadows, light shafts.
    atmosphere : vec4f, // Low lake mist and diffuse bounce.
    cloudProjection : mat4x4f, // Capture axes, eye and time for the current cloud view.
    debugLake : vec4f,  // Fish, scene reflections, wake and spray, lakebed (2 when blending over live ground).
    surveyHeights : vec4f, // Near, basin and overhead ground elevations; trees enabled.
    shaftElbow : vec4f,
    capElbow : vec4f,
    bladeTwist : vec2f,
    // Field and map passes use xy for their dimensions. Scene draws use x for the ridge near plane,
    // negative y for Performance shading, z for material relief, and w for the ridge depth convention.
    surfaceRelief : vec4f,
    torch : vec4f, // Forward vector and flashlight state (off, on, on with local shadow map).
    exterior : vec4f, // Linear sky illumination multiplier and continuous nightfall.
    landscapeSun : vec4f, // Direction used to capture landscape shadows.
    captureX : vec4f, captureY : vec4f, captureW : vec4f,
    weather : vec4f, // Cloud coverage, clearing angle, wet floor reflection weight, SSAO.
    doorPose : vec4f, // World-space hinge XZ, cosine and sine.
    vegetation : vec4f, // Snow, branch LOD, immersion, squared wave range (-1 disables bed clipping).
    basinBedCenter : vec4f, // Lakebed survey origin in XZ, pier enabled, basin enabled.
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
    @location(7) crownUv : vec4f,
};

fn sunlight() -> vec3f { return normalize(scene.sunDirection.xyz); }
// Keep 33 m for receivers behind the centre and 99 m for uphill casters.
// Long shadows at sunrise reach well beyond the receiver footprint.
const LOCAL_SUN_DEPTH=132.;
fn lightPosition(p : vec3f) -> vec3f {
    let dir = normalize(scene.landscapeSun.xyz);
    let right = normalize(cross(vec3f(0.,1.,0.),dir));
    let up = cross(dir,right);
    let center = vec3f(scene.surveyCenters.x,scene.surveyHeights.x+2.,scene.surveyCenters.y);
    let texel=46./2048.;
    let origin=round(vec2f(dot(center,right),dot(center,up))/texel)*texel;
    return vec3f((vec2f(dot(p,right),dot(p,up))-origin)/23.,.75-dot(p-center,dir)/LOCAL_SUN_DEPTH);
}
fn localExtent(q:vec3f)->f32 {
    return max(max(abs(q.x),abs(q.y)),abs(q.z-.75)*4.);
}

fn valleyPosition(p:vec3f)->vec3f {
    let dir=normalize(scene.landscapeSun.xyz);let right=normalize(cross(vec3f(0.,1.,0.),dir));let up=cross(dir,right);
    let d=p-vec3f(0.,480.,0.);
    return vec3f(dot(d,right)/10500.,dot(d,up)/10500.,.5-dot(d,dir)/34000.);
}
// Orthographic depth measured from the sky. Retains the height of overhanging limbs and eaves.
// The survey advances in 8 m increments. Fit exactly 117 overhead
// texels and 11 light probes in each step to retain the overlap in world space.
const OVERHEAD_WIDTH=1024.*8./117.;
const PROBE_SPAN=95.*8./11./OVERHEAD_WIDTH;
fn overheadPosition(p:vec3f,center:vec3f)->vec3f {
    return vec3f((p.xz-center.xz)*(2./OVERHEAD_WIDTH),(center.y+25.-p.y)/30.);
}
fn skyPosition(p:vec3f)->vec3f {
    return overheadPosition(p,vec3f(scene.localMaps.x,scene.surveyHeights.z,scene.localMaps.y));
}
fn distantPosition(p:vec3f)->vec3f {
    let dir=normalize(scene.landscapeSun.xyz); let right=normalize(cross(vec3f(0.,1.,0.),dir)); let up=cross(dir,right);
    let center=vec3f(scene.surveyCenters.z,scene.surveyHeights.y+14.,scene.surveyCenters.w);
    let texel=760./2048.;
    let origin=round(vec2f(dot(center,right),dot(center,up))/texel)*texel;
    return vec3f((vec2f(dot(p,right),dot(p,up))-origin)/380.,.5-dot(p-center,dir)/1300.);
}
fn flashlightOffset()->vec3f {
    let side=cross(scene.torch.xyz,vec3f(0.,1.,0.));
    return .126*side-.109*cross(side,scene.torch.xyz);
}
// Perspective projection for a 25 metre spot light. Keep linear forward
// distance in the shadow texture for a consistent bias across graphics APIs.
const BEAM_SCALE=.73;
fn beamSpace(p:vec3f)->vec3f {
    let hand=flashlightOffset();
    let f=normalize(scene.torch.xyz-hand*.25);
    let right=normalize(cross(f,vec3f(0.,1.,0.)));
    let delta=p-scene.eyeTime.xyz-hand;
    return vec3f(BEAM_SCALE*vec2f(dot(delta,right),dot(delta,cross(right,f))),dot(delta,f));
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
    if(scene.passInfo.x==6.) {return vec3f((p.xz-scene.basinBedCenter.xy)/BASIN_BED_RADIUS,.5-p.y/36.);}
    if(scene.passInfo.x==5.) {return distantPosition(p);}
    if(scene.passInfo.x==4.) {return vec3f((p.xz-scene.localMaps.zw)*(scene.localMaps.x/LOCAL_BED_RADIUS),.5-p.y/36.);}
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
fn hullPoint(world:vec3f)->vec3f {
    let flat=canoeLocal(world.xz);
    return transpose(hullBasis())*vec3f(flat.x,world.y-scene.hullState.x,flat.y);
}
// Cross sections of the bent hull in canoe.blend, measured from the keel.
fn keelHeight(t:f32)->f32 {
    let q=2.*t-1.;let r=q*q*q*q;
    return -.17+.335*r*r;
}
fn hullWidth(y:f32,t:f32,skin:f32)->f32 {
    let bottom=keelHeight(t)+skin;
    let sheer=.47+.25*pow(abs(2.*t-1.),3.)+.8*skin;
    let a=pow(clamp((y-bottom)/(sheer-bottom),0.,1.),1./1.68);
    return (.54-skin)*pow(max(0.,sin(3.14159265*t)),.77)*sin(a*1.57079633);
}
fn insideCanoe(world:vec3f)->bool {
    let d=world.xz-scene.boatPose.xy;
    if(scene.crew.y<.5 || dot(d,d)>7.){return false;}
    let p=hullPoint(world);
    // Reject the water inside the 35 mm shell, halfway through its wall.
    let skin=.0175;
    let t=p.z/(5.05-.06951)+.5;
    if(t<=0. || t>=1. || p.y<=keelHeight(t)+skin){return false;}
    return abs(p.x-.11*(t-.5))<hullWidth(p.y,t,skin);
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
// Apparent depth over physical depth at a planar air-water interface.
// a and b are the observer height and horizontal range in body-depth units.
fn apparentDepth(a:f32,b2:f32)->f32 {
    let index2=1.333*1.333;
    let span=(index2-1.)*b2;
    // Snell gives r = (a+r)/sqrt(span + n²(a+r)²). At the waterline
    // r²=max(0,1-span)/n². Near its critical point r grows as cbrt(a).
    let lift=pow(min(1.,2.*1.333*a),2./3.);
    var r=sqrt(min(1.,max(0.,1.-span)+lift)/index2);
    for(var i=0;i<3;i++){
        let h=a+r;
        let nh=index2*h;
        let d=sqrt(span+nh*h);
        // Solve r*(d-1)=a without subtracting two nearly equal numbers.
        let gap=(span-1.+nh*h)/(1.+d);
        let slope=gap+r*nh/d;
        r=clamp(r-(r*gap-a)/max(1.e-12,slope),0.,r);
    }
    return r;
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
        let depth=max(.001,dot(surface-p,up));
        let eye=scene.eyeTime.xyz-p;
        let along=dot(eye,up);let tangent=eye-along*up;
        let air=max(0.,along-depth);
        let ratio=apparentDepth(air/depth,dot(tangent,tangent)/(depth*depth));
        let refracted=p+up*(depth*(1.-ratio));
        o.clip=scene.viewProjection*vec4f(refracted,1.);
        let sight=-refract(normalize(refracted-scene.eyeTime.xyz),up,1./1.333);
        o.tree=vec4f(o.tree.xy,sight.xz);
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
    let gx=dx*scale;let gy=dy*scale;
    if(scene.passInfo.x<1.5 && scene.surfaceRelief.y>=0. && !understory){
        let f=grainFilter(textureDimensions(needles,0),gx,gy);
        if(!f.single){
            let a=textureSampleGrad(needles,leafSampler,chart-.375*f.axis,f.dx,f.dy);
            let b=textureSampleGrad(needles,leafSampler,chart-.125*f.axis,f.dx,f.dy);
            let c=textureSampleGrad(needles,leafSampler,chart+.125*f.axis,f.dx,f.dy);
            let d=textureSampleGrad(needles,leafSampler,chart+.375*f.axis,f.dx,f.dy);
            let sum=a.a+b.a+c.a+d.a;
            let rgb=(a.rgb*a.a+b.rgb*b.a+c.rgb*c.a+d.rgb*d.a)/max(.0001,sum);
            return vec4f(rgb,.25*sum);
        }
    }
    return textureSampleGrad(needles,leafSampler,chart,gx,gy);
}
fn fernChart(u:f32)->bool {
    return u>=-2. && u<=-1.5;
}
fn windVisibility(p:vec2f)->f32 {
    return 1.-smoothstep(70.,155.,distance(p,scene.eyeTime.xz));
}
struct PlantBend { delta:vec3f, tilt:vec2f };
fn vegetationPose(p:vec3f,uv:vec2f,mat:f32,wood:f32,shoot:f32)->PlantBend {
    var pose=PlantBend(vec3f(0.),vec2f(0.));
    let needle=mat==4. || mat==31.;
    let leaf=mat==9. || ((mat==37. || mat==38.) && (uv.x < -2.5 || fernChart(uv.x) || uv.x>=2.));
    if(!needle && !leaf && wood<=0. && shoot<=0.){return pose;}
    // The light and bed surveys retain a stable mean silhouette. The two eye views
    // evaluate the same world-space wind before reflection.
    let visibility=windVisibility(p.xz);
    if(visibility<=0. || scene.passInfo.x>=2.){return pose;}
    let t=scene.eyeTime.w;let pressure=windPressure(p.xz,t)*visibility;
    if(shoot>0.){
        // Both meshes share the petioles' translation. Keep the combined
        // deflection of shoot and leaf inside the surveyed 3 cm envelope.
        let flex=.014*pressure*shoot;
        let sway=WIND_AXIS*flex*shoot;
        pose.delta=vec3f(sway.x,0.,sway.y);
        pose.tilt=2.*flex*WIND_AXIS;
        if(!leaf){return pose;}
    }
    if(leaf){
        // The individual folded blades flutter from the petiole.
        if(uv.x>=2.){
            let tLeaf=clamp(uv.x-2.,0.,1.);
            let flutter=sin(dot(p,vec3f(4.3,1.41,-6.55))+4.33*t+pressure)*visibility;
            let lift=(.006*pressure+.008*flutter)*tLeaf*tLeaf;
            pose.delta+=vec3f(WIND_AXIS.x*lift,.58*lift,WIND_AXIS.y*lift);
            pose.tilt+=WIND_AXIS*(.34*pressure+.22*flutter)*tLeaf;
            return pose;
        }
        var flex=clamp(1.-uv.y,0.,1.);
        if(uv.x < -2.5 && uv.x > -4.5){flex=clamp((.988-fract(2.*uv.y))/.976,0.,1.);}
        let bow=flex*(.28+.72*flex);
        let breeze=WIND_AXIS*(.028*pressure*bow);
        pose.delta=vec3f(breeze.x,0.,breeze.y);
        pose.tilt=WIND_AXIS*(.31*pressure*flex);
    }else{
        let bend=WIND_AXIS*(wood*pressure);
        // Secondary shoots meet the centre of the parent spray. Both use the
        // same branch bend there. Only the outlying needles flutter separately.
        let edge=smoothstep(.09,.5,abs(uv.y-.5));
        let flutter=select(0.,.043*visibility*edge*(.21+.79*abs(pressure))
                *sin(3.85*t+dot(p,vec3f(.78,.81,-.40))+.72*pressure),needle);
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

const CABIN_FRONT=vec2f(.9687151,.24817545);
const CABIN_RIGHT=vec2f(.24817545,-.9687151);
const GABLE_GRADE=.689855;
const SHED_GRADE=.28796;

fn cabinPlan(p:vec3f)->vec2f {
    let offset=p.xz+vec2f(9.,7.30);
    return vec2f(dot(offset,CABIN_RIGHT),dot(offset,CABIN_FRONT));
}
// The two sheathing planes under the split shakes, in cabin coordinates.
// Porch shakes use the second set of four strips. Geometry alone cannot
// separate overlapping eaves when snow lifts the exposed faces.
fn porchShake(uv:vec2f)->bool {return uv.y>=4.;}
fn aboveRoof(q:vec2f,height:f32)->vec2f {
    return height-vec2f(6.75-abs(q.x)*GABLE_GRADE,4.43-(q.y-3.1)*SHED_GRADE);
}
fn shakeHeight(p:vec3f,porch:bool)->f32 {
    let q=cabinPlan(p);
    let h=aboveRoof(q,p.y);
    return select(h.x,h.y,porch);
}
fn chimneyFalloff(p:vec3f,drift:f32)->f32 {
    return smoothstep(.41,1.24,distance(p.xz,scene.flue.xz)+.18*drift);
}
// Pack the recesses ahead of the exposed lips, leaving the underside at the
// eave. The same positions feed the shadow, reflection and main views.
fn shakePowder(p:vec3f,code:f32,porch:bool)->vec3f {
    let h=shakeHeight(p,porch);
    let drift=valueNoise(p.xz*1.31)-.5+.19*(valueNoise(p.xz*.45)-.5);
    let caught=chimneyFalloff(p,drift)*smoothstep(.04,.98,scene.vegetation.x);
    let depth=max(0.,.078+.042*drift-.858*h)*smoothstep(.0,.012,h)*caught;
    // Powder bridges the narrow slots, including the occasional wider check.
    let across=select(CABIN_FRONT,CABIN_RIGHT,porch);
    let spread=select(0.,select(-.0038,.0038,code>=98.),code>=96.)*caught;
    return vec3f(across.x*spread,depth,across.y*spread);
}

// The exposed sheets in warehouse.blend in order are the pitched hall,
// copper lantern, flat workshop and cable vault.
fn sheetRoof(code:f32)->bool {
    return code>=100. && code<=103.;
}

// Shared by the moving eye, the mirror and all shadow views. The valleys
// between standing seams fill first. Leave the soffits in their dry positions.
fn metalHeight(p:vec3f,code:f32)->f32 {
    let span=abs(p.x+13.);
    var roof=13.358-.4248*span;
    if(code==101.){roof=14.361-.3085*span;}
    if(code>=102.){roof=select(7.651,6.149,code==103.);}
    return p.y-roof;
}
fn metalPowder(p:vec3f,code:f32)->f32 {
    let rib=metalHeight(p,code);
    let snow=smoothstep(.04,.97,scene.vegetation.x);
    return snow*smoothstep(-.031,-.003,rib)*max(.012,.081-.977*max(0.,rib));
}

// On the short returns of the concrete apron, snow banks out from the
// bottom of the 97 mm lip. The buried edge stays under the surrounding grade.
fn apronBank(p:vec3f)->f32 {
    if(p.y<1.802 || p.y>1.901 || abs(p.x+13.)>8.876 || min(p.z-13.406,45.394-p.z)>.074){return 0.;}
    let snow=smoothstep(.31,.89,scene.vegetation.x);
    let crest=valueNoise(vec2f(p.x*3.17,select(0.,8.,p.z>30.)));
    return select(-1.,1.,p.z>30.)*snow*(2.36+1.68*crest);
}

struct DecodedSurface { surface:Surface, bend:f32 };
fn decodeSurface(vertex:WorldVertex)->DecodedSurface {
    var v=vertex;
    var o : Surface;
    let surfaceCode=round(255.*v.paint.a);
    var uvMaterial=vec3f(v.uv,timberMaterial(surfaceCode));
    o.normal=surfaceNormal(v.packedNormal);
    if(surfaceCode>=90. && surfaceCode<=92.){
        v.position=swingDoor(v.position,scene.doorPose.xy);
        o.normal=swingDoor(o.normal,vec2f(0.));
    }
    let species=floor(uvMaterial.z+.5);
    if(sheetRoof(surfaceCode) && scene.vegetation.x>0.){v.position.y+=metalPowder(v.position,surfaceCode);}
    if(surfaceCode==53. && scene.vegetation.x>0.){v.position.z+=apronBank(v.position)*(1.9-v.position.y);}
    if(species==18. && scene.vegetation.x>0.){v.position+=shakePowder(v.position,surfaceCode,porchShake(v.uv));}
    var woodBend=0.;
    if((species==4. || species==13. || species==31. || species==32.) && uvMaterial.x>12.){
        let band=floor((uvMaterial.x+2.)/16.);
        woodBend=(band-1.)/128.;
        uvMaterial.x-=band*16.;
    }
    var tint=v.paint.rgb;
    o.lodPlane=vec3f(0.,0.,1.);
    if(surfaceCode>=64. && surfaceCode<72.){
        let corner=(surfaceCode-64.)%4.;
        o.lodPlane=vec3f(corner%2.,floor(corner*.5),-1.);
    }else if(surfaceCode==72.){o.lodPlane.z=-2.;}else if(surfaceCode>=96. && surfaceCode<100.){
        let corner=surfaceCode-96.;
        o.lodPlane=vec3f(corner%2.,floor(corner*.5),0.);
    }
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
    let wind=vegetationPose(o.world,o.uvMaterial.xy,o.uvMaterial.z,data.bend,0.);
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

// A directional capture is upright in its own camera frame. Undo the
// roll between that frame and this one in metres before normalising UVs.
fn firViewUv(frame:vec2f,rotation:f32)->vec2f {
    let c=cos(rotation);let s=sin(rotation);
    return .5+vec2f(c*frame.x-s*frame.y,s*frame.x+c*frame.y)/FIR_FRAME;
}
fn firPoleWeight(pitch:f32)->f32 {
    return smoothstep(FIR_PITCH.z,1.48,abs(pitch));
}

fn transformSurface(inputVertex:Input, animated:bool)->Surface {
    var v=inputVertex;
    let data=decodeSurface(WorldVertex(v.position,v.packedNormal,v.uv,v.paint));
    var o=data.surface;
    v.position=o.world;
    var authoredNormal=o.normal;
    var uvMaterial=o.uvMaterial;
    var woodBend=data.bend;
    var tint=o.tint;
    let middleBrush=uvMaterial.z==47.;
    if(middleBrush){uvMaterial.z=37.;}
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
    var rockPixels=0.;
    if(species==35. || species==36.){
        rockPixels=v.placement.w*scene.hullState.w/max(.05,distance(v.placement.xyz,scene.eyeTime.xyz));
        // Only the medium scans carry a second normal from ShoreStones.
        // Blend in model space before slope fitting, including the snow cap.
        if(species==36. && any(tint!=vec3f(1.))){
            let detail=smoothstep(8.5,22.,rockPixels);
            authoredNormal=normalize(mix(tint*2.-1.,authoredNormal,detail));
            tint=vec3f(1.);
        }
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
    if(shoreProp || looseStone){o.inclination=local.y;}
    if(beddedStone){
        o.inclination=-1.;
        let up=normalize(vec3f(-grade.x,1.,-grade.y));
        let axis=vec3f(up.z,0.,-up.x);
        p=v.placement.xyz+bodyScale*(local+cross(axis,local)+cross(axis,cross(axis,local))/(1.+up.y));
        normal+=cross(axis,normal)+cross(axis,cross(axis,normal))/(1.+up.y);
    }
    if(fittedCover){
        let load=1.-scene.vegetation.x*select(.29,.47,v.uv.x < -4.5 || meadow);
        p.y+=local.y*(load-1.)*bodyScale;
        normal.y/=load;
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
        let resolved=smoothstep(1.4,5.6,v.placement.w*pixels);
        let radius=max(v.placement.w*select(1.-.43*resolved,.57+1.28*age,puff),.72/pixels);
        let speeds=vec2f(v.rotation.x%256.,floor(v.rotation.x/256.));
        let velocity=vec3f((speeds.x-128.)/12.,v.rotation.y%32.-16.,(speeds.y-128.)/12.);
        let travel=velocity-dir*dot(velocity,dir);
        let axis=normalize(travel+.0001*up);
        normal=axis;
        if(puff){
            // Flatten the sheet across the lip. Project its spread into both eye
            // axes, retaining thickness even when looking along the breaker.
            let drift=velocity.xz;
            let tangent=vec3f(-drift.y,0.,drift.x)*inverseSqrt(dot(drift,drift)+.04);
            let edge=vec2f(dot(right,tangent),dot(up,tangent));
            let q=v.position.xy;
            let spread=q*.82+edge*dot(q,edge)*(1.58+.62*age);
            p=centre+(right*spread.x+up*spread.y)*radius;
            let seed=fract(v.rotation.x*.618034+v.placement.w*13.7);
            o.tree=vec4f(age,resolved,seed,1.);
        }else{
            p=centre+cross(axis,dir)*radius*v.position.x+axis*(radius+min(.036,length(travel)*.0036))*v.position.y;
            o.tree=vec4f(age,min(1.,v.placement.w/radius),resolved,0.);
        }
    }
    if(firInstance){
        let center=v.placement.xyz+vec3f(0.,8.*v.placement.w,0.);
        let treeEye=vec3f(scene.eyeTime.x,select(scene.eyeTime.y,-scene.eyeTime.y,scene.passInfo.x==1.),scene.eyeTime.z);
        let range=max(1.,distance(treeEye,center));
        let height=16.*v.placement.w*scene.hullState.w/range;
        // In Full quality, looking down through a stand exposes its interior.
        // Demand depends on the eye relative to this tree, never the camera heading.
        let elevation=(treeEye.y-center.y)/range;
        let overhead=smoothstep(FIR_OVERHEAD.x,FIR_OVERHEAD.y,elevation);
        let detail=select(1.,1.+FIR_OVERHEAD.z*overhead,scene.vegetation.y>1. && scene.passInfo.x==0.);
        let pixels=height*scene.vegetation.y*detail;
        let staticCard=scene.passInfo.x==5. || scene.passInfo.x==8.;
        let fade=select(select(1.-smoothstep(FIR_BLEND.x,FIR_BLEND.y,pixels),0.,scene.passInfo.x>=2.),1.,staticCard);
        o.tree=vec4f(fade,0.,c,s);
        let lean=vec2f(.048*c+.018*stand,.040*s-.015*stand);
        if(mat==30){
            if(scene.passInfo.x<1.5){o.tree.x*=smoothstep(FIR_FADE_START,4.6,min(height,pixels));}
            // Whole cards outside the fade need no rotation, atlas lookup or wind.
            if(o.tree.x<=0.){o.clip=vec4f(2.,2.,2.,1.);return o;}
            // Transform the view into the unstretched tree frame. Width
            // scales both horizontal axes, including the top of the crown.
            let stretch=vec3f(crownWidth,1.,crownWidth);
            let shear=vec3f(lean.x,0.,lean.y);
            var sight=treeEye-center-shear*(8.*v.placement.w);
            if(scene.passInfo.x==2. || staticCard){sight=sunlight();}
            let localEye=(sight-shear*sight.y)/stretch;
            let ray=normalize(localEye);
            var face=vec2f(0.,1.);
            if(dot(ray.xz,ray.xz)>1e-10){face=normalize(ray.xz);}
            let right=vec3f(face.y,0.,-face.x);
            let up=cross(ray,right);
            normal=(ray*stretch+shear*ray.y)*v.placement.w;
            let pitch=asin(clamp(ray.y,-1.,1.));
            let profile=firCardProfile(v.uv,form);
            let side=(profile.xy-.5)*FIR_FRAME;
            let corner=vec2f(sign(v.uv.x-.5),select(1.,-1.,v.uv.y<.2));
            // Widen the profile before the outermost row can turn. Keep
            // enough room for the upright captures throughout their fade.
            let limit=corner*max(corner*side,vec2f(profile.z));
            let frame=mix(side,limit,smoothstep(1.,FIR_PITCH.z,abs(pitch)));
            p=center+v.placement.w*stretch*(right*frame.x+up*frame.y);
            o.inclination=pitch;
            let theta=atan2(face.x*c+face.y*s,-face.x*s+face.y*c);
            let azimuth=min(.999999,fract(theta/6.2831853+1.))*FIR_ANGLES;
            o.tree=vec4f(o.tree.x,form*FIR_ANGLES+azimuth,vec2f(c,s)/crownWidth);
            // At lower elevations the trunk holds both compass views upright.
            // Roll them into alignment only as the eye approaches the pole.
            uvMaterial=vec3f(.5+frame/FIR_FRAME,uvMaterial.z);
            let polar=firPoleWeight(pitch);
            if(polar>0.){
                let arc=6.2831853/FIR_ANGLES*sign(pitch)*polar;
                let angle=fract(azimuth)*arc;
                uvMaterial=vec3f(firViewUv(frame,angle),uvMaterial.z);
                o.crownUv=vec4f(firViewUv(frame,angle-arc),firViewUv(frame,theta*sign(pitch)));
            }else{
                // Match the projected height of the two source rows to this
                // viewing angle. The crown has some depth perpendicular to the trunk.
                // Approximate a canopy by a prolate ellipsoid with this
                // radius-to-height ratio. The row cosines are constants.
                let radius=.435;
                let cs=cos(FIR_PITCH);
                let edge=sqrt(mix(vec3f(radius*radius),vec3f(1.),cs*cs));
                let pair=select(vec2f(1.,edge.x),select(edge.xy,edge.yz,
                        pitch>=FIR_PITCH.y || pitch< -FIR_PITCH.y),pitch>=FIR_PITCH.x || pitch< -FIR_PITCH.x);
                let denom=mix(radius*radius,1.,up.y*up.y);
                let weight=1.-smoothstep(FIR_PITCH.z-.1,FIR_PITCH.z,abs(pitch));
                let scale=mix(vec2f(1.),pair*inverseSqrt(denom),weight);
                // The centre of each horizontal slice lies closer to the eye
                // on one side of the equator. Correct the perspective divide
                // there without tilting the card through the ground.
                let perspective=weight*.97*(1.-radius*radius)*up.y*ray.y/denom;
                let inverseRange=select(0.,v.placement.w/max(1.,length(localEye)),scene.passInfo.x<1.5);
                // Negative W outside the rotated UV bounds identifies the row
                // transform even at the exact boundary of the polar cap.
                o.crownUv=vec4f(select(scale,scale.yx,pitch<0.),perspective*FIR_FRAME.y*inverseRange,-3.);
            }
            let h=clamp((p.y-v.placement.y)/(16.*v.placement.w),0.,1.);
            woodBend=.704*h*h;
        }
        p+=vec3f(lean.x,0.,lean.y)*(p.y-v.placement.y);
        if(mat!=30.){normal.y-=dot(normal.xz,lean);}
    }
    if(mat>=37 && mat<=39){
        let pixels=v.placement.w*scene.hullState.w/max(.05,distance(v.placement.xyz,scene.eyeTime.xyz));
        var detail=select(smoothstep(12.,25.,pixels),smoothstep(36.,66.,pixels),meadow);
        // In the first blend the middle shrub replaces the distant mesh.
        // In the second it gives way to the detailed shoots and fronds.
        let brush=fittedFern || uvMaterial.x>=0.;
        if(middleBrush && pixels<34.){o.tree.y=1.;}
        else if(brush && (mat!=37. || middleBrush)){detail=smoothstep(46.,84.,pixels);}
        o.tree.x=select(detail,select(0.,1.,scene.passInfo.x==3. || scene.passInfo.x==9.),scene.passInfo.x>1.5);
    }
    if(mat==35 || mat==36){
        // The CPU submits exactly one rock mesh in a light or lake-bed projection.
        // Both the vertex and fragment coverage tests must accept that whole mesh.
        // The close and intermediate shore scans differ along the outline even at 60 pixels.
        let fine=select(smoothstep(27.,56.,rockPixels),smoothstep(46.,96.,rockPixels),beddedStone);
        o.tree.x=select(fine,select(0.,1.,mat==35.),scene.passInfo.x>1.5);
    }
    // The static shadow and overhead maps use the reduced ground-cover meshes.
    if((floorInstance || beddedStone) && scene.passInfo.x>1.5){o.tree.x=0.;}
    // Coverage is constant across a placement at either end of the LOD blend.
    // Clip these triangles before the vertex projection and the alpha-tested fragment pass.
    if (((mat==31. || mat==32.) && o.tree.x>=1.)
        || ((mat==35. || mat==38. || mat==39.) && o.tree.x<=0.)
        || ((mat==36. || (mat==37. && o.tree.y==0.)) && o.tree.x>=1.)
        || (middleBrush && o.tree.y>0. && o.tree.x<=0.)
        || (floorInstance && scene.passInfo.x<1.5 && o.tree.w>=1.)) {
        o.clip=vec4f(2.,2.,2.,1.);return o;
    }
    if(animated && mat==41.){
        let bird=poseBird(v,authoredNormal);
        p=bird.p;normal=bird.n;uvMaterial=vec3f(bird.uv,mat);
        o.tree=vec4f(bird.opacity,bird.part,0.,0.);
    }else if(animated && mat>=40 && mat<=43){
        let magnitude=length(v.rotation);
        let tilt=floor(magnitude*.25);
        let phase=(magnitude-4.*tilt-2.)*6.283185;
        var body=v.position;var bn=authoredNormal;
        if(mat==40){
            // A travelling muscle wave, strongest at the peduncle. Turn the
            // cross section with its tangent so the flank highlights swim too.
            let station=clamp((.276-body.z)/.6065,0.,1.);
            let stroke=phase-4.86*station;
            let thrust=sin(stroke);let steer=cos(stroke);
            let square=station*station;
            let envelope=.0027+.061*station*square;
            let slope=(.183*square*thrust-4.86*envelope*steer)/.6065;
            let tangent=normalize(vec2f(1.,slope));
            let shift=square*square*station*(.005+.006*square);
            // Paired fins scull more gently than the caudal fin.
            if(uvMaterial.x>=1. && uvMaterial.x<2. && abs(body.x)>.01){
                body.y+=.0065*(uvMaterial.x-1.)*sin(phase+1.1*sign(body.x));
            }
            let spine=vec2f(envelope*thrust,body.z+shift)+body.x*tangent;
            body=vec3f(spine.x,body.y,spine.y);
            bn=vec3f(tangent.x*bn.x-tangent.y*bn.z,bn.y,tangent.y*bn.x+tangent.x*bn.z);
            let pitch=(tilt-128.)/256.;
            let turn=mat2x2f(vec2f(cos(pitch),-sin(pitch)),vec2f(sin(pitch),cos(pitch)));
            body=vec3f(body.x,turn*body.yz);
            bn=vec3f(bn.x,turn*bn.yz);
            o.tree.y=fract(bodyScale*27.17);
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
        let animal=floor(v.placement.w*.5);let scale=v.placement.w-2.*animal;
        let motion=scene.mammalMotion[u32(animal)];let weight=motion.y;
        let walk=sampleGait(id,motion.x,0u);let idle=sampleGait(id,motion.z,24u);
        let body=mix(idle.p,walk.p,weight);let bn=normalize(mix(idle.n,walk.n,weight));
        let pair=scene.mammalSlopes[u32(animal*.5)];
        var slope=pair.xy; if((u32(animal)&1u)!=0u){slope=pair.zw;}
        let up=normalize(vec3f(-slope.x,1.,-slope.y));
        let forward=normalize(vec3f(-s,dot(slope,vec2f(-s,c)),c));
        let basis=mat3x3f(cross(up,forward),up,forward);
        p=v.placement.xyz+basis*body*scale;normal=basis*bn;
        let leg=u32(round(v.paint.r*255.));
        let pad=scene.mammalPads[u32(animal)*4u+(leg>>6u)];
        let influence=f32(leg&63u)/63.;
        let step=fract(motion.x+select(0.,.5,(leg&64u)!=0u)+select(0.,.25,leg>=128u));
        let arc=motion.w*(.29-step+smoothstep(.58,1.,step));
        p+=basis[0]*(clamp(body.z,-.4,.4)*arc*influence*scale);
        p.y+=pad.w*influence;
        // Block skylight between the legs and under the belly. Body-space distances
        // stay attached to the moving coat even on a grade.
        let legShade=1.-smoothstep(.22,.55,body.y*select(.71,1.,mat==45.));
        let inside=clamp(-bn.x*sign(body.x),0.,1.);
        // Height above the soil follows the pad in a turn. Lifting a foot
        // to follow a rise in the ground does not take it out of contact.
        let loam=max(body.y,pad.z*influence/scale);
        let shade=(1.-legShade*(.105+.35*inside))*(1.-.23*max(0.,-bn.y));
        tint=vec3f(loam,shade,fract(animal*.618034+.41));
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
    let shoot=select(0.,clamp(local.y,0.,1.),fittedCover && uvMaterial.x>=0.);
    let wind=vegetationPose(p,uvMaterial.xy,mat,woodBend*bodyScale,shoot);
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
        // Project camera right onto the shared plane. A world-up cross
        // product would spin the transition mask directly over a tree.
        let across=vec3f(scene.viewProjection[0].x,scene.viewProjection[1].x,scene.viewProjection[2].x);
        let right=normalize(across-facing*dot(across,facing));
        let offset=p-centre;
        let xy=vec2f(dot(offset,right),dot(offset,cross(facing,right)));
        let cells=select(32.,72.,mat==35. || mat==36.);
        o.lodPlane=vec3f(xy*(select(cells,19.,fir)/v.placement.w),1.-dot(offset,facing)/range);
    }
    o.world=p; o.normal=normal; o.uvMaterial=uvMaterial; o.tint=tint;
    if(fittedCover){
        let flush=.5+.32*sin(dot(v.placement.xz,vec2f(.53,-.64)))+.18*s;
        let pigment=mix(vec3f(.70,.78,.79),vec3f(1.03,.94,.68),flush);
        let crown=smoothstep(.015,.44,local.y);
        // The grouped fans and ferns have photographed albedo. Use their
        // respective mean vertex colours as neutral gains for those charts.
        if(v.uv.x < -4.5 || fittedFern){
            let relative=select(.46+1.05*tint,.42+.85*tint,fittedFern);
            let growth=mix(vec3f(.74,1.01,.79),vec3f(1.17,.977,.86),flush);
            o.tint=relative*growth*(.69+.45*crown);
        }else{
            o.tint*=pigment*(.69+.36*crown);
        }
    }
    if(firInstance){
        let grove=.5+.5*sin(dot(v.placement.xz,vec2f(.239,.163))+v.placement.z*.013);
        let needlesTint=mix(vec3f(.548,.782,.739),vec3f(1.085,1.095,.678),.32*stand+.32*s*s+.36*grove);
        let height=clamp((p.y-v.placement.y)/(16.*v.placement.w),0.,1.);
        // The woody mesh already carries its own occlusion and bark colour.
        let spray=needlesTint*(.86+.14*smoothstep(.08,.85,height));
        o.tint*=select(spray,vec3f(1.),mat==32.);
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

// Filter visibility after decoding the packed depths. The weights move continuously
// with the receiver, even when the centre crosses a shadow texel boundary.
fn occluder(uv:vec2f,depth:f32)->f32 {
    let pair=textureSampleLevel(shadows,shadowSampler,uv,0.).rg;
    return (depth-(pair.x+pair.y/255.))*LOCAL_SUN_DEPTH;
}
fn occluderRow(uv:vec2f,step:f32,depth:f32)->vec4f {
    return vec4f(occluder(uv+vec2f(-step,0.),depth),
                 occluder(uv,depth),
                 occluder(uv+vec2f(step,0.),depth),
                 occluder(uv+vec2f(2.*step,0.),depth));
}
// A compact squared parabola has zero value and slope at the outer taps.
fn sunWeights(f:f32,width:f32)->vec4f {
    let d=(vec4f(-1.,0.,1.,2.)-f)/width;
    let k=max(vec4f(0.),1.-d*d);
    let w=k*k;
    return w/dot(w,vec4f(1.));
}
fn softShadow(uv:vec2f,depth:f32,slope:vec2f)->f32 {
    let step=1./f32(textureDimensions(shadows,0).x);
    let c=uv/step;
    let anchor=floor(c-.5)+.5;
    let base=anchor*step;
    let f=c-anchor;
    let dx=(vec4f(-1.,0.,1.,2.)-f.x)*slope.x;
    let dy=(vec4f(-1.,0.,1.,2.)-f.y)*slope.y;
    if(scene.surfaceRelief.y<0.){
        let a=vec2f(occluder(base,depth),occluder(base+vec2f(step,0.),depth));
        let b=vec2f(occluder(base+vec2f(0.,step),depth),occluder(base+vec2f(step),depth));
        let hits=smoothstep(vec4f(.028),vec4f(.114),vec4f(a,b)+dx.yzyz+dy.yyzz);
        return 1.-mix(mix(hits.x,hits.y,f.x),mix(hits.z,hits.w,f.x),f.y);
    }
    let row0=occluderRow(base+vec2f(0.,-step),step,depth)+dx+dy.x;
    let row1=occluderRow(base,step,depth)+dx+dy.y;
    let row2=occluderRow(base+vec2f(0.,step),step,depth)+dx+dy.z;
    let row3=occluderRow(base+vec2f(0.,2.*step),step,depth)+dx+dy.w;
    // Estimate blocker distance from four central samples. Clip clear sky and very
    // distant casters before interpolation so one gap cannot sharpen a whole edge.
    let gaps=clamp(vec4f(row1.yz,row2.yz),vec4f(0.),vec4f(10.));
    let gap=mix(mix(gaps.x,gaps.y,f.x),mix(gaps.z,gaps.w,f.x),f.y);
    let width=1.25+.75*smoothstep(.14,5.,gap);
    let wx=sunWeights(f.x,width);
    let wy=sunWeights(f.y,width);
    let dark=vec4f(dot(wx,smoothstep(vec4f(.028),vec4f(.114),row0)),
                   dot(wx,smoothstep(vec4f(.028),vec4f(.114),row1)),
                   dot(wx,smoothstep(vec4f(.028),vec4f(.114),row2)),
                   dot(wx,smoothstep(vec4f(.028),vec4f(.114),row3)));
    return 1.-dot(wy,dark);
}

// The far shadow map covers several metres in one texel. Compare the
// four depths on the receiver's plane, including the render target's Y axis.
// Shading normals vary with the material and cannot estimate this slope.
fn receiverSlope(plane:vec3f)->vec2f {
    let sun=normalize(scene.landscapeSun.xyz);
    let right=normalize(cross(vec3f(0.,1.,0.),sun));
    let up=cross(sun,right);
    let denominator=dot(plane,sun);
    let gradient=vec2f(dot(plane,right),dot(plane,up)*scene.passInfo.y);
    // Fade to the existing bias at grazing incidence, where projecting
    // one texel along the receiver could cross an entire ridge.
    return gradient*(denominator/max(.18*.18,denominator*denominator));
}

fn terrainVisibility(p:vec3f,n:vec3f,plane:vec3f)->f32 {
    if(scene.debugLight.z<.5 || scene.sunRadiance.x==0.){return 1.;}
    let q=lightPosition(p+n*.015);
    let outer=distantPosition(p+n*.20);
    let midExtent=max(max(abs(outer.x),abs(outer.y)),abs(outer.z-.5)*2.);
    let valley=valleyPosition(p+n*1.2);
    let gradient=receiverSlope(plane);
    var mountain=1.;
    if((midExtent>.75 || outer.z<.01 || outer.z>.99) && all(abs(valley.xy)<vec2f(.998))){
        let resolution=vec2f(textureDimensions(basin,0));let coord=nativeUv(valley.xy)*resolution-.5;let base=floor(coord);let f=fract(coord);
        let slope=gradient*(21000./34000.)/resolution;
        var weighted=0.;
        for(var i=0;i<4;i++){let corner=vec2f(fract(f32(i)*.5)*2.,floor(f32(i)*.5));let weight=mix(1.-f,f,corner);
            let terrainDepth=textureSampleLevel(basin,basinSampler,(base+corner+.5)/resolution,0.).rg;
            let receiver=valley.z+dot(corner-f,slope);
            weighted+=weight.x*weight.y*smoothstep(receiver-.00025,receiver-.00008,terrainDepth.x+terrainDepth.y/255.);
        }
        mountain=weighted;
    }
    var distant=mountain;
    let extent=localExtent(q);
    if (extent>.82 && all(abs(outer.xy)<vec2f(.996)) && outer.z>0. && outer.z<1.) {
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
            let receiver=outer.z+dot(corner-f,gradient)*(760./(2048.*1300.));
            lit+=weight.x*weight.y*smoothstep(receiver-.00075,receiver-.00023,depth.x+depth.y/255.);
        }
        distant=mix(lit,mountain,smoothstep(.76,.99,midExtent));
    }
    if (extent>.993 || q.z<0. || q.z>1.) { return distant; }
    let uv=nativeUv(q.xy);
    return mix(softShadow(uv,q.z,gradient*(46./2048.)),distant,smoothstep(.85,.99,extent));
}

fn terrainShadow(p:vec3f,n:vec3f)->f32 {return terrainVisibility(p,n,vec3f(0.));}
fn shadowAt(p:vec3f,n:vec3f)->f32 {return terrainShadow(p,n)*cloudLight(p);}

// Transform a material-space height gradient through the actual surface UV frame.
fn bump(n:vec3f, px:vec3f, py:vec3f, uvx:vec2f, uvy:vec2f, slope:vec2f)->vec3f {
    let bx=cross(py,n);
    let by=cross(n,px);
    let tangent=bx*uvx.x+by*uvy.x;
    let bitangent=bx*uvx.y+by*uvy.y;
    // Both derivatives halve when the pixel size halves. Their squared
    // product scales as the fourth power of distance and inverse resolution.
    let scale=inverseSqrt(max(1e-23,max(dot(tangent,tangent),dot(bitangent,bitangent))));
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
    if(localExtent(close)<.96){
        let d=textureSampleLevel(shadows,shadowSampler,nativeUv(close.xy),0.).rg;
        return cloud*smoothstep(close.z-.35/LOCAL_SUN_DEPTH,close.z,d.r+d.g/255.);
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
fn mistColumn(uv:vec2f,local:bool)->vec4f {
    let habitat=textureSampleLevel(cedar,woodSampler,uv,0.);
    let water=select(habitat.a,habitat.b,local);
    if(water<=0.){return vec4f(0.);}
    let p=(uv-.5)*select(12000.,1024.,local);
    let wind=vec2f(dot(p,vec2f(.93,.37)),dot(p,vec2f(-.37,.93)))-vec2f(.65,.045)*scene.eyeTime.w;
    let bend=valueNoise(wind/vec2f(570.,320.));
    let folds=valueNoise(wind/vec2f(440.,124.)+vec2f(bend,1.9*bend));
    let lee=select(habitat.g,habitat.r,local);
    let valley=smoothstep(valleyStart,365.,length(p))*lee;
    // The diluted banks hang in the lee of distant spurs. Their long
    // sightlines need much less moisture per metre than fresh evaporation.
    let gust=valueNoise(wind/vec2f(248.,97.)-vec2f(1.4*bend,1.26*folds));
    let broad=valley*smoothstep(.32,.81,.67*folds+.33*gust);
    let lift=smoothstep(.27,.74,.77*gust+.23*folds);
    var density=broad*vec2f(.076-.05*lift,.125+.18*lift);
    if(local){
        let curl=valueNoise(wind/vec2f(106.,61.));
        let roll=valueNoise(wind/vec2f(40.,24.)+vec2f(.95*curl,1.8*folds));
        let warped=wind+vec2f(29.*folds+14.*roll,27.*curl+5.*roll);
        let threads=valueNoise(warped/vec2f(45.,14.));
        let tufts=valueNoise(warped/vec2f(18.,9.)-vec2f(.023,-.011)*scene.eyeTime.w);
        let across=abs(inletOffset(p)-inletBend*(2.*curl-1.));
        let reach=smoothstep(-171.,-83.,p.y)*(1.-smoothstep(82.,183.,p.y));
        let supply=water*reach*(1.-smoothstep(5.,inletWidth,across));
        let strands=smoothstep(.44,.75,.53*threads+.47*tufts);
        let rise=smoothstep(.34,.76,.68*roll+.32*tufts);
        density+=supply*strands*vec2f(.84-.75*rise,.085+.77*rise);
    }
    // Store illuminated density before chart filtering. A hole in the
    // mist is transparent and cannot darken a neighbouring column.
    let sun=vec2f(airSun(vec3f(p.x,.95,p.y)),airSun(vec3f(p.x,3.8,p.y)));
    return vec4f(density,density*sun);
}

// The volume slices are perpendicular to sunlight. A shadow behind a branch
// stays in the same texel in successive slices, including at a grazing sun angle.
fn woodlandCell(q:vec3f,page:f32)->vec2f {
    let layer=clamp(q.z*.5+.5,0.,1.)*15.;let lo=floor(layer);let hi=min(lo+1.,15.);
    let uv=(clamp(.5+.5*q.xy,vec2f(0.),vec2f(1.))*95.+.5)/96.;
    let a=(vec2f(lo%8.+page*8.,4.+floor(lo/8.))+uv)/vec2f(16.,6.);
    let b=(vec2f(hi%8.+page*8.,4.+floor(hi/8.))+uv)/vec2f(16.,6.);
    return mix(textureSampleLevel(canopy,canopySampler,a,0.).rg,
               textureSampleLevel(canopy,canopySampler,b,0.).rg,fract(layer));
}
fn woodlandColumn(eye:vec3f,ray:vec3f,range:f32,center:vec3f,page:f32)->vec4f {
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
        let stop=min(next,end);let medium=woodlandCell(origin+direction*((t+stop)*.5),page);
        let tau=.011*medium.x*(stop-t);let alpha=1.-exp(-tau);
        let visible=clamp(medium.y/max(.001,medium.x),0.,1.);
        light+=through*alpha*(fill+beam*visible*smoothstep(.02,.52,visible));
        through*=1.-alpha;t=stop;if(t>=end){break;}next+=interval;
    }
    return vec4f(light,through);
}
fn woodlandAir(eye:vec3f,ray:vec3f,range:f32)->vec4f {
    if(scene.debugLight.z<.5){return vec4f(0.,0.,0.,1.);}
    let center=vec3f(scene.localMaps.x,scene.surveyHeights.z+10.,scene.localMaps.y);
    let history=scene.previousCanopy;
    let current=woodlandColumn(eye,ray,range,center,scene.canopyPage);
    if(history.w<=0.){return current;}
    let previous=history.xyz+vec3f(0.,10.,0.);
    return mix(current,woodlandColumn(eye,ray,range,previous,1.-scene.canopyPage),history.w);
}
// Separate the thin valley atmosphere from bounded, shadowed forest air.
fn integrateAir(eye:vec3f,end:vec3f)->vec4f{
    if(scene.debugLight.w<.5){return vec4f(0.,0.,0.,1.);}
    let delta=end-eye;let range=length(delta);
    let ray=delta/max(.001,range);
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
    // Select float constants before conversion. Our ES 3.00 target lacks integer mix.
    let steps=min(i32(select(10.,18.,distance>5100.)),2+i32(ceil(distance/90.)));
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
// Keep the first eleven logarithmic slices for each eye. The final interval
// extends from slice 10 to the cloud range, resolving air behind the basin.
// Gutters wrap azimuth. The elevation grid favours shallow rays near the horizon.
const AIR_RANGE=4703.;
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
fn columnAt(p:vec2f,atlasSize:vec2f)->vec4f {
    let extent=max(abs(p.x),abs(p.y));
    if(extent>=6000.){return vec4f(0.);}
    var inlet=vec4f(0.);
    if(extent<508.){
        let uv=vec2f(256.,256.)+clamp((.5+p/1024.)*256.,vec2f(.5),vec2f(255.5));
        inlet=textureSampleLevel(brdfMap,brdfSampler,uv/atlasSize,0.);
        if(extent<=420.){return inlet;}
    }
    let uv=vec2f(512.,256.)+clamp((.5+p/12000.)*256.,vec2f(.5),vec2f(255.5));
    let basin=textureSampleLevel(brdfMap,brdfSampler,uv/atlasSize,0.);
    return mix(inlet,basin,smoothstep(420.,508.,extent));
}

// Integrate both vertical profiles analytically between the heights at the
// ends of a ray interval. A steep ray can cross a whole layer in one step.
fn mistProfile(y0:f32,y1:f32)->vec2f {
    let top=vec2f(3.4,12.);
    let a=max(vec2f(0.),1.-y0/top);let b=max(vec2f(0.),1.-y1/top);
    let fraction=clamp((top-min(y0,y1))/max(.00001,abs(y1-y0)),vec2f(0.),vec2f(1.));
    let low=(a*a+a*b+b*b)/3.;
    // Moisture lifted out of the surface layer peaks one third of the
    // way up and falls to zero at both ends. Keep the column integral
    // unchanged by using 4*u*(1-u)^2 instead of (1-u)^2.
    let high=max(0.,4.*low.y-(a.y+b.y)*(a.y*a.y+b.y*b.y));
    return fraction*vec2f(low.x,high);
}

// The central disk outside the winding inlet is clear, including the atlas filter radius.
const mistInner=valleyStart-6.;
const mistWidth=inletWidth+inletBend+6.;
// Return transmittance and the density-weighted share receiving direct light.
fn lakeMist(eye:vec3f,ray:vec3f,range:f32)->vec2f {
    let xz=select(vec2f(.0000001),ray.xz,abs(ray.xz)>vec2f(.0000001));
    let lo=(-6000.-eye.xz)/xz;let hi=(6000.-eye.xz)/xz;
    let near=min(lo,hi);let far=max(lo,hi);
    var entry=max(0.,max(near.x,near.y));var exit=min(range,min(far.x,far.y));
    if(abs(ray.y)>.000001){
        let water=-eye.y/ray.y;let ceiling=(12.-eye.y)/ray.y;
        entry=max(entry,min(water,ceiling));exit=min(exit,max(water,ceiling));
    }else if(eye.y<0. || eye.y>=12.){return vec2f(1.,0.);}
    if(exit<=entry){return vec2f(1.,0.);}
    let size=airAtlasSize();
    let start=eye+entry*ray;
    let reach=exit-entry;
    var travel=0.;var depth=vec2f(0.);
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
        if(travel>=reach){return vec2f(1.,0.);}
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
        let density=columnAt(p.xz,size);
        let profile=vec2f(.032,.008)*mistProfile(y0,y1);
        depth+=step*vec2f(dot(density.xy,profile),dot(density.zw,profile));
        travel+=step;
        if(travel>=reach || depth.x>6.){break;}
    }
    return vec2f(exp(-depth.x),depth.y/max(.0001,depth.x));
}
fn mappedAir(end:vec3f)->vec4f {
    if(scene.debugLight.w<.5){return vec4f(0.,0.,0.,1.);}
    let delta=end-eyePosition();let distance=max(.001,length(delta));let ray=delta/distance;
    let pitch=asin(clamp(ray.y,-1.,1.))*(2./3.141593);
    let st=vec2f(airAzimuth(ray.xz),.5+.5*sign(pitch)*sqrt(abs(pitch)));
    let far=clamp((distance-AIR_RANGE)/(CLOUD_RANGE-AIR_RANGE),0.,1.);
    let slice=min(10.,log2(1.+.5*distance)/1.12)+far;let i=floor(slice);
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
    let bank=lakeMist(eye,ray,distance);
    let through=bank.x;
    if(through==1.){return air;}
    let mu=max(0.,dot(ray,sunlight()));
    let mistLight=vec3f(.25,.30,.36)*scene.exterior.rgb+scene.sunRadiance.rgb*bank.y*(.043+.152*pow(mu,6.));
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
// The two light bakes share the same direct-sun phase as the sky.
// Interpolate irradiance and radiance after decoding their square roots.
fn dayFraction()->f32 {
    let day=1.-scene.exterior.w;
    return day*day*day;
}

@fragment fn airFragment(v:AirPixel)->@location(0) vec4f {
    let pixel=v.uv*vec2f(1024.,512.);
    // The directional slices end at row 192. Copy the lighting charts
    // at native resolution to keep the main and building shaders
    // below 16 fragment samplers on ANGLE / D3D11.
    if(pixel.y>=192. && pixel.y<240. && pixel.x<480.){
        let row=select(192.,144.,scene.sunDirection.w>.25);
        let uv=(pixel-vec2f(0.,row))/vec2f(480.,144.);
        let day=dayFraction();
        if(day>=1.){return textureSampleLevel(bark,barkSampler,uv,0.);}
        let night=textureSampleLevel(bark,barkSampler,(pixel-vec2f(0.,96.))/vec2f(480.,144.),0.);
        if(day<=0.){return night;}
        let sun=textureSampleLevel(bark,barkSampler,uv,0.);
        return sqrt(mix(night*night,sun*sun,day));
    }
    // The porch depth chart occupies the 480 x 64 gap above the BRDF tile.
    if(pixel.y>=192. && pixel.y<256. && pixel.x>=544.){
        return textureSampleLevel(needles,leafSampler,(pixel-vec2f(544.,192.))/vec2f(480.,64.),0.);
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
        return mistColumn(uv,pixel.x<512.);
    }
    let size=select(vec2f(128.,64.),vec2f(64.,32.),scene.surfaceRelief.y<0.);
    if(pixel.y>=3.*size.y || pixel.x>=8.*size.x){return vec4f(0.);}
    let tile=floor(pixel/size);let layer=tile.y*8.+tile.x;
    let st=pixel-tile*size;
    let horizontal=airHorizontal((st.x-1.5)/(size.x-2.));
    let t=2.*(st.y-.5)/(size.y-1.)-1.;let phi=t*abs(t)*1.570796;
    let ray=vec3f(horizontal.x*cos(phi),sin(phi),horizontal.y*cos(phi));
    let eye=vec3f(scene.eyeTime.x,select(scene.eyeTime.y,-scene.eyeTime.y,layer>=12.),scene.eyeTime.z);
    let range=select(2.*(exp2(1.12*(layer%12.))-1.),CLOUD_RANGE,layer%12.>10.);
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
// Trace the refracted sun from the bed to the air-water interface.
// Extending the low winter sun straight through a bank projects thin,
// fixed bands of light onto the bottom of a shaded reach.
fn bedSunlight(p:vec3f)->f32 {
    let column=sunColumn(p);
    let entry=vec3f(column.x,0.,column.y);
    return shadowAt(select(p,entry,p.y<0.),vec3f(0.,1.,0.));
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
fn probeExposure()->vec3f {
    return select(vec3f(.85,.83,.80),vec3f(.91),scene.sunDirection.w>.25)*scene.exterior.rgb;
}
fn skyIrradiance(n:vec3f)->vec3f {
    let sky=skyUv(n)*vec2f(32.,16.);
    let at=vec2f(481.+sky.x,192.+clamp(sky.y,.5,15.5))/airAtlasSize();
    return probeExposure()*textureSampleLevel(brdfMap,brdfSampler,at,0.).rgb;
}
fn indirect(n:vec3f,view:vec3f,albedo:vec3f,metallic:f32,rough:f32,diffuseShare:f32)->vec3f {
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
        diffuse=skyIrradiance(n);
        spec=probeExposure()*textureSampleLevel(specularMap,specularSampler,skyUv(reflected),rough*scene.sunRadiance.w).rgb;
        let uv=(vec2f(0.,256.)+clamp(vec2f(ndv,rough)*256.,vec2f(.5),vec2f(255.5)))/airAtlasSize();
        brdf=textureSampleLevel(brdfMap,brdfSampler,uv,0.).rg;
    }
    let surface=pbrEnvironmentContribution(ndv,albedo,metallic,diffuse,spec,brdf);
    return mix(surface,albedo*diffuse,diffuseShare);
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
    if(mu<.60){return vec3f(0.);}
    let r2=max(0.,2.-2.*mu);
    // A soft outer halo from the diffuser dies out just inside the shadow chart.
    let spill=(1.-smoothstep(.46,.8,r2))*(.28*exp(-6.2*r2)+.068*exp(-2.6*r2));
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
        let near=localExtent(q)<.98;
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
            let sampleUv=.5+(uv-.5)*PROBE_SPAN+offset*radius/OVERHEAD_WIDTH;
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
fn probeLayer(uv:vec2f,layer:f32,up:f32,page:f32)->vec4f {
    let tile=vec2f(layer%4.+8.*page,floor(layer*.25));
    let at=(tile+(uv*95.+.5)/96.)/vec2f(16.,6.);
    let top=textureSampleLevel(canopy,canopySampler,at,0.);
    let base=textureSampleLevel(canopy,canopySampler,at+vec2f(.25,0.),0.);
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
fn canopyLight(q:vec3f,up:f32,standSky:f32,page:f32)->vec4f {
    let open=vec4f(0.,0.,0.,standSky);
    let edge=max(abs(q.x),abs(q.y));
    if(edge>=.97 || q.z<=0. || q.z>=1.){return open;}
    let height=q.z*15.;let uv=nativeUv(q.xy/PROBE_SPAN);
    let probe=mix(probeLayer(uv,floor(height),up,page),probeLayer(uv,ceil(height),up,page),fract(height));
    let local=(1.-smoothstep(.76,.97,edge))*smoothstep(0.,.06,q.z)*(1.-smoothstep(.96,1.,q.z));
    let localSky=1.-(1.-probe.a)*scene.debugLight.z*local;
    return vec4f(probe.rgb*probe.rgb*scene.atmosphere.y*local,min(standSky,localSky));
}
// The sky influences surfaces on both sides of a survey edge. Evaluate
// both maps at the same world position, blending decoded irradiance.
fn localIrradiance(p:vec3f,n:vec3f,cover:f32)->vec4f {
    let standSky=1.-.86*cover*scene.surveyHeights.w*scene.debugLight.z;
    if(scene.debugLight.z<.5 && scene.atmosphere.y<.5){return vec4f(0.,0.,0.,standSky);}
    let at=p+n*.08;let up=.5+.5*n.y;
    let page=scene.canopyPage;
    let history=scene.previousCanopy;
    let latest=canopyLight(skyPosition(at),up,standSky,page);
    if(history.w<=0.){return latest;}
    let q=overheadPosition(at,history.xyz);
    return mix(latest,canopyLight(q,up,standSky,1.-page),history.w);
}
// The close and local tiles share a snapped world-space center. Distance
// to the point on the water plane gives every depth tap at this XZ the same
// blend. The close tile can stay empty when the eye is high above the lake.
fn localBed(chart:texture_2d<f32>,tap:sampler,p:vec3f,q:vec2f)->vec4f {
    let delta=p.xz-scene.eyeTime.xz;
    let d2=dot(delta,delta)+scene.eyeTime.y*scene.eyeTime.y;
    let uv=nativeUv(q)*vec2f(.5,1.);
    let detail=nativeUv(q*BED_DETAIL_SCALE)*vec2f(.5,1.)+vec2f(.5,0.);
    let end=BED_DETAIL_RANGE*BED_DETAIL_RANGE;
    let start=3.75*3.75;
    let local=textureSampleLevel(chart,tap,uv,0.);
    if(d2>=end){return local;}
    return mix(textureSampleLevel(chart,tap,detail,0.),local,smoothstep(start,end,d2));
}
// The local and basin surveys overlap. A one-metre dry margin follows run-up above still water.
fn submerged(p:vec3f)->vec4f {
    if(scene.debugLake.w<.5){return vec4f(.15,.18,.17,1.);}
    let q=(p.xz-scene.localMaps.zw)/LOCAL_BED_RADIUS;
    let extent=max(abs(q.x),abs(q.y));
    if(extent<=.85){return localBed(canopy,canopySampler,p,q);}
    let farQ=(p.xz-scene.basinBedCenter.xy)/BASIN_BED_RADIUS;
    let edge=max(abs(farQ.x),abs(farQ.y));
    let basin=textureSampleLevel(floorMap,floorSampler,nativeUv(farQ),0.);
    let wide=mix(basin,vec4f(.15,.18,.17,1.),smoothstep(.92,.998,edge));
    if(extent>=1.){return wide;}
    // The outer overlap is at least 45 m from the survey center. The
    // close tile has already faded out there, even on a deferred redraw.
    let local=textureSampleLevel(canopy,canopySampler,nativeUv(q)*vec2f(.5,1.),0.);
    return mix(local,wide,smoothstep(.85,.998,extent));
}
fn bedDepth(p:vec3f)->f32 {return submerged(p).a*17.-1.;}

// The mesh tapers from 113 mm at the foot to 99 mm at the crown.
// The eight radii at lake level range from 101.3 to 103.0 mm.
fn pileRadius(height:f32)->f32 {
    return clamp(.1021-.0035*height,.099,.113);
}

// Positive inside the hull. Squared width makes the lateral profile
// nearly parabolic. Extend the profile below the keel for grazing rays.
fn hullSection(p:vec3f)->f32 {
    let t=clamp(.5+p.z/5.05,0.,1.);
    let w=hullWidth(p.y,t,0.);
    return w*w-p.x*p.x+.35*min(0.,p.y-keelHeight(t));
}

fn raySpan(o:vec3f,d:vec3f,low:vec3f,high:vec3f,limit:f32)->vec2f {
    let inv=1./select(d,vec3f(.000001),abs(d)<vec3f(.000001));
    let a=(low-o)*inv;let b=(high-o)*inv;
    let near=min(a,b);let far=max(a,b);
    return vec2f(max(0.,max(near.x,max(near.y,near.z))),min(limit,min(far.x,min(far.y,far.z))));
}

// Clip to the moving hull first. Fit three short quadratics along the
// clipped ray so even a tangent between two outside samples can return.
fn keelHit(origin:vec3f,dir:vec3f,limit:f32)->vec2f {
    let slope=.11/5.05;
    let o=vec3f(origin.x-slope*origin.z,origin.yz);
    let d=vec3f(dir.x-slope*dir.z,dir.yz);
    let span=raySpan(o,d,-vec3f(.54,.17,2.525),vec3f(.54,.72,2.525),limit);
    if(span.x>=span.y){return vec2f(limit,0.);}
    let dt=(span.y-span.x)/6.;
    var t=span.x;
    var start=hullSection(o+d*t);
    var hit=limit;
    var chord=0.;
    for(var i=0;i<3;i++){
        let mid=hullSection(o+d*(t+dt));
        let end=hullSection(o+d*(t+2.*dt));
        let bend=mid-.5*(start+end);
        let rise=mid-start+bend;
        let disc=rise*rise+4.*bend*start;
        // Smaller root of start + rise*u - bend*u*u, u in [0,2].
        let denom=rise+sqrt(max(0.,disc));
        if(start>=0. || (disc>=0. && denom> -start)){
            hit=min(hit,t+dt*clamp(-2.*start/max(.000001,denom),0.,2.));
            let u=clamp(.5*rise/max(.000001,bend),0.,2.);
            chord=max(chord,max(end,start+u*(rise-bend*u)));
            // A hit just before an interval boundary can continue deep
            // into the next interval. Only stop at full coverage.
            if(chord>=.00048){break;}
        }
        start=end;
        t+=2.*dt;
    }
    return vec2f(hit,smoothstep(0.,.00048,chord));
}

// Resolve the submerged part of the blade in the same moving frame as
// the visible paddle. The narrow shaft opens into a crowned, rounded tip.
fn bladeHit(origin:vec3f,ray:vec3f,limit:f32)->vec4f {
    let basis=transpose(mat3x3f(paddleRotation(vec3f(1.,0.,0.)),paddleRotation(vec3f(0.,1.,0.)),
                                 paddleRotation(vec3f(0.,0.,1.))));
    let o=basis*(origin-scene.paddleGrip.xyz);
    let d=basis*ray;
    let span=raySpan(o,d,vec3f(-.122,-1.73,-.019),vec3f(.122,-.40,.019),limit);
    if(span.x>=span.y){return vec4f(0.);}
    let plane=d.xz*vec2f(1.,81.);
    let t=clamp(-dot(o.xz,plane)/max(.000001,dot(d.xz,plane)),span.x,span.y);
    let p=o+t*d;
    let u=clamp((-p.y-1.18)/.55,0.,1.);
    let neck=max(0.,1.-u/.69);let tip=max(0.,(u-.69)/.31);
    let w=(.121-.103*neck*neck)*sqrt(max(.0001,1.-tip*tip*tip));
    let q=p.xz/vec2f(w,.018-.013*u);
    let cover=1.-smoothstep(.82,1.07,dot(q,q));
    return vec4f(t,cover,abs(p.x),u);
}

// A height map alone cannot represent the underside of a boat or a
// vertical timber pile. Intersect their submerged volumes in both the
// transmitted ray and the internally reflected ray. All distances are
// along the ray from the actual wave, not the still water plane.
fn submergedTimber(p:vec3f,ray:vec3f,limit:f32,background:vec3f,scatter:vec3f)->vec3f {
    let timber=scene.basinBedCenter.z>.5 && distance(p.xz,PIER.xy+.5*PIER.zw)<18.;
    let boat=scene.crew.y>.5 && distance(p.xz,scene.boatPose.xy)<8.;
    if(!timber && !boat){return background;}
    var travel=limit;
    var opaque=0.;
    var color=vec3f(0.);
    if(timber){
        let inv=1./max(.00001,dot(ray.xz,ray.xz));
        let pitch=(PIER.w-.36)/3.;
        var side=vec2f(0.);
        var pile=0.;
        for(var i=0;i<8;i++){
            // Each adjacent pair shares a station. Shifting also avoids the ES signed division helper.
            let post=PIER.xy+vec2f(select(.15,PIER.z-.15,(i&1)==1),.18+f32(i>>1u)*pitch);
            let delta=post-p.xz;
            let along=dot(delta,ray.xz)*inv;
            let toAxis=delta-along*ray.xz;
            let radius=pileRadius(p.y+clamp(along,0.,travel)*ray.y);
            let chord=radius*radius-dot(toAxis,toAxis);
            if(chord>0.){
                let halfChord=sqrt(chord*inv);
                // A wave can start just inside a tapered post. Keep its
                // near hit while the far side is still in front of the ray.
                let hit=max(0.,along-halfChord);
                if(along+halfChord>0. && hit<travel){
                    travel=hit;
                    opaque=smoothstep(0.,.0017,chord);
                    side=(hit*ray.xz-delta)/radius;
                    pile=f32(i);
                }
            }
        }
        if(opaque>0.){
            let y=p.y+travel*ray.y;
            // The same phase, grain pitch and wrap as the authored piles.
            let phase=.054+.281*fract(pile*.381966);
            let arc=fract(atan2(-side.x,-side.y)*.159154943);
            let uv=vec2f(fract(.31*y+phase),.048+3.*pile+2.+.904*arc);
            let tint=vec3f(.757,.671,.58);
            let chart=timberChart(uv,15.);
            let lod=clamp(log2(max(1.,1.85*distance(scene.eyeTime.xyz,p)+3.6*travel)),0.,5.);
            let grain=textureSampleLevel(irradianceMap,irradianceSampler,chart,lod).rgb;
            color=linear(timberColor(grain,15.,tint)*vec3f(.82,.87,.80))*(.47+.33*max(0.,dot(side,sunlight().xz)));
        }
    }
    if(boat){
        let origin=hullPoint(p);
        let direction=hullPoint(p+ray)-origin;
        let hit=keelHit(origin,direction,travel);
        if(hit.y>0.){
            travel=hit.x;
            opaque=hit.y;
            let q=origin+direction*travel;
            let side=abs(q.x-q.z*(.11/5.05));
            let brass=smoothstep(1.924,1.94,abs(q.z))*(1.-smoothstep(.008,.017,side));
            let paint=linear(vec3f(.31,.083,.069));
            color=mix(paint,vec3f(.27,.154,.058),brass)*(.42+.51*smoothstep(-.17,.12,q.y));
        }
        if(scene.crew.x>.5){
            let blade=bladeHit(origin,direction,travel);
            if(blade.y>0.){
                travel=blade.x;
                opaque=blade.y;
                let walnut=1.-smoothstep(.002,.005,min(abs(blade.z-.024),abs(blade.z-.0675)));
                color=mix(vec3f(.142,.066,.024),vec3f(.045,.015,.008),walnut)*(.90-.39*blade.w);
            }
        }
    }
    if(opaque<=0.){return background;}
    let radiance=mix(scatter,color*scene.exterior.rgb,exp(-travel*vec3f(.39,.17,.146)));
    // The narrow projected footprint of a post is scattered into its
    // surroundings well before a broad patch of the bed loses contrast.
    return mix(background,radiance,opaque*exp(-.44*travel));
}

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

fn waveDepth(p:vec2f)->f32 {
    return -shoreLevel(textureSampleLevel(stoneColor,rockSampler,(p+512.5)/1024.,0.).ba);
}
fn rampRate(lo:f32,hi:f32,v:f32)->f32 {
    let u=clamp((v-lo)/(hi-lo),0.,1.);
    return 6.*u*(1.-u)/(hi-lo);
}
// Match LakeWaves.height, with the gradient of the steep face for lighting.
// Carry the incoming phase as sine/cosine so interpolation cannot wrap.
fn bankSurface(p:vec2f,t:f32,spacing:f32,wind:WindSurface)->BankSurface {
    var result:BankSurface;
    result.wind=wind;
    result.breaker.x=12.;
    if(spacing>=2.2 || wind.surf.w>=1. || wind.current>=1.){return result;}
    let bank=bankContour(p);
    let d=bank.x;
    result.breaker.x=d;
    if(d>=8. || d<=-2.){return result;}
    let shelter=.32+.68*smoothstep(9.,625.,dot(p,p));
    let share=(1.-wind.current)*(1.-wind.surf.w)*(1.-smoothstep(.49,2.2,spacing));
    let beach=smoothstep(-2.,-.45,d)*(1.-smoothstep(3.3,8.,d));
    let beachSlope=bank.yz*(rampRate(-2.,-.45,d)-rampRate(3.3,8.,d));
    let shelterSlope=1.36*rampRate(9.,625.,dot(p,p))*p;
    // The incoming packet feels the bed only in water shallower than about half
    // a wavelength. Across steep banks a distance along the surface is insufficient.
    let depth=waveDepth(p);
    if(depth>=3.70){return result;}
    let shoal=1.-smoothstep(1.72,3.70,depth);
    var shoalSlope=vec2f(0.);
    if(depth>1.72){
        // Centre the slope on this point so the normal varies continuously
        // across survey cells, even off an abrupt shelf.
        let dx=vec2f(.5,0.);
        let grade=vec2f(waveDepth(p+dx)-waveDepth(p-dx),waveDepth(p+dx.yx)-waveDepth(p-dx.yx));
        shoalSlope=-rampRate(1.72,3.70,depth)*grade;
    }
    let gain=share*beach*shelter*shoal;
    let gainSlope=share*((beachSlope*shelter+beach*shelterSlope)*shoal+beach*shelter*shoalSlope);
    let lobes=vec2f(dot(p,vec2f(.36,.42))-.69*t,dot(p,vec2f(.87,-.58))+.73*t);
    let exposure=.52+.48*smoothstep(-.86,.72,-dot(bank.yz,vec2f(.62,.78)));
    let drift=vec2f(-.041,-.052);
    let lateral=vec2f(.065,-.039);
    let incident=vec2f(-.184,-.232);
    let setWave=wavePacket(.213*t+dot(p,drift));
    let crossing=wavePacket(.137*t+dot(p,lateral));
    let incoming=1.93*t+dot(p,incident)+1.19*setWave.x+.78*crossing.y;
    let phase=incoming+.91*d+.42*atan(.92*d)+dot(sin(lobes),vec2f(.58,.22));
    let s=sin(phase);let c=cos(phase);
    let front=phase+.42*s-.24*(1.-c);
    let lip=.5+.5*cos(front);
    let packet=dot(p,vec2f(.26,-.38))+.91*t;
    let group=.716+.197*cos(packet)+.152*setWave.y;
    let small=dot(p,vec2f(2.81,3.73))+2.46*t;
    let chop=(1.-smoothstep(.34,.75,spacing))*.053;
    let scale=.287+.113*smoothstep(.05,1.7,d)+chop*sin(small);
    let amp=group*scale;
    let back=1.7*d-incoming-.23*t;
    let h=.106*c-.069+amp*lip*lip*lip*lip+.03*sin(back);
    let rise=-.106*s-2.*amp*lip*lip*lip*sin(front)*(1.+.42*c-.24*s);
    let direction=incident+1.19*setWave.z*drift+.78*crossing.w*lateral;
    let dp=direction+bank.yz*(.91+.3864/(1.+.8464*d*d))+vec2f(.2088,.2436)*cos(lobes.x)
            +vec2f(.1914,-.1276)*cos(lobes.y);
    let lip4=lip*lip*lip*lip;
    let chopGrad=lip4*group*chop*cos(small);
    let packetGrad=-lip4*scale*.197*sin(packet);
    let energy=lip4*scale*.152*setWave.w;
    let ledge=lip4*group*.113*rampRate(.05,1.7,d)*bank.yz;
    let slope=ledge+rise*dp+.03*cos(back)*(1.7*bank.yz-direction)
            +chopGrad*vec2f(2.81,3.73)+packetGrad*vec2f(.26,-.38)+energy*drift;
    let rate=1.93+1.19*.213*setWave.z+.78*.137*crossing.w;
    let speed=rate+dot(cos(lobes),vec2f(-.4002,.1606));
    let velocity=speed*rise-.03*(rate+.23)*cos(back)+chopGrad*2.46+packetGrad*.91+energy*.213;
    let residual=exposure*h-.45*wind.height;
    result.wind.height+=gain*residual;
    result.wind.slope+=gain*(exposure*slope-.45*wind.slope)+gainSlope*residual;
    result.wind.velocity+=gain*(exposure*velocity-.45*wind.velocity);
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
// Near the boat the meniscus can turn the reflection back into the
// paint before the first depth sample. Use the surface where it was
// captured and shaded enamel when the point falls outside the mirror.
fn sideReflection(p:vec3f,ray:vec3f)->vec4f {
    let local=hullPoint(p);
    let hit=keelHit(local,hullPoint(p+ray)-local,.42);
    if(hit.y<=0.){return vec4f(0.);}
    let eye=vec3f(scene.captureX.w,scene.captureY.w,scene.captureW.w);
    let d=p+ray*hit.x-eye;
    let w=max(.001,dot(scene.captureW.xyz,d));
    let screen=nativeUv(vec2f(dot(scene.captureX.xyz,d),dot(scene.captureY.xyz,d))/w);
    let pixel=1./vec2f(textureDimensions(reflection,0));
    let extent=max(pixel,round(scene.crew.w/pixel)*pixel);
    let uv=clamp(screen*extent,.5*pixel,extent-.5*pixel);
    let sample=textureSampleLevel(reflection,lakeSampler,uv,0.);
    let range=sample.a*sample.a*32768.;
    let edge=min(min(screen.x,screen.y),min(1.-screen.x,1.-screen.y));
    let valid=(1.-smoothstep(.025,.096,abs(range-length(d))))*smoothstep(0.,.008,edge);
    let paint=linear(vec3f(.31,.083,.069))*scene.exterior.rgb*.66;
    return vec4f(mix(paint,sample.rgb,valid),hit.y*(1.-smoothstep(.18,.42,hit.x)));
}

// The depth march uses point samples. Filtering a silhouette there
// invents a surface between the far bank and the sky. Here, blur the
// colour in a separate step and weight only plausible depths.
fn mirrorSample(uv:vec2f,lo:vec2f,hi:vec2f,minimum:f32,terrain:f32)->vec4f {
    let tap=textureSampleLevel(reflection,lakeSampler,clamp(uv,lo,hi),0.);
    let sky=smoothstep(.9974,.9999,tap.a);
    let trust=mix(sky,smoothstep(minimum-.0025,minimum,tap.a),terrain);
    return vec4f(tap.rgb*trust,trust);
}
// Intersect the perturbed ray with the reflected depth survey. Rays
// outside the mirror or behind the eye can still see the sky panorama.
fn mirrorRay(p:vec3f, ray:vec3f, footprint:f32, slopeVariance:f32)->vec3f {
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
    let originSquared=dot(offset,offset);let twiceProjection=2.*dot(offset,ray);
    // The mirror eye can be underneath a sloping beach. Reject foreground
    // hits between it and this wave, allowing for half-float depth rounding.
    let origin=sqrt(originSquared);
    let minRange=origin-max(.018,.002*origin);
    var left=0.;var right=.23;var found=false;var visible=true;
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
        let depth=textureLoad(reflection,vec2i(clamp(uv*extent,lo,hi)*size),0).a;
        let radial=depth*depth*32768.;
        let behind=depth<.999 && originSquared+right*(twiceProjection+right)>radial*radial;
        if(visible && radial>=minRange && behind){found=true;break;}
        // Only a front-to-back crossing is a hit. Emerging from behind a
        // submerged lip of sand must not paint it across the reflected sky.
        visible=!behind;
        left=right;right=right*growth+.20;
    }
    var screen=vec2f(0.);
    if(found){
        for(var j=0;j<5;j++){
            if(reduced && j==3){break;}
            let mid=(left+right)*.5;
            let clip=start+mid*direction;
            let depth=textureLoad(reflection,vec2i(clamp(nativeUv(clip.xy/clip.w)*extent,lo,hi)*size),0).a;
            let radial=depth*depth*32768.;
            if(radial>=minRange && originSquared+mid*(twiceProjection+mid)>radial*radial){right=mid;}else{left=mid;}
        }
        let clip=start+right*direction;
        screen=nativeUv(clip.xy/clip.w);
    }else{
        // An airborne mirror is well below the mountains. Project the
        // reflected ray at the height of the lit cloud rather than at infinity.
        let height=mix(CLOUD_BASE,cloudTop(scene.sunDirection.w>.25),0.265);
        let bank=min(CLOUD_RANGE,max(.1,height-p.y)/max(.001,ray.y));
        right=mix(CLOUD_RANGE,bank,scene.debugLight.y*min(1.,scene.weather.x*3.));
        let clip=start+direction*right;
        if(clip.w<=.001){return panorama(ray,skyLod);}
        screen=nativeUv(clip.xy/clip.w);
        if(any(screen<=vec2f(0.)) || any(screen>=vec2f(1.))){return panorama(ray,skyLod);}
    }
    let uv=clamp(screen*extent,lo,hi);
    // The same slope distribution straddles both sides of a skyline.
    // Near grazing incidence spread is greater in elevation than azimuth.
    let leverage=right/max(1.,origin+right);
    let angularBlur=sqrt(slopeVariance)*leverage;
    // A grazing pixel covers metres on the water. At the hit distance,
    // limit its blur by the projected rise of the ray above the wave.
    // Otherwise taps below the bank sample sky through the clipped bed.
    let clipW=max(.001,start.w+direction.w*right);
    let pixelHeight=2.*clipW/(length(scene.captureY.xyz)*size.y*extent.y);
    let rise=max(0.,right*ray.y)/pixelHeight;
    let reach=.65+log2(1.+right*.085)*.52+footprint*1.3+angularBlur*size.y*extent.y*.86;
    let radius=clamp(min(reach,rise),.65,32.);
    let spread=pixel*radius*vec2f(.38+.62*ray.y,1.);
    let minimum=sqrt(max(0.,minRange)/32768.);
    let diag=spread*vec2f(.89,.45);let axis=spread*vec2f(-.45,.89);
    // Adjacent directions can still hit the shoreline when the centre
    // ray sees sky. At high parallax the same terrain can lie in front.
    let centre=select(0.,1.,found);
    let adjacent=max(centre,smoothstep(.67,.96,leverage));
    var sum=.28*mirrorSample(uv,lo,hi,minimum,centre);
    sum+=.18*(mirrorSample(uv+diag,lo,hi,minimum,adjacent)+mirrorSample(uv-diag,lo,hi,minimum,adjacent)
             +mirrorSample(uv+axis,lo,hi,minimum,adjacent)+mirrorSample(uv-axis,lo,hi,minimum,adjacent));
    let edge=min(min(screen.x,screen.y),min(1.-screen.x,1.-screen.y));
    let light=sum.rgb/max(.00001,sum.a);
    if(edge>=.045 && sum.a>=.56){return light;}
    let coverage=smoothstep(.02,.56,sum.a);
    let edgeWeight=smoothstep(.002,.045,edge);
    if(!found && sum.a<.56 && start.w>.001){
        // Disocclude the sky behind closer objects. Sample a shorter part of
        // the same projection, keeping the angular direction on this side of
        // the ridge when it extends in front of the water.
        let nearer=start+.37*right*direction;
        let q=clamp(nativeUv(nearer.xy/nearer.w)*extent,lo,hi);
        let middle=mirrorSample(q,lo,hi,minimum,0.);
        let anchor=mirrorSample(nativeUv(start.xy/start.w)*extent,lo,hi,minimum,0.);
        let valid=middle.a+anchor.a;
        if(valid>0.){
            let ambient=(middle.rgb+anchor.rgb)/valid;
            let projected=mix(ambient,light,coverage);
            let trust=smoothstep(.02,.65,valid)*edgeWeight;
            if(trust>=1.){return projected;}
            return mix(panorama(ray,skyLod),projected,trust);
        }
    }
    return mix(panorama(ray,skyLod),light,coverage*edgeWeight);
}
fn snowSupply(p:vec3f,normal:vec3f,relief:f32)->f32 {
    // Cold gullies keep snow below the sun-facing ridges. The snowline
    // retreats above the forest in summer and reaches the shore in winter.
    let line=563.+168.*normal.z+117.*(relief-.52)+48.*sin(.008*p.x+.0031*p.z);
    return max(scene.vegetation.x,smoothstep(line-64.,line+169.,p.y))*smoothstep(.015,.48,p.y);
}
fn snowLine(p:vec3f,normal:vec3f,relief:f32)->f32 {
    return snowSupply(p,normal,relief)*smoothstep(.39,.79,normal.y+.32*(relief-.5));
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
// Use the same mineral tint above water, in the refracted survey and on a dive.
fn riverGravel(p:vec3f,base:vec3f,amount:f32)->vec3f {
    if(amount<=0.){return base;}
    let grey=dot(base,vec3f(.30,.56,.14));
    let patches=valueNoise(p.xz*.47);
    let stone=mix(vec3f(.55,.58,.58),vec3f(.97,.87,.77),patches);
    let grit=mix(base,vec3f(grey),.74);
    let bed=mix(vec3f(.72,.78,.85),vec3f(1.02,1.02,.96),patches)*(.086+.90*grey);
    return mix(base,mix(stone*(.029+.88*grit),bed,1.-smoothstep(-.58,.045,p.y)),amount);
}
fn snowOnFir(p:vec3f,n:vec3f,leaf:vec3f)->f32 {
    let winter=scene.vegetation.x;
    if(winter<=0.){return 0.;}
    // Upper shoots hold a continuous bed. The fine, powdery edge breaks up
    // on small branches, then averages out at subpixel size.
    let canopy=smoothstep(1.04,1.89,leaf.g/max(.001,leaf.r));
    let clump=valueNoise(p.xz*2.8+vec2f(1.8,-1.1)*p.y);
    let tips=smoothstep(.008,.076,leaf.g);
    var mass=.19*clump+.35*n.y+.34*tips;
    let scale=scene.hullState.w/max(1.,distance(p,eyePosition()));
    let close=smoothstep(7.,28.,scale);
    if(close>0.){mass+=.23*close*(valueNoise(p.xz*8.3+p.y*vec2f(-4.9,6.1))-.5);}
    return winter*smoothstep(.216,.591,mass)*(.16+.84*canopy);
}

fn bubblePattern(drift:vec2f,activity:f32)->vec2f {
    let clumps=valueNoise(drift*4.7);
    let filaments=valueNoise(drift*19.+vec2f(clumps*2.4));
    let flecks=valueNoise(drift*57.);
    let lace=smoothstep(.59-activity*.19,.72-activity*.19,.55*clumps+.32*filaments+.13*flecks);
    let cell=abs(.55*clumps+.45*filaments-.52);
    let rims=1.-smoothstep(.025,.105,cell);
    return vec2f(.55*lace+.45*rims,clumps);
}
// The R and G channels store slopes, B stores their squared length.
// Normalized covariance of the missing slopes over 2..512 texel boxes
// runs from (.65,.14,.35) to (.72,.16,.28). Use the middle mips,
// rotating along with the sampled gradients, to share one scalar B.
const RIPPLE_SHAPE=vec3f(.70,.14,.30);
fn rippleMoment(axes:mat2x2f)->vec3f {
    let covariance=mat2x2f(RIPPLE_SHAPE.xy,RIPPLE_SHAPE.yz);
    let rotated=transpose(axes)*covariance*axes;
    return vec3f(rotated[0],rotated[1].y);
}

struct RippleSample { slope:vec2f, variance:vec3f }

// Drift a short-lived patch of ripples along the local current. A channel
// chart stretches into lines on tight bends. Here each patch samples the
// wave field at metre scale and travels for only part of that bend.
fn movingRipples(p:vec2f,dx:vec2f,dy:vec2f,cycle:i32)->RippleSample {
    let seed=packetKnot(cycle);
    let angle=1.25+.73*seed.x;
    let unit=vec2f(cos(angle),sin(angle));
    let axes=mat2x2f(unit,vec2f(-unit.y,unit.x));
    let scale=.16+.027*seed.y;
    let sample=textureSampleGrad(geology,stoneSampler,axes*p*scale+seed,axes*dx*scale,axes*dy*scale);
    let slope=(sample.rg*255.-128.)/360.;
    return RippleSample(transpose(axes)*slope,rippleMoment(axes)*max(0.,sample.b*.102-dot(slope,slope)));
}

fn riverRipples(p:vec2f,dx:vec2f,dy:vec2f,flow:RiverFlow,t:f32)->RippleSample {
    let turn=flow.du.y;
    let phase=.64*t+dot(p,vec2f(.061,.045))+.14*sin(flow.uv.x*.69);
    let cycle=i32(floor(phase));
    let age=fract(phase);
    let drift=vec2f(-turn,1.)*(1.37/.64)*inverseSqrt(1.+.42*turn*turn);
    let a=movingRipples(p-age*drift,dx,dy,cycle);
    let b=movingRipples(p+(1.-age)*drift,dx,dy,cycle+1);
    let s=smoothstep(0.,1.,age);
    let w=normalize(vec2f(1.-s,s));
    return RippleSample(w.x*a.slope+w.y*b.slope,w.x*w.x*a.variance+w.y*w.y*b.variance);
}

// Give the small bubbles a finite lifetime in world metres. The bent
// longitudinal chart carries the broad streaks, but would stretch each
// bubble into a line as the river turns.
fn aeratedWater(p:vec2f,flow:RiverFlow,t:f32,activity:f32,foot:f32)->vec2f {
    let close=1.-smoothstep(.019,.091,foot);
    if(close<=0.){return vec2f(.46,.5);}
    let phase=.87*t+dot(p,vec2f(.047,.051))+.13*sin(flow.uv.x*.94);
    let cycle=i32(floor(phase));
    let age=fract(phase);
    let drift=vec2f(-flow.du.y,1.)*(1.24/.87)*inverseSqrt(1.+.42*flow.du.y*flow.du.y);
    let a=bubblePattern((p-age*drift)*1.64+packetKnot(cycle)*3.7,activity);
    let b=bubblePattern((p+(1.-age)*drift)*1.64+packetKnot(cycle+1)*3.7,activity);
    let mixin=smoothstep(.12,.88,age);
    return mix(vec2f(.46,.5),mix(a,b,mixin),close);
}

// Project the same stochastic shelf material as on the dry ground at
// the refracted hit. Preserve surveyed stones, silt and wet colour in
// the low frequencies. Each metre of water softens the smallest grains.
fn bottomGrain(p:vec3f,foot:f32,reach:f32)->vec3f {
    // Keep the scale fixed through the depth gradient. Varying the period
    // with depth stretches the coordinates over the banks at large X or Z.
    let tile=vec2f(1.,0.);
    let uv=p.xz/PEBBLE_PERIOD;
    let blend=groundTiles(uv);
    let lod=clamp(log2(max(1.,(foot+.022*reach)*2048./PEBBLE_PERIOD)),0.,6.);
    let a=textureSampleLevel(detail,detailSampler,geoUv(uv+blend.a,tile),lod).rgb;
    let b=textureSampleLevel(detail,detailSampler,geoUv(uv+blend.b,tile),lod).rgb;
    let c=textureSampleLevel(detail,detailSampler,geoUv(uv+blend.c,tile),lod).rgb;
    let w=blend.weights/dot(blend.weights,vec3f(1.));
    let mean=textureSampleLevel(detail,detailSampler,(tile+.5)*.5,9.).rgb;
    let color=(w.x*a+w.y*b+w.z*c+.065)/(mean+.065);
    return clamp(color,vec3f(.55),vec3f(1.55));
}

fn pierPostOffset(deck:vec2f)->vec2f {
    let spacing=(PIER.w-.36)/3.;
    let nearest=vec2f(select(.15,PIER.z-.15,deck.x>.5*PIER.z),
            .18+spacing*clamp(round((deck.y-.18)/spacing),0.,3.));
    return deck-nearest;
}

// Unpolarized reflectance at the air-water interface. At middle angles
// both polarizations matter more than the normal-incidence approximation.
fn waterReturn(incident:f32,transmitted:f32)->f32 {
    let eta=1.333;
    let rs=(incident-eta*transmitted)/(incident+eta*transmitted);
    let rp=(eta*incident-transmitted)/(eta*incident+transmitted);
    return .5*(rs*rs+rp*rp);
}

// The half vector selects a slope. Integrate the unresolved Gaussian
// height gradients in world space, with Smith masking in each direction.
fn slopePower(s:vec3f,d:vec2f)->f32 {
    return dot(s,vec3f(d.x*d.x,2.*d.x*d.y,d.y*d.y));
}
fn solarGlitter(slope:vec2f,s:vec3f,v:vec3f,l:vec3f)->f32 {
    let h=v+l;
    if(h.y<.001 || l.y<=0.){return 0.;}
    let d=h.xz/h.y+slope;
    let det=max(1e-12,s.x*s.z-s.y*s.y);
    let r=(d.x*d.x*s.z-2.*s.y*d.x*d.y+d.y*d.y*s.x)/det;
    if(r>480.){return 0.;}
    let m=normalize(h);let m2=m.y*m.y;
    // Fine capillary roughness contributes a broader tail between the
    // highlights on the longer wind waves.
    let tail=1./(1.+.5*r);
    let density=mix(exp(-.5*r),tail*tail,.20)*(1.-smoothstep(260.,480.,r));
    let probability=.15915494*density/(sqrt(det)*m2*m2);
    let facing=v.y-dot(v.xz,slope);
    let nv=max(.001,facing);let nl=max(.001,l.y-dot(l.xz,slope));
    let viewVariance=max(.000001,slopePower(s,v.xz));
    let lightVariance=max(.000001,slopePower(s,l.xz));
    let masking=.5/(nl*sqrt(nv*nv+2.*viewVariance)+nv*sqrt(nl*nl+2.*lightVariance));
    let visible=smoothstep(-2.*sqrt(viewVariance),0.,facing)*smoothstep(0.,.04,nl);
    let mu=clamp(dot(m,v),0.,1.);
    let f=waterReturn(mu,sqrt(1.-(1.-mu*mu)/(1.333*1.333)));
    return probability*f*masking*nl*visible;
}

// A short camera exposure also covers some distance along the wind.
// Map the segment into pixel coordinates. Take the square root
// of I + q qᵀ and apply it to the original two gradient columns.
// The original axes are recovered unchanged as drift approaches zero.
fn windGrain(uv:vec2f,dx:vec2f,dy:vec2f,drift:vec2f)->vec3f {
    let travel=drift/30.;
    let det=dx.x*dy.y-dx.y*dy.x;
    let r=vec2f(dy.y*travel.x-dy.x*travel.y,dx.x*travel.y-dx.y*travel.x);
    let correction=r*(sign(det)/max(1e-12,abs(det)+sqrt(det*det+dot(r,r))));
    return geologyGrain(uv,dx+correction.x*travel,dy+correction.y*travel);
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
    var swellVariance=vec3f(0.);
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
    let directionG=vec2f(.041,-.064+.05005*cos(.091*p.z));
    let gustWidth=length(vec2f(dot(directionG,px.xz),dot(directionG,py.xz)));
    let gust=.5+.5*(1.-smoothstep(0.72,2.66,gustWidth))*sin(dot(p.xz,vec2f(.041,-.064))-.27*t+.55*sin(.091*p.z));
    // Wind blowing across the cove raises short ripples even where the headland shelters the swell.
    let rippleExposure=sqrt(mix(.48,1.,fetch.x));
    let lee=1.-smoothstep(.4,.82,fetch.x);
    let wind=mix(select(.24,.59,scene.sunDirection.w>.25),select(.52,1.04,scene.sunDirection.w>.25),gust)*rippleExposure*(1.+.32*lee);
    let warp=.19*p.y*vec2f(.8,-.45);
    // A rising crest moves the intersection along the viewing ray.
    // Limit the projection near a tangent, where the next crest takes over.
    let speed=clamp(v.motion.x/max(.05,view.y-dot(view.xz,swellSlope)),-2.7,2.7);
    let drag=.19*view.y*speed*vec2f(.8,-.45);
    let broadDrift=vec2f(.83,.28)/10.7;
    let fineDrift=vec2f(.42,.13)/4.3;
    let broad=windGrain((p.xz+warp)/10.7-broadDrift*t,px.xz/10.7,py.xz/10.7,
                        broadDrift-(view.xz*speed+drag)/10.7);
    let fine=windGrain((turn*p.xz-warp)/4.3-fineDrift*t,turn*px.xz/4.3,turn*py.xz/4.3,
                       fineDrift-(turn*view.xz*speed-drag)/4.3);
    let longSlope=(broad.rg*255.-128.)/360.;
    let shortSlope=(fine.rg*255.-128.)/360.;
    let agitation=smoothstep(.035,.42,length(boatWave.yz));
    let capillary=.64*wind+.42*agitation;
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
    let flow=riverFlow(p.xz,t);
    let stream=flow.uv-vec2f(0.,1.34*t);
    var ripple=wind*longSlope+capillary*transpose(turn)*shortSlope;
    let wideVar=wind*wind*max(0.,broad.b*.102-dot(longSlope,longSlope));
    let fineVar=capillary*capillary*max(0.,fine.b*.102-dot(shortSlope,shortSlope));
    let isotropic=vec3f(.5,0.,.5);
    var unresolved=wideVar*RIPPLE_SHAPE+fineVar*rippleMoment(turn);
    var eddy=0.;
    if(flow.weight>0.){
        let pattern=riverRipples(p.xz,px.xz,py.xz,flow,t);
        ripple=mix(ripple,.79*pattern.slope+.23*ripple,flow.weight);
        unresolved=mix(unresolved,.6241*pattern.variance+.0529*unresolved,flow.weight);
        // Two depth samples upstream resolve a shallow ledge and the
        // direction in which the current bends around a rock.
        if(mapped && depth>-.03 && depth<2.16){
            let downstream=normalize(vec2f(-flow.du.y,1.));
            let across=vec2f(downstream.y,-downstream.x);
            let up=p.xz-downstream*(.96+.29*pattern.slope.y);
            let swerving=across*(.27+min(.17,.22*depth));
            let left=bedDepth(vec3f(up.x-swerving.x,p.y,up.y-swerving.y))+p.y;
            let right=bedDepth(vec3f(up.x+swerving.x,p.y,up.y+swerving.y))+p.y;
            let upstream=min(left,right);
            let exposed=(1.-smoothstep(.045,.66,upstream))*smoothstep(.09,.65,depth-upstream);
            let shallow=(1.-smoothstep(.28,1.50,depth))*smoothstep(.0,.22,depth);
            eddy=exposed*detail*smoothstep(-.03,.14,depth)*(1.-smoothstep(1.42,2.16,depth));
            let turning=clamp((left-right)*1.65,-1.,1.)*eddy;
            let wash=downstream*.46+across*(.69*turning-.19);
            slope+=flow.weight*(pattern.slope*(.72*eddy+.26*shallow)+.27*shortSlope*eddy
                    +wash*eddy*(.096+pattern.slope.x)+across*turning*.055);
            unresolved+=isotropic*flow.weight*flow.weight*(.0036*eddy+.0006*shallow);
        }
    }
    slope+=ripple;
    let moments=swellVariance+unresolved;
    let variance=moments.x+moments.z;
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
            // The ripple outruns the air entrained by the blade.
            disturbed+=ring*.17+impact.w*exp(-r*r/(.014+.086*age)-age*4.1);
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
    // Contact with vertical timber bends the reflection and cuts off
    // diffuse skylight in the water column. Use the rolling hull and the
    // eight actual pile locations, including the overhang of the deck.
    var ambient=1.;
    var rim=vec2f(0.);
    var gap=2.;
    if(scene.crew.y>.5 && boatRange<4.5){
        let q=hullPoint(p);
        let s=clamp(q.z/5.05+.5,0.,1.);
        let x=q.x-.11*(s-.5);
        let edge=abs(x)-hullWidth(q.y,s,0.);
        let end=max(0.,abs(q.z)-2.525);
        let separation=vec2f(sign(x)*max(0.,edge),sign(q.z)*end);
        gap=length(separation)+max(0.,keelHeight(s)-q.y);
        rim=fromCanoe(vec3f(separation.x,0.,separation.y)).xz/max(.005,gap);
        ambient*=1.-.92*exp(-4.6*gap);
        // A light hull radiates short gravity waves as it lifts and settles.
        // The mean waterline keeps outward motion independent of local chop.
        let along=clamp(q.z/2.29,-1.,1.);
        let width=.35*(1.-along*along);
        let edgeX=sign(x)*max(0.,abs(x)-width);
        let endZ=q.z-along*2.29;
        let away=vec2f(edgeX,endZ+.306*along*abs(edgeX));
        let range=length(away);
        if(range<2. && footprint<.16){
            let dir=fromCanoe(vec3f(away.x,0.,away.y)).xz/max(.035,range);
            let impact=scene.hullRates.x+sign(x)*width*scene.hullRates.y+2.29*along*scene.hullRates.z;
            let relative=v.motion.x-impact;
            let forcing=smoothstep(.008,.165,length(vec2f(relative,1.95*q.y)));
            let moored=1.-smoothstep(.20,1.2,abs(scene.boatMotion.x));
            let wash=(.019+.155*forcing)*moored*exp(-1.46*range)*(1.-smoothstep(1.15,2.,range));
            // Two wavelengths travel at their own gravity-wave speeds (omega² = g k).
            let front=16.4*range-12.69*t+1.35*along+2.6*q.y;
            let outer=29.1*range-16.9*t-1.82*along+3.9*q.y;
            let wave=(1.-smoothstep(.04,.16,footprint))*sin(front)
                    +.56*(1.-smoothstep(.02,.105,footprint))*sin(outer);
            slope+=dir*wash*wave;
        }
    }
    let deck=p.xz-PIER.xy;
    if(scene.basinBedCenter.z>.5 && all(deck>vec2f(-2.)) && all(deck<PIER.zw+2.)){
        let halfSize=.5*PIER.zw;
        let distanceXZ=abs(deck-halfSize)-halfSize;
        let shadow=length(max(distanceXZ,vec2f(0.)))+min(0.,max(distanceXZ.x,distanceXZ.y));
        ambient*=.24+.76*smoothstep(-.56,1.18,shadow);
        let delta=pierPostOffset(deck);
        let radius=length(delta);
        let contact=max(0.,radius-pileRadius(p.y));
        ambient*=1.-.78*exp(-7.*contact);
        if(contact<gap){
            gap=contact;
            rim=delta/max(.01,radius);
        }
    }
    if(gap<.68){
        // The meniscus falls away from the wood. The passing wave lifts
        // short ripples, which decay within a few decimetres.
        let resolved=1.-smoothstep(.009,.065,footprint);
        let energy=.012+.037*smoothstep(.01,.38,abs(v.motion.x));
        let edgeWave=energy*exp(-5.4*gap)*sin(48.*gap-8.7*t+7.*p.y);
        slope+=rim*resolved*(edgeWave-.23*exp(-67.*gap));
    }
    // Near grazing incidence the visible facets favour slopes facing the eye.
    // Approximate their projected-area-weighted mode with the unresolved
    // slope variance, retaining the across-wave component.
    // The direct return already accounts for masking in solarGlitter.
    let sunSlope=slope;
    let facing=view.y-dot(slope,view.xz);
    let spread2=.5*variance+.00009;
    let bias=.5*(sqrt(facing*facing+4.*spread2)-facing);
    slope-=view.xz*bias;
    let n=normalize(vec3f(-slope.x,1.,-slope.y));
    let bounced=reflect(-view,n);
    // A grazing reflection into another crest picks up the local water
    // colour and a weaker view of the sky beyond it. Fold the return ray
    // upward over the slope distribution near the horizon.
    let width=.018+1.35*sqrt(spread2);
    let horizon=smoothstep(-width,width,bounced.y);
    let reflectedRay=normalize(vec3f(bounced.x,sqrt(bounced.y*bounced.y+.45*width*width),bounced.z));
    let second=clamp(max(0.,-bounced.y)+width,0.,1.);
    let nextCos=sqrt(1.-(1.-second*second)/(1.333*1.333));
    let bounce=mix(waterReturn(second,nextCos),1.,horizon);
    var side=vec4f(0.);
    if(scene.crew.y>.5 && scene.debugLake.y>0. && boatRange<3.2){
        side=sideReflection(p,reflectedRay);
    }
    var reflectedColor=side.rgb;
    if(side.a<1.){
        reflectedColor=mix(mirrorRay(p,reflectedRay,footprint,variance),side.rgb,side.a);
    }
    if(scene.debugLake.y>0. && scene.debugLake.y<1.){
        let lod=clamp(.48+1.65*log2(1.+footprint),.48,4.5);
        reflectedColor=mix(panorama(reflectedRay,lod),reflectedColor,scene.debugLake.y);
    }
    let ray=refract(-view,n,1./1.333);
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
    // The cloud panorama is a single-level directional map. A cloud crossing
    // its pole must not change the lighting of the whole bed in one frame.
    var bottomLight=vec3f(.018,.025,.03);
    if(scene.debugLight.x>.5){
        bottomLight=select(vec3f(.49,.64,.82)*scene.exterior.rgb,skyIrradiance(vec3f(0.,1.,0.)),scene.sunRadiance.w>=0.);
    }
    let receiver=vec3f(hit.x,1.-17.*bedSample.a,hit.z);
    let bottomSun=scene.sunRadiance.rgb*max(0.,sunlight().y)*bedSunlight(receiver)/PI;
    let bedLighting=bottomLight*.50+bottomSun*exp(-max(0.,bedSample.a*17.-1.)*vec3f(.50,.22,.15));
    let cove=coveWater(p.xz)*(1.-scene.vegetation.x);
    // Meltwater changes the scattering colour, not the visibility of the
    // shallow bed. Taper into the lake at the same mouths as the current.
    let melt=scene.vegetation.x*flow.weight;
    let basinColor=mix(vec3f(.004,.018,.021),vec3f(.006,.051,.065),cove)*scene.exterior.rgb;
    let glacier=vec3f(.010,.085,.109)*(.55*scene.exterior.rgb+.55*bottomLight+.19*bottomSun);
    let deep=mix(basinColor,glacier,melt);
    var albedo=bedSample.rgb;
    if(mapped && scene.surfaceRelief.y>=0. && far<2.3 && footprint<.073 && cove<.995){
        let shelf=1.-smoothstep(.17,1.36,-receiver.y-.36*shoreBands(receiver));
        let cover=shelf*(1.-smoothstep(.48,2.3,far))*(1.-smoothstep(.018,.073,footprint))*(1.-cove)*detail;
        if(cover>.001){albedo*=mix(vec3f(1.),bottomGrain(receiver,footprint,far),.68*cover);}
    }
    var water=mix(deep,linear(albedo)*bedLighting,transmission);
    if(cove>.001){
        // The mineral shelf reflects the sun back through the water. Two drifting
        // projected ray fields focus it at the refracted hit, never on the surface.
        let shallow=1.-smoothstep(1.91,11.,far);
        let bedUv=sunColumn(receiver);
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
        let aqua=vec3f(.012,.156,.142)*(.38*scene.exterior.rgb+.39*bottomLight+.59*bottomSun);
        let through=exp(-far*vec3f(1.15,.48,.33));
        let litBed=linear(bedSample.rgb)*(bedLighting+bottomSun*focus*.48);
        let lagoon=mix(mix(deep,aqua,shallow),litBed,through)*(1.-.57*reef);
        water=mix(water,lagoon,cove);
    }
    if(scene.debugLake.x>.5 && distance(p.xz,scene.eyeTime.xz)<100.){
        // The fish pass already resolves long waves. Refract the remaining
        // small slopes at the interface. Apply the same warp on both sides
        // of each silhouette, even in pixels without a depth sample.
        let smoothRay=refract(-view,normalize(vec3f(-swellSlope.x,1.,-swellSlope.y)),1./1.333);
        let delta=ray.xz/max(.38,-ray.y)-smoothRay.xz/max(.38,-smoothRay.y);
        let shift=delta*inverseSqrt(1.+dot(delta,delta)*80.);
        let offset=vec3f(shift.x,0.,shift.y);
        let guide=scene.viewProjection*vec4f(p-.39*view+.38*offset,1.);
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
                let travel=max(0.,(p.y+fish.a*inv*3.)/max(.15,-ray.y));
                let lit=mix(deep,fish.rgb*inv,exp(-travel*vec3f(.69,.29,.19)));
                water=mix(water,lit,coverage*smoothstep(travel-.045,travel+.045,far));
            }
        }
    }
    water*=mix(1.,ambient,scene.debugLight.z);
    water=submergedTimber(p,ray,far,water,deep);
    let f=bounce*waterReturn(clamp(dot(n,view),0.,1.),abs(dot(n,ray)));
    let rough=clamp(pow(.0013+variance*.54,.25),.19,.43);
    // Shorter capillary waves than the ripple atlas can represent
    // still contribute a small isotropic slope variance.
    let sparkle=min(3.,solarGlitter(sunSlope,moments+.00038*isotropic,view,sunlight()));
    var sun=scene.sunRadiance.rgb*sparkle;
    if(sparkle>.001){sun*=shadowAt(p,vec3f(0.,1.,0.));}
    var surface=mix(water,reflectedColor,f)+sun+flashlight(p,n,view,vec3f(.009,.039,.045),0.,rough);
    // Only the high, steep downwind faces in exposed gusts begin to break.
    let windCrest=smoothstep(.13,.36,windHeight)*smoothstep(.035,.15,-dot(swellSlope,vec2f(.62,.78)))
                 *smoothstep(.42,.88,fetch.x)*smoothstep(.43,.85,gust)*(1.-smoothstep(.55,3.2,footprint));
    // The foam front rides the deformed wave. Its leading edge is compact,
    // then the spent roller leaves strands which drift back out to sea.
    if(surf.w>.001 && surf.x<24. && depth>-.17){
        let runup=clamp(.5+.5*surf.z-.14*surf.y,0.,1.);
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
        let spent=run*(.19+.81*backwash)*(.28*runup+.58*streaks);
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
        // Only the exposed, steep part of a wave can roll over in deep
        // water. Shoals and protruding rocks break smaller crests locally.
        let facing=smoothstep(-.86,.72,-dot(offshore,vec2f(.62,.78)));
        let steep=smoothstep(.10,.38,length(swellSlope)+.46*max(0.,windHeight));
        let activeFront=smoothstep(.09,.61,steep*(.42+.58*facing)+.48*shallows+.34*edge);
        let wash=shallows*(.09+.41*impact+.14*waveSin)+contact*(.14+.36*islands);
        let patches=smoothstep(.30,.77,mass+.32*edge);
        let roller=.85*crest+.56*aftermath*patches*(1.-smoothstep(1.,3.,range));
        let froth=min(1.12,wash+roller*activeFront*(.32+.68*patches));
        let fade=bankWave.w*(1.-smoothstep(.11,.85,footprint))*smoothstep(-.09,.025,depth);
        let lace=smoothstep(.39,.81,mass+.19*froth+.21*edge);
        let density=fade*min(.98,froth*(.06+.98*lace));
        let skylight=scene.exterior.rgb*.49+bottomLight*.53;
        let radiance=skylight+(.52+.42*max(0.,dot(n,sunlight().xyz)))*bottomSun;
        let face=smoothstep(.08,.53,length(swellSlope))*(1.-smoothstep(3.,6.,range));
        let aeration=fade*activeFront*(.06+.58*face+.21*aftermath)*smoothstep(.05,.70,depth);
        // The thin edge is transparent over submerged cobbles. The trough just
        // in front of the advancing foam is shaded by the raised lip.
        let film=fade*(1.-smoothstep(.01,.14,depth));
        let trough=smoothstep(.34,.97,-waveSin)*face;
        surface=mix(surface,linear(bedSample.rgb)*bedLighting*.62,.69*film);
        surface=surface*(1.-.32*fade*trough)+vec3f(.008,.092,.085)*radiance*aeration;
        let milk=vec3f(.77,.86,.88)*radiance*(.37+.84*mass+.14*crest);
        surface=mix(surface,milk,density);
    }
    let shoal=max(cove,melt);
    if((depth>=.61+1.62*flow.weight || depth<=-.085) && wake==0. && bubbles==0. && disturbed==0. && windCrest==0.){return surface;}
    let rising=smoothstep(-.10,.44,v.motion.x);
    let shallows=(1.-smoothstep(.025,.61,max(0.,depth)))*smoothstep(-.085,.035,depth);
    let breaker=shallows*(.26+.74*rising)*(.38+.62*smoothstep(-.14,.15,p.y))*(1.-surf.w)*(1.-bankWave.w)*(1.-flow.weight);
    var surge=0.;
    if(flow.weight>.001){
        // Riffles form downstream of submerged obstructions. The shallow
        // stretches supply bubbles to streaks that follow the same bends.
        let shoals=1.-smoothstep(.14,1.46,depth);
        let streak=valueNoise(stream*vec2f(1.63,.54)+.51*warp);
        let knots=valueNoise(stream*vec2f(3.45,1.72)+vec2f(streak*.86,.18*t));
        let braid=smoothstep(.47,.83,.64*streak+.36*knots+.15*(rising-.5));
        let tumble=smoothstep(.065,.23,length(swellSlope));
        surge=flow.weight*smoothstep(-.025,.075,depth)*(.37+.63*tumble)
                *(braid*(.54*shoals+.73*eddy)+eddy*(.38+.63*knots));
        surge=surge/(1.+.51*surge);
    }
    let entrained=disturbed+.67*bubbles+min(.19,.12*wake);
    let activity=clamp(entrained+breaker*1.35+.54*windCrest+surge,0.,1.);
    if(activity<=0.){return surface;}
    var pattern=vec2f(0.);
    if(flow.weight<1.){pattern=bubblePattern(p.xz+vec2f(.065,-.04)*t,activity);}
    if(flow.weight>0.){
        let lace=aeratedWater(p.xz+.091*ripple,flow,t,activity,footprint);
        pattern=mix(pattern,lace,flow.weight);
    }
    if(entrained>.001){
        // Carry small bubbles with the surface film. The coarser wake field
        // measures the air supply and stays fixed as the boat turns.
        let drift=p.xz+vec2f(.065,-.04)*t+.076*boatWave.yz;
        let mass=textureSampleGrad(geology,stoneSampler,drift*.43,px.xz*.43,py.xz*.43).a;
        let freckles=textureSampleGrad(geology,stoneSampler,turn*drift*1.72,
                                     turn*px.xz*1.72,turn*py.xz*1.72).a;
        let lace=.36*pattern.x+.35*mass+.29*freckles;
        let density=.068+.70*smoothstep(.41,.72,lace+.115*activity);
        pattern.x=mix(pattern.x,density,clamp(entrained/activity,0.,1.));
    }
    let foam=activity*mix(pattern.x,.475,smoothstep(.028,.27,footprint));
    let whitewater=vec3f(.60,.71,.74)*((.45-.22*flow.weight)*scene.exterior.rgb+bottomLight*.41+bottomSun*.55);
    let froth=clamp(foam*(.84+.53*cove-.26*melt)+surge*(.12+.29*pattern.y),0.,.96);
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
struct GrainFilter { axis:vec2f, dx:vec2f, dy:vec2f, lod:f32, single:bool }
fn grainFilter(size:vec2u,dx:vec2f,dy:vec2f)->GrainFilter {
    // Diagonal views can have equally long screen derivatives and still
    // project to a narrow strip. Resolve the long axis in texel space.
    let u=dx*vec2f(size);let v=dy*vec2f(size);
    let a=dot(u,u);let b=dot(u,v);let c=dot(v,v);
    let spread=sqrt((a-c)*(a-c)+4.*b*b);
    let major=.5*(a+c+spread);
    let minor=max(1.,major-spread);
    if(major<=2.56*minor){return GrainFilter(vec2f(0.),dx,dy,0.,true);}
    let line=normalize(select(vec2f(b,major-a),vec2f(major-c,b),a>=c));
    let axis=dx*line.x+dy*line.y;
    // Start with coincident taps at the same mip as the isotropic sample.
    // Separate them smoothly as the footprint narrows.
    let w=smoothstep(2.56*minor,5.76*minor,major);
    let footprint=mix(sqrt(max(a,c)/major),.25,w);
    // The four taps on opaque surfaces share one LOD. Coverage tests
    // on the needles retain hardware gradients at the alpha threshold.
    let lod=.5*log2(max(minor,major*footprint*footprint));
    return GrainFilter(axis*w,axis*footprint,dy*line.x-dx*line.y,lod,false);
}
fn geologyGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(geology,0),dx,dy);
    if(f.single){return textureSampleGrad(geology,stoneSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleLevel(geology,stoneSampler,uv-.375*f.axis,f.lod).rgb+
                textureSampleLevel(geology,stoneSampler,uv-.125*f.axis,f.lod).rgb+
                textureSampleLevel(geology,stoneSampler,uv+.125*f.axis,f.lod).rgb+
                textureSampleLevel(geology,stoneSampler,uv+.375*f.axis,f.lod).rgb);
}
fn floorMapGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(floorMap,0),dx,dy);
    if(f.single){return textureSampleGrad(floorMap,floorSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleLevel(floorMap,floorSampler,uv-.375*f.axis,f.lod).rgb+
                textureSampleLevel(floorMap,floorSampler,uv-.125*f.axis,f.lod).rgb+
                textureSampleLevel(floorMap,floorSampler,uv+.125*f.axis,f.lod).rgb+
                textureSampleLevel(floorMap,floorSampler,uv+.375*f.axis,f.lod).rgb);
}
fn cedarGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(cedar,0),dx,dy);
    if(f.single){return textureSampleGrad(cedar,woodSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleLevel(cedar,woodSampler,uv-.375*f.axis,f.lod).rgb+
                textureSampleLevel(cedar,woodSampler,uv-.125*f.axis,f.lod).rgb+
                textureSampleLevel(cedar,woodSampler,uv+.125*f.axis,f.lod).rgb+
                textureSampleLevel(cedar,woodSampler,uv+.375*f.axis,f.lod).rgb);
}
fn stoneColorGrain(uv:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    let f=grainFilter(textureDimensions(stoneColor,0),dx,dy);
    if(f.single){return textureSampleGrad(stoneColor,rockSampler,uv,dx,dy).rgb;}
    return .25*(textureSampleLevel(stoneColor,rockSampler,uv-.375*f.axis,f.lod).rgb+
                textureSampleLevel(stoneColor,rockSampler,uv-.125*f.axis,f.lod).rgb+
                textureSampleLevel(stoneColor,rockSampler,uv+.125*f.axis,f.lod).rgb+
                textureSampleLevel(stoneColor,rockSampler,uv+.375*f.axis,f.lod).rgb);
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
fn grainPlane(n:vec3f,px:vec3f,py:vec3f,uv:vec2f,dx:vec2f,dy:vec2f,chart:vec2f)->GroundSample {
    var scan=scannedGround(n,px,py,uv,chart,dx,dy);
    let weights=vec3f(.25,.55,.20);
    let average=textureSampleLevel(geology,stoneSampler,geoUv(uv,chart),6.).rgb;
    let grain=clamp((dot(scan.base,weights)+.025)/(dot(average,weights)+.025),.52,1.62);
    scan.base=vec3f(grain);
    return scan;
}
fn mineralGrain(ground:GroundSample,p:vec3f,n:vec3f,px:vec3f,py:vec3f,exposed:f32,frequency:f32)->GroundSample {
    let scale=vec3f(1.,-1.,1.)*frequency;
    let detailWeight=1.-smoothstep(.045,.36,frequency*max(length(px),length(py)));
    if(detailWeight<=0.){return ground;}
    // A single projection collapses on slopes parallel to the projection axis.
    // Fade out each nearly edge-on chart and keep the surviving charts in metres.
    let raised=n*n;let w=max(vec3f(0.),raised*raised-.001);
    let chart=vec2f(0.,select(1.,0.,exposed>.5));
    let uv=p*scale;let dx=px*scale;let dy=py*scale;
    var scan:GroundSample;
    if(w.y>0.){
        scan=grainPlane(n,px,py,uv.xz,dx.xz,dy.xz,chart);
    }
    if(w.x>0.){
        let plane=grainPlane(n,px,py,uv.zy+vec2f(.13,.28),dx.zy,dy.zy,chart);
        scan=blendGround(scan,plane,w.x/(w.x+w.y));
    }
    if(w.z>0.){
        let plane=grainPlane(n,px,py,uv.xy+vec2f(.57,.37),dx.xy,dy.xy,chart);
        scan=blendGround(scan,plane,w.z/(w.x+w.y+w.z));
    }
    var out=ground;
    out.base*=mix(1.,scan.base.r,.93*detailWeight);
    out.normal=normalize(ground.normal+.86*detailWeight*(scan.normal-n));
    out.rough=mix(ground.rough,scan.rough,.27*detailWeight);
    return out;
}
// The same fractures continue from the face onto the top of each ledge. Each
// projection returns the derivative of the rock height in its own tangent frame.
fn rockBed(p:vec3f,n:vec3f,dx:vec3f,dy:vec3f,scale:vec2f)->vec4f {
    let x=textureSampleGrad(bark,barkSampler,p.zy*scale,dx.zy*scale,dy.zy*scale).rgb;
    let z=textureSampleGrad(bark,barkSampler,p.xy*scale+vec2f(.31,.08),dx.xy*scale,dy.xy*scale).rgb;
    let cap=textureSampleGrad(bark,barkSampler,p.xz*scale.x,dx.xz*scale.x,dy.xz*scale.x).rgb;
    let raised=n*n;let weights=raised*raised;
    let w=weights/dot(weights,vec3f(1.));
    let grad=w.x*vec3f(0.,x.g-.5,x.r-.5)+w.z*vec3f(z.r-.5,z.g-.5,0.)+w.y*vec3f(cap.r-.5,0.,cap.g-.5);
    let relative=scale.y/scale.x;
    return vec4f(grad*vec3f(1.,relative,1.)*(2./max(1.,relative)),dot(w,vec3f(x.b,cap.b,z.b)));
}
fn headwallMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f)->GroundSample {
    let phase=dot(p.xz,vec2f(.0043,.0061));
    let tilt=vec2f(.16,-.123);
    let dip=tilt+19.*cos(phase)*vec2f(.0043,.0061);
    let frame=mat3x3f(vec3f(1.,-dip.x,0.),vec3f(0.,-1.,0.),vec3f(0.,-dip.y,1.));
    let chart=vec3f(p.x,-(p.y+dot(p.xz,tilt)+19.*sin(phase)),p.z);
    let crossBed=rockBed(chart,frame*n,frame*px,frame*py,vec2f(1./161.,1./121.));
    let turn=mat3x3f(vec3f(.80,-.19,.60),vec3f(.152,1.,.114),vec3f(-.60,0.,.80));
    let grain=turn*frame;
    // Wider glacial flutes cut diagonally across the local rock beds. Their
    // relief still resolves from the lake after the individual beds filter away.
    let flutes=rockBed(turn*chart+vec3f(173.,133.,-246.),grain*n,grain*px,grain*py,vec2f(1./472.,1./867.));
    var slope=(crossBed.xyz*frame)*1.12+(flutes.xyz*grain)*1.62;
    let fold=clamp(flutes.w-.453,-.16,.15);
    var rock=clamp(.377+.93*(crossBed.w-.453)+1.10*fold,.143,.65);
    let resolved=1.-smoothstep(.24,1.15,max(length(px),length(py)));
    if(resolved>0.){
        let joints=rockBed(turn*chart,grain*n,grain*px,grain*py,vec2f(1./19.,1./15.));
        slope+=.86*resolved*(joints.xyz*grain);
        rock*=1.+resolved*clamp(1.09*(joints.w-.453),-.32,.35);
    }
    let face=normalize(n-(slope-n*dot(n,slope)));
    let stone=mix(vec3f(.854,.942,1.067),vec3f(1.05,.996,.955),smoothstep(-.139,.095,fold));
    let occlusion=mix(.52,1.,smoothstep(.14,.55,crossBed.w))*mix(.60,1.,smoothstep(.23,.50,flutes.w));
    return GroundSample(stone*rock,face,.865,occlusion,1.);
}
// Decorrelate repeated scans with overlapping triangular patches. Use the same
// chart and gradients for the colour and material channels at each vertex.
fn tileOffset(cell:vec2f)->vec2f {
    let h=cellHash(cell);
    return vec2f(f32(h&65535u),f32(h>>16u))*(1./65536.);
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
    return chartScan(BankChart(p.xz,px.xz,py.xz),n,px,py,tile,metres);
}

fn chartScan(chart:BankChart,n:vec3f,px:vec3f,py:vec3f,tile:vec2f,metres:f32)->GroundSample {
    let uv=chart.p/metres;let dx=chart.dx/metres;let dy=chart.dy/metres;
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
    if(weight<1.){
        soil=groundScan(p,n,px,py,vec2f(0.,1.),metres);
        // Within a pixel, the same needles hide both the sky and the sun.
        // Open soil retains the direct light already resolved by its normal.
        soil.sun=1.-.72*(1.-soil.ao)*smoothstep(.06,.43,1.-soil.ao);
    }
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
fn shoreBands(p:vec3f)->f32 {
    // Wave-sorted pebbles give way to a thin surface of soil on the high bank.
    let strand=.47*sin(p.z*.31+p.x*.17)+.29*sin(p.x*.73-p.z*.64);
    return strand*(1.-.74*smoothstep(.38,1.24,p.y));
}
fn basinExposure(p:vec3f,n:vec3f,soil:f32,chlorophyll:f32)->f32 {
    let slope=1.-smoothstep(.55,.94,n.y);
    let alpine=smoothstep(115.,450.,p.y);
    let vegetation=chlorophyll*smoothstep(.36,.70,n.y);
    return clamp(max(slope*(1.-.54*vegetation),alpine*(1.-.87*soil)),0.,1.);
}
// Fine soil, humus and damp litter collect around the planted crowns.
// The same coverage is used for the albedo, the normal and the relief trace.
fn rootBed(sky:f32)->f32 {
    return smoothstep(.009,.38,1.-sky);
}
// The silt clears before soil becomes established. Leave bare gravel between
// the two so both blends reach zero even under a dense clump on a steep bank.
fn bedCover(y:f32,bands:f32)->f32 {
    return 1.-smoothstep(-1.3-.36*bands,.035-.05*bands,y);
}
fn shoreSoil(y:f32,bands:f32,roots:f32)->f32 {
    let dry=smoothstep(.08,.31,y);
    let turf=dry*smoothstep(.18,1.40,y+bands);
    return mix(turf,max(turf,.94),roots*dry);
}
fn groundMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f,cover:f32,roots:f32,shingle:BankChart)->GroundSample {
    let bands=shoreBands(p);
    let soil=shoreSoil(p.y,bands,roots);
    let submerged=bedCover(p.y,bands);
    var cobbles:GroundSample;
    if(soil<1. && submerged<1.){
        let strength=scene.surfaceRelief.z*smoothstep(.65,2.5,projectedRelief(RIDGE_DEPTH,distance(eyePosition(),p)));
        if(strength>0.){cobbles=pebbleGround(shingle,n,px,py,strength);}
        else{cobbles=chartScan(shingle,n,px,py,vec2f(1.,0.),PEBBLE_PERIOD);}
        // The clean sand matrix carries darker chips of gneiss and granite.
        // Divide out the scan's average light before adding crystalline grit.
        let dust=1.-smoothstep(.35,.95,submerged);
        if(dust>0.){
            let frost=scene.vegetation.x;
            let drystone=(1.-frost)*dust;
            let seam=valueNoise(shingle.p*2.58+.66*shingle.p.yx);
            let stone=mix(vec3f(.63,.72,.83),vec3f(.94,.96,1.),smoothstep(.19,.77,seam));
            cobbles.base*=mix(vec3f(1.),stone,drystone);
            let res=1.-smoothstep(.012,.07,max(length(px),length(py)));
            if(res>.001){
                let grit=grainPlane(n,px,py,shingle.p*2.28,shingle.dx*2.28,shingle.dy*2.28,vec2f(0.));
                let grain=res*dust;
                cobbles.base*=mix(1.,grit.base.x,.96*grain);
                cobbles.normal=normalize(cobbles.normal+.47*grain*(grit.normal-n));
                cobbles.rough=mix(cobbles.rough,grit.rough,.23*grain);
            }
        }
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
// Granite is cut at a smaller scale than an exposed cliff. A negative U
// carries one constant scan offset per block, including the bevels.
fn rockChart(mat:f32,uv:vec2f)->vec4f {
    if(mat!=3.){return vec4f(0.,0.,0.,.22);}
    let offset=select(vec3f(0.),vec3f(uv,uv.y-uv.x*.67),uv.x<0.);
    return vec4f(offset,1.12);
}
fn cliffMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f)->GroundSample {
    let w=pow(abs(n),vec3f(4.));let weights=w/max(.0001,w.x+w.y+w.z);
    let x=scannedGround(n,px,py,p.zy,vec2f(0.),px.zy,py.zy);
    let y=scannedGround(n,px,py,p.xz,vec2f(0.),px.xz,py.xz);
    let z=scannedGround(n,px,py,p.xy,vec2f(0.),px.xy,py.xy);
    return blendGround(blendGround(x,y,weights.y/max(.0001,weights.x+weights.y)),z,weights.z);
}

// Keep broad ripples visible after the individual grains have fallen below a pixel.
struct Deposit { surface:GroundSample, coverage:f32 };
fn bankDeposit(p:vec3f,n:vec3f,px:vec3f,py:vec3f,cover:f32,habitat:vec3f,landing:bool,sky:f32)->Deposit {
    let frost=scene.vegetation.x;
    let tide=p.y+.23*shoreBands(p);
    if(frost<.003 && (habitat.r<.003 || tide>2.36)){return Deposit();}
    let turn=mat2x2f(vec2f(.80,.60),vec2f(-.60,.80));
    let scale=mix(.61,.39,frost);
    let uv=p.xz*scale;
    var grain:vec4f;var wind:vec4f;
    let warp=vec2f(.024*sin(.67*p.x+.81*p.z),.02*sin(1.4*p.z-.79*p.x));
    let coarse=turn*(p.xz*.15+warp);
    if(landing){
        grain=textureSampleGrad(bark,barkSampler,uv,px.xz*scale,py.xz*scale);
        wind=textureSampleGrad(bark,barkSampler,coarse,turn*px.xz*.15,turn*py.xz*.15);
    }else{
        grain=textureSampleGrad(needles,leafSampler,uv,px.xz*scale,py.xz*scale);
        wind=textureSampleGrad(needles,leafSampler,coarse,turn*px.xz*.15,turn*py.xz*.15);
    }
    let patches=.61*valueNoise(p.xz*.51)+.39*valueNoise(p.xz*1.8);
    let drift=n.y+.33*(patches-.5)+.15*(wind.b-.5);
    // Shallower shelves hold snow close to the water. More exposed banks
    // alternate between scoured gravel, slush and higher broken drifts.
    let rim=.028+.54*(.50-valueNoise(p.xz*.155))+.40*(.5-patches)+.26*(1.-n.y);
    let edge=mix(.14+.32*(.5-patches),clamp(rim,-.09,.41),habitat.g);
    let bank=smoothstep(-.20,.235,p.y-edge+.19*(grain.b-.5));
    // Intercepted snowfall, needle fall and warmer root collars leave small
    // sheltered wells around trees. Use the same grain at the broken lip.
    let pore=sky+.14*(grain.b-.5)+.11*(wind.b-.5);
    let shelter=1.-.8*(1.-smoothstep(.08,.53,pore));
    let powder=smoothstep(.41,.68,drift)*bank*shelter;
    // Grains, storm wash and the shelter of the canopy break up the
    // margin between the dry beach and the first pockets of litter.
    let depth=tide+.69*(patches-.51)+.32*(cover-.47)+.37*(grain.b-.5);
    let strand=habitat.r*(1.-smoothstep(1.07,1.64,depth));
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
    if(landing){return Deposit(result,deposit);}
    if(frost>.62){
        // Carve a dark, fractured face into the exposed side of the drift.
        var under=headwallMaterial(p*4.,n,px*4.,py*4.);
        let toe=habitat.g*(1.-smoothstep(.47,1.33,p.y));
        under.base*=mix(vec3f(.59,.67,.76),vec3f(.96,1.,1.09),toe);
        // Ice between grains fills deep crevices in the lower snow edge.
        let slush=toe*smoothstep(-.23,.11,p.y)*(.23+.24*patches);
        under.base=mix(under.base,vec3f(.59,.71,.77)*(1.+.53*grit),slush);
        under.ao=mix(.84*under.ao,1.,slush);
        let split=smoothstep(.13,.46,under.base.r+.22*patches);
        let cliff=blendGround(under,result,smoothstep(.03,.95,deposit+.23*(split-.52)));
        let solid=(1.-toe*(1.-smoothstep(-.12,.19,p.y)))*shelter;
        if(frost>=.94){return Deposit(cliff,solid);}
        // Expose rock continuously while snow accumulates along the river.
        let face=smoothstep(.62,.94,frost);
        let coverage=mix(deposit,1.,face);
        return Deposit(blendGround(result,cliff,face/max(.0001,coverage)),coverage*mix(1.,solid,face));
    }
    return Deposit(result,deposit);
}

struct Crown { leaf:vec4f, normal:vec3f, world:vec3f };
fn crownSt(uv:vec2f)->vec2f {
    return clamp(vec2f(uv.x,1.-uv.y),vec2f(.0015),vec2f(.9985));
}
fn sampleCrown(v:Surface,uv:vec2f,dx:vec2f,dy:vec2f)->Crown{
    let index=floor(v.tree.y);let group=floor(index/FIR_ANGLES)*FIR_ANGLES;
    let next=group+(index-group+1.)%FIR_ANGLES;
    let tile=FIR_TILE;
    // Integrate the fraction covered in each pitch interval. The rows
    // nearest the horizon are closer together than the high-angle views.
    let pitch=abs(v.inclination);
    let start=vec3f(0.,FIR_PITCH.xy);
    let weights=clamp((pitch-start)/(FIR_PITCH-start),vec3f(0.),vec3f(1.));
    let inclination=.5*(FIR_ROWS-1.)+sign(v.inclination)*dot(weights,vec3f(1.));
    // Near the trunk axis all compass bearings meet in a single captured
    // crown. Its texture rotates back by the full card angle in the vertex.
    let pole=firPoleWeight(v.inclination);
    let footprint=max(length(dx),length(dy));
    let distant=smoothstep(.033,.14,footprint);
    // Keep intermediate angles on the close silhouette. At small sizes
    // avoid fetching four directions when a single view already resolves it.
    let economical=scene.vegetation.y<.9;
    let transition=select(distant,smoothstep(.006,.046,footprint),economical);
    let azimuthDead=.39*transition;
    let t=clamp((fract(v.tree.y)-azimuthDead)/(1.-2.*azimuthDead),0.,1.);
    let blendAzimuth=t>0. && t<1. && pole<1.;
    let dead=select(.27,.385,economical)*transition;
    let elevation=clamp((fract(inclination)-dead)/(1.-2.*dead),0.,1.);
    let row=min(FIR_ROWS-1.,floor(inclination)+select(0.,1.,elevation>=1.));
    let blend=elevation>0. && elevation<1. && row<FIR_ROWS-1.;
    let profile=floor(index/FIR_ANGLES);
    let atlasRow=floor(profile/FIR_COLUMNS)*FIR_ROWS+row;
    let atlasCol=(profile%FIR_COLUMNS)*FIR_ANGLES;
    let vertical=(vec2f(FIR_COLUMNS*FIR_ANGLES,2.*profile+select(0.,1.,v.inclination>0.))+crownSt(v.crownUv.zw))*tile;
    // Align lower and upper rows independently before filtering their coverage.
    var baseUv=uv;var nextUv=v.crownUv.xy;var deltaY=1.;
    if(v.crownUv.w< -2.){
        let aligned=(uv-.5)/max(.6,1.+(uv.y-.5)*v.crownUv.z);
        let heights=clamp(.5+aligned.y*v.crownUv.xy,vec2f(.0015),vec2f(.9985));
        baseUv=vec2f(.5+aligned.x,select(heights.x,heights.y,elevation>=1.));
        nextUv=baseUv;
        deltaY=1.+heights.x-heights.y;
    }
    let primary=(vec2f(atlasCol+select(index,next,t>=1.)-group,atlasRow)+crownSt(select(baseUv,nextUv,t>=1.)))*tile;
    let a=select(primary,vertical,pole>=1.);
    let b=(vec2f(atlasCol+next-group,atlasRow)+crownSt(nextUv))*tile;
    let perView=tile*vec2f(1.,-1.)*min(1.,.16/max(.001,footprint));
    let gx=dx*perView;let gy=dy*perView;
    var base=textureSampleGrad(cedar,woodSampler,a,gx,gy);
    if(blendAzimuth){base=mix(base,textureSampleGrad(cedar,woodSampler,b,gx,gy),t);}
    let up=vec2f(0.,tile.y*deltaY);
    if(blend){
        var upper=textureSampleGrad(cedar,woodSampler,a+up,gx,gy);
        if(blendAzimuth){upper=mix(upper,textureSampleGrad(cedar,woodSampler,b+up,gx,gy),t);}
        base=mix(base,upper,elevation);
    }
    if(pole>0. && pole<1.){
        let top=textureSampleGrad(cedar,woodSampler,vertical,gx,gy);
        base=mix(base,top,pole);
    }
    // Preserve the slender trunk and leader without thickening the ends of the boughs.
    let spine=1.-smoothstep(.012,.049,abs(uv.x-.5));
    let leader=(1.-smoothstep(.29,.68,pitch))*spine*smoothstep(.207,.319,abs(uv.y-.5));
    // Filtering and angle interpolation thin the boughs as the mesh hands
    // off to the captures. At a distance their edges merge instead.
    let oblique=smoothstep(.085,.96,pitch)*(1.-pole);
    let broad=mix(.397-.098*oblique,.472,smoothstep(.008,.022,footprint));
    let edge=mix(broad,mix(.562,.37,distant),smoothstep(.018,.046,footprint));
    // Even a visible tree can have a trunk narrower than a texel. Keep
    // a pixel of filtered coverage along the stem without widening twigs.
    let pixel=length(vec2f(dx.x,dy.x));
    let axis=1.-smoothstep(.486,.68,abs(uv.x-.5)/max(.027,pixel));
    let trunk=axis*(1.-smoothstep(.85,1.29,pitch));
    let wood=mix(.209,.041,smoothstep(.008,.057,pixel))+.049*leader;
    let cutoff=mix(edge-.17*leader,wood,trunk);
    // Discard demotes the invocation. Return explicitly so masked pixels skip
    // the normal atlas and lighting after translation to browser shaders.
    if(base.a<cutoff){return Crown();}
    var surface=textureSampleGrad(reflection,lakeSampler,a,gx,gy);
    if(blendAzimuth){surface=mix(surface,textureSampleGrad(reflection,lakeSampler,b,gx,gy),t);}
    if(blend){
        var upper=textureSampleGrad(reflection,lakeSampler,a+up,gx,gy);
        if(blendAzimuth){upper=mix(upper,textureSampleGrad(reflection,lakeSampler,b+up,gx,gy),t);}
        surface=mix(surface,upper,elevation);
    }
    if(pole>0. && pole<1.){surface=mix(surface,textureSampleGrad(reflection,lakeSampler,vertical,gx,gy),pole);}
    surface/=base.a;
    let local=surface.rgb*2.-1.;
    let horizontal=vec2f(v.tree.z*local.x-v.tree.w*local.z,v.tree.w*local.x+v.tree.z*local.z);
    let normal=normalize(vec3f(horizontal.x,local.y,horizontal.y));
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
    let upperCover=vec2f(scene.debugLight.y*scene.weather.x,scene.weather.y);
    if(night>=1.){sky=nightSky(ray,mu,direct);}
    else if(night<=0.){
        let air=clearAtmosphere(ray,sun,morning,direct,eye.y);
        sky=upperSky(air,ray,sun,eye,scene.eyeTime.w,upperCover,direct)+3.25*solarDisc(mu)*scene.sunRadiance.rgb;
    }
    else{
        // Sweep the disc below the horizon while the last light fades. The
        // moon stays fixed in the direction of the cached night shadows.
        let setting=normalize(vec3f(sun.x,sun.y-.59*night,sun.z));
        let day=1.-night;
        let air=clearAtmosphere(ray,setting,morning,direct,eye.y);
        let glow=upperSky(air,ray,setting,eye,scene.eyeTime.w,upperCover,direct)*(day*day*day);
        let disc=solarDisc(dot(ray,setting))*scene.sunRadiance.rgb*(3.25*(1.-smoothstep(.46,.6,night)));
        sky=glow+disc+nightSky(ray,mu,direct)*smoothstep(.55,1.,night);
    }
    let flash=vec3f(.65,.81,1.1)*scene.illumination.w*pow(max(0.,dot(ray,normalize(vec3f(.03,.23,-1.)))),9.);
    let daylight=aerial(sky+flash,eye+ray*CLOUD_REACH);
    if(immersion()==0.){return vec4f(daylight,1.);}
    return vec4f(mix(daylight,underwaterLight(ray,96.),waterline(ray)),1.);
}
fn foliageIrradiance(world:vec3f,normal:vec3f,cover:f32,understory:bool,transmission:f32)->vec3f{
    let sun=sunlight();let visibility=terrainShadow(world,normal);
    let up=.5+.5*normal.y;
    let skyIrr=mix(select(vec3f(.49,.64,.82),vec3f(.59,.71,.91),scene.sunDirection.w>.25),
                   vec3f(.22,.39,.663),scene.vegetation.x);
    let canopyFill=mix(vec3f(.36,.40,.30),skyIrr,.28+.72*up);
    let ndl=dot(sun,normal);
    let transmitted=max(0.,-ndl)*(.26+.24*pow(max(0.,dot(sun,normalize(world-eyePosition()))),3.));
    // Grass and the low broadleaf canopy are adjacent to the scanned
    // ground. Use its diffuse energy scale, including transmitted light.
    let scatter=select(.055+.74*max(0.,ndl)+transmitted,
        .023+.329*max(0.,ndl)+(.59+.39*transmission)*transmitted,understory);
    let probe=localIrradiance(world,normal,cover);
    var sky=canopyFill*scene.exterior.rgb;
    if(understory){
        sky*=.65;
        if(scene.sunRadiance.w>=0.){sky=mix(sky,skyIrradiance(normal),.63);}
        // Thin tips collect light from the other side of the blade too.
        // The same horizon and canopy occlusion attenuate both hemispheres.
        let back=mix(vec3f(.36,.40,.30),skyIrr,1.-.72*up);
        sky+=transmission*.255*back*scene.exterior.rgb;
    }
    return sky*probe.a+scene.sunRadiance.rgb*cloudLight(world)*(scatter*visibility+probe.rgb)
        +flashlight(world,normal,normalize(eyePosition()-world),vec3f(1.),0.,.91);
}
fn foliageAir(world:vec3f,lit:vec3f)->vec3f{
    let haze=1.-exp(-length(eyePosition()-world)*.000125);
    return aerial(mix(lit,vec3f(.24,.30,.34)*scene.exterior.rgb,haze*.42),world);
}
// Mips combine many small shoots. Keep gaps open at medium range before
// compensating for the lost subpixel silhouette in the far field.
fn needleCutoff(p:vec3f)->f32{
    return mix(.355,.195,smoothstep(11.,44.,distance(eyePosition(),p)));
}
// Landing boughs use the same samples in the opaque and translucent passes.
// Only the Full main view draws the narrow band of fractional leaf edges.
const BOUGH_LOW=.083;
const BOUGH_OPAQUE=.462;
fn boughEdge(p:vec3f)->f32 {
    if(scene.passInfo.x!=0. || scene.vegetation.y<=1. || scene.flue.w>.5 || immersion()>0.){return 0.;}
    return 1.-smoothstep(6.,14.,distance(eyePosition(),p));
}
// Resolve four subpixels on a broad leaf or a line of four samples on a
// foreshortened spray. Merge into the normal anisotropic taps at the far edge.
// Average thresholded coverage separately from alpha-weighted pigment so
// a pale sky can still show through between needles in the same pixel.
fn boughTexel(p:vec3f,uv:vec2f,dx:vec2f,dy:vec2f,amount:f32)->vec4f {
    if(amount<=0.){return plantTexel(uv,dx,dy);}
    let tapScale=mix(1.,.512,amount);
    let atlas=vec2f(1.,1./3.);
    let st=uv*atlas;let gx=dx*atlas;let gy=dy*atlas;
    let f=grainFilter(textureDimensions(needles,0),gx,gy);
    let split=clamp(length(f.axis)/max(.00001,sqrt(dot(gx,gx)+dot(gy,gy))),0.,1.);
    let u=mix(gx,f.axis,split);let v=mix(gy,f.dy,split);
    let wide=.25*u;let slim=.25*v;
    let ax=mix(.375*f.axis,wide*(1.+.5*split)+slim*(1.-split),amount);
    let ay=mix(.125*f.axis,wide*(1.-.5*split)-slim*(1.-split),amount);
    let gradX=mix(f.dx,u*tapScale*(1.-.5*split),amount);let gradY=mix(f.dy,v*tapScale,amount);
    let a=textureSampleGrad(needles,leafSampler,st-ax,gradX,gradY);
    let b=textureSampleGrad(needles,leafSampler,st+ax,gradX,gradY);
    let c=textureSampleGrad(needles,leafSampler,st-ay,gradX,gradY);
    let d=textureSampleGrad(needles,leafSampler,st+ay,gradX,gradY);
    let sum=a.a+b.a+c.a+d.a;
    let rgb=(a.rgb*a.a+b.rgb*b.a+c.rgb*c.a+d.rgb*d.a)/max(.0001,sum);
    let cutoff=needleCutoff(p);
    let weights=smoothstep(vec4f(cutoff-.15),vec4f(cutoff+.15),vec4f(a.a,b.a,c.a,d.a));
    return vec4f(rgb,mix(.25*sum,cutoff+.25*dot(weights,vec4f(1.))-.5,amount*.85));
}
fn winterCover(world:vec3f,n:vec3f,leaf:vec3f)->vec3f {
    if(scene.vegetation.x<=0.){return leaf;}
    let dryValue=dot(leaf,vec3f(.29,.61,.10));
    let dried=vec3f(1.06,.832,.598)*dryValue;
    // Powder holds in pockets on upward-facing blades. A brighter or
    // more reflective species need not collect any more snow.
    let flakes=valueNoise(world.xz*5.3+world.y*vec2f(1.7,-2.4));
    let mass=.46*n.y+.53*flakes;
    let powder=smoothstep(.39,.837,mass);
    let stiff=mix(dried,vec3f(.51,.606,.74)*(.76+.37*flakes+.22*dryValue),powder);
    return mix(leaf,stiff,scene.vegetation.x);
}
fn foliageLight(world:vec3f,normal:vec3f,albedo:vec3f,cover:f32,fir:bool)->vec4f{
    if(!fir){
        let leaf=winterCover(world,normal,albedo);
        return vec4f(foliageAir(world,leaf*foliageIrradiance(world,normal,cover,true,0.)),1.);
    }
    let snow=snowOnFir(world,normal,albedo);
    let winter=scene.vegetation.x;
    let neutral=dot(albedo,vec3f(.27,.54,.19));
    let colour=mix(albedo,vec3f(neutral),.27)*vec3f(1.05,.90,1.11);
    var spray=colour*mix(vec3f(.90,1.08,.92),vec3f(.52,.557,.686),winter);
    // Ease out the green shoots as the snow settles. A threshold gives a
    // sudden colour change across the whole slope at the first dusting.
    let reach=(1.-winter)*(1.-smoothstep(58.,175.,distance(eyePosition(),world)));
    if(reach>0.){
        let growth=valueNoise(world.xz*1.78+vec2f(.64,-.89)*world.y);
        let tips=smoothstep(.26,.84,growth+.12*normal.y);
        let shoot=mix(vec3f(.32,.43,.58),vec3f(1.42,1.27,.9),tips);
        spray*=mix(vec3f(1.),shoot,reach);
    }
    let surface=mix(spray,vec3f(.397,.489,.612)*(.64+min(.53,albedo.g*3.4)),snow);
    let facing=normalize(normal+vec3f(0.,.78*snow,0.));
    let skylight=foliageIrradiance(world,facing,cover,false,0.);
    return vec4f(foliageAir(world,surface*skylight),1.);
}

struct GrassSurface {
    @builtin(position) clip:vec4f,
    @location(0) world:vec3f,
    @location(1) normal:vec3f,
    @location(2) pigment:vec3f,
    @location(3) tuftScale:f32,
    @location(4) transmission:f32,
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
    let reach=select(select(2.,1.52,scene.passInfo.x==1.)*scene.hullState.w*(.88+.038*v.rotation.x),
            13.4+3.54*v.placement.w,v.rotation.x<0.);
    let height=1.-smoothstep(.71*reach,reach,range);
    let tuft=v.rotation.x<0.;
    var yaw=rot*v.position.xz;
    var size=1.;
    if(tuft){
        let head=v.uv.x;
        let strain=fract(.819*v.rotation.x+v.uv.y*.67);
        let shoot=select(.875+.305*strain,mix(.20,1.12,smoothstep(.48,.63,strain)),head>.5);
        let windward=.925-.075*cs;
        size=shoot*windward;
        yaw*=vec2f(.96+.04*sn,.925+.075*cs);
        if(head>.5){yaw*=size;}
    }
    let burden=scene.vegetation.x;
    let upright=1.-burden*(.66+.17*cs);
    let rest=yaw*v.placement.w*(1.-.21*burden);
    let visibility=windVisibility(v.placement.xz);
    var pressure=0.;
    if(visibility>0.){pressure=windPressure(v.placement.xz+rest,scene.eyeTime.w)*visibility;}
    let fade=select(smoothstep(0.,.5,height),height,tuft);
    let xz=(rest+WIND_AXIS*(pressure*min(.039,.24*flex*v.placement.w*size)*upright))*fade;
    let blade=v.position.y*v.placement.w*size*upright-.016*burden;
    let stem=select(blade*height,-.0125*v.placement.w,tuft && v.position.y<0.);
    o.world=v.placement.xyz+vec3f(xz.x,stem+dot(grade,xz),xz.y);
    let renderY=select(o.world.y,-o.world.y,scene.passInfo.x==1.);
    o.clip=scene.viewProjection*vec4f(o.world.x,renderY,o.world.z,1.);
    let n=surfaceNormal(v.packedNormal);
    let nxz=rot*n.xz-n.y*grade+WIND_AXIS*(.55*v.position.y*n.y*pressure);
    o.normal=normalize(vec3f(nxz.x,n.y,nxz.y));
    let dry=.5+.5*cs;
    var tint=mix(vec3f(.82,.97,.82),vec3f(1.09,1.02,.91),dry);
    if(tuft){
        let straw=.5+.21*cs+.29*sin(dot(v.placement.xz,vec2f(.39,-.66))+.34*sn);
        let tip=smoothstep(.012,.123,v.position.y);
        tint=mix(vec3f(.80,.944,.86),vec3f(1.12,.985,.86),straw)*mix(.845,select(.998,.85,v.uv.x>.5),tip);
    }
    o.pigment=linear(v.paint.rgb*tint);
    o.tuftScale=select(0.,size*height*(1.-.21*burden),tuft);
    o.transmission=select(0.,smoothstep(.005,.113,v.position.y)*(1.-burden),tuft);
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
    if(detailLight>0.){light=mix(light,foliageIrradiance(v.world,n,standCover(v.world),v.tuftScale>0.,v.transmission),detailLight);}
    let color=foliageAir(v.world,winterCover(v.world,n,v.pigment)*light);
    if(scene.flue.w>.5 || scene.passInfo.x==1.){return vec4f(color,min(1.,sqrt(range/32768.)));}
    return vec4f(color,1.);
}

const SEDGE_OPAQUE:f32=.92;
const SEDGE_DISTANT:f32=.29;
fn sedgeEdgeWeight(world:vec3f)->f32 {
    return 1.-smoothstep(3.,6.,distance(world,scene.eyeTime.xyz));
}
@vertex fn sedgeVertex(v:Input)->Surface {
    if(round(255.*v.paint.a)==46. && v.rotation.x<0.){
        // Panicles store the cross section axis as a normal and signed
        // half-width in centimetres around U=1. Bend their centre line once
        // and integrate the projected width of the stalk over a pixel.
        var shoot=v;
        let side=(v.uv.x-1.)*.01;
        shoot.position-=surfaceNormal(v.packedNormal)*side;
        let hair=grassSurface(shoot);
        let width=side*v.placement.w*hair.tuftScale;
        var o:Surface;
        let centre=hair.world;
        let eye=normalize(eyePosition()-centre);
        let axis=centre-v.placement.xyz;
        let tangent=vec3f(axis.x,max(.035,axis.y),axis.z);
        let across=normalize(cross(tangent,eye)+vec3f(.000001,0.,0.));
        let pixel=max(.00001,abs(hair.clip.w)/scene.hullState.w);
        let reach=sign(width)*(abs(width)+.5*pixel);
        o.world=centre;
        o.clip=scene.viewProjection*vec4f(centre+across*reach,1.);
        o.uvMaterial=vec3f(reach/pixel,abs(width)/pixel,46.);
        o.tint=hair.pigment*vec3f(1.20,1.12,1.03);
        o.normal=normalize(vec3f(eye.x,.41,eye.z)+.36*hair.normal);
        return o;
    }
    return sedgeLight(transformSurface(v,false),v.uv.x);
}
@vertex fn worldSedgeVertex(v:WorldVertex)->Surface { return sedgeLight(worldSurface(v),v.uv.x); }
fn sedgeLight(surface:Surface,u:f32)->Surface {
    var o=surface;
    // Broad fans share incoming light across each curved section. The individual
    // leaf textures and their fractional coverage are still resolved per pixel.
    if(u < -4.5){o.lodPlane=foliageIrradiance(o.world,o.normal,standCover(o.world),true,0.);}
    return o;
}
fn fernPigment(leaf:vec3f)->vec3f {
    return mix(vec3f(dot(leaf,vec3f(.27,.62,.11))),leaf,.67);
}
fn sedgeColor(v:Surface,leaf:vec3f)->vec3f {
    var light=v.lodPlane;
    if(v.uvMaterial.x > -4.5){light=foliageIrradiance(v.world,normalize(v.normal),standCover(v.world),true,0.);}
    var pigment=leaf;
    if(fernChart(v.uvMaterial.x)){pigment=fernPigment(leaf);}
    let color=winterCover(v.world,normalize(v.normal),linear(v.tint*pigment));
    return foliageAir(v.world,color*light);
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
    let dx=dpdx(uv);let dy=dpdy(uv);
    if(floor(v.uvMaterial.z+.5)==46.){
        let coverage=clamp(uv.y+.5-abs(uv.x),0.,min(1.,2.*uv.y));
        if(coverage<=.016){discard;return vec4f(0.);}
        let color=foliageLight(v.world,normalize(v.normal),v.tint,standCover(v.world),false);
        return vec4f(color.rgb,coverage);
    }
    if(floor(v.uvMaterial.z+.5)==4.){
        let coverage=boughEdge(v.world);
        if(coverage==0.){discard;return vec4f(0.);}
        let leaf=boughTexel(v.world,uv,dx,dy,coverage);
        let edge=mix(needleCutoff(v.world),BOUGH_OPAQUE,coverage);
        if(leaf.a<=BOUGH_LOW || leaf.a>=edge || insideCabin(v.world)){discard;return vec4f(0.);}
        let tint=v.tint*leaf.rgb*vec3f(.90,.96,.90);
        let color=foliageLight(v.world,normalize(v.normal),linear(tint),0.,true);
        return vec4f(color.rgb,coverage*(leaf.a-BOUGH_LOW)/(edge-BOUGH_LOW));
    }
    let leaf=plantTexel(uv,dx,dy);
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
    return all(abs(cabinPlan(p))<vec2f(2.99,3.19));
}
// Only opaque needles on the instanced tree meshes (material 31) enter
// this pass. Match their coverage, wind and transition to the distant card.
@fragment fn crownDepthFragment(v:Surface)->@location(0) vec4f {
    let uv=v.uvMaterial.xy;let dx=dpdx(uv);let dy=dpdy(uv);
    if(insideCabin(v.world) || lodPattern(v)<v.tree.x){discard;}
    if(plantTexel(uv,dx,dy).a<needleCutoff(v.world)){discard;}
    return vec4f(0.);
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
        let coverage=select(0.,boughEdge(v.world),raw==4.);
        let leaf=boughTexel(v.world,uv,dx,dy,coverage);
        let threshold=needleCutoff(v.world);
        if(leaf.a<mix(threshold,BOUGH_OPAQUE,coverage)){discard;return vec4f(0.);}
        normal=normalize(v.normal);pigment=v.tint*leaf.rgb*vec3f(.90,.96,.90);
    }
    // Share one lighting and mist evaluation across the mesh and the directional card.
    let color=foliageLight(world,normal,linear(pigment),0.,true);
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
    let detailed=raw==35. || raw==38. || raw==39. || (raw==37. && v.tree.y>.5);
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
    // Roof boards and the thin outer lips of the shakes are two-sided.
    if(mat==1. || mat==18.){return select(n,-n,dot(n,eyePosition()-v.world)<0.);}
    return n;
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
// Fractions of sky and direct sunlight that reach the soil, respectively.
fn groundExposure(v:Surface,px:vec3f,py:vec3f,mat:f32)->vec2f {
    if(scene.surveyHeights.w>.5 && scene.debugLight.z>.5){
        var roots=LANDING_ROOTS;
        if(mat==17.){roots=NORTHERN_ROOTS;}
        let site=v.world.xz-roots.origin;
        // Stay inside the tile even for long grazing footprints near its edge.
        let guard=max(.25,max(length(px),length(py)));
        if(all(min(site,roots.extent-site)>vec2f(guard))){
            let uv=(site+roots.offset)/ROOT_SPAN;
            let sky=textureSampleGrad(geology,stoneSampler,uv,px.xz/ROOT_SPAN,py.xz/ROOT_SPAN).a;
            let bed=v.world.zx-GRAVEL_ROOTS.origin;
            let edge=min(bed,GRAVEL_ROOTS.extent-bed);
            if(mat==2. && guard<.5 && all(edge>vec2f(guard))){
                let fine=(bed*GRAVEL_SCALE+GRAVEL_ROOTS.offset)/ROOT_SPAN;
                let scale=GRAVEL_SCALE/ROOT_SPAN;
                let detail=textureSampleGrad(geology,stoneSampler,fine,px.zx*scale,py.zx*scale).a;
                let weight=smoothstep(guard,guard+.35,min(edge.x,edge.y))*(1.-smoothstep(.25,.5,guard));
                // Sample up the light ray by the projected height of a loose pebble.
                // Use the larger shadow maps for longer contacts.
                let sun=sunlight();
                let height=.029/max(.38,dot(sun,normalize(v.normal)));
                let ray=textureSampleGrad(geology,stoneSampler,fine+sun.zx*(scale*height),px.zx*scale,py.zx*scale).a;
                let ambient=min(sky,detail*detail);
                let direct=min(.53+.47*sky,mix(.11,1.,min(ray,detail)*min(ray,detail)));
                return mix(vec2f(sky,.53+.47*sky),vec2f(ambient,direct),weight);
            }
            return vec2f(sky,.53+.47*sky);
        }
    }
    return vec2f(1.);
}
// Light the stones in the same refracted sun column as their patch of lakebed.
// A wet highlight from a water-air interface does not persist below the water.
fn diveLight(p:vec3f,n:vec3f,albedo:vec3f,ao:f32,footprint:f32)->vec3f {
    let depth=max(0.,-p.y);
    let light=waterSun();
    let direct=scene.sunRadiance.rgb*max(dot(n,light),0.)*bedSunlight(p)/PI;
    let sky=vec3f(.28,.43,.51)*scene.exterior.rgb*(.62+.38*n.y);
    let focus=caustics(p,footprint)*(1.-smoothstep(5.,15.,depth));
    let down=exp(-depth*vec3f(.205,.072,.053)/light.y);
    return throughWater(albedo*ao*(sky+direct*(1.+focus))*down,p);
}
// The fish pass only covers travel from the sun to the animal. The water
// surface accounts for the return path, including the interface reflection.
fn troutLight(p:vec3f,normal:vec3f,sight:vec3f,albedo:vec3f,
              rough:f32,metal:f32,foot:f32,fin:bool)->vec3f {
    let depth=max(0.,-p.y);
    let light=waterSun();
    // A smooth flank can have a slightly back-facing normal at the outline.
    // Only the thin, two-sided fin membranes need their lighting flipped.
    let n=select(normal,-normal,fin && dot(sight,normal)<0.);
    let irradiance=scene.sunRadiance.rgb*bedSunlight(p);
    let focus=caustics(p,foot)*(1.-smoothstep(5.,15.,depth));
    let down=exp(-depth*vec3f(.205,.072,.053)/light.y);
    let sun=pbrLightContribution(n,sight,light,albedo,metal,rough,irradiance);
    let sky=vec3f(.28,.43,.51)*scene.exterior.rgb*(.62+.38*n.y);
    var bounce=vec3f(0.);
    let q=(p.xz-scene.localMaps.zw)/LOCAL_BED_RADIUS;
    let extent=max(abs(q.x),abs(q.y));
    if(scene.debugLake.w>.5 && extent<1.){
        let bed=localBed(cedar,woodSampler,p,q);
        let gap=max(.0,p.y+17.*bed.a-1.);
        let transmit=exp(-gap*vec3f(.56,.23,.17));
        let lightAtBed=vec3f(.28,.43,.51)*scene.exterior.rgb+irradiance*(light.y/PI);
        let floor=linear(bed.rgb)*lightAtBed;
        bounce=mix(vec3f(.012,.065,.081)*scene.exterior.rgb,floor,transmit);
        bounce*=.5*(1.-n.y)*(1.-smoothstep(.85,.998,extent));
    }
    // Translucent fin rays scatter light from behind. The rest of the
    // flank picks up a broad reflection of the sky inside Snell's window.
    let back=select(.0,.34*max(.0,-dot(n,light)),fin);
    let ray=reflect(-sight,n);
    let window=smoothstep(.66-.56*rough,.66+.56*rough,ray.y);
    let sheen=mix(vec3f(.007,.147,.198),vec3f(.72,.87,.96),window)*scene.exterior.rgb;
    let film=mix(vec3f(.018),albedo,metal)*sheen;
    let shaft=sun+back*albedo*irradiance/PI;
    let lit=(albedo*(sky+bounce)+film+shaft*(1.+focus))*down;
    if(scene.passInfo.x<-.5){return lit;}
    return throughWater(lit,p);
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
    let base=riverGravel(p,mix(scan.base,sedimentTint(p),sand*.74),select(0.,v.tint.g,mat==17.));
    let albedo=linear(base)*mix(vec3f(.69,.75,.65),vec3f(1.27,1.12,.91),silt);
    return diveLight(p,scan.normal,albedo,scan.ao*groundExposure(v,px,py,mat).x,footprint);
}
// Lichen and moss compete with needles and mineral fines in breaks in the canopy.
fn bankSoil(p:vec3f,n:vec3f,cover:f32,surface:GroundSample,highland:f32)->GroundSample {
    var sample=surface;
    let pooling=valueNoise(p.xz*.42);
    let grit=valueNoise(p.xz*1.63);
    let wash=1.-smoothstep(.32,1.37,p.y+.44*(pooling-.5)+.33*(grit-.5));
    let mineral=riverGravel(p,sample.base,wash);
    let grey=dot(mineral,vec3f(.27,.58,.15));
    let shelter=.52*pooling+.27*grit+.27*n.y-.16*cover;
    let moss=smoothstep(.38,.77,shelter+.14*(grey-.4));
    let turf=grey*mix(vec3f(.87,.744,.634),vec3f(.61,.74,.45),moss);
    let needles=mix(mineral*.66,turf,.71);
    sample.base=mix(sample.base,mix(needles,mineral,wash),highland);
    sample.ao*=1.-highland*(1.-wash)*(.17*cover+.08*(1.-grit));
    return sample;
}
// Lighting and parallax share one weathered tread. Measure erosion from the
// unshifted surface so the gravel edge stays in place at grazing angles.
fn wornTrail(p:vec3f,n:vec3f,tread:f32)->f32 {
    if(tread<=.003 || n.y<=.64){return 0.;}
    let cluster=valueNoise(.94*p.xz+vec2f(4.2,11.));
    let scatter=valueNoise(4.36*p.xz+cluster);
    let edge=tread*(1.-tread);
    let exposed=tread+edge*(1.76*(cluster-.65)+2.28*(scatter-.61));
    return smoothstep(.14,.975,exposed)*smoothstep(.64,.92,n.y);
}
// Moss beds and needle duff collect above the winter strand.
fn woodland(p:vec3f,n:vec3f,px:vec3f,py:vec3f,cover:f32,soil:GroundSample)->GroundSample {
    let cluster=valueNoise(.39*p.xz);
    let breaks=valueNoise(p.xz*1.72+.35*cluster);
    let litter=dot(soil.base,vec3f(.25,.62,.13));
    let hollows=.52*cluster+.30*breaks+.15*cover+.39*(n.y-.86);
    // Keep the redder, exposed wood distinct from the cool moss below it.
    let woody=smoothstep(.016,.202,soil.base.r-soil.base.g);
    let tufts=smoothstep(.34,.79,hollows+.12*(litter-.39)-.063*woody+.13*(soil.ao-.86));
    let duff=mix(soil.base,litter*vec3f(1.057,.918,.743),.6);
    let moss=litter*vec3f(.715,.838,.509);
    let albedo=mix(duff,moss,tufts*(1.-.48*woody));
    var floorSoil=soil;
    let wet=smoothstep(.76,1.62,p.y+cluster*.31);
    let weight=wet*(.49+.43*cover)*(.73+.27*tufts);
    floorSoil.base=mix(soil.base,albedo,weight);
    floorSoil.base*=1.+wet*(.28*(breaks-.48)+.23*(cluster-.44));
    floorSoil.rough=mix(soil.rough,.916,weight*tufts*(1.-.56*woody));
    // Beneath the canopy the fine needles and broken twigs sit above the
    // blended topsoil. Use their local relief without repeating a stain.
    let near=1.-smoothstep(.011,.047,max(length(px),length(py)));
    let mulch=near*wet*(.64+.44*cover)*(.96-.22*tufts);
    if(mulch>.005){
        let basis=mat2x2f(vec2f(.41,.53),vec2f(-.53,.41));
        let grain=grainPlane(n,px,py,basis*p.xz,basis*px.xz,basis*py.xz,vec2f(0.,1.));
        floorSoil.base*=mix(1.,grain.base.x,mulch);
        floorSoil.normal=normalize(floorSoil.normal+.83*mulch*(grain.normal-n));
        floorSoil.ao*=1.-.63*mulch*(1.-grain.ao);
        floorSoil.rough=mix(floorSoil.rough,grain.rough,.31*mulch);
    }
    return floorSoil;
}
fn shoreMaterial(v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f,mat:f32,shingle:BankChart,sky:f32)->GroundSample {
    let n=sceneryNormal(v,mat);
    let cover=standCover(v.world);
    let materialPoint=v.world+shift.world;
    var material:GroundSample;
    let rockWeight=select(select(0.,1.-smoothstep(.46,.87,n.y),mat==2.),1.,mat==3.);
    if(rockWeight<1.){
        var drift:Deposit;
        if(mat==17.){drift=bankDeposit(materialPoint,n,px,py,cover,v.tint,false,sky);}
        // One call site keeps drivers from expanding the entire pebble and meadow
        // filter in each branch, even where sand or snow covers only part of a texel.
        if(drift.coverage>=1.){material=drift.surface;}
        else{
            let roots=select(0.,rootBed(v.tint.g),mat==2.);
            material=groundMaterial(materialPoint,n,px,py,cover,roots,shingle);
            if(mat==17. && v.tint.g>0.){
                material=bankSoil(materialPoint,n,cover,material,v.tint.g);
            }
            if(mat==17. && v.tint.r>.01 && materialPoint.y>.54){
                let bed=woodland(materialPoint,n,px,py,cover,material);
                material=blendGround(material,bed,v.tint.r);
            }
            if(drift.coverage>0.){material=blendGround(material,drift.surface,drift.coverage);}
        }
    }
    if(rockWeight>0.){
        let chart=rockChart(mat,v.uvMaterial.xy);
        let cliff=cliffMaterial(materialPoint*chart.w+chart.xyz,n,px*chart.w,py*chart.w);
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
    if(mat==2. && v.world.y>.16){
        // Slumped soil and dark joint faces under the surface layer of gravel.
        let above=smoothstep(.16,.54,v.world.y);
        let ledge=max(.54*(1.-v.tint.r),1.-smoothstep(.59,.96,n.y));
        let stain=valueNoise(v.world.xz*1.134+.54*v.world.y);
        let weathering=smoothstep(.34,.76,stain);
        let dry=mix(vec3f(.455,.498,.537),vec3f(.711,.774,.815),weathering);
        material.base*=mix(vec3f(1.),dry,above*(.48+.52*ledge));
        let crease=(1.-smoothstep(.56,.98,n.y))*above;
        if(crease>.001){
            let moss=smoothstep(.31,.84,stain+.27*(1.-v.tint.g));
            let color=mix(vec3f(.81,.788,.727),vec3f(.59,.743,.47),moss);
            material.base*=mix(vec3f(1.),color,crease);
            let grit=mineralGrain(material,materialPoint,n,px,py,1.,.47);
            material=blendGround(material,grit,crease);
        }
        material.rough=clamp(material.rough-.17*above*ledge*(1.-weathering),.31,.97);
    }
    var treadWeight=0.;
    if(mat==2.){treadWeight=wornTrail(v.world,n,v.tint.r);}
    if(treadWeight>0.) {
        let trailUv=materialPoint.xz/1.40;
        let tx=px.xz/1.40;let ty=py.xz/1.40;
        let gravel=floorPanel(trailUv,tx,ty,1.,false).rgb;
        let m=floorPanel(trailUv,tx,ty,1.,true);
        // Fine dust compacts in the tread. Loose grit collects against the
        // bank and remains in hollows after the fine fraction washes out.
        let soilTone=valueNoise(materialPoint.xz*.72);
        let run=valueNoise(materialPoint.xz*vec2f(3.71,1.63)+soilTone);
        let grit=.64*run+.36*soilTone;
        let rim=1.-v.tint.r;
        let fraction=smoothstep(.29,.81,grit+.37*rim);
        let uv=materialPoint.xz/1.12;
        let gritLayer=scannedGround(n,px,py,uv,vec2f(1.),px.xz/1.12,py.xz/1.12);
        let dusty=gravel*vec3f(.617,.609,.584)*(.724+.342*soilTone+.173*m.a);
        let tread=GroundSample(dusty,bump(n,px,py,tx,ty,(m.rg*2.-1.)*vec2f(-1.36,1.36)),m.b,mix(.21,1.,m.a),1.);
        var path=blendGround(tread,gritLayer,.17+.58*fraction);
        let wet=smoothstep(.62,.98,grit+.085*rim);
        path.base*=1.-.28*wet;
        path.rough=clamp(path.rough-.22*wet,.326,.97);
        material=blendGround(material,path,treadWeight);
    }
    return material;
}

fn masonryCatch(p:vec3f,up:f32)->f32 {
    // Warm joints are too narrow to carry a band of snow. Only the coping catches it.
    if(p.y>4. && distance(p.xz,scene.flue.xz)<1.){
        return smoothstep(-.051,-.024,p.y-scene.flue.y)*smoothstep(.64,.975,up);
    }
    return smoothstep(.64,.95,up)*smoothstep(.04,.25,p.y)*(1.-.89*approachTraffic(p.xz,.01).x);
}

// Distance across and along the trampled path. A quarter-turn connects
// the approach to the pier, so packing and boot marks continue around it.
fn pierTrail(p:vec2f)->vec4f {
    let bend=vec2f(PIER.x+.5*PIER.z,RAMP_Z)-.70;
    let r=p-bend;
    let arc=max(r,vec2f(0.));
    let crossTrack=length(arc)+min(max(r.x,r.y),0.)-.70;
    let station=bend.x+min(0.,r.x)-min(0.,r.y)+.70*atan2(arc.x,max(.0001,arc.y));
    return vec4f(crossTrack,station,-turnPrint(arc));
}

// xy measure traffic and local compaction. zw point towards the
// impression in world space, including the rising rim outside the sole.
fn packedSnow(path:vec4f,drift:f32,pixel:f32)->vec4f {
    let stride=floor((path.y+.302)/.625);
    let a=valueHash(vec2f(12.,stride))-.5;
    let b=valueHash(vec2f(stride,-76.))-.5;
    let offset=.096*sin(path.y*1.76)+.06*sin(path.y*.85);
    let crossTrack=path.x-offset;
    let along=path.y-stride*.625-.16*a;
    let side=select(-1.,1.,stride%2.==0.);
    let yaw=.13*side+.29*b;
    let foot=crossTrack-.098*side-.067*b-along*yaw;

    let heel=along< -.0405;
    let q=vec2f(foot,along+select(-.059,.098,heel));
    let radius=select(.038,.021,heel);
    let size=select(vec2f(.052-.011*smoothstep(.015,.084,-q.y),.087),vec2f(.043,.045),heel);
    let delta=abs(q)-size+radius;
    let g=max(delta,vec2f(0.));
    let dist=length(g)+min(0.,max(delta.x,delta.y))-radius-.013*drift;
    let soften=min(.05,pixel)*.47;
    let print=1.-smoothstep(-.011-soften,.01+soften,dist);
    let scuff=1.-smoothstep(-.012,.062,dist);
    let trail=1.-smoothstep(.11,.528,abs(crossTrack)+.26*drift);
    let stop=1.-smoothstep(11.73,12.4,path.y);
    let traffic=(.463*trail+.091*scuff+(.192+.114*b)*print)*stop;

    // Wind fills the arch first. A few transverse lugs leave snow packed
    // at different depths. Filter them out before they fall below a pixel.
    let grooves=sin(213.*(along-.46*abs(foot)));
    let visible=(1.-smoothstep(.003,.014,pixel))*print;
    let depth=print-.22*visible*smoothstep(.19,.87,grooves);
    let dir=sign(q)*g*inverseSqrt(max(.000001,dot(g,g)));
    let tangent=yaw+.169*cos(path.y*1.76)+.051*cos(path.y*.85);
    let dd=dir.x*vec2f(-path.w,path.z)+(dir.y-tangent*dir.x)*path.zw;
    let edge=1.-smoothstep(.003,.022+soften,abs(dist));
    let lip=1.-smoothstep(.0,.019+soften,abs(dist-.024));
    let arch=smoothstep(.0,.019,abs(along+.0405));
    let relief=(.82*edge-.245*lip)*arch*stop*(1.-smoothstep(.006,.041,pixel));
    return vec4f(traffic,depth*stop,-relief*dd);
}

fn turnPrint(q:vec2f)->vec2f {
    return vec2f(-q.y,q.x)*inverseSqrt(max(.00001,dot(q,q)));
}

// Continue the pier's signed distance into the freight house, using the
// centre line of the gravel approach. Round both bends with tangent arcs
// so the stride stays continuous across the stone sill and the loading lip.
fn approachTrail(p:vec2f)->vec4f {
    let ramp=vec2f(-1.55,RAMP_Z);
    let apron=vec2f(-13.,12.5);
    let d=normalize(ramp-apron);
    let along=dot(p-ramp,d);
    let across=dot(p-ramp,vec2f(-d.y,d.x));
    let endRadius=1.43;
    let startRadius=1.14;
    let endCut=endRadius*(-d.y)/(1.+d.x);
    let startCut=startRadius*d.x/(1.-d.y);
    let endX=ramp.x+endCut;
    if(p.x>=endX){return vec4f(p.y-ramp.y,p.x,1.,0.);}
    if(along>=-endCut){
        let q=p-vec2f(endX,ramp.y+endRadius);
        return vec4f(endRadius-length(q),endX-endRadius*atan2(-q.x,max(.0001,-q.y)),turnPrint(q));
    }
    let start=startCut-distance(apron,ramp);
    let angle=atan2(-d.y,d.x);
    let station=endX-endRadius*angle+endCut;
    if(along>=start){return vec4f(across,station+along,d);}
    let z=apron.y+startCut;
    let gate=station+start-startRadius*(1.570796-angle);
    if(p.y>=z){return vec4f(p.x-apron.x,gate+z-p.y,0.,-1.);}
    let q=p-vec2f(apron.x+startRadius,z);
    return vec4f(startRadius-length(q),gate+startRadius*atan2(-q.y,max(.0001,-q.x)),turnPrint(q));
}

fn approachTraffic(p:vec2f,pixel:f32)->vec4f {
    if(p.y<3.98 || p.x> .31 || p.x< -13.92 || p.y>15.42){return vec4f(0.);}
    let path=approachTrail(p);
    if(abs(path.x)>.79){return vec4f(0.);}
    let grain=valueNoise(p*62.4)-.5;
    let powder=.72*(valueNoise(p*2.47)-.5)+.86*grain;
    return packedSnow(path,powder,pixel);
}

// Catch surfaces in the cabin frame. The shed roof covers the porch deck,
// with a small wind-blown apron at the rail and an exposed flight of steps.
fn timberCatch(v:Surface,mat:f32,up:f32,drift:f32)->f32 {
    let p=v.world;
    if(mat==15.){
        let traffic=packedSnow(pierTrail(p.xz),drift,.01).x;
        return smoothstep(.54,.92,up)*smoothstep(.19,.5,p.y)*(1.-traffic);
    }
    if(mat==18.){
        // The warm flue and the exposed lower lips thaw first.
        let flue=chimneyFalloff(p,drift);
        let side=smoothstep(.021,.070,shakeHeight(p,porchShake(v.uvMaterial.xy))+.013*drift);
        let lap=select(side,1.-smoothstep(.22,.87,v.lodPlane.x),v.lodPlane.z<.5);
        return flue*max(side,smoothstep(.28,.82,up+.09*drift))*(.87+.13*lap);
    }
    let local=cabinPlan(p);
    if(p.y>3.72){
        let h=aboveRoof(local,p.y);
        let roof=max(h.x,select(-1.,h.y,local.y>3.12 && p.y<4.49));
        return smoothstep(-.023,.035,roof)*smoothstep(.4,.864,up+drift*.15);
    }
    if(local.y<3.2 || p.y>2.61 || p.y<.87){return 0.;}
    let row=floor((local.y-4.76)/.32);
    let lateral=local.x+.12-.106*select(-1.,1.,row%2.==1.);
    let steps=1.-smoothstep(.07,.55,abs(lateral)+drift*.17);
    let worn=steps*(1.-smoothstep(1.62,1.71,p.y));
    let apron=smoothstep(4.57,4.99,local.y);
    let lip=smoothstep(4.17,4.93,local.y+drift*.24);
    return smoothstep(.62,.93,up)*mix(lip,apron,.35)*(1.-.677*worn);
}

// Four angular rows share a texel in the lighting atlas. Compare depth
// first so the far side of a picket cannot pull its shadow off the ground.
fn porchDepth(cell:vec2f)->f32 {
    let y=clamp(cell.y,0.,255.);
    let row=floor(y*.25);
    let x=cell.x-floor(cell.x/480.)*480.;
    let d=textureSampleLevel(brdfMap,brdfSampler,(vec2f(544.5,192.5)+vec2f(x,row))/airAtlasSize(),0.);
    let lane=y-4.*row;
    return 6.4*select(select(d.x,d.y,lane>.5),select(d.z,d.w,lane>2.5),lane>1.5);
}

fn porchDirection(v:vec3f)->vec3f {
    return vec3f(dot(v.xz,CABIN_FRONT),dot(v.xz,CABIN_RIGHT),v.y);
}

// The luminous glass is 12 cm across and sits 16 cm above a short
// mounting block. Integrate its silhouette along the two shelf edges.
fn shelfLight(ray:vec3f)->f32 {
    if(ray.z>=0.){return 1.;}
    let down=-ray.z;
    let d=abs(ray.xy)*.16-down*vec2f(select(.188,.072,ray.x>0.),.123);
    let blur=.001+.055*down+.063*abs(ray.xy);
    let dark=vec2f(1.)-smoothstep(-blur,blur,d);
    return 1.-.91*dark.x*dark.y;
}

fn porchShadow(ray:vec3f,range:f32,cosine:f32)->f32 {
    // The angle around the cabin right axis is constant along a stair edge.
    let lon=atan2(ray.z,ray.x+1e-7);
    let lat=asin(clamp(ray.y,-1.,1.));
    let p=vec2f(239.5,127.5)+vec2f(lon*(480./6.2831853),lat*(256./3.14159265));
    let cell=floor(p);
    let d=vec4f(porchDepth(cell),porchDepth(cell+vec2f(1.,0.)),
                porchDepth(cell+vec2f(0.,1.)),porchDepth(cell+vec2f(1.)));
    let bias=.025+range*min(.054,.011/max(.05,cosine));
    let lit=smoothstep(vec4f(-.033),vec4f(.027),d+vec4f(bias-range));
    let t=fract(p);
    let side=mix(lit.xz,lit.yw,t.x);
    return mix(side.x,side.y,t.y);
}

// Keep wetting, frost, probes and the lighting model shared across solid surfaces.
fn lightSurface(v:Surface,mat:f32,sample:GroundSample,metal:f32,unfinishedWood:bool,
        floorLight:vec3f,plane:vec3f,snow:f32)->vec4f {
    var base=sample.base;var n=sample.normal;var rough=sample.rough;
    let occlusion=sample.ao;let forestSun=sample.sun;
    let bottom=mat==2. || mat==12. || mat==17.;
    var frost=snow;
    if(mat==17. || mat==2.){frost=scene.vegetation.x*smoothstep(.47,.77,base.b)*smoothstep(-.08,.12,v.world.y);}
    if(mat==16. || mat==13. || mat==3.){
        let winter=scene.vegetation.x;
        if(winter>.01){
            let cap=(valueNoise(v.world.xz*1.4+v.world.y)-.5)*.281;
            frost=winter*smoothstep(.23,.67,normalize(v.normal).y+cap)*smoothstep(.03,.24,v.world.y+cap);
            if(mat==3.){frost=winter*masonryCatch(v.world,normalize(v.normal).y);}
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
    if(mat==17.){
        let ice=max(frost,scene.vegetation.x*v.tint.g*.46);
        wet*=1.-.87*ice;
        saturation*=1.-ice;
        sheen*=1.-ice;
    }
    // Oiled ash, varnished planking and paint have a softer secondary reflection.
    let woodVarnish=mat==11 && v.uvMaterial.y>=0. && (v.uvMaterial.y<8. || v.uvMaterial.y>=12.);
    let coat=select(0.,select(.30,.52,mat==7),mat==7 || mat==23 || woodVarnish);
    let top=normalize(mix(v.normal,n,select(0.,.52,coat>.001)));
    var visibility=0.;
    if(dot(n,light)>0. || (coat>.001 && dot(top,light)>0.)){
        visibility=terrainVisibility(v.world,n,plane)*cloudLight(v.world);
    }
    let dampRough=min(rough,max(.34,.80*rough));
    // Raised fibres on dry, unsealed wood scatter both sunlight and skylight.
    // A covered patch has one dielectric boundary with air. Leave the
    // diffuse pigment beneath the finish, replacing its own reflection.
    let diffuseShare=select(coat,.68*(1.-wet),unfinishedWood);
    if(unfinishedWood){rough=clamp(rough+.32,.70,.97);}
    rough=mix(mix(rough,dampRough,wet),.23+.09*rough,sheen);
    let albedo=linear(base)*(1.-.36*wet-.26*saturation-.10*sheen);
    let surfaceSun=pbrLightContribution(n,view,light,albedo,metal,rough,scene.sunRadiance.rgb);
    let diffuseSun=albedo*(max(dot(n,light),0.)/PI)*scene.sunRadiance.rgb;
    let direct=mix(surfaceSun,diffuseSun,diffuseShare);
    let irradiance=localIrradiance(v.world,n,standCover(v.world));
    let skyLight=irradiance.a;
    let bounce=albedo*(1.-metal)*irradiance.rgb*scene.sunRadiance.rgb*cloudLight(v.world);
    let ambient=(indirect(n,view,albedo,metal,rough,diffuseShare)*skyLight+bounce)*occlusion;
    let lamp=scene.illumination.xyz-v.world;
    let lampDist=max(.03,dot(lamp,lamp));
    var lamplight=vec3f(0.);
    if(lampDist<36. && dot(lamp,n)>0.){
        let distance=sqrt(lampDist);
        let incoming=lamp/distance;
        let shape=1.-smoothstep(.84,1.,abs(incoming.y));
        let energy=mix(.48,1.,shape)*(1.-smoothstep(10.,36.,lampDist));
        var lit=1.;
        if(scene.debugLight.z>.5){
            let ray=porchDirection(-incoming);
            lit=porchShadow(ray,distance,dot(n,incoming))*shelfLight(ray);
        }
        lamplight=vec3f(1.80,.81,.28)*dot(n,incoming)*energy*lit/(1.+lampDist*2.);
    }
    let flash=scene.illumination.w*vec3f(.46,.62,.87)*(.3+.7*hemi);
    // A separate varnish layer covers the painted hull, woodwork and paddle.
    let coatRough=select(.112+.40*rough,.207+.43*rough,mat==7);
    var coating=vec3f(0.);
    if(coat>.001){
        coating=indirect(top,view,vec3f(0.),0.,coatRough,0.)*skyLight
           +pbrLightContribution(top,view,light,vec3f(0.),0.,coatRough,scene.sunRadiance.rgb)*visibility;
    }
    // A sun below the local horizon cannot block illumination from the rest of the sky.
    // Average Schlick reflectance over a cosine-weighted hemisphere is F0 + (1-F0)/21.
    let fresnelView=.04+.96*pow(1.-clamp(abs(dot(top,view)),0.,1.),5.);
    let fresnelSun=.04+.96*pow(1.-clamp(dot(top,light),0.,1.),5.);
    let skylit=ambient*(1.-coat*(.04+.96/21.))*mix(vec3f(1.),vec3f(.737,.863,1.024),frost);
    let sunlit=direct*visibility*forestSun*(1.-coat*fresnelSun);
    let color=(skylit+sunlit+albedo*(lamplight+flash))*(1.-coat*fresnelView)+coat*coating
        +flashlight(v.world,n,view,albedo,metal,rough);
    let haze=1.-exp(-length(eyePosition()-v.world)*.000125);
    let contact=scene.weather.w>.5 && (mat==17. || mat==16. || mat==13.);
    let alpha=select(1.,-distance(eyePosition(),v.world),contact);
    var result=floorLight;
    if(immersion()>0. && !bottom && mat!=16. && mat!=13.){result=throughWater(color,v.world);}
    if(immersion()<1.){
        let clear=aerial(mix(color,vec3f(.24,.30,.34)*scene.exterior.rgb,haze*.42),v.world);
        // A downward sight line which crossed the interface inside the
        // near plane still sees submerged ground and the lower pile ends.
        var wet=waterline(-view);
        if(immersion()>0.){
            wet=max(wet,smoothstep(.04,.23,scene.eyeTime.y-v.world.y)*smoothstep(.0,.18,view.y));
        }
        result=mix(clear,result,wet);
    }
    return vec4f(result,alpha);
}

// Soft sky occlusion from the torso and the four moving pads, in metres on the ground.
fn mammalContact(p:vec3f)->f32 {
    if(scene.debugLight.z<.5 || any(p.xz<scene.mammalBounds.xy) || any(p.xz>scene.mammalBounds.zw)){return 1.;}
    let range=distance(p,scene.eyeTime.xyz);
    if(range>=23.){return 1.;}
    let near=1.-smoothstep(13.,23.,range);
    var sky=1.;
    for(var i=0u;i<8u;i++){
        let body=scene.mammalBodies[i];
        let delta=p.xz-body.xy;
        let along=body.zw;
        if(dot(delta,delta)>4. || dot(along,along)<.01){continue;}
        let right=vec2f(along.y,-along.x);
        let q=vec2f(dot(right,delta),dot(along,delta));
        let r=q*vec2f(2.7,1.67);
        sky*=1.-.43*exp(-1.55*dot(r,r));
        for(var j=0u;j<4u;j++){
            let foot=scene.mammalPads[i*4u+j];
            let d=p.xz-foot.xy;
            let h=max(0.,foot.z);
            let weight=1./(1.+24.*h);
            let uv=vec2f(dot(right,d),dot(along,d))*vec2f(1.,.75)/(.058+.68*h);
            let radius=dot(uv,uv);
            sky*=1.-weight*(.64*exp(-radius)+.24*exp(-.19*radius));
        }
    }
    return mix(1.,sky,near);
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
    let exposure=groundExposure(v,px,py,mat);
    var base=v.tint;var rough=.79;var occlusion=1.;var forestSun=1.;
    var snow=0.;
    if(mat==12){
        let relief=textureSampleGrad(reflection,lakeSampler,uv,dx,dy);
        let slopeXZ=relief.rg*2.-1.;
        let surveyed=normalize(vec3f(slopeXZ.x,sqrt(max(.002,1.-dot(slopeXZ,slopeXZ))),slopeXZ.y));
        let broad=textureSampleLevel(reflection,lakeSampler,uv,3.).rg*2.-1.;
        let folds=clamp(slopeXZ-broad,vec2f(-.25),vec2f(.25));
        let measured=normalize(surveyed+vec3f(folds.x,0.,folds.y)*.57);
        let chart=abs(vec2f(dot(v.world.xz,vec2f(.10452846,.9945219)),dot(v.world.xz,vec2f(-.9945219,.10452846))));
        let belt=smoothstep(9000.,9220.,max(chart.x,chart.y));
        let local=normalize(n+vec3f(folds.x,0.,folds.y)*(.71*n.y));
        let surveyNormal=normalize(mix(mix(n,measured,smoothstep(540.,1000.,length(v.world.xz))),local,belt));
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
        let meadow=v.tint.b*(1.-slope);
        // Local colour contrast in the aerial image follows real meadow edges and the
        // clearings between trees. Discard the low frequency light and aerial shadows.
        let site=textureSampleGrad(cedar,woodSampler,uv,dx,dy).rgb;
        let clear=clamp(dot(site-habitat,weights),-.137,.168);
        let vegetation=clamp(habitat.g-.52*habitat.r-.48*habitat.b,-.041,.105);
        let groveEdge=valueNoise(v.world.xz*.0119+landscapeNormal.xz*.8);
        let swath=clamp(.39+.55*(groveEdge-.5)+1.78*clear+1.82*vegetation-.31*relief.a,.02,1.);
        let soil=mix(vec3f(.408,.353,.283),vec3f(.358,.352,.203),meadow*(.37+.58*swath));
        let undergrowth=mix(vec3f(.115,.181,.134),vec3f(.341,.379,.193),swath);
        let floorColor=mix(soil,undergrowth,clamp(.76*chlorophyll+.54*relief.a+1.04*vegetation,0.,1.));
        var ground=GroundSample(floorColor*mix(.848,1.123,smoothstep(.08,.57,mean)),landscapeNormal,.92,1.,1.);
        if(exposed<.999){
            let grain=1.-smoothstep(.47,2.65,max(length(px),length(py)));
            var detail=1.;
            if(grain>0.){detail=mix(1.,basinLitter(materialPoint,px,py),grain);}
            ground.base*=detail*(1.+.65*clear);
        }
        if(exposed>.001){
            var face=headwallMaterial(materialPoint,landscapeNormal,px,py);
            let cleft=smoothstep(.27,.65,relief.b+.48*(mean-.46));
            face.base*=mix(vec3f(.52,.56,.61),vec3f(.982,.990,1.),cleft);
            face.ao*=.68+.32*cleft;
            ground=blendGround(ground,face,exposed);
        }
        let climate=max(ice,snowSupply(v.world,landscapeNormal,relief.b));
        // Both ledges and the leeward side of a ridge collect snow. Catch it
        // on the rock beds before adding millimetre-scale mineral detail.
        let shelf=ground.normal.y-landscapeNormal.y;
        let shelter=.18*(.5-relief.b)+.052*dot(landscapeNormal.xz,WIND_AXIS);
        let seam=clamp(.26*(.337-dot(ground.base,weights)),-.058,.058);
        let grove=max(relief.a,v.tint.b*chlorophyll)*smoothstep(.39,.67,landscapeNormal.y);
        let support=landscapeNormal.y+shelter+exposed*(.62*shelf+seam)+.208*grove;
        let minimum=.772-.182*climate;
        snow=climate*smoothstep(minimum-.095,minimum+.111,support);
        ground=mineralGrain(ground,materialPoint,landscapeNormal,px,py,exposed,.47);
        var powder=vec3f(.827,.853,.882)*clamp(.987+.23*shelter+.110*shelf,.828,1.057);
        var soft=landscapeNormal;
        let resolved=1.-smoothstep(.083,.41,max(length(px),length(py)));
        if(snow>.005 && resolved>0.){
            let st=v.world.xz*.49;
            let grains=textureSampleGrad(needles,leafSampler,st,px.xz*.49,py.xz*.49);
            let gust=mat2x2f(WIND_AXIS,vec2f(-WIND_AXIS.y,WIND_AXIS.x));
            let drift=transpose(gust)*.074;
            let wind=textureSampleGrad(needles,leafSampler,drift*v.world.xz,drift*px.xz,drift*py.xz);
            powder*=1.+resolved*(.21*(grains.b-.50)+.15*(wind.b-.50));
            let grit=(grains.rg*2.-1.)*.22+gust*(wind.rg*2.-1.)*.32;
            soft=normalize(soft+vec3f(grit.x,0.,grit.y)*(soft.y*resolved));
        }
        base=mix(ground.base,powder,snow);
        n=normalize(mix(ground.normal,soft,.78*snow));
        rough=mix(ground.rough,.89,snow);
        let cavity=ground.ao*mix(.77,1.,smoothstep(.15,.64,relief.b));
        occlusion=mix(cavity,1.,.70*snow)*(1.-.68*v.inclination);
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
        let chart=BankChart(materialPoint.xz+uv,px.xz+dx,py.xz+dy);
        let material=shoreMaterial(v,shift,px,py,mat,chart,exposure.x);
        base=material.base;n=material.normal;rough=material.rough;occlusion=material.ao;forestSun=material.sun;
        if(mat==2 && v.tint.g<.998){
            // Fallen and flattened leaves meet the gravel on the ground's own surface.
            let tile=vec2f(.5,512./2304.);
            let matUV=fract(v.world.xz*vec2f(1.,.84))*tile+vec2f(.5,1536./2304.);
            let grad=vec2f(1.,.84)*tile;
            let litter=textureSampleGrad(needles,leafSampler,matUV,px.xz*grad,py.xz*grad);
            let weight=min(1.,1.6*(1.-v.tint.g))*litter.a*(1.-.90*scene.vegetation.x);
            base=mix(base,litter.rgb*vec3f(.66,.64,.59),weight);
            base*=1.-.28*rootBed(v.tint.g);
            forestSun*=mix(.31,1.,v.tint.g);
            occlusion*=v.tint.g;
        }
        if(mat==3){base*=v.tint;}
        if(mat==2. && scene.vegetation.x>.003){
            let bed=bankDeposit(materialPoint,sceneryNormal(v,mat),px,py,.32,vec3f(0.,0.,1.),true,exposure.x);
            let impression=approachTraffic(v.world.xz,max(length(px),length(py)));
            let compact=smoothstep(.041,.89,impression.x);
            let pressed=bed.surface.base*(1.-.131*compact-.102*impression.y);
            let snowSlope=normalize(bed.surface.normal+vec3f(impression.z,0.,impression.w));
            base=mix(base,pressed,bed.coverage);
            rough=mix(rough,bed.surface.rough-.174*compact,bed.coverage);
            n=normalize(mix(n,snowSlope,bed.coverage));
            occlusion=mix(occlusion,bed.surface.ao,.57*bed.coverage);
        }
        if(mat==2.){
            // Snow covers the soil's pores. It cannot open the sky under the steps.
            occlusion*=v.tint.b;
            forestSun*=.54+.46*v.tint.b;
        }
    }
    occlusion*=exposure.x*mammalContact(v.world);
    forestSun*=exposure.y;
    let plane=cross(px,py);
    let shadowPlane=plane*inverseSqrt(max(1e-24,dot(plane,plane)));
    return lightSurface(v,mat,GroundSample(base,n,rough,occlusion,forestSun),0.,false,floorLight,shadowPlane,snow);
}

// Surveys and directly viewed stones share one mineral palette. The
// photographed lichen only survives on ledges above the waterline.
fn stoneTint(stone:vec3f,up:f32,height:f32,inclination:f32)->vec3f {
    let value=dot(stone,vec3f(.23,.56,.21));
    var base=mix(vec3f(value),stone,.52)*vec3f(.95,.965,.977);
    if(inclination>=0.){
        let green=smoothstep(.028,.103,stone.g-dot(stone.rb,vec2f(.54,.46)));
        let shelf=smoothstep(.03,.48,up+.16*(value-.50));
        let high=smoothstep(.10,.53,height);
        let moss=high*green*(.43+.57*shelf);
        base=mix(base,stone*vec3f(.75,1.03,.78),moss);
    } else {
        let dry=vec3f(1.01,1.015,1.02)*(.067+.95*value);
        base=mix(base,dry,.69+.22*smoothstep(145.,610.,height));
    }
    return base;
}
// Match the batches in draw(). A constant per entry lets the driver strip
// unrelated materials before optimizing the common lighting calculation.
const ACTORS=0u;
const INSTANCED_PROPS=1u;
const SHORE_OBJECTS=2u;
fn shade(raw:f32,v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f,gx:vec4f,gy:vec4f,batch:u32)->vec4f {
    let actor=batch==ACTORS;
    let prop=batch==INSTANCED_PROPS;
    let fixed=batch==SHORE_OBJECTS;
    if(actor){wildlifeCoverage(v,raw);}
    let mat=sceneryMaterial(raw);
    var uv=v.uvMaterial.xy;
    let dx=gx.xy;let dy=gy.xy;
    let plankDx=gx.zw;let plankDy=gy.zw;
    if(prop && raw>=35. && raw<=39. && !propLodVisible(v,raw)){discard;return vec4f(0.);}
    let du=vec2f(max(.002,min(.016,abs(dx.x)+abs(dy.x))),0.);
    let dv=vec2f(0.,max(.002,min(.016,abs(dx.y)+abs(dy.y))));
    let luminance=vec3f(.30,.49,.21);
    var leaf=vec4f(0.);var crownNormal=vec3f(0.,1.,0.);var canopyWorld=v.world;
    if(prop && raw>=30 && raw<=32){
        let noise=lodPattern(v);
        if((raw==30 && noise>=v.tree.x) || (raw!=30 && noise<v.tree.x)){discard;return vec4f(0.);}
        if(raw==30){
            let crown=sampleCrown(v,uv,dx,dy);
            if(crown.leaf.a==0.){discard;return vec4f(0.);}
            leaf=crown.leaf;crownNormal=crown.normal;canopyWorld=crown.world;
        }
    }
    let photographedFloor=mat==9. && uv.x<-.5;
    if(!actor && (mat==4 || photographedFloor)) {
        if(insideCabin(v.world)){discard;return vec4f(0.);}
        leaf=plantTexel(uv,dx,dy);
        var cutoff=select(.16,SEDGE_DISTANT,uv.x < -2.5 || fernChart(uv.x));
        if(mat==4.){cutoff=needleCutoff(v.world);}
        if(raw==38. && (uv.x < -4.5 || fernChart(uv.x)) && v.tree.x>=1. && scene.passInfo.x==0.){
            cutoff=mix(SEDGE_DISTANT,SEDGE_OPAQUE,sedgeEdgeWeight(v.world));
        }
        if(leaf.a<cutoff){discard;return vec4f(0.);}
    }
    if(actor && mat==26 && textureSampleGrad(detail,detailSampler,uv,dx,dy).a<.5) {discard;return vec4f(0.);}
    if(scene.passInfo.x>.5 && v.world.y < select(-.015,-.30,mat==7 || mat==11 || mat==23) && mat!=5) { discard;return vec4f(0.); }
    if(actor && mat==21) { return vec4f(vec3f(8.,10.,14.)*scene.illumination.w,1.); }
    if(!actor && (raw==30. || mat==9. || mat==4.)){
        let blade=mat==9.;let normal=select(normalize(v.normal),crownNormal,raw==30.);
        var pigment=leaf.rgb;
        if(photographedFloor && fernChart(uv.x)){pigment=fernPigment(pigment);}
        let tint=v.tint*pigment*select(vec3f(1.),vec3f(.90,.96,.90),mat==4.);
        var albedo=linear(select(tint,v.tint,blade && !photographedFloor));
        if(blade && uv.x>=2.){
            let width=max(abs(dx.x)+abs(dy.x),abs(dx.y)+abs(dy.y));
            let under=1.-smoothstep(.037,.28,width);
            let axis=abs(uv.y-.5);
            let vein=1.-smoothstep(.0,.022+width,axis);
            let side=abs(fract(7.*(uv.x-.28*axis))-.5);
            let ribs=(1.-smoothstep(.0,.074+2.*width,side))*(1.-1.75*axis);
            let veins=vein+.46*ribs;
            let spots=valueNoise(uv*vec2f(28.,13.)+v.tint.r*17.);
            albedo*=mix(1.,.79+spots*.38,under);
            albedo*=1.+under*veins*vec3f(.87,.61,.37);
        }
        if(raw==30. || raw==31.){
            // Fine shaded needles and sunlit shoots average together within a distant crown.
            let value=dot(albedo,vec3f(.22,.66,.12));
            albedo=mix(albedo,vec3f(value),.32)*vec3f(.91,.95,1.12);
        }
        var cover=0.;
        if(blade){cover=standCover(v.world);}
        return foliageLight(canopyWorld,normal,albedo,cover,!blade);
    }
    if(actor && mat==14) { return vec4f(aerial(linear(v.tint)*4.8,v.world),1.); }

    var n=sceneryNormal(v,mat);

    var base=v.tint;
    uv+=shift.uv;
    var occlusion=1.;
    var forestSun=1.;
    var rough=.79;
    var metal=0.;
    var unfinishedWood=false;
    if(actor && mat==41.){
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
    if(actor && (mat==44 || mat==45)){
        let wolf=mat==45.;
        let chart=vec2f((uv.x+mat-44.)*.5,uv.y);
        let tx=dx*vec2f(.5,1.);let ty=dy*vec2f(.5,1.);
        let fur=textureSampleGrad(cedar,woodSampler,chart,tx,ty).rgb;
        // Keep the grain attached to the painted clumps as the limbs flex.
        let l=dot(luminance,fur);
        let detail=1.-smoothstep(.45,2.45,1024.*max(length(dx),length(dy)));
        var nap=0.;
        if(detail>0.){
            let a=textureSampleGrad(cedar,woodSampler,chart+vec2f(.00048828,0.),tx,ty).rgb;
            let b=textureSampleGrad(cedar,woodSampler,chart+vec2f(0.,.00097656),tx,ty).rgb;
            let gradient=vec2f(dot(luminance,a)-l,dot(luminance,b)-l);
            nap=clamp(-.5*(gradient.x+gradient.y),-.13,.13)*detail;
            n=bump(n,px,py,dx,dy,clamp(gradient,vec2f(-.19),vec2f(.19))*detail*1.65);
        }
        let shade=v.tint.z;
        let warmth=mix(vec3f(.938,.965,.992),vec3f(1.035,.981,.908),shade);
        let pigment=select(vec3f(1.12,1.093,1.078),warmth*(.90+.12*shade),wolf);
        let dust=1.-smoothstep(.009,.105,v.tint.x+nap*.085);
        let feet=mix(vec3f(.805,.741,.681),vec3f(.943,.96,.99),scene.vegetation.x);
        base=fur*pigment*(1.+.66*nap)*mix(vec3f(1.),feet,dust);
        let contact=1.-smoothstep(.0,.047,v.tint.x);
        occlusion=v.tint.y*(1.-.48*contact)*(1.+.52*min(nap,0.));
        forestSun=1.-.27*contact;
        rough=clamp(.95-.105*l-.33*nap,.72,.96);
    }
    if(fixed && mat==19){
        // Three strands laid around the 22 mm line. Filter the smaller
        // yarns separately as the turns recede below a pixel.
        let slope=vec2f(-22.5,3.);
        let fringe=max(abs(dot(slope,dx)),abs(dot(slope,dy)));
        let strands=1.-smoothstep(.17,.48,fringe);
        let fibre=1.-smoothstep(.024,.078,fringe);
        let phase=dot(slope,uv)*6.2831853;
        let lay=sin(phase);
        let thread=sin(6.*phase+uv.x*118.);
        base*=1.+.18*lay*strands+.075*thread*fibre;
        if(strands>0.){
            let threadUV=vec2f(uv.x*1.23+.13,.738+.043*uv.y);
            let hemp=textureSampleGrad(cedar,woodSampler,threadUV,dx*vec2f(1.23,.043),dy*vec2f(1.23,.043));
            base*=clamp(1.+strands*1.32*(hemp.g-.413),.64,1.22);
        }
        let twist=cos(phase)*.50*strands+cos(6.*phase+uv.x*118.)*.15*fibre;
        n=bump(n,px,py,dx*vec2f(1.,.069),dy*vec2f(1.,.069),vec2f(-.52,1.)*twist);
        rough=.81;
    }
    if(fixed && mat==22){
        // Rain leaves a thin oxide bloom and shallow pits on forged fittings.
        let side=abs(n.x)>abs(n.z);
        let cap=abs(n.y)>max(abs(n.x),abs(n.z));
        let plane=select(select(v.world.xy,v.world.zy,side),v.world.xz,cap);
        let ds=select(select(px.xy,px.zy,side),px.xz,cap);
        let dt=select(select(py.xy,py.zy,side),py.xz,cap);
        let grain=geoColor(plane*5.93,vec2f(0.),ds*5.93,dt*5.93);
        let oxide=smoothstep(.39,.715,grain.r+.19*(grain.r-grain.b));
        let stain=.63+.62*grain.g;
        base=mix(v.tint*vec3f(.90,.99,1.06),vec3f(.29,.154,.081),.73*oxide)*stain;
        rough=.42+.45*oxide;
        metal=.79-.65*oxide;
    }
    if(raw==30){base=leaf.rgb;n=crownNormal;}
    if(actor && mat==40){
        // The body chart uses metres from the snout and signed relative
        // height. Fin charts store the progress and spread of each ray.
        let flank=v.uvMaterial.xy;
        let seed=v.tree.y;
        if(flank.x<1. || (flank.x>=2. && flank.x<3.)){
            let fin=flank.x>=2.;
            let t=select(flank.x,(flank.x-2.)*.12,fin);
            let band=select(flank.y,2.*flank.y-1.,fin);
            let chart=vec2f(t,band);
            let field=chart*vec2f(58.,3.12)+vec2f(19.,23.)*seed;
            let marks=field+vec2f(.43*sin(1.14*field.y+.21*field.x),
                .42*sin(.97*field.x+.26*field.y)+.32*cos(.53*field.x-2.1*seed));
            let cell=floor(marks);
            let size=valueHash(cell+3.);
            let center=.19+.62*vec2f(valueHash(cell),valueHash(cell+17.));
            let scale=select(vec2f(58.,3.12),vec2f(6.96,6.24),fin);
            let footprint=max(length(dx*scale),length(dy*scale));
            let blur=clamp(.42*footprint,.035,.22);
            let radius=.067+.153*size;
            let spot=1.-smoothstep(radius-blur,radius+blur,length(fract(marks)-center));
            let spots=mix(spot,.071,smoothstep(.30,.98,footprint));
            let mask=select(smoothstep(-.28,.40,band)*smoothstep(.014,.065,t),.72,fin);
            if(!fin){
                // A salmon flush centred on the lateral line, fading towards the tail.
                let h=band-.04-.052*sin(t*24.+seed*3.);
                let flush=exp(-19.*h*h)*smoothstep(.043,.095,t)*(1.-smoothstep(.36,.528,t));
                base=mix(base,vec3f(.775,.376,.388),(.45+.21*seed)*flush);
                let shimmer=cos(84.*band)*cos(1330.*t+2.*band);
                let fine=1.-smoothstep(.025,.17,footprint);
                base*=1.+(.058*shimmer-.10*exp(-1040.*h*h))*fine;
            }
            base*=1.-.74*spots*mask;
            base*=mix(vec3f(.96,1.05,1.03),vec3f(1.04,.977,.938),seed);
            rough=.34+.10*mask;metal=.115;
        }
        if(flank.x>=1. && flank.x<3.){
            let spread=select(10.,17.,flank.x>=2.);
            let factor=1.-smoothstep(.16,.53,spread*max(abs(dx.y),abs(dy.y)));
            let rays=cos(6.283185*spread*flank.y);
            base*=1.+.17*rays*factor;rough=.51;
        }
        var sight=normalize(eyePosition()-v.world);
        if(scene.passInfo.x<-.5){
            let q=v.tree.zw;
            sight=vec3f(q.x,sqrt(max(0.,1.-dot(q,q))),q.y);
        }
        if(flank.x>=3. && flank.x<4.){
            rough=.135;
            let glint=pow(max(0.,dot(reflect(-sight,n),normalize(vec3f(-.4,.87,.27)))),35.);
            base+=vec3f(.68,.81,.93)*glint;
        }
        if(scene.passInfo.x<-.5 || immersion()>0.){
            let fin=flank.x>=1. && flank.x<3.;
            let foot=max(length(px),length(py));
            return vec4f(troutLight(v.world,n,sight,linear(base),rough,metal,foot,fin),1.);
        }
    }
    if(actor && mat==42 && abs(uv.x)>.006){
        let h=abs(uv.x);let border=smoothstep(.022,.033,h);
        let vein=smoothstep(.82,1.,cos(atan2(uv.y+.006,h)*26.+h*75.));
        base=mix(base,vec3f(.11,.12,.10),max(border*.94,vein*.8));
        let spots=smoothstep(.80,.99,sin(uv.y*1330.+h*147.))*smoothstep(.026,.029,h);
        base=mix(base,vec3f(.96,.87,.58),spots*.76);
    }
    if(actor && mat>=24 && mat<=26) {
        base=textureSampleGrad(cedar,woodSampler,uv,dx,dy).rgb;
        let skin=textureSampleGrad(detail,detailSampler,uv,dx,dy);
        n=bump(n,px,py,dx,dy,(skin.rg*2.-1.)*vec2f(-1.,1.));
        rough=clamp(skin.b,.20,.94);
    } else if(fixed && scene.surfaceRelief.z>0. && isCutTimber(v,mat)){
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
    } else if(!prop && (mat==0 || mat==1 || mat==7 || mat==10 || mat==11 || mat==15 || mat==18 || mat==23)) {
        let chart=timberChart(uv,mat);
        let gx=dx*TIMBER_UV_SCALE;let gy=dy*TIMBER_UV_SCALE;
        let tex=cedarGrain(chart,gx,gy);
        let grain=textureSampleGrad(reflection,lakeSampler,chart,gx,gy);
        let l=dot(tex,luminance);
        base=timberColor(tex,mat,v.tint);
        if(mat==11 || mat==23){
            base=mix(tex,vec3f(l),.68)*v.tint*vec3f(1.02,.92,.81);
        }
        if(mat==10){base*=(.87+.11*cos(length(fract(uv)-.5)*89.));}
        let face=n;
        n=bump(face,px,py,dx,dy,(grain.rg*2.-1.)*vec2f(-1.,1.)*select(.73,.19,mat==7));
        rough=clamp(grain.b,.22,.97);
        if(actor && mat==7){
            let local=hullPoint(v.world);
            let below=.47+.25*pow(abs(local.z)/2.525,3.)-local.y;
            let footprint=max(.0004,.45*(length(px)+length(py)));
            let scratches=textureSampleGrad(cedar,woodSampler,timberChart(uv*vec2f(.86,1.74),15.),
                    gx*vec2f(.86,1.74),gy*vec2f(.86,1.74));
            let wear=dot(scratches.rgb,luminance);
            let rubbed=smoothstep(.58,.80,wear+.16*(l-.5));
            let exposure=smoothstep(-.05,.25,local.y);
            base=v.tint*vec3f(.79,.57,.55)*(.50+.33*l+.37*wear+.19*exposure);
            base=mix(base,vec3f(.481,.285,.146),rubbed*(.29+.64*(1.-exposure)));
            let stripe=1.-smoothstep(.0035-footprint,.0035+footprint,abs(below-.050));
            let thread=1.-smoothstep(.0015-footprint,.0015+footprint,abs(below-.063));
            let trim=stripe*min(1.,.005/footprint)+thread*min(1.,.002/footprint);
            base=mix(base,vec3f(.674,.496,.258)*(.69+.44*l),trim*(1.-rubbed));
            rough=.35+.24*rough+.16*rubbed;
        } else if(actor && (mat==11 || mat==23)){
            rough=.37+.34*rough;
            if(mat==11 && uv.y<0.){
                // Brass stem, painter eyes and countersunk fasteners.
                base=v.tint*(.68+.48*l);
                rough=.31+.2*rough;
                metal=.86;
                n=face;
            } else if(mat==11 && uv.y>=8. && uv.y<12.){
                base*=vec3f(1.12,1.18,1.29);
                rough=.78;
            } else if(mat==11 && uv.y>=12.){
                let width=abs(dx.y)+abs(dy.y);
                let edge=min(fract(uv.y)-.035,.905-fract(uv.y));
                let seam=1.-smoothstep(.006-width,.018+width,edge);
                occlusion*=1.-.44*seam*min(1.,.013/max(.001,width));
            }
        }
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
        if(fixed && mat==18 && v.lodPlane.z<.5){
            // The head of a split shake stays damp under the previous course.
            let st=v.lodPlane.xy;
            let width=max(abs(plankDx),abs(plankDy));
            let lap=1.-smoothstep(.05-width.x,.24+width.x,st.x);
            let edge=1.-smoothstep(-width.y,.058+width.y,min(st.y,1.-st.y));
            let toe=smoothstep(.945-width.x,1.+width.x,st.x);
            let damp=valueNoise(v.world.xz*1.53);
            let fleck=valueNoise(v.world.xz*10.6+damp);
            let patina=smoothstep(.58,.79,.51*damp+.33*fleck+.18*(1.-l)+.13*lap);
            let pixel=max(length(px),length(py));
            let detail=1.-smoothstep(.002,.009,pixel);
            if(detail>0.){
                let second=vec2f(chart.x*2.8+.341,.5+fract(2.*chart.y+.25)*.5);
                let lod=clamp(log2(max(1.,pixel*1190.)),0.,4.);
                let fine=textureSampleLevel(cedar,woodSampler,second,lod).rgb;
                let soft=textureSampleLevel(cedar,woodSampler,second,lod+2.7).rgb;
                let cut=dot(fine-soft,luminance);
                base*=1.+detail*clamp(2.05*cut,-.39,.34);
            }
            base*=1.-.252*lap-.108*edge+.115*toe;
            base=mix(base,vec3f(.21,.209,.152)*(.33+1.27*l),patina*.41);
            rough=clamp(rough+.081*patina-.09*lap,.32,.98);
            occlusion*=1.-.102*lap-.058*edge;
        }
        if(fixed && mat==15 && v.lodPlane.z>0. && abs(face.y)<.54){
            // The grain runs up the post. Keep raised fibres visible on the
            // wider circumference without changing its large-scale knots.
            let pixel=max(length(px),length(py));
            let amount=1.-smoothstep(.0018,.0075,pixel);
            if(amount>0.){
                let st=vec2f(uv.x*2.07+.217,.738+.232*fract(uv.y));
                let lod=clamp(log2(max(1.,pixel*1740.)),0.,4.);
                let narrow=textureSampleLevel(cedar,woodSampler,st,lod).rgb;
                let wide=textureSampleLevel(cedar,woodSampler,st,lod+2.65).rgb;
                let fibre=dot(narrow-wide,vec3f(.30,.49,.21));
                let ridges=textureSampleLevel(reflection,lakeSampler,st,lod).rg*2.-1.;
                n=bump(n,px,py,dx,dy,ridges*vec2f(-.49,.49)*amount);
                base*=1.+amount*clamp(1.94*fibre,-.39,.3);
            }
        }
        if(fixed && mat==15 && v.world.y<.40){
            let wash=1.-smoothstep(.024,.244,v.world.y+.32*(l-.39));
            base*=mix(vec3f(1.),vec3f(.82,.87,.80),wash);
        }
        if(fixed && mat==15 && v.lodPlane.z<-.5 && v.lodPlane.z> -1.5 && v.world.x>=PIER.x){
            // The five free tiles beside pebble lighting store cosine-weighted
            // visibility from the deck to the mooring line, posts and cleats.
            let footprint=max(abs(px.xz),abs(py.xz))*vec2f(129.,158.);
            let lod=clamp(log2(max(1.,max(footprint.x,footprint.y))),0.,3.);
            let chart=(v.world.xz-PIER.xy)/PIER.zw;
            let deckUV=(vec2f(776.,1288.)+chart.yx*vec2f(1264.,240.))/4096.;
            let sky=textureSampleLevel(geology,stoneSampler,deckUV,lod).a;
            let moisture=1.-smoothstep(.105,.207,length(pierPostOffset(v.world.xz-PIER.xy)));
            base*=mix(vec3f(1.),vec3f(.82,.84,.77),moisture);
            occlusion*=.065+.935*sky;
            forestSun*=smoothstep(.0,.48,sky);
        }
    } else if(!actor && mat==13) {
        let tex=textureSampleGrad(bark,barkSampler,uv,dx,dy).rgb;
        // Local grain follows the long axis of each limb. Fade it when it
        // projects below a pixel, before the crown gives way to the atlas.
        let veins=1.-smoothstep(.002,.012,max(length(dx),length(dy)));
        let barkLight=dot(tex,luminance);
        let fissures=mix(vec3f(barkLight),tex,.87)+.57*(barkLight-.346);
        base*=max(vec3f(.045),fissures)*1.22;
        if(veins>0.){
            let scale=vec2f(4.,3.);
            let coord=uv*scale+vec2f(.54,.67);
            let fibre=textureSampleGrad(bark,barkSampler,coord,dx*scale,dy*scale).rgb;
            base*=clamp(1.+veins*2.08*(dot(fibre,luminance)-.346),.67,1.31);
            let local=vec2f(.5)+clamp(fract(coord),vec2f(.004),vec2f(.996))*.5;
            let texScale=vec2f(.25,.5)*scale;
            let ridges=textureSampleGrad(detail,detailSampler,local*vec2f(.5,1.),dx*texScale,dy*texScale);
            n=bump(n,px,py,dx,dy,(ridges.rg*2.-1.)*vec2f(-.53,.53)*veins);
        }
    } else if(prop && mat==16) {
        let stone=stoneColorGrain(uv,dx,dy);
        base=stoneTint(stone,n.y,v.world.y,v.inclination);
    }
    if(!actor && (mat==13 || mat==16)) {
        var offset=vec2f(0.);
        if(mat==16){offset.y=.5;}
        if(mat==13){offset=vec2f(.5); }
        let chart=offset+clamp(fract(uv),vec2f(.001),vec2f(.999))*.5;
        let tex=textureSampleGrad(detail,detailSampler,chart*vec2f(.5,1.),dx*vec2f(.25,.5),dy*vec2f(.25,.5));
        let xy=(tex.rg*2.-vec2f(1.))*vec2f(-1.,1.);
        n=bump(n,px,py,dx,dy,xy*.80);
        rough=clamp(tex.b,.13,.97);
        occlusion=mix(.35,1.,tex.a);
        if(mat==16){
            let face=normalize(v.normal);
            let mineral=mineralGrain(GroundSample(base,n,rough,occlusion,1.),v.world,face,px,py,1.,0.96);
            base=mineral.base;
            n=mineral.normal;
            rough=mineral.rough;
            if(raw>=35. && v.inclination>0.){
                let silt=1.-smoothstep(.024,.235,v.inclination-.045*(rough-.7));
                occlusion*=1.-.63*silt;
                base*=1.-.17*silt;
            }
        }
        if(mat==13){
            rough=.57+.41*rough;
            base*=.62+.42*tex.a;
            let barkFoot=max(length(dx),length(dy));
            let close=1.-smoothstep(.004,.023,barkFoot);
            if(close>0.){
                // Raised plates of old bark interrupt direct light and screen the
                // bottom of each furrow from the sky, even on the shaded side.
                var field=reliefChart(6,uv,vec2f(0.),barkFoot);
                let plate=reliefAt(field,uv);
                field.lod=min(5.,field.lod+2.32);
                let mean=reliefAt(field,uv);
                let loss=clamp((mean-plate)*4.7,-.17,.66);
                let groove=1.-smoothstep(.46,.69,plate);
                base*=1.+close*clamp(.21*(1.-groove)-.63*loss-.21*groove,-.37,.28);
                occlusion*=1.-close*(.38*max(0.,loss)+.36*groove);
                forestSun*=1.-close*.58*groove;
                rough=clamp(rough+close*(.096*groove-.07),.51,.99);
                let nz=inverseSqrt(max(.19,1.-dot(xy,xy)));
                n=bump(n,px,py,dx,dy,xy*close*(1.23*nz-.80));
            }
        }
    }
    var floorLight=vec3f(0.);
    if(!actor && immersion()>0. && (mat==16. || mat==13.)){
        floorLight=diveLight(v.world,n,linear(base)*.84,occlusion,max(length(px),length(py)));
        if(immersion()==1.){return vec4f(floorLight,1.);}
    }
    var frost=0.;
    let winter=scene.vegetation.x;
    if(fixed && winter>0. && (mat==0. || mat==10. || mat==15. || mat==18.)){
        let face=normalize(v.normal);
        let p=v.world.xz;
        let gust=mat2x2f(WIND_AXIS,vec2f(-WIND_AXIS.y,WIND_AXIS.x));
        let driftUV=transpose(gust)*.162;
        let grains=textureSampleGrad(bark,barkSampler,p*1.06,px.xz*1.06,py.xz*1.06);
        let ridge=textureSampleGrad(bark,barkSampler,driftUV*p,driftUV*px.xz,driftUV*py.xz);
        let drift=.68*(valueNoise(p*1.71)-.5)+.54*(ridge.b-.5)+.77*(grains.b-.5);
        let mass=timberCatch(v,mat,face.y,drift);
        let pile=select(1.,smoothstep(.15,.86,occlusion),mat==15.);
        frost=smoothstep(.142,.647,winter*(mass+select(.46,.24,mat==15.)*drift))*smoothstep(0.,.23,mass)*pile;
        if(frost>0.){
            let snowColor=vec3f(.822,.853,.897)*(1.+.212*(grains.b-.50)+.105*(ridge.b-.50)+.118*drift);
            var powder=face;
            if(mat==18.){
                let q=cabinPlan(v.world);
                let side=CABIN_RIGHT*sign(q.x)*GABLE_GRADE;
                let fall=select(side,CABIN_FRONT*SHED_GRADE,porchShake(v.uvMaterial.xy));
                powder=normalize(vec3f(fall.x,1.,fall.y));
            }
            let grit=(grains.rg*2.-1.)*.205+gust*(ridge.rg*2.-1.)*.23;
            powder=normalize(powder+vec3f(grit.x,0.,grit.y)*powder.y);
            base=mix(base,snowColor,frost);
            n=normalize(mix(n,powder,select(.905,1.,mat==18.)*frost));
            rough=mix(rough,.89,frost);
            // Cover cracks in timber but retain the contact of fittings and mooring lines.
            let fresh=frost*select(select(.83,.974,mat==18.),.24,mat==15.);
            occlusion=mix(occlusion,1.,fresh);
            forestSun=mix(forestSun,1.,fresh);
        }
    }
    return lightSurface(v,mat,GroundSample(base,n,rough,occlusion,forestSun),metal,unfinishedWood,floorLight,vec3f(0.),frost);
}

// The flashlight shadow receiver reads linear depth from RG. The spare
// channels store an octahedral direction (11 x 11) and an RGB333 tint.
fn bounceMaterial(v:Surface,mat:f32)->vec2f {
    let normal=select(-v.normal,v.normal,dot(v.normal,scene.eyeTime.xyz+flashlightOffset()-v.world)>=0.);
    var p=normal.xy/max(.0001,dot(abs(normal),vec3f(1.)));
    if(normal.z<0.){p=(1.-abs(p.yx))*select(vec2f(-1.),vec2f(1.),p>=vec2f(0.));}
    let cell=vec2u(round(5.+p*5.));
    let tint=select(v.tint,vec3f(.48,.39,.34),mat==56.);
    let rgb=vec3u(round(7.*min(tint,vec3f(.87))));
    let bits=((cell.x+11u*cell.y)<<9u)|(rgb.r<<6u)|(rgb.g<<3u)|rgb.b;
    return vec2f(f32(bits>>8u),f32(bits&255u))/255.;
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
    if(maskedPlant){
        plantColor=plantTexel(uv,dx,dy);
        // A low cutout threshold fills entire sprays in the local depth map.
        // Keep small gaps between the shoots, including those below the mip footprint.
        let cutoff=select(select(.16,.36,uv.x < -2.5),.31,raw==4. || raw==31.);
        if(insideCabin(v.world) || plantColor.a<cutoff){discard;return vec4f(0.);}
    }
    if(mat==26. && textureSampleGrad(detail,detailSampler,uv,dx,dy).a<.5){discard;return vec4f(0.);}
    if(scene.passInfo.x==4. || scene.passInfo.x==6.) {
        if(mat!=2 && mat!=3 && mat!=16 && mat!=17 && mat!=12) {discard;return vec4f(0.);}
        var bedColor=geoColor(v.world.xz*.39,vec2f(1.,1.),px.xz*.39,py.xz*.39);
        if(mat==16.) {
            let scan=textureSampleGrad(stoneColor,rockSampler,uv,dx,dy).rgb;
            let up=normalize(v.normal).y;
            let color=stoneTint(scan,up,v.world.y,v.inclination);
            // A vertical face receives only half of the upper hemisphere.
            // Fetch the same crevice occlusion that is visible on a dive.
            let st=vec2f(0.,.5)+clamp(fract(uv),vec2f(.001),vec2f(.999))*vec2f(.25,.5);
            let occlusion=textureSampleGrad(detail,detailSampler,st,dx*vec2f(.25,.5),dy*vec2f(.25,.5)).a;
            let light=(.5+.5*up)*mix(.35,1.,occlusion);
            bedColor=color*sqrt(max(.01,light));
        }
        if(mat==17.){bedColor=riverGravel(v.world,mix(bedColor,sedimentTint(v.world),v.tint.r),v.tint.g);}

        return vec4f(bedColor,clamp((1.-v.world.y)/17.,0.,1.));
    }
    if(scene.passInfo.x==11.){
        let depth=clamp(beamSpace(caster).z/25.,0.,.9999);
        return vec4f(floor(depth*255.)/255.,fract(depth*255.),bounceMaterial(v,mat));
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
            let grain=timberChart(uv,mat);
            let tex=textureSampleGrad(cedar,woodSampler,grain,dx*TIMBER_UV_SCALE,dy*TIMBER_UV_SCALE).rgb;
            albedo=linear(timberColor(tex,mat,v.tint));
        }
        if(mat==16.){
            let scan=textureSampleGrad(stoneColor,rockSampler,uv,dx,dy).rgb;
            albedo=linear(stoneTint(scan,normalize(v.normal).y,v.world.y,v.inclination));
        }
        if(mat==17.){
            albedo=mix(albedo,linear(sedimentTint(v.world)),v.tint.r*(1.-smoothstep(1.,1.7,v.world.y)));
        }
        if(mat==2. || mat==12. || mat==13. || mat==16. || mat==17.){
            albedo=mix(albedo,vec3f(.68,.78,.90),snowLine(v.world,normalize(v.normal),.5));
        }else if(scene.vegetation.x>0. && (mat==0. || mat==3. || mat==10. || mat==15. || mat==18.)){
            // The flux map resolves only the large areas of snow.
            let up=normalize(v.normal).y;
            var cover=0.;
            if(mat==3.){cover=scene.vegetation.x*masonryCatch(v.world,up);}
            else{cover=smoothstep(.142,.647,scene.vegetation.x*timberCatch(v,mat,up,0.));}
            albedo=mix(albedo,vec3f(.65,.72,.81),cover);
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
            // The same spray travels with the packet until it thins and lands.
            let age=v.tree.x;
            let seed=vec2f(v.tree.z,fract(39.2*v.tree.z))*37.;
            let crest=valueNoise(seed+disk*2.65+vec2f(.3,-.83)*age);
            let streak=valueNoise(seed*.61+disk*vec2f(6.5,4.8)-vec2f(.5,1.4)*age);
            let plume=mix(crest,.58*crest+.42*streak,v.tree.y);
            let shape=1.-smoothstep(.05,.92,d+(.5-crest)*.48);
            let density=shape*(.09+.91*smoothstep(.22,.84,plume))
                    *smoothstep(0.,.064,age)*pow(1.-age,1.69);
            let lit=panorama(vec3f(0.,1.,0.),4.)+.21*scene.sunRadiance.rgb*max(.0,sunlight().y);
            return vec4f(aerial(lit*vec3f(.74,.87,.91),v.world),density*.65);
        }
        let facing=sqrt(max(0.,1.-d));
        let eye=normalize(eyePosition()-v.world);
        // Follow the projected velocity of the bead, including its elongated highlight.
        let up=v.normal;
        let dome=normalize(cross(up,eye)*disk.x+up*disk.y+eye*facing);
        let ray=reflect(-eye,dome);
        let fresnel=.0204+.9796*pow(1.-facing,5.);
        let sky=panorama(ray,1.8);
        let glint=pow(max(0.,dot(ray,sunlight())),46.);
        let lens=vec3f(.045,.083,.098)*scene.exterior.rgb;
        let bead=mix(lens,sky,.095+.70*fresnel+.53*smoothstep(.21,.62,ray.y));
        let spray=mix(vec3f(.37,.49,.53)*scene.exterior.rgb,sky,.42+.49*fresnel);
        let color=mix(spray,bead,v.tree.z)+glint*scene.sunRadiance.rgb;
        let opacity=(.57-.17*v.tree.z+.27*fresnel+.25*glint)*(1.-smoothstep(.59,1.,d))
                *sqrt(v.tree.y)*(1.-smoothstep(.65,1.,v.tree.x));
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
    return encodeSurface(v,shade(32.,v,MaterialOffset(),px,py,gx,gy,INSTANCED_PROPS),underwater);
}

// Instanced props and moving objects never draw the terrain materials. Keep
// the large shoreline graph out of these programs, including parallax.
fn objectColor(v:Surface,shift:MaterialOffset,batch:u32)->vec4f {
    let uv=vec4f(v.uvMaterial.xy,v.lodPlane.xy);
    let gx=dpdx(uv);let gy=dpdy(uv);let px=dpdx(v.world);let py=dpdy(v.world);
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    return encodeSurface(v,shade(floor(v.uvMaterial.z+.5),v,shift,px,py,gx,gy,batch),underwater);
}

@fragment fn movingFragment(v:Surface)->@location(0) vec4f {
    return objectColor(v,MaterialOffset(),ACTORS);
}

@fragment fn propFragment(v:Surface)->@location(0) vec4f {
    return objectColor(v,MaterialOffset(),INSTANCED_PROPS);
}

fn sceneColorAt(v:Surface,shift:MaterialOffset,landscape:bool)->vec4f {
    let px=dpdx(v.world);let py=dpdy(v.world);
    // Capture gradients before divergent exits. Do not run sediment, cliff or
    // pebble filtering on the clipped bed of either the mirror or the main view.
    let uv=vec4f(v.uvMaterial.xy,v.lodPlane.xy);
    let gx=dpdx(uv);let gy=dpdy(uv);
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    let raw=floor(v.uvMaterial.z+.5);
    // In the static object batches only the cabin and dock granite uses the
    // terrain shader. Parallax also draws the island and mountain surveys.
    if(raw==3. || (landscape && (raw==2. || raw==12. || raw==17.))){
        let mat=select(3.,raw,landscape);
        return encodeSurface(v,terrainColor(v,shift,px,py,mat,gx.xy,gy.xy),underwater);
    }
    return encodeSurface(v,shade(raw,v,shift,px,py,gx,gy,SHORE_OBJECTS),underwater);
}

// The local terrain grid contains only island earth. The mountain batch
// holds the elevation survey and its banks. Keep the optional parallax
// path general so it can also shade dock granite and other static props.
@fragment fn terrainFragment(v:Surface)->@location(0) vec4f {
    let px=dpdx(v.world);let py=dpdy(v.world);
    let dx=dpdx(v.uvMaterial.xy);let dy=dpdy(v.uvMaterial.xy);
    let mat=2.;
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    if(scene.surfaceRelief.w>0. && ridgeWindow(v.world.xz)>0.
        && ridgeDistance(distance(eyePosition(),v.world))>0.){discard;return vec4f(0.);}
    return encodeSurface(v,terrainColor(v,MaterialOffset(),px,py,mat,dx,dy),underwater);
}

@fragment fn basinFragment(v:Surface)->@location(0) vec4f {
    let px=dpdx(v.world);let py=dpdy(v.world);
    let dx=dpdx(v.uvMaterial.xy);let dy=dpdy(v.uvMaterial.xy);
    let mat=select(17.,12.,v.uvMaterial.z<14.5);
    let underwater=submergedSurface(v);
    if(underwater && hiddenBed(v)){discard;return vec4f(0.);}
    return encodeSurface(v,terrainColor(v,MaterialOffset(),px,py,mat,dx,dy),underwater);
}

@fragment fn fragmentMain(v:Surface)->@location(0) vec4f {
    return sceneColorAt(v,MaterialOffset(),false);
}
fn parallaxShift(v:Surface)->MaterialOffset {
    let mat=sceneryMaterial(round(v.uvMaterial.z));
    return materialOffset(v,mat,sceneryNormal(v,mat),dpdx(v.world),dpdy(v.world),
            dpdx(v.uvMaterial.xy),dpdy(v.uvMaterial.xy));
}
@fragment fn parallaxFragment(v:Surface)->@location(0) vec4f {
    return sceneColorAt(v,parallaxShift(v),true);
}
@fragment fn propParallaxFragment(v:Surface)->@location(0) vec4f {
    return objectColor(v,parallaxShift(v),INSTANCED_PROPS);
}

@vertex fn waterDepthVertex(@location(0) position:vec3f, @location(2) uv:vec2f,
        @location(4) patchInfo:vec4f, @location(5) lod:vec2f)->WaterSurface {
    return waveSurface(position,uv,patchInfo,lod);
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
    var height=waves.height+hullWave(xz).x*(1.-smoothstep(.55,1.8,spacing));
    var gradient=waves.slope;
    if(spacing<.055){
        // At the lens the short wind ripples have a silhouette. Filter
        // their displacement out as the tessellation merges offshore.
        let weight=1.-smoothstep(.014,.055,spacing);
        let k=vec2f(18.4,21.7);
        let l=vec2f(-33.1,38.5);
        let phase=vec2f(dot(k,xz),dot(l,xz))-scene.eyeTime.w*vec2f(16.7,22.45);
        let amplitude=weight*vec2f(.0027,.0013);
        height+=dot(amplitude,sin(phase));
        let tilt=amplitude*cos(phase);
        gradient+=tilt.x*k+tilt.y*l;
    }
    o.world=vec3f(xz.x,height,xz.y);
    // Carry the actual world-space sampling pitch, including the merge interval.
    o.normal=vec3f(-gradient.x,spacing,-gradient.y);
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
fn shoreLevel(pair:vec2f)->f32{
    return dot(pair,vec2f(65280.,255.))/1024.-32.;
}
fn shoreline(p:vec2f)->f32{
    if(all(p>=vec2f(-160.,-448.)) && all(p<vec2f(448.,128.))){
        // The headland uses an NW-SE diagonal throughout. Bilinear filtering
        // across it can clip water above the actual bank at a sharp bend.
        if(p.y< -136.){
            let ij=vec2i(floor(p))+512;
            let uv=fract(p);
            var edge=vec2i(0,1);
            if(uv.x>uv.y){edge=vec2i(1,0);}
            let a=shoreLevel(textureLoad(stoneColor,ij,0).ba);
            let c=shoreLevel(textureLoad(stoneColor,ij+vec2i(1),0).ba);
            let b=shoreLevel(textureLoad(stoneColor,ij+edge,0).ba);
            return a*(1.-max(uv.x,uv.y))+b*abs(uv.x-uv.y)+c*min(uv.x,uv.y);
        }
        let ba=textureSampleLevel(stoneColor,rockSampler,(p+512.5)/1024.,0.).ba;
        let coarse=shoreLevel(ba);
        if(abs(coarse)<1.8 && all(p>=vec2f(-72.,-68.)) && all(p<vec2f(24.,72.))){
            let uv=(vec2f(512.5,.5)+(p+vec2f(72.,68.))*4.)/1024.;
            let fine=shoreLevel(textureSampleLevel(stoneColor,rockSampler,uv,0.).rg);
            return mix(fine,coarse,smoothstep(1.3,1.8,abs(coarse)));
        }
        return coarse;
    }
    let st=vec2f(dot(p,vec2f(.10452846,.9945219)),dot(p,vec2f(-.9945219,.10452846)))/BASIN_STEP+BASIN_ORIGIN;
    if(any(st<vec2f(0.)) || any(st>=vec2f(2.*BASIN_ORIGIN))){return 10000.;}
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
    let haze=underwaterLight(bounce,dist);
    let floorReturn=mix(haze,bed,exp(-dist*vec3f(.37,.175,.16)));
    let mirror=submergedTimber(p,bounce,dist,floorReturn,haze);
    var surface=mirror;
    if(k>0.){
        let sky=panorama(intoAir,.7);
        let fresnel=.021+.979*pow(1.-sqrt(k),5.);
        surface=mix(sky,mirror,fresnel);
    }
    return throughWater(surface,p);
}

// Let the wash blend with the actual stones. Keep a 5 mm guard beyond
// the deepest translucent film, even at the crest of a breaker.
const MAX_SHEET_DEPTH:f32=.155;

@fragment fn waterDepthFragment(v:WaterSurface)->@location(0) vec4f {
    if(insideCanoe(v.world)){discard;}
    if(v.bank>.5 && v.world.y-shoreline(v.world.xz)<MAX_SHEET_DEPTH+.005){discard;}
    return vec4f(0.);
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
    // Resolve a thin film over the visible grains and stones before the
    // refracted bed takes over. The terrain still wins the dry depth test.
    var sheet=0.;
    if(scene.debugLake.w>1.5 && v.bank>.5){
        let nearby=1.-smoothstep(.5*SHEET_RANGE,SHEET_RANGE,distance(v.world,scene.eyeTime.xyz));
        let thickness=mix(.113,MAX_SHEET_DEPTH,v.surf.w);
        sheet=nearby*(1.-dive)*(1.-smoothstep(.004,thickness,v.world.y-shoreY));
        if(sheet>=1.){discard;return vec4f(0.);}
    }
    var below=vec3f(0.);
    if(dive>0.){
        if(dive<1.){
            // A finite aperture sees both sides of a ripple as it passes
            // the near plane. Blend in eye depth, even on a tilted wave.
            let crossing=smoothstep(.0,.24,dive)*(1.-smoothstep(.81,1.,dive));
            sheet=max(sheet,(1.-smoothstep(.076,.138,1./v.clip.w))*crossing);
            // A nearby crest can show its underside to the upper part of the view.
            let ray=normalize(v.world-scene.eyeTime.xyz);
            dive=smoothstep(.08,.92,dive+dot(ray,vec3f(v.normal.x,1.,v.normal.z))*2.4*dive*(1.-dive));
        }
        below=underside(v,px,py);
        if(dive==1.){return vec4f(below,1.-sheet);}
    }
    var air=vec4f(v.tint,v.inclination);
    // At lake level the fine nearby patches resolve the short paths, and grazing paths
    // average many columns. From above, a far triangle can span an entire wisp.
    let resolve=smoothstep(5.,20.,scene.eyeTime.y)*smoothstep(60.,125.,length(v.world.xz-scene.eyeTime.xz));
    if(resolve>0. && scene.atmosphere.x>.5){air=mix(air,lakeAir(v.world),resolve);}
    let surface=withViewCloud(lake(v,px,py,shoreY)*air.a+air.rgb,v.world);
    return vec4f(mix(surface,below,dive),1.-sheet);
}
