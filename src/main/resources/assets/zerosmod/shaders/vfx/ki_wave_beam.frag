#version 120

// Clean anime Kamehameha / energy wave beam body (ki_wave_beam, PREMULTIPLIED blend):
// Active: dynamic pulsing anime silhouette, razor-sharp 3-tone cel-shaded streaming plasma bands,
// incandescent white-hot core and subtle deep anime contrast rim.
// Dissolving (u_dissolve 0..1): pinches and fractures into a staggered chain of glowing round
// energy droplets along the beam axis that burn away one by one.

varying vec2 v_uv;
varying vec3 v_normal;
varying vec3 v_viewDir;
varying vec3 v_localPos;

uniform vec4 u_color;
uniform float u_time;
uniform float u_len;       // beam length in beam-radius units (lenN)
uniform float u_dissolve;  // 0 = active beam, 0..1 = beaded dissolve
uniform float u_speed;     // forward plasma scroll speed
uniform float u_core;      // white-hot core prominence (0..1)
uniform float u_darkEdge;  // deep cel-shaded outer contrast edge (0..1)
uniform float u_flameCoat; // 0 = main sheath/core, 1 = tightly-hugging roaring anime plasma flames
uniform float u_seed;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm2(vec2 p) {
    float v = 0.56 * noise2(p);
    v += 0.30 * noise2(p * 2.13 + vec2(5.2, 1.3));
    v += 0.14 * noise2(p * 4.31 + vec2(1.7, 9.4));
    return v;
}

