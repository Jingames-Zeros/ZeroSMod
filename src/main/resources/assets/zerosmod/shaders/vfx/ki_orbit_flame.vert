#version 120

// Detached 3D orbiting anime flame ribbons & orbital speed slashes (ki_orbit_flame):
// Works on tilted RING (wide flat slash rings detached from the sphere) and CYLINDER (curved 3D orbital flame belts).
// Passes v_relZ (view.z - centre.z) so back-half (-1) draws BEHIND the 3D sphere and front-half (+1) draws IN FRONT,
// creating unmistakable 3D wrapping depth around the sphere.

varying vec3 v_obj;
varying vec2 v_uv;
varying float v_relZ;
varying float v_cap;
varying float v_clear;

uniform float u_time;
uniform float u_spin;
uniform float u_isCylinder;

void main() {
    vec3 centre = (gl_ModelViewMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    float rad = length((gl_ModelViewMatrix * vec4(1.0, 0.0, 0.0, 0.0)).xyz);
    float d = length(centre);
    v_clear = smoothstep(rad * 0.72, rad * 1.25 + 0.9, d);

    // Subtle organic 3D undulation along the orbit so ribbons feel alive rather than stiff hoops
    vec3 pos = gl_Vertex.xyz;
    float ang = atan(pos.z, pos.x);
    float wave = sin(ang * 3.0 - u_time * u_spin * 1.25) * 0.07 + cos(ang * 5.0 + u_time * u_spin * 0.8) * 0.03;
    pos.y += wave * (u_isCylinder > 0.5 ? 0.5 : 1.0);

    vec4 view = gl_ModelViewMatrix * vec4(pos, 1.0);
    v_relZ = view.z - centre.z;
    v_obj = gl_Vertex.xyz;
    v_uv = gl_MultiTexCoord0.xy;
    v_cap = abs(gl_Normal.y);
    gl_Position = gl_ProjectionMatrix * view;
}
