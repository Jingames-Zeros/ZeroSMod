#version 120

varying vec2 v_texCoord;
varying vec3 v_localPos;

uniform sampler2D u_depthTexture;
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

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2D(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

void main() {
    vec2 p = v_texCoord * 2.0 - 1.0;
    float r = length(p);
    if (r > 1.0) discard;

    float progress = clamp(u_progress, 0.0, 1.0);

    // Subtle edge waviness as the shock expands through air
    vec2 normP = p / max(r, 0.001);
    float edgeNoise = noise2D(normP * 3.5 + vec2(u_time * 3.0, progress * 4.0));
    float edge = progress * (1.0 + 0.018 * (edgeNoise - 0.5) * 2.0);

    float d = r - edge;
    float aa = 0.015;
    float wake = 0.05 + 0.25 * progress;

    // Crisp leading edge, soft dissipation wake behind it
    float ring = (1.0 - smoothstep(-aa, aa, d)) * smoothstep(-wake, 0.0, d);
    float line = 1.0 - smoothstep(0.012, 0.028, abs(d));

    vec3 hotEdge = (length(u_hotCoreColor) > 0.01) ? u_hotCoreColor : vec3(1.0, 1.0, 1.0);
    vec3 wakeCol = u_color.rgb;
    vec3 rimCol = (length(u_rimColor) > 0.01) ? u_rimColor : (wakeCol * 1.3);

    vec3 col = mix(wakeCol, rimCol, ring) * ring * 1.1 + hotEdge * line * 2.4;

    float bloom = (u_bloomMultiplier > 0.1) ? u_bloomMultiplier : 1.8;
    col *= bloom;

    // Fade out as progress approaches end of lifespan or outer boundary
    float fadeOut = (1.0 - smoothstep(0.80, 1.0, progress)) * (1.0 - smoothstep(0.95, 1.0, r));
    float alpha = clamp((ring * 0.85 + line * 1.0) * fadeOut * u_color.a, 0.0, 1.0);

    // Soft depth fade to prevent harsh ground clipping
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

    gl_FragColor = vec4(col, alpha);
}
