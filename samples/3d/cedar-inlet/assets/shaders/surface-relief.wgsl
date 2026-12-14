// Both render paths trace the same linear heights in the rock atlas's unused alpha.
// A chart's travel is the change in UV across the full physical relief depth.
struct ReliefChart {
    uv:vec2f, travel:vec2f, tile:vec2f, extent:vec2f, lod:f32, gain:f32, center:f32,
    first:vec2f, second:vec2f, third:vec2f, weights:vec3f,
};
struct ReliefProfile {
    charts:array<ReliefChart,4>, weights:vec4f,
};

// Metres represented by the registered scan and by SurfaceHeightBaker's horizon maps.
const PEBBLE_DEPTH=.12;
const PEBBLE_PERIOD=1.54;

// Each original shore triangle bounds a continuous piece of the registered pebble
// height field. The extra 2 mm enclose both extremes after filtering and rounding.
const RIDGE_DEPTH=.078;
const RIDGE_HALF=RIDGE_DEPTH*.5+.002;

fn ridgeWindow(xz:vec2f)->f32 {
    let uv=(xz-RIDGE_CENTER)/RIDGE_RADII;
    return 1.-smoothstep(.62,1.,dot(uv,uv));
}

fn ridgeDistance(range:f32)->f32 {
    return (1.-smoothstep(20.,29.,range))*smoothstep(.65,2.,projectedRelief(RIDGE_DEPTH,range));
}

const RIDGE_MAP_EXTENT=2.*(RIDGE_RADII+vec2f(.08));

@vertex fn ridgeMapVertex(@builtin(vertex_index) id:u32)->@builtin(position) vec4f {
    let corner=vec2f(f32((id<<1u)&2u),f32(id&2u));
    return vec4f(corner*2.-1.,0.,1.);
}

// Computed once from the same scan and stochastic charts as the visible gravel.
// Fragment coordinates address the attachment's native texel rows on both APIs.
@fragment fn ridgeMapFragment(@builtin(position) pixel:vec4f)->@location(0) vec4f {
    let xz=RIDGE_CENTER+(pixel.xy/scene.surfaceRelief.xy-.5)*RIDGE_MAP_EXTENT;
    var chart=pebbleChart(vec3f(xz.x,0.,xz.y),vec3f(0.),.0075,true);
    let fine=chartHeight(chart,0.);
    let delta=.004;
    chart.travel=vec2f(delta/PEBBLE_PERIOD,0.);
    let hx=chartHeight(chart,1.)-chartHeight(chart,-1.);
    chart.travel=vec2f(0.,delta/PEBBLE_PERIOD);
    let hz=chartHeight(chart,1.)-chartHeight(chart,-1.);
    let slope=vec2f(hx,hz)*(RIDGE_DEPTH/(2.*delta));
    chart.lod=log2(.033*508./PEBBLE_PERIOD);
    return vec4f(fine,chartHeight(chart,0.),.5+.5*slope*inverseSqrt(1.+slope*slope));
}

struct RidgeInput {
    @location(0) code:f32,
    @location(1) a:vec4f, @location(2) na:vec3f,
    @location(3) b:vec4f, @location(4) nb:vec3f,
    @location(5) c:vec4f, @location(6) nc:vec3f,
};

struct RidgeBounds {
    @builtin(position) clip:vec4f,
    @location(0) world:vec3f, @location(1) local:vec3f,
    @location(2) @interpolate(flat) gradX:vec3f, @location(3) @interpolate(flat) gradZ:vec3f,
    @location(4) @interpolate(flat) a:vec4f, @location(5) @interpolate(flat) b:vec4f,
    @location(6) @interpolate(flat) c:vec4f,
    @location(7) @interpolate(flat) gravel:vec3f,
    @location(8) wash:vec2f,
};

fn ridgeGravel(position:vec4f,normal:vec3f)->f32 {
    let bands=shoreBands(position.xyz);
    let coast=smoothstep(-1.3,.16,position.y+bands*.36)*(1.-smoothstep(.18,1.40,position.y+bands));
    let path=floor(position.w/65536.)/255.*smoothstep(.64,.92,normal.y);
    return coast*smoothstep(.46,.87,normal.y)*(1.-path);
}

fn ridgeClip(p:vec3f)->vec4f {
    return scene.viewProjection*vec4f(p.x,select(p.y,-p.y,scene.passInfo.x==1.),p.z,1.);
}

