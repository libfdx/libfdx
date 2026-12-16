// Static, world-space geometry. Keep the rig, foliage and terrain transforms
// out of the three freight house views.
@vertex fn freightVertex(original:WorldVertex)->Surface {
    var v=original;
    var o:Surface;
    o.normal=surfaceNormal(v.packedNormal);
    let code=round(v.paint.a*255.);
    if(sheetRoof(code) && scene.vegetation.x>0.){v.position.y+=metalPowder(v.position,code);}
    if(code==53. && scene.vegetation.x>0.){
        let slope=apronBank(v.position);
        v.position.z+=slope*(1.9-v.position.y);
        o.normal.y+=slope*o.normal.z;
    }
    if(code>=90. && code<=92.){
        v.position=swingDoor(v.position,scene.doorPose.xy);
        o.normal=swingDoor(o.normal,vec2f(0.));
    }
    var y=v.position.y;
    if(scene.passInfo.x==1.){y=-y;}
    if(scene.passInfo.x==13.){y=3.8-y;}
    o.clip=scene.viewProjection*vec4f(v.position.x,y,v.position.z,1.);
    o.world=v.position;
    o.tint=v.paint.rgb;
    o.uvMaterial=vec3f(v.uv,code);
    return o;
}

// Each probe stores 12 groups of three first-bounce paths and one
// second-bounce path. Only the terminal vertex needs a new shadow test.
// This pass runs when the shadow map changes, independent of screen size.
@fragment fn relightFragment(v:ReliefPixel)->@location(0) vec4f {
    let texel=floor(v.uv*vec2f(480.,48.));
    var index=texel.y*480.+texel.x;
    if(texel.y>=32.){
        if(texel.x>=128.){return vec4f(0.);}
        index=15360.+(texel.y-32.)*128.+texel.x;
    }
    let pixels=vec2f(textureDimensions(cedar,0));
    let row=floor(index/12.);
    let start=vec2f((index-row*12.)*144.,row)+.5;
    let count=select(48.,24.,scene.surfaceRelief.y<0.);
    var energy=vec3f(0.);
    for(var i=0u;i<u32(count);i++){
        let uv=start+vec2f(f32(i*3u),0.);
        let attr=textureSampleLevel(cedar,woodSampler,(uv+vec2f(2.,0.))/pixels,0.).rgb;
        if(all(attr==vec3f(0.))){continue;}
        let high=textureSampleLevel(cedar,woodSampler,uv/pixels,0.).rgb;
        let low=textureSampleLevel(cedar,woodSampler,(uv+vec2f(1.,0.))/pixels,0.).rgb;
        let path=diffusePath(high,low,attr);
        let cosine=dot(path.normal,sunlight());
        if(cosine<=0.){continue;}
        let p=path.position*vec3f(48.,24.,64.)-vec3f(46.,2.,16.);
        let q=freightPosition(p+path.normal*.034);
        let d=textureSampleLevel(shadows,shadowSampler,nativeUv(q.xy),0.).rg;
        let visible=smoothstep(q.z-.00094,q.z-.00016,d.x+d.y/255.);
        energy+=path.energy*(cosine*visible*select(1.333333,4.,(i&3u)==3u));
    }
    return vec4f(sqrt(energy/count),1.);
}

@fragment fn filterProbesFragment(v:ReliefPixel)->@location(0) vec4f {
    let pixel=floor(v.uv*vec2f(480.,48.));
    var origin=vec2f(0.);
    var size=vec3f(40.,32.,12.);
    if(pixel.y>=32.){
        if(pixel.x>=128.){return vec4f(0.);}
        origin.y=32.;
        size=vec3f(16.,16.,8.);
    }
    let layer=floor(pixel.x/size.x);
    let p=vec3f(pixel.x-layer*size.x,pixel.y-origin.y,layer);
    return vec4f(diffuseProbeFilter(cedar,woodSampler,origin,size,p),1.);
}

fn cottageSpace(p:vec3f)->vec2f {
    let d=p.xz+vec2f(9.,7.30);
    return vec2f(dot(d,vec2f(.24817545,-.9687151)),3.2-dot(d,vec2f(.9687151,.24817545)));
}

fn buildingProbe(p:vec3f,dimensions:vec2f,base:f32)->ProbeLookup {
    if(p.z<5.){
        let q=vec3f((cottageSpace(p)+vec2f(3.,-.2))/.4,(p.y-1.815)/.35);
        return diffuseProbeLookup(dimensions,vec2f(0.,base+32.),vec3f(16.,16.,8.),q);
    }
    let q=vec3f(-p.x-3.5,p.z-13.9,p.y-2.4);
    return diffuseProbeLookup(dimensions,vec2f(0.,base),vec3f(40.,32.,12.),q);
}

fn solarBounce(p:vec3f)->vec3f {
    if(scene.debugLight.z<.5 || scene.sunRadiance.x<=0.){return vec3f(0.);}
    let lookup=buildingProbe(p,vec2f(textureDimensions(distantDepth,0)),0.);
    let response=diffuseProbeLight(lookup,
        textureSampleLevel(distantDepth,distantSampler,lookup.lower,0.).rgb,
        textureSampleLevel(distantDepth,distantSampler,lookup.upper,0.).rgb);
    return response*(.31831*cloudLight(p))*scene.sunRadiance.rgb;
}

// Intersect in room coordinates before projecting into a capture. The
// cabin has its own axes, rotated relative to the warehouse.
fn roomHit(position:vec3f,ray:vec3f,radius:vec3f)->vec3f {
    let start=clamp(position,-radius+.005,radius-.005);
    let side=select(-radius,radius,ray>=vec3f(0.));
    let toFace=abs(side-start)/max(abs(ray),vec3f(.00001));
    return start+ray*min(toFace.x,min(toFace.y,toFace.z));
}

fn cabinVector(v:vec3f)->vec3f {
    return vec3f(.24817545*v.x-.9687151*v.z,v.y,-.9687151*v.x-.24817545*v.z);
}

// Binding 20 holds a separate morning chart or a vertical day / night pair.
// Edges remain at texel centres inside each half of the linear texture.
fn roomIrradiance(uv:vec2f)->vec4f {
    let morning=scene.sunDirection.w>.25;
    let at=select(uv*vec2f(1.,.5),uv,morning);
    let day=dayFraction();
    var light=vec4f(0.);
    if(day>0.){
        light=textureSampleLevel(stoneColor,rockSampler,at,0.);
        light=vec4f(4.*light.rgb*light.rgb,light.a);
    }
    if(day<1.){
        let night=textureSampleLevel(stoneColor,rockSampler,at+vec2f(0.,.5),0.);
        light=vec4f(mix(4.*night.rgb*night.rgb,light.rgb,day),night.a);
    }
    return light;
}

// The flame and coals sit behind the curved, sooty inner glass.
fn fireLight(pane:vec2f,sight:vec2f,foot:f32)->vec3f {
    let fuel=pane-.079*sight;
    let t=scene.eyeTime.w;
    let detail=1.-smoothstep(.0015,.008,foot);
    let ash=valueNoise(fuel*vec2f(29.,58.));
    let grain=mix(.5,valueNoise(fuel*vec2f(57.,218.)),detail);
    let grain2=mix(.5,valueNoise(fuel*vec2f(192.,151.)),detail);
    let split=1.-smoothstep(.026,.109,abs(grain*.64+grain2*.36-.414));
    let logHeight=fuel.y+.038-.091*fuel.x+.013*(ash-.48)+.007*(grain-.5);
    let edge=abs(logHeight)-.024;
    let wood=1.-smoothstep(-.004,.004,edge);
    let coals=1.-smoothstep(-.008,.010,fuel.y+.054+.028*(ash-.5));
    let heat=.53+.21*sin(t*1.27+fuel.x*31.)+.09*sin(t*4.51+fuel.y*67.);
    let crust=smoothstep(.24,.79,.53*ash+.29*grain+.18*grain2);
    let charred=(.11+.8*split)*(.56*crust+.44*smoothstep(-.017,.001,edge));
    let ember=mix(coals*crust*(.28+1.53*grain2),charred*crust,wood)*heat;
    let core=vec3f(1.27,.129,.014)*ember+vec3f(.3,.212,.022)*ember*ember;
    let q=pane-.1*sight;
    let drift=q*vec2f(13.,6.)-vec2f(.32*sin(2.*t),1.94*t);
    let curl=valueNoise(drift)-.5;
    let flow=vec2f(q.x*31.+1.35*curl,(q.y+.007*curl)*10.5-3.6*t);
    let plume=.75*valueNoise(flow)+.25*valueNoise(flow*2.7+.42*t);
    let density=plume-3.92*(q.y+.018)+.23*curl;
    let wake=smoothstep(-.072,-.023,q.y)*(1.-wood)*(1.-coals);
    let flame=smoothstep(.355,.638,density)*wake;
    let glow=vec3f(.58,.097,.009)*flame+vec3f(.76,.392,.043)*flame*flame
            +vec3f(.079,.009,.001)*wake;
    let inBox=1.-smoothstep(.14,.251,abs(q.x));
    let soot=valueNoise(pane*40.+2.2);
    let clear=1.-smoothstep(.62,1.2,max(abs(pane.x)*5.55,pane.y*8.95)+.22*(soot-.5));
    return (core+glow)*(clear*inBox)*(1.-.34*soot);
}

// The room capture contains the dark stove door. Intersect the aperture
// before evaluating its moving light at the viewing angle of the reflection.
fn stoveReflection(origin:vec3f,ray:vec3f,rough:f32)->vec3f {
    if(ray.x>=-.012 || origin.x<=-1.166){return vec3f(0.);}
    let t=(-1.17-origin.x)/ray.x;
    let at=origin.yz+ray.yz*t-vec2f(2.225,2.1605);
    let size=vec2f(.176,.1075);
    let spread=.002+min(.51,.42*t*rough*rough);
    if(any(abs(at)>size+spread)){return vec3f(0.);}
    let cover=1.-smoothstep(size-spread,size+spread,abs(at));
    let weight=cover.x*cover.y/(1.+47.*spread*spread);
    let sight=ray.yz/min(-.28,ray.x);
    let strength=1.-smoothstep(.009,.141,spread);
    let flame=fireLight(at+vec2f(0.,.0045),sight,spread*.2);
    let bar=abs(at.x+.0031*sight.x);
    let distanceToBar=min(bar,abs(bar-.102));
    let grille=(1.-smoothstep(.004-spread,.004+spread,distanceToBar))*min(1.,.008/spread);
    return weight*(1.-grille)*mix(vec3f(.19,.058,.009),flame,strength);
}

// In the open position the leaf's narrow edge is almost parallel to
// the doorway. Both light sources contribute across a stile's depth.
fn cabinInterior(depth:f32)->f32 {
    return smoothstep(-.062,.062,depth);
}

// The baker stores five local octahedral projections in Blender Z-up order.
fn roomReflection(p:vec3f,ray:vec3f,rough:f32)->vec3f {
    var d:vec3f;
    var column=4.;
    var fire=vec3f(0.);
    var inside=1.;
    if(p.z<5.){
        let local=cottageSpace(p);
        inside=cabinInterior(local.y);
        if(abs(local.x)>3.01 || inside<=0. || local.y>6.36 || p.y>4.52){return vec3f(0.);}
        let center=vec3f(0.,3.2,3.07);
        let direction=cabinVector(ray).xzy;
        let hit=roomHit(vec3f(local.x,max(.041,local.y),p.y)-center,direction,vec3f(2.99,3.16,1.43));
        fire=stoveReflection(vec3f(local,p.y),direction,rough);
        d=hit+vec3f(0.,0.,center.z-3.24);
    }else{
        if(p.z < 13.99 || p.z > 44.81){
            // The aprons lie beyond the room captures. Reflect the same two
            // hemispheres as the shore, with shelter towards the end wall.
            let open=select(-ray.z,ray.z,p.z>44.81);
            let sky=smoothstep(-.18-rough*.32,.24+rough*.32,ray.y);
            let color=mix(vec3f(.085,.10,.067),vec3f(.28,.39,.55),sky);
            return color*scene.exterior.rgb*(.65+.35*open);
        }
        if(p.x < -33.67 || p.x > -4.12){return vec3f(0.);}
        let wing=p.x < -21.75;
        let bay=select(0.,select(1.,2.,p.z>34.51),p.z>24.28);
        let center=select(vec3f(-13.,7.02,29.4),vec3f(-27.4,4.42,19.14+10.26*bay),wing);
        let radius=select(vec3f(8.75,5.12,15.4),vec3f(5.95,2.52,5.13),wing);
        let hit=roomHit(p-center,ray,radius);
        d=vec3f(-hit.x,hit.z,hit.y+center.y-3.5);
        column=select(0.,bay+1.,wing);
    }
    var uv=d.xy/max(.001,dot(abs(d),vec3f(1.)));
    if(d.z<0.){uv=(1.-abs(uv.yx))*select(vec2f(-1.),vec2f(1.),uv>=vec2f(0.));}
    let level=clamp(rough*7.7-.21,0.,6.);
    let guard=exp2(ceil(level))*(.501/512.);
    let tile=clamp(.5*uv+.5,vec2f(guard),vec2f(1.-guard));
    let day=dayFraction();
    var radiance=vec3f(0.);
    if(day>0.){
        let at=vec2f(column,select(0.,1.,scene.sunDirection.w>.25))+tile;
        let light=textureSampleLevel(specularMap,specularSampler,at/vec2f(5.,3.),level).rgb;
        radiance=8.*light*light;
    }
    if(day<1.){
        let at=vec2f(column,2.)+tile;
        let night=textureSampleLevel(specularMap,specularSampler,at/vec2f(5.,3.),level).rgb;
        radiance=mix(8.*night*night,radiance,day);
    }
    return (radiance+fire)*inside;
}

// The pool beneath a pendant or strip light is wider when the fitting
// is high above the receiver. Preserve a small diffuse return from the shade.
fn bayLight(delta:vec3f,n:vec3f)->f32 {
    let d2=max(.085,dot(delta,delta));
    let l=delta*inverseSqrt(d2);
    let beam=smoothstep(-.12,.92,l.y)*max(0.,dot(n,l));
    let wrap=(.7+.3*n.y)*.861/(9.+d2);
    return beam*3.5/(1.+d2)+wrap;
}

