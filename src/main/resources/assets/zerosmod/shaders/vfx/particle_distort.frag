#version 120
// Particles that bend the air (heat above fire, jet waves): each puff shifts the background
// with rising noise, weighted by its soft shape and its opacity.

varying vec4 v_color;
varying vec4 v_data;

uniform float u_distortion;
uniform float u_time;
uniform sampler3D u_noise3D;

void main() {
    vec2 q = v_data.xy;
    float d2 = dot(q, q);
    float body = exp(-d2 * 3.0) * (1.0 - smoothstep(0.8, 1.0, sqrt(d2)));
    vec3 np = vec3(q * 0.35 + v_data.w * 9.0, v_data.z * 0.8 - u_time * 0.9);
    vec2 n = texture3D(u_noise3D, np).rg - 0.5;
    vec2 offset = n * u_distortion * body * v_color.a;

    gl_FragData[0] = vec4(0.0, 0.0, 0.0, 1.0); // alpha 1: Minecraft's alpha test reads target 0 (additive: adds no colour)
    gl_FragData[1] = vec4(0.0);
    gl_FragData[2] = vec4(offset, 0.0, 1.0);
}
