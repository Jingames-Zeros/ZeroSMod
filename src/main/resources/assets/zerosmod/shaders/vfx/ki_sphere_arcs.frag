#version 120

// Crackling electric arcs crawling across a sphere surface (ki_sphere_arcs): up to 3 independent great-circle
// lightning tracks with jagged 3D noise kinks and broken segments that jump to new orientations ~14 times a second.
// Completely seam-free and pole-free. Bright white-hot core with coloured bloom halo (pale silver on dark ki).
//
//   u_count   active lightning tracks (1..3)
//   u_thick   bolt half-width in unit-sphere space (0.01..0.03)
//   u_amount  0..1 fraction of each track currently firing
//   u_inner   visibility of far-side arcs seen from inside (0..1)
//   u_seed    pattern offset

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_inside;
varying float v_clear;

uniform vec4 u_color;
uniform float u_time;

uniform float u_count;
uniform float u_thick;
uniform float u_amount;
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

void main() {
    bool front = gl_FrontFacing;
    float inside = clamp(v_inside, 0.0, 1.0);
    float sideMask = front ? (1.0 - inside) * clamp(v_clear, 0.0, 1.0)
                           : mix(0.32, u_inner, inside);
    if (sideMask <= 0.003 || u_amount <= 0.003 || u_color.a <= 0.003) discard;

    vec3 dir = normalize(v_obj);
    float stepT = floor(u_time * 14.0) + u_seed * 41.0;

    float arcCore = 0.0;
    float arcHalo = 0.0;
    float thick = max(0.005, u_thick);

    for (int k = 0; k < 3; k++) {
        float fk = float(k);
        float on = fk < u_count ? 1.0 : 0.0;
        if (on < 0.5) continue;

        // Pseudo-random tilted great-circle normal for this track & frame step
        float a1 = fract(sin(stepT * 12.9898 + fk * 78.233) * 43758.5453) * 6.2831853;
        float z1 = fract(sin(stepT * 39.346 + fk * 11.135) * 24634.6345) * 2.0 - 1.0;
        float r1 = sqrt(max(0.0, 1.0 - z1 * z1));
        vec3 planeN = vec3(r1 * cos(a1), z1, r1 * sin(a1));

        float h = dot(dir, planeN);
        // Jagged bolt displacement (two noise octaves + sharp kink)
        float nA = noise(dir * 5.2 + vec3(stepT * 2.13, fk * 7.31, 1.7)) - 0.5;
        float nB = noise(dir * 13.5 + vec3(fk * 13.7, stepT * 3.91, 4.3)) - 0.5;
        float jag = nA * 0.24 + nB * 0.095 + sign(nB) * 0.012;
        float d = abs(h - jag);

        // Broken crackling segments so bolts flash intermittently around the sphere
        float segN = noise(dir * 2.6 + vec3(fk * 11.3, stepT * 5.17, fk * 3.7));
        float cut = 1.0 - clamp(u_amount, 0.0, 1.0);
        float seg = smoothstep(cut, cut + 0.14, segN);

        float core = 1.0 - smoothstep(thick * 0.25, thick, d);
        float halo = (1.0 - smoothstep(thick * 0.5, thick * 3.6, d)) * 0.45;
        arcCore = max(arcCore, core * seg);
        arcHalo = max(arcHalo, halo * seg);
    }

    float intensity = max(arcCore, arcHalo);
    if (intensity <= 0.005) discard;

    // Slight silhouette softening so grazing edges don't alias harshly
    vec3 n = normalize(v_normal);
    if (!front) n = -n;
    float ndv = clamp(abs(dot(n, normalize(-v_viewPos))), 0.0, 1.0);
    float edgeSoft = smoothstep(0.0, 0.18, ndv);

    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.03, 0.25, peak);
    vec3 haloCol = mix(vec3(0.45), col, bright);
    vec3 coreCol = mix(vec3(0.88), mix(col, vec3(1.0), 0.78), bright);

    vec3 rgb = mix(haloCol, coreCol, clamp(arcCore / max(intensity, 0.001), 0.0, 1.0));
    gl_FragColor = vec4(rgb, intensity * edgeSoft * sideMask * u_color.a);
}