// Project a line to the next bay through the jambs and below the lintel.
// The fraction of the 1.56 m tube visible through a return wall narrows
// the pool of light just outside a doorway.
fn doorwayLight(p:vec3f,delta:vec3f,n:vec3f,z:f32)->f32 {
    let a=(abs(z-p.z)+.14)/max(.01,abs(delta.z));
    let q=p.xy+a*delta.xy;
    let penumbra=.045+.78*a;
    let reach=1.014-abs(q.x+27.375);
    let side=smoothstep(-penumbra,penumbra,reach);
    let head=1.-smoothstep(4.77,4.88,q.y);
    return side*head*bayLight(delta,n);
}

fn overheadLight(p:vec3f,n:vec3f)->f32 {
    if(p.x>=-21.75){
        let left=vec3f(-17.01,7.30,20.6)-p;
        let right=vec3f(-17.01,7.30,38.2)-p;
        return bayLight(left,n)+bayLight(right,n);
    }
    let office=vec3f(-27.075,5.99,17.718)-p;
    let pump=vec3f(-28.37,5.99,32.)-p;
    let store=vec3f(-26.41,5.99,41.29)-p;
    if(p.z<24.285){return bayLight(office,n)+doorwayLight(p,pump,n,24.285);}
    if(p.z>34.515){return bayLight(store,n)+doorwayLight(p,pump,n,34.515);}
    return bayLight(pump,n)+doorwayLight(p,office,n,24.285)+doorwayLight(p,store,n,34.515);
}

fn localBulb(delta:vec3f,n:vec3f,power:f32)->vec3f {
    let r2=max(.002,dot(delta,delta));
    let ndl=max(0.,dot(delta*inverseSqrt(r2),n));
    // The frosted shade is an area source at arm's length.
    let wrap=.13/(1.+r2);
    return vec3f(1.,.637,.323)*(power*(ndl+wrap)/((1.+wrap)*(.072+r2)));
}

// Match the two baked fixture levels, 3.8 in daylight and 5 at night.
fn cabinPower()->f32 {
    return 1.-.24*dayFraction();
}

fn doorBasis()->mat2x2f {
    return mat2x2f(scene.doorPose.zw,vec2f(-scene.doorPose.w,scene.doorPose.z));
}

// Rest position relative to the hinge, with depth measured from the
// centre of the planks. The door turns about a pin behind this plane.
fn doorBoard(p:vec3f)->vec3f {
    let r=doorBasis()*(p.xz-scene.doorPose.xy);
    let pin=cottageSpace(vec3f(scene.doorPose.x,0.,scene.doorPose.y)).y;
    return cabinVector(vec3f(r.x,p.y,r.y))+vec3f(0.,0.,pin);
}

fn doorOutside(depth:f32)->f32 {
    return 1.-smoothstep(-.012,.012,depth);
}

fn doorLamp(q:vec2f)->f32 {
    // Trace back from the turning door to the glass. The outer edge of
    // the left jamb clips the source first. Its finite radius softens the edge.
    let u=max(0.,q.y+.143)/max(.001,q.y+.284);
    let x=mix(q.x,-.821,u);
    let penumbra=.003+.059*u;
    return smoothstep(-.45-penumbra,-.45+penumbra,x);
}

fn workshopLamp(p:vec3f,n:vec3f,visible:f32)->vec3f {
    if(p.z<5.){
        let q=cottageSpace(p);
        let edge=min(min(3.09-abs(q.x),min(q.y+.09,6.45-q.y)),4.59-p.y);
        let inside=cabinInterior(q.y);
        var porch=vec3f(0.);
        if(visible>0.){
            // The porch lamp is outside the light probes. Its rolled shade
            // and reservoir screen the wall above and below the glass.
            let lamp=scene.illumination.xyz-p;
            let lateral=length(lamp.xz);
            let beam=1.-smoothstep(.58*lateral+.046,1.09*lateral+.09,abs(lamp.y));
            porch=localBulb(lamp,n,.197)*(.079+.921*beam)*(1.-smoothstep(.7,1.8,length(lamp)));
            porch*=visible;
            if(inside<=0.){return porch;}
        }
        if(edge<=0.){return vec3f(0.);}
        let local=vec3f(q.x,p.y,q.y);
        let ln=cabinVector(n);
        let pendant=vec3f(.538,3.79,4.91)-local;
        let pool=smoothstep(-.05,.63,normalize(pendant).y);
        let room=cabinPower()*smoothstep(0.,.13,edge)*(localBulb(vec3f(2.35,2.59,3.74)-local,ln,.26)
             +localBulb(vec3f(-.741,2.32,4.927)-local,ln,.156)
             +localBulb(vec3f(-.788,3.005,5.809)-local,ln,.393)
             +localBulb(pendant,ln,1.74*(.095+.905*pool)));
        return porch+room*inside;
    }
    let edge=min(min(p.x+33.69,-4.13-p.x),min(p.z-13.86,44.94-p.z));
    if(edge<=0.){return vec3f(0.);}
    var result=vec3f(1.,.62,.34)*overheadLight(p,n);
    if(p.x < -27. && p.z < 24.28){
        let desk=select(vec3f(-28.80,3.52,16.893),vec3f(-31.30,3.52,22.14),p.z>19.5)-p;
        let cone=smoothstep(.28,.91,dot(normalize(desk),vec3f(-.53,.848,0.)));
        result+=localBulb(desk,n,.53*cone*smoothstep(0.,.85,min(-27.-p.x,24.28-p.z)));
    }
    // Back-to-back lamps on the hoist signs. Evaluate only the closest pair.
    // The receiving wall lies exactly at x=-21.6. End the pool *inside*
    // the masonry so interpolation error never toggles it on the brick.
    if(p.x > -21.75 && p.x < -15. && p.y<6.12){
        let dz=p.z-18.4-8.8*clamp(round((p.z-18.4)/8.8),0.,2.);
        let d=vec3f(-19.107-p.x,5.844-p.y,.354-abs(dz));
        let beam=smoothstep(-.11,.115,d.y)*smoothstep(.046,.28,abs(dz));
        let pool=smoothstep(-21.75,-21.62,p.x)*smoothstep(0.,1.4,-15.-p.x)
                *(1.-smoothstep(3.,4.4,abs(dz)));
        result+=localBulb(vec3f(d.xy,d.z*sign(dz)),n,1.16*beam*pool);
    }
    // Local task lights over the hull and instrument benches.
    if(p.x > -9. && p.z<25.){
        result+=localBulb(vec3f(-5.74,3.72,22.35)-p,n,.64*smoothstep(0.,1.,min(p.x+9.,25.-p.z)));
    }else if(p.x < -28. && p.z>38.){
        result+=localBulb(vec3f(-31.23,3.55,43.18)-p,n,.52*smoothstep(0.,1.,min(-28.-p.x,p.z-38.)));
    }
    return result*smoothstep(0.,.14,edge);
}

// The local light pools give diffuse illumination. Add the finite size
// of a nearby bulb to the specular lobe of glazed and polished surfaces.
fn bulbReflection(delta:vec3f,ray:vec3f,rough:f32,radius:f32)->f32 {
    let range2=max(dot(delta,delta),.001);
    let angle=max(0.,1.-dot(ray,delta*inverseSqrt(range2)));
    let solid=radius*radius/range2;
    let width=solid+.59*rough*rough;
    let lobe=width/(width+angle);
    return (solid/width)*lobe*lobe;
}

fn fittingReflection(p:vec3f,ray:vec3f,rough:f32,visible:f32)->vec3f {
    var intensity=0.;
    if(p.z<5.){
        let q=cottageSpace(p);
        let inside=cabinInterior(q.y);
        var porch=vec3f(0.);
        if(visible>0.){
            porch=bulbReflection(scene.illumination.xyz-p,ray,rough,.061)*vec3f(3.7,2.1,.92)*visible;
            if(inside<=0.){return porch;}
        }
        let eye=vec3f(q.x,p.y,q.y);
        let r=cabinVector(ray);
        intensity=bulbReflection(vec3f(.538,3.79,4.91)-eye,r,rough,.16);
        if(q.y>4.){
            intensity+=bulbReflection(vec3f(-.788,3.005,5.809)-eye,r,rough,.149);
        }else{
            intensity+=bulbReflection(vec3f(2.35,2.59,3.74)-eye,r,rough,.083);
        }
        return porch+vec3f(6.,4.33,2.58)*intensity*cabinPower()*inside;
    }else{
        var center=select(vec3f(-28.80,3.52,16.893),vec3f(-31.30,3.52,22.14),p.z>19.5);
        if(p.x > -12.){center=vec3f(-5.74,3.72,22.35);}
        if(p.z>38.){center=vec3f(-31.23,3.55,43.18);}
        intensity=bulbReflection(center-p,ray,rough,.103);
    }
    return vec3f(6.,4.33,2.58)*intensity;
}

// The air atlas holds the current sky's volume just below the scattering tiles.
fn freightVolume(p:vec3f)->vec3f {
    // Don't clamp the drums on the apron to probes inside the solid front
    // wall. The first and last rows of probes are at z=13.9 and z=44.9.
    if((p.z>5. && p.z<13.9) || p.z>44.9){
        return vec3f(.146,.156,.174)*scene.exterior.rgb;
    }
    let lookup=buildingProbe(p,airAtlasSize(),192.);
    return 8.*diffuseProbeLight(lookup,
        textureSampleLevel(brdfMap,brdfSampler,lookup.lower,0.).rgb,
        textureSampleLevel(brdfMap,brdfSampler,lookup.upper,0.).rgb);
}

// Interpolate comparisons to preserve the thin window frames at oblique angles.
fn glassShadow(p:vec3f,n:vec3f)->f32 {
    if(scene.debugLight.z<.5 || scene.sunRadiance.x<=0.){return 1.;}
    let q=freightPosition(p+n*.019);
    let size=vec2f(textureDimensions(shadows,0));
    let pos=nativeUv(q.xy)*size-.5;
    let base=floor(pos);let f=fract(pos);
    if(scene.surfaceRelief.y<0.){
        var light=0.;
        for(var j=0u;j<4u;j++){
            let offset=vec2f(f32(j&1u),f32(j>>1u));
            let depth=textureSampleLevel(shadows,shadowSampler,(base+offset+.5)/size,0.).rg;
            let weight=1.-abs(f-offset);
            light+=weight.x*weight.y*smoothstep(q.z-.00071,q.z-.00015,depth.x+depth.y/255.);
        }
        return light;
    }
    var lit=0.;
    for(var i=0u;i<16u;i++){
        let ij=vec2f(f32(i & 3u),f32(i >> 2u))-1.;
        let tap=textureSampleLevel(shadows,shadowSampler,(base+ij+.5)/size,0.).rg;
        let k=max(vec2f(0.),vec2f(2.)-abs(f-ij));
        lit+=k.x*k.y*smoothstep(q.z-.00071,q.z-.00015,tap.x+tap.y/255.);
    }
    return lit/16.;
}

// Integrate flashlight() over four rings of the beam. Each weight is a
// quarter of its ring's RGB power integrated over solid angle, divided
// by pi squared for the two diffuse surfaces. Area is solid angle / pi.
fn reflectedBeam(p:vec3f,n:vec3f)->vec3f {
    let hand=flashlightOffset();
    let forward=normalize(scene.torch.xyz-hand*.25);
    let right=normalize(cross(forward,vec3f(0.,1.,0.)));
    let basis=mat3x3f(right,cross(right,forward),forward);
    let position=p-scene.eyeTime.xyz-hand;
    let q=transpose(basis)*position;
    if(q.z<.04 || q.z>17.){return vec3f(0.);}
    var light=vec3f(0.);
    for(var i=0u;i<16u;i++){
        let signX=select(-1.,1.,(i&1u)==0u);
        let signY=select(-1.,1.,(i&2u)==0u);
        let diagonal=vec2f(signX,signY);
        let axis=vec2f(.5*(signX+signY),.5*(signX-signY));
        var ray=diagonal*.048;
        var weight=vec3f(.05536,.05428,.04991);
        var area=.003;
        if(i>=12u){ray=axis*.835; weight=vec3f(.02014,.02205,.02397);area=.1135;}
        else if(i>=8u){ray=diagonal*.33753;weight=vec3f(.05998,.06554,.07101);area=.0614;}
        else if(i>=4u){ray=axis*.208;weight=vec3f(.08925,.09212,.09207);area=.0222;}
        let source=textureSampleLevel(canopy,canopySampler,nativeUv(BEAM_SCALE*ray),0.);
        let depth=25.*(source.r+source.g/255.);
        if(depth<.04 || depth>24.9 || source.b>.96){continue;}
        let bits=256u*u32(round(source.b*255.))+u32(round(source.a*255.));
        // This 0..120 index is exact as f32. Integer division here
        // introduces an integer mix in the GLSL ES 3.00 translation.
        let cell=f32(bits>>9u);
        let row=floor(cell/11.);
        let xy=vec2f(cell-11.*row,row)*.2-1.;
        var face=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
        if(face.z<0.){face=vec3f((1.-abs(xy.yx))*select(vec2f(-1.),vec2f(1.),xy>=vec2f(0.)),face.z);}
        let pigment=vec3f(f32((bits>>6u)&7u),f32((bits>>3u)&7u),f32(bits&7u))/7.;
        let pos=vec3f(ray,1.)*depth;
        let d2=dot(pos,pos);
        let lampRay=basis*pos;
        let delta=lampRay-position;
        let spread=dot(delta,delta);
        let normal=normalize(face);
        let cosines=max(0.,dot(n,delta))*max(0.,-dot(normal,delta))/max(.001,spread);
        // A sample spans more wall at grazing incidence. Integrate a
        // finite patch to soften bright returns from a thin door jamb.
        let incidence=max(.18,abs(dot(normal,lampRay))*inverseSqrt(d2));
        let footprint=.06+(.016+area/incidence)*d2;
        let mid=pos+q;
        let blocker=textureSampleLevel(canopy,canopySampler,nativeUv(BEAM_SCALE*mid.xy/mid.z),0.).rg;
        let clearance=25.*(blocker.x+blocker.y/255.)-.5*mid.z;
        let open=smoothstep(-.12,.0,clearance);
        let gain=open*cosines*(d2/(4.4+d2))*(1.-smoothstep(289.,625.,d2))/(spread+footprint);
        light+=weight*pigment*pigment*gain;
    }
    return light;
}

