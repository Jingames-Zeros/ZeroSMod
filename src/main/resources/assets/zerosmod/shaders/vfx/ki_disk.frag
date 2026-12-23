#version 120

// Kienzan disk (ki_disk). Premultiplied output (blend PREMULTIPLIED): rgb is the light it emits, alpha how much of
// what is behind it it covers, so dark ki colours give a dark disk with a lighter edge instead of nothing.
//
//   u_part     0: the body, a flattened sphere (scale [r, thin, r]): a white-hot centre and spiral streaks spinning
//                 outwards; 1: the saw edge, a wider and even thinner flattened sphere of which only the outer ring
//                 is kept, cut into jagged teeth spinning around the body: the teeth have a real thickness that
//                 thins out towards their tips, like a blade, so the disk has no flat line seen side on
//   u_spin     turns per second
//   u_teeth    number of teeth of the saw edge
//   u_inner    radius (0..1 of the edge disc) where the teeth start
//   u_heat     0..1 extra white (a fresh charge, the release)
//   u_seed     pattern offset per disk

varying vec3 v_obj;
varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec2 v_uv;

uniform vec4 u_color;
uniform float u_time;

uniform float u_part;
uniform float u_spin;
uniform float u_teeth;
uniform float u_inner;
uniform float u_heat;
uniform float u_seed;

const float TAU = 6.2831853;

float hash1(float n) {
    return fract(sin(n * 12.9898 + u_seed * 78.233) * 43758.5453);
}

void main() {
    vec3 c = u_color.rgb;
    // A hotter, lighter version of the ki colour and a deeper one for the edges
    vec3 light = mix(c, vec3(1.0), 0.38);
    vec3 deep = mix(c, c * c, 0.7);
    float turn = u_time * u_spin * TAU;
    vec3 emit;
    float cover;
    // Soft volume: a fixed light from above the camera, so both faces are shaded and the edge reads as a solid
    vec3 n = normalize(v_normal);
    vec3 v = normalize(-v_viewPos);
    float shade = 0.72 + 0.28 * abs(dot(n, normalize(vec3(0.25, 0.85, 0.45))));
    float fres = pow(1.0 - abs(dot(n, v)), 2.0);

    if (u_part < 0.5) {
        float r = clamp(length(v_obj.xz), 0.0, 1.0);
        float a = atan(v_obj.z, v_obj.x);
        // Spiral streaks running outwards while it spins
        float streak = sin(a * 3.0 + turn - r * 9.0);
        streak = smoothstep(0.35, 1.0, streak);
        float rings = 0.5 + 0.5 * sin(r * 22.0 - u_time * 14.0);
        float core = 1.0 - smoothstep(0.06, 0.3, r);
        vec3 body = mix(light, c, smoothstep(0.2, 0.8, r));
        body = mix(body, vec3(1.0), clamp(core + u_heat * 0.5, 0.0, 1.0));
        body += light * streak * 0.35 * (1.0 - core) + light * rings * 0.08;
        emit = body * (1.0 + 0.3 * u_heat) * shade + light * fres * 0.3;
        float edgeFade = 1.0 - smoothstep(0.93, 1.0, r);
        emit *= edgeFade;
        cover = (0.62 + 0.25 * core + 0.1 * fres) * edgeFade;
    } else {
        vec2 p = v_obj.xz;
        float r = length(p);
        float a = atan(p.y, p.x) + turn * 1.6;
        float k = a / TAU * u_teeth;
        float id = floor(k);
        float f = fract(k);
        // Sawtooth: each tooth rises steeply and falls back along the spin, with its own length and a flicker
        float tooth = pow(1.0 - f, 1.6) * (0.55 + 0.45 * hash1(mod(id, u_teeth)));
        tooth *= 0.85 + 0.15 * sin(u_time * 40.0 + id * 1.7);
        float tip = mix(u_inner + 0.08, 1.0, tooth);
        if (r > tip || r < u_inner - 0.04) discard;
        float into = smoothstep(u_inner - 0.04, u_inner + 0.06, r);
        float toTip = clamp((r - u_inner) / max(0.01, tip - u_inner), 0.0, 1.0);
        vec3 col = mix(light * 1.15, deep, toTip);
        col = mix(col, vec3(1.0), (1.0 - toTip) * 0.2 + u_heat * 0.15);
        float soft = 1.0 - smoothstep(0.75, 1.0, toTip) * 0.6;
        emit = col * 1.4 * into * soft * shade;
        cover = 0.55 * into * soft;
    }

    float alpha = clamp(u_color.a, 0.0, 1.0);
    if (alpha * cover < 0.004 && dot(emit, emit) * alpha < 0.0001) discard;
    gl_FragColor = vec4(emit * alpha, clamp(cover * alpha, 0.0, 0.9));
}
