#version 330

in vec2 texCoord;
uniform sampler2D MainSampler;
uniform sampler2D MainDepthSampler;

layout(std140) uniform MotionBlurConfig {
    mat4 ViewInverse;
    mat4 ProjectionInverse;
    mat4 PreviousView;
    mat4 PreviousProjection;
    vec4 CameraAndStrength;
    vec4 PreviousCameraAndInverseSamples;
    vec4 ViewAndThreshold;
    ivec4 SampleConfig;
};

out vec4 fragColor;

vec3 reproject(vec3 screenPosition) {
    vec3 ndc = screenPosition * 2.0 - 1.0;
    vec4 view4 = ProjectionInverse * vec4(ndc, 1.0);
    vec3 viewPosition = view4.xyz / view4.w;
    vec3 cameraDelta = CameraAndStrength.xyz - PreviousCameraAndInverseSamples.xyz;
    vec3 worldPosition = (ViewInverse * vec4(viewPosition, 1.0)).xyz + cameraDelta;
    vec4 previous = PreviousProjection * PreviousView * vec4(worldPosition, 1.0);
    return previous.xyz / previous.w * .5 + .5;
}

vec2 clampLength(vec2 velocity) {
    float lengthSquared = dot(velocity, velocity);
    return lengthSquared > .16 ? velocity * (.4 * inversesqrt(lengthSquared)) : velocity;
}

float noise(vec2 position) {
    return fract(52.9829189 * fract(.06711056 * position.x + .00583715 * position.y));
}

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(MainDepthSampler, texel, 0).x;
    if (depth < ViewAndThreshold.z) {
        fragColor = texture(MainSampler, texCoord);
        return;
    }

    vec2 velocity = clampLength(texCoord - reproject(vec3(texCoord, depth)).xy);
    vec2 totalOffset = CameraAndStrength.w * velocity;
    vec2 spanPixels = totalOffset * ViewAndThreshold.xy;
    if (dot(spanPixels, spanPixels) < .0625) {
        fragColor = vec4(texture(MainSampler, texCoord).rgb, 1.0);
        return;
    }

    vec2 stepOffset = totalOffset * PreviousCameraAndInverseSamples.w;
    vec3 sum = vec3(0.0);
    vec2 seed = texCoord * ViewAndThreshold.xy;
    for (int i = 0; i < SampleConfig.x; ++i) {
        float fi = float(i);
        float jitter = noise(seed + vec2(fi, fi * 1.4));
        float sampleIndex = fi - float(SampleConfig.y);
        vec3 sampleColor = texture(MainSampler, texCoord + (sampleIndex + jitter) * stepOffset).rgb;
        sum += sampleColor * sampleColor;
    }
    fragColor = vec4(sqrt(sum * PreviousCameraAndInverseSamples.w), 1.0);
}
