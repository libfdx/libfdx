struct Weather { eyeTime:vec4f, sun:vec4f, source:vec4f, right:vec4f, up:vec4f, forward:vec4f };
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
        let size=vec2f(weather.right.w,weather.up.w);
        let pixel=uv*vec2f(cloudChartWidth(size),size.y);
        var screen=pixel/size;
        var slice=CLOUD_DEPTHS;
        if(pixel.x>=size.x){
            let tile=(pixel-vec2f(size.x,0.))/cloudSliceSize(size);
            slice=1.+floor(tile.x)+5.*floor(tile.y);
            if(slice>=CLOUD_DEPTHS){return vec4f(0.,0.,0.,1.);}
            screen=fract(tile);
        }
        let ndc=(screen-.5)*vec2f(2.,2.*weather.source.y);
        let ray=normalize(weather.forward.xyz+ndc.x*weather.right.xyz+ndc.y*weather.up.xyz);
        let morning=weather.source.x>.25;
        var limit=CLOUD_REACH;
        if(slice<CLOUD_DEPTHS){
            // Above the scene's upper angular bound only sky rays reach the cloud.
            // They read the complete integral, which occupies its own full-resolution tile.
            if(ray.y>weather.forward.w){return vec4f(0.,0.,0.,1.);}
            let hit=cloudInterval(weather.eyeTime.y,ray.y,morning);
            limit=hit.x+cloudDepth(hit.y-hit.x,ray.y,slice/CLOUD_DEPTHS);
        }
        let bank=traceCloud(weather.eyeTime.xyz,ray,limit,weather.eyeTime.w,normalize(weather.sun.xyz),morning,weather.source.w);
        return vec4f(log2(1.+bank.rgb)*.25,bank.a);
    }
    let a=(uv.x-.546-weather.source.x)*6.283185;
    let lat=(1.-uv.y)*1.5707963;let ray=vec3f(sin(a)*cos(lat),sin(lat),-cos(a)*cos(lat));
    let sun=normalize(weather.sun.xyz);let morning=weather.source.x>.25;
    let sky=clearAtmosphere(ray,sun,morning,weather.source.w);
    if(weather.source.z<.5){return vec4f(log2(1.+sky)*.25,1.);}
    let base=textureSampleLevel(needles,leafSampler,(1.5+uv*256.)/vec2f(2064.,1746.),0.).rgb;
    let cloud=traceCloud(weather.eyeTime.xyz,ray,CLOUD_REACH,weather.eyeTime.w,sun,morning,weather.source.w);
    return vec4f(log2(1.+sky*cloud.a+cloud.rgb)*.25,pow(select(base.g,base.b,morning),3.86));
}
