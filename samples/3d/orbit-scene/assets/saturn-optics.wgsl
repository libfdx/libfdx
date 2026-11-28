// Eye rays and distances use the same world units as the scene meshes.
@group(0) @binding(0) var rings : texture_2d<f32>;
@group(0) @binding(1) var ringSampler : sampler;

struct Input {
    @location(0) clip : vec4f,
    @location(1) ray : vec3f,
    @location(2) eye : vec3f,
    @location(3) poleRadius : vec4f,
    @location(4) sunFlattening : vec4f,
    @location(5) ringEdges : vec3f,
    @location(6) dione : vec4f,
    @location(7) enceladus : vec4f,
    @location(8) mimas : vec4f,
};
struct Varying {
    @builtin(position) position : vec4f,
    @location(0) ray : vec3f,
    @location(1) eye : vec3f,
    @location(2) poleRadius : vec4f,
    @location(3) sunFlattening : vec4f,
    @location(4) ringEdges : vec3f,
    @location(5) dione : vec4f,
    @location(6) enceladus : vec4f,
    @location(7) mimas : vec4f,
};

@vertex fn vertexMain(v : Input) -> Varying {
    var out : Varying;
    out.position = v.clip;
    out.ray = v.ray;
    out.eye = v.eye;
    out.poleRadius = v.poleRadius;
    out.sunFlattening = v.sunFlattening;
    out.ringEdges = v.ringEdges;
    out.dione = v.dione;
    out.enceladus = v.enceladus;
    out.mimas = v.mimas;
    return out;
}

fn stretch(p : vec3f, pole : vec3f, amount : f32) -> vec3f {
    return p + pole * dot(p, pole) * amount;
}

fn ringDensity(u : f32) -> f32 {
    return textureSampleLevel(rings, ringSampler, vec2f(u, 0.5), 0.0).a;
}

fn visibleSun(origin : vec3f, direction : vec3f, radius : f32) -> f32 {
    let ahead = -dot(origin, direction) / dot(direction, direction);
    if (ahead <= 0.0) { return 1.0; }
    let impact = length(origin + ahead * direction) - radius;
    let softness = 0.0015 + ahead * 0.0005;
    return smoothstep(-softness, softness, impact);
}

fn ringLight(v : Varying, u : f32, footprint : f32) -> vec4f {
    let point = v.ray;
    let view = normalize(v.eye - point);
    let sun = v.sunFlattening.xyz;
    let pole = v.poleRadius.xyz;
    let profile = textureSampleLevel(rings, ringSampler, vec2f(u, 0.5), max(0.0, log2(max(1.0, footprint))));
    if (u < 0.0 || u > 1.0 || profile.a < 0.002) { discard; }
    let mu = max(0.018, abs(dot(view, pole)));
    let mu0 = max(0.018, abs(dot(sun, pole)));
    let tau = -log(max(0.008, 1.0 - profile.a));
    let opacity = 1.0 - exp(-tau / mu);
    // Integrate single scattering in a thin slab, using the transmitted solution on the unlit face.
    var scattered = mu0 / (mu + mu0) * (1.0 - exp(-tau * (1.0 / mu + 1.0 / mu0)));
    if (dot(view, pole) * dot(sun, pole) < 0.0) {
        if (abs(mu - mu0) < 0.008) {
            scattered = tau / mu * exp(-tau / mu);
        } else {
            scattered = mu0 / (mu0 - mu) * (exp(-tau / mu0) - exp(-tau / mu));
        }
        scattered += 0.035 * opacity;
    }
    let flattening = 1.0 / v.sunFlattening.w - 1.0;
    var visible = visibleSun(stretch(point, pole, flattening), stretch(sun, pole, flattening), v.poleRadius.w);
    visible *= visibleSun(point - v.dione.xyz, sun, v.dione.w);
    visible *= visibleSun(point - v.enceladus.xyz, sun, v.enceladus.w);
    visible *= visibleSun(point - v.mimas.xyz, sun, v.mimas.w);
    let light = 0.018 + 1.40 * visible * scattered / max(0.002, opacity);
    // In the tenuous outer rings the opacity carries more signal than the individual colour channels.
    let gray = dot(profile.rgb, vec3f(0.2126, 0.7152, 0.0722));
    let ice = mix(vec3f(gray) * vec3f(1.02, 1.0, 0.98), profile.rgb, 0.55 * profile.a);
    return vec4f(pow(max(vec3f(0.0), ice * light), vec3f(1.0 / 2.2)), opacity);
}

