#version 120

// Soft halo: strongest where the surface faces the camera and exactly zero at the silhouette,
// so a mesh used as a glow (tube, sphere) never shows a hard outline.

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;

uniform vec4 u_color;

void main() {
    float ndv = clamp(abs(dot(normalize(v_normal), normalize(v_viewDir))), 0.0, 1.0);
    float a = pow(ndv, 1.6) * u_color.a;
    gl_FragColor = vec4(u_color.rgb, a);
}
