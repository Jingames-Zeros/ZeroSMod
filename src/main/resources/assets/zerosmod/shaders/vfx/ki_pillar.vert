#version 120

// Rising ki light pillar (ki_pillar): a cylinder (radius 0.5, Y in [-0.5, 0.5]) with soft volumetric edges,
// upward-rushing energy streaks and a white-hot core. Caps are discarded in the fragment shader.
// v_inside is 1 when the camera is inside the column (caster in first person); v_clear softens the near wall
// right in front of the camera so the column never becomes an opaque wall.

varying vec3 v_normal;
varying vec3 v_viewPos;
varying vec3 v_obj;
varying vec3 v_axisDir;
varying float v_y;
varying float v_cap;
varying float v_inside;
varying float v_clear;

void main() {
    vec3 axisCentre = (gl_ModelViewMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    vec3 axisDir = normalize((gl_ModelViewMatrix * vec4(0.0, 1.0, 0.0, 0.0)).xyz);
    float rad = 0.5 * length((gl_ModelViewMatrix * vec4(1.0, 0.0, 0.0, 0.0)).xyz);
    vec3 toCam = -axisCentre;
    vec3 perp = toCam - axisDir * dot(toCam, axisDir);
    float axisDist = length(perp);

    v_axisDir = axisDir;
    v_inside = 1.0 - smoothstep(rad * 0.90, rad * 1.25, axisDist);
    v_clear = smoothstep(rad * 1.15, rad * 1.95 + 2.5, axisDist);
    v_y = gl_Vertex.y + 0.5;
    v_cap = abs(gl_Normal.y);
    v_obj = gl_Vertex.xyz;
    v_normal = normalize(gl_NormalMatrix * gl_Normal);
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    v_viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
