#version 120

uniform sampler2D u_screenTexture;
uniform vec2 u_screenSize;
uniform float u_strength;

varying vec2 v_quadUV;
varying vec2 v_screenUV;
varying vec2 v_centerUV;

void main() {
    // Quad coordinates centred between -0.5 and 0.5
    vec2 pQuad = v_quadUV - vec2(0.5);
    float distQuad = length(pQuad);

    // Outside the circle of gravitational influence (distQuad > 0.5): discard
    if (distQuad > 0.5) {
        discard;
    }

    // EVENT HORIZON:
    // The underlying 3D sphere (radius ~2.2 against a quad of scale 17.0 -> radius ~0.13)
    // Inside the event horizon: DISCARD!
    // This way the real 3D sphere below, with its phosphorescent white Fresnel halo,
    // is 100% visible without being covered by any flat 2D disc.
    float rHorizon = 0.13;
    if (distQuad < rHorizon) {
        discard;
    }

    // Relativistic deflection of Minecraft's background
    vec2 screenUV = gl_FragCoord.xy / u_screenSize;
    vec2 delta = screenUV - v_centerUV;

    // Aspect-ratio correction to avoid elliptical warping on widescreen displays
    float aspect = u_screenSize.x / max(1.0, u_screenSize.y);
    vec2 deltaAspect = delta;
    deltaAspect.x *= aspect;
    float distAspect = length(deltaAspect);

    if (distAspect < 0.0001) {
        discard;
    }

    // Light deflection direction (the singularity attracts photons,
    // so the background image is expanded outwards)
    vec2 dir = normalize(deltaAspect);
    dir.x /= aspect;

    // Soft gravity falloff towards the quad edge for an invisible blend
    float fade = 1.0 - smoothstep(0.30, 0.495, distQuad);

    // Einstein's relativistic deflection formula: ~ K / dist
    float normDist = (distQuad - rHorizon) / (0.50 - rHorizon);
    float bend = (u_strength * 0.045) / max(0.015, normDist) * fade;
    bend = min(bend, 0.12);

    vec2 uvShift = dir * bend;

    // Gravitational chromatic dispersion (relativistic optical aberration)
    float colR = texture2D(u_screenTexture, screenUV - uvShift * 1.035).r;
    float colG = texture2D(u_screenTexture, screenUV - uvShift * 1.000).g;
    float colB = texture2D(u_screenTexture, screenUV - uvShift * 0.965).b;
    vec3 color = vec3(colR, colG, colB);

    // Thin secondary Einstein photon ring
    float photonDist = abs(distQuad - 0.17);
    float photonRing = exp(-photonDist * 40.0) * 0.40 * fade;
    color += vec3(1.0, 0.98, 0.92) * photonRing;

    gl_FragColor = vec4(color, fade);
}
