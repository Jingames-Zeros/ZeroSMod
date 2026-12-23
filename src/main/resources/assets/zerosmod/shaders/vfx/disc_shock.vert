#version 120

varying vec2 v_texCoord;
varying vec3 v_localPos;

void main() {
    v_texCoord = gl_MultiTexCoord0.xy;
    v_localPos = gl_Vertex.xyz;
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
}
