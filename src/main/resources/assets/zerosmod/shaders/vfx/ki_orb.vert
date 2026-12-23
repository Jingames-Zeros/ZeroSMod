#version 120

// The mesh only covers the pixels of the ball and its corona: ki_orb.frag traces the ball itself, so it stays round
// at any distance, also with the camera close to it or inside the mesh.

varying vec3 v_pos;
varying vec3 v_centre;
varying float v_radius;

// Size of the mesh in ball radii, room for the corona. Keep in step with ki_orb.frag.
const float SHELL = 2.0;

void main() {
    vec4 viewPos = gl_ModelViewMatrix * vec4(gl_Vertex.xyz * SHELL, 1.0);
    v_pos = viewPos.xyz;
    v_centre = (gl_ModelViewMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    v_radius = length((gl_ModelViewMatrix * vec4(1.0, 0.0, 0.0, 0.0)).xyz);

    gl_Position = gl_ProjectionMatrix * viewPos;
}