// A small camera-relative volume amortizes the diffuse integration. Each
// layer stores six directions of an ambient cube in the building frame.
fn beamBasis()->mat3x3f {
    let front=normalize(scene.torch.xyz);
    let right=normalize(cross(front,vec3f(0.,1.,0.)));
    return mat3x3f(right,cross(right,front),front);
}

@fragment fn beamBounceFragment(v:ReliefPixel)->@location(0) vec4f {
    let pixel=floor(v.uv*vec2f(1280.,120.));
    let cell=floor(pixel/vec2f(32.,20.));
    let ray=(pixel-cell*vec2f(32.,20.))/vec2f(31.,19.)*2.-1.;
    let depth=.25*exp2(cell.x*(6.1/39.));
    let offset=beamBasis()*vec3f(ray*vec2f(1.45,.95),1.)*depth;
    let axis=u32(cell.y);
    let normal=vec3f(select(0.,1.,axis<2u),select(0.,1.,axis>=2u && axis<4u),
            select(0.,1.,axis>=4u))*select(1.,-1.,(axis&1u)!=0u);
    let light=reflectedBeam(scene.eyeTime.xyz+offset,normal);
    return vec4f(sqrt(max(vec3f(0.),light)),1.);
}

fn beamResponse(st:vec2f,z:f32,face:f32)->vec3f {
    // The first 48 rows hold the hall and cabin sunlight probes.
    let uv=(st+vec2f(32.*floor(z),48.+20.*face)+.5)/vec2f(textureDimensions(distantDepth,0));
    let a=textureSampleLevel(distantDepth,distantSampler,uv,0.).rgb;
    let b=textureSampleLevel(distantDepth,distantSampler,uv+vec2f(1./40.,0.),0.).rgb;
    return mix(a*a,b*b,fract(z));
}

fn beamLighting(p:vec3f,n:vec3f)->vec3f {
    let q=transpose(beamBasis())*(p-scene.eyeTime.xyz);
    if(q.z<=.04 || q.z>=17.){return vec3f(0.);}
    let z=clamp(log2(max(.25,q.z)*4.)*(39./6.1),0.,38.999);
    let st=clamp(.5+.5*q.xy/(q.z*vec2f(1.45,.95)),vec2f(0.),vec2f(1.))*vec2f(31.,19.);
    let signs=select(vec3f(0.),vec3f(1.),n<vec3f(0.));
    let x=beamResponse(st,z,signs.x);
    let y=beamResponse(st,z,2.+signs.y);
    let v=beamResponse(st,z,4.+signs.z);
    return (x*n.x*n.x+y*n.y*n.y+v*n.z*n.z)*(1.-smoothstep(14.,17.,q.z));
}

fn beamVisibility(p:vec3f,normal:vec3f)->f32 {
    if(scene.torch.w<1.5){return 1.;}
    let q=beamSpace(p+normal*.006);
    if(q.z<.04 || any(abs(q.xy)>vec2f(q.z))){return 0.;}
    let size=vec2f(textureDimensions(canopy,0));
    let pos=nativeUv(q.xy/q.z)*size-.5;
    let base=floor(pos);let f=fract(pos);
    var sum=0.;
    for(var i=0u;i<4u;i++){
        let offset=vec2f(f32(i&1u),f32(i>>1u));
        let tap=textureSampleLevel(canopy,canopySampler,(base+offset+.5)/size,0.).rg;
        let weight=1.-abs(f-offset);
        let d=25.*(tap.x+tap.y/255.)-q.z;
        sum+=weight.x*weight.y*smoothstep(-.009-.002*q.z,-.001,d);
    }
    return sum;
}

// A banked fire behind the cast grate. The ash bed, flame and soot lie
// at different depths behind the pane, including on oblique approaches.
fn firebox(p:vec3f,n:vec3f,view:vec3f,local:vec2f,foot:f32)->vec3f {
    let pane=vec2f(local.y-2.225,p.y-2.156);
    let v=cabinVector(view);
    let sight=v.zy/max(.28,v.x);
    let reflection=roomReflection(p,reflect(-view,n),.31);
    let glass=.047+.63*pow(1.-max(0.,dot(view,n)),5.);
    return fireLight(pane,sight,foot)+reflection*glass+vec3f(.009,.004,.003);
}

// The top square of the contact atlas holds both floors. Sample centres
// inside the square so the last row cannot bleed into the worktop strip.
fn floorContact(at:vec2f)->vec4f {
    let pixel=clamp(at*1024.,vec2f(.5),vec2f(1023.5));
    return textureSampleLevel(reflection,lakeSampler,pixel/vec2f(1024.,1280.),0.);
}

// Horizontal receivers below close-up props. The kitchen counter uses RG
// and the remaining surfaces share BA. Each chart has a margin for filtering.
fn furnitureContact(p:vec2f,y:f32)->vec2f {
    var at:vec2f;
    let kitchen=abs(y-2.581)<.001 && p.x> -1.06 && p.y>5.46;
    if(kitchen){
        at=(p-vec2f(-1.12,5.42))*256.;
    }else if(y>=2.429 && y<=2.435 && p.x>1.64 && p.x<2.76 && p.y>2.64 && p.y<4.39){
        at=(p-vec2f(1.60,2.62))*vec2f(320.,256.)/vec2f(1.2,1.8);
    }else if(abs(y-2.157)<.001 && p.x> -1.1 && p.x< -.36 && p.y>4.62 && p.y<5.33){
        at=vec2f(320.,0.)+(p-vec2f(-1.12,4.6))*256.;
    }else if(abs(y-3.418)<.001 || abs(y-3.873)<.001){
        if(p.y<5.88 || p.x< -1.06){return vec2f(-1.);}
        at=vec2f(512.,select(0.,64.,y>3.6))+(p-vec2f(-1.12,5.86))*128.;
    }else if(abs(y-1.714)<.0015 && p.x> -2.23 && p.x< -1.08 && p.y>1.74 && p.y<2.7){
        at=vec2f(512.,128.)+(p-vec2f(-2.25,1.72))*vec2f(256./1.2,128.);
    }else{return vec2f(-1.);}
    let field=textureSampleLevel(reflection,lakeSampler,(at+vec2f(0.,1024.))/vec2f(1024.,1280.),0.);
    return select(field.ba,field.rg,kitchen);
}

// The frosted globe transmits a broad core. Thicker glass and the metal
// collars shelter its poles. Lanterns have a much smaller light source.
fn cabinLamp(p:vec3f,view:vec3f,dye:vec3f)->vec3f {
    let opal=dye.b>.57;
    let pendant=p.y>3.72;
    let table=p.x>1.;
    let porch=p.z<0.;
    var centre=select(vec3f(-.741,2.319,4.927),vec3f(2.35,2.592,3.74),table);
    if(porch){centre=vec3f(-.821,3.168,-.284);}
    if(pendant){centre=vec3f(.538,3.849,4.91);}
    if(opal){centre=vec3f(-.788,3.005,5.809);}
    let radii=select(select(vec3f(.059,.072,.059),vec3f(.052,.081,.052),pendant),vec3f(.149),opal);
    let q=(p-centre)/radii;
    let cosIn=clamp(dot(normalize(q/radii),view),0.,1.);
    let polar=abs(q.y);
    let contact=smoothstep(.65,.96,polar);
    let uneven=.051*(valueNoise(p.xz*55.+p.y*15.)-.5)+.035*(valueNoise(p.zy*196.)-.5);
    var light=.483+2.64*pow(cosIn,2.7);
    if(opal){light=.473+1.596*pow(cosIn,2.12);}
    if(porch || pendant){light*=1.46;}
    let core=(1.-.62*contact)*(1.+uneven)*light;
    let tint=mix(linear(dye)*vec3f(1.,.65,.32),linear(dye),cosIn*(1.-.76*contact));
    return tint*core*select(cabinPower(),1.,porch);
}

// The dial has one texel per millimetre. Project each hand onto its own
// plane below the rolled bezel. A single light above the nightstand casts
// a soft shadow behind each hand, independently of the viewing angle.
fn clockHands(uv:vec2f,eye:vec3f,base:vec3f,footprint:f32)->vec3f {
    let p=uv*vec2f(1536.,-768.)+vec2f(-1280.,256.);
    let slope=eye.xy/max(.08,-eye.z);
    let t=scene.eyeTime.w+504.;
    let angle=6.2831853*fract(t/vec3f(43200.,3600.,60.)+vec3f(10./12.,0.,0.));
    let c=cos(angle);
    let s=sin(angle);
    let height=vec3f(5.,11.,18.);
    let dx=p.x+height*slope.x;
    let dy=p.y+height*slope.y;
    let u=dx*c-dy*s;
    let v=dx*s+dy*c;
    let reach=vec3f(125.,185.,207.);
    let tail=vec3f(36.,29.,61.);
    let handle=vec3f(9.8,6.4,1.67);
    let width=handle*(1.-vec3f(.61,.68,.15)*smoothstep(vec3f(22.),reach,v));
    var distance=max(abs(u)-width,max(-v-tail,v-reach));
    let boss=vec3f(13.,9.,6.);
    distance=min(distance,sqrt(u*u+(v+tail-5.)*(v+tail-5.))-boss);
    let aa=max(.62,footprint*.53);
    let cover=clamp(.5-distance/(2.*aa),vec3f(0.),min(vec3f(1.),width/aa));
    let x=p.x+height*2.05;
    let y=p.y-height*.35;
    let high=x*s+y*c;
    let penumbra=aa+height*.266;
    let d=max(abs(x*c-y*s)-handle*.78,max(-high-tail,high-reach));
    let shadow=clamp(.5-d/(2.*penumbra),vec3f(0.),min(vec3f(1.),handle/penumbra));
    let paper=base*(1.-.58*max(max(shadow.x,shadow.y),shadow.z));
    let blue=mix(paper,vec3f(.094,.118,.133),max(cover.x,cover.y));
    return mix(blue,vec3f(.697,.164,.088),cover.z);
}

