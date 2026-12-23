#version 120

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;

uniform float u_time;
uniform vec4 u_color;

void main() {
    vec3 normal = normalize(v_normal);
    vec3 viewDir = normalize(v_viewDir);

    float ndv = clamp(dot(normal, viewDir), 0.0, 1.0);
    // Inverted incandescent rim (inverted Fresnel for an anime outline)
    float rim = 1.0 - ndv;
    rim = pow(rim, 2.2);

    // High-frequency surface electric micro-pulse (anime shimmer)
    float flicker = sin(u_time * 18.0) * 0.08 + 0.92;

    // Sharp cel shading of the body silhouette
    float rimBand = smoothstep(0.35, 0.40, rim);

    // Palette: golden/bright interior, blinding warm white outer edge
    vec3 innerColor = u_color.rgb;
    vec3 edgeColor = vec3(1.0, 1.0, 0.9);

    vec3 finalColor = mix(innerColor, edgeColor, rimBand) * flicker * 1.5;
    float alpha = clamp((rim * 1.6 + 0.35) * u_color.a, 0.0, 1.0);

    gl_FragColor = vec4(finalColor, alpha);
}