@vertex fn ridgeVertex(v:RidgeInput)->RidgeBounds {
    var out:RidgeBounds;
    let ab=v.b.xyz-v.a.xyz;
    let ac=v.c.xyz-v.a.xyz;
    let determinant=ab.x*ac.z-ac.x*ab.z;
    let gx=vec2f(ac.z,-ab.z)/determinant;
    let gz=vec2f(-ac.x,ab.x)/determinant;
    let dy=vec2f(ab.y,ac.y);
    out.gradX=vec3f(gx,dot(gx,dy));
    out.gradZ=vec3f(gz,dot(gz,dy));
    out.a=vec4f(v.na,v.a.w); out.b=vec4f(v.nb,v.b.w); out.c=vec4f(v.nc,v.c.w);
    out.gravel=vec3f(ridgeGravel(v.a,v.na),ridgeGravel(v.b,v.nb),ridgeGravel(v.c,v.nc));
    let side=i32(floor(v.code/6.));
    let corner=v.code-6.*f32(side);
    let top=corner>=3.;
    let baseCorner=select(corner,corner-3.,top);
    let uv=vec2f(select(0.,1.,baseCorner==1.),select(0.,1.,baseCorner==2.));
    let h=select(-RIDGE_HALF,RIDGE_HALF,top);
    out.local=vec3f(uv,h);
    out.world=select(select(v.a.xyz,v.b.xyz,baseCorner==1.),v.c.xyz,baseCorner==2.)+vec3f(0.,h,0.);
    let up=vec3f(-out.gradX.z,1.,-out.gradZ.z);
    var outward=up;
    switch side {
        case 0: {outward=-up;}
        case 2: {outward=vec3f(-gx.y,0.,-gz.y);}
        case 3: {outward=vec3f(gx.x+gx.y,0.,gz.x+gz.y);}
        case 4: {outward=vec3f(-gx.x,0.,-gz.x);}
        default: {}
    }
    // Only the exit face per ray is needed; this also works inside a prism.
    out.wash=swashAt(out.world);
    out.clip=select(vec4f(2.,2.,2.,1.),ridgeClip(out.world),dot(outward,out.world-eyePosition())>0.);
    return out;
}

fn ridgeBacktrack(value:f32,rate:f32)->f32 {
    if(rate>1e-7){return max(0.,value)/rate;}
    return 1e10;
}

fn ridgeTint(rgb24:f32)->vec3f {
    let bits=u32(rgb24);
    return vec3f(f32(bits>>16u),f32((bits>>8u)&255u),f32(bits&255u))/255.;
}

fn ridgeStrength(v:RidgeBounds,point:vec3f,local:vec3f)->f32 {
    let weights=vec3f(1.-local.x-local.y,local.xy);
    return ridgeWindow(point.xz)*dot(weights,v.gravel);
}

struct RidgeHit { @location(0) color:vec4f, @builtin(frag_depth) depth:f32 };