fn freightLight(v:Surface,view:vec3f)->vec3f {
    let mat=round(v.uvMaterial.z);
    let face=normalize(v.normal);
    var normal=select(-face,face,dot(face,view)>=0.);
    let p=v.world;
    let axis=abs(face);
    var st=p.xz;
    if(axis.x>axis.y && axis.x>axis.z){st=vec2f(p.z,-p.y);}
    else if(axis.z>axis.y){st=vec2f(p.x,-p.y);}
    let brick=mat==56.;
    let cabin=p.z<5.;
    let hull=mat==75.;
    let door=mat==90. || mat==92.;
    var exteriorFace=0.;
    let local=cottageSpace(p);
    var porch=1.-cabinInterior(local.y);
    let ceramic=cabin && local.y>6.15 && local.y<6.22 && local.x> -1.04 && local.x<2.78
        && p.y>2.767 && p.y<3.374 && (mat==60. || mat==76.);
    let plankRepair=mat==105. || mat==106.;
    let jamb=mat==107.;
    let wood=(jamb || plankRepair || mat==50. || mat==60. || mat==61. || hull || door || mat==84.) && !ceramic;
    if(jamb){st=vec2f(p.y,select(p.z,p.x,axis.z>axis.x));}
    if(plankRepair){
        // Carry the same fibre direction around the small arrises.
        let across=select(-p.y,p.x*sign(face.y),axis.y>axis.x);
        st=select(vec2f(p.z,across),vec2f(p.x,-p.y),mat==106. && axis.z>.72);
    }
    let margin=min(3.-abs(local.x),min(local.y,6.4-local.y));
    // Include the sloped lips of the 2 mm deep plank joints. They
    // share grain, support and contact lighting with the broad face.
    let cladding=cabin && mat==60. && axis.y<.54 && margin<.125;
    let boards=cabin && mat==61. && axis.y>.84 && abs(p.y-1.64)<.005;
    let loft=cabin && mat==60. && axis.y>.84 && abs(p.y-4.457)<.004;
    let printed=mat==108. || mat==109.;
    let rug=mat==109. && all(v.uvMaterial.xy>vec2f(2./3.));
    let fitting=(mat>=78. && mat<=88.) || printed;
    let exposure=select(v.uvMaterial.xy,v.tint.xy,printed);
    let printDx=dpdx(v.uvMaterial.xy);
    let printDy=dpdy(v.uvMaterial.xy);
    let outdoorLamp=cabin && local.y<0. && fitting;
    let leaf=cabin && mat==88. && v.tint.g>v.tint.r;
    let receiver=mat==89.;
    let roof=sheetRoof(mat);
    let trolley=mat==104.;
    let steel=mat==51. || receiver || roof || trolley;
    let deck=mat==53.;
    let painted=mat==57. || mat==58.;
    if(cabin){
        let q=local;
        st=select(vec2f(select(q.x,q.y,axis.z>axis.x),-p.y),q,axis.y>.7);
        if(door || mat==91.){
            // Project both life-size faces and the narrow edge into the
            // door's own frame before choosing the direction of the grain.
            let f=doorBasis()*normal.xz;
            let board=doorBoard(p);
            // Only the outward side sees the aperture. Giving the sky
            // to both faces leaks light along the closed door's rails.
            exteriorFace=doorOutside(board.z);
            porch=exteriorFace*doorLamp(local);
            if(mat==91. && abs(board.z)>.118){
                // Round the turned knob in its moving frame, retaining the
                // neck and plate facets at the end of the spindle.
                let bulb=vec3f(board.x-.837,board.y-2.667,board.z-.136*sign(board.z));
                let q=cabinVector(normalize(bulb*vec3f(1.,1.,1.42)));
                let tilted=vec3f(scene.doorPose.z*q.x+scene.doorPose.w*q.z,q.y,
                                 scene.doorPose.z*q.z-scene.doorPose.w*q.x);
                let weight=smoothstep(.118,.126,abs(board.z))*smoothstep(.28,.81,dot(normal,tilted));
                normal=normalize(mix(normal,tilted,weight*.94));
            }
            let axisDoor=abs(cabinVector(vec3f(f.x,normal.y,f.y)));
            st=select(vec2f(select(board.x,board.z,axisDoor.x>axisDoor.z),-p.y),board.xz,axisDoor.y>.7);
        }
    }
    if(hull){st=vec2f(p.z,-p.y);}
    if(mat==61. || mat==90.){st=st.yx;}
    // Five long fir boards run from chair to chair. The longitudinal
    // grain also continues down the radiused outer edge of the table.
    let table=cabin && mat==60. && local.x>1.68 && local.x<2.73
            && local.y>2.68 && local.y<4.37 && p.y>2.377 && p.y<2.431;
    if(table){
        st=vec2f(local.y,local.x);
        if(axis.y<.4){st.y=-p.y;}
    }
    let plaster=mat==57.;
    let enamel=mat==73.;
    let drum=enamel || mat==74. || receiver;
    if(drum){
        // Follow the circumference around the barrel without changing
        // projection at the diagonals. The lid uses a planar chart.
        let radial=v.uvMaterial.xy;
        let offset=fract((p.xz-radial)*vec2f(.37,.61));
        st=radial*.47;
        if(axis.y<.72){
            // Five whole tiles around the large vessel keep the rust at the
            // same scale as the adjoining steelwork and meet at the rear seam.
            let turns=atan2(radial.y,radial.x)*.15915494;
            st=vec2f(turns,-p.y)*select(vec2f(1.,.58),vec2f(5.,.76),receiver);
        }
        st+=offset;
    }
    // Project the original metal scan along drainage. Measure its
    // footprint before changing chart at a standing seam.
    if(roof && axis.y>.71){st=p.zx*vec2f(1.,select(1.,1.086,mat==100.));}
    let tile=vec2f(select(1.,0.,wood || brick),select(1.,0.,wood || steel || drum || (brick && cabin) || mat==62.));
    let metalScale=select(.76,.433,roof);
    let scan=select(select(.37,metalScale,steel),.47,brick);
    let scale=select(select(scan,1.,drum),2.67,fitting || (brick && cabin));
    // Vary the mortar, mineral deposits and wet patches at independent
    // frequencies. Keep all offsets in the material plane as the camera moves.
    let uv=st*scale;
    var dx=dpdx(uv);var dy=dpdy(uv);
    if(receiver){
        // The atan2 wrap is not a five-tile change in the pixel footprint.
        dx.x-=round(dx.x*.2)*5.;
        dy.x-=round(dy.x*.2)*5.;
    }
    let px=dpdx(p);let py=dpdy(p);
    var chart=geoUv(uv,tile);
    var sheet=vec2f(.5);
    var strip=0.;
    var seam=0.;
    if(roof){
        var first=13.362;var width=.649;
        if(mat==101.){first=13.153;width=32.494/47.;}
        if(mat==102.){first=13.803;width=.748;}
        if(mat==103.){first=13.923;width=10.44/14.;}
        strip=(p.z-first)/width;
        seam=width*abs(fract(strip+.5)-.5);
        let id=vec2f(floor(strip),mat+select(0.,11.,p.x< -13.));
        sheet=vec2f(valueHash(id),valueHash(id+28.));
        chart=geoUv(uv+sheet,tile);
    }
    // Separate pours meet at the saw cuts. Keep the grain, fractures and
    // signed slopes registered. Measure the footprint before changing charts.
    let baseDx=dx;
    let baseDy=dy;
    let paving=(p.xz+vec2f(13.,-14.))/4.4;
    var pour=vec2f(.5);
    if(deck && axis.y>.9){
        let slab=floor(paving);
        pour=vec2f(valueHash(slab+41.),valueHash(slab-7.));
        let angle=6.283185*pour.x;
        let r=vec2f(cos(angle),sin(angle));
        let cut=mat2x2f(r,vec2f(-r.y,r.x))*(.234+.067*pour.y);
        dx=cut*px.xz;
        dy=cut*py.xz;
        let concrete=cut*p.xz+pour.yx;
        let first=geoUv(concrete,tile);
        let split=textureSampleGrad(detail,detailSampler,first,dx*.496,dy*.496).b;
        let depth=.007*smoothstep(.79,.96,split);
        chart=geoUv(concrete-cut*view.xz*(depth/max(.26,view.y)),tile);
    }
    var color:vec3f;
    var data:vec3f;
    // Binding 6 holds a repeating half-metre finish tile in the freight pass.
    // Blend gradients in world space around turned spouts, rims and knobs.
    // Only the detailed fittings need all three planes. Their two UV channels
    // remain available for the baked visibility of sky and practical lights.
    var scar=0.;
    var abrasion=vec3f(0.);
    var crown=vec3f(0.);
    var dirt=.5;
    var lime=vec3f(.64);
    let iron=cabin && (mat==62. || (mat==76. && max(v.tint.r,max(v.tint.g,v.tint.b))<.26));
    let turned=(fitting && !wood && mat!=85.) || iron;
    if(turned){
        // The tiny scuffs on dishes and cutlery are considerably
        // shorter than the scoring on a cast-iron grate.
        let tableware=cabin && (mat==78. || mat==80. || mat==86. || mat==88.);
        let rate=select(1.91,5.15,tableware);
        let q=p*rate;
        let x=textureSampleGrad(geology,stoneSampler,q.zy,px.zy*rate,py.zy*rate);
        let y=textureSampleGrad(geology,stoneSampler,q.xz,px.xz*rate,py.xz*rate);
        let z=textureSampleGrad(geology,stoneSampler,q.xy,px.xy*rate,py.xy*rate);
        let w=axis*axis;
        let coat=x*w.x+y*w.y+z*w.z;
        let dr=vec3f((z.r-.5)*w.z+(y.r-.5)*w.y,(x.g-.5)*w.x+(z.g-.5)*w.z,
                     (x.r-.5)*w.x+(y.g-.5)*w.y);
        abrasion=dr-normal*dot(normal,dr);
        scar=1.-coat.a;
        dirt=coat.b;
        color=vec3f(coat.b);
        data=vec3f(.5);
    }else if(wood && mat!=50.){
        // Cut each plank from a stable piece of timber. Both maps use the same
        // footprint, measured before the discontinuous change of strip.
        let cut=round(v.tint.rg*255.);
        var pitch=vec2f(.34,2.15);
        var plank=st*pitch+vec2f(fract(cut.x*.618034),cut.y);
        var fresh=false;
        if(jamb){
            let station=floor((p.z-14.)/4.4);
            let side=p.z-16.2-4.4*station;
            let seed=cut+vec2f(station,sign(side));
            let lane=floor(4.*valueHash(seed));
            let across=select(abs(side)-1.65,p.x+4.25,axis.z>axis.x);
            pitch=vec2f(.232,2.75);
            plank=vec2f(p.y*pitch.x+valueHash(seed+13.7),lane+.5+pitch.y*across);
        }
        if(plankRepair){
            let centre=3.49065+.3186*round((p.y-3.49065)/.3186);
            let lane=floor(4.*valueHash(cut));
            let across=select(centre-p.y,(.123+p.x+4.086)*-sign(face.y),axis.y>axis.x);
            pitch=vec2f(.27,2.24);
            plank=vec2f(st.x*pitch.x+valueHash(cut-31.),lane+.5+pitch.y*across);
        }
        if(cabin){
            pitch=vec2f(.269,4.30);
            plank=st*pitch+vec2f(fract(cut.x*.618034),cut.y);
            fresh=!door && !cladding;
            if(table){
                let lane=round((local.x-1.788)/.208);
                let seed=vec2f(lane,cut.x);
                let strip=floor(4.*valueHash(seed+23.));
                let transverse=select(-p.y+2.43,local.x-1.788-lane*.208,axis.y>.4);
                pitch=vec2f(.308,3.81);
                plank=vec2f(st.x*pitch.x+valueHash(seed-9.),strip+.5+transverse*pitch.y);
            }
            if(cladding || boards || loft){
                // In cottage space the direction across a course increases
                // up the wall, across the floor or back along the loft.
                let period=select(select(.176,.194,cladding),.228,loft);
                let seam=select(select(local.x+2.998,p.y-1.64,cladding),local.y-.006,loft)/period;
                let row=floor(seam);
                let seed=vec2f(row,cut.x+.371*cut.y+select(0.,37.,cladding && axis.x>axis.z));
                let shift=valueHash(seed);
                let direction=select(fract(seam),1.-fract(seam),cladding);
                let span=select(.73,.81,cladding);
                pitch.y=span/period;
                let strip=floor(4.*valueHash(seed+16.8));
                plank=vec2f(st.x*pitch.x+shift,strip+.06+.067*valueHash(seed-41.5)+direction*span);
            }
        }
        var strip=timberChart(plank,15.);
        if(fresh){strip.y-=.5;}
        let scaleUV=pitch*TIMBER_UV_SCALE/scale;
        color=floorMapGrain(strip,dx*scaleUV,dy*scaleUV);
        data=textureSampleGrad(needles,leafSampler,strip,dx*scaleUV,dy*scaleUV).rgb;
        if(fresh){
            let honey=dot(color,vec3f(.32,.5,.18));
            color=mix(vec3f(honey),color,.14);
        }
    }else{
        color=cedarGrain(chart,dx*.496,dy*.496);
        data=textureSampleGrad(detail,detailSampler,chart,dx*.496,dy*.496).rgb;
        if(roof){
            // Break up the large corrosion islands without stretching the
            // surface relief or losing the common scale of the pit edges.
            let scaleB=vec2f(1.62,1.334);
            let patchUV=geoUv(uv*scaleB-sheet,tile);
            let spread=.16+.63*smoothstep(.255,.714,valueNoise(p.zx*vec2f(1.,.44)+sheet));
            let stain=textureSampleGrad(cedar,woodSampler,patchUV,dx*scaleB*.496,dy*scaleB*.496).rgb;
            let wear=textureSampleGrad(detail,detailSampler,patchUV,dx*scaleB*.496,dy*scaleB*.496).rgb;
            color=mix(color,stain,spread);
            data=mix(data,wear,spread);
        }
    }
    if(!turned){
        let frequency=select(select(.49,.4,receiver),1.68,fitting || ceramic);
        let wear=textureSampleGrad(geology,stoneSampler,st*frequency,baseDx*(frequency/scale),baseDy*(frequency/scale));
        dirt=wear.b;
        scar=1.-wear.a;
        if(deck){scar*=.47;}
        lime=textureSampleGrad(irradianceMap,irradianceSampler,st*.268,baseDx*.268/scale,baseDy*.268/scale).rgb;
    }
    let chalk=clamp((dot(lime,vec3f(.31,.56,.13))-.64)*5.2+.46,0.,1.);
    let grain=dot(color,vec3f(.25,.57,.18));
    let level=max(0.,p.y-1.9);
    let moisture=(1.-smoothstep(.08,.95,level+.37*(dirt-.53)))*(1.-abs(normal.y));
    var tint=v.tint;
    var rough=clamp(data.b,.38,.96);
    var metal=0.;
    var wet=0.;
    var strength=.65;
    if(wood){
        rough=clamp(data.b,.43,.91);
        if(mat>=60.){
            let fibre=mix(vec3f(grain),color,.54);
            let scuff=smoothstep(.59,.86,dirt+.82*scar);
            if(jamb || plankRepair){
                // In the reveal a sheltered oak post retains more resin than the rough,
                // sunlit planks. Carry a moisture stain up from the sheet metal sill.
                let toe=1.-smoothstep(.0,.30,p.y-3.19+.158*(dirt-.5));
                let moisture=toe*(.55+.45*scar);
                let grey=smoothstep(.41,.71,.79*grain+.29*dirt+.15*(scar-.26));
                let resin=v.tint*clamp(.12+1.62*fibre,vec3f(.21),vec3f(1.25));
                tint=mix(resin,vec3f(.54,.48,.39)*(.26+1.19*grain),select(.32,.12,jamb)*grey);
                tint*=1.-.31*moisture;
                rough=clamp(.46+.46*data.b+.09*scar-.096*moisture,.44,.92);
                strength=.78;
            }else{
                tint=mix(tint,vec3f(dot(tint,vec3f(.32,.5,.18))),.28)*clamp(2.27*fibre-.05,vec3f(.15),vec3f(1.26));
                let silver=smoothstep(.42,.67,grain+.24*(dirt-.47));
                tint=mix(tint,vec3f(.45,.41,.36),.29*silver);
                rough=.56+.37*data.b;
                let soak=(1.-smoothstep(.15,.34,dirt+.04*chalk))*(.31+.69*axis.y);
                tint=mix(tint,vec3f(.64,.536,.39),.25*scuff);
                tint*=1.-.29*soak;
                // An old stain in the heated room darkens the grain without
                // leaving a film of water that mirrors the windows.
                let dry=.711+.176*data.b+.066*scuff-.026*soak;
                rough=select(clamp(rough+.15*scuff-.21*soak,.44,.94),dry,cabin && margin>.01);
                strength=.70;
            }
            if(plankRepair){
                let along=abs(p.z-16.2-4.4*round((p.z-16.2)/4.4));
                let end=1.-smoothstep(.014,.21,1.694-along+.106*(dirt-.51));
                let split=mat==106.;
                let faceEnd=split && axis.z>.72;
                let checking=smoothstep(.19,.35,.45-grain+.22*(scar-.27));
                let sunbleach=smoothstep(.23,.65,.82*grain+.36*dirt-.23*end);
                tint=mix(tint,vec3f(.452,.366,.29),.15*sunbleach);
                tint*=1.-.217*end-.12*checking;
                rough=.66+.213*data.b;
                strength=.81;
                if(faceEnd){
                    let q=vec2f(p.x+4.16,.67*(p.y-3.49));
                    let rings=length(q)*1250.+2.3*dirt;
                    let grainFade=1.-smoothstep(.0008,.004,max(length(px),length(py)));
                    tint*=.77+.16*grainFade*sin(rings);
                }else if(split){tint*=.36;}
            }
            if(table){
                // Retain the pores under the oiled finish.
                tint*=vec3f(1.023,1.036,.99);
                rough=.354+.19*data.b+.083*scuff+.052*scar;
                strength=.448;
            }
            if(door){
                let polish=smoothstep(.19,.65,dirt+.15*scar);
                let rubbed=smoothstep(.68,.963,grain*.76+.68*scar);
                tint=mix(tint,v.tint*(.89+.31*grain),.32);
                tint=mix(tint,vec3f(.54,.425,.284),.38*rubbed);
                rough=.691-.22*polish+.21*rubbed;
                strength=.45;
            }
        }else{tint=mix(color*tint*1.94,tint*.85,.18);}
    }else if(enamel){
        let streak=textureSampleGrad(irradianceMap,irradianceSampler,st*vec2f(3.7,.51),dx*vec2f(3.7,.51)/scale,dy*vec2f(3.7,.51)/scale).r;
        let patina=grain+.24*(dirt-.42)+.53*(streak-.65)-.086*moisture;
        let radius=length(v.uvMaterial.xy);
        let rim=smoothstep(.26,.36,radius)*axis.y;
        let rust=1.-smoothstep(.246,.402,patina-.065*rim);
        let paint=tint*(.58+.71*grain+.36*(streak-.55))*(1.-.27*rim);
        tint=mix(paint,color*vec3f(1.24,.82,.58),rust);
        metal=.07+.26*rust;
        rough=mix(.255+.24*data.b,.76,rust);
        strength=.24+.41*rust;
    }else if(mat==77. || mat==85.){
        // The thread pattern fades below one pixel, leaving the broader wear.
        let weave=sin(st*vec2f(1280.,1560.));
        let detailFade=1.-smoothstep(.001,.004,max(length(px),length(py)));
        tint*=.62+.34*dirt+.31*chalk+.14*weave.x*weave.y*detailFade-.24*scar;
        rough=.93;
        strength=.16;
    }else if(ceramic){
        // The bevels turn into a recessed mortar bed. Keep the wet
        // crazing fine and let the broad reflection follow the glaze.
        let pitch=vec2f(.157,.150);
        let st=(vec2f(local.x,p.y)-vec2f(-.951,2.845))/pitch;
        let piece=round(st);
        let at=st-piece;
        let edge=vec2f(.076,.073)-abs(at)*pitch;
        let flat=cabinVector(vec3f(0.,0.,-1.));
        let span=max(length(px),length(py));
        let blend=smoothstep(.00042,.0024,span)*smoothstep(.21,.52,dot(flat,view));
        normal=normalize(mix(normal,flat,.94*blend));
        let side=smoothstep(.0024,.0031,local.y-6.176);
        let kiln=valueHash(piece);
        let roll=1.-smoothstep(.001,.006,min(edge.x,edge.y));
        let mineral=smoothstep(.57,.92,.68*dirt+.34*scar+.18*chalk);
        let salt=vec3f(.762,.784,.727);
        let celadon=vec3f(.646,.739,.687);
        let glaze=mix(salt,celadon,smoothstep(.43,.98,kiln)*.72);
        tint=glaze*(.94+.079*chalk+.051*(kiln-.5))*(1.-.107*roll);
        tint*=mix(vec3f(1.),vec3f(.91,.753,.54),min(1.,mineral+.17*roll));
        tint=mix(tint,vec3f(.56,.525,.447)*(.76+.51*dirt),side);
        strength=.041+.18*side+.036*mineral;
        rough=.202+.61*side+.18*mineral+.051*kiln;
        if(cabinVector(normal).z< -.96 && local.y<6.177){
            let curl=sign(at)*roll*.17*smoothstep(vec2f(.412),vec2f(.491),abs(at));
            crown=cabinVector(vec3f(curl+(.042+.065*kiln)*at,0.));
        }
    }else if(iron){
        // Oxidised castings retain pigment in the low spots. Burnished
        // edges of the rolled hardware catch the room and practical lights.
        let grain=smoothstep(.26,.78,dirt);
        let aged=smoothstep(.54,.81,dirt+.46*scar);
        let rust=smoothstep(.50,.95,scar+.38*dirt);
        let flake=clamp(.68+.54*grain+.28*scar,.54,1.35);
        let oxide=mix(vec3f(.143,.16,.175),vec3f(.24,.185,.144),rust);
        let graphite=(.084+tint*vec3f(.92,.985,1.03))*flake;
        tint=mix(graphite,oxide,.71*aged);
        metal=mix(.65,.34,aged);
        rough=select(.364,.536,mat==62.)+.23*aged-.084*scar;
        strength=select(.39,.65,mat==62.);
    }else if(mat==91.){
        let rubbed=smoothstep(.33,.71,dirt+.17*chalk-.22*scar);
        let patina=smoothstep(.53,.87,1.-dirt+.48*scar);
        let brass=mix(tint,vec3f(.812,.624,.343),rubbed*.59);
        let keyway=max(tint.r,max(tint.g,tint.b))<.24;
        tint=select(mix(brass,vec3f(.243,.296,.234),patina*.42),tint*.39,keyway);
        metal=select(.89-.48*patina,.3,keyway);
        rough=select(.36-.19*rubbed+.21*patina,.76,keyway);
        strength=.067+.14*patina;
    }else if(mat==76.){
        metal=select(.19,.74,tint.r>tint.g);
        rough=.28+.16*dirt;
        strength=.058;
        tint*=.91+.20*chalk;
    }else if(fitting){
        // Dirt collects in joints and the concave parts of the casting.
        // Deep scratches cut through lacquer but only haze polished metal.
        let shelter=1.-exposure.x;
        let age=smoothstep(.29,.84,dirt+.24*shelter+.34*scar);
        let tarnish=smoothstep(.63,.88,dirt+.21*shelter+.54*scar);
        let cut=smoothstep(.12,.49,scar);
        tint*=1.012-.124*age;
        strength=.18;
        rough=.23+.21*age;
        if(printed){
            let at=v.uvMaterial.xy;
            let image=textureSampleGrad(stoneColor,rockSampler,at,printDx,printDy);
            tint=image.rgb*(.91+.16*dirt-.086*age);
            if(mat==108.){
                // The foil mask follows the debossed grain and its polished edges.
                let foil=clamp((image.a-.125)*1.19,0.,1.);
                let shift=1./vec2f(textureDimensions(stoneColor,0));
                let lifted=vec2f(
                    textureSampleGrad(stoneColor,rockSampler,at+vec2f(shift.x,0.),printDx,printDy).a,
                    textureSampleGrad(stoneColor,rockSampler,at+vec2f(0.,shift.y),printDx,printDy).a);
                data=vec3f(.5+.32*(lifted-image.a),.48);
                dx=printDx;dy=printDy;
                tint*=1.-.08*cut;
                rough=.58+.165*age-.328*foil;
                metal=.61*foil;
                strength=.65;
            }else if(rug){
                let detail=1.-smoothstep(.001,.004,max(length(px),length(py)));
                let thread=sin(local*vec2f(1800.,1350.));
                tint=image.rgb*(.806+.36*chalk+.13*thread.x*thread.y*detail);
                strength=.17;
                rough=.94;
            }else if(at.x>2./3.){
                let pixel=vec2f(1536.,768.);
                let width=max(length(pixel*printDx),length(pixel*printDy));
                tint=clockHands(at,cabinVector(view),tint,width);
                let radial=(at*pixel-vec2f(1280.,256.))*vec2f(1.,-1.)/242.;
                let raised=vec3f(.24817545*radial.x,radial.y,-.9687151*radial.x);
                normal=normalize(normal+raised*.087);
                wet=.42;
                rough=.245+.061*age;
                strength=.012;
            }else{
                tint*=mix(vec3f(1.),vec3f(.86,.82,.66),.5*tarnish+.27*cut);
                rough=.78;
                strength=.34;
            }
        }else if(mat==78.){
            let wear=select(1.,.32,cabin);
            tint*=mix(vec3f(1.),vec3f(.73,.61,.45),wear*(tarnish*.67+.18*shelter));
            tint*=1.-.22*cut*wear;
            rough+=.18*cut*wear;
            strength*=wear;
        }else if(mat==79. || mat==80.){
            let brass=mat==79.;
            metal=.94-.57*tarnish;
            rough=select(.125,.185,brass)+.26*age+.14*tarnish;
            let oxide=select(vec3f(.385,.33,.26),vec3f(.156,.293,.229),brass);
            tint=mix(tint,oxide,.76*tarnish);
            strength=.27;
            if(cabin && !brass){
                metal=.91-.39*tarnish;
                rough=.177+.19*age;
                strength=.14;
            }
        }else if(mat==81.){
            let chip=smoothstep(.735,.872,dirt+.57*scar+.117*shelter);
            tint=mix(tint,vec3f(.53,.33,.16),.57*tarnish);
            tint=mix(tint,vec3f(.205,.164,.139),chip);
            metal=.062+.49*chip;
            rough=.25+.21*age+.20*chip;
            strength=.33+.38*tarnish;
        }else if(mat==82.){
            tint*=mix(vec3f(1.),vec3f(.87,.75,.53),.72*tarnish);
            rough=.845;
            strength=.37;
        }else if(mat==83.){
            tint=mix(tint,vec3f(.42,.225,.115),tarnish);
            metal=.79-.60*tarnish;
            rough=.315+.31*age;
            strength=.72;
        }else if(mat==88. && cabin && p.y<2.52 && v.tint.r>.59){
            let xy=p.xz+p.y*vec2f(.23,-.39);
            let crumb=textureSampleGrad(irradianceMap,irradianceSampler,xy*3.7,
                (px.xz+px.y*vec2f(.23,-.39))*3.7,(py.xz+py.y*vec2f(.23,-.39))*3.7).r;
            let flour=smoothstep(.52,.88,dirt+.62*(crumb-.5));
            tint=mix(v.tint*(.625+.555*dirt+.24*crumb),vec3f(.94,.825,.682),flour*.42);
            rough=.785+.11*flour;
            strength=.30;
        }else if(leaf){
            strength=.079;
            rough=.54+.18*age;
        }else if(mat==86.){
            rough=.095+.17*age;
            strength=.093;
            tint*=.86;
        }else{
            tint*=.91+.26*dirt;
            strength=.69;
            rough=.47+.29*age;
        }
    }else if(roof){
        // Split the same stock at the standing seams. The longer runs of
        // rust follow the fall. Oxides are rougher and much less reflective.
        let copper=mat==101.;
        let rain=vec2f(1.18,.13);
        let drops=textureSampleGrad(geology,stoneSampler,p.zx*rain,px.zx*rain,py.zx*rain).b;
        let runoff=.55*drops+.45*valueNoise(p.zx*vec2f(4.9,.34)+2.*sheet);
        let cloud=valueNoise(p.xz*.49+.23*runoff);
        let fold=1.-smoothstep(.012,.093,seam);
        let eave=smoothstep(8.21,9.55,abs(p.x+13.));
        let edge=select(eave,smoothstep(1.48,1.92,abs(p.x+13.)),copper);
        let low=select(edge,smoothstep(32.,33.5,-p.x),mat>=102.);
        let wear=.53*grain+.27*dirt+.20*cloud;
        let age=.216*(.5-sheet.y)+.382*(.50-runoff)+.226*(.43-cloud)+.12*fold+.042*low;
        let rust=smoothstep(.132,.366,.47-grain+.43*(.45-dirt)+age);
        let old=select(vec3f(.227,.263,.27),vec3f(.188,.346,.316),copper);
        let clean=select(vec3f(.439,.482,.482),vec3f(.666,.383,.205),copper);
        let oxide=select(vec3f(.382,.221,.135),vec3f(.221,.339,.301),copper);
        let etch=clamp(1.-wear+.48*age,.04,.96);
        tint=mix(clean,old,etch);
        tint=mix(tint,oxide*(.65+.73*grain+.28*chalk),rust);
        tint*=.774+.323*runoff+.138*(sheet.x-.5)+.15*(v.tint.r-.31)-.133*fold;
        metal=clamp(.93-.388*etch-.894*rust,.02,.912);
        rough=.323+.223*etch+.324*rust+.16*(data.b-.5)+.061*fold;
        strength=.31+.65*rust;
        // Shallow bows in the sheets break up the elongated sun reflection.
        crown.z+=.051*(runoff-.5)+.022*sin(6.283*strip+.51*sheet.x);
    }else if(trolley){
        // Roll marks run parallel to the gauge. Trolley wheels expose a
        // narrower line of bright steel, leaving scale around the fasteners.
        let scored=vec2f(8.53,.64);
        let score=textureSampleGrad(geology,stoneSampler,p.xz*scored,px.xz*scored,py.xz*scored);
        let wheel=abs(abs(p.x+13.)-1.562);
        let bolt=smoothstep(.055,.091,wheel);
        let polish=(1.-smoothstep(.008,.025,wheel+.009*(score.b-.5)))*smoothstep(1.915,1.919,p.y);
        let scaleLoss=.58*(.51-grain)+.19*(.5-score.b)+.39*(.52-dirt)+.45*scar;
        let rust=smoothstep(.022,.196,scaleLoss+.077*bolt+.275*(v.tint.r-.31)-.178*polish);
        let patina=vec3f(.335,.209,.139)*(.72+.62*grain+.24*chalk);
        let forged=mix(vec3f(.307,.331,.341),vec3f(.507,.504,.491),polish);
        tint=mix(forged,patina,rust)*(.691+.39*score.b+.239*dirt);
        metal=.909-.833*rust;
        rough=.432-.108*polish+.316*rust+.179*(score.b-.45);
        strength=.278+.42*rust-.11*polish;
        crown.x+=.152*(score.r-.5)*polish;
    }else if(mat>=62. && !receiver){
        let chips=1.-smoothstep(.06,.14,grain+.38*(dirt-.42));
        let bare=mat==62. || mat==74.;
        metal=select(.24+.43*chips,.76,bare);
        tint=mix(tint*(.94+.16*grain),vec3f(.31,.18,.09),chips);
        rough=select(.44,.34+.14*data.b,bare)+.24*chips;
        strength=select(.058,.17,bare);
    }else if(steel){
        let rust=1.-smoothstep(.09,.47,grain);
        tint=mix(tint*(.38+1.27*grain),color*vec3f(1.12,.79,.6),rust*.88);
        metal=.67-.58*rust;
        rough=.28+rust*.49+data.b*.16;
        strength=.39;
    }else if(brick && cabin){
        // Reclaimed firebrick. Mortar lives on a separate recessed bed.
        let mortar=smoothstep(.83,.92,tint.g/tint.r);
        let salts=smoothstep(.46,.78,.68*dirt+.38*chalk+.17*scar);
        let dust=smoothstep(.18,.62,chalk+.23*scar);
        tint*=.88+.23*dirt+.13*(grain-.5);
        tint=mix(tint,vec3f(.58,.475,.359),salts*.55);
        tint=mix(tint,vec3f(.63,.612,.543)*(.71+.39*dust),mortar);
        let shadow=length((local-vec2f(-1.65,2.225))*vec2f(1.,1.25));
        let soot=1.-smoothstep(.29,.49,shadow+.07*(dirt-.5));
        tint*=1.-.33*soot;
        rough=.73+.17*data.b;
        strength=.57+.26*salts;
    }else if(brick){
        let salts=smoothstep(.57,.86,dirt+.21*(chalk-.45));
        let wash=mix(.19,.67,salts);
        tint=mix(color,vec3f(grain),wash)*vec3f(.95,1.045,1.10);
        tint=mix(tint,lime,.32*salts);
        let leak=textureSampleGrad(geology,stoneSampler,st*vec2f(.53,.065),dx*vec2f(1.13,.14),dy*vec2f(1.13,.14)).b;
        tint*=mix(vec3f(1.),vec3f(.63,.67,.61),smoothstep(.60,.815,leak+.28*moisture+.15*(dirt-.5)));
        rough=.63+.26*data.b;
        strength=1.1;
    }else if(deck){
        let footprint=max(length(px),length(py));
        let edge=(paving-round(paving))*4.4;
        let gap=abs(edge);
        let aa=max(vec2f(.0005),.56*(abs(px.xz)+abs(py.xz)));
        // Break down the arrises beside old cuts. Below a pixel, retain the
        // area of the groove instead of making the black line wider.
        let grind=mat2x2f(vec2f(1.88,-1.18),vec2f(1.18,1.88));
        let fines=textureSampleGrad(geology,stoneSampler,grind*st,grind*baseDx/scale,grind*baseDy/scale);
        let aggregate=fines.b;
        let chip=smoothstep(.63,.88,.58*dirt+.42*aggregate+scar+.24*(1.-fines.a));
        let width=.0035+.004*chip;
        let cut=clamp((vec2f(width)+aa-gap)/(.0001+2.*aa),vec2f(0.),min(vec2f(1.),vec2f(width)/aa));
        let joint=max(cut.x,cut.y);
        let slope=sign(edge)*(1.-smoothstep(vec2f(0.),vec2f(width+.009+.016*chip),gap))
                *(1.-smoothstep(vec2f(.004),vec2f(.03),aa));
        if(axis.y>.9){
            crown.x-=.335*slope.x+.48*(fines.r-.5);
            crown.z-=.335*slope.y+.48*(fines.g-.5);
        }
        let pooling=.47*valueNoise(st*.29)+.31*valueNoise(st*.94)+.22*(1.-dirt);
        let grime=clamp(chalk*.62+dirt*.38,0.,1.);
        let rut=abs(abs(st.x+13.+.15*sin(.52*st.y))-.717);
        let tracks=(1.-smoothstep(.06,.148,rut))*smoothstep(.22,.68,grime+.42*aggregate);
        let seep=pooling+.24*(.51-grain)+.12*(.52-grime)+.26*(.5-aggregate);
        let oil=smoothstep(.56,.73,seep);
        wet=smoothstep(.801,.911,seep)*(1.-joint);
        // Patches of replaced concrete retain grit but have fewer deep checks.
        let age=smoothstep(.19,.81,.5*pour.y+.39*valueNoise(st*.81)+.19*chalk);
        let repair=vec3f(.528,.487,.432)*(.909+.17*dirt);
        tint=mix(repair,color*vec3f(.97,1.02,1.07),.328+.672*age);
        tint=mix(tint,lime,.039+.062*grime)*vec3f(1.,.987,.968);
        tint*=clamp(.699+.353*aggregate,.654,1.13)*(.814+.315*chalk+.139*(pour.y-.5));
        tint*=mix(vec3f(1.),vec3f(.54,.49,.406),oil)*(1.-.245*tracks);
        if(axis.y>.9 && abs(p.x+13.)<3.2){
            // Fine rust washes out from the bed and the individual clips.
            let across=abs(abs(p.x+13.)-1.562);
            let lengthwise=abs(fract((p.z-14.065)/.9064+.5)-.5)*.9064;
            let lug=1.-smoothstep(.045,.081,lengthwise);
            let outside=across-.053-.066*lug;
            let grime=smoothstep(.33,.63,aggregate*.49+dirt*.33+.18*(1.-grain));
            let run=smoothstep(-.012,.043,min(p.z-13.483,45.317-p.z));
            let stain=run*(1.-smoothstep(-.002,.037+.087*grime,outside));
            tint=mix(tint,tint*vec3f(.848,.637,.514),stain*grime);
            tint*=1.-.19*(1.-smoothstep(.001,.017+footprint,outside))*stain;
        }
        // Twin ochre clearance lines ground the rails. Interrupt the
        // coating across chips, wet patches, slab joints and doorways.
        let rail=abs(abs(p.x+13.)-2.06);
        let stripe=1.-smoothstep(.036,.046+min(.035,footprint),rail);
        let paint=stripe*smoothstep(.39,.57,grime+grain*.49-.22)
                  *smoothstep(14.2,15.1,p.z)*(1.-smoothstep(43.7,44.54,p.z));
        tint=mix(tint,vec3f(.84,.61,.19),.78*paint);
        let spall=smoothstep(.56,.84,dirt+scar*.57);
        tint*=(1.-.64*joint)*(1.-.27*wet)*(1.-.182*spall-.087*chip);
        rough=mix(.74+.19*data.b-.049*tracks,.44+.15*data.b,wet);
        strength=(.45+.63*age)*(1.-.54*wet);
    }else if(plaster){
        let waterline=1.-smoothstep(.1,1.55,level+.95*(chalk-.63)+.45*(dirt-.47));
        let run=valueNoise(st*vec2f(4.4,.33)+dirt*.29);
        let chips=1.-smoothstep(.23,.34,.52*grain+.39*chalk+.21*run-.18*waterline);
        let damp=valueNoise(st*vec2f(1.2,.41)+.48*run);
        let leaching=smoothstep(.47,.82,damp-.26*chalk+.28*waterline+.19*(dirt-.5));
        tint*=mix(vec3f(1.),vec3f(.56,.48,.32),leaching);
        tint*=.64+.58*chalk+.23*run;
        tint=mix(tint,vec3f(.43,.40,.36)*(.55+grain),chips);
        tint*=mix(vec3f(1.),vec3f(.69,.61,.54),waterline*run);
        rough=.67+.22*data.b;
        strength=.21+.36*chips;
    }else{
        let stains=valueNoise(st*vec2f(2.5,.41)+dirt*.45);
        tint*=clamp(.56+.91*grain,.48,1.18)*(.84+.29*stains);
        if(painted){
            let chips=1.-smoothstep(.16,.24,grain+.22*(dirt-.45));
            tint=mix(tint,vec3f(.24,.205,.17),chips);
        }
        strength=select(.26,.34,painted);
    }
    if(!fitting){tint*=clamp(.78+.47*dirt+.17*(chalk-.48),.55,1.19)*(1.-.38*moisture);}
    let slope=(data.rg*2.-1.)*vec2f(-strength,strength);
    var n=normalize(bump(normal,px,py,dx,dy,slope)-abrasion*strength+crown);
    var buriedRib=0.;
    var apronLight=0.;
    var stepPrint=vec4f(0.);
    // Exposed crate lid and two drums on the loading apron.
    let cargo=p.z>10.9 && p.z<13. && p.y>2.78 && p.y<3.09
            && ((p.x> -7.81 && p.x< -6.1) || (p.x> -19.93 && p.x< -17.8));
    // Powder crosses the lip, streams through the open bay in short
    // tongues and breaks up where feet and wheels churn it into slush.
    let apronDepth=min(p.z-13.406,45.394-p.z);
    let apron=(deck || trolley || (mat==51. && p.y<2.01))
            && (deck || apronDepth>=-.001) && apronDepth<1.73 && abs(p.x+13.)<8.93;
    if((roof || cargo || apron || plankRepair) && scene.vegetation.x>0. && face.y> -.0002 && normal.y> -.0002){
        let gust=mat2x2f(WIND_AXIS,vec2f(-WIND_AXIS.y,WIND_AXIS.x));
        // The wear tile already provides signed slopes and fractal grain.
        // Stretch the broad layer along the wind and keep the fine one isotropic.
        let driftUV=mat2x2f(vec2f(.28,0.),vec2f(0.,.6))*transpose(gust);
        let fineUV=mat2x2f(vec2f(1.54,1.04),vec2f(-1.04,1.54));
        let grains=textureSampleGrad(geology,stoneSampler,fineUV*p.xz,fineUV*px.xz,fineUV*py.xz);
        let scud=textureSampleGrad(geology,stoneSampler,driftUV*p.xz,driftUV*px.xz,driftUV*py.xz);
        let course=transpose(gust)*p.xz;
        let sweep=valueNoise(course*vec2f(.73,1.24));
        let blown=valueNoise(course*vec2f(1.27,2.9)+sweep*.92);
        let drift=.46*(sweep-.5)+.337*(blown-.5)+.226*(scud.b-.5)+.32*(grains.b-.5);
        let snow=scene.vegetation.x;
        // Snow packed up to a fold receives the light of the surrounding
        // slope. Its small vertical edge no longer faces the dark join.
        let pitch=select(select(0.,.3085,mat==101.),.4248,mat==100.);
        let plane=normalize(vec3f(pitch*sign(p.x+13.),1.,0.));
        let wind=1.-.472*max(0.,plane.x)-.166*(1.-smoothstep(.012,.088,seam));
        let lip=select(0.,smoothstep(.005,.055,metalHeight(p,mat)+drift*.054)*smoothstep(.09,.75,snow),roof);
        let mass=smoothstep(.126,.755,snow*(wind+.91*drift));
        var frost=mass*max(lip,smoothstep(.13,.86,face.y));
        if(apron){
            let x=abs(p.x+13.);
            let side=smoothstep(2.81,3.14,x);
            let entry=mix(.932,.374,side);
            let ice=smoothstep(.41,.67,grains.b+.53*drift+.027*scud.b);
            let tongues=valueNoise(p.xz*vec2f(2.16,.518));
            let windward=select(.17,.0,p.z>30.);
            let depth=(max(0.,apronDepth)+.11)/entry;
            let run=.73+.57*tongues+.49*drift+.22*ice+windward;
            let wheel=1.-smoothstep(.04,.19,abs(x-1.562));
            stepPrint=approachTraffic(p.xz,max(length(px),length(py)));
            let worn=.698*stepPrint.x+.37*wheel;
            let cover=snow*run-.18-depth-worn*min(1.,.31+depth)+.12*grains.b;
            let settled=smoothstep(-.08,.21,cover)*smoothstep(.093,.65,axis.y);
            frost=settled*smoothstep(.11,.75,snow);
            wet=max(wet,smoothstep(-.47,.18,cover)*smoothstep(.005,.36,snow));
            tint*=1.-.26*wet*(1.-frost);
            rough=mix(rough,.416,wet);
            wet*=1.-frost;
            if(deck){
                apronLight=frost*(1.-smoothstep(.004,.43,apronDepth));
                let ramp=1.-smoothstep(-.039,.068,apronDepth);
                normal=normalize(mix(normal,vec3f(0.,1.,0.),ramp*frost*.913));
            }
        }
        let salt=select(vec3f(.795,.826,.87),vec3f(.799,.857,.899),apron);
        let diffuse=salt*(1.+.094*(grains.b-.5)+.068*(scud.b-.5)+.169*drift);
        let grit=transpose(fineUV)*(grains.rg*2.-1.)*.215+gust*(scud.rg*2.-1.)*.1;
        let compression=.131*smoothstep(.041,.89,stepPrint.x)+.102*stepPrint.y;
        tint=mix(tint,diffuse*(1.-compression),frost);
        buriedRib=frost*lip;
        normal=normalize(mix(normal,plane,buriedRib));
        let dust=select(grit,stepPrint.zw*.72+clamp(grit,vec2f(-.065),vec2f(.065)),apron);
        let crust=normalize(mix(select(face,normal,apron),plane,lip)+vec3f(dust.x,0.,dust.y));
        n=normalize(mix(n,crust,frost));
        rough=mix(rough,.896,frost);
        metal*=1.-frost;
    }
    rough=pbrFilteredRoughness(n,rough);
    if(mat==54.){
        if(cabin && v.tint.b<.22){return firebox(p,normal,view,local,max(length(px),length(py)));}
        if(cabin){return cabinLamp(vec3f(local.x,p.y,local.y),cabinVector(view),v.tint);}
        return 7.*linear(v.tint);
    }
    let albedo=linear(min(tint,vec3f(.96)));
    var irradiance:vec3f;
    var occlusion=1.;
    // Small stepped edges around spalled limewash have narrow, independent
    // charts. Use one continuous volume across the wall and its chipped lip.
    let renderCoat=plaster && p.x< -33.30 && p.x> -33.38 && axis.x>.99;
    if(roof){
        irradiance=skyIrradiance(n)*vec3f(.773,.664,.531);
        occlusion=mix(roomIrradiance(v.uvMaterial.xy).a,.977,.86*buriedRib);
    }else if(drum || hull || (mat>=76. && !ceramic && !trolley && !jamb && !plankRepair) || renderCoat){
        // Sample the volume continuously around small bevels and turned parts.
        irradiance=freightVolume(p+normal*select(.42,.16,cabin))*(.64+.36*max(0.,normal.y));
        occlusion=.45+.55*smoothstep(.015,.28,p.y-select(1.9,1.64,cabin));
        if(fitting){
            let sky=exposure.x;
            occlusion=.088+.912*sky*(.37+.63*sky);
        }
    }else{
        let chartLight=roomIrradiance(v.uvMaterial.xy);
        irradiance=chartLight.rgb;
        occlusion=chartLight.a;
        // A narrow side can have a single baked sample hidden behind the
        // grout bed. Preserve contact shadows on the broad glazed fronts.
        if(ceramic && abs(cabinVector(face).z)<.9){occlusion=max(occlusion,.78);}
    }
    let vault=p.x < -33.71 && p.x > -41.35 && p.z>14.25 && p.z<24.04 && p.y<5.89;
    if(!vault && !roof){
        let reach=select(.46,.18,cabin);
        irradiance+=solarBounce(p+normal*reach);
    }
    let ambient=min(dot(irradiance,vec3f(.27,.59,.14))*2.4,1.);
    let ndv=clamp(dot(n,view),0.,1.);
    var spec:vec3f;
    if(roof){
        let ray=reflect(-view,n);
        let ground=vec3f(.087,.10,.079)*scene.exterior.rgb;
        let sky=mix(panorama(ray,rough*7.),skyIrradiance(ray),rough);
        spec=.7*mix(ground,sky,smoothstep(-.18-rough*.31,.18+rough*.31,ray.y));
    }else{
        spec=roomReflection(p,reflect(-view,n),rough)*mix(.57,1.,max(metal,wet));
    }
    if(outdoorLamp){
        let ray=reflect(-view,n);
        let fill=skyIrradiance(n);
        let wall=vec3f(.153,.093,.049)*scene.exterior.rgb;
        let clear=smoothstep(-.32,.24,-cabinVector(ray).z);
        let field=mix(vec3f(.112,.117,.104)*scene.exterior.rgb,skyIrradiance(ray),smoothstep(-.56,.29,ray.y));
        spec=mix(wall,field,.81*clear);
        irradiance=mix(wall,fill,.37-.17*cabinVector(n).z);
    }
    if(exteriorFace>0.){
        // Door hardware travels with the leaf. Through the aperture a
        // viewer can see the cooler sky and the lantern on the porch.
        let ray=reflect(-view,n);
        let r=cabinVector(ray);
        let height=p.y-2.72;
        let depth=max(0.,local.y);
        let distance=depth/max(.02,-r.z);
        let hit=abs(vec2f(local.x,height)+r.xy*distance)-vec2f(.463,1.068);
        let blur=.047+rough*(.083+distance*.54);
        let open=1.-smoothstep(-blur,blur,max(hit.x,hit.y));
        let exit=open*exteriorFace*smoothstep(.02,.3,-r.z);
        let skylight=skyIrradiance(n);
        let facing=cabinVector(n);
        let direction=vec3f(-local.x,-height,-depth-.26);
        let weight=clamp(.2+dot(facing,normalize(direction)),0.,1.)/(1.+2.*depth*depth);
        irradiance+=skylight*(.29*weight*exteriorFace);
        let lamp=scene.illumination.xyz-p;
        let bulb=bulbReflection(lamp,ray,rough,.085)*porch;
        let outside=mix(vec3f(.15,.131,.102)*scene.exterior.rgb,skyIrradiance(ray),smoothstep(-.48,.22,ray.y));
        spec=mix(spec,outside+vec3f(5.2,2.67,.96)*bulb,exit*.94);
    }
    if(wet>.01 && scene.weather.z>0. && normal.y>.9){
        let clip=scene.viewProjection*vec4f(p,1.);
        let uv=nativeUv(clip.xy/clip.w)+slope*.044;
        let fade=smoothstep(0.,.035,min(min(uv.x,uv.y),min(1.-uv.x,1.-uv.y)));
        let projected=textureSampleLevel(basin,basinSampler,uv,0.);
        let radiance=projected.rgb+spec*(1.-projected.a);
        spec=mix(spec,radiance,wet*fade*scene.weather.z);
    }
    if(deck){spec*=.036+.23*wet;}
    if(iron || ceramic || mat==91. || table){spec+=fittingReflection(p,reflect(-view,n),rough,porch)*select(.88,.45,table);}
    if(fitting && rough<.71){
        spec*=.87+1.07*metal;
        spec+=fittingReflection(p,reflect(-view,n),rough,porch)*(.067+.93*exposure.y)
               *(1.-smoothstep(.38,.71,rough));
    }
    let grazing=pow(1.-ndv,5.);
    let brdf=vec2f((1.-.66*rough)*(1.-grazing),grazing*(1.-rough)*.52);
    // Surface-facing sky fill stays cooler than the warm pools on the worktops.
    let diffuse=irradiance*vec3f(1.09,1.26,1.58)*scene.atmosphere.y;
    let indirectLight=pbrEnvironmentContribution(ndv,albedo,metal,diffuse,spec,brdf);
    var direct=vec3f(0.);
    if(!vault && dot(normal,sunlight())>0. && scene.sunRadiance.x>0.){
        let sun=scene.sunRadiance.rgb*(cloudLight(p)*glassShadow(p,normal));
        direct=pbrLightContribution(n,view,sunlight(),albedo,metal,rough,sun);
        if(deck){
            let matte=albedo*sun*(.31831*max(0.,dot(n,sunlight())));
            direct=mix(matte,direct,.14+.49*wet);
        }
    }
    var lamp=1.;
    // Fragments have their own chart and albedo. Their upper faces
    // receive the same area lighting as the supporting concrete.
    let scrap=!cabin && p.y>=1.899 && p.y<2.1 && normal.y>.65
           && (mat==50. || mat==52. || mat==55. || mat==57. || mat==59.);
    if((deck && normal.y>.9) || scrap){
        let local=vec2f(-3.-p.x,p.z-13.4)/vec2f(40.,32.);
        let visibility=floorContact(local).rg;
        if(deck){occlusion=.08+.92*visibility.x*visibility.x;}
        lamp=mix(visibility.y,1.,smoothstep(2.03,2.1,p.y));
    }
    if(rug || boards || (cabin && mat==77. && p.y<1.661 && axis.y>.86)){
        // The rug and the floor share a high-resolution contact field. Lamp
        // occlusion is independent of the moving sun and diffuse bounce.
        let at=(local+vec2f(3.,0.))/vec2f(6.,6.4);
        let visibility=floorContact(at).ba;
        occlusion=.08+.92*visibility.x*visibility.x;
        lamp=visibility.y;
    }
    if(cabin && normal.y>.86 && (mat==60. || mat==85. || mat==56.)){
        let contact=furnitureContact(local,p.y);
        if(contact.x>=0.){
            occlusion=.083+.917*contact.x*contact.x;
            lamp=contact.y;
        }
    }
    var result=direct+indirectLight*occlusion;
    if(apronLight>0.){
        // The displaced ramp faces the sky. Its lightmap belongs to a
        // vertical face buried in the earth in summer.
        let canopySky=1.-.86*standCover(p)*scene.surveyHeights.w*scene.debugLight.z;
        let outside=skyIrradiance(n)*albedo*canopySky*scene.atmosphere.y;
        result=mix(result,direct+outside*vec3f(.788,.872,.934),apronLight);
    }
    // Scratches and oily steel pick up the warm work lights.
    var fixture=vec3f(0.);
    if(!roof){fixture=workshopLamp(p,n,porch);}
    if(iron){
        result+=fixture*occlusion*(albedo*(1.-metal)+.031*metal);
    }else if(mat==91.){
        result+=fixture*occlusion*(albedo*(1.-metal)+.032*metal);
    }else if(leaf){
        // A thin blade transmits some incident lamp light to the reverse
        // side. Keep its lighting continuous as the eye crosses the edge.
        let back=workshopLamp(p,-n,porch);
        let front=.5+.42*smoothstep(0.,.74,ndv);
        let transmit=vec3f(.315,.535,.236);
        let radiance=mix(back+fixture*transmit,fixture+back*transmit,front);
        let shelter=.23+.77*occlusion;
        let visibility=.24+.76*exposure.y;
        result+=albedo*radiance*visibility*shelter*.71;
    }else if(fitting){
        // Local lamps contribute diffuse light only to the dielectric
        // component. The polished part already reflects the bulb above.
        let visibility=select(.079+.921*exposure.y,1.,rug);
        result+=fixture*lamp*visibility*mix(occlusion,1.,.28)*(albedo*(1.-metal)+.024*metal)*.862;
    }else{
        result+=fixture*lamp*occlusion*(albedo+metal*.16);
    }
    if(cabin && local.x> -1.24 && local.x<.4){
        let delta=vec3f(-1.121,2.156,2.225)-vec3f(local.x,p.y,local.y);
        let forward=smoothstep(-.11,.04,-delta.x);
        let spread=1.-smoothstep(.42,2.23,dot(delta,delta));
        let heat=.082+.007*sin(4.63*scene.eyeTime.w)+.004*sin(7.21*scene.eyeTime.w);
        let firelight=vec3f(1.,.43,.16)*localBulb(delta,cabinVector(n),heat);
        result+=firelight*(albedo+.025*metal)*spread*forward*occlusion;
    }
    result+=albedo*scene.illumination.w*ambient;
    if(scene.torch.w>.5){
        result+=flashlight(p,n,view,albedo,metal,rough)*beamVisibility(p,normal);
        if(scene.torch.w>1.5 && scene.atmosphere.y>.5){result+=beamLighting(p,n)*occlusion*(albedo*(1.-metal)+.025*metal);}
    }
    return result;
}

