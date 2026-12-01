#version 430 core
#include "lib/tonemap.glsl"
in vec2 vertexUv;

layout(binding = 0) uniform sampler2D sceneColor;
layout(binding = 2) uniform sampler2D sceneDepth;
layout(binding = 3) uniform sampler2D bloomTexture;
layout(binding = 4) uniform sampler2D ambientOcclusion;

layout(std140, binding = 1) uniform PostUbo {
    vec4 vignetteParams;
    vec4 gradeParams;
    vec4 fogColor;
    vec4 fogDistance;
    vec4 cameraDepth;
    vec4 cameraPosition;
    mat4 inverseViewProjection;
    vec4 effectParams;
    vec4 tonemapParams;
    vec4 adjustmentParams;
} post;

out vec4 outColor;

float linearizeDepth(float ndcDepth, float nearPlane, float farPlane) {
    float clipZ = ndcDepth * 2.0 - 1.0;
    return (2.0 * nearPlane * farPlane) / (farPlane + nearPlane - clipZ * (farPlane - nearPlane));
}

vec3 reconstructWorldPosition(vec2 uv, float ndcDepth) {
    vec4 clipPosition = vec4(uv * 2.0 - 1.0, ndcDepth * 2.0 - 1.0, 1.0);
    vec4 worldPosition = post.inverseViewProjection * clipPosition;
    return worldPosition.xyz / worldPosition.w;
}

const float OCCLUSION_DEPTH_TOLERANCE_SCALE = 0.05;
const float OCCLUSION_DEPTH_TOLERANCE_MINIMUM = 0.05;

float sampleAmbientOcclusion(vec2 uv) {
    float rawDepth = texture(sceneDepth, uv).r;
    if (rawDepth >= 1.0) {
        return 1.0;
    }
    float centerDepth = linearizeDepth(rawDepth, post.cameraDepth.x, post.cameraDepth.y);
    vec2 occlusionSize = vec2(textureSize(ambientOcclusion, 0));
    vec2 occlusionTexel = 1.0 / occlusionSize;
    vec2 baseUv = (floor(uv * occlusionSize - 0.5) + 0.5) * occlusionTexel;
    float bestDifference = 1.0e9;
    float bestOcclusion = 1.0;
    float maximumDifference = 0.0;
    for (int y = 0; y <= 1; y++) {
        for (int x = 0; x <= 1; x++) {
            vec2 neighborUv = baseUv + vec2(float(x), float(y)) * occlusionTexel;
            float neighborDepth = linearizeDepth(texture(sceneDepth, neighborUv).r, post.cameraDepth.x, post.cameraDepth.y);
            float difference = abs(neighborDepth - centerDepth);
            maximumDifference = max(maximumDifference, difference);
            if (difference < bestDifference) {
                bestDifference = difference;
                bestOcclusion = texture(ambientOcclusion, neighborUv).r;
            }
        }
    }
    float tolerance = centerDepth * OCCLUSION_DEPTH_TOLERANCE_SCALE + OCCLUSION_DEPTH_TOLERANCE_MINIMUM;
    return maximumDifference < tolerance ? texture(ambientOcclusion, uv).r : bestOcclusion;
}

float fogDistanceStart() {
    return post.fogDistance.x;
}

float fogDistanceDensity() {
    return post.fogDistance.y;
}

float fogHeightOrigin() {
    return post.fogDistance.z;
}

float fogHeightFalloff() {
    return post.fogDistance.w;
}

float fogHeightDensity() {
    return post.cameraDepth.z;
}

vec3 fogTint() {
    return post.fogColor.rgb;
}

vec3 cameraPosition() {
    return post.cameraPosition.xyz;
}

float builtinFogFactor(vec3 worldPosition, float viewDistance) {
    float distanceBeyondStart = max(viewDistance - fogDistanceStart(), 0.0);
    float distanceTerm = 1.0 - exp(-pow(distanceBeyondStart * fogDistanceDensity(), 2.0));

    float heightAboveOrigin = worldPosition.y - fogHeightOrigin();
    float heightAttenuation = exp(-max(heightAboveOrigin, 0.0) * fogHeightFalloff());
    float heightTerm = heightAttenuation * fogHeightDensity();

    float combined = 1.0 - (1.0 - distanceTerm) * (1.0 - clamp(heightTerm, 0.0, 1.0));
    return clamp(combined, 0.0, 1.0);
}

