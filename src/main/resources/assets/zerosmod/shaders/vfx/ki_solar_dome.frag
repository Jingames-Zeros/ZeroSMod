#version 120

// 3D boiling anime cel-shaded solar/plasma sphere (ki_solar_dome):
// Crisp high-contrast anime cel-shaded horizontal swirling plasma streaks (blinding white-yellow streaks ->
// vivid yellow -> rich fiery orange cel pockets -> blazing fiery red-orange serrated corona rim),
// real 3D spherical depth & bumpy normal shading, and smooth fiery burn-away dissolve.
// Premultiplied output (blend PREMULTIPLIED).
//
//   u_side         0 far side only, 1 near side only
//   u_density      body coverage (0..0.95)
//   u_displace     vertex displacement amplitude (used in .vert)
//   u_spin         horizontal swirl/rotation speed (rad/s)
//   u_swirlX       horizontal pattern frequency
//   u_swirlY       vertical banding frequency (higher = horizontal boiling solar bands)
//   u_rim          fiery outer corona intensity
//   u_heat         0..1 incandescent white-hot surge boost
//   u_dissolve     0 solid .. 1 burnt away
//   u_centerClear  0..1 lowers coverage near center so caster inside reads clearly (charge)
//   u_coronaOnly   0 full boiling sphere, 1 fiery outer halo shell only
//   u_inner        what is left seen from inside (first person)
//   u_seed         pattern offset

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying float v_disp;
varying float v_inside;
varying float v_clear;

uniform vec4 u_color;
uniform float u_time;

uniform sampler2D u_depthTexture;
uniform vec2 u_screenResolution;
uniform float u_near;
uniform float u_far;
uniform float u_fadeDistance;

uniform float u_side;
uniform float u_density;
uniform float u_displace;
uniform float u_spin;
uniform float u_swirlX;
uniform float u_swirlY;
uniform float u_rim;
uniform float u_heat;
uniform float u_dissolve;
uniform float u_centerClear;
uniform float u_coronaOnly;
uniform float u_inner;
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

float fbm(vec3 p) {
    float v = 0.50 * noise(p);
    v += 0.30 * noise(p * 2.13 + vec3(1.7, 9.2, 3.1));
    v += 0.16 * noise(p * 4.31 + vec3(8.3, 2.8, 5.6));
    return v / 0.96;
}

float linearDepth(float z) {
    float n = u_near;
    float f = u_far;
    return (n * f) / (f - z * (f - n));
}