// Clip the ray to the rail hall, then integrate only as far as the actual
// opaque surface. An outdoor volume cell spans several window mullions.
fn hallAir(eye:vec3f,end:vec3f,color:vec3f,pixel:vec2f)->vec3f {
    let len=distance(eye,end);
    if(scene.passInfo.x>.5){return aerial(color,end);}
    if(scene.debugLight.w<.5 || scene.debugLight.z<.5){return color;}
    let d=end-eye;
    let safe=select(vec3f(.00001),d,abs(d)>vec3f(.00001));
    let a=(vec3f(-21.75,1.9,14.)-eye)/safe;
    let b=(vec3f(-4.25,14.12,44.8)-eye)/safe;
    let lo=min(a,b);let hi=max(a,b);
    let start=max(0.,max(lo.x,max(lo.y,lo.z)));
    let stop=min(1.,min(hi.x,min(hi.y,hi.z)));
    let extent=(stop-start)*len;
    let outdoors=smoothstep(25.,82.,len);
    var base=color;
    if(outdoors>0.){base=mix(color,aerial(color,end),outdoors);}
    if(extent<.05 || outdoors>=1. || dayFraction()<=0.){return base;}
    let steps=i32(clamp(ceil(extent*1.35),4.,select(22.,8.,scene.surfaceRelief.y<0.)));
    let step=(stop-start)/f32(steps);
    let first=eye+d*start;
    let q=freightPosition(first);
    let dq=freightPosition(first+d*step)-q;
    // Interleaved sampling breaks up regular bands cast by thin glazing bars.
    // Keep the sequence fixed across frames to avoid temporal shimmer.
    let jitter=fract(52.982*fract(dot(floor(pixel),vec2f(.06711056,.00583715))));
    var lit=0.;
    for(var i=0;i<steps;i++){
        let t=f32(i)+fract(jitter+.618034*f32(i));
        let p=first+d*(t*step);
        let s=q+t*dq;
        if(p.y+.55*abs(p.x+13.)<14.12 && all(abs(s.xy)<vec2f(.99))){
            let depth=textureSampleLevel(shadows,shadowSampler,nativeUv(s.xy),0.).rg;
            lit+=smoothstep(s.z-.00016,s.z+.00012,depth.x+depth.y/255.);
        }
    }
    let mu=max(0.,dot(d/len,sunlight()));
    let phase=.065+.19*pow(mu,6.)+.35*pow(mu,32.);
    let scatter=scene.sunRadiance.rgb*cloudLight(first)*phase*lit/f32(steps);
    let bounce=freightVolume(first+d*(.5*(stop-start)))*scene.atmosphere.y;
    return mix(base,scatter+bounce*.52,(1.-outdoors)*(1.-exp(-extent*.00255))*dayFraction());
}

