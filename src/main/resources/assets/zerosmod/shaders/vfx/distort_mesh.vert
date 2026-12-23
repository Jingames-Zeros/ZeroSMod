#version 120

varying vec3 v_normal;
varying vec3 v_viewDir;
varying vec3 v_localPos;

void main() {
    vec4 eye = gl_ModelViewMatrix * gl_Vertex;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    v_viewDir = normalize(-eye.xyz);
    v_localPos = gl_Vertex.xyz;
    gl_Position = gl_ProjectionMatrix * eye;
}