@fragment fn ridgeFragment(v:RidgeBounds)->RidgeHit {
    let eye=eyePosition();
    let segment=v.world-eye;
    let range=length(segment);
    let ray=segment/max(range,1e-6);
    let rx=dpdx(ray);
    let ry=dpdy(ray);
    let rate=vec3f(v.gradX.xy*ray.x+v.gradZ.xy*ray.z,ray.y-dot(vec2f(v.gradX.z,v.gradZ.z),ray.xz));
    let sides=min(ridgeBacktrack(v.local.x,rate.x),min(ridgeBacktrack(v.local.y,rate.y),
            ridgeBacktrack(1.-v.local.x-v.local.y,-rate.x-rate.y)));
    // Rasterization clips the shell at the near plane. Start the ray there as
    // well, including when the camera is between the top and bottom faces.
    let visibleRange=max(0.,range*(1.-scene.surfaceRelief.x*v.clip.w));
    let back=min(visibleRange,min(sides,min(ridgeBacktrack(v.local.z+RIDGE_HALF,rate.z),
            ridgeBacktrack(RIDGE_HALF-v.local.z,-rate.z))));
    let foot=max(.0002,range*max(length(rx),length(ry)));
    let distanceWeight=ridgeDistance(range);
    let entryStrength=distanceWeight*ridgeStrength(v,v.world-back*ray,v.local-back*rate);
    let exitStrength=distanceWeight*ridgeStrength(v,v.world,v.local);
    // Prisms at the elliptical bank's rim also cover surrounding soil. A zero-weight
    // ray segment that misses the bank cannot produce a visible pebble hit.
    if(entryStrength==0. && exitStrength==0.){
        let a=(v.world.xz-RIDGE_CENTER)/RIDGE_RADII;
        let span=-back*ray.xz/RIDGE_RADII;
        let nearest=a+clamp(-dot(a,span)/max(dot(span,span),1e-12),0.,1.)*span;
        if(dot(nearest,nearest)>1.0001){discard;}
    }
    let strengthRate=(exitStrength-entryStrength)/max(back,1e-6);
    // Clip the march to the local height envelope. Strength varies linearly over
    // this ray segment and the two filtered scan heights are always in [0,1].
    // The shell can be substantially thicker than the actual relief along its edges.
    var start=-back;var stop=0.;
    for(var side=0;side<2;side++){
        let sign=select(-1.,1.,side==1);
        let limit=RIDGE_DEPTH*.5*exitStrength+.00004-sign*v.local.z;
        let slope=sign*rate.z-RIDGE_DEPTH*.5*strengthRate;
        if(slope>1e-7){stop=min(stop,limit/slope);}
        else if(slope< -1e-7){start=max(start,limit/slope);}
        else if(limit<0.){discard;}
    }
    if(start>stop){discard;}
    let mapUv=.5+(v.world.xz-RIDGE_CENTER)/RIDGE_MAP_EXTENT;
    let mapRay=ray.xz/RIDGE_MAP_EXTENT;
    let coarse=smoothstep(.0075,.033,foot);
    let bands=vec2f(1.-coarse,coarse);
    // Resolve features that survive the scan's filter. Chasing single isolated
    // height texels at grazing angles creates unstable razor-thin stone edges.
    let scanFoot=max(.0075,foot);
    let steps=clamp(ceil((stop-start)*length(ray.xz)/clamp(scanFoot*.55,.004,.022)),2.,48.);
    let spacing=(stop-start)/steps;
    var t=start;
    var previous=t;
    var previousError=0.;
    var left=t;
    var right=0.;
    var leftError=0.;
    var rightError=0.;
    var bracket=false;
    var refinements=0;
    // March front to back inside this triangle only. Refine the earliest crossing
    // from either direction so holes expose their real background or the next face.
    for(var i=0;i<54;i++){
        let strength=exitStrength+t*strengthRate;
        let height=dot(textureSampleLevel(reflection,lakeSampler,mapUv+t*mapRay,0.).rg,bands)-.5;
        let error=v.local.z+t*rate.z-RIDGE_DEPTH*strength*height;
        if(abs(error)<.000015){bracket=true;break;}
        if(bracket){
            if((error>=0.)==(leftError>=0.)){left=t;leftError=error;}
            else{right=t;rightError=error;}
            refinements++;
            if(refinements==3){t=mix(left,right,clamp(leftError/(leftError-rightError),0.,1.));break;}
        }else if(i>0 && (error>=0.)!=(previousError>=0.)){
            left=previous;leftError=previousError;right=t;rightError=error;bracket=true;
        }else{
            if(t>=stop){break;}
            previous=t;previousError=error;
            t=select(min(stop,start+f32(i+1)*spacing),stop,f32(i+1)>=steps);
            continue;
        }
        t=.5*(left+right);
    }
    let hit=v.world+t*ray;
    if(!bracket || ridgeWindow(hit.xz)<=0. || ridgeDistance(distance(eye,hit))<=0.){discard;}
    let clip=ridgeClip(hit);
    let ndc=clip.z/clip.w;
    let depth=select(.5*ndc+.5,ndc,scene.surfaceRelief.w==1.);
    if(clip.w<=0. || depth<0. || depth>1.){discard;}
    let local=v.local+t*rate;
    let weights=vec3f(1.-local.x-local.y,local.xy);
    var s:Surface;
    s.clip=v.clip; s.world=hit; s.uvMaterial=vec3f(hit.xz*.62,2.);
    s.normal=normalize(weights.x*v.a.xyz+weights.y*v.b.xyz+weights.z*v.c.xyz);
    s.tint=weights.x*ridgeTint(v.a.w)+weights.y*ridgeTint(v.b.w)+weights.z*ridgeTint(v.c.w);
    s.lodPlane=vec3f(0.,0.,1.); s.inclination=2.;
    s.tree=vec4f(0.,v.wash,0.);
    // Different helper pixels can hit different stones. Use the ray footprint on
    // the underlying triangle for stable texture mips across disocclusion edges.
    let face=normalize(vec3f(-v.gradX.z,1.,-v.gradZ.z));
    let incidence=dot(ray,face);
    let divisor=select(-1.,1.,incidence>=0.)*max(.15,abs(incidence));
    let px=(range+t)*(rx-ray*dot(rx,face)/divisor);
    let py=(range+t)*(ry-ray*dot(ry,face)/divisor);
    var offset:MaterialOffset;
    offset.world.y=-local.z;
    let hitStrength=exitStrength+t*strengthRate;
    if(hitStrength>.001){
        let sine=clamp(2.*textureSampleLevel(reflection,lakeSampler,mapUv+t*mapRay,0.).ba-1.,vec2f(-.99),vec2f(.99));
        let slope=hitStrength*sine*inverseSqrt(1.-sine*sine);
        offset.ridgeFace=normalize(vec3f(-v.gradX.z-slope.x,1.,-v.gradZ.z-slope.y))*hitStrength;
    }
    return RidgeHit(sceneColorAt(s,offset,px,py),depth);
}

fn reliefDepth(mat:f32,p:vec3f)->f32 {
    if(mat==2. || mat==17.){
        let bands=shoreBands(p);
        let dry=smoothstep(-1.3,.16,p.y+bands*.36)*(1.-smoothstep(.18,1.40,p.y+bands));
        return mix(.082,PEBBLE_DEPTH,dry);
    }
    if(mat==3.){return .082;}
    if(mat==12.){return .077;}
    if(mat==13.){return .048;}
    if(mat==1. || mat==18. || mat==15.){return .024;}
    if(mat==0. || mat==10.){return .014;}
    return 0.;
}

fn reliefChart(id:i32,uv:vec2f,travel:vec2f,footprint:f32)->ReliefChart {
    var chart:ReliefChart;
    chart.uv=uv;chart.travel=travel;chart.weights=vec3f(1.,0.,0.);
    let row=floor(f32(id)*.25);
    chart.tile=vec2f(f32(id)-4.*row,row)*.125;
    chart.extent=vec2f(508.);
    chart.lod=clamp(log2(max(1.,footprint*508.)),0.,5.);
    // The scans have different neutral heights and ranges. Center the exposed surface at its grade.
    chart.gain=1.65;chart.center=.56;
    if(id==1){chart.gain=1.9;chart.center=.60;}
    if(id==2){chart.gain=.9;chart.center=.29;}
    if(id==3){chart.gain=3.1;chart.center=.57;}
    if(id==4){chart.gain=.46;chart.center=.52;}
    if(id==5){chart.gain=.65;chart.center=.50;}
    if(id==6){chart.gain=3.;chart.center=.65;}
    if(id==7){
        chart.gain=1.;chart.center=.5;
        chart.lod=clamp(log2(max(1.,footprint)),0.,5.);
    }
    return chart;
}