// The same freight vertex transform positions the moving doors, snow and fittings
// in both passes. Only opaque surfaces participate and color writes are masked.
@fragment fn buildingDepthFragment(v:Surface)->@location(0) vec4f {
    return vec4f(0.);
}

@fragment fn warehouseFragment(v:Surface)->@location(0) vec4f {
    let eye=eyePosition();
    let view=normalize(eye-v.world);
    let color=freightLight(v,view);
    let depth=distance(eye,v.world);
    let alpha=select(select(1.,-depth,scene.weather.w>.5),sqrt(depth/32768.),scene.passInfo.x==1.);
    return vec4f(hallAir(eye,v.world,color,v.clip.xy),alpha);
}

// Reflect only opaque geometry above the slab. Transparent texels in the
// reduced capture retain the parallax-corrected sky from the room probe.
@fragment fn floorFragment(v:Surface)->@location(0) vec4f {
    if(v.world.y<=1.91){discard;}
    let mat=round(v.uvMaterial.z);
    if(mat==54.){return vec4f(7.*linear(v.tint),1.);}
    let n=normalize(v.normal);
    var ambient:vec3f;
    if(sheetRoof(mat)){
        ambient=skyIrradiance(n);
    }else if(mat>=73.){
        ambient=freightVolume(v.world+n*.42);
    }else{
        let chart=roomIrradiance(v.uvMaterial.xy);
        ambient=chart.rgb*chart.a;
    }
    ambient*=scene.atmosphere.y;
    let sun=scene.sunRadiance.rgb*(.31831*max(0.,dot(n,sunlight()))*glassShadow(v.world,n)*cloudLight(v.world));
    let local=cottageSpace(v.world);
    var porch=1.-cabinInterior(local.y);
    if(mat>=90. && mat<=92.){porch=doorOutside(doorBoard(v.world).z)*doorLamp(local);}
    let fixtures=select(workshopLamp(v.world,n,porch),vec3f(0.),sheetRoof(mat));
    return vec4f(linear(v.tint)*(ambient+sun+fixtures),1.);
}

