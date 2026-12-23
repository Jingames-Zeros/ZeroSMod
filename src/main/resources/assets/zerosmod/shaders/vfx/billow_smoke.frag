#version 120
#extension GL_OES_standard_derivatives : enable

#ifndef UVFX_GLOW
vec3 uvfx_glowRgb = vec3(0.0);
#define UVFX_GLOW(rgb) uvfx_glowRgb = (rgb)
#endif

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;
varying vec3 v_localPos;
varying vec3 v_lobe;

uniform sampler2D u_depthTexture;
uniform sampler3D u_noise3D;
uniform vec2 u_screenResolution;
uniform float u_near;
uniform float u_far;
uniform float u_fadeDistance;

uniform float u_time;
uniform float u_progress;
uniform vec4 u_color;
uniform vec3 u_hotCoreColor;
uniform vec3 u_rimColor;
uniform float u_bloomMultiplier;

float linearizeDepth(float z, float n, float f) {
    return (n * f) / (f - z * (f - n));
}

// Screen-space derivative anti-aliased cel step: guarantees 1-pixel sharp edges at any distance
float celStep(float threshold, float value) {
    float w = max(fwidth(value) * 0.75, 0.001);
    return smoothstep(threshold - w, threshold + w, value);
}

void main() {
    float progress = clamp(u_progress, 0.0, 1.0);
    float hot = 1.0 - progress;

    vec3 n = normalize(v_normal);
    vec3 toEye = normalize(v_viewDir);
    float facing = max(dot(n, toEye), 0.0);

    // 1. Hardware 3D texture noise sampling (replaces the procedural fbm3D/hash31 loops)
    vec3 smokeUVW = v_localPos * 0.08 + vec3(0.0, -u_time * 0.04, 0.0);
    vec4 nSmoke = texture3D(u_noise3D, smokeUVW);
    float wisp = nSmoke.r * 0.65 + nSmoke.g * 0.35;

    // Wisps & Edge Dissolution
    float edgeFactor = facing / 0.45 + (wisp - 0.5) * 0.8 + (v_lobe.x - 0.5) * 0.35;
    float dissolveBar = 0.15 + 1.8 * progress;
    float alpha = smoothstep(dissolveBar, dissolveBar + 0.55, edgeFactor) * u_color.a;

    if (alpha < 0.015) discard;

    // 2. Cel-shaded lighting with screen-space derivatives (fwidth)
    vec3 keyLight = normalize(vec3(-0.35, 0.85, 0.45));
    float lit = dot(n, keyLight) * 0.5 + 0.5;

    // 3-tone anime palette (highlight, slate midtone, indigo shadow - Arcane / DBS Broly style)
    vec3 bodyCol = (length(u_color.rgb) > 0.01) ? u_color.rgb : vec3(0.48, 0.45, 0.52);
    vec3 litTone = mix(vec3(0.92, 0.90, 0.88), bodyCol, 0.25); // Cream / lit highlight
    vec3 midTone = bodyCol;                                       // Slate midtone
    vec3 indigoTone = vec3(0.24, 0.14, 0.38);                     // Deep indigo / saturated violet shadow

    float midStep = celStep(0.38, lit);
    float highStep = celStep(0.70, lit);

    vec3 col = mix(indigoTone, mix(midTone, litTone, highStep), midStep);

    // Darkened creases between lobes for natural volume separation
    float creaseDarken = 1.0 - 0.22 * (1.0 - smoothstep(0.05, 0.45, v_lobe.x));
    col *= creaseDarken;

    // 3. Blast Backlight: Illumination from explosion core on the inner/back side
    vec3 blastGlow = (length(u_hotCoreColor) > 0.01) ? u_hotCoreColor : vec3(1.0, 0.75, 0.3);
    float backSide = max(-dot(n, keyLight), 0.0);
    vec3 innerLight = blastGlow * backSide * hot * 1.4;

    // Glowing rim backlight along silhouette while hot
    float rim = pow(1.0 - facing, 2.8) * hot * 0.95;
    vec3 rimLight = blastGlow * rim;

    vec3 emissiveLight = (innerLight + rimLight) * (u_bloomMultiplier > 0.1 ? u_bloomMultiplier : 1.8);
    UVFX_GLOW(emissiveLight);

    // 4. Soft Depth Fade against ground
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        vec2 screenUV = gl_FragCoord.xy / u_screenResolution;
        float rawSceneZ = texture2D(u_depthTexture, screenUV).r;
        float sceneZ = linearizeDepth(rawSceneZ, u_near, u_far);
        float fragZ  = linearizeDepth(gl_FragCoord.z, u_near, u_far);

        float deltaZ = sceneZ - fragZ;
        float depthFade = clamp(deltaZ / u_fadeDistance, 0.0, 1.0);
        alpha *= smoothstep(0.0, 1.0, depthFade);
    }

    if (alpha < 0.01) discard;

    // 5. Premultiplied alpha output (volumetric presence instead of flat transparency)
    gl_FragColor = vec4(col * alpha + emissiveLight, alpha);
}