void main() {
    bool front = gl_FrontFacing;
    if (u_side < 0.5 && front) discard;
    if (u_side > 0.5 && !front) discard;

    vec3 dir = normalize(v_obj);
    vec3 seed = vec3(u_seed * 17.0, u_seed * 31.0, u_seed * 7.0);

    // Dissolve first so burnt-away fragments discard immediately
    float dn = fbm(dir * 3.8 + seed * 1.3 + vec3(0.0, -u_time * 0.5, 0.0));
    dn = clamp((dn - 0.18) / 0.64, 0.0, 1.0);
    float th = u_dissolve * 1.14 - 0.07;
    float keep = smoothstep(th, th + 0.055, dn);
    if (keep <= 0.002) discard;
    float burn = u_dissolve > 0.001 ? (1.0 - smoothstep(th + 0.02, th + 0.16, dn)) : 0.0;

    // Spin & swirl coordinates around the 3D sphere
    float ang = u_time * u_spin;
    float ca = cos(ang), sa = sin(ang);
    vec3 rdir = vec3(dir.x * ca - dir.z * sa, dir.y, dir.x * sa + dir.z * ca);

    // Diagonal energetic swirl on charge (lower swirlY), furious horizontal boiling streaks on explosion (higher swirlY)
    float twist = (u_swirlY < 5.0) ? (rdir.y * 1.25) : (rdir.y * 0.18);
    float ct = cos(twist), st = sin(twist);
    vec3 sdir = vec3(rdir.x * ct - rdir.z * st, rdir.y, rdir.x * st + rdir.z * ct);

    vec3 q = vec3(sdir.x * u_swirlX, sdir.y * u_swirlY, sdir.z * u_swirlX) + seed;
    vec3 warp = vec3(noise(q + vec3(-u_time * 2.2, -u_time * 1.2, 0.0)),
                     noise(q + vec3(5.2, 1.3 - u_time * 1.6, 2.1)),
                     noise(q + vec3(1.7, 9.2, u_time * 1.5)));
    float plasma = fbm(q * 1.45 + warp * 1.85 + vec3(-u_time * 1.6, -u_time * 1.1, 0.0));
    float fineStreak = noise(vec3(sdir.x * u_swirlX * 2.6, sdir.y * u_swirlY * 2.4, sdir.z * u_swirlX * 2.6)
                             + warp * 1.4 + vec3(-u_time * 3.0, 0.0, 0.0));

    // Perturb geometric normal with local noise gradient for bumpy 3D spherical lighting
    vec3 n = normalize(v_normal);
    if (!front) n = -n;
    vec3 v = normalize(-v_viewPos);
    float bumpX = noise(q * 2.8 + vec3(0.16, 0.0, 0.0)) - noise(q * 2.8 - vec3(0.16, 0.0, 0.0));
    float bumpY = noise(q * 2.8 + vec3(0.0, 0.16, 0.0)) - noise(q * 2.8 - vec3(0.0, 0.16, 0.0));
    vec3 nb = normalize(n + vec3(bumpX, bumpY, 0.0) * (0.42 + u_displace * 7.0));

    float ndv = clamp(abs(dot(n, v)), 0.0, 1.0);
    float ndvB = clamp(abs(dot(nb, v)), 0.0, 1.0);
    float edge = 1.0 - ndv;
    float edgeB = 1.0 - ndvB;
    float lit3d = clamp(dot(nb, normalize(vec3(0.25, 0.55, 0.80))) * 0.5 + 0.5, 0.0, 1.0);

    // Rich anime hue-shifted palette for EVERY DBC colour (yellow -> blazing yellow -> fiery orange -> red-orange!)
    vec3 col = u_color.rgb;
    float peak = max(col.r, max(col.g, col.b));
    float bright = smoothstep(0.03, 0.28, peak);
    vec3 cNorm = col / max(peak, 0.001);
    float yellow = clamp(min(cNorm.r, cNorm.g) - cNorm.b, 0.0, 1.0);

    vec3 hotCol = mix(vec3(0.92), mix(col, vec3(1.0, 1.0, 0.90), 0.82), bright);
    vec3 midCol = mix(vec3(0.05), mix(col * 1.15, vec3(1.0, 0.90, 0.06), yellow * 0.65), bright);
    vec3 deepNat = pow(max(cNorm, vec3(0.001)), vec3(2.4)) * peak;
    vec3 deepCol = mix(vec3(0.012), mix(deepNat, vec3(1.0, 0.48, 0.02), yellow * 0.92), bright);
    vec3 coronaNat = pow(max(cNorm, vec3(0.001)), vec3(4.0)) * peak;
    vec3 coronaCol = mix(vec3(0.45), mix(coronaNat, vec3(0.98, 0.15, 0.01), yellow * 0.95), bright);

    // High-contrast anime cel-shaded horizontal boiling plasma bands
    float heat = clamp(u_heat, 0.0, 1.0);
    float energy = plasma * 0.64 + fineStreak * 0.26 + v_disp * 0.20 + (lit3d - 0.50) * 0.26 + heat * 0.22 - pow(edge, 2.2) * 0.30;
    float bandMid = smoothstep(0.35, 0.42, energy);
    float bandHot = smoothstep(0.60, 0.66, energy);
    float bandPeak = smoothstep(0.74, 0.80, energy);

    vec3 surface = mix(deepCol, midCol, bandMid);
    surface = mix(surface, hotCol, bandHot * 0.78 + bandPeak * 0.22);

    float rimPow = pow(edgeB, 2.8);
    float hotRim = pow(edge, 5.5);
    vec3 emit;
    float cover;
    if (u_coronaOnly > 0.5) {
        // Tight blazing fiery red-orange outer heat halo (pure emissive glow, no translucent ghost bubble!)
        float halo = pow(edge, 3.2) * (1.0 - smoothstep(0.86, 1.0, edge)) * (0.55 + 0.65 * fineStreak);
        emit = mix(coronaCol, deepCol, 0.25 * plasma) * halo * u_rim;
        cover = halo * u_density;
    } else {
        emit = surface * (0.85 + 0.32 * lit3d)
             + coronaCol * (rimPow * 1.05 + hotRim * 1.45) * u_rim
             + hotCol * heat * (0.35 + 0.45 * bandHot)
             + mix(deepCol, hotCol, 0.55) * burn * 2.5;
        // Charge clears center so caster silhouetted inside reads clearly; explosion stays dense boiling 3D mass
        float centerHole = 1.0 - u_centerClear * pow(ndv, 1.55) * (1.0 - 0.50 * bandHot);
        cover = u_density * centerHole * (0.82 + 0.18 * bandMid) + rimPow * 0.38 + burn * 0.25;
    }

    float side = front ? 1.0 : 0.68;
    float inside = clamp(v_inside, 0.0, 1.0);
    float innerEmit = mix(1.0, u_inner, inside);
    float innerCover = mix(1.0, u_inner * 0.72, inside);
    float clear = front ? clamp(v_clear, 0.0, 1.0) : 1.0;

    float contact = 0.0;
    float fade = 1.0;
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        vec2 uv = gl_FragCoord.xy / u_screenResolution;
        float delta = linearDepth(texture2D(u_depthTexture, uv).r) - linearDepth(gl_FragCoord.z);
        fade = smoothstep(0.0, u_fadeDistance * 0.35, delta);
        contact = 1.0 - smoothstep(0.0, u_fadeDistance, max(delta, 0.0));
    }

    float k = keep * side * clear * fade;
    emit *= k * innerEmit;
    cover *= k * innerCover;
    if (u_coronaOnly < 0.5) {
        emit += mix(coronaCol, hotCol, 0.45) * contact * 0.85 * keep * clear * innerEmit;
        cover += contact * 0.18 * keep * clear * innerCover;
    }

    float a = clamp(u_color.a, 0.0, 1.0);
    gl_FragColor = vec4(emit * a, clamp(cover * a, 0.0, 0.95));
}
