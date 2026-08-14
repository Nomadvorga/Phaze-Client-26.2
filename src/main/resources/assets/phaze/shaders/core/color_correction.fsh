#version 330

in vec2 texCoord;
uniform sampler2D Sampler0;

layout(std140) uniform ColorCorrectionConfig {
    vec4 Primary;   // brightness, contrast, saturation, hue degrees
    vec4 Secondary; // gamma, temperature, vibrance, reserved
};

out vec4 fragColor;

vec3 hueRotate(vec3 color, float angle) {
    float s = sin(angle);
    float c = cos(angle);
    mat3 m = mat3(
        .299 + .701*c + .168*s, .587 - .587*c + .330*s, .114 - .114*c - .497*s,
        .299 - .299*c - .328*s, .587 + .413*c + .035*s, .114 - .114*c + .292*s,
        .299 - .300*c + 1.250*s, .587 - .588*c - 1.050*s, .114 + .886*c - .203*s
    );
    return clamp(m * color, 0.0, 1.0);
}

void main() {
    vec4 sampled = texture(Sampler0, texCoord);
    vec3 color = sampled.rgb;
    float gamma = max(.05, Secondary.x);
    color = pow(max(color, vec3(0.0)), vec3(1.0 / gamma));
    color = (color - .5) * Primary.y + .5 + Primary.x;
    float luma = dot(color, vec3(.2126, .7152, .0722));
    color = mix(vec3(luma), color, Primary.z);
    color = hueRotate(color, radians(Primary.w));
    color += vec3(Secondary.y * .10, 0.0, -Secondary.y * .10);
    float high = max(color.r, max(color.g, color.b));
    float low = min(color.r, min(color.g, color.b));
    float naturalSaturation = high - low;
    color = mix(vec3(luma), color, 1.0 + Secondary.z * (1.0 - naturalSaturation));
    fragColor = vec4(clamp(color, 0.0, 1.0), sampled.a);
}
