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
uniform float u_noiseScale;
uniform float u_noiseSpeed;
uniform float u_bloomMultiplier;
uniform float u_erode;
uniform float u_contact;

float linearizeDepth(float z, float n, float f) {
    return (n * f) / (f - z * (f - n));
}

// Screen-space derivative anti-aliased cel step: guarantees constant 1-pixel sharp edges at any distance
float celStep(float threshold, float value) {
    float w = max(fwidth(value) * 0.75, 0.001);
    return smoothstep(threshold - w, threshold + w, value);
}

void main() {
    float progress = clamp(u_progress, 0.0, 1.0);
    float heat = 1.0 - progress;

    vec3 n = normalize(v_normal);
    vec3 view = normalize(v_viewDir);
    float face = abs(dot(n, view));
    float rim = 1.0 - face;

    // 1. Hardware 3D texture noise fetches (replaces the procedural hash31/fbm3D/warped3D loops)
    vec3 uvw1 = v_localPos * 0.07 + vec3(0.0, -u_time * 0.04, -progress * 0.15);
    vec3 uvw2 = v_localPos * 0.20 + vec3(u_time * 0.02, -u_time * 0.07, 0.0);
    vec4 n1 = texture3D(u_noise3D, uvw1);
    vec4 n2 = texture3D(u_noise3D, uvw2);

    // 2. Noise Erosion: breaks up sooner at the silhouette, tearing into dimming shreds
    float erodeStart = (u_erode > 0.01) ? u_erode : 0.28;
    float e = n1.r * 0.65 + n2.g * 0.35;
    float threshold = mix(-0.1, 1.05, smoothstep(erodeStart, 1.0, progress)) + 0.35 * pow(rim, 3.0);
    float aa = max(fwidth(e) * 0.75, 0.01);
    float left = smoothstep(threshold - aa, threshold + aa, e);
    if (left < 0.01) discard;

    float torn = (1.0 - smoothstep(threshold, threshold + 0.06, e)) * step(0.0, threshold);

    // 3. Plasma flow & filaments from hardware 3D textures
    float flow = n1.g * 0.7 + n2.a * 0.3;
    float detail = n2.b;
    float filament = 1.0 - abs(n1.b * 2.0 - 1.0);
    float fine = 1.0 - abs(n2.r * 2.0 - 1.0);

    // 4. Cel bands with screen-space derivatives (fwidth)
    float energy = rim * rim * 1.35 + flow * 0.40 + detail * 0.10;
    float body = celStep(0.40, energy);
    float bright = celStep(0.85, energy);
    float outline = celStep(1.30, energy);

    float vein = (celStep(0.85, filament) + 0.3 * celStep(0.68, filament)) * (0.35 + 0.65 * heat);
    float thread = (celStep(0.90, fine) + 0.2 * celStep(0.72, fine)) * (0.25 + 0.75 * heat);
    float glint = celStep(0.75, flow) * body;

    vec3 cool = u_color.rgb;
    vec3 hot = (length(u_hotCoreColor) > 0.01) ? u_hotCoreColor : vec3(1.0, 0.95, 0.75);
    vec3 shell = mix(cool, hot, heat * 0.6);

    vec3 col = shell * (0.07 + 0.35 * body)
             + mix(shell, hot, 0.5 + 0.5 * heat) * bright * 0.95
             + hot * (vein * 1.5 + thread * 0.7 + glint * 0.35 + outline * 0.85);

    // Searing incandescent torn boundary
    col = (col + hot * torn * 0.85 * heat) * (0.35 + 0.9 * heat);

    float bloom = (u_bloomMultiplier > 0.1) ? u_bloomMultiplier : 2.0;
    float alpha = left * u_color.a;

    // 5. Soft Ground Contact Band & Depth Fade
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        vec2 screenUV = gl_FragCoord.xy / u_screenResolution;
        float rawSceneZ = texture2D(u_depthTexture, screenUV).r;
        float sceneZ = linearizeDepth(rawSceneZ, u_near, u_far);
        float fragZ  = linearizeDepth(gl_FragCoord.z, u_near, u_far);

        float deltaZ = sceneZ - fragZ;
        float contactWidth = (u_contact > 0.001) ? u_contact : 0.65;
        float meet = clamp(deltaZ / contactWidth, 0.0, 1.0);
        float fade = smoothstep(0.0, 0.35, meet);
        float band = fade * (1.0 - smoothstep(0.35, 1.0, meet));

        col = col * fade + mix(shell, hot, 0.7) * band * (0.9 + filament * 0.6) * (0.35 + 0.65 * heat);
        alpha *= fade;
    }

    if (alpha < 0.01) discard;

    // 6. Premultiplied Alpha & Emissive Output
    vec3 hotVeins = hot * (vein * 1.5 + thread * 0.7 + glint * 0.35 + outline * 0.85 + torn * 0.85 * heat);
    vec3 bodyCol = col * alpha;
    vec3 emissive = (bodyCol + hotVeins) * bloom;
    UVFX_GLOW(emissive);

    // Premultiplied alpha: ensures a dense volumetric presence instead of a flat transparent sheet
    gl_FragColor = vec4(bodyCol + hotVeins * bloom, alpha);
}
