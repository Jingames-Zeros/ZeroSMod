#version 120
// Procedural particle shapes, fading against surfaces (soft particles) and fog.
// u_sprite: 0 soft, 1 spark, 2 ring, 3 star, 4 smoke, 5 texture, 6 square, 7 shard, 8 flame

varying vec4 v_color;
varying vec2 v_uv;
varying vec4 v_data;
varying float v_viewDepth;
varying float v_fogDist;

uniform int u_sprite;
uniform sampler2D u_texture;
uniform int u_hasTexture;
uniform sampler2D u_depthTexture;
uniform sampler3D u_noise3D;
uniform vec2 u_screenResolution;
uniform vec2 u_projParams;
uniform float u_softDistance;
uniform float u_coreBoost;
uniform float u_time;
uniform int u_fog;

float linearDepth(float d) {
    float ndc = d * 2.0 - 1.0;
    return u_projParams.y / (ndc + u_projParams.x);
}

void main() {
    vec2 q = v_data.xy;           // -1..1 over the quad (y along the trail/velocity)
    float age = v_data.z;
    float seed = v_data.w;
    float d2 = dot(q, q);
    vec3 col = v_color.rgb;
    float a = 0.0;
    float core = 0.0;

    if (u_sprite == 0) {            // soft: gaussian with a hot core
        a = exp(-d2 * 4.0) * (1.0 - smoothstep(0.8, 1.0, sqrt(d2)));
        core = exp(-d2 * 18.0);
    } else if (u_sprite == 1) {     // spark: thin streak, hotter in the middle
        float across = exp(-q.x * q.x * 9.0);
        float along = 1.0 - smoothstep(0.35, 1.0, abs(q.y));
        a = across * along;
        core = exp(-q.x * q.x * 40.0) * (1.0 - smoothstep(0.0, 0.8, abs(q.y)));
    } else if (u_sprite == 2) {     // ring: shock ring
        float r = sqrt(d2);
        a = exp(-pow((r - 0.72) / 0.13, 2.0));
        core = exp(-pow((r - 0.72) / 0.05, 2.0));
    } else if (u_sprite == 3) {     // star: cross of light with a halo
        float rays = max(exp(-abs(q.x) * 16.0) * exp(-q.y * q.y * 1.4),
                         exp(-abs(q.y) * 16.0) * exp(-q.x * q.x * 1.4));
        a = clamp(rays + exp(-d2 * 7.0), 0.0, 1.0);
        core = exp(-d2 * 30.0);
    } else if (u_sprite == 4) {     // smoke: a puff that boils and dissolves with age
        vec3 p = vec3(q * 0.32 + seed * 7.13, age * 0.35 + seed * 3.1 + u_time * 0.05);
        vec4 n = texture3D(u_noise3D, p);
        float body = 1.0 - smoothstep(0.15, 1.0, sqrt(d2));
        float density = body * (0.55 + n.a * 0.9) - age * 0.35;
        a = smoothstep(0.08, 0.6, density);
        float shade = 0.72 + 0.38 * (q.y * 0.5 + 0.5) + (n.r - 0.5) * 0.25;
        col *= shade;
    } else if (u_sprite == 5) {     // texture / flipbook
        vec4 t = texture2D(u_texture, v_uv);
        col *= t.rgb;
        a = t.a;
    } else if (u_sprite == 6) {     // square
        vec2 e = abs(q);
        a = 1.0 - smoothstep(0.86, 1.0, max(e.x, e.y));
    } else if (u_sprite == 7) {     // shard: faceted diamond-shaped splinter
        float m = abs(q.x) * 1.7 + abs(q.y);
        a = 1.0 - smoothstep(0.85, 1.0, m);
        col *= 0.75 + 0.5 * step(0.0, q.x * 0.6 + q.y);
    } else {                        // flame: rising tongue of fire
        vec3 p = vec3(q.x * 0.5 + seed * 5.0, q.y * 0.35 - u_time * 0.8, seed + age);
        float n = texture3D(u_noise3D, p).a - 0.5;
        vec2 fq = vec2(q.x * (1.25 + q.y * 0.45) + n * 0.35, q.y);
        float r = length(fq * vec2(1.0, 0.75) + vec2(0.0, 0.25));
        a = 1.0 - smoothstep(0.45, 0.95, r);
        core = 1.0 - smoothstep(0.0, 0.5, r);
    }

    if (a <= 0.003) discard;

    // Hot core: towards white, like the centre of an ember
    col += vec3(core * u_coreBoost) * (v_color.rgb + 0.35);

    float alpha = a * v_color.a;

    if (u_softDistance > 0.0) {
        float scene = linearDepth(texture2D(u_depthTexture, gl_FragCoord.xy / u_screenResolution).r);
        alpha *= clamp((scene - v_viewDepth) / u_softDistance, 0.0, 1.0);
    }
    if (u_fog == 1 && gl_Fog.end > gl_Fog.start) {
        alpha *= clamp((gl_Fog.end - v_fogDist) * gl_Fog.scale, 0.0, 1.0);
    }
    if (alpha <= 0.002) discard;

    gl_FragColor = vec4(col, alpha);
}
