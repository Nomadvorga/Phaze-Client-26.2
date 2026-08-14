#version 330

in vec4 vertexColor;
in vec2 circleUv;
out vec4 fragColor;

void main() {
    vec2 p = circleUv * 2.0 - 1.0;
    float distance = length(p) - 1.0;
    float aa = max(fwidth(distance), 0.001);
    float coverage = 1.0 - smoothstep(-aa, aa, distance);
    fragColor = vec4(vertexColor.rgb, vertexColor.a * coverage);
}