@fragment fn fragmentMain(v : Varying) -> @location(0) vec4f {
    let radiusUV = (length(v.ray) - v.ringEdges.x) / (v.ringEdges.y - v.ringEdges.x);
    let footprint = fwidth(radiusUV) * f32(textureDimensions(rings).x);
    if (v.ringEdges.z > 0.5) { return ringLight(v, radiusUV, footprint); }
    let ray = normalize(v.ray);
    let pole = v.poleRadius.xyz;
    let radius = v.poleRadius.w;
    let sun = v.sunFlattening.xyz;
    let flattening = 1.0 / v.sunFlattening.w - 1.0;
    let eye = stretch(v.eye, pole, flattening);
    let dir = stretch(ray, pole, flattening);
    let a = dot(dir, dir);
    let mid = -dot(eye, dir) / a;
    let closest = eye + mid * dir;
    let impact2 = dot(closest, closest);
    let outer = radius * 1.024;
    if (mid < 0.0 || impact2 >= outer * outer) { discard; }

    let halfChord = sqrt(max(0.0, (outer * outer - impact2) / a));
    let entry = mid - halfChord;
    var end = mid + halfChord;
    var shadow = 0.0;
    if (impact2 < radius * radius) {
        end = mid - sqrt(max(0.0, (radius * radius - impact2) / a));
        let surface = v.eye + end * ray;
        let normal = normalize(stretch(eye + end * dir, pole, flattening));
        let incidence = dot(sun, pole);
        if (abs(incidence) > 0.0001) {
            let toPlane = -dot(surface, pole) / incidence;
            if (toPlane > 0.0) {
                let r = length(surface + sun * toPlane);
                let span = v.ringEdges.y - v.ringEdges.x;
                let u = (r - v.ringEdges.x) / span;
                let penumbra = (0.0012 + toPlane * 0.0005) / span;
                let density = 0.25 * (ringDensity(u - penumbra) + 2.0 * ringDensity(u) + ringDensity(u + penumbra));
                let transmission = pow(max(0.001, 1.0 - density), 1.0 / max(0.22, abs(incidence)));
                shadow = (1.0 - transmission) * 0.84 * smoothstep(-0.02, 0.22, dot(normal, sun));
            }
        }
    }

    // Integrate a height-dependent haze along the visible chord, stopping at the cloud deck.
    let stepSize = (end - entry) / 8.0;
    var column = 0.0;
    var sunlight = 0.0;
    for (var i = 0; i < 8; i = i + 1) {
        let p = eye + dir * (entry + (f32(i) + 0.5) * stepSize);
        let height = max(0.0, length(p) / radius - 1.0);
        let amount = exp(-height / 0.0052) * stepSize / radius;
        let normal = normalize(stretch(p, pole, flattening));
        column += amount;
        sunlight += amount * smoothstep(-0.07, 0.36, dot(normal, sun));
    }
    let day = sunlight / max(column, 0.00001);
    let haze = (1.0 - exp(-column * 3.4)) * day * (1.0 - shadow * 0.72);
    let color = mix(vec3f(0.39, 0.54, 0.69), vec3f(0.88, 0.81, 0.64), day * day);
    let opacity = haze + shadow * (1.0 - haze);
    return vec4f((haze * color + shadow * (1.0 - haze) * vec3f(0.02, 0.024, 0.034))
            / max(opacity, 0.0001), opacity);
}
