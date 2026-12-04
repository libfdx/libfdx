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
    debugLake : vec4f,  // Fish, scene reflections, wake and spray, lakebed.
    surveyHeights : vec4f, // Near, basin and overhead ground elevations; trees enabled.
    shaftElbow : vec4f,
    capElbow : vec4f,
    bladeTwist : vec2f,
    // Field and map passes use xy for their dimensions. Scene draws use x for the ridge near plane,
    // negative y for Performance shading, z for material relief, and w for the ridge depth convention.
    surfaceRelief : vec4f,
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
    let dir = sunlight();
    let right = normalize(cross(vec3f(0.,1.,0.),dir));
    let up = cross(dir,right);
    let center = vec3f(scene.surveyCenters.x,scene.surveyHeights.x+2.,scene.surveyCenters.y);
    let texel=46./2048.;
    let origin=round(vec2f(dot(center,right),dot(center,up))/texel)*texel;
    return vec3f((vec2f(dot(p,right),dot(p,up))-origin)/23.,.50-dot(p-center,dir)/88.);
}

fn valleyPosition(p:vec3f)->vec3f {
    let dir=sunlight();let right=normalize(cross(vec3f(0.,1.,0.),dir));let up=cross(dir,right);
    let d=p-vec3f(0.,480.,0.);
    return vec3f(dot(d,right)/10500.,dot(d,up)/10500.,.5-dot(d,dir)/34000.);
}
// Orthographic depth measured from the sky. Retains the height of overhanging limbs and eaves.
fn skyPosition(p:vec3f)->vec3f {
    return vec3f((p.x-scene.localMaps.x)/35.,(p.z-scene.localMaps.y)/35.,(scene.surveyHeights.z+25.-p.y)/30.);
}
fn distantPosition(p:vec3f)->vec3f {
    let dir=sunlight(); let right=normalize(cross(vec3f(0.,1.,0.),dir)); let up=cross(dir,right);
    let d=p-vec3f(scene.surveyCenters.z,scene.surveyHeights.y+14.,scene.surveyCenters.w);
    return vec3f(dot(d,right)/380.,dot(d,up)/380.,.5-dot(d,dir)/1300.);
}
fn depthPosition(p:vec3f)->vec3f {
    if(scene.passInfo.x==8.){return valleyPosition(p);}
    if(scene.passInfo.x==9.){return lightPosition(p);}
    if(scene.passInfo.x==6.) {return vec3f((p.x-scene.surveyCenters.z)/640.,(p.z-scene.surveyCenters.w)/640.,.5-p.y/36.);}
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
@vertex fn vertexMain(v:Input)->Surface { return transformSurface(v, true); }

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

fn transformSurface(v : Input, animated:bool) -> Surface {
    var o : Surface;
    let surfaceCode=round(255.*v.paint.a);
    var uvMaterial=vec3f(v.uv,timberMaterial(surfaceCode));
    let xy=(v.packedNormal.xz*65280.+v.packedNormal.yw*255.)/65535.*2.-1.;
    var authoredNormal=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
    if(authoredNormal.z<0.){authoredNormal=vec3f((1.-abs(xy.yx))*select(vec2f(-1.),vec2f(1.),xy>=vec2f(0.)),authoredNormal.z);}
    authoredNormal=normalize(authoredNormal);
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
    if(!animated && species<30. && all(v.placement==vec4f(0.,0.,0.,1.)) && all(v.rotation==vec2f(1.,0.))){
        // These vertices were baked into world space. Scenery passes only draw
        // them to the main or mirrored camera and require no instance or rig math.
        let wind=vegetationPose(v.position,uvMaterial.xy,species,woodBend);
        o.world=v.position+wind.delta;
        let renderY=select(o.world.y,-o.world.y,scene.passInfo.x==1.);
        o.clip=scene.viewProjection*vec4f(o.world.x,renderY,o.world.z,1.);
        o.normal=vec3f(authoredNormal.x,authoredNormal.y-dot(authoredNormal.xz,wind.tilt),authoredNormal.z);
        o.uvMaterial=uvMaterial;o.tint=tint;
        return o;
    }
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
        let radius=max(v.placement.w,.72/pixels);
        let speeds=vec2f(v.rotation.x%256.,floor(v.rotation.x/256.));
        let velocity=vec3f((speeds.x-128.)/12.,v.rotation.y%32.-16.,(speeds.y-128.)/12.);
        let travel=velocity-dir*dot(velocity,dir);
        let axis=normalize(travel+.0001*up);
        p=centre+cross(axis,dir)*radius*v.position.x+axis*(radius+min(.040,length(travel)*.0045))*v.position.y;
        o.tree=vec4f(floor(v.rotation.y/32.)/127.,min(1.,v.placement.w/radius),length(velocity),0.);
    }
    if(mat>=30 && mat<=32){
        let center=v.placement.xyz+vec3f(0.,8.*v.placement.w,0.);
        let pixels=16.*v.placement.w*scene.hullState.w/max(1.,distance(scene.eyeTime.xyz,center));
        let staticCard=scene.passInfo.x==5. || scene.passInfo.x==8.;
        let fade=select(select(1.-smoothstep(110.,245.,pixels),0.,scene.passInfo.x>=2.),1.,staticCard);
        o.tree=vec4f(fade,0.,c,s);
        if(mat==30){
            if(scene.passInfo.x<1.5){o.tree.x*=smoothstep(1.6,4.6,pixels);}
            var eye=scene.eyeTime.xyz;
            if(scene.passInfo.x==1.){eye.y=-eye.y;}
            var ray=normalize(eye-center);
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
        o.tree.x=select(smoothstep(46.,96.,projected),select(0.,1.,scene.passInfo.x==3. || scene.passInfo.x==4. || scene.passInfo.x==9.),scene.passInfo.x>1.5);
    }
    // The static shadow and overhead maps use the reduced ground-cover meshes.
    if((floorInstance || beddedStone) && scene.passInfo.x>1.5){o.tree.x=0.;}
    // Coverage is constant across a placement at either end of the LOD blend.
    // Clip these triangles before the vertex projection and the alpha-tested fragment pass.
    if ((mat==30. && o.tree.x<=0.) || ((mat==31. || mat==32.) && o.tree.x>=1.)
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
    if(animated && scene.passInfo.x<-.5 && mat==40){
        // Refract the whole animal through one swell tangent. Wavelengths shorter than
        // its body still scatter reflected light on the water without tearing its silhouette.
        let center=v.placement.xyz;
        let wave=windSurface(center.xz,t,fetchExposure(center.xz),.60*bodyScale,vec2f(0.),vec2f(0.));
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
        renderPosition=p+up*(max(0.,dot(surface-p,up))*(1.-ratio));
    }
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
    let fir=mat>=30. && mat<=32.;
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
        let needlesTint=mix(vec3f(.67,.81,.81),vec3f(.91,.90,.74),.53*stand+.47*s*s);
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
    if(scene.debugLight.y<.5){return 1.;}
    let sun=scene.sunDirection.xyz;
    let base=p.xz+sun.xz*(max(0.,940.-p.y)/sun.y);
    let morning=scene.sunDirection.w>.25;
    let uv=fract((base*cloudScale(morning).xz+cloudOffset(scene.eyeTime.w,morning))/6144.);
    let light=textureSampleLevel(landscape,skySampler,uv,0.).a;
    return mix(light,1.,smoothstep(940.,cloudTop(morning),p.y));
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
        let farUv=nativeUv(outer.xy);
        var lit=0.;
        for(var tap=0;tap<4;tap++) {
            let offset=(vec2f(fract(f32(tap)*.5)*2.,floor(f32(tap)*.5))-.5)/2048.;
            let depth=textureSampleLevel(distantDepth,distantSampler,(farUv+offset)*vec2f(.5,1.),0.).rg;
            lit+=smoothstep(outer.z-.0009,outer.z-.00030,depth.x+depth.y/255.);
        }
        distant=mix(lit*.25,mountain,smoothstep(.76,.99,midExtent));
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
    return smoothstep(.999982,.999995,mu)+.085*pow(forward,490.)+.016*pow(forward,125.);
}
fn panorama(ray:vec3f,lod:f32)->vec3f {
    if(scene.debugLight.x<.5){return vec3f(.018,.025,.03);}
    let direction=skyUv(ray);
    let sample=textureSampleLevel(landscape,skySampler,vec2f(direction.x,clamp(2.*direction.y,.001,.999)),lod);
    let radiance=exp2(sample.rgb*4.)-vec3f(1.);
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
fn valueHash(p:vec2f)->f32 {
    let h=fract(vec3f(p.xyx)*vec3f(.1031,.1030,.0973));
    let q=h+dot(h,h.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}
fn valueNoise(p:vec2f)->f32 {
    let cell=floor(p);let f=fract(p);let u=f*f*(3.-2.*f);
    return mix(mix(valueHash(cell),valueHash(cell+vec2f(1.,0.)),u.x),
               mix(valueHash(cell+vec2f(0.,1.)),valueHash(cell+vec2f(1.)),u.x),u.y);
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
    let phase=.07958*(.40+.60*(1.-.59*.59)/pow(1.+.59*.59-1.18*mu,1.5));
    let beam=scene.sunRadiance.rgb*phase*cloudLight(eye+ray*(.5*(start+end)));
    let fill=vec3f(.021,.028,.038);
    var light=vec3f(0.);var through=1.;var t=start;
    // Stable integration planes stay fixed in the forest when the canoe translates.
    let axis=abs(ray);var k=0u;if(axis.y>axis.x){k=1u;}if(axis.z>axis[k]){k=2u;}
    let interval=1.65/abs(ray[k]);let coord=(eye[k]*sign(ray[k])+t*abs(ray[k]))/1.65;
    var next=t+(1.-fract(coord))*interval;
    for(var i=0;i<46;i++){
        let stop=min(next,end);let medium=woodlandCell(origin+direction*((t+stop)*.5));
        let tau=.034*medium.x*(stop-t);let alpha=1.-exp(-tau);
        light+=through*alpha*(fill+beam*(medium.y/max(.001,medium.x)));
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
    let phase=.048+.12*pow(mu,5.)+.38*pow(mu,24.);
    let daylight=scene.sunRadiance.rgb;
    let ambient=select(vec3f(.28,.33,.40),vec3f(.44,.56,.67),scene.sunDirection.w>.25);
    var light=vec3f(0.);var through=1.;var prev=0.;
    // On long rays concentrate shadow samples near the observer to resolve gaps
    // between the nearby trees.
    let steps=min(10,2+i32(ceil(distance/90.)));
    for(var i=1;i<=steps;i++){
        let u=f32(i)/f32(steps);let next=distance*u*u;
        let travel=next-prev;let p=origin+ray*(.5*(prev+next));prev=next;
        let altitude=max(0.,p.y);
        let haze=.000073*exp(-altitude*.0012)+.000050*exp(-altitude*.007);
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
    return vec2f(max(1024.,cloudChartWidth(scene.atmosphere.zw)),512.+scene.atmosphere.w+ceil(.5*scene.atmosphere.w));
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
    let inner=valleyStart-6.;
    let inside=inner*inner-dot(start.xz,start.xz);
    let offset=inletOffset(start.xz);
    let margin=abs(offset)-(inletWidth+inletBend+6.);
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
    let delta=end-eye;let distance=max(.001,length(delta));let ray=delta/distance;
    let through=lakeMist(eye,ray,distance);
    let mu=max(0.,dot(ray,sunlight()));
    let mistLight=vec3f(.38,.47,.53)+scene.sunRadiance.rgb*(.078+.13*pow(mu,6.));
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
fn cloudViewUv(ray:vec3f,entry:f32,exit:f32)->vec2f {
    let cp=scene.cloudProjection;
    let eye=eyePosition();
    let capture=vec3f(cp[0].w,cp[1].w,cp[2].w);
    let wind=vec3f(8.,0.,3.2)/cloudScale(scene.sunDirection.w>.25);
    let age=clamp(scene.eyeTime.w-cp[3].x,0.,.12);
    let depth=entry+clamp(.35*(exit-entry),80.,900.);
    let direction=ray+(eye-capture-wind*age)/depth;
    let plane=vec2f(dot(direction,cp[0].xyz),scene.passInfo.y*dot(direction,cp[1].xyz));
    return .5+.5*plane/max(.00001,dot(direction,cp[2].xyz));
}
// Each texel records premultiplied in-scattered light and remaining transmittance.
fn cloudSample(uv:vec2f,index:f32)->vec4f {
    if(index<.5){return vec4f(0.,0.,0.,1.);}
    let mirrored=scene.passInfo.x==1.;
    let full=select(scene.atmosphere.zw,ceil(.5*scene.atmosphere.zw),mirrored);
    var size=full;var origin=vec2f(0.,512.+select(0.,scene.atmosphere.w,mirrored));
    if(index<CLOUD_DEPTHS){
        size=cloudSliceSize(full);
        let tile=index-1.;
        origin+=vec2f(full.x,0.)+size*vec2f(tile%5.,floor(tile/5.));
    }
    let texel=origin+clamp(uv*size,vec2f(.5),size-.5);
    let bank=textureSampleLevel(brdfMap,brdfSampler,texel/airAtlasSize(),0.);
    return vec4f(exp2(4.*bank.rgb)-1.,bank.a);
}
fn cloudToSurface(ray:vec3f,range:f32,hit:vec2f)->vec4f {
    let uv=cloudViewUv(ray,hit.x,hit.y);
    if(range>=hit.y){return cloudSample(uv,CLOUD_DEPTHS);}
    let span=hit.y-hit.x;
    let slice=CLOUD_DEPTHS*clamp(cloudDepthFraction(span,ray.y,range-hit.x),0.,1.);
    let i=min(CLOUD_DEPTHS-1.,floor(slice));let f=slice-i;
    let a=cloudSample(uv,i);let b=cloudSample(uv,i+1.);
    // Interpolate transmission in optical depth. Convert the same fraction of
    // extinction to in-scattered radiance, including an optically thin interval.
    let ratio=clamp(b.a/max(.00001,a.a),.00001,1.);
    var weight=f;
    if(ratio<.995){weight=(1.-pow(ratio,f))/(1.-ratio);}
    return mix(a,b,weight);
}
fn withViewCloud(clear:vec3f,end:vec3f)->vec3f {
    let eye=eyePosition();let morning=scene.sunDirection.w>.25;
    if(scene.debugLight.y<.5 || max(eye.y,end.y)<=CLOUD_BASE || min(eye.y,end.y)>=cloudTop(morning)){return clear;}
    let delta=end-eye;let range=length(delta);let ray=delta/max(.00001,range);
    let hit=cloudInterval(eye.y,ray.y,morning);
    if(range<=hit.x || hit.y<=hit.x){return clear;}
    let cloud=cloudToSurface(ray,range,hit);
    if(cloud.a>=1.){return clear;}
    var front=vec4f(0.,0.,0.,1.);
    if(hit.x>.01){front=lakeAir(eye+ray*hit.x);}
    return clear*cloud.a+front.rgb*(1.-cloud.a)+front.a*cloud.rgb;
}
fn aerial(color:vec3f,end:vec3f)->vec3f {
    let air=lakeAir(end);
    return withViewCloud(color*air.a+air.rgb,end);
}
fn indirect(n:vec3f,view:vec3f,albedo:vec3f,metallic:f32,rough:f32,fibres:f32)->vec3f {
    let reflected=reflect(-view,n);
    let ndv=clamp(dot(n,view),0.,1.);
    var diffuse:vec3f;
    var spec:vec3f;
    var brdf:vec2f;
    if(scene.sunRadiance.w < 0.) {
        diffuse=mix(vec3f(.085,.10,.067),panorama(n,6.),smoothstep(-.18,.32,n.y));
        spec=mix(panorama(reflected,rough*7.),diffuse,rough*rough);
        brdf=vec2f(1.-.5*rough,.025*pow(1.-ndv,5.));
    }else{
        let exposure=select(vec3f(.85,.83,.80),vec3f(.91),scene.sunDirection.w>.25);
        diffuse=exposure*textureSampleLevel(irradianceMap,irradianceSampler,skyUv(n),0.).rgb;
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
        let density=dry*stand*(1.-smoothstep(.70,.98,edge))*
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
    let farQ=(p.xz-scene.surveyCenters.zw)/640.;
    var wide=vec4f(.15,.18,.17,1.);
    if(all(abs(farQ)<vec2f(1.))){
        let extent=max(abs(farQ.x),abs(farQ.y));
        wide=mix(textureSampleLevel(floorMap,floorSampler,nativeUv(farQ),0.),wide,smoothstep(.92,.998,extent));
    }
    if(extent>=1.){return wide;}
    return mix(textureSampleLevel(canopy,canopySampler,nativeUv(q),0.),wide,smoothstep(.85,.998,extent));
}
fn bedDepth(p:vec3f)->f32 {return submerged(p).a*17.-1.;}

// Intersect the perturbed ray with depth from the mirrored camera. Sky rays sample the
// environment directly, including rays leaving the mirror's field of view.
struct WaterSurface {
    @builtin(position) clip:vec4f, @location(0) world:vec3f, @location(1) normal:vec3f,
    @location(2) tint:vec3f, @location(3) tree:vec2f, @location(4) inclination:f32,
    @location(5) @interpolate(flat) captureX:vec4f, @location(6) @interpolate(flat) captureY:vec4f,
    @location(7) @interpolate(flat) captureW:vec4f,
};
fn mirrorRay(v:WaterSurface, p:vec3f, ray:vec3f, footprint:f32, slopeVariance:f32)->vec3f {
    let mirrorEye=vec3f(v.captureX.w,v.captureY.w,v.captureW.w);
    let offset=p-mirrorEye;
    let start=vec4f(dot(v.captureX.xyz,offset),dot(v.captureY.xyz,offset),0.,dot(v.captureW.xyz,offset));
    let direction=vec4f(dot(v.captureX.xyz,ray),dot(v.captureY.xyz,ray),0.,dot(v.captureW.xyz,ray));
    let skyLod=clamp(.48+1.65*log2(1.+footprint),.48,4.5);
    if(scene.debugLake.y<.5){return panorama(ray,skyLod);}
    let size=vec2f(textureDimensions(reflection,0));let pixel=1./size;
    let extent=max(vec2f(1.),floor(size*scene.crew.w+.5))*pixel;
    let lo=.5*pixel;let hi=extent-lo;
    // For a unit ray the squared radial distance is a quadratic in the march distance.
    let delta=p-mirrorEye;let originSquared=dot(delta,delta);let twiceProjection=2.*dot(delta,ray);
    var left=0.;var right=.23;var found=false;
    for(var i=0;i<16;i++){
        let clip=start+right*direction;
        if(clip.w<=.03){break;}
        let uv=nativeUv(clip.xy/clip.w);
        if(any(uv<vec2f(0.)) || any(uv>vec2f(1.))){break;}
        let depth=textureSampleLevel(reflection,lakeSampler,clamp(uv*extent,lo,hi),0.).a;
        let radial=depth*depth*32768.;
        if(depth<.999 && originSquared+right*(twiceProjection+right)>radial*radial){found=true;break;}
        left=right;right=right*2.12+.20;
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
fn lake(v:WaterSurface,px:vec3f,py:vec3f)->vec3f {
    let p=v.world;let t=scene.eyeTime.w;
    let view=normalize(scene.eyeTime.xyz-p);
    let footprint=max(length(px.xz),length(py.xz));
    let boatWave=hullWave(p.xz);
    let fetch=fetchExposure(p.xz);
    var swellSlope=-v.normal.xz;
    var windHeight=v.tree.y;
    var swellVariance=0.;
    let distanceToEye=length(p.xz-scene.eyeTime.xz);
    if(distanceToEye>10.){
        // Beyond the fine mesh, resolve crests against the pixel footprint instead of the
        // triangle size. Energy too fine for the pixel goes into the reflection lobe.
        let resolved=windSurface(p.xz,t,fetch,0.,px.xz,py.xz);
        let blend=smoothstep(10.,26.,distanceToEye);
        swellVariance=resolved.variance*blend;
        swellSlope=mix(swellSlope,resolved.slope,blend);
        windHeight=mix(windHeight,resolved.height,blend);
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
    if(horizon>0.){reflectedColor=mix(reflectedColor,mirrorRay(v,p,reflectedRay,footprint,variance),horizon);}
    let ray=refract(-view,n,1./1.333);
    // Bracket the first bed crossing, then intersect its local linear segment.
    // A flat lakebed converges in one refinement; uneven banks retain bisection.
    let depth=bedDepth(p)+p.y;
    var far=17.;
    if(scene.debugLake.w>.5){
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
    let hit=p+ray*far;
    let bedSample=submerged(hit);
    let transmission=exp(-far*vec3f(.69,.29,.19));
    let bottomLight=panorama(vec3f(0.,1.,0.),6.);
    let bottomSun=scene.sunRadiance.rgb*sunlight().y*shadowAt(hit,vec3f(0.,1.,0.))/PI;
    let bedLighting=bottomLight*.50+bottomSun*exp(-max(0.,bedSample.a*17.-1.)*vec3f(.50,.22,.15));
    var water=mix(vec3f(.009,.039,.045),linear(bedSample.rgb)*bedLighting,transmission);
    if(scene.debugLake.x>.5 && distanceToEye<100.){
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
                let lit=mix(vec3f(.009,.039,.045),fish.rgb*inv,exp(-travel*vec3f(.69,.29,.19)));
                water=mix(water,lit,coverage*smoothstep(travel-.045,travel+.045,far));
            }
        }
    }
    let f=.0204+.9796*pow(1.-clamp(dot(n,view),0.,1.),5.);
    let rough=clamp(pow(.0013+variance*.54,.25),.19,.43);
    let sparkle=min(3.,highlight(n,view,sunlight(),rough,.0204));
    var sun=scene.sunRadiance.rgb*sparkle;
    if(sparkle>.001){sun*=shadowAt(p,vec3f(0.,1.,0.));}
    let surface=mix(water,reflectedColor,f)+sun;
    // Only the high, steep downwind faces in exposed gusts begin to break.
    let windCrest=smoothstep(.13,.36,windHeight)*smoothstep(.035,.15,-dot(swellSlope,vec2f(.62,.78)))
                 *smoothstep(.42,.88,fetch.x)*smoothstep(.43,.85,gust)*(1.-smoothstep(.55,3.2,footprint));
    if((depth>=.61 || depth<=-.085) && wake==0. && bubbles==0. && disturbed==0. && windCrest==0.){return surface;}
    let crestHeight=p.y;

    let rising=smoothstep(-.10,.44,v.tree.x);
    let shallows=(1.-smoothstep(.025,.61,max(0.,depth)))*smoothstep(-.085,.035,depth);
    let breaker=shallows*(.26+.74*rising)*(.38+.62*smoothstep(-.14,.15,crestHeight));
    let activity=clamp(disturbed+.95*bubbles+min(.34,.19*wake)+breaker*1.35+.54*windCrest,0.,1.);
    if(activity<=0.){return surface;}
    let drift=p.xz+vec2f(.065,-.04)*t;
    let clumps=valueNoise(drift*4.7+vec2f(.13,-.19)*t);
    let filaments=valueNoise(drift*19.+vec2f(clumps*2.4));
    let flecks=valueNoise(drift*57.);
    let lace=smoothstep(.59-activity*.19,.72-activity*.19,.55*clumps+.32*filaments+.13*flecks);
    let cell=abs(.55*clumps+.45*filaments-.52);
    let rims=1.-smoothstep(.025,.105,cell);
    let foam=activity*mix(.55*lace+.45*rims,.43,smoothstep(.028,.27,footprint));
    let whitewater=vec3f(.48,.60,.59)*(.45+bottomLight*.41+bottomSun*.55);
    return mix(surface,whitewater,.84*foam);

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
    return vec4f(aerial(vec3f(.34,.32,.30)+vec3f(.26,.32,.45)*scene.illumination.w,center),opacity);
}
// Four wrapped scans share a colour atlas and matched normal/roughness/AO tiles.
fn geoUv(uv:vec2f,tile:vec2f)->vec2f {
    return .5*(tile+(vec2f(4.)+fract(uv)*1016.)/1024.);
}
// Preserve grain and pebble detail at a grazing angle on backends with isotropic samplers.
fn surfaceColor(map:texture_2d<f32>, surfaceSampler:sampler, uv:vec2f, dx:vec2f, dy:vec2f)->vec3f {
    let size=vec2f(textureDimensions(map,0));
    let ax=length(dx*size);let ay=length(dy*size);
    if(max(ax,ay)<2.*max(1.,min(ax,ay))){return textureSampleGrad(map,surfaceSampler,uv,dx,dy).rgb;}
    let major=select(dy,dx,ax>=ay);
    let gx=select(dx,dx*.25,ax>=ay);let gy=select(dy*.25,dy,ax>=ay);
    return .25*(textureSampleGrad(map,surfaceSampler,uv-.375*major,gx,gy).rgb+
                textureSampleGrad(map,surfaceSampler,uv-.125*major,gx,gy).rgb+
                textureSampleGrad(map,surfaceSampler,uv+.125*major,gx,gy).rgb+
                textureSampleGrad(map,surfaceSampler,uv+.375*major,gx,gy).rgb);
}
fn geoColor(uv:vec2f,tile:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    return surfaceColor(geology,stoneSampler,geoUv(uv,tile),dx*.496,dy*.496);
}
// The meadow and path scans share an atlas with unrelated neighbours. Wrap the
// filter footprint inside its own panel, including where both axes wrap at once.
fn floorPanelTap(st:vec2f,dx:vec2f,dy:vec2f,panel:f32,surface:bool)->vec4f {
    let scale=vec2f(.5,1.);
    let at=(st+vec2f(panel,0.))*scale;
    if(surface){return textureSampleGrad(detail,detailSampler,at*.5,dx*scale*.5,dy*scale*.5);}
    return vec4f(surfaceColor(floorMap,floorSampler,at,dx*scale,dy*scale),1.);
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
    let azimuthDead=.38*distant;
    let t=clamp((fract(v.tree.y)-azimuthDead)/(1.-2.*azimuthDead),0.,1.);
    let blendAzimuth=t>0. && t<1.;
    let dead=.27*distant;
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
    if(base.a<mix(.25,.37,distant)){discard;}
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
@vertex fn skyVertex(v:Input)->CloudRay {
    var out:CloudRay;out.ray=v.position;
    let dir=vec3f(v.position.x,select(v.position.y,-v.position.y,scene.passInfo.x==1.),v.position.z);
    out.clip=scene.viewProjection*vec4f(scene.eyeTime.xyz+dir,1.);
    return out;
}
@fragment fn skyFragment(v:CloudRay)->@location(0) vec4f {
    let eye=eyePosition();let ray=normalize(v.ray);let sun=sunlight();
    let morning=scene.sunDirection.w>.25;let direct=select(0.,1.,scene.sunRadiance.r>0.);
    let mu=dot(ray,sun);
    let sky=clearAtmosphere(ray,sun,morning,direct)+3.25*solarDisc(mu)*scene.sunRadiance.rgb;
    let flash=vec3f(.65,.81,1.1)*scene.illumination.w*pow(max(0.,dot(ray,normalize(vec3f(.03,.23,-1.)))),9.);
    return vec4f(aerial(sky+flash,eye+ray*CLOUD_REACH),1.);
}
fn foliageIrradiance(world:vec3f,normal:vec3f,cover:f32)->vec3f{
    let sun=sunlight();let visibility=terrainShadow(world,normal);
    let up=.5+.5*normal.y;
    let skyIrr=select(vec3f(.66,.78,.91),vec3f(.74,.84,.95),scene.sunDirection.w>.25);
    let canopyFill=mix(vec3f(.36,.40,.30),skyIrr,.28+.72*up);
    let ndl=dot(sun,normal);
    let transmitted=max(0.,-ndl)*(.26+.24*pow(max(0.,dot(sun,normalize(world-eyePosition()))),3.));
    let scatter=.055+.74*max(0.,ndl)+transmitted;
    let probe=localIrradiance(world,normal,cover);
    return canopyFill*probe.a+scene.sunRadiance.rgb*cloudLight(world)*(scatter*visibility+probe.rgb);
}
fn foliageAir(world:vec3f,lit:vec3f)->vec3f{
    let haze=1.-exp(-length(eyePosition()-world)*.000125);
    return aerial(mix(lit,vec3f(.24,.30,.34),haze*.42),world);
}
fn foliageLight(world:vec3f,normal:vec3f,albedo:vec3f,cover:f32)->vec4f{
    return vec4f(foliageAir(world,albedo*foliageIrradiance(world,normal,cover)),1.);
}

struct GrassSurface {
    @builtin(position) clip:vec4f,
    @location(0) world:vec3f,
    @location(1) normal:vec3f,
    @location(2) pigment:vec3f,
};
@vertex fn grassVertex(v:Input)->GrassSurface {
    var o:GrassSurface;
    let cs=cos(v.rotation.x);let sn=sin(v.rotation.x);
    let rot=mat2x2f(cs,sn,-sn,cs);
    let grade=(vec2f(v.rotation.y%2048.,floor(v.rotation.y/2048.))-1024.)/512.;
    let flex=v.position.y*v.position.y;
    let rest=rot*v.position.xz*v.placement.w;
    let visibility=windVisibility(v.placement.xz);
    var pressure=0.;
    if(visibility>0.){pressure=windPressure(v.placement.xz+rest,scene.eyeTime.w)*visibility;}
    let xz=rest+WIND_AXIS*(pressure*min(.039,.24*flex*v.placement.w));
    o.world=v.placement.xyz+vec3f(xz.x,v.position.y*v.placement.w+dot(grade,xz),xz.y);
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
        light=sky+scene.sunRadiance.rgb*cloudLight(v.world)*visibility*(1.-.72*closure)*(.07+.72*max(0.,ndl)+.23*max(0.,-ndl));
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
@vertex fn sedgeVertex(v:Input)->Surface {
    var o=transformSurface(v,false);
    // Broad fans share incoming light across each curved section. The individual
    // leaf textures and their fractional coverage are still resolved per pixel.
    if(v.uv.x < -4.5){o.lodPlane=foliageIrradiance(o.world,o.normal,standCover(o.world));}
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
    if(leaf.a<mix(SEDGE_DISTANT,SEDGE_OPAQUE,weight) || (mirror && v.world.y < -.015)){discard;}
    let color=sedgeColor(v,leaf.rgb);
    if(mirror || scene.flue.w>.5){return vec4f(color,min(1.,sqrt(distance(eyePosition(),v.world)/32768.)));}
    return vec4f(color,1.);
}
@fragment fn sedgeEdgeFragment(v:Surface)->@location(0) vec4f {
    let uv=v.uvMaterial.xy;
    let leaf=plantTexel(uv,dpdx(uv),dpdy(uv));
    let weight=sedgeEdgeWeight(v.world);
    let cutoff=mix(SEDGE_DISTANT,SEDGE_OPAQUE,weight);
    if(weight<=0. || leaf.a<=.035 || leaf.a>=cutoff || (v.uvMaterial.z==38. && v.tree.x<1.)){discard;}
    return vec4f(sedgeColor(v,leaf.rgb),weight*(leaf.a-.035)/(cutoff-.035));
}
// Keep the transition mask attached to the object as the camera moves.
fn lodPattern(v:Surface)->f32 {
    let cell=floor(v.lodPlane.xy/max(.001,v.lodPlane.z));
    return fract(52.9829189*fract(dot(cell,vec2f(.06711056,.00583715))));
}

@fragment fn crownFragment(v:Surface)->@location(0) vec4f {
    let uv=v.uvMaterial.xy;let dx=dpdx(uv);let dy=dpdy(uv);
    let noise=lodPattern(v);
    let raw=floor(v.uvMaterial.z+.5);
    if((raw==30. && noise>=v.tree.x) || (raw==31. && noise<v.tree.x) || (scene.passInfo.x==1. && v.world.y < -.015)){discard;}
    var color:vec4f;var world=v.world;
    if(raw==30.){
        let crown=sampleCrown(v,uv,dx,dy);
        world=crown.world;
        color=foliageLight(world,crown.normal,linear(crown.leaf.rgb*v.tint),0.);
    }else{
        let leaf=plantTexel(uv,dx,dy);
        if(leaf.a<mix(.31,.16,smoothstep(12.,60.,distance(eyePosition(),v.world)))){discard;}
        color=foliageLight(v.world,normalize(v.normal),linear(v.tint*leaf.rgb*vec3f(.90,.96,.90)),0.);
    }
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

fn shade(v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f)->vec4f {
    let raw=floor(v.uvMaterial.z+.5);
    wildlifeCoverage(v,raw);
    let mat=sceneryMaterial(raw);
    if(raw>=35. && raw<=39. && !propLodVisible(v,raw)){discard;}
    var uv=v.uvMaterial.xy;
    let dx=dpdx(uv); let dy=dpdy(uv);
    let plankDx=dpdx(v.lodPlane.xy);let plankDy=dpdy(v.lodPlane.xy);
    let du=vec2f(max(.002,min(.016,abs(dx.x)+abs(dy.x))),0.);
    let dv=vec2f(0.,max(.002,min(.016,abs(dx.y)+abs(dy.y))));
    let luminance=vec3f(.30,.49,.21);
    var leaf=vec4f(0.);var crownNormal=vec3f(0.,1.,0.);var canopyWorld=v.world;
    if(raw>=30 && raw<=32){
        let noise=lodPattern(v);
        if((raw==30 && noise>=v.tree.x) || (raw!=30 && noise<v.tree.x)){discard;}
        if(raw==30){
            let crown=sampleCrown(v,uv,dx,dy);leaf=crown.leaf;crownNormal=crown.normal;canopyWorld=crown.world;
        }
    }
    let photographedFloor=mat==9. && uv.x<-.5;
    if(mat==4 || photographedFloor) {
        leaf=plantTexel(uv,dx,dy);
        var cutoff=select(.16,SEDGE_DISTANT,uv.x < -2.5 || fernChart(uv.x));
        if(mat==4.){cutoff=mix(.31,.16,smoothstep(12.,60.,distance(eyePosition(),v.world)));}
        if(raw==38. && (uv.x < -4.5 || fernChart(uv.x)) && v.tree.x>=1. && scene.passInfo.x==0.){
            cutoff=mix(SEDGE_DISTANT,SEDGE_OPAQUE,sedgeEdgeWeight(v.world));
        }
        if(leaf.a<cutoff){discard;}
    }
    if(mat==26 && textureSampleGrad(detail,detailSampler,uv,dx,dy).a<.5) {discard;}
    if(scene.passInfo.x>.5 && v.world.y < select(-.015,-.30,mat==7 || mat==11 || mat==23) && mat!=5) { discard; }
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
    let cover=standCover(v.world);
    let materialPoint=v.world+shift.world;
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
        let snow=neutral*smoothstep(.62,.86,min(habitat.r,min(habitat.g,habitat.b)))*smoothstep(320.,690.,v.world.y);
        let meadow=v.tint.b*(1.-slope);
        let swath=.5+.27*sin(dot(v.world.xz,vec2f(.079,.043))+1.7*sin(.021*v.world.z))+.20*cos(dot(v.world.xz,vec2f(-.036,.042)));
        let soil=mix(vec3f(.41,.35,.265),vec3f(.35,.34,.212),meadow*(.55+.45*swath));
        let floorColor=mix(soil,vec3f(.24,.248,.174),.74*chlorophyll);
        var ground=GroundSample(floorColor*mix(.85,1.12,smoothstep(.08,.57,mean)),landscapeNormal,.92,1.,1.);
        if(exposed<.999){
            ground.base*=basinLitter(materialPoint,px,py);
        }
        if(exposed>.001){
            var face=headwallMaterial(materialPoint,landscapeNormal,px,py);
            face.base*=mix(.87,1.12,smoothstep(.08,.57,mean))*mix(.77,1.12,smoothstep(.15,.78,relief.b));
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
            let local=(1.-snow)*canopyRange*(.22+.78*chlorophyll)*smoothstep(.30,.71,landscapeNormal.y);
            occlusion*=1.-local*.48*relief.a;
            forestSun=1.-local*.55*max(shaded,.39*relief.a);
            base*=mix(vec3f(1.),vec3f(.79,.83,.78),local*relief.a);
        }
    }else if(mat==2 || mat==17 || mat==3) {
        var material:GroundSample;
        let rockWeight=select(select(0.,1.-smoothstep(.46,.87,n.y),mat==2.),1.,mat==3.);
        if(rockWeight<1.){material=groundMaterial(materialPoint,n,px,py,cover);}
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
        let tex=surfaceColor(cedar,woodSampler,chart,gx,gy);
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
        let stone=surfaceColor(stoneColor,rockSampler,uv,dx,dy);
        let value=dot(stone,vec3f(.23,.56,.21));
        base=mix(vec3f(value),stone,.60)*vec3f(.92,.94,.97);
        if(v.inclination<0.){
            let dry=vec3f(1.01,1.015,1.02)*(.067+.95*value);
            base=mix(base,dry,.69+.22*smoothstep(145.,610.,v.world.y));
        }
    } else if(mat==8) {
        let eye=normalize(eyePosition()-v.world);
        let glassNormal=select(-n,n,dot(n,eye)>=0.);
        let glass=indirect(glassNormal,eye,vec3f(0.),0.,.065,0.)
                +pbrLightContribution(glassNormal,eye,sunlight(),vec3f(0.),0.,.065,
                    scene.sunRadiance.rgb*shadowAt(v.world,glassNormal));
        return vec4f(aerial(vec3f(.012,.008,.005)+glass,v.world),1.);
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
    let light=sunlight();
    let view=normalize(eyePosition()-v.world);
    if(mat>=40 && dot(n,view)<0.) {n=-n;}
    let hemi=clamp(n.y*.5+.5,0.,1.);
    // Damp gravel and rock retain the scanned surface normal and roughness.
    // Darken the diffuse response and narrow its existing specular lobe at the waterline.
    let shore=mat==2 || mat==3 || mat==12 || mat==16 || mat==17;
    // Porous dock piles wick moisture above the wave crests.
    let wet=select(select(0.,1.-smoothstep(.02,.32+.12*rough,v.world.y),mat==15),
            1.-smoothstep(-.08,.17+.20*rough,v.world.y),shore);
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
    rough=mix(rough,dampRough,wet);
    let albedo=linear(base)*(1.-.36*wet);
    let surfaceSun=pbrLightContribution(n,view,light,albedo,metal,rough,scene.sunRadiance.rgb);
    let diffuseSun=albedo*(max(dot(n,light),0.)/PI)*scene.sunRadiance.rgb;
    let direct=mix(surfaceSun,diffuseSun,fibres);
    let irradiance=localIrradiance(v.world,n,cover);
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
    let skylit=ambient*(1.-coat*(.04+.96/21.));
    let sunlit=direct*visibility*forestSun*(1.-coat*fresnelSun);
    let color=(skylit+sunlit+albedo*(lamplight+flash))*(1.-coat*fresnelView)+coat*coating;
    let haze=1.-exp(-length(eyePosition()-v.world)*.000125);
    return vec4f(aerial(mix(color,vec3f(.24,.30,.34),haze*.42),v.world),1.);
}

@fragment fn surveyFragment(v:Surface)->@location(0) vec4f {
    let raw=round(v.uvMaterial.z);let mat=select(raw,16.,raw==35. || raw==36.);
    wildlifeCoverage(v,raw);
    let uv=v.uvMaterial.xy;let dx=dpdx(uv);let dy=dpdy(uv);
    let px=dpdx(v.world);let py=dpdy(v.world);
    if(raw>=30. && raw<=39.){
        let noise=fract(52.9829189*fract(dot(floor(v.clip.xy),vec2f(.06711056,.00583715))));
        let first=raw==30. || raw==35. || raw==38. || raw==39.;
        if((first && noise>=v.tree.x)||(!first && noise<v.tree.x)){discard;}
    }
    var crownColor=vec3f(0.);
    var caster=v.world;
    if(raw==30.){let crown=sampleCrown(v,uv,dx,dy);crownColor=crown.leaf.rgb;caster=crown.world;}
    let maskedPlant=raw==4. || raw==31. || ((raw==9. || raw==37. || raw==38.) && uv.x<-.5);
    var plantColor=vec4f(1.);
    if(maskedPlant){plantColor=plantTexel(uv,dx,dy);if(plantColor.a<select(.16,.36,uv.x < -2.5)){discard;}}
    if(mat==26. && textureSampleGrad(detail,detailSampler,uv,dx,dy).a<.5){discard;}
    if(scene.passInfo.x==4. || scene.passInfo.x==6.) {
        if(mat!=2 && mat!=3 && mat!=16 && mat!=17 && mat!=12) {discard;}
        var bedColor=geoColor(v.world.xz*.39,vec2f(1.,1.),px.xz*.39,py.xz*.39);
        if(mat==16) {bedColor=textureSampleGrad(stoneColor,rockSampler,uv,dx,dy).rgb;}

        return vec4f(bedColor,clamp((1.-v.world.y)/17.,0.,1.));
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
        let facing=sqrt(max(0.,1.-d));
        let eye=normalize(eyePosition()-v.world);
        let side=normalize(vec3f(eye.z+.00001,0.,-eye.x));
        let dome=side*disk.x+cross(eye,side)*disk.y+eye*facing;
        let ray=reflect(-eye,dome);
        let fresnel=.0204+.9796*pow(1.-facing,5.);
        let sky=panorama(ray,2.);
        let glint=pow(max(0.,dot(ray,sunlight())),32.);
        let color=mix(vec3f(.16,.27,.30),sky,.35+.55*fresnel)+glint*scene.sunRadiance.rgb;
        let opacity=(.32+.38*fresnel+.25*glint)*(1.-smoothstep(.48,1.,d))*sqrt(v.tree.y)*(1.-smoothstep(.65,1.,v.tree.x));
        return vec4f(aerial(color,v.world),opacity);
    }
    if(mat==20) { return smoke(v); }
    return vec4f(0.);
}

fn sceneColorAt(v:Surface,shift:MaterialOffset,px:vec3f,py:vec3f)->vec4f {
    // Water hides deep ground from an above-water eye. A radiance capture omits
    // the water itself, but it need not shade that ground. The real bed surveys
    // still drive refraction. Allow for every swell band, the wake and camera travel.
    if(scene.flue.w>.5 && scene.passInfo.x==0. && scene.debugLake.w>.5 &&
        scene.eyeTime.y>WATER_HEIGHT_BOUND && v.world.y < -WATER_HEIGHT_BOUND && distance(v.world.xz,scene.eyeTime.xz)<29000.){discard;}
    let color=shade(v,shift,px,py);
    if(scene.passInfo.x<-.5){return vec4f(color.rgb,clamp(-v.world.y/3.,.016,.99));}
    if(scene.passInfo.x==1. && v.uvMaterial.z==5.) {return vec4f(color.rgb,1.);}
    if((scene.flue.w>.5 || scene.passInfo.x==1.) && v.uvMaterial.z!=20. && v.uvMaterial.z!=34.) {
        return vec4f(color.rgb,min(1.,sqrt(distance(eyePosition(),v.world)/32768.)));
    }
    return color;
}

fn sceneColor(v:Surface,shift:MaterialOffset)->vec4f {
    return sceneColorAt(v,shift,dpdx(v.world),dpdy(v.world));
}

@fragment fn fragmentMain(v:Surface)->@location(0) vec4f {
    if(scene.surfaceRelief.w>0. && round(v.uvMaterial.z)==2. && ridgeWindow(v.world.xz)>0.
        && ridgeDistance(distance(eyePosition(),v.world))>0.){discard;}
    return sceneColor(v,MaterialOffset());
}
@fragment fn parallaxFragment(v:Surface)->@location(0) vec4f {
    let mat=sceneryMaterial(round(v.uvMaterial.z));
    let shift=materialOffset(v,mat,sceneryNormal(v,mat),dpdx(v.world),dpdy(v.world),
            dpdx(v.uvMaterial.xy),dpdy(v.uvMaterial.xy));
    return sceneColor(v,shift);
}

@vertex fn waterVertex(@location(0) position:vec3f, @location(2) uv:vec2f,
        @location(4) captureX:vec4f, @location(5) captureY:vec4f, @location(6) captureW:vec4f)->WaterSurface {
    var o:WaterSurface;
    o.captureX=captureX;o.captureY=captureY;o.captureW=captureW;
    let xz=position.xz+scene.eyeTime.xz;
    let spacing=uv.x;
    // Adjacent vertices on the logarithmic rings are within this radius (including
    // height and wake displacement). Reject only vertices whose entire one-ring
    // is outside a single clip plane, so horizon and edge triangles still agree.
    let flatClip=scene.viewProjection*vec4f(xz.x,0.,xz.y,1.);
    let oneRing=WATER_HEIGHT_BOUND+1.6*spacing;
    let clipGuard=oneRing*(1.+length(vec3f(scene.viewProjection[0].y,scene.viewProjection[1].y,scene.viewProjection[2].y))
            +length(vec3f(scene.viewProjection[0].x,scene.viewProjection[1].x,scene.viewProjection[2].x)));
    if(max(abs(flatClip.x),abs(flatClip.y))>flatClip.w+clipGuard){
        o.clip=flatClip;return o;
    }
    let waves=windSurface(xz,scene.eyeTime.w,fetchExposure(xz),spacing,vec2f(0.),vec2f(0.));
    let height=waves.height+hullWave(xz).x*(1.-smoothstep(.55,1.8,spacing));
    o.world=vec3f(xz.x,height,xz.y);
    o.normal=vec3f(-waves.slope.x,1.,-waves.slope.y);
    o.tree=vec2f(waves.velocity,waves.height);
    let air=lakeAir(o.world);
    o.tint=air.rgb;o.inclination=air.a;
    o.clip=scene.viewProjection*vec4f(o.world,1.);
    return o;
}

@fragment fn waterFragment(v:WaterSurface)->@location(0) vec4f {
    let px=dpdx(v.world);let py=dpdy(v.world);
    if(insideCanoe(v.world)){discard;}
    var air=vec4f(v.tint,v.inclination);
    // At lake level the fine near rings resolve the short paths, and grazing paths
    // average many columns. From above, a far triangle can span an entire wisp.
    let resolve=smoothstep(5.,20.,scene.eyeTime.y)*smoothstep(60.,125.,length(v.world.xz-scene.eyeTime.xz));
    if(resolve>0. && scene.atmosphere.x>.5){air=mix(air,lakeAir(v.world),resolve);}
    return vec4f(withViewCloud(lake(v,px,py)*air.a+air.rgb,v.world),1.);
}