fn reliefScatter(id:i32,p:vec3f,travel:vec3f,foot:f32,metres:f32)->ReliefChart {
    var chart=reliefChart(id,p.xz/metres,travel.xz/metres,foot/metres);
    let blend=groundTiles(chart.uv);
    chart.first=blend.a;chart.second=blend.b;chart.third=blend.c;
    chart.weights=blend.weights/max(.00001,dot(blend.weights,vec3f(1.)));
    return chart;
}

fn timberMapUv(uv:vec2f)->vec2f {
    let strip=clamp(uv.y*8.,0.,7.99999);
    return (vec2f(2050.+fract(uv.x)*1020.,floor(strip)*64.+2.+fract(strip)*60.))/4096.;
}

fn timberFootprint(uvFoot:vec2f)->f32 {
    return max(uvFoot.x*1020.,uvFoot.y*480.);
}

fn cutPhase(v:Surface,n:vec3f)->f32 {
    // Constant on a sawn face, including the triangle fan at each log end.
    return fract(dot(round(v.tint*255.),vec3f(.231,.419,.317))+.173*dot(n,v.world));
}

fn cutRotation(phase:f32)->mat2x2f {
    let angle=2.*PI*phase;let axis=vec2f(cos(angle),sin(angle));
    return mat2x2f(axis,vec2f(-axis.y,axis.x));
}

fn cutLocal(uv:vec2f,phase:f32,axes:mat2x2f)->vec2f {
    return clamp(axes*((uv-.5)*(.86+.10*phase))+.5+.027*axes[0],vec2f(.00001),vec2f(.99999));
}

fn cutMapUv(uv:vec2f,phase:f32)->vec2f {
    return (vec2f(1538.,514.)+cutLocal(uv,phase,cutRotation(phase))*252.)/4096.;
}

fn cutHeight(st:vec2f,lod:f32)->f32 {
    return textureSampleLevel(stoneColor,rockSampler,st+vec2f(.0625),lod).a;
}

fn cutColor(st:vec2f,lod:f32,mat:f32,tint:vec3f)->vec3f {
    let cut=vec3f(textureSampleLevel(stoneColor,rockSampler,st,lod).a,
                 textureSampleLevel(stoneColor,rockSampler,st+vec2f(.0625,0.),lod).a,
                 textureSampleLevel(stoneColor,rockSampler,st+vec2f(0.,.0625),lod).a);
    let gray=dot(cut,vec3f(.30,.49,.21));
    let weathered=mix(cut,gray*vec3f(1.03,1.,.96),select(.24,.66,mat==15.));
    return weathered*(.72+.28*tint)*select(vec3f(.77,.71,.65),vec3f(.71,.70,.67),mat==15.);
}

fn isCutTimber(v:Surface,mat:f32)->bool {
    return mat==10. || (mat==15. && v.lodPlane.z< -1.5);
}

fn surfaceDepth(v:Surface,mat:f32)->f32 {
    // Deposits use their own measured-scale normals. Do not displace them with the pebble scan.
    if(mat==17. && max(v.tint.r,v.tint.g)>.01){return 0.;}
    if(isCutTimber(v,mat)){return .008;}
    return reliefDepth(mat,v.world);
}

struct TimberFrame { u:vec3f, v:vec3f };

// World gradients of the two surface coordinates. Wood charts have very different
// lengths along and across a board, and can run vertically or around a log.
fn timberFrame(n:vec3f,px:vec3f,py:vec3f,dx:vec2f,dy:vec2f)->TimberFrame {
    let bx=cross(py,n);let by=cross(n,px);let area=dot(px,bx);
    let inv=sign(area)/max(abs(area),1e-12);
    return TimberFrame((bx*dx.x+by*dy.x)*inv,(bx*dx.y+by*dy.y)*inv);
}

struct TimberLight { normal:vec3f, sun:f32, sky:f32, height:f32 };

fn timberLight(chart:vec2f,frame:TimberFrame,face:vec3f,scan:vec2f,depth:f32,lod:f32)->TimberLight {
    let st=timberMapUv(chart);
    let h=textureSampleLevel(stoneColor,rockSampler,st,lod).a;
    let reach=exp2(lod);
    let step=reach/4096.;
    let right=textureSampleLevel(stoneColor,rockSampler,timberMapUv(chart+vec2f(reach/1020.,0.)),lod).a;
    // Stay in this face's scan strip when estimating the cross-grain derivative.
    let vStep=select(step,-step,fract(chart.y*8.)>.5);
    let across=textureSampleLevel(stoneColor,rockSampler,st+vec2f(0.,vStep),lod).a;
    let slope=depth*(frame.u*((right-h)*1020./reach)+frame.v*((across-h)*(.986*60.)*sign(vStep)/reach));
    let raised=normalize(face-slope);
    let detail=normalize(face+frame.u*(scan.x/max(.0001,length(frame.u)))-frame.v*(scan.y/max(.0001,length(frame.v))));
    let horizons=vec2f(textureSampleLevel(stoneColor,rockSampler,st+vec2f(0.,.125),lod).a,
                       textureSampleLevel(stoneColor,rockSampler,st+vec2f(0.,.25),lod).a);
    let ray=sunlight();let upward=dot(ray,face);
    let crossRate=dot(ray,frame.v)*.25*.986;
    let elevation=upward*inverseSqrt(max(.0001,upward*upward+crossRate*crossRate));
    let blocker=select(horizons.y,horizons.x,crossRate>=0.);
    let sun=smoothstep(blocker-.07,blocker+.065,elevation+.025);
    return TimberLight(normalize(.65*raised+.35*detail),sun,1.-.36*dot(horizons,horizons),h);
}

