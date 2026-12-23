#version 120

varying vec4 v_color;
varying vec4 v_data;

void main() {
    v_color = gl_Color;
    v_data = gl_MultiTexCoord1;
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
}