// FOG_FUNCTIONS

vec3 applyFog(vec3 color, vec2 uv, float strength) {
    float rawDepth = texture(sceneDepth, uv).r;
    if (rawDepth >= 1.0) {
        return color;
    }
    float viewDistance = linearizeDepth(rawDepth, post.cameraDepth.x, post.cameraDepth.y);
    vec3 worldPosition = reconstructWorldPosition(uv, rawDepth);
#ifdef FOG_SHADER_ENABLED
    vec4 fog = fogShade(worldPosition, viewDistance, uv, post.effectParams.w);
    return mix(color, fog.rgb, clamp(fog.a, 0.0, 1.0) * strength);
#else
    return mix(color, fogTint(), builtinFogFactor(worldPosition, viewDistance) * strength);
#endif
}

const float AGX_CROSSOVER = 0.18;

vec3 agxCurve(vec3 x) {
    float shoulderMaximum = 1.0 - AGX_CROSSOVER;
    vec3 s = x - AGX_CROSSOVER;
    vec3 slopeS = post.tonemapParams.w * s;
    s = slopeS * (1.0 + s / post.adjustmentParams.x) / (1.0 + slopeS / shoulderMaximum);
    s += AGX_CROSSOVER;
    vec3 t = pow(x, vec3(post.tonemapParams.y));
    t = t / (t + post.tonemapParams.z);
    return mix(s, t, lessThan(x, vec3(AGX_CROSSOVER)));
}

vec3 agxTonemap(vec3 color) {
    const mat3 inset = mat3(
        0.544814746488245, 0.140416948464053, 0.0888104196149096,
        0.373787398372697, 0.754137554567394, 0.178871756420858,
        0.0813978551390581, 0.105445496968552, 0.732317823964232);
    const mat3 outset = mat3(
        1.96488741169489, -0.299313364904742, -0.164352742528393,
        -0.855988495690215, 1.32639796461980, -0.238183969428088,
        -0.108898916004672, -0.0270845997150571, 1.40253671195648);
    color = inset * max(color, vec3(0.0));
    color = agxCurve(color);
    color = min(vec3(1.0), color);
    return outset * color;
}

vec3 applyTonemap(vec3 color) {
    int mode = int(post.tonemapParams.x + 0.5);
    if (mode == 1) {
        return clamp(agxTonemap(color), 0.0, 1.0);
    }
    if (mode == 2) {
        return clamp(color, 0.0, 1.0);
    }
    return acesFilmTonemap(color);
}

void main() {
    vec3 color = texture(sceneColor, vertexUv).rgb;

    float occlusionStrength = post.effectParams.x;
    if (occlusionStrength > 0.0) {
        float occlusion = sampleAmbientOcclusion(vertexUv);
        color *= mix(1.0, occlusion, occlusionStrength);
    }

    float bloomIntensity = post.effectParams.y;
    if (bloomIntensity > 0.0) {
        color += texture(bloomTexture, vertexUv).rgb * bloomIntensity;
    }

    float fogStrength = post.fogColor.w;
    if (fogStrength > 0.0) {
        color = applyFog(color, vertexUv, fogStrength);
    }

    color *= max(post.gradeParams.y, 0.0);
    color = applyTonemap(color);
    color = pow(color, vec3(post.gradeParams.x));

    vec2 centered = vertexUv * 2.0 - 1.0;
    float radial = dot(centered, centered);
    float vignette = clamp(1.0 - radial * post.vignetteParams.x, 0.0, 1.0);
    color *= vignette;

    color *= post.adjustmentParams.y;
    color = linearToSrgb(color);
    color = mix(vec3(0.5), color, post.adjustmentParams.z);
    color = mix(vec3(dot(vec3(1.0), color) / 3.0), color, post.adjustmentParams.w);
    color = clamp(color, 0.0, 1.0);
    outColor = vec4(color, dot(color, vec3(0.299, 0.587, 0.114)));
}
