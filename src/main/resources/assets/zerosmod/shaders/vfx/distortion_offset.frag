#version 120
// Shock ring for the single distortion pass: offset + a little light on the crest.

varying vec2 v_texCoord;
varying vec3 v_normal;

uniform float u_strength;
uniform float u_progress;

void main() {
    float ringProfile = sin(clamp(v_texCoord.y, 0.0, 1.0) * 3.14159);
    ringProfile = ringProfile * ringProfile;
    float fade = 1.0 - u_progress;
    vec2 distortion = v_normal.xz * u_strength * ringProfile * fade;

    gl_FragData[0] = vec4(vec3(0.25, 0.28, 0.35) * ringProfile * fade * 0.6, 1.0);
    gl_FragData[1] = vec4(0.0);
    gl_FragData[2] = vec4(distortion, 0.0, 1.0);
}
