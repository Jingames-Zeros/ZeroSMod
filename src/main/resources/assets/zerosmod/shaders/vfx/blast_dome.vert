#version 120

varying vec2 v_texCoord;
varying vec3 v_normal;
varying vec3 v_viewDir;
varying vec3 v_localPos;

uniform float u_time;
uniform float u_progress;
uniform float u_billow;
uniform float u_noiseScale;

// Dave Hoskins sin-free 3D hash
float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float noise3D(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash31(i + vec3(0.0,0.0,0.0)), hash31(i + vec3(1.0,0.0,0.0)), f.x),
            mix(hash31(i + vec3(0.0,1.0,0.0)), hash31(i + vec3(1.0,1.0,0.0)), f.x), f.y),
        mix(mix(hash31(i + vec3(0.0,0.0,1.0)), hash31(i + vec3(1.0,0.0,1.0)), f.x),
            mix(hash31(i + vec3(0.0,1.0,1.0)), hash31(i + vec3(1.0,1.0,1.0)), f.x), f.y),
        f.z
    );
}

float fbm3D(vec3 p) {
    float v = 0.0;
    v += noise3D(p) * 0.50; p *= 2.02;
    v += noise3D(p) * 0.25; p *= 2.03;
    v += noise3D(p) * 0.125;
    return v;
}

void main() {
    v_texCoord = gl_MultiTexCoord0.xy;
    vec3 norm = normalize(gl_NormalMatrix * gl_Normal);
    v_normal = norm;

    vec4 pos = gl_Vertex;
    vec3 pNorm = (length(pos.xyz) > 0.001) ? normalize(pos.xyz) : vec3(0.0, 1.0, 0.0);

    // Billow displacement: bubbles and pulses along sphere normals
    float billowAmt = (u_billow > 0.001) ? u_billow : 0.16;
    float nScale = (u_noiseScale > 0.1) ? u_noiseScale * 0.5 : 1.8;
    float billow = fbm3D(pNorm * nScale + vec3(0.0, -u_time * 0.8, u_time * 0.5));
    pos.xyz += pNorm * (billowAmt * (billow - 0.5) * 2.0);

    v_localPos = pos.xyz;
    vec4 viewPos = gl_ModelViewMatrix * pos;
    v_viewDir = normalize(-viewPos.xyz);

    gl_Position = gl_ModelViewProjectionMatrix * pos;
}
