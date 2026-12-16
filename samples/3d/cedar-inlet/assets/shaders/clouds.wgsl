struct Weather { eyeTime:vec4f, sun:vec4f, source:vec4f, right:vec4f, up:vec4f, forward:vec4f, controls:vec4f };
@group(0) @binding(0) var<uniform> weather:Weather;
@group(1) @binding(0) var needles:texture_2d<f32>;
@group(1) @binding(1) var leafSampler:sampler;
struct Screen { @builtin(position) clip:vec4f, @location(0) coord:vec2f };
@vertex fn vertexMain(@builtin(vertex_index) id:u32)->Screen {
    var v:Screen;
    let corner=vec2f(f32((id<<1u)&2u),f32(id&2u));
    v.clip=vec4f(corner*2.-1.,0.,1.);
    v.coord=vec2f(corner.x,select(1.-corner.y,corner.y,weather.source.y>0.));
    return v;
}
@fragment fn fragmentMain(s:Screen)->@location(0) vec4f {
    let uv=s.coord;
    if(weather.right.w>.5){
        let tile=uv*CLOUD_TILES;
        let segment=floor(tile.x)+CLOUD_TILES.x*floor(tile.y);
        if(weather.source.z>1.5){
            // Prefix of the depth segments, in front-to-back order. Integer
            // coordinates keep adjacent tiles isolated in both eye charts.
            let size=vec2f(weather.right.w,weather.up.w);
            let pixel=vec2i(fract(tile)*size);
            var bank=vec4f(0.,0.,0.,1.);
            for(var i=0;i<=i32(segment);i++){
                let at=pixel+vec2i(cloudTile(i)*size);
                let part=textureLoad(needles,at,0);
                bank=vec4f(bank.rgb+bank.a*part.rgb,bank.a*part.a);
            }
            return bank;
        }
        let ndc=(fract(tile)-.5)*vec2f(2.,2.*weather.source.y);
        let ray=normalize(weather.forward.xyz+ndc.x*weather.right.xyz+ndc.y*weather.up.xyz);
        let morning=weather.source.x>.25;
        let bank=traceCloud(weather.eyeTime.xyz,ray,segment,weather.eyeTime.w,normalize(weather.sun.xyz),
                morning,weather.source.w,weather.controls.xyz,weather.forward.w>.5);
        // Linear, premultiplied in-scatter keeps filtering consistent across
        // adjacent segments. Reserve headroom for the RGBA8 fallback.
        return vec4f(bank.rgb*.25,bank.a);
    }
    let a=(uv.x-.546-weather.source.x)*6.283185;
    let lat=(1.-uv.y)*1.5707963;let ray=vec3f(sin(a)*cos(lat),sin(lat),-cos(a)*cos(lat));
    let sun=normalize(weather.sun.xyz);let morning=weather.source.x>.25;
    var sky=clearAtmosphere(ray,sun,morning,weather.source.w,weather.eyeTime.y);
    if(weather.source.z<.5){return vec4f(log2(1.+sky)*.25,1.);}
    sky=upperSky(sky,ray,sun,weather.eyeTime.xyz,weather.eyeTime.w,weather.controls.xy,weather.source.w);
    let base=textureSampleLevel(needles,leafSampler,(1.5+uv*256.)/vec2f(2064.,1746.),0.).rgb;
    let cloud=traceCloud(weather.eyeTime.xyz,ray,-1.,weather.eyeTime.w,sun,morning,weather.source.w,weather.controls.xyz,true);
    var transmission=pow(select(base.g,base.b,morning),3.86);
    // The packed fields encode only the two baked sun directions. For a
    // custom sun, integrate a column along its ray when refreshing this map.
    if(weather.controls.z>.5){
        let step=sun*cloudScale(morning)*((cloudTop(morning)-CLOUD_BASE)/(12.*sun.y));
        let start=vec3f(uv.x*6144.,0.,uv.y*6144.);
        let threshold=select(.30,.01,morning)+.32*(1.-weather.controls.x);
        var water=0.;
        for(var i=0;i<12;i++){
            let sample=cloudField(start+step*(f32(i)+.5));
            water+=smoothstep(threshold+.16,threshold+.76,sample.r);
        }
        transmission=exp(-water*length(step)*.006);
    }
    return vec4f(log2(1.+sky*cloud.a+cloud.rgb)*.25,mix(1.,transmission,weather.controls.x));
}
