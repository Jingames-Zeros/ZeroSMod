#version 120

varying vec3 v_normal;
varying vec3 v_camDir;

uniform float u_time;
uniform vec4 u_color;

void main() {
    // Angle between the surface normal and the observer direction
    float cosTheta = clamp(abs(dot(v_normal, v_camDir)), 0.0, 1.0);

    // FRESNEL RIM: the phosphorescent white halo always appears on the sphere's edge/silhouette.
    // Since the sphere is 3D, the edge moves naturally depending on where you look:
    // looking from the side, the halo is a circle on the XY axis.
    // Looking from above, the halo surrounds the pole.
    float rim = pow(1.0 - cosTheta, 4.5);

    // Intense white phosphorescence with a slight pulse
    float pulse = 0.90 + sin(u_time * 2.5) * 0.10;
    vec3 rimColor = vec3(1.0, 0.98, 0.94) * rim * 1.65 * pulse;

    // Pure black body in the centre (100% opacity)
    gl_FragColor = vec4(rimColor, 1.0);
}