struct PlankFinish { bevel:vec3f, head:f32, seat:f32, lip:f32 };

fn plankFinish(local:vec2f,axes:TimberFrame,uv:vec2f,pixel:f32,dock:bool)->PlankFinish {
    let span=1./max(vec2f(length(axes.u),length(axes.v)),vec2f(.001));
    let margin=max(vec2f(0.),min(local,1.-local))*span;
    let facing=sign(.5-local);
    let radius=select(.0035,.005,dock);
    let rim=(1.-smoothstep(vec2f(0.),vec2f(radius),margin))*facing;
    let along=axes.u*span.x;let across=axes.v*span.y;
    var finish:PlankFinish;
    finish.lip=max(abs(rim.x),abs(rim.y));
    finish.bevel=-(rim.x*along+rim.y*across)*1.12-across*((2.*local.y-1.)*.045);
    if(dock){
        // The pier stringers are 15 cm from each end. Those on the ramp are 12 cm in.
        let support=select(.12,.15,span.x>1.55);
        let seed=round((uv.x-local.x*span.x*.25)*32.)+floor(uv.y)*43.;
        let seating=vec2f(support,span.y*.23)+.0025*vec2f(sin(seed*2.31),cos(seed*3.15));
        let r=length(margin-seating);
        let aa=clamp(.5*pixel,.00035,.0035);
        let visible=smoothstep(.55,1.6,.010/max(.0001,pixel));
        finish.head=visible*(1.-smoothstep(.0044-aa,.0044+aa,r));
        finish.seat=visible*(1.-smoothstep(.005,.009+aa,r));
    }
    return finish;
}

fn reliefAt(chart:ReliefChart,uv:vec2f)->f32 {
    let st=chart.tile+(vec2f(2.)+fract(uv)*chart.extent)/4096.;
    return textureSampleLevel(stoneColor,rockSampler,st,chart.lod).a;
}

fn pebbleChart(p:vec3f,travel:vec3f,foot:f32,fullyResolved:bool)->ReliefChart {
    var chart=reliefScatter(1,p,travel,foot,PEBBLE_PERIOD);
    if(fullyResolved){
        // A layer sunk more than its entire height plus the blend margin is invisible.
        // Collapse those chart triples once, before either view ray starts sampling.
        let peak=max(chart.weights.x,max(chart.weights.y,chart.weights.z));
        let visible=chart.weights>vec3f(peak*(1.-1.10/1.35));
        if(dot(select(vec3f(0.),vec3f(1.),visible),vec3f(1.))==1.){
            chart.first=select(select(chart.first,chart.second,visible.y),chart.third,visible.z);
            chart.weights=vec3f(1.,0.,0.);
        }
    }
    return chart;
}

// Overlapping stochastic patches describe different stones. Lower the weaker
// patch into the bed and let the uppermost stone own its height and material.
fn pebbleLevels(chart:ReliefChart,st:vec2f)->vec3f {
    let peak=max(chart.weights.x,max(chart.weights.y,chart.weights.z));
    let drop=1.35*(1.-chart.weights/peak);
    var levels=vec3f(-1.);
    let offsets=array<vec2f,3>(chart.first,chart.second,chart.third);
    for(var i=0;i<3;i++){
        if(drop[i]<1.10){
            let h=reliefAt(chart,st+offsets[i]);
            levels[i]=clamp(.5+(h-chart.center)*chart.gain,0.,1.)-drop[i];
        }
    }
    return levels;
}

fn pebbleLightMap(tile:f32,uv:vec2f,lod:f32)->f32 {
    let row=floor(tile*.125);
    let origin=vec2f((tile-row*8.)*256.,1024.+row*256.);
    return textureSampleLevel(stoneColor,rockSampler,(origin+2.+fract(uv)*252.)/4096.,max(0.,lod-1.)).a;
}

