#version 120

// Sparking! Zero style blazing hand muzzle flare & spearhead (ki_wave_flare):
// Works on DOME (cupping the caster's hands forward/backward) and SPHERE (blazing core/spearhead).
// Displaces vertices into roaring, spiky anime flame tongues while active, and shifts/flutters
// into curling flame wisps during dissolve.

varying vec3 v_obj;
varying vec2 v_uv;
varying vec3 v_normal;
varying vec3 v_viewDir;
varying float v_disp;

uniform float u_time;
uniform float u_displace;
uniform float u_speed;
uniform float u_dissolve;
uniform float u_isDome;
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
    vec3 dir = normalize(gl_Vertex.xyz + vec3(0.0001));
    float d = clamp(u_dissolve, 0.0, 1.0);
    float t = u_time * u_speed;

    vec3 p = dir * 3.6 + vec3(u_seed * 13.0, -t * 1.6, u_seed * 7.0);
    float n1 = noise(p);
    float n2 = noise(p * 2.2 + vec3(3.7, -t * 2.5, 1.9));
    float spike = pow(clamp(n1 * 0.58 + n2 * 0.42, 0.0, 1.0), 1.35) * 2.2 - 0.65;

    // On DOME flames, sculpt directional spiky anime flame tongues flaring outward near the open rim
    float ang = atan(dir.z, dir.x);
    float rimWeight = (1.0 - gl_MultiTexCoord0.y) * step(0.5, u_isDome);
    float tongue = sin(ang * 6.0 + n1 * 3.4 - t * 2.4) * 0.6 + sin(ang * 11.0 - n2 * 3.8 + t * 3.2) * 0.4;
    vec3 radial = normalize(vec3(dir.x, 0.0, dir.z) + vec3(0.0001, 0.0, 0.0));
    vec3 flarePush = radial * (rimWeight * (0.20 + 0.34 * max(0.0, tongue)) * u_displace * 2.4)
                   + vec3(0.0, -rimWeight * max(0.0, tongue) * u_displace * 0.9, 0.0);

    // Expand & curl outward as flame wisps peel away during dissolve
    vec3 displaced = gl_Vertex.xyz * (1.0 + d * 0.22) + dir * (spike * u_displace) + flarePush;

    vec4 viewPos = gl_ModelViewMatrix * vec4(displaced, 1.0);
    v_obj = gl_Vertex.xyz;
    v_uv = gl_MultiTexCoord0.xy;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    v_viewDir = normalize(-viewPos.xyz);
    v_disp = spike + rimWeight * tongue * 0.5;

    gl_Position = gl_ProjectionMatrix * viewPos;
}
