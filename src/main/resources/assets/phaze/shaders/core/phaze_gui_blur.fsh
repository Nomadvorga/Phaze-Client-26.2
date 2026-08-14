#version 330

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
in vec2 sampleUv;
in vec2 localPosition;
in float blurStrength;
in float tintOpacity;
in float blurOpacity;
in vec3 panelTint;
flat in vec2 panelSize;
flat in float panelRadius;
out vec4 fragColor;

float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

void main() {
    // The snapshot has already passed through horizontal and vertical
    // Gaussian filters. This stage only masks/tints the prepared texture.
    // The snapshot is already blurred with a radius driven by the GUI slider.
    // Mixing the sharp framebuffer back into it produced a glow/ghosted image,
    // so the panel now displays the Gaussian result directly.
    vec4 blurred = texture(Sampler0, sampleUv);
    float distance = roundedBox(localPosition - panelSize * 0.5, panelSize * 0.5, panelRadius);
    // Bias coverage half a pixel outward so the translucent blur and the
    // panel fill meet without a dark fringe along otherwise straight edges.
    float alpha = 1.0 - smoothstep(-0.5, 0.5, distance - 0.5);
    vec3 tintedBlur = mix(blurred.rgb, panelTint, tintOpacity);
    fragColor = vec4(tintedBlur, alpha * blurOpacity);
}
