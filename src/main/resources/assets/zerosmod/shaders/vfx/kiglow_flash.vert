#version 120

// Flat quads (billboard or ground plane) drawn with a radial profile: v_local is -1..1 across the quad.

varying vec2 v_local;
varying vec2 v_texCoord;

void main() {
    v_texCoord = gl_MultiTexCoord0.xy;
    v_local = gl_MultiTexCoord0.xy * 2.0 - 1.0;
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
}
