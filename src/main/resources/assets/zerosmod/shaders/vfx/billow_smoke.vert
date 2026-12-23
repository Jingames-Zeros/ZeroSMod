#version 120

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;
varying vec3 v_localPos;
varying vec3 v_lobe;

uniform float u_time;
uniform float u_progress;

float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

// 3D Voronoi / Cellular distance
vec2 voronoi3D(vec3 p) {
    vec3 n = floor(p);
    vec3 f = fract(p);
    float minDist = 8.0;
    float secondDist = 8.0;
    for (int k = -1; k <= 1; k++) {
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                vec3 g = vec3(float(i), float(j), float(k));
                vec3 o = vec3(hash31(n + g), hash31(n + g + vec3(13.5, 13.5, 13.5)), hash31(n + g + vec3(27.8, 27.8, 27.8)));
                vec3 r = g + o - f;
                float d = dot(r, r);
                if (d < minDist) {
                    secondDist = minDist;
                    minDist = d;
                } else if (d < secondDist) {
                    secondDist = d;
                }
            }
        }
    }
    return vec2(sqrt(minDist), sqrt(secondDist));
}

void main() {
    v_texCoord = gl_MultiTexCoord0.xy;
    vec4 pos = gl_Vertex;
    vec3 p = (length(pos.xyz) > 0.001) ? normalize(pos.xyz) : vec3(0.0, 1.0, 0.0);

    // Lobes boiling and drifting across the sphere as it expands
    vec3 boil = vec3(0.0, u_progress * 0.6, u_progress * 0.35);
    vec2 vLarge = voronoi3D(p * 2.2 + boil);
    vec2 vFine  = voronoi3D(p * 4.5 - boil * 1.5);

    float largeLobe = sqrt(max(1.0 - vLarge.x * vLarge.x * 1.25, 0.0));
    float fineLobe  = sqrt(max(1.0 - vFine.x * vFine.x * 1.25, 0.0));

    // Dome bulge displacement
    float bulge = 0.45;
    float h = 1.0 + bulge * (largeLobe - 0.5 + 0.35 * (fineLobe - 0.5));
    pos.xyz = p * h;

    v_localPos = pos.xyz;
    v_lobe = vec3(largeLobe, fineLobe, vLarge.y - vLarge.x);

    vec3 norm = normalize(gl_NormalMatrix * (p * 0.8 + normalize(pos.xyz) * 0.2));
    v_normal = norm;

    vec4 viewPos = gl_ModelViewMatrix * pos;
    v_viewDir = normalize(-viewPos.xyz);

    gl_Position = gl_ModelViewProjectionMatrix * pos;
}
