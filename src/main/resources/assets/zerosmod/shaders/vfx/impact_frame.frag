#version 120

varying vec2 v_texCoord;

uniform sampler2D u_texture;
uniform int u_mode; // 0 = MANGA_BW, 1 = NEGATIVE_INVERT, 2 = HAKAI_PURPLE, 3 = FOCUS_LINES, 4 = HATCHED_STAR, 5 = FLASH_WHITE
uniform vec2 u_resolution;
uniform float u_time;
uniform float u_seed;
uniform vec2 u_focus;   // Center of impact in screen UV [0..1]
uniform float u_jitter; // Vibration amplitude in pixels

// Dave Hoskins / PCG pseudo-random generator
float impactHash(float a, float b) {
    vec2 p = fract(vec2(a, b) * vec2(0.1031, 0.1030));
    p += dot(p, p.yx + 33.33);
    return fract((p.x + p.y) * p.x);
}

// Needle coverage function for crisp anti-aliased manga lines
float impactNeedle(float halfWidth, float dist, float px) {
    return clamp((halfWidth - dist) / max(px, 0.0001) + 0.5, 0.0, 1.0);
}

// Manga 集中線 (Focus Lines / Saturated Lines)
float impactFocusLines(vec2 p, float seed, float px) {
    const float N = 260.0;
    const float BUNDLE = 6.0;
    float r = length(p);
    float a = (atan(p.y, p.x) / 6.2831853 + 0.5) * N;
    float ink = 0.0;

    for (int k = -1; k <= 1; k++) {
        float c = mod(floor(a) + float(k), N);
        float bundle = impactHash(floor(c / BUNDLE), seed + 1.13);
        if (impactHash(c, seed + 2.71) > (0.28 + bundle * 0.65)) continue;

        float d = a - (c + 0.5 + (impactHash(c, seed + 3.14) - 0.5) * 0.85);
        d -= N * floor(d / N + 0.5);

        // Inner clearance radius keeps the center subject clearly visible
        float inner = 0.06 + 0.32 * pow(impactHash(c, seed + 4.56), 2.0);
        float outer = inner + 0.40 + 1.2 * impactHash(c, seed + 5.78);
        float spread = 0.003 + 0.011 * impactHash(c, seed + 6.91);

        float needleWidth = spread * min(r - inner, 0.35 * (outer - r));
        float needleDist = abs(d) * (6.2831853 / N) * r;
        ink = max(ink, impactNeedle(needleWidth, needleDist, px));
    }
    return ink;
}

// Flash star at the impact focus point
vec2 impactStar(vec2 p, float seed, float size, float px) {
    const float N = 24.0;
    float r = length(p);
    float a = (atan(p.y, p.x) / 6.2831853 + 0.5) * N;
    float spikes = 0.0;

    for (int k = -1; k <= 1; k++) {
        float c = mod(floor(a) + float(k), N);
        float d = a - (c + 0.5 + (impactHash(c, seed + 7.1) - 0.5) * 0.6);
        d -= N * floor(d / N + 0.5);

        float len = size * (1.3 + 2.4 * pow(impactHash(c, seed + 8.3), 2.0));
        float halfWidth = size * 0.20 * clamp((len - r) / max(len - 0.6 * size, 0.001), 0.0, 1.0);
        float spikeDist = abs(d) * (6.2831853 / N) * r;
        spikes = max(spikes, impactNeedle(halfWidth, spikeDist, px));
    }
    return vec2(impactNeedle(size, r, px), spikes);
}

// Anamorphic horizontal & vertical cross flare through the focus
float impactCross(vec2 p, float size, float px) {
    float across = max(px, size * 0.12 * exp(-2.2 * abs(p.x)));
    float down   = max(px, size * 0.12 * exp(-2.8 * abs(p.y)));
    return max(impactNeedle(across, abs(p.y), px), impactNeedle(down, abs(p.x), px));
}

void main() {
    vec2 res = (u_resolution.x > 1.0 && u_resolution.y > 1.0) ? u_resolution : vec2(1920.0, 1080.0);
    vec2 aspect = vec2(res.x / res.y, 1.0);
    float px = 1.0 / res.y;

    float seed = (u_seed > 0.0) ? u_seed : floor(u_time * 24.0);
    float jitterAmt = (u_jitter > 0.0) ? u_jitter : 2.5;

    // Sakurai-style screen vibration jitter during hitstop
    vec2 shake = (vec2(impactHash(seed, 11.0), impactHash(seed, 23.0)) - 0.5) * (2.0 * jitterAmt) / res;
    vec2 uv = clamp(v_texCoord - shake, 0.0, 1.0);

    vec4 color = texture2D(u_texture, uv);
    float luma = dot(color.rgb, vec3(0.299, 0.587, 0.114));

    vec2 focus = (length(u_focus) > 0.001) ? u_focus : vec2(0.5, 0.5);
    vec2 p = (uv - focus) * aspect;

    if (u_mode == 0) {
        // MANGA B&W: extreme ink contrast and pure white
        float ink = step(0.48, luma);
        gl_FragColor = vec4(vec3(ink), 1.0);
    } else if (u_mode == 1) {
        // NEGATIVE INVERT: spectral colour inversion
        vec3 inv = clamp(1.0 - color.rgb, 0.0, 1.0);
        // Saturation and contrast boosted for heavy impacts
        float invLuma = dot(inv, vec3(0.299, 0.587, 0.114));
        inv = mix(vec3(invLuma), inv, 1.35) * 1.15;
        gl_FragColor = vec4(inv, 1.0);
    } else if (u_mode == 2) {
        // HAKAI PURPLE: abyssal black void with magenta neon coronas
        vec3 darkVoid = vec3(0.02, 0.001, 0.04);
        vec3 hakaiNeon = vec3(1.0, 0.05, 0.85);
        float t = smoothstep(0.35, 0.85, luma);
        vec3 finalColor = mix(darkVoid, hakaiNeon, t);
        if (luma > 0.90) {
            finalColor = vec3(1.0, 0.95, 1.0);
        }
        gl_FragColor = vec4(finalColor, 1.0);
    } else if (u_mode == 3) {
        // FOCUS LINES: manga speed lines converging on the impact centre
        float lines = impactFocusLines(p, seed, px);
        // Black ink drawing on white paper with the subject's luma contrast
        float paper = 1.0;
        float v = mix(paper, 0.0, lines);
        // High-intensity subject visible in pure white through the lines
        if (luma > 0.65) v = 1.0;
        gl_FragColor = vec4(vec3(v), 1.0);
    } else if (u_mode == 4) {
        // HATCHED_STAR: central flash star with an anamorphic cross and focus lines
        float lines = impactFocusLines(p, seed, px);
        vec2 star = impactStar(p, seed, 0.05, px);
        float cross = impactCross(p, 0.05, px);

        float starSpikes = max(star.y, cross);
        // White ink drawing on a black background
        float v = max(lines * 0.75, starSpikes);
        v = max(v, star.x); // Solid white central star core

        vec3 starCol = mix(vec3(0.0), vec3(1.0, 1.0, 1.0), v);
        // Subtle golden tint at the star core
        if (star.x > 0.5) starCol = vec3(1.0, 0.96, 0.88);
        gl_FragColor = vec4(starCol, 1.0);
    } else {
        // FLASH_WHITE: blinding pure white flash
        gl_FragColor = vec4(1.0, 1.0, 1.0, 1.0);
    }
}
