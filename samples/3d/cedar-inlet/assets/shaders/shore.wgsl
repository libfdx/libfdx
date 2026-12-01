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
    cloudProjection : vec4f, // Capture yaw, pitch, time and vertical focal scale.
    debugLake : vec4f,  // Fish, scene reflections, wake and spray, lakebed.
    surveyHeights : vec4f, // Near, basin and overhead ground elevations; trees enabled.
    shaftElbow : vec4f,
    capElbow : vec4f,
    bladeTwist : vec2f,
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
// Height, spatial gradient and vertical velocity. Close frequencies beat into travelling groups.
fn fetchExposure(p:vec2f)->vec3f {
    let uv=p/COVE_EXTENT;let t=min(1.,dot(uv,uv));
    return vec3f(mix(LEE_SWELL,1.,t*t*(3.-2.*t)),(1.-LEE_SWELL)*12.*t*(1.-t)*uv/COVE_EXTENT);
}
fn swell(p:vec2f,t:f32,spacing:f32)->vec4f {
    var result=vec4f(0.);
    for(var i=0;i<WAVE_COUNT;i++){
        let band=WAVE_BANDS[i];
        let phase=dot(band.xy,p)-band.w*t+f32(i)*(2.40+.47*f32(i));
        let amplitude=band.z*(1.-smoothstep(.76,2.8,length(band.xy)*spacing));
        let crest=amplitude*cos(phase);
        result+=vec4f(amplitude*sin(phase),band.xy*crest,-band.w*crest);
    }
    let fetch=fetchExposure(p);
    return result*fetch.x+vec4f(0.,result.x*fetch.yz,0.);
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
    let understory=uv.x<-.5;
    let scale=vec2f(select(1.,-1.,understory),.5);
    let chart=uv*scale+select(vec2f(0.),vec2f(-1.,.5),understory);
    return textureSampleGrad(needles,leafSampler,chart,dx*scale,dy*scale);
}
fn foliageSway(p:vec3f,uv:vec2f,mat:f32)->f32 {
    if(mat==4. || mat==31.){return .021*uv.x*sin(scene.eyeTime.w*.86+p.z*.63+p.y*.31);}
    if(mat==9.){return .028*(1.-uv.y)*sin(scene.eyeTime.w*1.3+p.z*1.8+p.x*.6);}
    return 0.;
}
fn transformSurface(v : Input, animated:bool) -> Surface {
    var o : Surface;
    let uvMaterial=vec3f(v.uv,round(255.*v.paint.a));
    let xy=(v.packedNormal.xz*65280.+v.packedNormal.yw*255.)/65535.*2.-1.;
    var authoredNormal=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
    if(authoredNormal.z<0.){authoredNormal=vec3f((1.-abs(xy.yx))*select(vec2f(-1.),vec2f(1.),xy>=vec2f(0.)),authoredNormal.z);}
    authoredNormal=normalize(authoredNormal);
    let species=floor(uvMaterial.z+.5);
    if(!animated && species<30. && all(v.placement==vec4f(0.,0.,0.,1.)) && all(v.rotation==vec2f(1.,0.))){
        // These vertices were baked into world space. Scenery passes only draw
        // them to the main or mirrored camera and require no instance or rig math.
        o.world=v.position+vec3f(foliageSway(v.position,v.uv,species),0.,0.);
        let renderY=select(o.world.y,-o.world.y,scene.passInfo.x==1.);
        o.clip=scene.viewProjection*vec4f(o.world.x,renderY,o.world.z,1.);
        o.normal=authoredNormal;o.uvMaterial=uvMaterial;o.tint=v.paint.rgb;
        o.inclination=2.;o.lodPlane=vec3f(0.,0.,1.);
        return o;
    }
    let floorInstance=species>=35. && species<=39. && dot(v.rotation,v.rotation)>2.;
    let rotation=select(select(v.rotation,v.rotation*.5,floorInstance),normalize(v.rotation),animated && species>=40.);
    let c=rotation.x; let s=rotation.y;
    let firInstance=species>=30. && species<=32.;
    var stand=0.;var crownWidth=1.;
    if(firInstance){
        stand=.5+.5*sin(dot(v.placement.xz,vec2f(.012,.016))+.7*sin(v.placement.z*.027));
        crownWidth=.78+.27*stand+.17*c*c;
    }
    let local=vec3f(c*v.position.x-s*v.position.z,v.position.y,s*v.position.x+c*v.position.z)*vec3f(crownWidth,1.,crownWidth);
    let wildlife=species>=40. && species<=43.;
    let hiddenSteps=select(0.,floor(v.placement.w*.5),wildlife);
    let bodyScale=v.placement.w-2.*hiddenSteps;
    var p = v.placement.xyz+local*bodyScale;
    var normal=vec3f(c*authoredNormal.x-s*authoredNormal.z,authoredNormal.y,s*authoredNormal.x+c*authoredNormal.z);
    let mat = floor(uvMaterial.z+.5);
    let t = scene.eyeTime.w;
    let isCrew=mat>=24. && mat<=26.;
    let onBoat=animated && (mat==7 || mat==11 || mat==23 || isCrew);
    o.tree=vec4f(0.);o.inclination=2.;
    if(floorInstance){o.tree.w=smoothstep(29.,43.,distance(v.placement.xyz,scene.eyeTime.xyz));}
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
            var eye=scene.eyeTime.xyz;
            if(scene.passInfo.x==1.){eye.y=-eye.y;}
            var ray=normalize(eye-center);
            if(scene.passInfo.x==2. || staticCard){ray=sunlight();}
            let face=normalize(ray.xz+vec2f(.00001,0.));
            let right=vec3f(face.y,0.,-face.x);
            let up=cross(ray,right);
            normal=ray*v.placement.w;
            p=center+v.placement.w*(right*(crownWidth*v.position.x)+up*(v.position.y-8.));
            o.inclination=clamp(2.+asin(clamp(ray.y,-1.,1.))/.65449847,0.,4.);
            let theta=atan2(face.x*c+face.y*s,-face.x*s+face.y*c);
            o.tree.y=fract(theta/6.283185+1.)*12.;
        }
    }
    if(mat>=37 && mat<=39){
        let pixels=v.placement.w*scene.hullState.w/max(.05,distance(v.placement.xyz,scene.eyeTime.xyz));
        o.tree.x=select(smoothstep(12.,25.,pixels),select(0.,1.,scene.passInfo.x==3. || scene.passInfo.x==9.),scene.passInfo.x>1.5);
    }
    if(mat==35 || mat==36){
        let projected=v.placement.w*scene.hullState.w/max(.05,distance(v.placement.xyz,scene.eyeTime.xyz));
        o.tree.x=select(smoothstep(46.,96.,projected),select(0.,1.,scene.passInfo.x==3. || scene.passInfo.x==4. || scene.passInfo.x==9.),scene.passInfo.x>1.5);
    }
    // The static shadow and overhead maps use the reduced ground-cover meshes.
    if(floorInstance && scene.passInfo.x>1.5){o.tree.x=0.;}
    // Coverage is constant across a placement at either end of the LOD blend.
    // Clip these triangles before the vertex projection and the alpha-tested fragment pass.
    if ((mat==30. && o.tree.x<=0.) || ((mat==31. || mat==32.) && o.tree.x>=1.)
        || ((mat==35. || mat==38. || mat==39.) && o.tree.x<=0.)
        || ((mat==36. || mat==37.) && o.tree.x>=1.)
        || (floorInstance && scene.passInfo.x<1.5 && o.tree.w>=1.)) {
        o.clip=vec4f(2.,2.,2.,1.);return o;
    }
    if(animated && mat>=40 && mat<=43){
        let phase=(length(v.rotation)-2.)*6.283185;
        var body=v.position;var bn=authoredNormal;
        if(mat==40){
            let weight=smoothstep(.015,.32,-body.z);
            let bend=.48*sin(phase+body.z*8.)*weight;
            let pivot=vec2f(0.,-.045);
            let tail=body.xz-pivot;
            body=vec3f(pivot.x+cos(bend)*tail.x+sin(bend)*tail.y,body.y,pivot.y-sin(bend)*tail.x+cos(bend)*tail.y);
            bn=vec3f(cos(bend)*bn.x+sin(bend)*bn.z,bn.y,-sin(bend)*bn.x+cos(bend)*bn.z);
        }else{
            let hinge=select(select(.0018,.0006,mat==43),.029,mat==41);
            let wing=max(0.,abs(body.x)-hinge);let side=sign(body.x);
            if(wing>0. && (mat!=43 || body.y>=.0004)){
                let angle=select(select(.68+.83*sin(phase),.21+.54*sin(phase),mat==43),.05+.64*sin(phase),mat==41)*side;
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
    p.x+=foliageSway(p,uvMaterial.xy,mat);
    var renderPosition = p;
    if (scene.passInfo.x>.5 && scene.passInfo.x<1.5) { renderPosition.y = -p.y; }
    if(animated && scene.passInfo.x<-.5 && mat==40){
        // Solve the air/water crossing for a horizontal interface (Snell's law).
        // Project fish onto that interface; the surface shader adds the wave-normal perturbation.
        let level=swell(p.xz,t,0.).x;
        let waterDepth=max(.015,level-p.y);let airHeight=max(.03,scene.eyeTime.y-level);
        let rel=scene.eyeTime.xz-p.xz;let span=length(rel);var waterRun=0.;
        for(var iter=0;iter<4;iter++){
            let dx=max(0.,span-waterRun);let sine=dx*inverseSqrt(dx*dx+airHeight*airHeight)/1.333;
            waterRun=min(span,waterDepth*sine*inverseSqrt(1.-sine*sine));
        }
        let hit=p.xz+rel*(waterRun/max(.001,span));
        let crossing=vec3f(hit.x,level,hit.y);
        renderPosition=scene.eyeTime.xyz+(crossing-scene.eyeTime.xyz)*(1.+waterDepth/(1.333*airHeight));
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
    o.lodPlane=vec3f(0.,0.,1.);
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
    o.world=p; o.normal=normal; o.uvMaterial=uvMaterial; o.tint=v.paint.rgb;
    if(firInstance){
        let needlesTint=mix(vec3f(.65,.82,.89),vec3f(.89,.90,.75),.66*stand+.34*s*s);
        let height=clamp(v.position.y/16.,0.,1.);
        o.tint*=needlesTint*(.76+.24*smoothstep(.08,.85,height));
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
fn shadowAt(p : vec3f, n : vec3f) -> f32 {
    if(scene.debugLight.z<.5 || scene.sunRadiance.x==0.){return cloudLight(p);}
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
    if (extent>.993 || q.z<0. || q.z>1.) { return distant*cloudLight(p); }
    let uv=nativeUv(q.xy);
    let center=textureSampleLevel(shadows,shadowSampler,uv,0.).rg;
    let separation=max(0.,(q.z-center.x-center.y/255.)*88.);
    // The solar disk subtends about half a degree. Widen the filter away from contact.
    let radius=clamp(.021+separation*.00465,.028,.12)/46.;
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
    return mix(sum/9.,distant,smoothstep(.85,.99,extent))*cloudLight(p);
}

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
fn panorama(ray:vec3f,lod:f32)->vec3f {
    if(scene.debugLight.x<.5){return vec3f(.018,.025,.03);}
    let direction=skyUv(ray);
    let sample=textureSampleLevel(landscape,skySampler,vec2f(direction.x,clamp(2.*direction.y,.001,.999)),lod);
    let radiance=exp2(sample.rgb*4.)-vec3f(1.);
    let mu=dot(ray,sunlight());
    // Resolve the solar disc at the output pixel, even when looking closely at the sky.
    let disc=smoothstep(.999982,.999995,mu)+.033*pow(max(mu,0.),780.);
    if(mu<.975){return radiance*.96;}
    return radiance*.96+scene.sunRadiance.rgb*(3.25*disc*cloudLight(scene.eyeTime.xyz));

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
    let phase=.07958*(.29+.71*(1.-.53*.53)/pow(1.+.53*.53-1.06*mu,1.5));
    let beam=scene.sunRadiance.rgb*phase*cloudLight(eye+ray*(.5*(start+end)));
    let fill=vec3f(.021,.028,.038);
    var light=vec3f(0.);var through=1.;var t=start;
    // Stable integration planes stay fixed in the forest when the canoe translates.
    let axis=abs(ray);var k=0u;if(axis.y>axis.x){k=1u;}if(axis.z>axis[k]){k=2u;}
    let interval=1.65/abs(ray[k]);let coord=(eye[k]*sign(ray[k])+t*abs(ray[k]))/1.65;
    var next=t+(1.-fract(coord))*interval;
    for(var i=0;i<46;i++){
        let stop=min(next,end);let medium=woodlandCell(origin+direction*((t+stop)*.5));
        let tau=.019*medium.x*(stop-t);let alpha=1.-exp(-tau);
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
    let phase=.048+.085*pow(mu,5.)+.16*pow(mu,25.);
    let daylight=scene.sunRadiance.rgb;
    let ambient=select(vec3f(.28,.33,.40),vec3f(.44,.56,.67),scene.sunDirection.w>.25);
    var light=vec3f(0.);var through=1.;var prev=0.;
    // On long rays concentrate shadow samples near the observer to resolve gaps
    // between the nearby trees.
    let steps=min(10,2+i32(ceil(distance/90.)));
    for(var i=1;i<=steps;i++){
        let u=f32(i)/f32(steps);let next=distance*u*u;
        let travel=next-prev;let p=origin+ray*(.5*(prev+next));prev=next;
        let haze=.000073*exp(-max(0.,p.y)*.0012);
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
fn airTile(index:f32,st:vec2f)->vec2f {
    let corner=vec2f(index%8.,floor(index/8.))*vec2f(128.,64.);
    return (corner+vec2f(1.5+126.*st.x,.5+63.*st.y))/vec2f(max(1024.,scene.atmosphere.z),512.+2.*scene.atmosphere.w);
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
    let size=vec2f(max(1024.,scene.atmosphere.z),512.+2.*scene.atmosphere.w);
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
    if(scene.debugLight.w<.5 && (scene.debugLight.y<.5 || max(eyePosition().y,end.y)<940.)){return vec4f(0.,0.,0.,1.);}
    let delta=end-eyePosition();let distance=max(.001,length(delta));let ray=delta/distance;
    let pitch=asin(clamp(ray.y,-1.,1.))*(2./3.141593);
    let u=fract(.5+atan2(ray.x,select(-ray.z,1.,dot(ray.xz,ray.xz)<1e-10))/6.283185);
    let st=vec2f(u,.5+.5*sign(pitch)*sqrt(abs(pitch)));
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
    if(pixel.y>=192.){return vec4f(0.);}
    let tile=floor(pixel/vec2f(128.,64.));let layer=tile.y*8.+tile.x;
    let st=pixel-tile*vec2f(128.,64.);
    let a=((st.x-1.5)/126.-.5)*6.283185;
    let t=2.*(st.y-.5)/63.-1.;let phi=t*abs(t)*1.570796;
    let ray=vec3f(sin(a)*cos(phi),sin(phi),-cos(a)*cos(phi));
    let eye=vec3f(scene.eyeTime.x,select(scene.eyeTime.y,-scene.eyeTime.y,layer>=12.),scene.eyeTime.z);
    let range=2.*(exp2(1.12*(layer%12.))-1.);
    let end=eye+ray*range;
    let air=integrateAir(eye,end);
    if(scene.debugLight.y>.5 && max(eye.y,end.y)>940.){
        // The distance slices clip the volume against mountains and crowns using their
        // own endpoints, even when the observer is inside or above the cloud deck.
        let cloud=traceCloud(eye,ray,range,scene.eyeTime.w,sunlight(),scene.sunDirection.w>.25,
                             select(0.,1.,scene.sunRadiance.r>0.));
        return vec4f(air.rgb+air.a*cloud.rgb,air.a*cloud.a);
    }
    return air;
}
fn viewCloud(ray:vec3f)->vec4f {
    let reflected=scene.passInfo.x==1.;
    let cp=scene.cloudProjection;
    // Advect the cached ray between integrations. The representative depth only
    // corrects sub-texel motion; the captured radiance itself comes from the full volume.
    let age=clamp(scene.eyeTime.w-cp.z,0.,.12);
    let drift=age*abs(ray.y)/max(220.,abs(1450.-eyePosition().y));
    let advected=ray-vec3f(8.,0.,3.2)*drift;
    let dir=vec3f(advected.x,select(advected.y,-advected.y,reflected),advected.z);
    let flat=vec3f(sin(cp.x),0.,cos(cp.x));
    let right=vec3f(-flat.z,0.,flat.x);
    let forward=vec3f(flat.x*cos(cp.y),sin(cp.y),flat.z*cos(cp.y));
    let up=cross(right,forward);
    let size=scene.atmosphere.zw;
    let focus=cp.w*vec2f(size.y/size.x,scene.passInfo.y);
    let uv=.5+vec2f(dot(dir,right),dot(dir,up))*focus*(.5/max(.00001,dot(dir,forward)));
    let offset=vec2f(0.,512.+select(0.,size.y,reflected));
    let texel=offset+clamp(uv*size,vec2f(.5),size-.5);
    let bank=textureSampleLevel(brdfMap,brdfSampler,texel/vec2f(max(1024.,scene.atmosphere.z),512.+2.*scene.atmosphere.w),0.);
    return vec4f(exp2(4.*bank.rgb)-1.,bank.a);
}
fn aerial(color:vec3f,end:vec3f)->vec3f {
    let eye=eyePosition();
    var radiance=color;
    var endpoint=end;
    let top=cloudTop(scene.sunDirection.w>.25);
    if(scene.debugLight.y>.5 && ((eye.y>=940. && end.y<940.) || (eye.y<=top && end.y>top))){
        let ray=normalize(end-eye);
        let bank=viewCloud(ray);
        let entry=max(0.,select((top-eye.y)/ray.y,(940.-eye.y)/ray.y,ray.y>0.));
        endpoint=eye+ray*entry*.91;
        radiance=color*bank.a+bank.rgb;
    }
    let air=lakeAir(endpoint);
    return radiance*air.a+air.rgb;
}
fn indirect(n:vec3f,view:vec3f,albedo:vec3f,metallic:f32,rough:f32)->vec3f {
    let reflected=reflect(-view,n);
    let ndv=clamp(dot(n,view),0.,1.);
    if(scene.sunRadiance.w < 0.) {
        let diffuse=mix(vec3f(.085,.10,.067),panorama(n,6.),smoothstep(-.18,.32,n.y));
        let spec=mix(panorama(reflected,rough*7.),diffuse,rough*rough);
        return pbrEnvironmentContribution(ndv,albedo,metallic,diffuse,spec,vec2f(1.-.5*rough,.025*pow(1.-ndv,5.)));
    }
    let diffuse=textureSampleLevel(irradianceMap,irradianceSampler,skyUv(n),0.).rgb;
    let spec=textureSampleLevel(specularMap,specularSampler,skyUv(reflected),rough*scene.sunRadiance.w).rgb;
    let brdf=textureSampleLevel(brdfMap,brdfSampler,(vec2f(0.,256.)+clamp(vec2f(ndv,rough)*256.,vec2f(.5),vec2f(255.5)))/vec2f(max(1024.,scene.atmosphere.z),512.+2.*scene.atmosphere.w),0.).rg;
    let exposure=select(vec3f(.85,.83,.80),vec3f(.91),scene.sunDirection.w>.25);
    return pbrEnvironmentContribution(ndv,albedo,metallic,diffuse*exposure,spec*exposure,brdf);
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
        let stand=(.045+.955*.25*cover)*(.42+.88*smoothstep(.24,.78,humidity));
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
    let stand=textureSampleLevel(brdfMap,brdfSampler,uv/vec2f(max(1024.,scene.atmosphere.z),512.+2.*scene.atmosphere.w),0.).rgb;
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
fn mirrorRay(p:vec3f, ray:vec3f, footprint:f32, slopeVariance:f32)->vec3f {
    let mirrorEye=scene.eyeTime.xyz*vec3f(1.,-1.,1.);
    let start=scene.viewProjection*vec4f(p*vec3f(1.,-1.,1.),1.);
    let direction=scene.viewProjection*vec4f(ray*vec3f(1.,-1.,1.),0.);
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
        let uv=nativeUv(scene.crew.z*clip.xy/clip.w);
        if(any(uv<vec2f(0.)) || any(uv>vec2f(1.))){break;}
        let depth=textureSampleLevel(reflection,lakeSampler,clamp(uv*extent,lo,hi),0.).a;
        let radial=depth*depth*32768.;
        if(depth<.999 && originSquared+right*(twiceProjection+right)>radial*radial){found=true;break;}
        left=right;right=right*2.12+.20;
    }
    if(!found){
        if(direction.w<=.001){return panorama(ray,skyLod);}
        let screen=nativeUv(scene.crew.z*direction.xy/direction.w);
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
        let depth=textureSampleLevel(reflection,lakeSampler,clamp(nativeUv(scene.crew.z*clip.xy/clip.w)*extent,lo,hi),0.).a;
        let radial=depth*depth*32768.;
        if(originSquared+mid*(twiceProjection+mid)>radial*radial){right=mid;}else{left=mid;}
    }
    let clip=start+right*direction;
    let screen=nativeUv(scene.crew.z*clip.xy/clip.w);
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
fn lake(v:Surface,px:vec3f,py:vec3f)->vec3f {
    let p=v.world;let t=scene.eyeTime.w;
    let view=normalize(scene.eyeTime.xyz-p);
    let footprint=max(length(px.xz),length(py.xz));
    let boatWave=hullWave(p.xz);
    let fetch=fetchExposure(p.xz);
    var swellSlope=-v.normal.xz;
    var swellVariance=0.;
    let distanceToEye=length(p.xz-scene.eyeTime.xz);
    if(distanceToEye>10.){
        // Beyond the fine mesh, resolve crests against the pixel footprint instead of the
        // triangle size. Energy too fine for the pixel goes into the reflection lobe.
        var resolved=vec2f(0.);var elevation=0.;
        for(var i=0;i<WAVE_COUNT;i++){
            let w=WAVE_BANDS[i];
            let phaseSpan=max(abs(dot(w.xy,px.xz)),abs(dot(w.xy,py.xz)));
            let retained=1.-smoothstep(.7,3.14,phaseSpan);
            let amplitude=w.z*w.xy;
            if(retained>0.){
                let phase=dot(w.xy,p.xz)-w.w*t+f32(i)*(2.40+.47*f32(i));
                resolved+=amplitude*retained*cos(phase);
                elevation+=w.z*retained*sin(phase);
            }
            swellVariance+=.5*dot(amplitude,amplitude)*(1.-retained*retained);
        }
        swellVariance*=fetch.x*fetch.x;
        swellSlope=mix(swellSlope,resolved*fetch.x+elevation*fetch.yz,smoothstep(10.,26.,distanceToEye));
    }
    var slope=swellSlope+boatWave.yz;
    // Two independently advected scales break up crests in gusts. Mips average both slopes
    // and their squared length so unresolved detail widens the reflected sun at the horizon.
    let turn=mat2x2f(vec2f(.80,-.60),vec2f(.60,.80));
    let gust=.5+.5*sin(dot(p.xz,vec2f(.041,-.064))-.27*t+.55*sin(.091*p.z));
    let wind=mix(select(.13,.42,scene.sunDirection.w>.25),select(.40,.97,scene.sunDirection.w>.25),gust)*sqrt(fetch.x);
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
    if(horizon>0.){reflectedColor=mix(reflectedColor,mirrorRay(p,reflectedRay,footprint,variance),horizon);}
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
    if(scene.debugLake.x>.5 && distance(p.xz,scene.eyeTime.xz)<100.){
        let flatRay=refract(-view,vec3f(0.,1.,0.),1./1.333);
        let bend=ray.xz/max(.15,-ray.y)-flatRay.xz/max(.15,-flatRay.y);
        let guide=scene.viewProjection*vec4f(p.x+.67*bend.x,p.y,p.z+.67*bend.y,1.);
        let sampleUv=nativeUv(guide.xy/guide.w);
        if(all(sampleUv>vec2f(0.)) && all(sampleUv<vec2f(1.))){
            let fish=textureSampleLevel(cedar,woodSampler,sampleUv,0.);
            let travel=max(0.,(p.y+fish.a*3.)/max(.15,-ray.y));
            if(fish.a>.012 && travel<far) {
                water=mix(vec3f(.009,.039,.045),fish.rgb,exp(-travel*vec3f(.69,.29,.19)));
            }
        }
    }
    let f=.0204+.9796*pow(1.-clamp(dot(n,view),0.,1.),5.);
    let rough=clamp(pow(.0013+variance*.54,.25),.19,.43);
    let sparkle=min(3.,highlight(n,view,sunlight(),rough,.0204));
    var sun=scene.sunRadiance.rgb*sparkle;
    if(sparkle>.001){sun*=shadowAt(p,vec3f(0.,1.,0.));}
    let surface=mix(water,reflectedColor,f)+sun;
    if((depth>=.61 || depth<=-.085) && wake==0. && bubbles==0. && disturbed==0.){return surface;}
    let crestHeight=p.y;

    let rising=smoothstep(-.10,.44,v.tree.x);
    let shallows=(1.-smoothstep(.025,.61,max(0.,depth)))*smoothstep(-.085,.035,depth);
    let breaker=shallows*(.26+.74*rising)*(.38+.62*smoothstep(-.14,.15,crestHeight));
    let activity=clamp(disturbed+.95*bubbles+min(.34,.19*wake)+breaker*1.35,0.,1.);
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
fn timberChart(uv:vec2f,mat:f32,tint:vec3f)->vec2f {
    var lane=floor(uv.y);
    var along=uv.x;
    // Each split shake starts with local UVs. Its per-piece tint selects a section of rough timber.
    if(mat==18.){
        let piece=round(tint.g*255.);
        lane+=piece;
        along+=fract(piece*.618034);
    }
    lane-=4.*floor(lane*.25);
    let roughWood=mat==1. || mat==15. || mat==18.;
    return vec2f(along,select(0.,.5,roughWood)+(.007+lane+.986*fract(uv.y))*.125);
}
fn timberColor(tex:vec3f,mat:f32,tint:vec3f)->vec3f {
    let value=dot(tex,vec3f(.30,.49,.21));
    if(mat==0.){
        // Raised fibres silver first, leaving the darker grain warm.
        let silver=smoothstep(.23,.64,value);
        return mix(tex,vec3f(value),.44+.46*silver)*(.48+.42*tint);
    }
    if(mat==1. || mat==18.){return tint*(.24+1.14*value);}
    if(mat==10.){return mix(tex,vec3f(value),.55)*(.48+.44*tint);}
    if(mat==15.){return mix(tex,vec3f(value),.18)*tint*vec3f(.84,.78,.71);}
    return tex*(.64+.48*tint);
}
fn geoColor(uv:vec2f,tile:vec2f,dx:vec2f,dy:vec2f)->vec3f {
    return surfaceColor(geology,stoneSampler,geoUv(uv,tile),dx*.496,dy*.496);
}
struct GroundSample { base:vec3f, normal:vec3f, rough:f32, ao:f32 };
fn scannedGround(n:vec3f,px:vec3f,py:vec3f,uv:vec2f,tile:vec2f,dx:vec2f,dy:vec2f)->GroundSample {
    let coord=geoUv(uv,tile);
    let m=textureSampleGrad(detail,detailSampler,vec2f(.5+coord.x*.5,coord.y),
            dx*vec2f(.248,.496),dy*vec2f(.248,.496));
    let xy=(m.rg*2.-1.)*vec2f(-1.,1.);
    return GroundSample(geoColor(uv,tile,dx,dy),bump(n,px,py,dx,dy,xy/max(.46,sqrt(max(.01,1.-dot(xy,xy))))),
        clamp(m.b,.16,.98),mix(.27,1.,m.a));
}
fn blendGround(a:GroundSample,b:GroundSample,t:f32)->GroundSample {
    return GroundSample(mix(a.base,b.base,t),normalize(mix(a.normal,b.normal,t)),mix(a.rough,b.rough,t),mix(a.ao,b.ao,t));
}
// Decorrelate repeated scans with overlapping triangular patches. Use the same
// chart and gradients for the colour and material channels at each vertex.
fn tileOffset(cell:vec2f)->vec2f {
    let q=fract(vec3f(cell.xyx)*vec3f(.1031,.1030,.0973));
    let r=q+dot(q,q.yzx+33.33);
    return fract((r.xx+r.yz)*r.zy);
}
fn groundScan(p:vec3f,n:vec3f,px:vec3f,py:vec3f,tile:vec2f,metres:f32)->GroundSample {
    let uv=p.xz/metres;let dx=px.xz/metres;let dy=py.xz/metres;
    let grid=vec2f(uv.x-.57735*uv.y,1.1547*uv.y)*.63;
    let cell=floor(grid);let f=fract(grid);
    let upper=f.x+f.y>1.;
    let corner=select(cell,cell+1.,upper);
    let bary=select(vec3f(1.-f.x-f.y,f.x,f.y),vec3f(f.x+f.y-1.,1.-f.y,1.-f.x),upper);
    let weights=pow(max(bary,vec3f(0.)),vec3f(2.6));
    let a=scannedGround(n,px,py,uv+tileOffset(corner),tile,dx,dy);
    let b=scannedGround(n,px,py,uv+tileOffset(cell+vec2f(1.,0.)),tile,dx,dy);
    let c=scannedGround(n,px,py,uv+tileOffset(cell+vec2f(0.,1.)),tile,dx,dy);
    return blendGround(blendGround(a,b,weights.y/max(.00001,weights.x+weights.y)),c,
                       weights.z/max(.00001,weights.x+weights.y+weights.z));
}
fn upland(p:vec3f,n:vec3f,px:vec3f,py:vec3f,metres:f32,canopyCover:f32)->GroundSample {
    let clearings=.54+.24*sin(dot(p.xz,vec2f(.18,.11))+.86*sin(p.z*.31))+.20*sin(p.x*.61-p.z*.45);
    let weight=(1.-.62*canopyCover)*smoothstep(.05,.64,clearings)*smoothstep(.28,1.65,p.y+.36*sin(p.x*.4));
    if(weight<=0.){return groundScan(p,n,px,py,vec2f(0.,1.),metres);}
    let uv=p.xz*.13+vec2f(.04*sin(p.z*.31),.035*sin(p.x*.27));
    let dx=px.xz*.13+vec2f(.0124*cos(p.z*.31)*px.z,.00945*cos(p.x*.27)*px.x);
    let dy=py.xz*.13+vec2f(.0124*cos(p.z*.31)*py.z,.00945*cos(p.x*.27)*py.x);
    let albedo=surfaceColor(floorMap,floorSampler,fract(uv)*vec2f(.499,.998)+vec2f(.0005,.001),dx*vec2f(.499,.998),dy*vec2f(.499,.998));
    let chart=fract(uv)*vec2f(.25,.5);
    let m=textureSampleGrad(detail,detailSampler,chart,dx*vec2f(.25,.5),dy*vec2f(.25,.5));
    let meadow=GroundSample(albedo,bump(n,px,py,dx,dy,(m.rg*2.-1.)*vec2f(-1.,1.)),m.b,mix(.3,1.,m.a));
    if(weight>=1.){return meadow;}
    return blendGround(groundScan(p,n,px,py,vec2f(0.,1.),metres),meadow,weight);
}
fn groundMaterial(p:vec3f,n:vec3f,px:vec3f,py:vec3f,cover:f32)->GroundSample {
    let bands=.47*sin(p.z*.31+p.x*.17)+.29*sin(p.x*.73-p.z*.64);
    let soil=smoothstep(.18,1.40,p.y+bands);
    if(soil>=1.){return upland(p,n,px,py,2.38,cover);}
    let submerged=1.-smoothstep(-1.3,.16,p.y+bands*.36);
    if(submerged>=1.){return groundScan(p,n,px,py,vec2f(1.,1.),2.56);}
    let cobbles=groundScan(p,n,px,py,vec2f(1.,0.),1.54);
    if(submerged>0.){
        return blendGround(cobbles,groundScan(p,n,px,py,vec2f(1.,1.),2.56),submerged);
    }
    if(soil<=0.){return cobbles;}
    return blendGround(cobbles,upland(p,n,px,py,2.38,cover),soil);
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
    let index=floor(v.tree.y);let next=(index+1.)%12.;let t=fract(v.tree.y);
    let tile=vec2f(1./12.,1./5.);
    let st=clamp(vec2f(uv.x,1.-uv.y),vec2f(.0015),vec2f(.9985));
    let row=floor(v.inclination);let elevation=fract(v.inclination);
    let a=(vec2f(index,row)+st)*tile;let b=(vec2f(next,row)+st)*tile;
    let offset=vec2f(0.,select(.2,0.,row>=4.));
    let gx=dx*tile*vec2f(1.,-1.);let gy=dy*tile*vec2f(1.,-1.);
    let c0=textureSampleGrad(cedar,woodSampler,a,gx,gy);let c1=textureSampleGrad(cedar,woodSampler,b,gx,gy);
    let c2=textureSampleGrad(cedar,woodSampler,a+offset,gx,gy);let c3=textureSampleGrad(cedar,woodSampler,b+offset,gx,gy);
    let angles=vec4f((1.-t)*(1.-elevation),t*(1.-elevation),(1.-t)*elevation,t*elevation);
    let w=angles*vec4f(c0.a,c1.a,c2.a,c3.a);
    let coverage=dot(w,vec4f(1.));if(coverage<.21){discard;}
    let leaf=vec4f((c0.rgb*w.x+c1.rgb*w.y+c2.rgb*w.z+c3.rgb*w.w)/coverage,coverage);
    let n0=textureSampleGrad(reflection,lakeSampler,a,gx,gy);let n1=textureSampleGrad(reflection,lakeSampler,b,gx,gy);
    let n2=textureSampleGrad(reflection,lakeSampler,a+offset,gx,gy);let n3=textureSampleGrad(reflection,lakeSampler,b+offset,gx,gy);
    let surface=(n0*angles.x+n1*angles.y+n2*angles.z+n3*angles.w)/coverage;
    let local=surface.rgb*2.-1.;
    let crownNormal=normalize(vec3f(v.tree.z*local.x-v.tree.w*local.z,local.y,v.tree.w*local.x+v.tree.z*local.z));
    return Crown(leaf,crownNormal,v.world+v.normal*((surface.a-.5)*20.));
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
    let disc=smoothstep(.999982,.999995,mu)+.033*pow(max(0.,mu),780.);
    let sky=clearAtmosphere(ray,sun,morning,direct)+3.25*disc*scene.sunRadiance.rgb;
    var cloud=vec4f(0.,0.,0.,1.);
    if(scene.debugLight.y>.5){cloud=viewCloud(ray);}
    let flash=vec3f(.65,.81,1.1)*scene.illumination.w*pow(max(0.,dot(ray,normalize(vec3f(.03,.23,-1.)))),9.);
    // Only the foreground air precedes the cloud integral already present in this ray.
    let nearAir=select(min(8600.,max(0.,(700.-eye.y)/max(.001,ray.y))),0.,eye.y>=940.);
    let air=lakeAir(eye+ray*nearAir);
    return vec4f((sky*cloud.a+cloud.rgb+flash)*air.a+air.rgb,1.);
}
fn foliageLight(world:vec3f,normal:vec3f,albedo:vec3f,cover:f32)->vec4f{
    let sun=sunlight();let visibility=shadowAt(world,normal);
    let up=.5+.5*normal.y;
    let skyIrr=select(vec3f(.66,.78,.91),vec3f(.74,.84,.95),scene.sunDirection.w>.25);
    let canopyFill=mix(vec3f(.36,.40,.30),skyIrr,.28+.72*up);
    let ndl=dot(sun,normal);
    let transmitted=max(0.,-ndl)*(.26+.24*pow(max(0.,dot(sun,normalize(world-eyePosition()))),3.));
    let scatter=.055+.74*max(0.,ndl)+transmitted;
    let probe=localIrradiance(world,normal,cover);
    let lit=albedo*(canopyFill*probe.a+scene.sunRadiance.rgb*(scatter*visibility+probe.rgb*cloudLight(world)));
    let haze=1.-exp(-length(eyePosition()-world)*.000125);
    return vec4f(aerial(mix(lit,vec3f(.24,.30,.34),haze*.42),world),1.);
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
        if(leaf.a<.16){discard;}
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
fn shade(v : Surface) -> vec4f {
    let raw=floor(v.uvMaterial.z+.5);
    wildlifeCoverage(v,raw);
    var mat=select(select(select(raw,4.,raw==31.),13.,raw==32.),16.,raw==35. || raw==36.);
    if(raw==37 || raw==38){mat=9.;}if(raw==39){mat=13.;}
    if(raw>=35. && raw<=39.){
        if(v.tree.w>0.){
            let grain=floor(v.uvMaterial.xy*256.);
            let coverage=fract(52.9829189*fract(dot(grain,vec2f(.06711056,.00583715))));
            if(coverage<v.tree.w){discard;}
        }
        let pattern=lodPattern(v);
        let detailed=raw==35. || raw==38. || raw==39.;
        if((detailed && pattern>=v.tree.x)||(!detailed && pattern<v.tree.x)){discard;}
    }
    let uv=v.uvMaterial.xy;
    let dx=dpdx(uv); let dy=dpdy(uv);
    let px=dpdx(v.world); let py=dpdy(v.world);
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
        if(leaf.a<.16) { discard; }
    }
    if(mat==26 && textureSampleGrad(detail,detailSampler,uv,dx,dy).a<.5) {discard;}
    if(scene.passInfo.x>.5 && v.world.y < select(-.015,-.30,mat==7 || mat==11 || mat==23) && mat!=5) { discard; }
    if(mat==21) { return vec4f(vec3f(8.,10.,14.)*scene.illumination.w,1.); }
    if(raw==30. || mat==9. || mat==4.){
        let blade=mat==9.;let normal=select(normalize(v.normal),crownNormal,raw==30.);
        let tint=v.tint*leaf.rgb*select(vec3f(1.),vec3f(.90,.96,.90),mat==4.);
        let albedo=linear(select(tint,v.tint,blade && !photographedFloor));
        var cover=0.;
        if(blade){cover=standCover(v.world);}
        return foliageLight(canopyWorld,normal,albedo,cover);
    }
    if(mat==14) { return vec4f(aerial(linear(v.tint)*4.8,v.world),1.); }

    var n=normalize(v.normal);
    if((mat==1 || mat==18) && n.y<0.) { n=-n; }

    var base=v.tint;
    let cover=standCover(v.world);
    var occlusion=1.;
    var rough=.79;
    var metal=0.;
    if(mat==44 || mat==45){
        let coatUv=vec2f((uv.x+mat-44.)*.5,uv.y);
        base=textureSampleGrad(cedar,woodSampler,coatUv,dx*vec2f(.5,1.),dy*vec2f(.5,1.)).rgb;rough=.91;
    }
    if(mat==22) { metal=.93; rough=.32; }
    if(mat==12){
        let relief=textureSampleGrad(reflection,lakeSampler,uv,dx,dy).rgb;
        let slopeXZ=relief.rg*2.-1.;
        let surveyed=normalize(vec3f(slopeXZ.x,sqrt(max(.002,1.-dot(slopeXZ,slopeXZ))),slopeXZ.y));
        n=normalize(mix(n,surveyed,smoothstep(540.,1000.,length(v.world.xz))));
        let broad=textureSampleLevel(reflection,lakeSampler,uv,3.).rg*2.-1.;
        let folds=clamp(slopeXZ-broad,vec2f(-.28),vec2f(.28));
        n=normalize(n+vec3f(folds.x,0.,folds.y)*.68);
        let landscapeNormal=n;
        let aerial=textureSampleGrad(cedar,woodSampler,uv,dx,dy).rgb;
        let regionalColor=textureSampleLevel(cedar,woodSampler,uv,4.7).rgb;
        // Extract local colour contrast from the orthoimage. Deep photographic shadow
        // cannot provide albedo for an exposed cliff under the live sun.
        let contrast=clamp((aerial+.045)/(regionalColor+.045),vec3f(.55),vec3f(1.65));
        let slope=1.-smoothstep(.57,.94,n.y);
        // Registered colour distinguishes bare rock from neighbouring wooded ribs at equal altitude.
        let chlorophyll=smoothstep(.005,.12,min(regionalColor.g-regionalColor.r,regionalColor.g-regionalColor.b)/(regionalColor.g+.047));
        let exposed=max(slope,smoothstep(120.,420.,v.world.y)*(1.-.94*chlorophyll));
        let snow=smoothstep(.47,.82,min(aerial.r,min(aerial.g,aerial.b)))*
                 smoothstep(210.,510.,v.world.y);
        let nearGround=(1.-smoothstep(32.,145.,distance(v.world,scene.eyeTime.xyz)))*smoothstep(.35,2.4,v.world.y);
        var cliff=GroundSample(vec3f(0.),n,1.,1.);
        var stone=vec3f(0.);
        if(exposed>0. && nearGround<1.){
            let p=v.world;let height=p.y+.085*p.x-.12*p.z+5.*sin(.014*p.z+.008*p.x);
            let weights=pow(abs(n),vec3f(4.));let normWeights=weights/max(.0001,dot(weights,vec3f(1.)));
            let yz=vec2f(p.z/37.,height/26.);
            let xy=vec2f(p.x/37.,height/26.);
            let fold=5.*cos(.014*p.z+.008*p.x);
            let hgrad=vec3f(.085+.008*fold,1.,-.12+.014*fold)/26.;
            let hx=dot(px,hgrad);let hy=dot(py,hgrad);
            let strataX=scannedGround(n,px,py,yz,vec2f(0.),vec2f(px.z/37.,hx),vec2f(py.z/37.,hy));
            let strataZ=scannedGround(n,px,py,xy,vec2f(0.),vec2f(px.x/37.,hx),vec2f(py.x/37.,hy));
            let top=scannedGround(n,px,py,p.xz/34.,vec2f(0.),px.xz/34.,py.xz/34.);
            cliff=blendGround(blendGround(strataX,strataZ,normWeights.z/max(.0001,normWeights.x+normWeights.z)),top,normWeights.y);
            let mineral=geoColor((p.xz+vec2f(.3,-.7)*height)/176.,vec2f(0.),
                    (px.xz+vec2f(.3,-.7)*hx*26.)/176.,(py.xz+vec2f(.3,-.7)*hy*26.)/176.);
            // Tilted beds are broken by gullies. Filter thin dark seams away when
            // their projected spacing falls below a pixel. Larger shelves survive on the skyline.
            let bedding=p.y*.108+dot(p.xz,vec2f(.031,-.023))+1.35*sin(dot(p.xz,vec2f(.008,.005)))
                       +2.8*(mineral.r-.4);
            let span=max(abs(dot(px,vec3f(.031,.108,-.023))),abs(dot(py,vec3f(.031,.108,-.023))));
            let seamDistance=abs(fract(bedding)-.5);
            let seam=(1.-smoothstep(.025,.17+span*.22,seamDistance))*(1.-smoothstep(.22,.70,span));
            let benches=.5+.5*cos(6.283185*(.234*bedding+.55*mineral.g));
            let outcrop=smoothstep(.28,.61,mineral.g)*smoothstep(.13,.58,1.-n.y);
            let ledge=1.+outcrop*(.13*(benches-.5)-.19*seam)+.55*(cliff.base.r-.38);
            stone=ledge*mix(vec3f(.35,.37,.38),vec3f(.53,.50,.46),smoothstep(.18,.63,mineral.r))*
                    clamp((cliff.base+.13)/vec3f(.55,.54,.52),vec3f(.64),vec3f(1.28));
        }
        var talus=GroundSample(vec3f(0.),n,1.,1.);
        if(exposed<1. && nearGround<1.){talus=groundScan(v.world,n,px,py,vec2f(0.,1.),6.8);}
        let coniferFloor=mix(vec3f(.105,.141,.091),regionalColor,.68)*contrast;
        let talusColor=mix(talus.base,regionalColor,.60)*contrast;
        let forestFloor=mix(talusColor,coniferFloor,smoothstep(.1,.79,chlorophyll));
        // Keep mineral bands and glacial cuts at their surveyed positions. Separate their
        // chromaticity from photographed illumination so the two suns can relight the face.
        let luminance=dot(aerial,vec3f(.23,.62,.15));
        let mineralTint=clamp((aerial+.045)/(luminance+.045),vec3f(.65),vec3f(1.36));
        let fissures=mix(.63,1.13,smoothstep(.18,.70,relief.b));
        let bedrock=stone*mineralTint*mix(vec3f(1.),contrast,.87)*fissures;
        base=mix(forestFloor,bedrock,exposed);
        base=mix(base,mix(vec3f(.73,.78,.80),aerial,.47),snow);
        n=normalize(mix(mix(talus.normal,cliff.normal,exposed),landscapeNormal,.37+.46*snow));
        rough=mix(talus.rough,cliff.rough,exposed);occlusion=mix(talus.ao,cliff.ao,exposed)*mix(.72,1.,smoothstep(.12,.60,relief.b));
        // The orthoimage describes the canopy from above. Resolve the soil and stones
        // beneath it at walking distances anywhere in the survey.
        if(nearGround>0.){
            var local=GroundSample(vec3f(0.),landscapeNormal,1.,1.);
            if(exposed<1.){local=upland(v.world,landscapeNormal,px,py,1.55,chlorophyll);}
            if(exposed>0.){local=blendGround(local,cliffMaterial(v.world,landscapeNormal,px,py),exposed);}
            let grain=dot(local.base,vec3f(.23,.62,.15));
            let snowColor=mix(vec3f(.72,.78,.81),vec3f(.92,.94,.95),smoothstep(.19,.57,grain));
            base=mix(base,mix(local.base*mix(vec3f(1.),mineralTint,.16),snowColor,snow),nearGround);
            n=normalize(mix(n,normalize(mix(local.normal,landscapeNormal,.66*snow)),nearGround));
            rough=mix(rough,local.rough,nearGround);
            occlusion=mix(occlusion,mix(local.ao,1.,.72*snow),nearGround);
        }
    }else if(mat==2 || mat==17 || mat==3) {
        var material:GroundSample;
        if(mat==3 || (mat==2 && n.y<=.46)){
            material=cliffMaterial(v.world,n,px,py);
        }else{
            material=groundMaterial(v.world,n,px,py,cover);
            if(mat==2 && n.y<.87){
                material=blendGround(material,cliffMaterial(v.world,n,px,py),1.-smoothstep(.46,.87,n.y));
            }
        }
        if(mat==2 && v.tint.r>.001) {
            let trailUv=v.world.xz/1.40;
            let chart=vec2f(.5005,.001)+fract(trailUv)*vec2f(.499,.998);
            let tx=px.xz/1.40;let ty=py.xz/1.40;
            let gravel=surfaceColor(floorMap,floorSampler,chart,tx*vec2f(.499,.998),ty*vec2f(.499,.998));
            let m=textureSampleGrad(detail,detailSampler,chart*.5,tx*vec2f(.2495,.499),ty*vec2f(.2495,.499));
            let path=GroundSample(gravel,bump(n,px,py,tx,ty,(m.rg*2.-1.)*vec2f(-1.,1.)),m.b,mix(.3,1.,m.a));
            material=blendGround(material,path,v.tint.r*smoothstep(.64,.92,n.y));
        }
        base=material.base;n=material.normal;rough=material.rough;occlusion=material.ao;
        if(mat==3){base*=v.tint;}

    }
    if(raw==30){base=leaf.rgb;n=crownNormal;}
    if(mat==40){
        let flank=v.uvMaterial.xy;
        let flecks=fract(sin(dot(floor(flank*vec2f(331.,227.)),vec2f(12.9898,78.233)))*43758.545);
        let stripe=(1.-smoothstep(.12,.58,abs(n.y)))*smoothstep(.03,.052,abs(flank.x));
        base=mix(base,vec3f(.72,.49,.45),stripe*.46);
        base*=1.-.40*step(.84,flecks)*smoothstep(-.1,.6,n.y);
        rough=.30;metal=.12;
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
    } else if(mat==0 || mat==1 || mat==7 || mat==10 || mat==11 || mat==15 || mat==18 || mat==23) {
        let chart=timberChart(uv,mat,v.tint);
        let gx=dx*vec2f(1.,.12325);let gy=dy*vec2f(1.,.12325);
        let tex=surfaceColor(cedar,woodSampler,chart,gx,gy);
        let grain=textureSampleGrad(reflection,lakeSampler,chart,gx,gy);
        let l=dot(tex,luminance);
        base=timberColor(tex,mat,v.tint);
        if(mat==11 || mat==23){base=mix(tex,vec3f(l),.32)*(.54+.38*v.tint);}
        if(mat==7){base=v.tint*(.77+.21*l);}
        if(mat==10){base*=(.87+.11*cos(length(fract(uv)-.5)*89.));}
        n=bump(n,px,py,dx,dy,(grain.rg*2.-1.)*vec2f(-1.,1.)*select(.73,.19,mat==7));
        rough=clamp(grain.b,.22,.97);
        if(mat==7){rough=.17+.14*rough;}
        if(mat==11 || mat==23){rough=.26+.28*rough;}

    } else if(mat==13) {
        let tex=textureSampleGrad(bark,barkSampler,uv,dx,dy).rgb;
        base*=tex*1.12;
    } else if(mat==16) {
        let stone=surfaceColor(stoneColor,rockSampler,uv,dx,dy);
        base=mix(vec3f(dot(stone,vec3f(.23,.56,.21))),stone,.60)*vec3f(.92,.94,.97);
    } else if(mat==8) {
        let eye=normalize(eyePosition()-v.world);
        let glassNormal=select(-n,n,dot(n,eye)>=0.);
        let glass=indirect(glassNormal,eye,vec3f(0.),0.,.065)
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
    rough=mix(rough,min(rough,max(.34,.80*rough)),wet);
    let albedo=linear(base)*(1.-.36*wet);
    let direct=pbrLightContribution(n,view,light,albedo,metal,rough,scene.sunRadiance.rgb);
    let irradiance=localIrradiance(v.world,n,cover);
    let skyLight=irradiance.a;
    let bounce=albedo*(1.-metal)*irradiance.rgb*scene.sunRadiance.rgb*cloudLight(v.world);
    let ambient=(indirect(n,view,albedo,metal,rough)*skyLight+bounce)*occlusion;
    let lamp=scene.illumination.xyz-v.world;
    let lampDist=max(.03,dot(lamp,lamp));
    let lamplight=vec3f(1.25,.52,.14)*max(0.,dot(n,normalize(lamp)))/(1.+lampDist*2.)
            *(1.-smoothstep(4.,9.,lampDist));
    let flash=scene.illumination.w*vec3f(.46,.62,.87)*(.3+.7*hemi);
    // A separate varnish layer covers the painted hull, woodwork and paddle.
    let coatRough=select(.105,.17,mat==11 || mat==23);
    var coating=vec3f(0.);
    if(coat>.001){
        coating=indirect(top,view,vec3f(0.),0.,coatRough)*skyLight
           +pbrLightContribution(top,view,light,vec3f(0.),0.,coatRough,scene.sunRadiance.rgb)*visibility;
    }
    // A sun below the local horizon cannot block illumination from the rest of the sky.
    // Average Schlick reflectance over a cosine-weighted hemisphere is F0 + (1-F0)/21.
    let fresnelView=.04+.96*pow(1.-clamp(abs(dot(top,view)),0.,1.),5.);
    let fresnelSun=.04+.96*pow(1.-clamp(dot(top,light),0.,1.),5.);
    let skylit=ambient*(1.-coat*(.04+.96/21.));
    let sunlit=direct*visibility*(1.-coat*fresnelSun);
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
    let maskedPlant=raw==4. || raw==31. || ((raw==9. || raw==38.) && uv.x<-.5);
    var plantColor=vec4f(1.);
    if(maskedPlant){plantColor=plantTexel(uv,dx,dy);if(plantColor.a<.16){discard;}}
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
        if(mat==12.){albedo=linear(textureSampleGrad(cedar,woodSampler,uv,dx,dy).rgb);}
        if(mat==0. || mat==1. || mat==15. || mat==18.){
            let grain=timberChart(uv,mat,v.tint);
            let tex=textureSampleGrad(cedar,woodSampler,grain,dx*vec2f(1.,.12325),dy*vec2f(1.,.12325)).rgb;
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

@fragment fn fragmentMain(v : Surface) -> @location(0) vec4f {
    // Water hides deep ground from an above-water eye. A radiance capture omits
    // the water itself, but it need not shade that ground. The real bed surveys
    // still drive refraction. Allow for every swell band, the wake and camera travel.
    if(scene.flue.w>.5 && scene.passInfo.x==0. && scene.debugLake.w>.5 &&
        scene.eyeTime.y>1.6 && v.world.y < -1.65 && distance(v.world.xz,scene.eyeTime.xz)<29000.){discard;}
    let color=shade(v);
    if(scene.passInfo.x<-.5){return vec4f(color.rgb,clamp(-v.world.y/3.,.016,.99));}
    if(scene.passInfo.x==1. && v.uvMaterial.z==5.) {return vec4f(color.rgb,1.);}
    if((scene.flue.w>.5 || scene.passInfo.x==1.) && v.uvMaterial.z!=20. && v.uvMaterial.z!=34.) {
        return vec4f(color.rgb,min(1.,sqrt(distance(eyePosition(),v.world)/32768.)));
    }
    return color;
}

@vertex fn waterVertex(v:Input)->Surface {
    var o:Surface;
    let xz=v.position.xz+scene.eyeTime.xz;
    let radius=length(v.position.xz);
    // Adjacent vertices on the logarithmic rings are within this radius (including
    // height and wake displacement). Reject only vertices whose entire one-ring
    // is outside a single clip plane, so horizon and edge triangles still agree.
    let flatClip=scene.viewProjection*vec4f(xz.x,0.,xz.y,1.);
    let oneRing=2.5+radius*select(.065,.55,radius>210.);
    let clipGuard=oneRing*(1.+length(vec3f(scene.viewProjection[0].y,scene.viewProjection[1].y,scene.viewProjection[2].y))
            +length(vec3f(scene.viewProjection[0].x,scene.viewProjection[1].x,scene.viewProjection[2].x)));
    if(max(abs(flatClip.x),abs(flatClip.y))>flatClip.w+clipGuard){
        o.clip=flatClip;return o;
    }
    let spacing=max(.30,.03273*length(v.position.xz));
    let waves=swell(xz,scene.eyeTime.w,spacing);
    let height=waves.x+hullWave(xz).x*(1.-smoothstep(.55,1.8,spacing));
    o.world=vec3f(xz.x,height,xz.y);
    o.normal=vec3f(-waves.y,1.,-waves.z);
    o.tree=vec4f(waves.w,0.,0.,0.);
    let air=lakeAir(o.world);
    o.tint=air.rgb;o.inclination=air.a;
    o.clip=scene.viewProjection*vec4f(o.world,1.);
    return o;
}

@fragment fn waterFragment(v:Surface)->@location(0) vec4f {
    let px=dpdx(v.world);let py=dpdy(v.world);
    if(insideCanoe(v.world)){discard;}
    var air=vec4f(v.tint,v.inclination);
    // At lake level the fine near rings resolve the short paths, and grazing paths
    // average many columns. From above, a far triangle can span an entire wisp.
    let resolve=smoothstep(5.,20.,scene.eyeTime.y)*smoothstep(60.,125.,length(v.world.xz-scene.eyeTime.xz));
    if(resolve>0. && scene.atmosphere.x>.5){air=mix(air,lakeAir(v.world),resolve);}
    return vec4f(lake(v,px,py)*air.a+air.rgb,1.);
}
