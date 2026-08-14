#version 330

uniform sampler2D Sampler0;
in vec2 texCoord;
in vec4 vertexColor;
out vec4 fragColor;

float median3(vec3 value) {
    return max(min(value.r, value.g), min(max(value.r, value.g), value.b));
}

void main() {
    float signedDistance = median3(texture(Sampler0, texCoord).rgb) - 0.5;
    vec2 unitRange = vec2(6.0) / vec2(textureSize(Sampler0, 0));
    vec2 screenTexSize = vec2(1.0) / fwidth(texCoord);
    float screenPxRange = max(0.5 * dot(unitRange, screenTexSize), 1.0);
    float alpha = clamp(screenPxRange * signedDistance + 0.5, 0.0, 1.0);
    if (alpha <= (1.0 / 255.0)) discard;
    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha);
}
