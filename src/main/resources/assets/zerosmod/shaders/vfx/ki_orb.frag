#version 120

// Ki sphere: a turning ball of energy, a burning limb and a corona of rays.
// Coloured ki has a white heart; dark ki is an eclipse, almost black with violet smoke inside.

varying vec3 v_pos;
varying vec3 v_centre;
varying float v_radius;

uniform sampler2D u_depthTexture;
uniform vec2 u_screenResolution;
uniform float u_near;
uniform float u_far;
uniform float u_fadeDistance;
uniform sampler3D u_noise3D;

uniform float u_time;
uniform vec4 u_color;

// Radius of the ball relative to the mesh (1 / SHELL of ki_orb.vert)
const float BALL = 0.50;

const vec3 ECLIPSE_HOT = vec3(1.0, 0.97, 0.94);
const vec3 ECLIPSE_COOL = vec3(0.40, 0.26, 0.98);

float linearizeDepth(float z, float n, float f) {
    return (n * f) / (f - z * (f - n));
}

float noise3(vec3 p) {
    return texture3D(u_noise3D, p).r;
}

// Turns a view-space point of the ball into object space and spins it, so the pattern is fixed to the ball
vec3 onBall(vec3 s, float angle) {
    vec3 o = normalize(s * gl_NormalMatrix);
    float c = cos(angle), n = sin(angle);
    return vec3(o.x * c - o.z * n, o.y, o.x * n + o.z * c);
}

// k: distance from the centre of the disc (1 = edge); sheen: soft light from the upper left
vec3 darkBody(vec3 s, float k, float sheen) {
    vec3 o = onBall(s, u_time * 0.5);
    float n1 = noise3(o * 0.30 + vec3(0.0, u_time * 0.05, 0.0));
    float n2 = noise3(o * 0.72 + n1 * 0.35);
    float smoke = smoothstep(0.42, 0.78, n1 * 0.5 + n2 * 0.5);
    float curve = pow(k, 3.5);
    return ECLIPSE_COOL * (0.020 + 0.17 * curve + smoke * (0.10 + 0.22 * curve) + 0.085 * sheen);
}

// z: how much the surface faces the viewer (1 = centre)
vec3 colouredBody(vec3 s, float z, vec3 ki) {
    vec3 o = onBall(s, u_time * 0.9);
    float n1 = noise3(o * 0.21 + vec3(0.0, u_time * 0.09, 0.0));
    float n2 = noise3(o * 0.40 + n1 * 0.60 - vec3(0.0, u_time * 0.12, 0.0));
    float flow = smoothstep(0.28, 0.74, n1 * 0.5 + n2 * 0.5);
    float vein = pow(1.0 - min(abs(n2 - 0.5) * 5.0, 1.0), 2.0);

    // The bloom washes colours out, so start from a richer one; white ki is shaded with a cold blue instead
    float top = max(ki.r, max(ki.g, ki.b));
    vec3 pure = ki / max(top, 0.001);
    float grey = min(pure.r, min(pure.g, pure.b));
    float white = smoothstep(0.80, 1.0, grey);
    pure = max(pure - grey * 0.45 * (1.0 - white), 0.0);
    vec3 deep = mix(pow(pure, vec3(1.7)) * vec3(0.50, 0.36, 0.58), vec3(0.34, 0.40, 0.62), white) * top;

    float heat = z * 0.80 + (flow - 0.5) * 0.44;
    vec3 col = mix(deep, pure * 0.92 * top, smoothstep(-0.08, 0.56, heat));
    col = mix(col, mix(ki, vec3(1.0), 0.62), vein * 0.28 * smoothstep(0.05, 0.40, z));
    col = mix(col, vec3(1.0), smoothstep(0.60, 0.76, heat));

    // Soft light of the heart, over the pattern
    return col + max(0.0, 1.0 - (1.0 - z * z) * 3.6) * 0.65;
}

