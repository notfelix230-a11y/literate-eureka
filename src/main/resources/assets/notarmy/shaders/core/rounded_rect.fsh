#version 150

in vec2 vUV;

uniform vec2 u_Size;       // width, height in pixels
uniform float u_Radius;     // corner radius in pixels
uniform vec4 u_Color1;      // top-left color (rgba)
uniform vec4 u_Color2;      // top-right color
uniform vec4 u_Color3;      // bottom-right color
uniform vec4 u_Color4;      // bottom-left color
uniform float u_Softness;   // edge softness in pixels

out vec4 fragColor;

float roundedBoxSDF(vec2 p, vec2 b, float r) {
    return length(max(abs(p) - b + r, 0.0)) - r;
}

vec4 mix4(vec4 c1, vec4 c2, vec4 c3, vec4 c4, vec2 uv) {
    vec4 top = mix(c1, c2, uv.x);
    vec4 bottom = mix(c4, c3, uv.x);
    return mix(top, bottom, uv.y);
}

void main(){
    // vUV is 0..1 across our quad; convert to pixel space
    vec2 pos = vUV * u_Size;
    vec2 center = u_Size * 0.5;

    float dist = roundedBoxSDF(pos - center, center, u_Radius);
    float alpha = 1.0 - smoothstep(0.0, max(0.0001, u_Softness), dist);

    vec4 color = mix4(u_Color1, u_Color2, u_Color3, u_Color4, vUV);
    fragColor = vec4(color.rgb, color.a * alpha);
}
