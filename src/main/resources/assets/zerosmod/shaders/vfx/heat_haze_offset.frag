#version 120


uniform vec2 u_screenSize;
uniform float u_time;
uniform float u_strength;
uniform float u_falloffPower;
uniform int u_shape; // 0 = SPHERE, 1 = CUBE, 2 = CYLINDER
uniform float u_noiseSpeed;
uniform float u_noiseScale;
uniform vec3 u_scale;
uniform vec3 u_tintColor;
uniform float u_tintAlpha;

varying vec3 v_localPos;
varying vec3 v_normal;
varying vec3 v_objNormal;
varying vec3 v_viewDir;
varying vec2 v_screenUV;
varying vec2 v_centerUV;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2D(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);

    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));

    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm2D(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 3; i++) {
        v += a * noise2D(p);
        p = rot * p * 2.0;
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 norm = normalize(v_normal);
    vec3 view = normalize(v_viewDir);
    vec3 objN = abs(v_objNormal);

    float r = 0.0;

    if (u_shape == 0) {
        // SPHERE: projected Euclidean radius
        float ndv = clamp(abs(dot(norm, view)), 0.0, 1.0);
        r = sqrt(clamp(1.0 - ndv * ndv, 0.0, 1.0));
    } else if (u_shape == 1) {
        // CUBE: Chebyshev distance on the face plane, oriented in object space
        vec3 p = abs(v_localPos * 2.0);
        if (objN.x >= objN.y && objN.x >= objN.z) {
            r = max(p.y, p.z);
        } else if (objN.y >= objN.x && objN.y >= objN.z) {
            r = max(p.x, p.z);
        } else {
            r = max(p.x, p.y);
        }
    } else {
        // CYLINDER: radial distance on the XZ plane with vertical limits in Y
        vec3 p = v_localPos * 2.0;
        if (objN.y > 0.5) {
            // Base or top of the cylinder
            r = length(p.xz);
        } else {
            // Side surface of the cylinder
            float ndv = clamp(abs(dot(norm, view)), 0.0, 1.0);
            float rRadial = sqrt(clamp(1.0 - ndv * ndv, 0.0, 1.0));
            float rY = abs(p.y);
            r = max(rRadial, rY);
        }
    }

    r = clamp(r, 0.0, 1.0);

    // Decay exponent from centre to edge: Falloff(r) = max(0.0, 1.0 - (r/R)^p)
    float pVal = (u_falloffPower > 0.01) ? u_falloffPower : 2.0;
    float falloff = max(0.0, 1.0 - pow(r, pVal));

    vec2 screenUV = gl_FragCoord.xy / u_screenSize;

    float nScale = (u_noiseScale > 0.01) ? u_noiseScale : 4.0;
    float nSpeed = (u_noiseSpeed > 0.01) ? u_noiseSpeed : 2.5;

    // Upward scrolling typical of hot-air convection
    vec2 waveUV = screenUV * nScale * 3.0;
    waveUV.y -= u_time * nSpeed;

    // Two FBM noise octaves for turbulent micro-ripples
    float wave1 = fbm2D(waveUV);
    float wave2 = fbm2D(waveUV * 1.6 + vec2(4.3, 7.9) - vec2(0.0, u_time * nSpeed * 0.4));
    vec2 disp = vec2(wave1 - 0.5, wave2 - 0.5) * 2.0;

    // u_strength is in "natural units": 1.0 is about a 20px max offset at 1920px width.
    // The 0.015 factor maps the +-1.0 range of disp to reasonable UV offsets.
    float amp = max(u_strength, 0.0) * 0.015;
    vec2 distortion = disp * amp * falloff;

    // Single distortion pass: only the offset is written (target 2), summed with the others
    gl_FragData[0] = vec4(0.0, 0.0, 0.0, 1.0); // alpha 1: Minecraft's alpha test reads target 0 (additive: adds no colour)
    gl_FragData[1] = vec4(0.0);
    gl_FragData[2] = vec4(distortion, 0.0, 1.0);
}
