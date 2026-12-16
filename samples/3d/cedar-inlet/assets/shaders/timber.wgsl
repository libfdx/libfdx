// Four strips per scan, with the fibre direction along U. The gutters stay inside each strip.
const TIMBER_UV_SCALE = vec2f(1., .986 * .125);

fn timberMaterial(code:f32)->f32 {
    if(code>=64. && code<68.){return 0.;}
    if(code>=68. && code<=72.){return 15.;}
    if(code>=96. && code<100.){return 18.;}
    return code;
}

fn roughTimberScan(mat:f32)->bool {
    return mat==0. || mat==1. || mat==15. || mat==18.;
}

fn timberChart(uv:vec2f,mat:f32)->vec2f {
    let lane=floor(uv.y)-4.*floor(uv.y*.25);
    return vec2f(uv.x,select(0.,.5,roughTimberScan(mat))+(.007+lane+.986*fract(uv.y))*.125);
}

fn timberColor(tex:vec3f,mat:f32,tint:vec3f)->vec3f {
    let value=dot(tex,vec3f(.30,.49,.21));
    if(mat==0.){
        let resin=vec3f(1.06,.833,.72)*(.542+.56*tint);
        let silver=vec3f(1.,.934,.88)*(.80+.3*tint);
        let fibres=mix(resin,silver,.64*smoothstep(.3,.64,value));
        return (mix(tex,vec3f(value),.46)*.855+.048)*fibres;
    }
    if(mat==1.){return tint*(.15+.91*value);}
    if(mat==18.){return tint*clamp(.218+1.156*value,.35,1.105);}
    if(mat==10.){return mix(tex,vec3f(value),.55)*(.48+.44*tint);}
    if(mat==15.){return mix(tex,vec3f(value),.18)*tint;}
    return tex*(.64+.48*tint);
}
