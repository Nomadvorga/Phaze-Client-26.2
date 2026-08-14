#version 330

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection { mat4 ProjMat; };

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
out vec2 sampleUv;
out vec2 localPosition;
out float blurStrength;
out float tintOpacity;
out float blurOpacity;
out vec3 panelTint;
flat out vec2 panelSize;
flat out float panelRadius;

void main() {
    vec4 clipPosition = ProjMat * ModelViewMat * vec4(Position, 1.0);
    gl_Position = clipPosition;
    vec2 normalizedScreen = clipPosition.xy / clipPosition.w * 0.5 + 0.5;
    // Render-target snapshots use the same bottom-left convention as clip space.
    // Flipping Y here mirrored the world vertically inside the panel.
    sampleUv = normalizedScreen;
    localPosition = UV0;
    int packedBlurAndTint = UV2.x;
    blurStrength = float(packedBlurAndTint & 127) / 127.0;
    tintOpacity = float((packedBlurAndTint >> 7) & 127) / 127.0;
    blurOpacity = Color.a;
    panelTint = Color.rgb;
    panelSize = vec2(UV1) / 16.0;
    panelRadius = float(UV2.y) / 16.0;
}
