#version 330

in vec4 vertexColor;
in vec2 barUv;
flat in vec2 barSize;
flat in float barRadius;
out vec4 fragColor;

vec3 hueToRgb(float hue) {
    vec3 shifted = abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return clamp(shifted - 1.0, 0.0, 1.0);
}

float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

void main() {
    vec2 local = barUv * barSize;
    float distance = roundedBox(local - barSize * 0.5, barSize * 0.5, barRadius);
    float unitPerPixel = max(length(vec2(dFdx(distance), dFdy(distance))), 0.0001);
    float alpha = 1.0 - smoothstep(-1.0, 1.0, distance / unitPerPixel);
    fragColor = vec4(hueToRgb(barUv.x), vertexColor.a * alpha);
}
