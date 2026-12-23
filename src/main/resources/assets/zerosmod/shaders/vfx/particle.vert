#version 120
// UnrealVFX particles: position already in camera-relative space, per-vertex colour,
// texcoord0 = uv (flipbook), texcoord1 = (quadX, quadY, age 0..1, seed).

varying vec4 v_color;
varying vec2 v_uv;
varying vec4 v_data;
varying float v_viewDepth;
varying float v_fogDist;

void main() {
    vec4 eye = gl_ModelViewMatrix * gl_Vertex;
    v_color = gl_Color;
    v_uv = gl_MultiTexCoord0.xy;
    v_data = gl_MultiTexCoord1;
    v_viewDepth = -eye.z;
    v_fogDist = length(eye.xyz);
    gl_Position = gl_ProjectionMatrix * eye;
}
