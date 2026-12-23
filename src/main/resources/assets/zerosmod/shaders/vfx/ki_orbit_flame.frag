#version 120

// Detached 3D orbiting anime flame ribbons & orbital speed slashes (ki_orbit_flame):
// Renders sharp, cel-shaded licking flame tongues & razor-sharp dark-orange/crimson slashes whipping around a sphere
// (style 0), or crisp glowing double orbital speed rings (style 1).
// Premultiplied blending (blend PREMULTIPLIED) lets fiery orange-red slashes cut boldly OVER a bright yellow sphere
// without washing out to white, and lets black ki render dark ink-flame blades with silver edges.
//
//   u_depthHalf   -1 draws only behind sphere centre, +1 only in front, 0 both
//   u_isCylinder  0 for RING (outer detached band), 1 for CYLINDER (curved 3D belt)
//   u_style       0 fiery anime flame tongues + dark razor edge, 1 thin glowing orbital speed rings
//   u_arcs        number of flame arcs / comet slashes around the orbit (1..4)
//   u_spin        angular orbit speed (rad/s)
//   u_width       ribbon thickness (0.3..1.0)
//   u_darkEdge    strength of the razor-sharp deep fiery trailing edge (0..1)
//   u_dissolve    0 solid .. 1 dissolved away
//   u_inner       visibility from very close / inside (0..1)
//   u_seed        pattern offset

varying vec3 v_obj;
varying vec2 v_uv;
varying float v_relZ;
varying float v_cap;
varying float v_clear;

uniform vec4 u_color;
uniform float u_time;

uniform float u_depthHalf;
uniform float u_isCylinder;
uniform float u_style;
uniform float u_arcs;
uniform float u_spin;
uniform float u_width;
uniform float u_darkEdge;
uniform float u_dissolve;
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
    if (u_isCylinder > 0.5 && v_cap > 0.5) discard;
    if (u_depthHalf < -0.5 && v_relZ >= 0.0) discard;
    if (u_depthHalf > 0.5 && v_relZ < 0.0) discard;
    if (u_color.a <= 0.003 || u_dissolve >= 0.998) discard;

    // Across-band coordinate w in [0, 1]; for RING keep only outer detached band [0.46..1.0]
    float w;
    if (u_isCylinder > 0.5) {
        w = clamp(v_uv.y, 0.0, 1.0);
    } else {
        w = (v_uv.y - 0.46) / 0.54;
        if (w <= 0.0 || w >= 1.0) discard;
    }

    float ang = atan(v_obj.z, v_obj.x);
    float spun = ang - u_time * u_spin + u_seed * 6.2831853;
    vec2 cs = vec2(cos(spun), sin(spun));
    vec3 nCoord = vec3(cs * 2.6, w * 2.4 + u_seed * 19.0);
    float n1 = noise(nCoord + vec3(0.0, 0.0, -u_time * 2.2));
    float n2 = noise(nCoord * 2.45 + vec3(4.1, 2.7, -u_time * 3.8));
    float fNoise = n1 * 0.62 + n2 * 0.38;

    // Dissolve mask for smooth fade-out
    float dn = clamp((fNoise - 0.18) / 0.64, 0.0, 1.0);
    float th = u_dissolve * 1.12 - 0.06;
    float keep = smoothstep(th, th + 0.07, dn);
    if (keep <= 0.003) discard;

    // Same anime hue-shifted fiery palette as ki_solar_dome
    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.03, 0.28, peak);
    vec3 cNorm = col / max(peak, 0.001);
    float yellow = clamp(min(cNorm.r, cNorm.g) - cNorm.b, 0.0, 1.0);

    vec3 hotCol = mix(vec3(0.90), mix(col, vec3(1.0, 1.0, 0.92), 0.78), bright);
    vec3 midCol = mix(vec3(0.08), col * 1.1, bright);
    vec3 deepNat = pow(max(cNorm, vec3(0.001)), vec3(2.3)) * peak;
    vec3 flameCol = mix(vec3(0.03), mix(deepNat, vec3(1.0, 0.40, 0.02), yellow * 0.92), bright);
    vec3 darkNat = pow(max(cNorm, vec3(0.001)), vec3(4.0)) * peak * 0.75;
    vec3 slashCol = mix(vec3(0.32), mix(darkNat, vec3(0.76, 0.11, 0.01), yellow * 0.95), bright);

    float phase = fract((spun / 6.2831853) * max(1.0, u_arcs));
    vec3 emit;
    float cover;

    if (u_style >= 0.5) {
        // Crisp double glowing orbital speed rings (like the top tilted speed rings in the charge reference)
        float arcEnv = smoothstep(0.06, 0.48, phase) * (1.0 - smoothstep(0.84, 0.99, phase));
        float r1 = 1.0 - smoothstep(0.018, 0.055, abs(w - 0.34 - (n1 - 0.5) * 0.05));
        float r2 = 1.0 - smoothstep(0.012, 0.042, abs(w - 0.66 - (n2 - 0.5) * 0.05));
        float line = max(r1, r2 * 0.85) * arcEnv;
        if (line <= 0.005) discard;
        emit = mix(midCol, hotCol, 0.58 * r1 + 0.35) * line * 1.4;
        cover = line * 0.55;
    } else {
        // Bold jagged anime detached flame tongues + dark razor slash streaks
        float arcEnv = smoothstep(0.04, 0.68, phase) * (1.0 - smoothstep(0.84, 0.985, phase));
        float jitter = (fNoise - 0.5) * 0.44;
        float centerW = 0.50 + jitter * 0.65;
        float halfW = u_width * 0.44 * arcEnv * (0.42 + 0.92 * fNoise);
        float d = abs(w - centerW);
        // Sharp cel-shaded flame body
        float body = 1.0 - smoothstep(halfW * 0.74, halfW + 0.035, d);
        // Inner blazing core streak along the flame spine
        float innerCore = (1.0 - smoothstep(halfW * 0.15, halfW * 0.48 + 0.015, d)) * smoothstep(0.42, 0.85, phase);
        // Razor-sharp dark crimson-orange anime slash line whipping along the edge
        float razorD = abs(w - (0.30 + (n2 - 0.5) * 0.16));
        float razor = (1.0 - smoothstep(0.012, 0.048, razorD)) * smoothstep(0.10, 0.58, phase) * u_darkEdge;

        float total = max(body, razor);
        if (total <= 0.005) discard;

        // Cel-shaded fiery colour gradient: blazing yellow core -> vivid fiery orange body -> deep red-orange blade edge
        vec3 bodyCol = mix(slashCol, flameCol, smoothstep(0.20, 0.62, fNoise));
        bodyCol = mix(bodyCol, mix(midCol, hotCol, 0.45), innerCore * 0.85);
        // Dark razor slash stands out dramatically even over a bright yellow sphere
        vec3 finalCol = mix(bodyCol, slashCol * 0.72, clamp(razor * (1.0 - innerCore * 0.85), 0.0, 1.0));
        float burn = u_dissolve > 0.001 ? (1.0 - smoothstep(th + 0.02, th + 0.16, dn)) : 0.0;
        emit = finalCol * (1.05 + 0.45 * innerCore) + hotCol * burn * 1.6;
        cover = clamp(body * 0.86 + razor * 0.92, 0.0, 0.94);
    }

    float camFade = mix(u_inner, 1.0, clamp(v_clear, 0.0, 1.0));
    float a = clamp(u_color.a, 0.0, 1.0) * keep * camFade;
    gl_FragColor = vec4(emit * a, clamp(cover * a, 0.0, 0.95));
}