void main() {
    float d = clamp(u_dissolve, 0.0, 1.0);
    if (d >= 0.995) discard;

    vec3 n = normalize(v_normal);
    vec3 v = normalize(v_viewDir);
    float ndv = clamp(abs(dot(n, v)), 0.0, 1.0);
    float edge = 1.0 - ndv;

    float ang = v_uv.x * 6.2831853;
    float along = v_uv.y * max(u_len, 0.5);
    float t = u_time;

    // Fast-flowing longitudinal anime plasma waves (offset by u_core so sheath & core stream independently)
    float streamSeed = u_seed * 7.0 + u_core * 3.7 + u_flameCoat * 5.3;
    vec2 p1 = vec2(sin(ang) * 1.5 + cos(ang) * 1.5 + streamSeed, along * 0.65 - t * u_speed * 0.46);
    vec2 p2 = vec2(cos(ang * 2.0) * 1.9 - streamSeed * 0.7, along * 1.25 - t * u_speed * 0.74);
    float stream = fbm2(p1) * 0.60 + noise2(p2) * 0.40;

    // Travelling radial surge along the shaft so the outer silhouette roars like anime energy
    float surge = 0.09 * sin(along * 1.95 - t * u_speed * 1.25)
                + 0.05 * sin(along * 4.20 - t * u_speed * 1.90 + sin(ang) * 1.4);
    float activeSilhouette = smoothstep(0.07 + surge * (1.0 - d), 0.34 + surge * (1.0 - d), ndv);

    // Crisp 3-tone anime cel-shaded longitudinal plasma ribbons
    float celMid = smoothstep(0.35, 0.42, stream);
    float celBright = smoothstep(0.60, 0.67, stream);
    float streakLine = smoothstep(0.66, 0.76, noise2(vec2(sin(ang * 3.0) * 2.2 + streamSeed, along * 0.48 - t * u_speed * 0.68)));

    // --- Signature beaded-chain dissolve (or tearing anime flame wisps on flameCoat) ---
    float beadCell = along * 1.18 + u_seed * 9.3;
    float cellId = floor(beadCell);
    float cellF = fract(beadCell) - 0.5;
    float jitter = (hash21(vec2(cellId, u_seed * 13.7)) - 0.5) * 0.22;
    float beadSize = 0.54 + 0.42 * hash21(vec2(cellId + 3.1, u_seed * 7.1));
    float cellDelay = hash21(vec2(cellId + 9.7, u_seed * 4.3)) * 0.22;

    float distZ = (cellF - jitter) * 2.50;
    float distR = edge * 1.50;
    float beadDist = sqrt(distZ * distZ + distR * distR);
    float beadCore = clamp(1.0 - beadDist / max(0.28, beadSize), 0.0, 1.0);
    float beadNoise = noise2(vec2(ang * 1.6, along * 1.2 - t * 2.4));

    float alive;
    float burnEdge;
    float coatMask = 1.0;
    if (u_flameCoat > 0.5) {
        // Tightly-hugging roaring anime plasma flames ripping along the beam surface (zero floating clutter)
        vec2 fp1 = vec2(sin(ang * 2.0 + along * 0.45) * 1.8 + streamSeed, along * 0.85 - t * u_speed * 0.72);
        vec2 fp2 = vec2(cos(ang * 3.0 - along * 0.35) * 2.2, along * 1.65 - t * u_speed * 1.05);
        float flameStream = fbm2(fp1) * 0.62 + noise2(fp2) * 0.38;
        float rimBias = smoothstep(0.18, 0.76, edge) * (1.0 - smoothstep(0.86, 0.99, edge));
        float lick = flameStream + 0.16 * rimBias - 0.08 * sin(along * 2.6 - t * u_speed * 1.5);
        float threshF = mix(0.56, 1.12, pow(d, 0.72));
        alive = smoothstep(threshF - 0.05, threshF + 0.06, lick);
        if (alive <= 0.004) discard;
        burnEdge = smoothstep(threshF + 0.14, threshF - 0.02, lick) * smoothstep(0.05, 0.25, d);
        coatMask = 0.72 + 0.28 * rimBias;
        activeSilhouette = 1.0;
    } else {
        float dissolveField = mix(1.0, clamp(beadCore * 1.38 + beadNoise * 0.18 - 0.12 - cellDelay, 0.0, 1.0), smoothstep(0.0, 0.26, d));
        float thresh = d * 1.06;
        alive = smoothstep(thresh - 0.10, thresh + 0.07, dissolveField);
        if (alive <= 0.004) discard;
        burnEdge = smoothstep(thresh + 0.18, thresh - 0.02, dissolveField) * smoothstep(0.05, 0.24, d);
    }

    // Smooth caps at tail and head so the shaft fuses cleanly into muzzle and head
    float endFade = smoothstep(0.0, 0.03, v_uv.y) * (1.0 - smoothstep(0.96, 1.0, v_uv.y));

    // Colour palette (high-contrast anime cel tones; smoky volumetric dark energy on black ki)
    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.04, 0.28, peak);
    vec3 cNorm = col / max(peak, 0.001);
    vec3 deepCol = mix(vec3(0.016, 0.014, 0.024), pow(max(cNorm, vec3(0.001)), vec3(2.40)) * peak * 0.58, bright);
    vec3 inkCol = mix(vec3(0.008, 0.007, 0.014), deepCol * 0.30, bright);
    vec3 midCol = mix(vec3(0.068, 0.064, 0.088), col * 1.12, bright);
    vec3 hiCol = mix(vec3(0.24, 0.24, 0.30), mix(col * 1.24, vec3(1.0), 0.36), bright);
    vec3 hotCol = mix(vec3(0.96), mix(col, vec3(1.0), 0.91), bright);

    // Softer smoky silhouette feather on dark ki so the beam reads as dark energy instead of a hard black pipe
    float softSil = mix(smoothstep(0.06 + surge * (1.0 - d), 0.52 + surge * (1.0 - d), ndv), activeSilhouette, bright);

    // 3-tone anime cylindrical shading: razor white-hot core -> vivid cel-shaded plasma -> crisp saturated edge
    float coreGrad = pow(ndv, mix(2.5, 1.45, d)) * u_core;
    float rimMask = smoothstep(0.46, 0.82, edge);

    vec3 bodyCol = mix(deepCol, midCol, celMid);
    bodyCol = mix(bodyCol, hiCol, celBright * 0.82);
    bodyCol = mix(bodyCol, inkCol, rimMask * u_darkEdge * (1.0 - d * 0.55));

    // Each dissolving bead glows white-hot at its centre
    float beadHot = (u_flameCoat > 0.5 ? 0.0 : pow(beadCore, 1.9) * smoothstep(0.12, 0.45, d) * 0.94);
    vec3 emit = bodyCol * (0.94 + 0.36 * streakLine)
              + hotCol * (coreGrad * mix(1.18, 1.32, bright)
                          + streakLine * 0.32 * ndv * bright
                          + (burnEdge * 0.82 + beadHot) * mix(0.85, 1.08, bright));

    float fadeAlpha = clamp(u_color.a, 0.0, 1.0) * endFade * alive * softSil * coatMask;
    float cover = clamp((mix(0.74, 0.62, bright) + 0.28 * ndv + 0.16 * rimMask * u_darkEdge * bright) * fadeAlpha, 0.0, 0.94);
    gl_FragColor = vec4(emit * fadeAlpha, cover);
}
