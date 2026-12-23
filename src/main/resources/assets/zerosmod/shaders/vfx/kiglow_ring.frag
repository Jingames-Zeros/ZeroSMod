#version 120

// Expanding shock ring (the look of the KiGlow prototype): a soft band at 82% of the radius that fades out
// before the edge of the quad, tinted 35% towards white.

varying vec2 v_local;

uniform vec4 u_color;

void main() {
    float r = length(v_local);
    if (r >= 1.0) discard;
    float d = (r - 0.82) / 0.12;
    float field = exp(-d * d * 2.0) * (1.0 - smoothstep(0.9, 1.0, r));
    vec3 c = mix(u_color.rgb, vec3(1.0), 0.35);
    gl_FragColor = vec4(c, field * u_color.a);
}
