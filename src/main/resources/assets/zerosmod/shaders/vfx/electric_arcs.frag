#version 120

// Thin electric arcs crawling around a beam: a few jagged lines on a tube (u around, v along) that jump to a
// new shape about 15 times a second and only show in broken segments. Bright, tinted towards white.
//   u_len   tube length (lenN), u_count arcs, u_thick line width (fraction of a turn), u_amount 0..1 coverage

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;

uniform vec4 u_color;
uniform float u_time;
uniform float u_len;
uniform float u_count;
uniform float u_thick;
uniform float u_amount;

float hash(float n) { return fract(sin(n) * 43758.5453123); }

float noise(float x) {
    float i = floor(x);
    float f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(hash(i), hash(i + 1.0), f) * 2.0 - 1.0;
}

void main() {
    float along = v_texCoord.y * u_len;
    float frameStep = floor(u_time * 15.0);
    float a = 0.0;
    for (int k = 0; k < 4; k++) {
        float fk = float(k);
        float on = fk < u_count ? 1.0 : 0.0;
        float seed = fk * 17.31 + frameStep * 3.7;
        // jagged path: two octaves of noise plus a sharp kink term
        float path = fk / max(u_count, 1.0) + 0.16 * noise(along * 1.7 + seed) + 0.06 * noise(along * 6.3 + seed * 1.9)
                   + 0.03 * sign(noise(along * 14.0 + seed));
        float d = abs(fract(v_texCoord.x - path + 0.5) - 0.5);
        float line = 1.0 - smoothstep(u_thick * 0.35, u_thick, d);
        // broken segments that come and go
        float seg = step(1.0 - u_amount, hash(floor(along * 0.8 + fk * 3.1) + frameStep * 7.13));
        a = max(a, line * seg * on);
    }
    float ndv = abs(dot(normalize(v_normal), normalize(v_viewDir)));
    float rim = smoothstep(0.0, 0.25, ndv);
    float ends = smoothstep(0.0, 0.03, v_texCoord.y) * (1.0 - smoothstep(0.97, 1.0, v_texCoord.y));
    vec3 c = mix(u_color.rgb, vec3(1.0), 0.55);
    gl_FragColor = vec4(c, a * rim * ends * u_color.a);
}
