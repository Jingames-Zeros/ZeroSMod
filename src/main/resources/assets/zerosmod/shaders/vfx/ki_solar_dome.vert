#version 120

// 3D boiling anime solar/plasma sphere (ki_solar_dome): displaces sphere vertices radially along high-frequency
// horizontal swirling noise so the sphere stays powerfully round while its silhouette boils with sharp serrated
// plasma ridges rather than looking like a flat 2D circle or a lumpy blob.

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_disp;
varying float v_inside;
varying float v_clear;

uniform float u_time;
uniform float u_displace;
uniform float u_spin;
uniform float u_swirlX;
uniform float u_swirlY;
uniform float u_seed;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.71, 0.113, 0.419));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i + vec3(0.0, 0.0, 0.0)), hash(i + vec3(1.0, 0.0, 0.0)), f.x),
                   mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
               mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x),
                   mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}

void main() {
    vec3 centre = (gl_ModelViewMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    float radius = length((gl_ModelViewMatrix * vec4(1.0, 0.0, 0.0, 0.0)).xyz);
    float d = length(centre);
    v_inside = 1.0 - smoothstep(0.90 * radius, radius * 1.04, d);
    v_clear = smoothstep(radius * 1.06 + 0.15, radius * 1.15 + 2.2, d);

    vec3 dir = normalize(gl_Vertex.xyz);
    float ang = u_time * u_spin;
    float ca = cos(ang), sa = sin(ang);
    vec3 rdir = vec3(dir.x * ca - dir.z * sa, dir.y, dir.x * sa + dir.z * ca);
    vec3 seed = vec3(u_seed * 17.0, u_seed * 31.0, u_seed * 7.0);

    // High-frequency horizontal boiling serrations (keeps round spherical mass with ragged furious edges!)
    vec3 p = vec3(rdir.x * (u_swirlX * 2.2), rdir.y * (u_swirlY * 1.85), rdir.z * (u_swirlX * 2.2)) + seed;
    float n1 = noise(p + vec3(-u_time * 2.8, -u_time * 1.1, 0.0));
    float n2 = noise(p * 2.2 + vec3(4.3 + u_time * 3.6, -u_time * 2.0, 2.7));
    float disp = (n1 * 0.58 + n2 * 0.42 - 0.5) * 2.0;

    // Suppress radial protrusion from inside so camera never clips
    float amp = u_displace * (1.0 - v_inside * 0.88);
    vec3 displaced = gl_Vertex.xyz + dir * (disp * amp);

    v_obj = gl_Vertex.xyz;
    v_disp = disp;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    vec4 view = gl_ModelViewMatrix * vec4(displaced, 1.0);
    v_viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
