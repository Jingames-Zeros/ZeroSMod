#version 120

// Explosion technique wave (ki_nova): a dense sphere of turbulent ki. Plasma flows over it (domain-warped noise
// rising like heat), bright ridges run through the flow, the rim is a hot fresnel line, and it ends by burning away
// in a dissolve with a glowing edge. Premultiplied output (blend PREMULTIPLIED): rgb is the light it emits, alpha how
// much of what is behind it it covers, so dark ki (black, dark grey) is a dark smoky sphere with a lighter rim rather
// than nothing. It covers most of what is behind it, never all: the caster and the terrain stay faintly visible.
//
//   u_side      0 draws only the far side (inside of the sphere), 1 only the near side
//   u_density   coverage of the body (0..0.9)
//   u_rim       brightness of the fresnel rim
//   u_heat      0..1: white-hot while the wave expands
//   u_dissolve  0 solid .. 1 burnt away
//   u_flowSpeed speed of the plasma
//   u_contact   seam where it cuts into the ground
//   u_inner     what is left of the far side seen from inside (the caster at the centre): 0..1
//   u_seed      per-wave pattern offset

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_inside;
varying float v_clear;
varying float v_radius;

uniform vec4 u_color;
uniform float u_time;

uniform sampler2D u_depthTexture;
uniform vec2 u_screenResolution;
uniform float u_near;
uniform float u_far;
uniform float u_fadeDistance;

uniform float u_side;
uniform float u_density;
uniform float u_rim;
uniform float u_heat;
uniform float u_dissolve;
uniform float u_flowSpeed;
uniform float u_contact;
uniform float u_inner;
uniform float u_seed;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.71, 0.113, 0.419));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i + vec3(0.0, 0.0, 0.0)), hash(i + vec3(1.0, 0.0, 0.0)), f.x),
                   mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
               mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x),
                   mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.5 * noise(p);
    v += 0.25 * noise(p * 2.03 + vec3(1.7, 9.2, 3.1));
    v += 0.125 * noise(p * 4.01 + vec3(8.3, 2.8, 5.6));
    return v / 0.875;
}

float linearDepth(float z) {
    float n = u_near;
    float f = u_far;
    return (n * f) / (f - z * (f - n));
}

void main() {
    bool front = gl_FrontFacing;
    if (u_side < 0.5 && front) discard;
    if (u_side > 0.5 && !front) discard;

    vec3 dir = normalize(v_obj);
    vec3 seed = vec3(u_seed * 17.0, u_seed * 31.0, u_seed * 7.0);

    // Dissolve first: burnt-away fragments cost nothing more
    float dn = fbm(dir * 3.2 + seed * 1.3);
    dn = clamp((dn - 0.22) / 0.56, 0.0, 1.0);
    float th = u_dissolve * 1.12 - 0.06;
    float keep = smoothstep(th, th + 0.05, dn);
    if (keep <= 0.002) discard;
    float burn = u_dissolve > 0.001 ? (1.0 - smoothstep(th + 0.02, th + 0.16, dn)) : 0.0;

    vec3 n = normalize(v_normal);
    if (!front) n = -n;
    vec3 v = normalize(-v_viewPos);
    float ndv = clamp(abs(dot(n, v)), 0.0, 1.0);
    float edge = 1.0 - ndv;
    float fresnel = pow(edge, 2.2);
    float rimLine = pow(edge, 7.0);

    // Turbulent plasma: noise warped by noise, scrolling upwards over the sphere (ki rises like heat). The pattern
    // keeps about the same size in blocks on small and large waves.
    float t = u_time * u_flowSpeed;
    vec3 q = dir * clamp(1.2 + 0.22 * v_radius, 1.6, 3.6) + seed;
    vec3 warp = vec3(noise(q + vec3(0.0, -t * 0.8, 0.0)),
                     noise(q + vec3(5.2, 1.3 - t * 0.6, 2.1)),
                     noise(q + vec3(1.7, 9.2, t * 0.5)));
    float plasma = fbm(q * 1.6 + warp * 2.4 + vec3(0.0, -t * 1.1, 0.0));
    float ridge = 1.0 - abs(plasma * 2.0 - 1.0);
    float ridges = pow(ridge, 7.0);
    float cells = smoothstep(0.35, 0.75, plasma);

    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.03, 0.3, peak);
    // Hot: towards white for bright colours; dark ki keeps its colour but gets a lighter grey rim so it reads
    vec3 hot = mix(col, vec3(1.0), 0.55 * bright);
    vec3 rimCol = mix(vec3(0.42), hot, bright);
    vec3 deep = col * 0.5;

    float heat = clamp(u_heat, 0.0, 1.0);
    vec3 body = mix(deep, col, cells) * (0.55 + 0.6 * ridges) + hot * ridges * (0.35 + 0.4 * bright);
    vec3 emit = body * (0.7 + 0.5 * fresnel)
              + rimCol * (fresnel * 0.8 + rimLine * 1.5) * u_rim
              + hot * heat * (0.6 + 0.6 * fresnel)
              + hot * burn * 2.2;
    float cover = u_density * (0.8 + 0.2 * cells) + fresnel * 0.25 + ridges * 0.06 + burn * 0.15;

    // Far side seen through the near side: dimmer, it is the inside of the shell
    float side = front ? 1.0 : 0.6;
    // From inside only the far side exists: much fainter, the screen stays clear
    float inside = clamp(v_inside, 0.0, 1.0);
    float innerEmit = mix(1.0, u_inner, inside);
    float innerCover = mix(1.0, u_inner * 0.5, inside);
    // Near side right in front of the camera fades out (see the vertex shader)
    float clear = front ? clamp(v_clear, 0.0, 1.0) : 1.0;

    // Soft fade into the scene and a seam where it cuts into the ground
    float contact = 0.0;
    float fade = 1.0;
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        vec2 uv = gl_FragCoord.xy / u_screenResolution;
        float delta = linearDepth(texture2D(u_depthTexture, uv).r) - linearDepth(gl_FragCoord.z);
        fade = smoothstep(0.0, u_fadeDistance * 0.35, delta);
        contact = 1.0 - smoothstep(0.0, u_fadeDistance, max(delta, 0.0));
    }

    float k = keep * side * clear * fade;
    emit *= k * innerEmit;
    cover *= k * innerCover;
    emit += hot * contact * u_contact * keep * clear * innerEmit;
    cover += contact * u_contact * 0.2 * keep * clear * innerCover;

    float a = clamp(u_color.a, 0.0, 1.0);
    gl_FragColor = vec4(emit * a, clamp(cover * a, 0.0, 0.88));
}
