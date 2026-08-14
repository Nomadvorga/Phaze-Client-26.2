#version 330

uniform sampler2D Sampler0;

in vec4 vertexColor;
in vec2 texCoord;
in vec2 localPosition;
flat in vec2 rectSize;
flat in float radius;
out vec4 fragColor;

float roundedBox(vec2 p, vec2 halfSize, float r) {
    vec2 q = abs(p) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

void main() {
    float r = min(abs(radius), min(rectSize.x, rectSize.y) * 0.5);
    float distance = roundedBox(localPosition - rectSize * 0.5, rectSize * 0.5, r);
    float unitPerPixel = max(length(vec2(dFdx(distance), dFdy(distance))), 0.0001);
    float alpha = 1.0 - smoothstep(-1.0, 1.0, distance / unitPerPixel);
    vec4 sampled = texture(Sampler0, texCoord);
    fragColor = vec4(sampled.rgb * vertexColor.rgb, sampled.a * vertexColor.a * alpha);
}
