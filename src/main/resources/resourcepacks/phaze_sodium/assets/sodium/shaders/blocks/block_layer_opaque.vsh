#version 330 core

#moj_import <sodium:globals.glsl>
#moj_import <sodium:fog.glsl>
#moj_import <sodium:chunk_vertex.glsl>

out vec4 v_Color;
out vec2 v_TexCoord;

#ifdef USE_FOG
out vec2 v_FragDistance;
out float fadeFactor;
#endif

uniform isamplerBuffer u_SectionTimeInfo;

#ifdef VULKAN
layout(push_constant) uniform PC {
    vec3 u_RegionOffset;
    int u_CurrentTime;
    uint u_RegionID;
};
#else
uniform vec3 u_RegionOffset;
uniform int u_CurrentTime;
uniform uint u_RegionID;
#endif

uniform sampler2D u_LightTex;

uvec3 _get_relative_chunk_coord(uint pos) {
    return uvec3(pos) >> uvec3(5u, 0u, 2u) & uvec3(7u, 3u, 7u);
}

vec3 _get_draw_translation(uint pos) {
    return _get_relative_chunk_coord(pos) * vec3(16.0);
}

float phaze_bounce(float p) {
    const float n = 7.5625;
    const float d = 2.75;
    if (p < 1.0 / d) return n * p * p;
    if (p < 2.0 / d) { p -= 1.5 / d; return n * p * p + 0.75; }
    if (p < 2.5 / d) { p -= 2.25 / d; return n * p * p + 0.9375; }
    p -= 2.625 / d;
    return n * p * p + 0.984375;
}

float phaze_ease(float p, uint mode) {
    p = clamp(p, 0.0, 1.0);
    if (mode == 1u) return p;
    if (mode == 2u) return 1.0 - pow(1.0 - p, 4.0);
    if (mode == 3u) return p < 0.5 ? 4.0 * p * p * p
            : 1.0 - pow(-2.0 * p + 2.0, 3.0) * 0.5;
    if (mode == 4u) return 1.0 + 2.70158 * pow(p - 1.0, 3.0)
            + 1.70158 * pow(p - 1.0, 2.0);
    if (mode == 5u) return 2.70158 * p * p * p - 1.70158 * p * p;
    if (mode == 6u) return (p == 0.0 || p == 1.0) ? p
            : pow(2.0, -10.0 * p) * sin((p * 10.0 - 0.75) * 2.09439510239) + 1.0;
    if (mode == 7u) return phaze_bounce(p);
    if (mode == 8u) return 1.0 - pow(1.0 - p, 3.0);
    if (mode == 9u) return 1.0 - cos(p * 14.1371669412) * exp(-6.0 * p);
    if (mode == 10u) return p * (2.0 - p);
    return p * p * (3.0 - 2.0 * p);
}

void main() {
    _vert_init();

    uint packedRegion = u_RegionID;
    uint realRegion = packedRegion & 0xFFFFu;
    bool phazeEnabled = (packedRegion & 0x80000000u) != 0u;
    float phazeDistance = float((packedRegion >> 16u) & 0x7Fu) * 2.0;
    if (((packedRegion >> 16u) & 0x7Fu) == 127u) phazeDistance = 256.0;
    uint phazeType = (packedRegion >> 23u) & 0x3u;
    uint phazeSide = (packedRegion >> 25u) & 0x3u;
    uint phazeEasing = (packedRegion >> 27u) & 0xFu;

    int chunkId = int(_draw_id);
    int chunkFade = texelFetch(u_SectionTimeInfo,
            int((realRegion * 256u) + uint(chunkId))).r;
    float progress = chunkFade < 0 ? 1.0
            : clamp(float(u_CurrentTime - chunkFade) * u_FadePeriodInv, 0.0, 1.0);
    float remaining = 1.0 - phaze_ease(progress, phazeEasing);

    vec3 translation = u_RegionOffset + _get_draw_translation(_draw_id);
    vec3 position = _vert_position + translation;
    if (phazeEnabled && chunkFade >= 0 && progress < 1.0) {
        if (phazeType == 0u) position.y += phazeDistance * remaining;
        else if (phazeType == 1u) position.y -= phazeDistance * remaining;
        else if (phazeType == 2u) {
            if (phazeSide == 0u) position.z -= phazeDistance * remaining;
            else if (phazeSide == 1u) position.z += phazeDistance * remaining;
            else if (phazeSide == 2u) position.x += phazeDistance * remaining;
            else position.x -= phazeDistance * remaining;
        } else {
            position = translation + mix(vec3(8.0), _vert_position,
                    max(0.001, phaze_ease(progress, phazeEasing)));
        }
    }

#ifdef USE_FOG
    v_FragDistance = getFragDistance(position);
    fadeFactor = (chunkFade < 0) ? 1.0 : progress;
#endif

    gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(position, 1.0);
    v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);
    v_TexCoord = (_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord;
}
