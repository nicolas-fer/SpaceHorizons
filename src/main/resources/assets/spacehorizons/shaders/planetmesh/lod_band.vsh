#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

#define SPACEHORIZONS_CURVE_UNIFORMS_PROVIDED

// Layout idêntico ao escrito em LodBandRenderer.
layout(std140) uniform LodBandInfo {
    mat4 MvpMat;          // projeção própria (far plane grande) * rotação da câmera
    vec4 AnchorOffset;    // xyz: âncora dos vértices - câmera atual, no mundo plano
    vec4 SunDirection;    // xyz: direção do sol, w: luz ambiente do lado noturno
    vec4 FrameA;          // xyz: quadro do nadir, coluna do leste do plano
    vec4 FrameB;          // xyz: coluna "cima"
    vec4 FrameC;          // xyz: coluna do norte do plano
    float SpaceHorizons_PlanetRadius;
    float SpaceHorizons_CameraAltitude;
    float ChunkRadius;    // até onde há chunks: dentro disso a faixa fica por baixo deles
    float ChunkSink;
};

#include <spacehorizons:curvature.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec3 Normal;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec3 radialNormal;
layout(location = 4) out vec3 terrainNormal;
layout(location = 5) out vec3 viewDirection;
layout(location = 6) out vec3 fixedPosition;

void main() {
    vec3 flat_ = Position + AnchorOffset.xyz;
    // dentro do alcance dos chunks a faixa fica logo abaixo deles, e o que ela erra de altura não aparece
    float dist = length(flat_.xz);
    flat_.y -= ChunkSink * (1.0 - smoothstep(ChunkRadius - 32.0, ChunkRadius, dist));
    // a mesma curva dos chunks: a faixa encaixa neles pela fórmula, sem carta de transição
    vec3 pos = spaceHorizonsCurve(flat_);
    gl_Position = MvpMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    vertexColor = Color;

    vec3 center = vec3(0.0, -(SpaceHorizons_PlanetRadius + SpaceHorizons_CameraAltitude), 0.0);
    radialNormal = pos - center;
    // a faixa cobre um arco pequeno: os eixos do plano valem como tangentes da esfera
    terrainNormal = normalize(radialNormal) * Normal.y + vec3(Normal.x, 0.0, Normal.z);
    viewDirection = -pos;

    // o mesmo ponto fixo no corpo da malha orbital (planet_mesh.vsh), para o detalhe procedural não mudar na passagem de uma para a outra
    vec3 dir = normalize(radialNormal);
    fixedPosition = SpaceHorizons_PlanetRadius * (dir.x * FrameA.xyz + dir.y * FrameB.xyz + dir.z * FrameC.xyz);
}