void main() {
    // View ray (the camera is the origin) against the ball
    vec3 ray = normalize(v_pos);
    if (dot(v_pos - v_centre, ray) <= 0.0) {
        discard;   // the far half of the mesh is enough and is there also from inside it
    }
    vec3 view = -ray;
    float along = dot(v_centre, ray);
    vec3 off = (ray * along - v_centre) / v_radius;   // from the centre to the closest point of the ray, in ball radii
    float miss = length(off);
    float k = min(miss, 1.0);
    float z = sqrt(max(0.0, 1.0 - k * k));
    float rho = miss * BALL;
    float disc = 1.0 - smoothstep(BALL - 0.010, BALL + 0.012, rho);

    // How deep the camera is inside the ball: there it is only a veil, never an opaque screen
    float inside = 1.0 - length(v_centre) / v_radius;
    if (inside > 0.0) {
        disc *= mix(1.0, 0.35, smoothstep(0.0, 0.25, inside)) * smoothstep(0.0, 0.3, along / v_radius + z);
    } else if (along <= 0.0) {
        disc = 0.0;
    }

    // Position on the disc the viewer sees
    vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), view));
    vec3 up = cross(view, right);
    vec2 p = vec2(dot(off, right), dot(off, up));
    vec2 dir = p / max(length(p), 0.0001);

    vec3 ki = u_color.rgb;
    float bright = smoothstep(0.04, 0.25, max(ki.r, max(ki.g, ki.b)));

    // Light around the ball: rays, thin limb and a bright spot that travels along it
    float h = clamp((rho - BALL) / (1.0 - BALL), 0.0, 1.0);
    float wide = noise3(vec3(dir * 0.22, h * 0.10 + u_time * 0.10));
    float fine = noise3(vec3(dir * 0.75 + 0.37, h * 0.16 + u_time * 0.32));
    float thin = noise3(vec3(dir * 1.70 + 0.11, h * 0.10 + u_time * 0.22));
    float rays = smoothstep(0.30, 0.72, wide * 0.42 + fine * 0.36 + thin * 0.22);
    float corona = exp(-h / (0.035 + 0.42 * rays * rays * rays)) * (1.0 - h) * (1.0 - h) * (0.22 + 0.85 * rays);
    float edge = (rho - BALL - 0.003) / 0.0085;
    float limb = exp(-edge * edge) * (0.35 + 0.9 * rays);
    float a = u_time * 0.45 + 0.8;
    float spot = pow(max(dot(dir, vec2(cos(a), sin(a))), 0.0), 90.0) * exp(-abs(rho - BALL - 0.01) / 0.060);
    float light = (corona * 0.95 + limb * mix(1.2, 1.1, bright) + spot * mix(1.7, 1.3, bright))
            * smoothstep(BALL - 0.035, BALL + 0.004, rho) * smoothstep(0.0, 0.5, along / v_radius);

    vec3 cool = mix(ECLIPSE_COOL, ki, bright);
    vec3 hot = mix(ECLIPSE_HOT, mix(ki, vec3(1.0), 0.88), bright);
    vec3 burn = mix(cool, hot, clamp(limb * 0.9 + spot + corona * 1.1 - 0.35, 0.0, 1.0));

    vec3 body = vec3(0.0);
    if (disc > 0.0) {
        vec3 s = off + view * z;
        if (bright < 1.0) {
            float sheen = pow(max(dot(s, normalize(right * -0.45 + up * 0.62 + view * 0.64)), 0.0), 5.0);
            body = darkBody(s, k, sheen) + ECLIPSE_HOT * light;
        }
        if (bright > 0.0) {
            body = mix(body, mix(colouredBody(s, z, ki), burn, clamp(light, 0.0, 1.0)), bright);
        }
    }

    vec3 finalColor = mix(burn * max(light, 0.55), body, disc);
    float alpha = max(disc, clamp(light, 0.0, 1.0)) * u_color.a;

    // Depth of the ball, not of the mesh: blocks and entities cut it where they really touch it
    float t = max(along - z * v_radius, 0.0);
    vec4 clip = gl_ProjectionMatrix * vec4(ray * t, 1.0);
    float depth = clip.w > u_near ? clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0) : 0.0;
    gl_FragDepth = depth;

    // Soft depth fading: removes hard intersections with blocks
    if (u_fadeDistance > 0.001 && u_screenResolution.x > 0.0) {
        float sceneZ = linearizeDepth(texture2D(u_depthTexture, gl_FragCoord.xy / u_screenResolution).r, u_near, u_far);
        alpha *= smoothstep(0.0, 1.0, (sceneZ - linearizeDepth(depth, u_near, u_far)) / u_fadeDistance);
    }

    if (alpha < 0.015) {
        discard;
    }

    gl_FragColor = vec4(finalColor, alpha);
}
