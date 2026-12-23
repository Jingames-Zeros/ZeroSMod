#version 120

varying vec2 v_texCoord;

uniform sampler2D u_sceneTexture;
uniform sampler2D u_bloomTexture;
uniform float u_intensity;
uniform vec3 u_tint;
uniform float u_time;
uniform int u_hasScene;

// Interleaved Gradient Noise (IGN, Jimenez SIGGRAPH 2014)
float post_ign(vec2 pixel, float frame) {
    pixel += 5.588238 * mod(frame, 64.0);
    return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}

// Triangular dither (+- 1 of 8 bits) for full output
vec3 post_dither8(vec3 c, vec2 pixel, float frame) {
    float n = post_ign(pixel, frame) - post_ign(pixel + vec2(59.0, 13.0), frame);
    return c + n * (1.0 / 255.0);
}

// Stochastic rounding for blend mode onto 8-bit target
vec3 post_round8(vec3 added, vec2 pixel, float frame) {
    vec3 u = vec3(post_ign(pixel, frame),
                  post_ign(pixel + vec2(17.0, 5.0), frame),
                  post_ign(pixel + vec2(3.0, 29.0), frame));
    return floor(max(added, 0.0) * 255.0 + u) * (1.0 / 255.0);
}

vec3 post_decode_srgb(vec3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c));
}

vec3 post_encode_srgb(vec3 c) {
    c = max(c, 0.0);
    return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), c));
}

void main() {
    vec3 bloom = texture2D(u_bloomTexture, v_texCoord).rgb * u_tint;
    float frame = floor(u_time * 60.0);

    if (u_hasScene == 1) {
        vec4 scene = texture2D(u_sceneTexture, v_texCoord);
        vec3 linearScene = post_decode_srgb(scene.rgb);
        vec3 c = linearScene + bloom * u_intensity;

        // Rational hue-preserving tonemapping (c / peak)
        // Past white, hue is preserved and smoothly rolls toward white: (peak - 1.0) / (peak + 2.0)
        // Prevents neon pastel washout and chalky white blowout.
        float peak = max(c.r, max(c.g, c.b));
        if (peak > 1.0) {
            c = mix(c / peak, vec3(1.0), (peak - 1.0) / (peak + 2.0));
        }

        vec3 encoded = post_encode_srgb(c);

        // Exact 8-bit bypass: if pixel was within 0.1 of an exact 8-bit code,
        // write it back exact without noise flickering over vanilla Minecraft pixels!
        vec3 e = clamp(encoded, 0.0, 1.0) * 255.0;
        vec3 code = floor(e + 0.5);
        if (all(lessThan(abs(e - code), vec3(0.1)))) {
            gl_FragColor = vec4(code * (1.0 / 255.0), scene.a);
            return;
        }

        gl_FragColor = vec4(post_dither8(encoded, gl_FragCoord.xy, frame), scene.a);
    } else {
        // Pure blend mode with stochastic rounding (ONE ONE_MINUS_SRC_ALPHA)
        vec3 added = bloom * u_intensity;
        gl_FragColor = vec4(post_round8(added, gl_FragCoord.xy, frame), 0.0);
    }
}
