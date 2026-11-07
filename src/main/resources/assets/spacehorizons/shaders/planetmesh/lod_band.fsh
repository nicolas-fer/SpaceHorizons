#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

layout(std140) uniform LodBandInfo {
    mat4 MvpMat;
    vec4 AnchorOffset;
    vec4 SunDirection;
    vec4 FrameA;
    vec4 FrameB;
    vec4 FrameC;
    float SpaceHorizons_PlanetRadius;
    float SpaceHorizons_CameraAltitude;
    float ChunkRadius;
    float ChunkSink;
};

#include <spacehorizons:planet_surface.glsl>

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec3 radialNormal;
layout(location = 4) in vec3 terrainNormal;
layout(location = 5) in vec3 viewDirection;
layout(location = 6) in vec3 fixedPosition;

layout(location = 0) out vec4 fragColor;

void main() {
    // abaixo do nível do mar, a superfície da água seria um teto opaco tapando o céu: de baixo, o mar do LOD não existe
    if (SpaceHorizons_CameraAltitude < 0.0 && vertexColor.a > 0.5) {
        discard;
    }
    vec3 radial = normalize(radialNormal);
    vec3 normal = normalize(terrainNormal);
    vec3 view = normalize(viewDirection);
    vec3 sun = SunDirection.xyz;

    // a mesma luz da malha orbital, em cima da esfera: é ela que fica igual na passagem de uma para a outra
    float sunHeight = dot(radial, sun);
    float day = smoothstep(-0.10, 0.28, sunHeight);
    float light = mix(SunDirection.w, 1.0, day) * (0.82 + 0.18 * clamp(sunHeight, 0.0, 1.0));
    // o relevo: a encosta virada para o sol clareia e a outra escurece, relativo ao chão plano, e some ao longe com a célula
    float relief = clamp(0.55 + 0.45 * dot(normal, sun) / max(sunHeight, 0.25), 0.6, 1.15);
    light *= mix(1.0, relief, day);

    float waterMask;
    vec3 albedo = planetSurface(vertexColor.rgb, vertexColor.a, fixedPosition, waterMask);
    vec3 color = albedo * light;

    float water = smoothstep(0.5, 1.0, waterMask);
    vec3 reflected = reflect(-sun, radial);
    float glint = pow(max(dot(reflected, view), 0.0), 600.0) * day * water;
    color += vec3(1.0, 0.96, 0.85) * glint * 0.30;
    color = min(color, vec3(1.0));

    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
