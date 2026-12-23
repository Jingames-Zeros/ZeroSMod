#version 120

varying vec2 v_texCoord;
varying vec3 v_localPos;

uniform float u_time;
uniform float u_progress;
uniform vec4 u_color;
uniform vec3 u_hotCoreColor;
uniform float u_bloomMultiplier;

void main() {
    vec2 q = v_texCoord * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) discard;

    float progress = clamp(u_progress, 0.0, 1.0);
    float heat = 1.0 - progress;

    // White-hot core disc + exponential soft bloom halo
    float disc = 1.0 - smoothstep(0.20, 0.28, r);
    float bloom = exp(-r * r * 9.0) * (1.0 - smoothstep(0.7, 1.0, r));

    vec3 hotCore = (length(u_hotCoreColor) > 0.01) ? u_hotCoreColor : vec3(1.0, 1.0, 1.0);
    vec3 bloomCol = u_color.rgb;

    vec3 col = mix(bloomCol, hotCore, exp(-r * r * 50.0)) * disc * 2.2 + bloomCol * bloom * 1.4;

    float bMult = (u_bloomMultiplier > 0.1) ? u_bloomMultiplier : 2.0;
    col *= bMult * (0.35 + 0.65 * heat);

    float alpha = clamp(disc + bloom * 0.8, 0.0, 1.0) * (1.0 - smoothstep(0.85, 1.0, progress)) * u_color.a;
    if (alpha < 0.01) discard;

    gl_FragColor = vec4(col, alpha);
}