fn pebbleGround(p:vec3f,n:vec3f,px:vec3f,py:vec3f,strength:f32)->GroundSample {
    let chart=pebbleChart(p,vec3f(0.),max(length(px),length(py)),strength==1.);
    var weights=chart.weights;
    if(weights.x<1.){
        let levels=pebbleLevels(chart,chart.uv);
        let peak=max(levels.x,max(levels.y,levels.z));
        let exposed=smoothstep(vec3f(-.10),vec3f(0.),levels-peak);
        weights=mix(chart.weights,exposed/dot(exposed,vec3f(1.)),strength);
    }
    let offsets=array<vec2f,3>(chart.first,chart.second,chart.third);
    let light=sunlight();let incidence=dot(light,n);
    let along=(light-incidence*n).xz;
    let sector=fract(atan2(along.y,select(along.x,1.,dot(along,along)<1e-10))/(2.*PI))*8.;
    let elevation=incidence*inverseSqrt(max(.0001,incidence*incidence+dot(along,along)));
    var sum:GroundSample;
    for(var i=0;i<3;i++){
        if(weights[i]>0.){
            let uv=chart.uv+offsets[i];
            let scan=scannedGround(n,px,py,uv,vec2f(1.,0.),px.xz/PEBBLE_PERIOD,py.xz/PEBBLE_PERIOD);
            let sine=clamp(2.*vec2f(pebbleLightMap(8.,uv,chart.lod),pebbleLightMap(9.,uv,chart.lod))-1.,vec2f(-.98),vec2f(.98));
            let slope=sine*inverseSqrt(1.-sine*sine);
            let gradient=vec3f(slope.x,0.,slope.y);
            let face=normalize(n-gradient+dot(n,gradient)*n);
            let sky=pebbleLightMap(10.,uv,chart.lod);
            let start=floor(sector);let end=select(start+1.,0.,start>=7.);
            let horizon=mix(pebbleLightMap(start,uv,chart.lod),pebbleLightMap(end,uv,chart.lod),fract(sector));
            let sun=smoothstep(horizon-.07,horizon+.045,elevation+.025);
            let w=weights[i];
            sum.base+=w*scan.base;sum.rough+=w*scan.rough;
            sum.normal+=w*mix(scan.normal,face,.72*strength);
            sum.ao+=w*mix(scan.ao,min(scan.ao,max(.12,sky)),strength);
            sum.sun+=w*mix(1.,sun,strength);
        }
    }
    sum.normal=normalize(sum.normal);return sum;
}

fn chartHeight(chart:ReliefChart,t:f32)->f32 {
    let st=chart.uv+chart.travel*t;
    if(chart.weights.x==1.){
        return clamp(.5+(reliefAt(chart,st+chart.first)-chart.center)*chart.gain,0.,1.);
    }
    if(chart.tile.x==.125 && chart.tile.y==0.){
        let levels=pebbleLevels(chart,st);
        return max(levels.x,max(levels.y,levels.z));
    }
    var h=reliefAt(chart,st+chart.first)*chart.weights.x;
    if(chart.weights.y>0.){h+=reliefAt(chart,st+chart.second)*chart.weights.y;}
    if(chart.weights.z>0.){h+=reliefAt(chart,st+chart.third)*chart.weights.z;}
    return clamp(.5+(h-chart.center)*chart.gain,0.,1.);
}

fn sampleProfile(profile:ReliefProfile,t:f32)->f32 {
    var h=0.;
    for(var i=0u;i<4u;i++){
        if(profile.weights[i]>0.){
            h+=profile.weights[i]*chartHeight(profile.charts[i],t);
            if(profile.weights[i]==1.){break;}
        }
    }
    return h;
}

fn materialProfile(v:Surface,mat:f32,n:vec3f,travel:vec3f,uvTravel:vec2f,foot:f32,uvFoot:vec2f)->ReliefProfile {
    let p=v.world;let uv=v.uvMaterial.xy;
    var profile:ReliefProfile;profile.weights.x=1.;
    if(mat==13.){
        profile.charts[0]=reliefChart(6,uv,uvTravel,max(uvFoot.x,uvFoot.y));return profile;
    }
    if(isCutTimber(v,mat)){
        let phase=cutPhase(v,n);let axes=cutRotation(phase);
        let local=cutLocal(uv,phase,axes);
        let edge=1.999*min(local,1.-local);
        let delta=clamp(axes*(uvTravel*(.86+.10*phase)),-edge,edge);
        profile.charts[0]=reliefChart(7,local,delta,252.*max(uvFoot.x,uvFoot.y));
        profile.charts[0].tile=vec2f(1792.,768.)/4096.;profile.charts[0].extent=vec2f(252.);return profile;
    }
    if(mat==0. || mat==1. || mat==15. || mat==18.){
        let chart=timberChart(uv,mat,v.tint);
        let strip=chart.y*8.;
        // Establish atlas coordinates once. Ray samples stay on the same board's scan.
        let edge=min(fract(uv.y),1.-fract(uv.y));
        var delta=uvTravel*vec2f(1.,.986)*smoothstep(0.,max(.02,abs(uvTravel.y)),edge);
        let limit=1.999*min(fract(strip),1.-fract(strip));delta.y=clamp(delta.y,-limit,limit);
        profile.charts[0]=reliefChart(7,vec2f(chart.x,fract(strip)),delta,timberFootprint(uvFoot*TIMBER_UV_SCALE));
        profile.charts[0].tile=vec2f(2048.,floor(strip)*64.)/4096.;profile.charts[0].extent=vec2f(1020.,60.);
        return profile;
    }
    if(mat==12.){
        let habitat=textureSampleLevel(cedar,woodSampler,uv,4.).rgb;
        let green=smoothstep(.005,.12,min(habitat.g-habitat.r,habitat.g-habitat.b)/(habitat.g+.047));
        let exposed=basinExposure(p,n,v.tint.b,green);
        let shear=vec2f(.43,-.61);
        var tile=2;
        if(exposed>.5){tile=0;}
        profile.charts[0]=reliefChart(tile,(p.xz+shear*p.y)*.47,(travel.xz+shear*travel.y)*.47,foot*.65);
        return profile;
    }
    let cliff=select(0.,1.-smoothstep(.46,.87,n.y),mat==2.);
    if(mat==3. || cliff>.999){
        let w=pow(abs(n),vec3f(4.));profile.weights=vec4f(w/max(.0001,dot(w,vec3f(1.))),0.);
        profile.charts[0]=reliefChart(0,p.zy*.22,travel.zy*.22,foot*.22);
        profile.charts[1]=reliefChart(0,p.xz*.22,travel.xz*.22,foot*.22);
        profile.charts[2]=reliefChart(0,p.xy*.22,travel.xy*.22,foot*.22);return profile;
    }
    let bands=shoreBands(p);
    let soil=smoothstep(.18,1.40,p.y+bands);
    let wet=select(1.-smoothstep(-1.3,.16,p.y+bands*.36),0.,soil>=1.);
    if(wet>0.){profile.weights=vec4f(1.-wet,wet,0.,0.);}
    else if(soil>0.){
        let meadow=meadowWeight(p,standCover(p));
        profile.weights=vec4f(1.-soil,soil*(1.-meadow),soil*meadow,0.);
    }
    if(profile.weights.x>0.){profile.charts[0]=pebbleChart(p,travel,foot,true);}
    if(wet>0.){profile.charts[1]=reliefScatter(3,p,travel,foot,2.56);}
    else if(profile.weights.y>0.){profile.charts[1]=reliefScatter(2,p,travel,foot,2.38);}
    if(profile.weights.z>0.){
        let st=meadowUv(p);
        profile.charts[2]=reliefChart(4,st,meadowUv(p+travel)-st,foot*.15);
    }
    let path=select(0.,v.tint.r*smoothstep(.64,.92,n.y),mat==2.);
    if(path>cliff && path>0.){
        profile.weights*=1.-path;profile.weights.w=path;
        profile.charts[3]=reliefChart(5,p.xz/1.4,travel.xz/1.4,foot/1.4);
    }else if(cliff>0.){
        profile.weights*=1.-cliff;profile.weights.w=cliff;
        var side=p.xz;var slope=travel.xz;
        if(abs(n.x)>max(abs(n.y),abs(n.z))){side=p.zy;slope=travel.zy;}
        else if(abs(n.z)>abs(n.y)){side=p.xy;slope=travel.xy;}
        profile.charts[3]=reliefChart(0,side*.22,slope*.22,foot*.22);
    }
    return profile;
}