// Opposing taps cancel the slope of a flat wall. Evaluate two axes at
// the same radius. The water pass stores opacity, opaque receivers store
// negative distance. Sample at exact texel centres to keep these apart.
fn contactCross(uv:vec2f,offset:vec2f,pixel:vec2f,limit:vec2f,z:f32,extent:f32)->f32 {
    let a=select(vec2f(0.),offset,all(offset<=limit))*pixel;
    let b=select(vec2f(0.),vec2f(-offset.y,offset.x),all(offset.yx<=limit))*pixel;
    let depth=vec4f(textureSampleLevel(cedar,woodSampler,uv+a,0.).a,
                    textureSampleLevel(cedar,woodSampler,uv+b,0.).a,
                    textureSampleLevel(cedar,woodSampler,uv-a,0.).a,
                    textureSampleLevel(cedar,woodSampler,uv-b,0.).a);
    let step=depth+z;
    let weight=1.-smoothstep(vec2f(.15),vec2f(.46),max(abs(step.xy),abs(step.zw)));
    // Elevation sine distinguishes steep slopes even beyond 45 degrees.
    let slope=step*inverseSqrt(vec4f(max(.000036,extent*extent))+step*step);
    // A smooth plane can alternate between two half-float depth codes.
    let rounding=vec2f(.00105*z);
    let crease=smoothstep(rounding,2.*rounding+.13*extent,step.xy+step.zw);
    let valid=max(depth.xy,depth.zw)<vec2f(0.);
    let occ=weight*crease*max(vec2f(0.),slope.xy+slope.zw-.081);
    return dot(select(vec2f(0.),occ,valid),vec2f(1.));
}

