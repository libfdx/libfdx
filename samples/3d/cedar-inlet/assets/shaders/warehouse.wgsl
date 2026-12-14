// Static, world-space geometry. Keep the rig, foliage and terrain transforms
// out of the three freight house views.
@vertex fn freightVertex(original:WorldVertex)->Surface {
    var v=original;
    var o:Surface;
    o.normal=surfaceNormal(v.packedNormal);
    let code=round(v.paint.a*255.);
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

// The baker stores five local octahedral projections in Blender Z-up order.
fn roomReflection(p:vec3f,ray:vec3f,rough:f32)->vec3f {
    var d:vec3f;
    var column=4.;
    if(p.z<5.){
        let local=cottageSpace(p);
        if(abs(local.x)>3.01 || local.y<0. || local.y>6.36 || p.y>4.52){return vec3f(0.);}
        let center=vec3f(0.,3.2,3.07);
        let hit=roomHit(vec3f(local,p.y)-center,cabinVector(ray).xzy,vec3f(2.99,3.16,1.43));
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
    let row=select(select(0.,1.,scene.sunDirection.w>.25),2.,scene.exterior.w>.5);
    let tile=clamp(.5*uv+.5,vec2f(guard),vec2f(1.-guard));
    let value=textureSampleLevel(specularMap,specularSampler,(vec2f(column,row)+tile)/vec2f(5.,3.),level).rgb;
    return 8.*value*value;
}

// The fluorescent in the pump room and two remaining pendants in the hall.
// Restrict spill to the same bay as the emitter.
fn localBulb(delta:vec3f,n:vec3f,power:f32)->vec3f {
    let r2=max(.002,dot(delta,delta));
    let ndl=max(0.,dot(delta*inverseSqrt(r2),n));
    // The frosted shade is an area source at arm's length.
    let wrap=.13/(1.+r2);
    return vec3f(1.,.637,.323)*(power*(ndl+wrap)/((1.+wrap)*(.072+r2)));
}

fn workshopLamp(p:vec3f,n:vec3f)->vec3f {
    if(p.z<5.){
        let q=cottageSpace(p);
        let edge=min(min(3.09-abs(q.x),min(q.y+.09,6.45-q.y)),4.59-p.y);
        if(edge<=0.){return vec3f(0.);}
        let local=vec3f(q.x,p.y,q.y);
        let ln=cabinVector(n);
        let pendant=vec3f(.538,3.79,4.91)-local;
        let pool=smoothstep(-.05,.63,normalize(pendant).y);
        return smoothstep(0.,.13,edge)*(localBulb(vec3f(2.35,2.59,3.74)-local,ln,.26)
             +localBulb(vec3f(-.741,2.32,4.927)-local,ln,.156)
             +localBulb(vec3f(-.788,3.005,5.809)-local,ln,.393)
             +localBulb(pendant,ln,1.74*(.095+.905*pool)));
    }
    let edge=min(min(p.x+33.69,-4.13-p.x),min(p.z-13.86,44.94-p.z));
    if(edge<=0.){return vec3f(0.);}
    var lamp=vec3f(-17.01,7.30,select(20.6,38.2,p.z>29.4));
    if(p.x < -21.75){
        lamp=select(vec3f(-27.075,5.99,17.718),vec3f(-28.37,5.99,32.),p.z>24.28);
        if(p.z>34.51){lamp=vec3f(-26.41,5.99,41.29);}
    }
    let delta=lamp-p;
    let d2=max(.085,dot(delta,delta));
    let l=delta*inverseSqrt(d2);
    let beam=smoothstep(.05,.94,l.y)*(1.-smoothstep(2.15,3.6,abs(delta.z)));
    let fill=.048*(1.-smoothstep(3.5,7.,abs(delta.z)))*(.7+.3*n.y);
    var result=vec3f(1.,.62,.34)*(beam*max(0.,dot(n,l))*3.5/(1.+d2)+fill);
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

fn fittingReflection(p:vec3f,ray:vec3f,rough:f32)->vec3f {
    var intensity=0.;
    if(p.z<5.){
        let q=cottageSpace(p);
        let eye=vec3f(q.x,p.y,q.y);
        let r=cabinVector(ray);
        intensity=bulbReflection(vec3f(.538,3.79,4.91)-eye,r,rough,.16);
        if(q.y>4.){
            intensity+=bulbReflection(vec3f(-.788,3.005,5.809)-eye,r,rough,.149);
        }else{
            intensity+=bulbReflection(vec3f(2.35,2.59,3.74)-eye,r,rough,.083);
        }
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

fn freightLight(v:Surface,view:vec3f)->vec3f {
    let mat=round(v.uvMaterial.z);
    let face=normalize(v.normal);
    let normal=select(-face,face,dot(face,view)>=0.);
    let p=v.world;
    let axis=abs(face);
    var st=p.xz;
    if(axis.x>axis.y && axis.x>axis.z){st=vec2f(p.z,-p.y);}
    else if(axis.z>axis.y){st=vec2f(p.x,-p.y);}
    let brick=mat==56.;
    let cabin=p.z<5.;
    let hull=mat==75.;
    let door=mat==90. || mat==92.;
    let local=cottageSpace(p);
    let ceramic=cabin && local.y>6.15 && local.y<6.22 && local.x> -1.04 && local.x<2.78
        && p.y>2.767 && p.y<3.374 && (mat==60. || mat==76.);
    let wood=(mat==50. || mat==60. || mat==61. || hull || door || mat==84.) && !ceramic;
    let fitting=mat>=78. && mat<=88.;
    let receiver=mat==89.;
    let steel=mat==51. || receiver;
    let deck=mat==53.;
    let painted=mat==57. || mat==58.;
    if(cabin){
        let q=local;
        st=select(vec2f(select(q.x,q.y,axis.z>axis.x),-p.y),q,axis.y>.7);
        if(door || mat==91.){
            let d=p.xz-scene.doorPose.xy;
            let r=scene.doorPose.z*d+scene.doorPose.w*vec2f(-d.y,d.x);
            st=vec2f(dot(r,vec2f(.248175,-.968715)),-p.y);
        }
    }
    if(hull){st=vec2f(p.z,-p.y);}
    if(mat==61. || mat==90.){st=st.yx;}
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
    let tile=vec2f(select(1.,0.,wood || brick),select(1.,0.,wood || steel || drum || mat==62.));
    let scale=select(select(select(select(.37,.76,steel),.47,brick),1.,drum),2.67,fitting);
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
    let chart=geoUv(uv,tile);
    var color:vec3f;
    var data:vec3f;
    // Binding 6 holds a repeating half-metre finish tile in the freight pass.
    // Blend gradients in world space around turned spouts, rims and knobs.
    // Only the detailed fittings need all three planes. Their two UV channels
    // remain available for the baked visibility of sky and practical lights.
    var scar=0.;
    var abrasion=vec3f(0.);
    var dirt=.5;
    var lime=vec3f(.64);
    let turned=fitting && !wood && mat!=85.;
    if(turned){
        let q=p*1.91;
        let x=textureSampleGrad(geology,stoneSampler,q.zy,px.zy*1.91,py.zy*1.91);
        let y=textureSampleGrad(geology,stoneSampler,q.xz,px.xz*1.91,py.xz*1.91);
        let z=textureSampleGrad(geology,stoneSampler,q.xy,px.xy*1.91,py.xy*1.91);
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
        // Read the four real timber strips along each board's grain. The tint
        // offsets individual cuts without moving the chart when the eye moves.
        let cut=round(v.tint.rg*255.);
        let plank=st*vec2f(.34,2.15)+vec2f(fract(cut.x*.618034),cut.y);
        let strip=timberChart(plank,15.,v.tint);
        let scaleUV=vec2f(.34,2.15)*TIMBER_UV_SCALE/scale;
        color=textureSampleGrad(floorMap,floorSampler,strip,dx*scaleUV,dy*scaleUV).rgb;
        data=textureSampleGrad(needles,leafSampler,strip,dx*scaleUV,dy*scaleUV).rgb;
    }else{
        color=textureSampleGrad(cedar,woodSampler,chart,dx*.496,dy*.496).rgb;
        data=textureSampleGrad(detail,detailSampler,chart,dx*.496,dy*.496).rgb;
    }
    if(!turned){
        let frequency=select(select(.49,.4,receiver),1.68,fitting || ceramic);
        let wear=textureSampleGrad(geology,stoneSampler,st*frequency,dx*(frequency/scale),dy*(frequency/scale));
        dirt=wear.b;
        scar=1.-wear.a;
        lime=textureSampleGrad(irradianceMap,irradianceSampler,st*.268,dx*.268/scale,dy*.268/scale).rgb;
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
            tint=mix(tint,vec3f(dot(tint,vec3f(.32,.5,.18))),.28)*clamp(2.27*fibre-.05,vec3f(.15),vec3f(1.26));
            let silver=smoothstep(.42,.67,grain+.24*(dirt-.47));
            tint=mix(tint,vec3f(.45,.41,.36),.29*silver);
            rough=.56+.37*data.b;
            let scuff=smoothstep(.59,.86,dirt+.82*scar);
            let soak=(1.-smoothstep(.15,.34,dirt+.04*chalk))*(.31+.69*axis.y);
            tint=mix(tint,vec3f(.64,.536,.39),.25*scuff);
            tint*=1.-.29*soak;
            rough=clamp(rough+.15*scuff-.21*soak,.44,.94);
            strength=.70;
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
        let f=abs(fract((vec2f(local.x,p.y)-vec2f(-.951,2.845))/vec2f(.157,.15)+.5)-.5);
        let lip=smoothstep(.42,.49,max(f.x,f.y));
        tint=mix(vec3f(.716,.75,.707),vec3f(.61,.652,.589),select(.2,.7,mat==60.));
        let scaleMark=smoothstep(.54,.83,dirt+.28*lip+.19*scar);
        tint*=.91+.122*chalk-.31*lip;
        tint*=mix(vec3f(1.),vec3f(.82,.73,.56),scaleMark);
        strength=.106+.28*lip;
        rough=.27+.26*lip+.29*scaleMark;
    }else if(mat==76. || mat==91.){
        metal=select(.19,.74,tint.r>tint.g);
        rough=.28+.16*dirt;
        strength=.058;
        tint*=.91+.20*chalk;
    }else if(fitting){
        // Dirt collects in joints and the concave parts of the casting.
        // Deep scratches cut through lacquer but only haze polished metal.
        let shelter=1.-v.uvMaterial.x;
        let age=smoothstep(.29,.84,dirt+.24*shelter+.34*scar);
        let tarnish=smoothstep(.63,.88,dirt+.21*shelter+.54*scar);
        let cut=smoothstep(.12,.49,scar);
        tint*=1.012-.124*age;
        strength=.18;
        rough=.23+.21*age;
        if(mat==78.){
            tint*=mix(vec3f(1.),vec3f(.73,.61,.45),tarnish*.67+.18*shelter);
            tint*=1.-.22*cut;
            rough+=.18*cut;
        }else if(mat==79. || mat==80.){
            let brass=mat==79.;
            metal=.94-.57*tarnish;
            rough=select(.125,.185,brass)+.26*age+.14*tarnish;
            let oxide=select(vec3f(.385,.33,.26),vec3f(.156,.293,.229),brass);
            tint=mix(tint,oxide,.76*tarnish);
            strength=.27;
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
        }else if(mat==86.){
            rough=.095+.17*age;
            strength=.093;
            tint*=.86;
        }else{
            tint*=.91+.26*dirt;
            strength=.69;
            rough=.47+.29*age;
        }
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
        let seam=abs(fract((st+vec2f(13.,-14.))/4.4+.5)-.5)*4.4;
        let joint=1.-smoothstep(.005,.011+max(length(px),length(py)),min(seam.x,seam.y));
        let pooling=.47*valueNoise(st*.29)+.31*valueNoise(st*.94)+.22*(1.-dirt);
        let grime=clamp(chalk*.62+dirt*.38,0.,1.);
        let grit=textureSampleGrad(cedar,woodSampler,geoUv(st*.97,vec2f(0.)),px.xz*.48,py.xz*.48).rgb;
        let aggregate=dot(grit,vec3f(.31,.56,.13));
        let rut=abs(abs(st.x+13.+.15*sin(.52*st.y))-.717);
        let tracks=(1.-smoothstep(.06,.148,rut))*smoothstep(.22,.68,grime+.42*aggregate);
        let seep=pooling+.24*(.51-grain)+.12*(.52-grime)+.26*(.5-aggregate);
        let oil=smoothstep(.56,.73,seep);
        wet=smoothstep(.801,.911,seep)*(1.-joint);
        tint=mix(color*vec3f(.97,1.02,1.07),lime,.062+.08*grime);
        tint*=clamp(.48+1.03*grit,vec3f(.52),vec3f(1.31))*(.8+.37*chalk);
        tint*=mix(vec3f(1.),vec3f(.54,.49,.406),oil)*(1.-.245*tracks);
        // Twin ochre clearance lines ground the rails. Interrupt the
        // coating across chips, wet patches, slab joints and doorways.
        let rail=abs(abs(p.x+13.)-2.06);
        let footprint=max(length(px),length(py));
        let stripe=1.-smoothstep(.036,.046+min(.035,footprint),rail);
        let paint=stripe*smoothstep(.39,.57,grime+grain*.49-.22)
                  *smoothstep(14.2,15.1,p.z)*(1.-smoothstep(43.7,44.54,p.z));
        tint=mix(tint,vec3f(.84,.61,.19),.78*paint);
        let spall=smoothstep(.56,.84,dirt+scar*.57);
        tint*=(1.-.68*joint)*(1.-.27*wet)*(1.-.33*spall);
        rough=mix(.77+.19*data.b,.46+.15*data.b,wet);
        strength=1.04-.59*wet;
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
    let n=normalize(bump(normal,px,py,dx,dy,slope)-abrasion*strength);
    rough=pbrFilteredRoughness(n,rough);
    if(mat==54.){
        // Opal glass reads as a diffuse globe with a luminous centre.
        if(cabin && distance(vec3f(local,p.y),vec3f(-.788,5.809,3.005))<.16){
            return linear(v.tint)*(.87+2.4*max(0.,dot(normal,view)));
        }
        return 7.*linear(v.tint);
    }
    let albedo=linear(min(tint,vec3f(.96)));
    var irradiance:vec3f;
    var occlusion=1.;
    // Small stepped edges around spalled limewash have narrow, independent
    // charts. Use one continuous volume across the wall and its chipped lip.
    let renderCoat=plaster && p.x< -33.30 && p.x> -33.38 && axis.x>.99;
    if(drum || hull || mat>=76. || renderCoat){
        // Sample the volume continuously around small bevels and turned parts.
        irradiance=freightVolume(p+normal*select(.42,.16,cabin))*(.64+.36*max(0.,normal.y));
        occlusion=.45+.55*smoothstep(.015,.28,p.y-select(1.9,1.64,cabin));
        if(fitting){
            let sky=v.uvMaterial.x;
            occlusion=.088+.912*sky*(.37+.63*sky);
        }
    }else{
        let chartLight=textureSampleLevel(stoneColor,rockSampler,v.uvMaterial.xy,0.);
        irradiance=4.*chartLight.rgb*chartLight.rgb;
        occlusion=chartLight.a;
    }
    let vault=p.x < -33.71 && p.x > -41.35 && p.z>14.25 && p.z<24.04 && p.y<5.89;
    if(!vault){
        let reach=select(.46,.18,cabin);
        irradiance+=solarBounce(p+normal*reach);
    }
    let ambient=min(dot(irradiance,vec3f(.27,.59,.14))*2.4,1.);
    let ndv=clamp(dot(n,view),0.,1.);
    var spec=roomReflection(p,reflect(-view,n),rough)*mix(.57,1.,max(metal,wet));
    if(wet>.01 && scene.weather.z>0. && normal.y>.9){
        let clip=scene.viewProjection*vec4f(p,1.);
        let uv=nativeUv(clip.xy/clip.w)+slope*.044;
        let fade=smoothstep(0.,.035,min(min(uv.x,uv.y),min(1.-uv.x,1.-uv.y)));
        let projected=textureSampleLevel(basin,basinSampler,uv,0.);
        let radiance=projected.rgb+spec*(1.-projected.a);
        spec=mix(spec,radiance,wet*fade*scene.weather.z);
    }
    if(deck){spec*=.036+.23*wet;}
    if(fitting && rough<.71){
        spec*=.87+1.07*metal;
        spec+=fittingReflection(p,reflect(-view,n),rough)*(.067+.93*v.uvMaterial.y)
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
    if(deck && normal.y>.9){
        let local=vec2f(-3.-p.x,p.z-13.4)/vec2f(40.,32.);
        let visibility=textureSampleLevel(reflection,lakeSampler,local,0.).rg;
        occlusion=.08+.92*visibility.x*visibility.x;
        lamp=visibility.y;
    }
    var result=direct+indirectLight*occlusion;
    // Scratches and oily steel pick up the warm work lights.
    let fixture=workshopLamp(p,n);
    if(fitting){
        // Local lamps contribute diffuse light only to the dielectric
        // component. The polished part already reflects the bulb above.
        let visibility=.079+.921*v.uvMaterial.y;
        result+=fixture*visibility*mix(occlusion,1.,.28)*(albedo*(1.-metal)+.024*metal)*.862;
    }else{
        result+=fixture*lamp*occlusion*(albedo+metal*.16);
    }
    result+=albedo*scene.illumination.w*ambient;
    if(scene.torch.w>.5){
        result+=flashlight(p,n,view,albedo,metal,rough)*beamVisibility(p,normal);
    }
    return result;
}

// Clip the ray to the rail hall, then integrate only as far as the actual
// opaque surface. An outdoor volume cell spans several window mullions.
fn hallAir(eye:vec3f,end:vec3f,color:vec3f,pixel:vec2f)->vec3f {
    let len=distance(eye,end);
    if(scene.passInfo.x>.5){return aerial(color,end);}
    if(scene.debugLight.w<.5 || scene.debugLight.z<.5 || scene.exterior.w>.5){return color;}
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
    if(extent<.05 || outdoors>=1.){return base;}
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
    return mix(base,scatter+bounce*.52,(1.-outdoors)*(1.-exp(-extent*.00255)));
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
    if(mat>=73.){
        ambient=freightVolume(v.world+n*.42);
    }else{
        let chart=textureSampleLevel(stoneColor,rockSampler,v.uvMaterial.xy,0.);
        ambient=4.*chart.rgb*chart.rgb*chart.a;
    }
    ambient*=scene.atmosphere.y;
    let sun=scene.sunRadiance.rgb*(.31831*max(0.,dot(n,sunlight()))*glassShadow(v.world,n)*cloudLight(v.world));
    return vec4f(linear(v.tint)*(ambient+sun+workshopLamp(v.world,n)),1.);
}

// A negative half-float alpha identifies an opaque contact surface and
// transports its eye distance through the existing relief resolve. Opposing
// taps cancel the gradient of a flat wall. Reject unrelated depth layers.
@fragment fn contactFragment(v:ReliefPixel)->@location(0) vec4f {
    let size=vec2f(textureDimensions(cedar,0));
    let center=textureSampleLevel(cedar,woodSampler,v.uv,0.);
    let z=-center.a;
    if(z<=0. || z>22.){return vec4f(center.rgb,1.);}
    let radius=clamp(.086*scene.hullState.w/z,2.,24.);
    var horizon=0.;
    var axis=vec2f(.98,.20);
    for(var i=0;i<4;i++){
        let span=radius*select(.39,1.,(i&1)==0);
        let delta=axis*span/size;
        let a=z+textureSampleLevel(cedar,woodSampler,v.uv+delta,0.).a;
        let b=z+textureSampleLevel(cedar,woodSampler,v.uv-delta,0.).a;
        let extent=span*z/max(1.,scene.hullState.w);
        let slope=vec2f(a,b)/max(.006,extent);
        let weight=1.-smoothstep(vec2f(.12),vec2f(.41),abs(vec2f(a,b)));
        let pair=clamp(slope,vec2f(-1.),vec2f(1.))*weight;
        horizon+=max(0.,pair.x+pair.y-.14);
        axis=vec2f(axis.x-axis.y,axis.x+axis.y)*.707107;
    }
    let occlusion=clamp(.113*horizon,0.,.42)*(1.-smoothstep(12.,22.,z));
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
    let edge=min(pane,1.-pane);
    var margin=min(edge.x,edge.y);
    if(fan){
        let r=length(pane);
        let a=atan2(pane.y,pane.x)*(6./3.141593);
        let spoke=r*abs(fract(a+.5)-.5)*.524;
        margin=min(pane.y,min(1.-r,min(abs(r-.34),select(1.,spoke,r>.34))));
    }
    let face=normalize(v.normal);
    let tangent=vec3f(face.z,0.,-face.x);
    let st=vec2f(dot(tangent,p),-p.y);
    let wear=textureSample(irradianceMap,irradianceSampler,st*1.38);
    let run=textureSample(irradianceMap,irradianceSampler,st*vec2f(4.9,.37)).b;
    let span=fwidth(p);
    var damage=vec3f(1.,0.,0.);
    if(pattern>0. && !fan){
        // Project 4 mm of thickness into UVs, accounting for wider panes.
        let density=extent/max(vec2f(length(span.xz),span.y),vec2f(.00001));
        let offset=vec2f(dot(tangent,view),view.y)*density*(.004/max(.18,abs(dot(face,view))));
        damage=fracturedPane(pattern-1.,variation,pane,max(extent.x,extent.y),offset);
    }
    // Dry mineral streaks, grit along the putty and more sediment at the sill.
    let rim=1.-smoothstep(.012,clamp(.103+.24*(run-.5),.038,.17),margin);
    let sill=select(1.-smoothstep(.01,.15,pane.y),0.,fan);
    let dust=1.-smoothstep(.21,.56,wear.b);
    let drip=1.-smoothstep(.2,.46,run);
    let deposits=.088*dust+.14*drip+.34*rim+.15*sill;
    let dirt=clamp(deposits*(.61+.84*dust+.32*variation)+.29*(1.-wear.a),0.,1.);
    let film=dirt*select(.49,.30,cabin);
    // Sum both air / glass interfaces of a thin sheet. Keep the clear area
    // transmissive even when the camera is exposed for the darker room.
    let n=normalize(face+tangent*(.006*(run-.5)+.012*(variation-.5))
                        +vec3f(0.,.006*(wear.b-.5),0.));
    let cosine=clamp(abs(dot(n,view)),0.,1.);
    let fresnel=.04+.96*pow(1.-cosine,5.);
    let spec=(2.*fresnel/(1.+fresnel))*(1.-film);
    let ray=reflect(-view,n);
    var reflected:vec3f;
    if(dot(view,face)>0.){
        let land=vec3f(.083,.117,.09)*scene.exterior.rgb;
        reflected=mix(land,panorama(ray,1.16+dirt*3.8),smoothstep(-.18,.12,ray.y));
    }else{
        let room=roomReflection(p-face*.04,ray,.11+.25*dirt);
        // Roll off hot windows in the low resolution room capture.
        reflected=room/(1.+.31*max(room.r,max(room.g,room.b)));
    }
    let sunlightScatter=pow(max(dot(view,-sunlight()),0.),24.);
    let silt=vec3f(.077,.08,.071)*scene.exterior.rgb+scene.sunRadiance.rgb*(.003+.041*sunlightScatter);
    let absorption=(.028+.03*variation)*(1.-spec-film);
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
