package io.github.libfdx.graphics.g3d.lighting;

/**
 * Scene-linear metallic–roughness lighting shared by the standard renderer and custom WGSL passes.
 * The source declares PI, the GGX direct-light function and the split-sum environment function.
 * Pass linear base color and radiance, unit world-space directions, metallic in [0,1] and
 * perceptual roughness in [0.04,1]. Diffuse probe samples contain irradiance divided by pi.
 * For textured fragment normals, call pbrFilteredRoughness in uniform control flow
 * before any discard. Use its result for both GGX and environment mip selection.
 * Texture bindings, visibility, attenuation and output encoding belong to the caller.
 */
public final class PbrLighting {
    public static final String WGSL = """
            const PI : f32 = 3.14159265359;
            // Average the GGX lobe over the pixel's normal variation. A linear
            // slope across a unit pixel has variance slope squared / 12.
            fn pbrFilteredRoughness(n : vec3f, roughness : f32) -> f32 {
                let dx = dpdx(n);
                let dy = dpdy(n);
                let variance = (dot(dx, dx) + dot(dy, dy)) / 12.0;
                let alpha = roughness * roughness;
                return sqrt(sqrt(min(1.0, alpha * alpha + min(2.0 * variance, 0.12))));
            }
            fn distributionGGX(n : vec3f, h : vec3f, roughness : f32) -> f32 {
                let a = roughness * roughness;
                let a2 = a * a;
                let ndh = max(dot(n, h), 0.0);
                let denom = ndh * ndh * (a2 - 1.0) + 1.0;
                return a2 / max(PI * denom * denom, 0.000001);
            }
            fn geometrySchlickGGX(ndv : f32, roughness : f32) -> f32 {
                let r = roughness + 1.0;
                let k = (r * r) / 8.0;
                return ndv / max(ndv * (1.0 - k) + k, 0.000001);
            }
            fn geometrySmith(n : vec3f, v : vec3f, l : vec3f, roughness : f32) -> f32 {
                return geometrySchlickGGX(max(dot(n, v), 0.0), roughness)
                        * geometrySchlickGGX(max(dot(n, l), 0.0), roughness);
            }
            fn fresnelSchlick(cosTheta : f32, f0 : vec3f) -> vec3f {
                return f0 + (vec3f(1.0) - f0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
            }
            fn pbrLightContribution(n : vec3f, v : vec3f, l : vec3f, albedo : vec3f,
                    metallic : f32, roughness : f32, radiance : vec3f) -> vec3f {
                let h = normalize(v + l);
                let f0 = mix(vec3f(0.04), albedo, vec3f(metallic));
                let ndl = max(dot(n, l), 0.0);
                let ndv = max(dot(n, v), 0.0);
                let f = fresnelSchlick(max(dot(h, v), 0.0), f0);
                let d = distributionGGX(n, h, roughness);
                let g = geometrySmith(n, v, l, roughness);
                let specular = (d * g * f) / max(4.0 * ndv * ndl, 0.000001);
                let kd = (vec3f(1.0) - f) * (1.0 - metallic);
                return (kd * albedo / PI + specular) * radiance * ndl;
            }
            fn pbrEnvironmentContribution(ndv : f32, albedo : vec3f, metallic : f32,
                    diffuse : vec3f, specular : vec3f, brdf : vec2f) -> vec3f {
                let f0 = mix(vec3f(0.04), albedo, vec3f(metallic));
                let kd = (vec3f(1.0) - fresnelSchlick(ndv, f0)) * (1.0 - metallic);
                return kd * albedo * diffuse + specular * (f0 * brdf.x + vec3f(brdf.y));
            }
            """;

    private PbrLighting() {
    }

}