@fragment fn contactFragment(v:ReliefPixel)->@location(0) vec4f {
    let size=vec2f(textureDimensions(cedar,0));
    let center=textureSampleLevel(cedar,woodSampler,v.uv,0.);
    let z=-center.a;
    if(z<=0. || z>22.){return vec4f(center.rgb,1.);}
    let pixel=1./size;
    let limit=min(v.uv,1.-v.uv)*size;
    let pitch=z/max(1.,scene.hullState.w);
    let radius=clamp(.086/pitch,2.,24.);
    var horizon=0.;
    // Interpolate visibility between neighbouring pixel offsets. Filtering
    // the depth itself produces a phantom ridge at the edge of the wash.
    for(var i=0;i<2;i++){
        let axis=vec2f(1.,f32(i));
        let stride=select(1.,1.414214,i==1);
        let span=max(1.,radius*select(.62,1.,i==1)/stride);
        let lo=floor(span);
        let near=contactCross(v.uv,axis*lo,pixel,limit,z,pitch*stride*lo);
        let far=contactCross(v.uv,axis*(lo+1.),pixel,limit,z,pitch*stride*(lo+1.));
        let adjacent=contactCross(v.uv,axis,pixel,limit,z,pitch*stride);
        horizon+=.62*mix(near,far,fract(span))+.38*adjacent;
    }
    let occlusion=clamp(.154*horizon,0.,.45)*(1.-smoothstep(12.,22.,z));
    return vec4f(center.rgb*(1.-occlusion),1.);
}

// WindowGlassBaker stores retained area, bright facets and dark edges.
// Clamp each mip footprint to its own tile, even across oblique panes.
fn fracturedPane(index:f32,variation:f32,pane:vec2f,footprint:f32,offset:vec2f)->vec3f {
    let tile=vec2f(index%4.,floor(index*.25));
    let flip=fract(variation*vec2f(2.,4.))<vec2f(.5);
    let local=select(pane,1.-pane,flip);
    let inset=min(.49,max(.002,footprint));
    let lod=clamp(log2(max(1.,footprint*256.)),0.,7.);
    let uv=(tile+clamp(local,vec2f(inset),vec2f(1.-inset)))*.25;
    let front=textureSampleLevel(cedar,woodSampler,uv,lod).rgb;
    // Only a missing section can expose the side of the sheet. At close
    // range the back lip darkens one side of the cut as the viewer moves.
    if(index<4. || lod>=3.){return front;}
    let back=local-select(offset,-offset,flip);
    let farUv=(tile+clamp(back,vec2f(inset),vec2f(1.-inset)))*.25;
    let depth=textureSampleLevel(cedar,woodSampler,farUv,lod).r;
    let lip=max(0.,depth-front.r)*(1.-smoothstep(1.,3.,lod));
    return front+vec3f(lip,.06*lip,.94*lip);
}

// Each strip holds three cottage layers in RGB and two freight house
// layers side by side as transmittance in alpha, as in WindowViewBaker.
fn reflectedBranches(p:vec3f,ray:vec3f,face:vec3f,side:vec3f,row:f32,dirt:f32)->f32 {
    let cabin=row>1.5;
    var center=vec2f(-4.25,29.4);
    var span=36.;
    if(cabin){
        center=vec2f(-9.,-7.30);
        span=10.;
    }else if(row>.5){
        center=vec2f(-28.,14.);
        span=15.;
    }
    let outward=max(.04,dot(ray,face));
    let slope=vec2f(dot(ray,side),ray.y)/outward;
    let start=vec2f(dot(p.xz-center,side.xz),p.y);
    let pixel=1./(max(1.,scene.hullState.w)*outward);
    let layers=vec3f(4.2,9.2,21.);
    let strip=select(row,row-2.,cabin);
    let office=!cabin && row>.5;
    // Select as floats to keep integer mix out of the ES 3.00 shader.
    let count=i32(select(2.,3.,cabin));
    let fraction=select(select(.50,.59,office),1.,cabin);
    let offset=select(0.,7.25,office);
    let width=select(512.,1024.,cabin);
    let depth=distance(eyePosition(),p);
    var visibility=1.;
    for(var i=0;i<count;i++){
        let distanceToTree=layers[i+i32(select(0.,1.,office))];
        let extent=fraction*(span+5.*distanceToTree);
        let q=start+distanceToTree*slope;
        let level=clamp(q.y-1.,0.,16.);
        let sampleAt=p.xz+ray.xz*(distanceToTree/outward);
        let sway=.00279*level*level*windPressure(sampleAt,scene.eyeTime.w);
        let local=vec2f(.5+(q.x+offset-sway*dot(WIND_AXIS,side.xz))/extent,(24.-q.y)/26.);
        let radius=.12+max(17.2,width/extent)*(depth+distanceToTree/outward)*pixel;
        let mip=clamp(log2(radius)+.6+1.87*dirt,0.,5.);
        let guard=exp2(mip)*.0023;
        let pad=min(local,1.-local);
        let weight=smoothstep(guard,guard+.05,min(pad.x,pad.y));
        let u=select((f32(i)+local.x)*.5,local.x,cabin);
        let coord=vec2f(u,(strip+local.y)*(448./1152.));
        let coverage=textureSampleLevel(floorMap,floorSampler,coord,mip);
        visibility*=1.-weight*select(1.-coverage.a,coverage[i],cabin);
    }
    return 1.-visibility;
}

fn outsideGlass(p:vec3f,ray:vec3f,n:vec3f,side:vec3f,cabin:bool,id:f32,dirt:f32)->vec3f {
    let winter=scene.vegetation.x;
    let land=mix(vec3f(.083,.117,.09),vec3f(.34,.415,.552),winter)*scene.exterior.rgb;
    let sky=panorama(ray,1.16+dirt*3.8);
    var color=mix(land,sky,smoothstep(-.115,.02,ray.y));
    if(scene.basinBedCenter.w>.5 && ray.y>-.085 && ray.y<.56){
        // The last strip records the basin skyline, path haze and far trees.
        let az=atan2(ray.x,ray.z);
        let uv=vec2f(.5+az*(.9375/6.283185),(896.+256.*clamp((.57-ray.y)/.64,.063,.94))/1152.);
        let hills=textureSampleLevel(floorMap,floorSampler,uv,1.14+2.63*dirt).rgb;
        let cover=max(hills.r,hills.b*scene.surveyHeights.w);
        let path=clamp(hills.g/max(.001,cover),0.,1.);
        let needle=hills.b*scene.surveyHeights.w/max(.001,cover);
        let peak=mix(vec3f(.168,.182,.195),vec3f(.456,.523,.68),winter);
        let canopy=mix(vec3f(.049,.078,.062),vec3f(.202,.239,.343),winter);
        let distant=mix(peak,canopy,needle)*scene.exterior.rgb;
        let scatter=(.115+.63*path)*min(sky,scene.exterior.rgb*1.28);
        let ridge=(.97-.41*path)*distant+scatter;
        let band=smoothstep(-.085,.009,ray.y)*(1.-smoothstep(.512,.56,ray.y));
        color=mix(color,ridge,band*cover);
    }
    if(cabin && id<1.5){
        // The porch ceiling slopes down over the front sash.
        let local=cottageSpace(p);
        let d=cabinVector(ray);
        let t=(4.304-p.y)/max(.001,d.y-.29*d.z);
        let hit=vec2f(local.x,0.)+t*vec2f(d.x,-d.z);
        let roof=1.-smoothstep(-.059,.059,max(abs(hit.x)-3.25,hit.y-1.87));
        let travel=1.57/max(.001,-d.z);
        let post=local.x+d.x*travel;
        let level=p.y+d.y*travel;
        let gaps=abs(vec4f(post)-vec4f(-2.87,-.96,.79,2.88));
        let edge=min(min(gaps.x,gaps.y),min(gaps.z,gaps.w));
        let cover=(1.-smoothstep(.048,.125,edge))*smoothstep(1.56,1.68,level)*(1.-smoothstep(3.83,3.95,level));
        color=mix(color,scene.exterior.rgb*vec3f(.054,.031,.018),max(roof,cover));
    }else if(scene.surveyHeights.w>.5 && (cabin || id<10.5)){
        let row=select(select(0.,1.,id>7.5),select(2.,3.,id<3.5),cabin);
        let cover=reflectedBranches(p,ray,n,side,row,dirt);
        let trees=mix(vec3f(.023,.041,.023),vec3f(.185,.226,.329),winter);
        color=mix(color,trees*scene.exterior.rgb*(1.33-.55*cover),cover);
    }
    if(cabin && id>1.5 && ray.y>0.){
        let distanceToEave=dot(n,ray)*(4.28-p.y)/max(.001,ray.y);
        let along=3.2-cottageSpace(p).y-cabinVector(ray).z*(4.28-p.y)/max(.001,ray.y);
        let roof=1.-smoothstep(-.04,.04,max(distanceToEave-.54,abs(along)-3.78));
        color=mix(color,scene.exterior.rgb*vec3f(.043,.025,.016),roof);
    }
    return color;
}

@fragment fn glassFragment(v:Surface)->@location(0) vec4f {
    let p=v.world;
    let eye=eyePosition();
    let view=normalize(eye-p);
    let cabin=round(v.uvMaterial.z)==94.;
    let pattern=round(v.tint.g*255.);
    let fan=pattern==255.;
    let pane=v.uvMaterial.xy;
    let variation=select(v.tint.b,.5,fan);
    let extent=fwidth(pane);
    let face=normalize(v.normal);
    let tangent=vec3f(face.z,0.,-face.x);
    let st=vec2f(dot(tangent,p),-p.y);
    let span=fwidth(p);
    // One pane may span up to three missing bars. Measure dirt from the
    // edge of the putty in metres, independently of the fracture map.
    let pitch=clamp(vec2f(length(span.xz),span.y)/max(extent,vec2f(.00001)),vec2f(.2),vec2f(2.4));
    let edge=min(pane,1.-pane)*pitch;
    var margin=min(edge.x,edge.y);
    if(fan){
        let r=length(pane);
        let a=atan2(pane.y,pane.x)*(6./3.141593);
        let spoke=r*abs(fract(a+.5)-.5)*.524;
        margin=1.7*min(pane.y,min(1.-r,min(abs(r-.34),select(1.,spoke,r>.34))));
    }
    let offset=variation*vec2f(2.71,1.618);
    let wear=textureSample(irradianceMap,irradianceSampler,st*1.38+offset);
    let run=textureSample(irradianceMap,irradianceSampler,st*vec2f(4.9,.37)+offset).b;
    let uv=st*vec2f(.773,.618)+offset;
    let salt=(textureSample(cedar,woodSampler,uv).a-152./255.)*2.;
    var damage=vec3f(1.,0.,0.);
    if(pattern>0. && !fan){
        let back=vec2f(dot(tangent,view),view.y)*(.004/max(.18,abs(dot(face,view))))/pitch;
        damage=fracturedPane(pattern-1.,variation,pane,max(extent.x,extent.y),back);
    }
    let rim=1.-smoothstep(.012,clamp(.057+.114*(run-.5),.026,.11),margin);
    let sill=select(1.-smoothstep(.016,.138,pane.y*pitch.y),0.,fan);
    let dust=1.-smoothstep(.207,.60,wear.b);
    let drip=1.-smoothstep(.21,.52,run);
    let settled=(.057*dust+.112*drip+.32*rim+.14*sill)*(.58+.97*dust+.39*variation);
    let dry=clamp(settled+(.19+.32*dust+.14*rim)*salt+.079*(1.-wear.a),0.,1.);
    let dirt=dry*select(1.,.57,cabin);
    // Slightly bowed panes. The glass-metal junction holds old sediment.
    let tilt=vec2f(.007*(run-.5)+.014*(variation-.5),.004*(wear.b-.5))+.012*(pane-.5);
    let n=normalize(face+tangent*tilt.x+vec3f(0.,tilt.y,0.));
    let cosine=clamp(abs(dot(n,view)),0.,1.);
    let film=1.-exp(-.49*dirt/max(.41,cosine));
    // Sum internal returns separately for the two polarizations in a 4 mm
    // sheet. Absorption follows the shorter refracted path inside the glass.
    let inside=sqrt(1.-(1.-cosine*cosine)/(1.52*1.52));
    let air=cosine*vec2f(1.,1.52);
    let glass=inside*vec2f(1.52,1.);
    let amplitude=(air-glass)/(air+glass);
    let f=amplitude*amplitude;
    let through=exp(-(.014+.028*variation)/inside);
    let transmit=through*(1.-f)*(1.-f)/(1.-f*f*through*through);
    let bounce=f*(1.+through*transmit);
    let spec=.5*(bounce.x+bounce.y)*(1.-film);
    let absorption=(1.-.5*(transmit.x+transmit.y))*(1.-film)-spec;
    let ray=reflect(-view,n);
    var reflected:vec3f;
    if(dot(view,face)>0.){
        reflected=outsideGlass(p,ray,face,tangent,cabin,round(v.tint.r*255.),dirt);
    }else{
        let room=roomReflection(p-face*.04,ray,.11+.25*dirt);
        // Roll off hot windows in the low resolution room capture.
        reflected=room/(1.+.31*max(room.r,max(room.g,room.b)));
    }
    let sunlightScatter=pow(max(dot(view,-sunlight()),0.),24.);
    let silt=vec3f(.077,.08,.071)*scene.exterior.rgb+scene.sunRadiance.rgb*(.003+.041*sunlightScatter);
    let surface=spec+film+absorption;
    let radiance=reflected*spec+film*silt+absorption*vec3f(.005,.017,.018)*scene.exterior.rgb;

    // The masks are already area-weighted. Combine in linear light before
    // converting to straight alpha so a missing piece writes no light.
    let intact=max(0.,damage.r-damage.g-damage.b);
    let sparkle=.68+.39*variation+.8*(1.-cosine)+.36*sunlightScatter;
    let glint=scene.exterior.rgb*vec3f(.136,.182,.194)*sparkle+.51*reflected;
    let cut=vec3f(.006,.022,.019)*scene.exterior.rgb;
    let alpha=surface*intact+damage.g+damage.b;
    let color=radiance*intact+glint*damage.g+cut*damage.b;
    return vec4f(color/max(.0001,alpha),alpha*(1.-smoothstep(106.,140.,distance(eye,p))));
}
