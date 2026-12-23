#version 120

// Ki shield / energy dome (DBC shield and explosion technique). A unit sphere scaled to the radius DBC draws.
// u_matchDisc (0..1) shrinks the sphere, while the camera is outside it, so that its outline lands exactly on a
// camera-facing disc of the same radius at its centre: DBC's flat 2D drawing of the shield, which stays visible in
// overlay mode. A sphere of radius R seen from distance d spans asin(R/d), the disc atan(R/d); the radius
// R * d / sqrt(d*d + R*R) spans atan(R/d). The correction fades in between R and 1.5 R, so the true sphere is kept
// while the camera is inside or close to it.

uniform float u_matchDisc;

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_inside;
varying float v_radius;

void main() {
    vec3 centre = (gl_ModelViewMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    float radius = length((gl_ModelViewMatrix * vec4(1.0, 0.0, 0.0, 0.0)).xyz);
    float d = length(centre);
    // 1 while the camera is inside the sphere (the caster, a third-person camera close behind it)
    v_inside = 1.0 - smoothstep(0.9 * radius, radius, d);
    v_radius = radius;
    float k = 1.0;
    if (u_matchDisc > 0.0 && d > radius && radius > 0.0) {
        float disc = d / sqrt(d * d + radius * radius);
        k = mix(1.0, disc, clamp(u_matchDisc, 0.0, 1.0) * smoothstep(radius, 1.5 * radius, d));
    }
    vec4 view = gl_ModelViewMatrix * vec4(gl_Vertex.xyz * k, 1.0);
    v_obj = gl_Vertex.xyz;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    v_viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
