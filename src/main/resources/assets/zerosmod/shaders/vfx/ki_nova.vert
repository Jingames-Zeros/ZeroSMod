#version 120

// Explosion technique wave (ki_nova): a unit sphere scaled to the wave radius, centred on the caster.
// v_inside is 1 while the camera is inside the sphere (the caster in first person), v_clear fades the near side out
// while the camera is just outside the surface (a small wave right in front of the caster's eyes, a growing wave
// passing over a camera close behind it), so the sphere never becomes a wall in front of the screen.

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_inside;
varying float v_clear;
varying float v_radius;

void main() {
    vec3 centre = (gl_ModelViewMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    float radius = length((gl_ModelViewMatrix * vec4(1.0, 0.0, 0.0, 0.0)).xyz);
    float d = length(centre);
    v_inside = 1.0 - smoothstep(0.92 * radius, radius, d);
    v_clear = smoothstep(radius + 0.25, radius + 2.5, d);
    v_radius = radius;
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    v_obj = gl_Vertex.xyz;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    v_viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
