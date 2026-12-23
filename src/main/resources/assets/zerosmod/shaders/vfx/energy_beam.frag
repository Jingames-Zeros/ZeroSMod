#version 120
#extension GL_OES_standard_derivatives : enable

#ifndef UVFX_GLOW
vec3 uvfx_glowRgb = vec3(0.0);
#define UVFX_GLOW(rgb) uvfx_glowRgb = (rgb)
#endif

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;

uniform sampler2D u_depthTexture;
uniform sampler3D u_noise3D;
uniform vec2 u_screenResolution;
uniform float u_near;
uniform float u_far;
uniform float u_fadeDistance;

uniform float u_time;
uniform float u_progress;
uniform vec4 u_color;

float linearizeDepth(float z, float n, float f) {
    return (n * f) / (f - z * (f - n));
}

// Screen-space derivative anti-aliased cel step: guarantees 1-pixel sharp edges at any distance
float celStep(float threshold, float value) {
    float w = max(fwidth(value) * 0.75, 0.001);
    return smoothstep(threshold - w, threshold + w, value);
}

void main() {
    vec2 uv = v_texCoord;

    // 1. Hardware 3D texture noise sampling (replaces the procedural hash/fbm/domain warp loops)
    vec3 beamUVW = vec3(uv.x * 0.35, uv.y * 0.15 - u_time * 0.8, u_time * 0.05);
    vec4 nBeam = texture3D(u_noise3D, beamUVW);
    float plasma = nBeam.r * 0.6 + nBeam.a * 0.4;

    // 2. Normal profile relative to the view (centre-to-rim)
    vec3 norm = normalize(v_normal);
    vec3 view = normalize(v_viewDir);
    float ndv = clamp(abs(dot(norm, view)), 0.0, 1.0);
    float centerProfile = pow(ndv, 0.70);

    // 3. Overall cel intensity
    float intensity = centerProfile * 0.78 + plasma * 0.32;

    // 4. 3-band anime cel shading (Arc System Works) with screen-space derivatives
    vec3 coreWhite = vec3(1.0, 1.0, 1.0);
    vec3 midColor  = u_color.rgb;
    vec3 rimColor  = u_color.rgb * vec3(0.30, 0.05, 0.50);

    float tCore = celStep(0.76, intensity);
    float tMid  = celStep(0.34, intensity);

    vec3 finalColor = mix(rimColor, midColor, tMid);
    finalColor = mix(finalColor, coreWhite, tCore);

    // 5. Base alpha with a sharp cel cut on the outside
    float alpha = clamp(celStep(0.18, intensity) * u_color.a, 0.0, 1.0);

    // 6. Soft depth fading (prevents hard intersections with blocks)
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        vec2 screenUV = gl_FragCoord.xy / u_screenResolution;
        float rawSceneZ = texture2D(u_depthTexture, screenUV).r;
        float sceneZ = linearizeDepth(rawSceneZ, u_near, u_far);
        float fragZ  = linearizeDepth(gl_FragCoord.z, u_near, u_far);

        float deltaZ = sceneZ - fragZ;
        float depthFade = clamp(deltaZ / u_fadeDistance, 0.0, 1.0);
        depthFade = smoothstep(0.0, 1.0, depthFade);
        alpha *= depthFade;
    }

    if (alpha < 0.015) {
        discard;
    }

    // 7. Premultiplied Alpha & Emissive Output
    vec3 emissive = finalColor * (1.2 + tCore * 1.5);
    UVFX_GLOW(emissive);

    gl_FragColor = vec4(finalColor * alpha + emissive * (tCore * 0.8), alpha);
}
