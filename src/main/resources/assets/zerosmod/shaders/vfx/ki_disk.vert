#version 120

// Kienzan disk (ki_disk): a flattened sphere for the body (u_part 0) or a flat disc for the saw edge (u_part 1), both
// lying in the local XZ plane. v_obj is the object-space position (unit radius), v_uv the disc texture coordinates.

varying vec3 v_obj;
varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec2 v_uv;

void main() {
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    v_obj = gl_Vertex.xyz;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    v_viewPos = view.xyz;
    v_uv = gl_MultiTexCoord0.xy;
    gl_Position = gl_ProjectionMatrix * view;
}
