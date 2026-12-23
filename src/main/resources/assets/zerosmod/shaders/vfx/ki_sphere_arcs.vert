#version 120

// Electric arcs crawling over a sphere (ki_sphere_arcs): unit sphere scaled to the dome or charge aura.
// v_inside is 1 while the camera is inside the sphere; v_clear fades out front faces close to the lens.

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_inside;
varying float v_clear;

void main() {
    vec3 centre = (gl_ModelViewMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    float radius = length((gl_ModelViewMatrix * vec4(1.0, 0.0, 0.0, 0.0)).xyz);
    float d = length(centre);
    v_inside = 1.0 - smoothstep(0.90 * radius, radius, d);
    v_clear = smoothstep(radius + 0.15, radius + 1.8, d);
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    v_obj = gl_Vertex.xyz;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    v_viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
