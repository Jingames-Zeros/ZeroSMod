#version 120

// Explosion flash (the look of the KiGlow prototype): a gaussian disc in the attack colour with a white-hot
// centre, alpha 1 at the middle and nothing at the edge of the quad.

varying vec2 v_local;

uniform vec4 u_color;

void main() {
    float r = length(v_local);
    if (r >= 1.0) discard;
    float a = exp(-r * r * 5.0) * u_color.a;
    vec3 c = mix(u_color.rgb, vec3(1.0), exp(-r * r * 18.0));
    gl_FragColor = vec4(c, a);
}
