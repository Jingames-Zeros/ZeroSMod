#version 120

// Sparking! Zero style blazing anime muzzle flame flare & spearhead (ki_wave_flare, PREMULTIPLIED):
// Active (Image 1): roaring white-hot hand core surrounded by jagged cel-shaded cyan/ki flame petals.
// Dissolve (Image 2): swirling cutouts carve through the flare so detached jagged anime flame wisps
// curl off the caster's hands and evaporate cleanly.

varying vec3 v_obj;
varying vec2 v_uv;
varying vec3 v_normal;
varying vec3 v_viewDir;
varying float v_disp;

uniform vec4 u_color;
uniform float u_time;
uniform float u_speed;
uniform float u_core;      // white-hot centre intensity (0..1)
uniform float u_petals;    // jagged flame petal edge breakup (0..1)
uniform float u_dissolve;  // 0..1 curling flame wisp erosion
uniform float u_isDome;    // 1 = open DOME flare (soften open rim), 0 = closed SPHERE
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
    float d = clamp(u_dissolve, 0.0, 1.0);
    if (d >= 0.995) discard;

    vec3 dir = normalize(v_obj + vec3(0.0001));
    float ndv = clamp(abs(dot(normalize(v_normal), normalize(v_viewDir))), 0.0, 1.0);
    float edge = 1.0 - ndv;
    float t = u_time * u_speed;

    // Turbulent cel-shaded anime flame field flowing along the dome/spearhead axis
    vec3 q = dir * 4.0 + vec3(u_seed * 11.0, -t * 1.85, u_seed * 5.0);
    float n1 = noise(q);
    float n2 = noise(q * 2.35 + vec3(2.9, -t * 2.7, 4.1));
    float flame = n1 * 0.60 + n2 * 0.40;

    // Sharp directional spiky anime flame tongues around the open dome rim
    float ang = atan(dir.z, dir.x);
    float tongueWave = 0.5 + 0.30 * sin(ang * 6.0 + n1 * 3.8 - t * 2.4)
                           + 0.20 * sin(ang * 11.0 - n2 * 4.2 + t * 3.3);
    float domeEdge = v_uv.y + (tongueWave - 0.50) * 0.62 * u_petals + (flame - 0.50) * 0.32;
    float domeFade = u_isDome > 0.5 ? smoothstep(0.08, 0.26, domeEdge) : 1.0;

    // Crisp cel-shaded flame cutout (steeper step = sharper Dragon Ball fire silhouettes)
    float petalCut = smoothstep(0.24 * u_petals, 0.24 * u_petals + 0.11, flame * 0.72 + tongueWave * 0.28 + ndv * (1.0 - 0.62 * u_petals));

    // Dissolve: carve dramatic swirling holes so detached spiky cel-shaded anime flame wisps curl away!
    float wispField = flame * 0.68 + tongueWave * 0.28 + 0.18 * v_disp + 0.12 * (1.0 - u_petals);
    float thresh = d * 1.08;
    float alive = smoothstep(thresh - 0.08, thresh + 0.06, wispField);
    float mask = domeFade * petalCut * alive;
    if (mask <= 0.008) discard;

    // Colour palette (bold cel-shaded anime fire; smoky volumetric dark energy on black ki)
    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.04, 0.28, peak);
    vec3 cNorm = col / max(peak, 0.001);
    vec3 deepCol = mix(vec3(0.015, 0.013, 0.022), pow(max(cNorm, vec3(0.001)), vec3(2.35)) * peak * 0.58, bright);
    vec3 vividCol = mix(vec3(0.068, 0.064, 0.088), col * 1.24, bright);
    vec3 hiCol = mix(vec3(0.24, 0.24, 0.30), mix(col * 1.32, vec3(1.0), 0.36), bright);
    vec3 hotCol = mix(vec3(0.96), mix(col, vec3(1.0), 0.92), bright);

    // 4-band anime fire cel shading: deep saturated tip outline -> electric ki -> bright crest -> white-hot heart
    float celMid = smoothstep(0.35, 0.41, flame + 0.22 * ndv);
    float celHi = smoothstep(0.58, 0.65, flame * 0.70 + tongueWave * 0.30 + 0.15 * ndv);
    float celHot = smoothstep(0.64, 0.71, flame * 0.48 + ndv * 0.80) * u_core * (1.0 - d * 0.55);
    float burnEdge = smoothstep(thresh + 0.16, thresh - 0.02, wispField) * smoothstep(0.08, 0.28, d);

    vec3 finalCol = mix(deepCol, vividCol, celMid);
    finalCol = mix(finalCol, hiCol, celHi * 0.72);
    finalCol = mix(finalCol, hotCol, clamp(celHot + burnEdge * 0.78, 0.0, 1.0));

    float softRim = mix(smoothstep(0.04, 0.36, ndv + (flame - 0.5) * 0.22), 1.0, bright);
    float a = clamp(u_color.a, 0.0, 1.0) * mask * softRim;
    float cover = clamp(a * (mix(0.76, 0.76, bright) + 0.18 * celMid), 0.0, 0.94);
    gl_FragColor = vec4(finalCol * a, cover);
}
