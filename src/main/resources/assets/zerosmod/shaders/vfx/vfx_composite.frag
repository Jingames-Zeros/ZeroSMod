#version 120
// Final composite of the effects onto the scene (UnrealVFX).
// scene * (1 - coverage) + effect colour + bloom, refracted by the distortion offset,
// then the "post volumes" (flash, saturation, tint, aberration, vignette) and a tonemap that
// preserves hue: past white the colour rolls towards white without clipping the channels.

varying vec2 v_texCoord;

uniform sampler2D u_scene;
uniform sampler2D u_vfx;
uniform sampler2D u_bloom;
uniform sampler2D u_distortion;

uniform int u_hasBloom;
uniform int u_hasDistortion;
uniform float u_bloomIntensity;
uniform float u_whitePoint;
uniform float u_time;
uniform vec2 u_resolution;

// Post volume (neutral values: exposure 1, saturation 1, tint 1, the others 0)
uniform int u_postActive;
uniform float u_exposure;
uniform float u_saturation;
uniform vec3 u_tint;
uniform float u_vignette;
uniform float u_chromatic;
uniform vec2 u_focus;
uniform float u_contrast;

float ign(vec2 pixel, float frame) {
    pixel += 5.588238 * mod(frame, 64.0);
    return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}

vec3 sampleScene(vec2 uv) {
    vec4 vfx = texture2D(u_vfx, uv);
    vec3 scene = texture2D(u_scene, uv).rgb;
    return scene * (1.0 - clamp(vfx.a, 0.0, 1.0)) + vfx.rgb;
}

vec3 tonemap(vec3 c) {
    float peak = max(c.r, max(c.g, c.b));
    if (peak <= 1.0) return c;
    vec3 hue = c / peak;
    float w = (peak - 1.0) / (peak + u_whitePoint);
    return mix(hue, vec3(1.0), w);
}

uniform int u_debugView; // 0 normal, 1 glow, 2 distortion, 3 coverage

void main() {
    vec2 uv = v_texCoord;
    if (u_debugView == 1) {
        gl_FragColor = vec4(tonemap(texture2D(u_bloom, uv).rgb * u_bloomIntensity + texture2D(u_vfx, uv).rgb * 0.0), 1.0);
        return;
    }
    if (u_debugView == 2) {
        vec2 o = texture2D(u_distortion, uv).xy;
        gl_FragColor = vec4(clamp(o * 25.0 + 0.5, 0.0, 1.0), clamp(length(o) * 40.0, 0.0, 1.0), 1.0);
        return;
    }
    if (u_debugView == 3) {
        float a = texture2D(u_vfx, uv).a;
        gl_FragColor = vec4(vec3(a), 1.0);
        return;
    }
    vec2 offset = vec2(0.0);
    if (u_hasDistortion == 1) {
        offset = texture2D(u_distortion, uv).xy;
    }
    vec2 suv = clamp(uv + offset, vec2(0.0005), vec2(0.9995));

    vec4 vfxHere = texture2D(u_vfx, suv);
    vec3 bloom = u_hasBloom == 1 ? texture2D(u_bloom, uv).rgb * u_bloomIntensity : vec3(0.0);

    float touched = max(max(vfxHere.a, max(vfxHere.r, max(vfxHere.g, vfxHere.b))), max(bloom.r, max(bloom.g, bloom.b)));
    if (u_postActive == 0 && touched < 0.0015 && dot(offset, offset) < 1.0e-10) {
        discard; // untouched pixel: the scene stays bit-identical
    }

    vec3 c;
    bool refracted = dot(offset, offset) > 1.0e-9;
    if (u_chromatic > 0.0001 || refracted) {
        // Post-volume aberration around the focus + refraction dispersion (red and blue split apart)
        vec2 dir = (uv - u_focus) * u_chromatic * 0.02 + offset * 0.18;
        c.r = sampleScene(clamp(suv + dir, vec2(0.0005), vec2(0.9995))).r;
        c.g = sampleScene(suv).g;
        c.b = sampleScene(clamp(suv - dir, vec2(0.0005), vec2(0.9995))).b;
    } else {
        c = sampleScene(suv);
    }
    c += bloom;

    if (u_postActive == 1) {
        c *= u_exposure;
        float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
        c = mix(vec3(l), c, u_saturation);
        c = (c - 0.5) * (1.0 + u_contrast) + 0.5;
        c *= u_tint;
        c = max(c, 0.0);
    }

    c = tonemap(c);

    if (u_postActive == 1 && u_vignette > 0.0001) {
        vec2 d = (uv - 0.5) * vec2(u_resolution.x / max(u_resolution.y, 1.0), 1.0);
        c *= 1.0 - u_vignette * smoothstep(0.35, 1.05, length(d) * 1.4);
    }

    // 1/255 triangular dither against banding in the glow gradients
    float frame = floor(u_time * 60.0);
    float n = ign(gl_FragCoord.xy, frame) - ign(gl_FragCoord.xy + vec2(59.0, 13.0), frame);
    gl_FragColor = vec4(c + n / 255.0, 1.0);
}
