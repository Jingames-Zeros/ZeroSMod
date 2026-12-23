#version 120

varying vec2 v_texCoord;

uniform sampler2D u_texture;
uniform vec2 u_texelSize;
uniform float u_radius;

void main() {
    vec2 uv = v_texCoord;
    vec2 t = u_texelSize * u_radius;

    // 3x3 Tent filter (Jimenez / Call of Duty upsampling)
    vec3 r = texture2D(u_texture, uv).rgb * 4.0;
    r += (texture2D(u_texture, uv + vec2(t.x, 0.0)).rgb +
          texture2D(u_texture, uv - vec2(t.x, 0.0)).rgb +
          texture2D(u_texture, uv + vec2(0.0, t.y)).rgb +
          texture2D(u_texture, uv - vec2(0.0, t.y)).rgb) * 2.0;

    r += texture2D(u_texture, uv + t).rgb +
         texture2D(u_texture, uv - t).rgb +
         texture2D(u_texture, uv + vec2(t.x, -t.y)).rgb +
         texture2D(u_texture, uv + vec2(-t.x, t.y)).rgb;

    gl_FragColor = vec4(r * (1.0 / 16.0), 1.0);
}
