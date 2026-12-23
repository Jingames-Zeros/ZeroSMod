#version 120

// Sparking! Zero style Kamehameha beam body (ki_wave_beam):
// Works on BEAM_TUBE (aligned along +Z from z=0 tail to z=1 head, u around, v along).
// Passes view-space normal/dir and local coordinates so the fragment shader renders
// cel-shaded streaming plasma, dark anime contrast edges, and beaded-chain dissolution.

varying vec2 v_uv;
varying vec3 v_normal;
varying vec3 v_viewDir;
varying vec3 v_localPos;

uniform float u_time;
uniform float u_dissolve;

void main() {
    vec3 pos = gl_Vertex.xyz;
    float d = clamp(u_dissolve, 0.0, 1.0);

    // Slight energetic breathing while active; pinches radially when dissolving into beads
    float pulse = 1.0 + 0.05 * sin(u_time * 24.0 + gl_MultiTexCoord0.x * 6.2831);
    float pinch = mix(pulse, 0.52, d * 0.85);
    pos.xy *= pinch;

    vec4 viewPos = gl_ModelViewMatrix * vec4(pos, 1.0);
    v_uv = gl_MultiTexCoord0.xy;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    v_viewDir = normalize(-viewPos.xyz);
    v_localPos = gl_Vertex.xyz;

    gl_Position = gl_ProjectionMatrix * viewPos;
}
