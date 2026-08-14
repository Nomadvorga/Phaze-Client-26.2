#version 330

in vec4 vertexColor;
in vec2 localPosition;
flat in vec2 rectSize;
flat in vec2 roundParams;
out vec4 fragColor;

float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

void main() {
    bool bottomOnly = roundParams.x < 0.0;
    float radius = min(abs(roundParams.x), min(rectSize.x, rectSize.y) * 0.5);
    bool outline = roundParams.y < 0.0;
    float softness = outline ? 0.55 : max(abs(roundParams.y), 0.5);
    float outlineWidth = outline ? max(abs(roundParams.y), 0.35) : 1.0;
    vec2 centered = localPosition - rectSize * 0.5;
    float distance = bottomOnly && localPosition.y < rectSize.y * 0.5
            ? max(abs(centered.x) - rectSize.x * 0.5, abs(centered.y) - rectSize.y * 0.5)
            : roundedBox(centered, rectSize * 0.5, radius);
    float unitPerPixel = max(length(vec2(dFdx(distance), dFdy(distance))), 0.0001);
    float distancePx = distance / unitPerPixel;
    float innerDistancePx = (distance + outlineWidth) / unitPerPixel;
    float aaPx = max(1.0, softness);
    float outerAlpha = 1.0 - smoothstep(-aaPx, aaPx, distancePx);
    float innerAlpha = 1.0 - smoothstep(-aaPx, aaPx, innerDistancePx);
    float alpha = outline ? max(outerAlpha - innerAlpha, 0.0) : outerAlpha;
    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha);
}
