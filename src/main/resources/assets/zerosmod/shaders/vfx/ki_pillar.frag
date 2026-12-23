#version 120

// Rising ki light pillar (ki_pillar): volumetric-looking vertical beam with fast upward energy streaks,
// a hot white inner core, soft cylindrical edges (no hard silhouette) and premultiplied output so dark ki
// reads as a dark smoky column with light silver streaks.
//
//   u_speed       upward scroll speed of the energy streaks
//   u_streaks     angular frequency of the vertical ribbons around the column
//   u_core        brightness of the white-hot centre core
//   u_density     body coverage (0..0.8) for premultiplied blending (dark ki)
//   u_bottomFade  fraction of height (0..0.5) faded at the bottom
//   u_topFade     fraction of height (0..0.8) faded at the top
//   u_inner       what is left of the far wall seen from inside the column (0..1)
//   u_seed        pattern offset

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying vec3 v_axisDir;
varying float v_y;
varying float v_cap;
varying float v_inside;
varying float v_clear;

uniform vec4 u_color;
uniform float u_time;

uniform sampler2D u_depthTexture;
uniform vec2 u_screenResolution;
uniform float u_near;
uniform float u_far;
uniform float u_fadeDistance;

uniform float u_speed;
uniform float u_streaks;
uniform float u_core;
uniform float u_density;
uniform float u_bottomFade;
uniform float u_topFade;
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

float linearDepth(float z) {
    float n = u_near;
    float f = u_far;
    return (n * f) / (f - z * (f - n));
}

void main() {
    if (v_cap > 0.5) discard;

    bool front = gl_FrontFacing;
    float inside = clamp(v_inside, 0.0, 1.0);
    float sideMask = front ? (1.0 - inside) * clamp(v_clear, 0.0, 1.0) : inside * u_inner;
    if (sideMask <= 0.003) discard;

    float y = clamp(v_y, 0.0, 1.0);
    float vFade = smoothstep(0.0, max(0.01, u_bottomFade), y)
                * (1.0 - smoothstep(1.0 - max(0.01, u_topFade), 1.0, y));
    if (vFade <= 0.003) discard;

    // Horizontal view angle against the cylinder wall so edges stay soft even looking steeply up
    vec3 n = normalize(v_normal);
    if (!front) n = -n;
    vec3 v = normalize(-v_viewPos);
    vec3 vPerp = v - v_axisDir * dot(v, v_axisDir);
    float vpLen = length(vPerp);
    float ndv = vpLen > 0.001 ? clamp(abs(dot(n, vPerp / vpLen)), 0.0, 1.0) : 0.0;

    float radial = pow(ndv, 1.85);
    float coreMask = pow(ndv, 4.2);
    // From inside, the far wall surrounds the viewer uniformly
    float profile = mix(radial, 0.55, inside);

    // Seam-free upward-rushing energy streaks around the cylinder
    vec2 ring = normalize(v_obj.xz + vec2(1e-5, 0.0));
    float t = u_time * u_speed;
    vec3 p1 = vec3(ring * u_streaks, y * 2.2 - t + u_seed * 17.0);
    vec3 p2 = vec3(ring * u_streaks * 2.15 + vec2(3.7, -2.1), y * 4.8 - t * 1.45 + u_seed * 31.0);
    float n1 = noise(p1);
    float n2 = noise(p2);
    float field = n1 * 0.65 + n2 * 0.35;
    float streaks = pow(smoothstep(0.24, 0.86, field), 1.5);
    float sharp = pow(1.0 - abs(n2 * 2.0 - 1.0), 5.5);

    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.03, 0.28, peak);
    vec3 hot = mix(vec3(0.55), mix(col, vec3(1.0), 0.68), bright);
    vec3 streakCol = mix(vec3(0.45), mix(col, vec3(1.0), 0.32), bright);

    vec3 emit = col * profile * (0.42 + 0.82 * streaks)
              + streakCol * profile * sharp * 0.72
              + hot * coreMask * (1.0 - inside) * u_core * (0.72 + 0.35 * n1);
    float cover = u_density * profile * (0.55 + 0.45 * streaks) + coreMask * (1.0 - inside) * 0.16;

    float fade = 1.0;
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        vec2 uv = gl_FragCoord.xy / u_screenResolution;
        float delta = linearDepth(texture2D(u_depthTexture, uv).r) - linearDepth(gl_FragCoord.z);
        fade = smoothstep(0.0, u_fadeDistance, delta);
    }

    float k = sideMask * vFade * fade;
    float a = clamp(u_color.a, 0.0, 1.0);
    gl_FragColor = vec4(emit * k * a, clamp(cover * k * a, 0.0, 0.82));
}
