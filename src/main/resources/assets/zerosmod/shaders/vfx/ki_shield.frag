#version 120

// Ki shield / energy barrier: a solid, curved 3D energy sphere with directional spherical lighting, glossy specular
// sheen, perturbed rippling surface normals, flowing energy filaments, thick coloured shell curvature and a bright
// contact seam where it cuts through the ground or walls. Premultiplied output (blend PREMULTIPLIED) so dark ki
// colours (black, dark grey) show as a solid dark energy barrier with pale rim and specular highlights.
//
// u_side: 0 draws only the far side (the inside of the barrier), 1 only the near side, 2 both. Two components (far
// first, then near) layer cleanly around the caster; from inside only the far side is drawn, kept light and clear so
// the caster can fight without losing visibility.

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_inside;
varying float v_radius;

uniform vec4 u_color;
uniform float u_time;

uniform sampler2D u_depthTexture;
uniform vec2 u_screenResolution;
uniform float u_near;
uniform float u_far;
uniform float u_fadeDistance;

uniform float u_side;
uniform float u_rim;        // rim brightness
uniform float u_body;       // coverage of the solid energy shell body
uniform float u_flow;       // energy filaments & surface ripples
uniform float u_flowSpeed;  // speed of the filaments
uniform float u_contact;    // seam where it cuts through terrain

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

float linearDepth(float z) {
    float n = u_near;
    float f = u_far;
    return (n * f) / (f - z * (f - n));
}

void main() {
    bool front = gl_FrontFacing;
    if (u_side < 0.5 && front) discard;
    if (u_side > 0.5 && u_side < 1.5 && !front) discard;

    vec3 n = normalize(v_normal);
    if (!front) n = -n;
    vec3 v = normalize(-v_viewPos);
    float ndv = clamp(abs(dot(n, v)), 0.0, 1.0);
    float edge = 1.0 - ndv;

    // Flowing 3D energy ripples + filaments on the sphere surface
    float t = u_time * u_flowSpeed;
    vec3 dir = normalize(v_obj);
    vec3 q = dir * clamp(1.6 + 0.28 * v_radius, 2.2, 4.8);
    float f1 = noise(q + vec3(0.0, t * 0.55, t * 0.28));
    float f2 = noise(q * 2.35 + vec3(t * 0.35, -t * 0.25, -t * 0.4));
    float field = f1 * 0.62 + f2 * 0.38;
    float ridge = 1.0 - abs(field * 2.0 - 1.0);
    float filaments = pow(ridge, 10.0);
    float sheen = smoothstep(0.45, 0.85, field);

    // Perturb surface normal with ripple gradient for genuine 3D glassy/energy relief
    float gx = noise(q * 1.9 + vec3(0.18, t * 0.4, 0.0)) - noise(q * 1.9 - vec3(0.18, -t * 0.4, 0.0));
    float gy = noise(q * 1.9 + vec3(0.0, 0.18 + t * 0.4, 0.0)) - noise(q * 1.9 - vec3(0.0, 0.18 - t * 0.4, 0.0));
    vec3 nb = normalize(n + vec3(gx, gy, 0.0) * (0.28 * clamp(u_flow, 0.0, 1.2)));

    float ndvB = clamp(abs(dot(nb, v)), 0.0, 1.0);
    float edgeB = 1.0 - ndvB;
    float shellThick = pow(edgeB, 1.75);
    float fresnel = pow(edgeB, 3.0);
    float rimLine = pow(edge, 8.5);

    // 3D directional spherical key light + curved glossy specular reflection (eliminates flat 2D disc feel)
    vec3 keyDir = normalize(vec3(0.36, 0.68, 0.64));
    vec3 halfVec = normalize(keyDir + v);
    float hemi = clamp(dot(nb, keyDir) * 0.5 + 0.5, 0.0, 1.0);
    float spec = pow(max(dot(nb, halfVec), 0.0), 26.0);
    float broadSpec = pow(max(dot(nb, halfVec), 0.0), 5.5);

    // Seam against the scene (terrain, walls) and soft fade into it
    float contact = 0.0;
    float fade = 1.0;
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        vec2 uv = gl_FragCoord.xy / u_screenResolution;
        float delta = linearDepth(texture2D(u_depthTexture, uv).r) - linearDepth(gl_FragCoord.z);
        fade = smoothstep(0.0, u_fadeDistance * 0.35, delta);
        contact = 1.0 - smoothstep(0.0, u_fadeDistance, max(delta, 0.0));
    }

    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.03, 0.3, peak);
    vec3 cNorm = col / max(peak, 0.001);
    vec3 deepCol = mix(vec3(0.01), pow(max(cNorm, vec3(0.001)), vec3(2.2)) * peak * 0.78, bright);
    vec3 hot = mix(vec3(0.55), mix(col, vec3(1.0), 0.58), bright);
    vec3 specCol = mix(vec3(0.45), vec3(1.0), 0.35 + 0.65 * bright);
    float breathe = 0.93 + 0.07 * sin(u_time * 2.6);

    float inside = clamp(v_inside, 0.0, 1.0);
    float outside = 1.0 - inside;
    float side = front ? 1.0 : 0.68;

    // Exterior: solid 3D curved energy dome with hue-shifted depth, specular glint & thick edge
    // Interior: gentle, clear protective film so the caster always sees clearly
    float bodyAmt = mix(u_body, u_body * 0.32, inside);
    float flowAmt = mix(u_flow, u_flow * 0.52, inside);
    vec3 shadedBody = mix(deepCol, col, 0.26 + 0.74 * hemi);

    vec3 emit = shadedBody * (bodyAmt * (1.35 + 0.75 * shellThick) + sheen * flowAmt * 0.12)
              + col * filaments * flowAmt * (0.34 + 0.85 * max(fresnel, 0.18 * inside))
              + hot * (fresnel * 1.0 + rimLine * 1.5) * u_rim * outside
              + specCol * (spec * 1.05 + broadSpec * 0.28) * (front ? outside : 0.0) * min(1.0, u_body * 5.0 + 0.25);

    float cover = bodyAmt * (1.10 + 1.15 * shellThick) * (front ? 1.0 : 0.88)
                + fresnel * 0.54 * u_rim * outside
                + filaments * flowAmt * 0.10
                + spec * 0.22 * (front ? outside : 0.0);

    emit *= side * fade * breathe;
    cover *= side * fade;

    // The seam does not fade: it shows where the 3D barrier intersects the ground
    emit += hot * contact * u_contact * (front ? 1.0 : 0.72);
    cover += contact * u_contact * 0.28;

    float a = clamp(u_color.a, 0.0, 1.0);
    gl_FragColor = vec4(emit * a, clamp(cover * a, 0.0, 0.92));
}
