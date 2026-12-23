#version 120

varying vec2 v_texCoord;

uniform sampler2D u_texture;
uniform vec2 u_texelSize;
uniform float u_karis;
uniform float u_threshold;  // below this luminance the glow switches off (first pass only)
uniform float u_knee;       // width of the soft transition around the threshold

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

// Soft threshold (quadratic knee curve): hot parts glow, mid-tone surfaces stay crisp
vec3 prefilter(vec3 c) {
    float br = max(c.r, max(c.g, c.b));
    float soft = clamp(br - u_threshold + u_knee, 0.0, 2.0 * u_knee);
    soft = soft * soft / (4.0 * u_knee + 1.0e-4);
    float contrib = max(soft, br - u_threshold) / max(br, 1.0e-4);
    return c * contrib;
}

void main() {
    vec2 uv = v_texCoord;
    vec2 t = u_texelSize;

    // Jimenez 13-tap downsampling (Call of Duty: Advanced Warfare)
    vec3 a = texture2D(u_texture, uv + t * vec2(-2.0,  2.0)).rgb;
    vec3 b = texture2D(u_texture, uv + t * vec2( 0.0,  2.0)).rgb;
    vec3 c = texture2D(u_texture, uv + t * vec2( 2.0,  2.0)).rgb;

    vec3 d = texture2D(u_texture, uv + t * vec2(-1.0,  1.0)).rgb;
    vec3 e = texture2D(u_texture, uv + t * vec2( 1.0,  1.0)).rgb;

    vec3 f = texture2D(u_texture, uv + t * vec2(-2.0,  0.0)).rgb;
    vec3 g = texture2D(u_texture, uv).rgb;
    vec3 h = texture2D(u_texture, uv + t * vec2( 2.0,  0.0)).rgb;

    vec3 i = texture2D(u_texture, uv + t * vec2(-1.0, -1.0)).rgb;
    vec3 j = texture2D(u_texture, uv + t * vec2( 1.0, -1.0)).rgb;

    vec3 k = texture2D(u_texture, uv + t * vec2(-2.0, -2.0)).rgb;
    vec3 l = texture2D(u_texture, uv + t * vec2( 0.0, -2.0)).rgb;
    vec3 m = texture2D(u_texture, uv + t * vec2( 2.0, -2.0)).rgb;

    vec3 centre = (d + e + i + j) * 0.25;
    vec3 tl     = (a + b + f + g) * 0.25;
    vec3 tr     = (b + c + g + h) * 0.25;
    vec3 bl     = (f + g + k + l) * 0.25;
    vec3 br     = (g + h + l + m) * 0.25;

    if (u_karis > 0.5) {
        centre = prefilter(centre);
        tl = prefilter(tl);
        tr = prefilter(tr);
        bl = prefilter(bl);
        br = prefilter(br);
        float wc = 0.5   / (1.0 + luma(centre));
        float w1 = 0.125 / (1.0 + luma(tl));
        float w2 = 0.125 / (1.0 + luma(tr));
        float w3 = 0.125 / (1.0 + luma(bl));
        float w4 = 0.125 / (1.0 + luma(br));
        vec3 res = (centre * wc + tl * w1 + tr * w2 + bl * w3 + br * w4) / (wc + w1 + w2 + w3 + w4);
        gl_FragColor = vec4(res, 1.0);
    } else {
        vec3 res = centre * 0.5 + (tl + tr + bl + br) * 0.125;
        gl_FragColor = vec4(res, 1.0);
    }
}
