// Four strips per scan, with the fibre direction along U. The gutters stay inside each strip.
const TIMBER_UV_SCALE = vec2f(1., .986 * .125);

fn timberMaterial(code:f32)->f32 {
    if(code>=64. && code<68.){return 0.;}
    if(code>=68. && code<=72.){return 15.;}
    return code;
}

fn roughTimberScan(mat:f32)->bool {
    return mat==1. || mat==15. || mat==18.;
}

fn timberChart(uv:vec2f,mat:f32,tint:vec3f)->vec2f {
    var lane=floor(uv.y);
    var along=uv.x;
    // Split shakes have local UVs. Their per-piece tint selects a length of rough timber.
    if(mat==18.){
        let piece=round(tint.g*255.);
        lane+=piece;
        along+=fract(piece*.618034);
    }
    lane-=4.*floor(lane*.25);
    return vec2f(along,select(0.,.5,roughTimberScan(mat))+(.007+lane+.986*fract(uv.y))*.125);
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
    if(mat==15.){return mix(tex,vec3f(value),.18)*tint;}
    return tex*(.64+.48*tint);
}
