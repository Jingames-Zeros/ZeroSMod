#version 120

// Energy coiling around a beam (Special Beam Cannon): ribbons that wind along a tube (u around, v along)
// and scroll towards the head. Drawn in a darker shade of the attack colour, brighter along the middle of each
// ribbon, softer on the far side of the tube and at the silhouette, faded at both ends.
//   u_len    tube length in its own radius units' scale (the effect passes lenN)
//   u_turns  turns per length unit, u_strands ribbons, u_width ribbon width (0..1 of a turn),
//   u_speed  scroll speed, u_shade colour multiplier (< 1 = darker than the attack)

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;

uniform vec4 u_color;
uniform float u_time;
uniform float u_len;
uniform float u_turns;
uniform float u_strands;
uniform float u_width;
uniform float u_speed;
uniform float u_shade;

void main() {
    float along = v_texCoord.y * u_len;
    float phase = v_texCoord.x * u_strands - along * u_turns + u_time * u_speed;
    float f = fract(phase);
    float w = clamp(u_width, 0.05, 0.95);
    float band = smoothstep(0.0, 0.12 * w, f) * (1.0 - smoothstep(0.55 * w, w, f));
    // brush strokes: the ribbon thins and thickens along its length
    float stroke = 0.7 + 0.3 * sin(along * 1.9 + v_texCoord.x * 6.2831 * 2.0 - u_time * 7.0);
    float centre = 1.0 - abs(f / w * 2.0 - 0.6);
    float ndv = abs(dot(normalize(v_normal), normalize(v_viewDir)));
    float rim = smoothstep(0.0, 0.35, ndv);
    float far = gl_FrontFacing ? 1.0 : 0.5;
    float ends = smoothstep(0.0, 0.04, v_texCoord.y) * (1.0 - smoothstep(0.96, 1.0, v_texCoord.y));
    vec3 c = u_color.rgb * u_shade;
    c = mix(c, u_color.rgb, clamp(centre, 0.0, 1.0) * 0.45);
    float a = band * stroke * rim * far * ends * u_color.a;
    gl_FragColor = vec4(c, a);
}