struct MaterialOffset { world:vec3f, uv:vec2f, ridgeFace:vec3f };

fn projectedRelief(depth:f32,range:f32)->f32 {
    let scale=select(1.,scene.crew.w,scene.passInfo.x==1. && scene.flue.w<.5);
    return depth*scene.hullState.w*scale/max(.18,range);
}

fn materialOffset(v:Surface,mat:f32,n:vec3f,px:vec3f,py:vec3f,dx:vec2f,dy:vec2f)->MaterialOffset {
    var offset:MaterialOffset;
    let depth=surfaceDepth(v,mat);
    if(depth<=0.){return offset;}
    let foot=max(length(px),length(py));
    let eye=normalize(eyePosition()-v.world);
    let incidence=dot(eye,n);
    if(incidence<=.01){return offset;}
    let projected=projectedRelief(depth,distance(eyePosition(),v.world));
    let strength=smoothstep(.65,1.65,projected);
    if(strength<=0.){return offset;}
    var travel=(eye-n*incidence)*(depth*strength/max(.20,incidence));
    let face=cross(px,py);let inverse=face/max(1e-20,dot(face,face));
    var screenTravel=vec2f(dot(cross(travel,py),inverse),dot(cross(px,travel),inverse));
    let limit=min(1.,24./max(1.,length(screenTravel)));
    screenTravel*=limit;travel*=limit;
    if(dot(screenTravel,screenTravel)<.16){return offset;}
    let uvTravel=dx*screenTravel.x+dy*screenTravel.y;
    let profile=materialProfile(v,mat,n,travel,uvTravel,foot,max(abs(dx),abs(dy)));
    let steps=clamp(ceil(length(screenTravel)*.42),3.,10.);
    let stride=1./steps;
    let refinePebbles=profile.weights.x>.08 && profile.charts[0].tile.x==.125 && profile.charts[0].tile.y==0.
            && length(screenTravel)*stride>.7;
    // March, bracket and refine with one height lookup site. Several WebGL drivers inline
    // the entire multilayer terrain sampler at every call site when compiling the material.
    var t=.5;var upper=t;var lower=t;var upperError=0.;var lowerError=0.;
    var bracketed=false;var refinements=0;
    for(var i=0;i<15;i++){
        let error=t+.5-sampleProfile(profile,t);
        if(error>0.){upper=t;upperError=error;}
        else{lower=t;lowerError=error;bracketed=true;}
        if(bracketed){
            if(!refinePebbles || refinements==3 || (upper-lower)*length(screenTravel)<.35 || i==0){
                t=mix(upper,lower,clamp(upperError/max(.00001,upperError-lowerError),0.,1.));break;
            }
            t=.5*(upper+lower);refinements++;
        }else{t=max(-.5,t-stride);}
    }
    offset.world=travel*t;offset.uv=uvTravel*t;
    if(!isCutTimber(v,mat) && (mat==0. || mat==1. || mat==15. || mat==18.)){
        let edge=min(fract(v.uvMaterial.y),1.-fract(v.uvMaterial.y));
        offset.uv*=smoothstep(0.,max(.02,abs(uvTravel.y)),edge);
    }
    return offset;
}

