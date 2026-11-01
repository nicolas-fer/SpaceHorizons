#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

// Layout idêntico ao escrito em PlanetMeshRenderer (Std140Builder: mat4, vec4, vec4, vec4).
layout(std140) uniform PlanetMeshInfo {
    mat4 MvpMat;          // projeção própria (far plane grande) * rotação da câmera
    vec4 MeshOffset;      // xyz: câmera de construção - câmera atual (a malha é rígida entre reconstruções)
    vec4 SunDirection;    // xyz: direção do sol, w: luz ambiente do lado noturno
    vec4 PlanetCenter;    // xyz: centro do planeta relativo à câmera atual, w: raio
    vec4 FrameA;          // xyz: quadro do nadir da câmera de construção (a malha é uma grade em torno dele), coluna do leste do plano
    vec4 FrameB;          // xyz: coluna "cima"
    vec4 FrameC;          // xyz: coluna do norte do plano
};

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec3 surfaceNormal;
layout(location = 4) out vec3 viewDirection;
layout(location = 5) out vec3 fixedPosition;

void main() {
    // Position já vem curvada (CurvatureMath) e relativa à câmera de construção
    vec3 pos = Position + MeshOffset.xyz;
    gl_Position = MvpMat * vec4(pos, 1.0);

    // mesma bruma do terreno, calculada com a distância real até o vértice
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);

    vertexColor = Color;
    // numa esfera a normal é a direção radial; o relevo é pequeno demais para importar daqui
    surfaceNormal = pos - PlanetCenter.xyz;
    viewDirection = -pos;

    // posição FIXA no corpo (em blocos) para o detalhe procedural: a direção do vértice no referencial da câmera de construção
    // (x leste do plano, y cima, z = +z do plano) levada ao referencial fixo do corpo pelo quadro do nadir (PlanetMeshProjection.Chart.shaderFrame:
    // no cilindro é a rotação de lat/lon de sempre, no cubo o quadro ortonormal Q da face). As colunas já vêm na ordem (z, y, x) do corpo.
    vec3 dir = normalize(surfaceNormal);
    fixedPosition = PlanetCenter.w * (dir.x * FrameA.xyz + dir.y * FrameB.xyz + dir.z * FrameC.xyz);
}
