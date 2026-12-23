#version 120
// Refractive mesh (shock bubble, air shield, heat shell): shifts the background along the normal
// seen from the camera, concentrated at the rim (fresnel) like a thin lens, with a slight 3D noise shimmer.
// Seen from inside (camera in the bubble) there is no rim: the distortion stays weak instead of flooding the screen.

varying vec3 v_normal;
varying vec3 v_viewDir;
varying vec3 v_localPos;

uniform float u_distortion;
uniform float u_time;
uniform vec4 u_color;
uniform sampler3D u_noise3D;

void main() {
    vec3 n = normalize(v_normal);
    float facing = dot(n, normalize(v_viewDir));
    float ndv = abs(facing);
    float rim = pow(1.0 - ndv, 2.0);
    float edgeSafe = smoothstep(0.0, 0.25, ndv);          // no tearing at the exact edge
    float inside = facing < 0.0 ? 0.35 : 1.0;             // back face: camera inside the bubble
    vec3 np = v_localPos * 1.7 + vec3(0.0, u_time * 0.6, 0.0);
    vec2 wobble = (texture3D(u_noise3D, np).rg - 0.5) * 0.25 * sqrt(rim);
    vec2 offset = (n.xy * rim + wobble) * u_distortion * edgeSafe * inside * u_color.a;

    gl_FragData[0] = vec4(0.0, 0.0, 0.0, 1.0); // alpha 1: Minecraft's alpha test reads target 0
    gl_FragData[1] = vec4(0.0);
    gl_FragData[2] = vec4(offset, 0.0, 1.0);
}