// Reuse sceneryVertex's instance and wind pose. A millimetric allowance compensates for
// quantization when the depth attachment was filled from the cached HDR bank.
@vertex fn reliefVertex(v:Input)->Surface { return reliefBias(transformSurface(v,false)); }
@vertex fn worldReliefVertex(v:WorldVertex)->Surface { return reliefBias(worldSurface(v)); }
fn reliefBias(surface:Surface)->Surface {
    var s=surface;
    let bias=min(.002*s.clip.w+.0008,.018)*.18*select(1.,2.,scene.passInfo.z<0.)/max(.12,s.clip.w);
    s.clip.z+=select(-bias,bias,scene.passInfo.w<.5);
    return s;
}

struct ReliefPixel { @builtin(position) clip:vec4f, @location(0) uv:vec2f };
@vertex fn reliefResolveVertex(@builtin(vertex_index) id:u32)->ReliefPixel {
    let corner=vec2f(f32((id<<1u)&2u),f32(id&2u));
    var v:ReliefPixel;v.clip=vec4f(corner*2.-1.,0.,1.);
    v.uv=vec2f(corner.x,select(1.-corner.y,corner.y,scene.passInfo.y>0.));
    return v;
}

@fragment fn reliefResolve(v:ReliefPixel)->@location(0) vec4f {
    let original=textureSampleLevel(cedar,woodSampler,v.uv,0.);
    let field=textureSampleLevel(floorMap,floorSampler,v.uv,0.);
    if(field.a==0.){return original;}
    let pixels=(field.rg*255.-128.)*.2;
    let direction=pixels/vec2f(textureDimensions(cedar,0));
    let count=clamp(ceil(length(pixels)*.55),2.,9.);
    let stride=1./count;var t=.5;
    var previous=0.;var last=t;
    for(var i=0;i<10;i++){
        let uv=v.uv-direction*t;
        if(any(uv<vec2f(0.)) || any(uv>vec2f(1.))){return original;}
        let candidate=textureSampleLevel(floorMap,floorSampler,uv,0.);
        // Reject disocclusions and foreground vegetation. Nearby depth is logarithmically encoded.
        if(candidate.a<=0. || abs(candidate.a-field.a)>.012){return original;}
        var error=t+.5-candidate.b;
        if(error<=0. || i==i32(count)){
            if(i>0 && length(pixels)*stride>.7){
                for(var j=0;j<3;j++){
                    let mid=.5*(last+t);
                    let sample=textureSampleLevel(floorMap,floorSampler,v.uv-direction*mid,0.);
                    if(sample.a<=0. || abs(sample.a-field.a)>.012){return original;}
                    let e=mid+.5-sample.b;
                    if(e>0.){last=mid;previous=e;}else{t=mid;error=e;}
                }
            }
            let hit=mix(last,t,clamp(previous/max(.00001,previous-error),0.,1.));
            let source=v.uv-direction*hit;
            let displaced=textureSampleLevel(cedar,woodSampler,source,0.);
            return vec4f(displaced.rgb,original.a);
        }
        previous=error;last=t;t-=stride;
    }
    return original;
}

@fragment fn reliefField(v:Surface)->@location(0) vec4f {
    let raw=round(v.uvMaterial.z);
    let mat=select(raw,13.,raw==32. || raw==39.);
    var n=normalize(v.normal);let depth=surfaceDepth(v,mat);
    if((mat==1. || mat==18.) && n.y<0.){n=-n;}
    let px=dpdx(v.world);let py=dpdy(v.world);let dx=dpdx(v.uvMaterial.xy);let dy=dpdy(v.uvMaterial.xy);
    let reflected=scene.passInfo.x==1.;
    if(depth==0. || (reflected && v.world.y<-.015)){discard;}
    if(raw==32. && lodPattern(v)<v.tree.x){discard;}
    if(raw==39. && !propLodVisible(v,raw)){discard;}
    let distanceToEye=distance(eyePosition(),v.world);
    var screenWeight=1.;
    if(scene.surfaceRelief.w>0. && raw==2.){
        let pos=(v.world.xz-RIDGE_CENTER)/RIDGE_RADII;
        screenWeight=1.-ridgeDistance(distanceToEye)*(1.-smoothstep(1.,1.38,dot(pos,pos)));
        if(screenWeight<=.001){discard;}
    }
    let projected=projectedRelief(depth,distanceToEye);
    if(projected<=.65){discard;}
    let signY=select(1.,-1.,reflected);
    let mirror=vec3f(1.,signY,1.);
    let base=scene.viewProjection*vec4f(v.world*mirror,1.);
    let lifted=base+scene.viewProjection*vec4f(n*depth*mirror,0.);
    let span=(lifted.xy/lifted.w-base.xy/base.w)*.5*scene.surfaceRelief.xy
            *vec2f(1.,scene.passInfo.y)*smoothstep(.65,1.65,projected)*screenWeight;
    if(dot(span,span)<.04){discard;}
    let profile=materialProfile(v,mat,n,vec3f(0.),vec2f(0.),max(length(px),length(py)),max(abs(dx),abs(dy)));
    return vec4f((clamp(span,vec2f(-24.),vec2f(24.))*5.+128.)/255.,sampleProfile(profile,0.),
            (1.+min(254.,log2(1.+distanceToEye)*30.))/255.);
}
